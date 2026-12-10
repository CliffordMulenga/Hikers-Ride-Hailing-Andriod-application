"use strict";

const { FieldValue, HttpsError } = require("../firebase");
const { MAX_BATCH_WRITES, MAX_TX_BOOKINGS_PER_CHUNK } = require("../config");
const {
  requireValidId,
  optionalTrimmedString,
  requireIntInRange,
  requireIsoDate,
  requireTime24h,
  safeName,
  assertTripAcceptingOperations,
  buildNotificationPayload,
} = require("../validators");
const { getBookingLockIds } = require("./bookingService");
const { computeRideRequestRestoreUpdate } = require("./rideRequestRestore");

const ACTIVE_TRIP_BOOKING_STATUSES = [
  "PENDING_DRIVER",
  "PENDING_PASSENGER",
  "CONFIRMED",
];

/**
 * Staged, resumable, write-budget-aware trip cancellation.
 * Stage 1: Atomic trip lock (CANCELLED + cancellationStatus=IN_PROGRESS).
 * Stage 2: Bounded WriteBatches accounting for actual Firestore writes (<= 400).
 * Stage 3: Final verification + cancellationStatus=COMPLETED.
 */
async function cancelTrip(db, uid, data, nowMs = Date.now(), options = {}) {
  const tripId = requireValidId(data?.tripId, "tripId");
  const reason = optionalTrimmedString(data?.reason, 200) || "Cancelled by driver";
  const maxWritesPerBatch =
    typeof options.maxWritesPerBatch === "number" && options.maxWritesPerBatch > 0
      ? options.maxWritesPerBatch
      : MAX_BATCH_WRITES;
  const onBeforeBatchCommit =
    typeof options.onBeforeBatchCommit === "function" ? options.onBeforeBatchCommit : null;

  const tripRef = db.collection("trips").doc(tripId);
  const driverUserRef = db.collection("users").doc(uid);

  const stage1 = await db.runTransaction(async (tx) => {
    const [tripSnap, driverSnap] = await Promise.all([tx.get(tripRef), tx.get(driverUserRef)]);
    if (!tripSnap.exists) {
      throw new HttpsError("not-found", "Trip not found.");
    }
    const trip = tripSnap.data();

    if (trip.driverId !== uid) {
      throw new HttpsError("permission-denied", "Only the trip owner can cancel this trip.");
    }
    if (trip.status === "COMPLETED" || trip.completionStatus === "IN_PROGRESS") {
      throw new HttpsError(
        "failed-precondition",
        "Cannot cancel a trip that is completed or currently completing."
      );
    }
    if (trip.status === "CANCELLED" && trip.cancellationStatus === "COMPLETED") {
      return {
        alreadyCompleted: true,
        driverName: safeName(driverSnap.data()?.fullName, trip.driverName || "Driver"),
      };
    }

    const updates = {
      status: "CANCELLED",
      cancellationStatus: "IN_PROGRESS",
      cancelledBy: uid,
      cancellationReason: reason,
      updatedAt: FieldValue.serverTimestamp(),
    };
    if (!trip.cancelledAt) {
      updates.cancelledAt = FieldValue.serverTimestamp();
    }
    tx.update(tripRef, updates);

    return {
      alreadyCompleted: false,
      driverName: safeName(driverSnap.data()?.fullName, trip.driverName || "Driver"),
    };
  });

  if (stage1.alreadyCompleted) {
    return {
      tripId,
      status: "CANCELLED",
      cancellationStatus: "COMPLETED",
      alreadyCancelled: true,
      cancelledBookingsCount: 0,
      batchesCommitted: 0,
    };
  }

  let cancelledBookingsCount = 0;
  let batchesCommitted = 0;

  while (true) {
    const activeSnap = await db
      .collection("bookings")
      .where("tripId", "==", tripId)
      .where("status", "in", ACTIVE_TRIP_BOOKING_STATUSES)
      .limit(150)
      .get();

    if (activeSnap.empty) {
      break;
    }

    const reqIds = Array.from(
      new Set(
        activeSnap.docs
          .map((d) => d.data().rideRequestId)
          .filter((id) => typeof id === "string" && id.length > 0)
      )
    );
    const reqMap = new Map();
    if (reqIds.length > 0) {
      const reqSnaps = await db.getAll(
        ...reqIds.map((reqId) => db.collection("ride_requests").doc(reqId))
      );
      for (const reqSnap of reqSnaps) {
        if (reqSnap.exists) {
          reqMap.set(reqSnap.id, reqSnap);
        }
      }
    }

    let batch = db.batch();
    let batchWrites = 0;
    const queuedReqRestores = new Set();

    for (const doc of activeSnap.docs) {
      const booking = doc.data();
      const lockIds = getBookingLockIds(booking);
      const reqSnap =
        booking.rideRequestId && !queuedReqRestores.has(booking.rideRequestId)
          ? reqMap.get(booking.rideRequestId) || null
          : null;
      const reqRestore = reqSnap
        ? computeRideRequestRestoreUpdate(reqSnap.data(), doc.id, nowMs)
        : null;

      // Actual write count: 1 booking update + 1 notification + lock deletions + optional ride-request restore
      const opsForBooking = 2 + lockIds.length + (reqRestore ? 1 : 0);

      if (batchWrites > 0 && batchWrites + opsForBooking > maxWritesPerBatch) {
        if (onBeforeBatchCommit) {
          await onBeforeBatchCommit({ batchesCommitted, cancelledBookingsCount });
        }
        await batch.commit();
        batchesCommitted += 1;
        batch = db.batch();
        batchWrites = 0;
        queuedReqRestores.clear();
      }

      batch.update(doc.ref, {
        status: "CANCELLED",
        awaitingParty: "NONE",
        cancelledBy: uid,
        cancellationReason: reason,
        cancelledAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });

      const notifRef = db
        .collection("users")
        .doc(booking.passengerId)
        .collection("notifications")
        .doc(`notif_trip_cancel_${tripId}_${doc.id}`);
      batch.set(
        notifRef,
        buildNotificationPayload({
          recipientId: booking.passengerId,
          actorId: uid,
          type: "BOOKING_CANCELLED",
          title: "Trip Cancelled by Driver",
          body: `${stage1.driverName} cancelled the trip (${booking.pickupName} -> ${booking.destinationName} on ${booking.departureDate}).`,
          bookingId: doc.id,
          tripId,
        })
      );

      for (const lockId of lockIds) {
        batch.delete(db.collection("booking_locks").doc(lockId));
      }

      if (reqRestore && reqSnap) {
        batch.update(reqSnap.ref, reqRestore);
        queuedReqRestores.add(reqSnap.id);
      }

      batchWrites += opsForBooking;
      cancelledBookingsCount += 1;
    }

    if (batchWrites > 0) {
      if (onBeforeBatchCommit) {
        await onBeforeBatchCommit({ batchesCommitted, cancelledBookingsCount });
      }
      await batch.commit();
      batchesCommitted += 1;
    }
  }

  const remainingSnap = await db
    .collection("bookings")
    .where("tripId", "==", tripId)
    .where("status", "in", ACTIVE_TRIP_BOOKING_STATUSES)
    .limit(1)
    .get();

  if (!remainingSnap.empty) {
    throw new HttpsError(
      "aborted",
      "Trip cancellation cascade did not finish cleanly; retry cancelTrip to resume."
    );
  }

  await tripRef.update({
    cancellationStatus: "COMPLETED",
    cancellationCompletedAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  });

  return {
    tripId,
    status: "CANCELLED",
    cancellationStatus: "COMPLETED",
    alreadyCancelled: false,
    cancelledBookingsCount,
    batchesCommitted,
  };
}

/**
 * Staged, resumable, write-budget-aware trip completion (Driver-only).
 * Stage 1: Atomic trip lock (COMPLETED + completionStatus=IN_PROGRESS).
 * Stage 2A: Bounded transactions settling remaining CONFIRMED bookings (passenger +1 once each).
 * Stage 2B: Bounded transactions closing remaining PENDING_* holds (and restoring eligible Flow B requests).
 * Stage 3: Final verification + exact-once driver completedJourneys increment iff >= 1 non-disputed COMPLETED booking.
 */
async function completeTrip(db, uid, data, nowMs = Date.now(), options = {}) {
  const tripId = requireValidId(data?.tripId, "tripId");
  const maxBookingsPerChunk =
    typeof options.maxBookingsPerChunk === "number" && options.maxBookingsPerChunk > 0
      ? options.maxBookingsPerChunk
      : MAX_TX_BOOKINGS_PER_CHUNK;
  const onBeforeChunkCommit =
    typeof options.onBeforeChunkCommit === "function" ? options.onBeforeChunkCommit : null;

  const tripRef = db.collection("trips").doc(tripId);
  const driverUserRef = db.collection("users").doc(uid);

  const stage1 = await db.runTransaction(async (tx) => {
    const [tripSnap, driverSnap] = await Promise.all([tx.get(tripRef), tx.get(driverUserRef)]);
    if (!tripSnap.exists) {
      throw new HttpsError("not-found", "Trip not found.");
    }
    const trip = tripSnap.data();

    if (trip.driverId !== uid) {
      throw new HttpsError("permission-denied", "Only the trip owner can complete this trip.");
    }
    if (trip.status === "CANCELLED" || trip.cancellationStatus === "IN_PROGRESS") {
      throw new HttpsError(
        "failed-precondition",
        "Cannot complete a trip that is cancelled or being cancelled."
      );
    }
    if (trip.status === "COMPLETED" && trip.completionStatus === "COMPLETED") {
      return {
        alreadyCompleted: true,
        driverName: safeName(driverSnap.data()?.fullName, trip.driverName || "Driver"),
      };
    }

    const updates = {
      status: "COMPLETED",
      completionStatus: "IN_PROGRESS",
      completedBy: uid,
      updatedAt: FieldValue.serverTimestamp(),
    };
    if (!trip.completedAt) {
      updates.completedAt = FieldValue.serverTimestamp();
    }
    tx.update(tripRef, updates);

    return {
      alreadyCompleted: false,
      driverName: safeName(driverSnap.data()?.fullName, trip.driverName || "Driver"),
    };
  });

  if (stage1.alreadyCompleted) {
    return {
      tripId,
      status: "COMPLETED",
      completionStatus: "COMPLETED",
      alreadyCompleted: true,
      completedBookingsCount: 0,
      cancelledPendingCount: 0,
      driverStatsIncremented: false,
    };
  }

  let completedBookingsCount = 0;
  let cancelledPendingCount = 0;
  let chunksCommitted = 0;

  // Stage 2A: Finalize remaining CONFIRMED bookings in bounded transactions
  while (true) {
    const confirmedSnap = await db
      .collection("bookings")
      .where("tripId", "==", tripId)
      .where("status", "==", "CONFIRMED")
      .limit(maxBookingsPerChunk)
      .get();

    if (confirmedSnap.empty) {
      break;
    }

    if (onBeforeChunkCommit) {
      await onBeforeChunkCommit({ phase: "CONFIRMED", chunksCommitted });
    }

    const processedInChunk = await db.runTransaction(async (tx) => {
      const bookingRefs = confirmedSnap.docs.map((d) => d.ref);
      const passengerIds = Array.from(
        new Set(confirmedSnap.docs.map((d) => d.data().passengerId).filter(Boolean))
      );
      const profileRefs = passengerIds.map((pid) => db.collection("public_profiles").doc(pid));

      const [bookingSnaps, profileSnaps] = await Promise.all([
        tx.getAll(...bookingRefs),
        profileRefs.length > 0 ? tx.getAll(...profileRefs) : Promise.resolve([]),
      ]);

      const profileDataMap = new Map();
      for (const pSnap of profileSnaps) {
        if (pSnap.exists) {
          profileDataMap.set(pSnap.id, pSnap.data() || {});
        }
      }

      const passengerIncrements = new Map();
      let chunkDone = 0;

      for (const bSnap of bookingSnaps) {
        if (!bSnap.exists) continue;
        const booking = bSnap.data();
        if (booking.status !== "CONFIRMED") continue;

        const shouldIncrement = booking.passengerStatsCounted !== true;
        const bUpdates = {
          status: "COMPLETED",
          awaitingParty: "NONE",
          completedBy: uid,
          passengerStatsCounted: true,
          updatedAt: FieldValue.serverTimestamp(),
        };
        if (!booking.completedAt) {
          bUpdates.completedAt = FieldValue.serverTimestamp();
        }
        tx.update(bSnap.ref, bUpdates);

        for (const lockId of getBookingLockIds(booking)) {
          tx.delete(db.collection("booking_locks").doc(lockId));
        }

        if (shouldIncrement && profileDataMap.has(booking.passengerId)) {
          passengerIncrements.set(
            booking.passengerId,
            (passengerIncrements.get(booking.passengerId) || 0) + 1
          );
        }

        const notifRef = db
          .collection("users")
          .doc(booking.passengerId)
          .collection("notifications")
          .doc(`notif_trip_complete_${tripId}_${bSnap.id}`);
        tx.set(
          notifRef,
          buildNotificationPayload({
            recipientId: booking.passengerId,
            actorId: uid,
            type: "BOOKING_COMPLETED",
            title: "Journey Completed",
            body: `${stage1.driverName} completed the trip (${booking.pickupName} -> ${booking.destinationName}). You can now leave a review.`,
            bookingId: bSnap.id,
            tripId,
          })
        );
        chunkDone += 1;
      }

      for (const [passengerId, delta] of passengerIncrements.entries()) {
        const current =
          typeof profileDataMap.get(passengerId)?.completedJourneys === "number"
            ? profileDataMap.get(passengerId).completedJourneys
            : 0;
        tx.update(db.collection("public_profiles").doc(passengerId), {
          completedJourneys: current + delta,
          updatedAt: FieldValue.serverTimestamp(),
        });
      }

      return chunkDone;
    });

    completedBookingsCount += processedInChunk;
    chunksCommitted += 1;
  }

  // Stage 2B: Close leftover PENDING_DRIVER / PENDING_PASSENGER holds safely
  while (true) {
    const pendingSnap = await db
      .collection("bookings")
      .where("tripId", "==", tripId)
      .where("status", "in", ["PENDING_DRIVER", "PENDING_PASSENGER"])
      .limit(maxBookingsPerChunk)
      .get();

    if (pendingSnap.empty) {
      break;
    }

    if (onBeforeChunkCommit) {
      await onBeforeChunkCommit({ phase: "PENDING", chunksCommitted });
    }

    const cancelledInChunk = await db.runTransaction(async (tx) => {
      const bookingRefs = pendingSnap.docs.map((d) => d.ref);
      const reqIds = Array.from(
        new Set(
          pendingSnap.docs
            .map((d) => d.data().rideRequestId)
            .filter((id) => typeof id === "string" && id.length > 0)
        )
      );
      const reqRefs = reqIds.map((reqId) => db.collection("ride_requests").doc(reqId));

      const [bookingSnaps, reqSnaps] = await Promise.all([
        tx.getAll(...bookingRefs),
        reqRefs.length > 0 ? tx.getAll(...reqRefs) : Promise.resolve([]),
      ]);

      const reqSnapMap = new Map();
      for (const rSnap of reqSnaps) {
        if (rSnap.exists) reqSnapMap.set(rSnap.id, rSnap);
      }

      const updatedReqs = new Set();
      let chunkDone = 0;

      for (const bSnap of bookingSnaps) {
        if (!bSnap.exists) continue;
        const booking = bSnap.data();
        if (booking.status !== "PENDING_DRIVER" && booking.status !== "PENDING_PASSENGER") {
          continue;
        }

        tx.update(bSnap.ref, {
          status: "CANCELLED",
          awaitingParty: "NONE",
          cancelledBy: uid,
          cancellationReason: "TRIP_COMPLETED",
          cancelledAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp(),
        });

        for (const lockId of getBookingLockIds(booking)) {
          tx.delete(db.collection("booking_locks").doc(lockId));
        }

        if (booking.rideRequestId && !updatedReqs.has(booking.rideRequestId)) {
          const reqSnap = reqSnapMap.get(booking.rideRequestId);
          if (reqSnap) {
            const restore = computeRideRequestRestoreUpdate(reqSnap.data(), bSnap.id, nowMs);
            if (restore) {
              tx.update(reqSnap.ref, restore);
              updatedReqs.add(reqSnap.id);
            }
          }
        }

        const notifRef = db
          .collection("users")
          .doc(booking.passengerId)
          .collection("notifications")
          .doc(`notif_trip_complete_hold_${tripId}_${bSnap.id}`);
        tx.set(
          notifRef,
          buildNotificationPayload({
            recipientId: booking.passengerId,
            actorId: uid,
            type: "BOOKING_CANCELLED",
            title: "Pending Seat Request Closed",
            body: `The trip (${booking.pickupName} -> ${booking.destinationName}) has completed before this pending request was confirmed.`,
            bookingId: bSnap.id,
            tripId,
          })
        );
        chunkDone += 1;
      }

      return chunkDone;
    });

    cancelledPendingCount += cancelledInChunk;
    chunksCommitted += 1;
  }

  // Stage 3: Verify no actionable bookings remain and award driver statistic once if >= 1 COMPLETED booking exists
  const remainingSnap = await db
    .collection("bookings")
    .where("tripId", "==", tripId)
    .where("status", "in", ACTIVE_TRIP_BOOKING_STATUSES)
    .limit(1)
    .get();

  if (!remainingSnap.empty) {
    throw new HttpsError(
      "aborted",
      "Trip completion cascade did not finish cleanly; retry completeTrip to resume."
    );
  }

  const completedSample = await db
    .collection("bookings")
    .where("tripId", "==", tripId)
    .where("status", "==", "COMPLETED")
    .limit(1)
    .get();

  const hasCompletedNonDisputedBooking = !completedSample.empty;
  const driverProfileRef = db.collection("public_profiles").doc(uid);

  const stage3 = await db.runTransaction(async (tx) => {
    const [tripSnap, driverProfileSnap] = await Promise.all([
      tx.get(tripRef),
      tx.get(driverProfileRef),
    ]);
    const trip = tripSnap.data();

    let driverStatsIncremented = false;
    const tripUpdates = {
      completionStatus: "COMPLETED",
      completionCompletedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    };

    if (
      trip.driverJourneyStatsCounted !== true &&
      hasCompletedNonDisputedBooking &&
      driverProfileSnap.exists
    ) {
      const current =
        typeof driverProfileSnap.data()?.completedJourneys === "number"
          ? driverProfileSnap.data().completedJourneys
          : 0;
      tx.update(driverProfileRef, {
        completedJourneys: current + 1,
        updatedAt: FieldValue.serverTimestamp(),
      });
      tripUpdates.driverJourneyStatsCounted = true;
      driverStatsIncremented = true;
    }

    tx.update(tripRef, tripUpdates);
    return { driverStatsIncremented };
  });

  return {
    tripId,
    status: "COMPLETED",
    completionStatus: "COMPLETED",
    alreadyCompleted: false,
    completedBookingsCount,
    cancelledPendingCount,
    chunksCommitted,
    driverStatsIncremented: stage3.driverStatsIncremented,
  };
}

async function updateTripDetails(db, uid, data) {
  const tripId = requireValidId(data?.tripId, "tripId");
  const departureDate = requireIsoDate(data?.departureDate, "departureDate");
  const departureTime = requireTime24h(data?.departureTime, "departureTime");
  const newTotalSeats = requireIntInRange(data?.totalSeats, "totalSeats", 1, 14);
  const pricePerSeatZmw = requireIntInRange(data?.pricePerSeatZmw, "pricePerSeatZmw", 1, 50000);
  const luggagePolicy = optionalTrimmedString(data?.luggagePolicy, 120);
  const additionalNotes = optionalTrimmedString(data?.additionalNotes, 300);

  if (typeof data?.smokingAllowed !== "boolean" || typeof data?.petsAllowed !== "boolean") {
    throw new HttpsError(
      "invalid-argument",
      "smokingAllowed and petsAllowed must be boolean values."
    );
  }

  const tripRef = db.collection("trips").doc(tripId);

  return db.runTransaction(async (tx) => {
    const tripSnap = await tx.get(tripRef);
    const trip = tripSnap.exists ? tripSnap.data() : null;
    assertTripAcceptingOperations(trip);

    if (trip.driverId !== uid) {
      throw new HttpsError("permission-denied", "Only the trip driver can edit this trip.");
    }

    const bookedSeats = Math.max(0, (trip.totalSeats || 0) - (trip.availableSeats || 0));
    if (newTotalSeats < bookedSeats) {
      throw new HttpsError(
        "failed-precondition",
        `Cannot reduce total seats below ${bookedSeats} already confirmed seat(s).`
      );
    }

    const newAvailableSeats = newTotalSeats - bookedSeats;
    const updates = {
      departureDate,
      departureTime,
      totalSeats: newTotalSeats,
      availableSeats: newAvailableSeats,
      pricePerSeatZmw,
      smokingAllowed: data.smokingAllowed,
      petsAllowed: data.petsAllowed,
      luggagePolicy: luggagePolicy || FieldValue.delete(),
      additionalNotes: additionalNotes || FieldValue.delete(),
      updatedAt: FieldValue.serverTimestamp(),
    };

    tx.update(tripRef, updates);
    return { tripId, totalSeats: newTotalSeats, availableSeats: newAvailableSeats };
  });
}

module.exports = {
  cancelTrip,
  completeTrip,
  updateTripDetails,
};

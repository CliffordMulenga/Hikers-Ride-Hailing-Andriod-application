"use strict";

const { FieldValue, HttpsError } = require("../firebase");
const { RESERVATION_HOLD_MILLIS } = require("../config");
const {
  newId,
  requireValidId,
  requireNonEmptyString,
  optionalTrimmedString,
  requireIntInRange,
  safeName,
  assertTripAcceptingOperations,
  tripPassengerLockId,
  verifyPhoneOnFile,
  assertNotBlocked,
  buildContactPayload,
  buildNotificationPayload,
} = require("../validators");
const { computeRideRequestRestoreUpdate } = require("./rideRequestRestore");

const ACTIVE_BOOKING_STATUSES = new Set([
  "PENDING_DRIVER",
  "PENDING_PASSENGER",
  "CONFIRMED",
]);

function getBookingLockIds(bookingData) {
  if (Array.isArray(bookingData?.lockIds) && bookingData.lockIds.length > 0) {
    return bookingData.lockIds.filter((id) => typeof id === "string" && id.length > 0);
  }
  if (bookingData?.tripId && bookingData?.passengerId) {
    return [tripPassengerLockId(bookingData.tripId, bookingData.passengerId)];
  }
  return [];
}

async function expireBookingAndRestore(tx, db, bookingRef, bookingData, nowMs) {
  const lockIds = getBookingLockIds(bookingData);
  let reqSnap = null;
  if (bookingData.rideRequestId) {
    reqSnap = await tx.get(db.collection("ride_requests").doc(bookingData.rideRequestId));
  }

  tx.update(bookingRef, {
    status: "EXPIRED",
    awaitingParty: "NONE",
    expiredAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  });

  for (const lockId of lockIds) {
    tx.delete(db.collection("booking_locks").doc(lockId));
  }

  if (reqSnap && reqSnap.exists) {
    const restore = computeRideRequestRestoreUpdate(reqSnap.data(), bookingRef.id, nowMs);
    if (restore) {
      tx.update(reqSnap.ref, restore);
    }
  }
}

async function requestSeat(db, uid, data, nowMs = Date.now()) {
  const tripId = requireValidId(data?.tripId, "tripId");
  const pickupId = requireNonEmptyString(data?.pickupId, "pickupId", 64);
  const pickupName = requireNonEmptyString(data?.pickupName, "pickupName", 64);
  const destinationId = requireNonEmptyString(data?.destinationId, "destinationId", 64);
  const destinationName = requireNonEmptyString(data?.destinationName, "destinationName", 64);
  if (pickupId === destinationId) {
    throw new HttpsError("invalid-argument", "Pickup and destination towns must be different.");
  }
  const seatsRequested = requireIntInRange(data?.seatsRequested, "seatsRequested", 1, 6);
  const notes = optionalTrimmedString(data?.notes, 300);

  const tripRef = db.collection("trips").doc(tripId);
  const lockId = tripPassengerLockId(tripId, uid);
  const lockRef = db.collection("booking_locks").doc(lockId);
  const bookingId = newId("book");
  const bookingRef = db.collection("bookings").doc(bookingId);

  return db.runTransaction(async (tx) => {
    const [tripSnap, passenger, lockSnap] = await Promise.all([
      tx.get(tripRef),
      verifyPhoneOnFile(tx, db, uid, "requesting a seat"),
      tx.get(lockRef),
    ]);

    const trip = tripSnap.exists ? tripSnap.data() : null;
    assertTripAcceptingOperations(trip);

    if (trip.driverId === uid) {
      throw new HttpsError("failed-precondition", "You cannot book a seat on your own trip.");
    }

    await assertNotBlocked(tx, db, uid, trip.driverId);

    const stopIds = Array.isArray(trip.stopIds) ? trip.stopIds : [];
    const pickupIndex = stopIds.indexOf(pickupId);
    const destIndex = stopIds.indexOf(destinationId);
    if (pickupIndex < 0 || destIndex < 0 || pickupIndex >= destIndex) {
      throw new HttpsError(
        "invalid-argument",
        "Selected pickup and destination do not match the trip route order."
      );
    }

    if (typeof trip.availableSeats !== "number" || trip.availableSeats < seatsRequested) {
      throw new HttpsError(
        "failed-precondition",
        `Requested seats (${seatsRequested}) exceed available seats (${trip.availableSeats ?? 0}).`
      );
    }

    if (lockSnap.exists) {
      const existingBookingId = lockSnap.data()?.bookingId;
      if (existingBookingId) {
        const existingBookingSnap = await tx.get(
          db.collection("bookings").doc(existingBookingId)
        );
        if (
          existingBookingSnap.exists &&
          ACTIVE_BOOKING_STATUSES.has(existingBookingSnap.data()?.status)
        ) {
          throw new HttpsError(
            "already-exists",
            "You already have an active request or confirmed booking for this trip."
          );
        }
      }
    }

    const participantUids = [trip.driverId, uid];
    const bookingPayload = {
      tripId,
      driverId: trip.driverId,
      driverName: safeName(trip.driverName, "Driver"),
      passengerId: uid,
      passengerName: passenger.fullName,
      participantUids,
      pickupId,
      pickupName,
      destinationId,
      destinationName,
      departureDate: trip.departureDate,
      departureTime: trip.departureTime,
      vehicleSummary: trip.vehicleSummary,
      seatsReserved: seatsRequested,
      pricePerSeatZmw: trip.pricePerSeatZmw,
      initiatedBy: "PASSENGER",
      awaitingParty: "DRIVER",
      status: "PENDING_DRIVER",
      reservationExpiresAtMillis: nowMs + RESERVATION_HOLD_MILLIS,
      lockIds: [lockId],
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    };
    if (notes) bookingPayload.notes = notes;

    const notifRef = db
      .collection("users")
      .doc(trip.driverId)
      .collection("notifications")
      .doc(`notif_req_${bookingId}`);

    tx.set(bookingRef, bookingPayload);
    tx.set(lockRef, {
      bookingId,
      tripId,
      passengerId: uid,
      driverId: trip.driverId,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      bookingRef.collection("contacts").doc(uid),
      buildContactPayload({
        bookingId,
        ownerId: uid,
        displayName: passenger.fullName,
        phoneNumber: passenger.phoneNumber,
        participantUids,
      })
    );
    tx.set(
      notifRef,
      buildNotificationPayload({
        recipientId: trip.driverId,
        actorId: uid,
        type: "NEW_BOOKING_REQUEST",
        title: "New Seat Request",
        body: `${passenger.fullName} requested ${seatsRequested} seat(s) from ${pickupName} to ${destinationName}.`,
        bookingId,
        tripId,
      })
    );

    return { bookingId, status: "PENDING_DRIVER" };
  });
}

async function offerSeat(db, uid, data, nowMs = Date.now()) {
  const tripId = requireValidId(data?.tripId, "tripId");
  const rideRequestId = requireValidId(data?.rideRequestId, "rideRequestId");

  const tripRef = db.collection("trips").doc(tripId);
  const reqRef = db.collection("ride_requests").doc(rideRequestId);
  const bookingId = newId("book");
  const bookingRef = db.collection("bookings").doc(bookingId);

  const result = await db.runTransaction(async (tx) => {
    const [tripSnap, reqSnap, driver] = await Promise.all([
      tx.get(tripRef),
      tx.get(reqRef),
      verifyPhoneOnFile(tx, db, uid, "offering a seat"),
    ]);

    const trip = tripSnap.exists ? tripSnap.data() : null;
    assertTripAcceptingOperations(trip);

    if (trip.driverId !== uid) {
      throw new HttpsError("permission-denied", "Only the trip owner can offer seats on this trip.");
    }
    if (!reqSnap.exists) {
      throw new HttpsError("not-found", "Ride request not found.");
    }
    const req = reqSnap.data();

    if (req.passengerId === uid) {
      throw new HttpsError("failed-precondition", "You cannot offer a seat to your own request.");
    }
    if (req.status !== "OPEN") {
      throw new HttpsError(
        "failed-precondition",
        "This ride request is no longer open for offers."
      );
    }
    if (typeof req.expiresAtMillis === "number" && req.expiresAtMillis <= nowMs) {
      tx.update(reqRef, {
        status: "EXPIRED",
        updatedAt: FieldValue.serverTimestamp(),
      });
      return { expiredRequest: true };
    }

    await assertNotBlocked(tx, db, uid, req.passengerId);

    const stopIds = Array.isArray(trip.stopIds) ? trip.stopIds : [];
    const pickupIndex = stopIds.indexOf(req.pickupId);
    const destIndex = stopIds.indexOf(req.destinationId);
    if (pickupIndex < 0 || destIndex < 0 || pickupIndex >= destIndex) {
      throw new HttpsError(
        "failed-precondition",
        "Your trip route does not serve this ride request's pickup and destination order."
      );
    }

    const seatsNeeded = req.seatsNeeded;
    if (typeof trip.availableSeats !== "number" || trip.availableSeats < seatsNeeded) {
      throw new HttpsError(
        "failed-precondition",
        `Trip only has ${trip.availableSeats ?? 0} available seat(s).`
      );
    }

    const lockId = tripPassengerLockId(tripId, req.passengerId);
    const lockRef = db.collection("booking_locks").doc(lockId);
    const lockSnap = await tx.get(lockRef);

    if (lockSnap.exists) {
      const existingBookingId = lockSnap.data()?.bookingId;
      if (existingBookingId) {
        const existingBookingSnap = await tx.get(
          db.collection("bookings").doc(existingBookingId)
        );
        if (
          existingBookingSnap.exists &&
          ACTIVE_BOOKING_STATUSES.has(existingBookingSnap.data()?.status)
        ) {
          throw new HttpsError(
            "already-exists",
            "An active offer or booking already exists between this trip and passenger."
          );
        }
      }
    }

    const participantUids = [uid, req.passengerId];
    const bookingPayload = {
      tripId,
      rideRequestId,
      driverId: uid,
      driverName: driver.fullName,
      passengerId: req.passengerId,
      passengerName: safeName(req.passengerName, "Passenger"),
      participantUids,
      pickupId: req.pickupId,
      pickupName: req.pickupName,
      destinationId: req.destinationId,
      destinationName: req.destinationName,
      departureDate: trip.departureDate,
      departureTime: trip.departureTime,
      vehicleSummary: trip.vehicleSummary,
      seatsReserved: seatsNeeded,
      pricePerSeatZmw: trip.pricePerSeatZmw,
      initiatedBy: "DRIVER",
      awaitingParty: "PASSENGER",
      status: "PENDING_PASSENGER",
      reservationExpiresAtMillis: nowMs + RESERVATION_HOLD_MILLIS,
      lockIds: [lockId],
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    };

    const notifRef = db
      .collection("users")
      .doc(req.passengerId)
      .collection("notifications")
      .doc(`notif_offer_${bookingId}`);

    tx.set(bookingRef, bookingPayload);
    tx.set(lockRef, {
      bookingId,
      tripId,
      rideRequestId,
      passengerId: req.passengerId,
      driverId: uid,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      bookingRef.collection("contacts").doc(uid),
      buildContactPayload({
        bookingId,
        ownerId: uid,
        displayName: driver.fullName,
        phoneNumber: driver.phoneNumber,
        participantUids,
      })
    );
    tx.set(
      notifRef,
      buildNotificationPayload({
        recipientId: req.passengerId,
        actorId: uid,
        type: "DRIVER_SEAT_OFFER",
        title: "Driver Seat Offer",
        body: `${driver.fullName} offered ${seatsNeeded} seat(s) (${req.pickupName} -> ${req.destinationName}) at K${trip.pricePerSeatZmw}/seat.`,
        bookingId,
        tripId,
      })
    );

    return { bookingId, status: "PENDING_PASSENGER", expiredRequest: false };
  });

  if (result.expiredRequest) {
    throw new HttpsError("deadline-exceeded", "This ride request has expired.");
  }
  return { bookingId: result.bookingId, status: result.status };
}

async function acceptBooking(db, uid, data, nowMs = Date.now()) {
  const bookingId = requireValidId(data?.bookingId, "bookingId");
  const bookingRef = db.collection("bookings").doc(bookingId);

  const result = await db.runTransaction(async (tx) => {
    const [bookingSnap, actor] = await Promise.all([
      tx.get(bookingRef),
      verifyPhoneOnFile(tx, db, uid, "accepting this booking"),
    ]);

    if (!bookingSnap.exists) {
      throw new HttpsError("not-found", "Booking not found.");
    }
    const booking = bookingSnap.data();
    const tripRef = db.collection("trips").doc(booking.tripId);
    const tripSnap = await tx.get(tripRef);
    const trip = tripSnap.exists ? tripSnap.data() : null;
    assertTripAcceptingOperations(trip);

    if (
      typeof booking.reservationExpiresAtMillis === "number" &&
      nowMs > booking.reservationExpiresAtMillis &&
      (booking.status === "PENDING_DRIVER" || booking.status === "PENDING_PASSENGER")
    ) {
      await expireBookingAndRestore(tx, db, bookingRef, booking, nowMs);
      return { expired: true };
    }

    const isFlowADriverAccept =
      booking.initiatedBy === "PASSENGER" &&
      booking.status === "PENDING_DRIVER" &&
      booking.driverId === uid;
    const isFlowBPassengerAccept =
      booking.initiatedBy === "DRIVER" &&
      booking.status === "PENDING_PASSENGER" &&
      booking.passengerId === uid;

    if (!isFlowADriverAccept && !isFlowBPassengerAccept) {
      throw new HttpsError(
        "permission-denied",
        "You cannot accept this booking in its current state."
      );
    }

    if (typeof trip.availableSeats !== "number" || trip.availableSeats < booking.seatsReserved) {
      throw new HttpsError(
        "failed-precondition",
        "Not enough seats remain on this trip to accept."
      );
    }

    if (isFlowBPassengerAccept && booking.rideRequestId) {
      const reqRef = db.collection("ride_requests").doc(booking.rideRequestId);
      const reqSnap = await tx.get(reqRef);
      if (!reqSnap.exists) {
        throw new HttpsError("failed-precondition", "Associated ride request no longer exists.");
      }
      const req = reqSnap.data();
      if (req.status !== "OPEN") {
        throw new HttpsError(
          "failed-precondition",
          "This ride request has already been matched or closed."
        );
      }
      if (typeof req.expiresAtMillis === "number" && req.expiresAtMillis <= nowMs) {
        tx.update(reqRef, {
          status: "EXPIRED",
          updatedAt: FieldValue.serverTimestamp(),
        });
        await expireBookingAndRestore(tx, db, bookingRef, booking, nowMs);
        return { expired: true, reason: "Ride request expired." };
      }
      tx.update(reqRef, {
        status: "MATCHED",
        matchedBookingId: bookingId,
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    const nextStatus = isFlowADriverAccept ? "PENDING_PASSENGER" : "PENDING_DRIVER";
    const nextAwaiting = isFlowADriverAccept ? "PASSENGER" : "DRIVER";
    const recipientId = isFlowADriverAccept ? booking.passengerId : booking.driverId;
    const notifType = isFlowADriverAccept ? "BOOKING_ACCEPTED" : "OFFER_ACCEPTED";
    const notifTitle = isFlowADriverAccept
      ? "Request Accepted - Confirm Seat"
      : "Offer Accepted - Confirm Seat";

    tx.update(bookingRef, {
      status: nextStatus,
      awaitingParty: nextAwaiting,
      reservationExpiresAtMillis: nowMs + RESERVATION_HOLD_MILLIS,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      bookingRef.collection("contacts").doc(uid),
      buildContactPayload({
        bookingId,
        ownerId: uid,
        displayName: actor.fullName,
        phoneNumber: actor.phoneNumber,
        participantUids: booking.participantUids,
      })
    );
    tx.set(
      db.collection("users").doc(recipientId).collection("notifications").doc(`notif_accept_${bookingId}`),
      buildNotificationPayload({
        recipientId,
        actorId: uid,
        type: notifType,
        title: notifTitle,
        body: `${actor.fullName} accepted! Open Bookings to complete final confirmation for ${booking.pickupName} -> ${booking.destinationName}.`,
        bookingId,
        tripId: booking.tripId,
      })
    );

    return { bookingId, status: nextStatus, expired: false };
  });

  if (result.expired) {
    throw new HttpsError(
      "deadline-exceeded",
      result.reason || "This reservation has expired. Please start a new request."
    );
  }
  return { bookingId: result.bookingId, status: result.status };
}

async function confirmBooking(db, uid, data, nowMs = Date.now()) {
  const bookingId = requireValidId(data?.bookingId, "bookingId");
  const bookingRef = db.collection("bookings").doc(bookingId);

  const result = await db.runTransaction(async (tx) => {
    const [bookingSnap, actor] = await Promise.all([
      tx.get(bookingRef),
      verifyPhoneOnFile(tx, db, uid, "confirming this booking"),
    ]);

    if (!bookingSnap.exists) {
      throw new HttpsError("not-found", "Booking not found.");
    }
    const booking = bookingSnap.data();

    if (booking.status === "CONFIRMED") {
      return { bookingId, status: "CONFIRMED", expired: false, alreadyConfirmed: true };
    }

    const tripRef = db.collection("trips").doc(booking.tripId);
    const otherUid = uid === booking.driverId ? booking.passengerId : booking.driverId;
    const otherUserRef = db.collection("users").doc(otherUid);
    const reqRef = booking.rideRequestId
      ? db.collection("ride_requests").doc(booking.rideRequestId)
      : null;

    const [tripSnap, otherUserSnap, reqSnap] = await Promise.all([
      tx.get(tripRef),
      tx.get(otherUserRef),
      reqRef ? tx.get(reqRef) : Promise.resolve(null),
    ]);

    const trip = tripSnap.exists ? tripSnap.data() : null;
    assertTripAcceptingOperations(trip);

    if (
      typeof booking.reservationExpiresAtMillis === "number" &&
      nowMs > booking.reservationExpiresAtMillis &&
      (booking.status === "PENDING_DRIVER" || booking.status === "PENDING_PASSENGER")
    ) {
      await expireBookingAndRestore(tx, db, bookingRef, booking, nowMs);
      return { expired: true };
    }

    const canPassengerConfirm =
      booking.initiatedBy === "PASSENGER" &&
      booking.status === "PENDING_PASSENGER" &&
      uid === booking.passengerId;
    const canDriverConfirm =
      booking.initiatedBy === "DRIVER" &&
      booking.status === "PENDING_DRIVER" &&
      uid === booking.driverId;

    if (!canPassengerConfirm && !canDriverConfirm) {
      throw new HttpsError(
        "failed-precondition",
        "Booking is not awaiting your final confirmation."
      );
    }

    if (reqSnap && reqSnap.exists) {
      const reqData = reqSnap.data();
      if (reqData.status === "CANCELLED" || reqData.status === "EXPIRED") {
        throw new HttpsError(
          "failed-precondition",
          "The linked ride request is no longer active."
        );
      }
      if (reqData.status === "MATCHED" && reqData.matchedBookingId !== bookingId) {
        throw new HttpsError(
          "failed-precondition",
          "This ride request has already been matched to another booking."
        );
      }
      if (reqData.status === "OPEN") {
        tx.update(reqRef, {
          status: "MATCHED",
          matchedBookingId: bookingId,
          updatedAt: FieldValue.serverTimestamp(),
        });
      }
    }

    const availableSeats = typeof trip.availableSeats === "number" ? trip.availableSeats : 0;
    if (availableSeats < booking.seatsReserved) {
      throw new HttpsError(
        "failed-precondition",
        `Not enough seats remaining (${availableSeats} left).`
      );
    }

    tx.update(tripRef, {
      availableSeats: availableSeats - booking.seatsReserved,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.update(bookingRef, {
      status: "CONFIRMED",
      awaitingParty: "NONE",
      confirmedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    tx.set(
      bookingRef.collection("contacts").doc(uid),
      buildContactPayload({
        bookingId,
        ownerId: uid,
        displayName: actor.fullName,
        phoneNumber: actor.phoneNumber,
        participantUids: booking.participantUids,
      })
    );

    if (otherUserSnap.exists) {
      const otherData = otherUserSnap.data() || {};
      const otherPhone =
        typeof otherData.phoneNumber === "string" ? otherData.phoneNumber.trim() : "";
      if (otherPhone.length >= 7) {
        tx.set(
          bookingRef.collection("contacts").doc(otherUid),
          buildContactPayload({
            bookingId,
            ownerId: otherUid,
            displayName: safeName(otherData.fullName, "Hikers User"),
            phoneNumber: otherPhone,
            participantUids: booking.participantUids,
          })
        );
      }
    }

    tx.set(
      db.collection("users").doc(otherUid).collection("notifications").doc(`notif_confirm_${bookingId}`),
      buildNotificationPayload({
        recipientId: otherUid,
        actorId: uid,
        type: "BOOKING_CONFIRMED",
        title: "Journey Confirmed!",
        body: `${booking.pickupName} -> ${booking.destinationName} on ${booking.departureDate} is confirmed. Contact details are now unlocked.`,
        bookingId,
        tripId: booking.tripId,
      })
    );

    return { bookingId, status: "CONFIRMED", expired: false };
  });

  if (result.expired) {
    throw new HttpsError(
      "deadline-exceeded",
      "This reservation has expired. Please start a new request."
    );
  }
  return { bookingId: result.bookingId, status: result.status };
}

async function rejectBooking(db, uid, data, nowMs = Date.now()) {
  const bookingId = requireValidId(data?.bookingId, "bookingId");
  const bookingRef = db.collection("bookings").doc(bookingId);

  return db.runTransaction(async (tx) => {
    const [bookingSnap, actorSnap] = await Promise.all([
      tx.get(bookingRef),
      tx.get(db.collection("users").doc(uid)),
    ]);

    if (!bookingSnap.exists) {
      throw new HttpsError("not-found", "Booking not found.");
    }
    const booking = bookingSnap.data();
    const canDriverReject = booking.driverId === uid && booking.status === "PENDING_DRIVER";
    const canPassengerReject =
      booking.passengerId === uid && booking.status === "PENDING_PASSENGER";

    if (!canDriverReject && !canPassengerReject) {
      throw new HttpsError(
        "permission-denied",
        "Only the party awaiting action can decline this pending booking."
      );
    }

    const reqSnap = booking.rideRequestId
      ? await tx.get(db.collection("ride_requests").doc(booking.rideRequestId))
      : null;

    const actorName = safeName(actorSnap.data()?.fullName, "Hikers User");
    const otherUid = uid === booking.driverId ? booking.passengerId : booking.driverId;

    tx.update(bookingRef, {
      status: "REJECTED",
      awaitingParty: "NONE",
      rejectedBy: uid,
      rejectedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    for (const lockId of getBookingLockIds(booking)) {
      tx.delete(db.collection("booking_locks").doc(lockId));
    }

    if (reqSnap && reqSnap.exists) {
      const restore = computeRideRequestRestoreUpdate(reqSnap.data(), bookingId, nowMs);
      if (restore) {
        tx.update(reqSnap.ref, restore);
      }
    }

    tx.set(
      db.collection("users").doc(otherUid).collection("notifications").doc(`notif_reject_${bookingId}`),
      buildNotificationPayload({
        recipientId: otherUid,
        actorId: uid,
        type: "BOOKING_REJECTED",
        title: "Booking Declined",
        body: `${actorName} declined the request for ${booking.pickupName} -> ${booking.destinationName}.`,
        bookingId,
        tripId: booking.tripId,
      })
    );

    return { bookingId, status: "REJECTED" };
  });
}

async function cancelBooking(db, uid, data, nowMs = Date.now()) {
  const bookingId = requireValidId(data?.bookingId, "bookingId");
  const reason = optionalTrimmedString(data?.reason, 200) || "Cancelled by participant";
  const bookingRef = db.collection("bookings").doc(bookingId);

  return db.runTransaction(async (tx) => {
    const [bookingSnap, actorSnap] = await Promise.all([
      tx.get(bookingRef),
      tx.get(db.collection("users").doc(uid)),
    ]);

    if (!bookingSnap.exists) {
      throw new HttpsError("not-found", "Booking not found.");
    }
    const booking = bookingSnap.data();

    if (booking.driverId !== uid && booking.passengerId !== uid) {
      throw new HttpsError("permission-denied", "Only booking participants can cancel.");
    }
    if (booking.status === "CANCELLED") {
      return { bookingId, status: "CANCELLED", alreadyCancelled: true };
    }
    if (!ACTIVE_BOOKING_STATUSES.has(booking.status)) {
      throw new HttpsError(
        "failed-precondition",
        `Cannot cancel a booking with status ${booking.status}.`
      );
    }

    const tripRef = db.collection("trips").doc(booking.tripId);
    const reqRef = booking.rideRequestId
      ? db.collection("ride_requests").doc(booking.rideRequestId)
      : null;

    const [tripSnap, reqSnap] = await Promise.all([
      tx.get(tripRef),
      reqRef ? tx.get(reqRef) : Promise.resolve(null),
    ]);

    if (tripSnap.exists) {
      const trip = tripSnap.data();
      if (trip.cancellationStatus === "IN_PROGRESS" || trip.completionStatus === "IN_PROGRESS") {
        throw new HttpsError(
          "failed-precondition",
          "Trip lifecycle update is currently in progress. Please retry in a moment."
        );
      }
      if (booking.status === "CONFIRMED" && trip.status === "ACTIVE") {
        const totalSeats = typeof trip.totalSeats === "number" ? trip.totalSeats : 1;
        const avail = typeof trip.availableSeats === "number" ? trip.availableSeats : 0;
        const restored = Math.min(totalSeats, avail + booking.seatsReserved);
        tx.update(tripRef, {
          availableSeats: restored,
          updatedAt: FieldValue.serverTimestamp(),
        });
      }
    }

    tx.update(bookingRef, {
      status: "CANCELLED",
      awaitingParty: "NONE",
      cancelledBy: uid,
      cancellationReason: reason,
      cancelledAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    for (const lockId of getBookingLockIds(booking)) {
      tx.delete(db.collection("booking_locks").doc(lockId));
    }

    if (reqSnap && reqSnap.exists) {
      const restore = computeRideRequestRestoreUpdate(reqSnap.data(), bookingId, nowMs);
      if (restore) {
        tx.update(reqSnap.ref, restore);
      }
    }

    const actorName = safeName(actorSnap.data()?.fullName, "Hikers User");
    const otherUid = uid === booking.driverId ? booking.passengerId : booking.driverId;

    tx.set(
      db.collection("users").doc(otherUid).collection("notifications").doc(`notif_cancel_${bookingId}_${uid}`),
      buildNotificationPayload({
        recipientId: otherUid,
        actorId: uid,
        type: "BOOKING_CANCELLED",
        title: "Booking Cancelled",
        body: `${actorName} cancelled the booking for ${booking.pickupName} -> ${booking.destinationName}.`,
        bookingId,
        tripId: booking.tripId,
      })
    );

    return { bookingId, status: "CANCELLED" };
  });
}

/**
 * Passenger-only completion of an individual booking (CONFIRMED -> COMPLETED).
 * Increments ONLY the passenger's completedJourneys once via passengerStatsCounted.
 * Never marks the trip COMPLETED and never increments the driver's completedJourneys.
 */
async function completeBooking(db, uid, data) {
  const bookingId = requireValidId(data?.bookingId, "bookingId");
  const bookingRef = db.collection("bookings").doc(bookingId);

  return db.runTransaction(async (tx) => {
    const bookingSnap = await tx.get(bookingRef);
    if (!bookingSnap.exists) {
      throw new HttpsError("not-found", "Booking not found.");
    }
    const booking = bookingSnap.data();

    if (booking.passengerId !== uid) {
      throw new HttpsError(
        "permission-denied",
        "Only the passenger may mark an individual booking completed."
      );
    }

    if (booking.status === "COMPLETED") {
      if (booking.passengerStatsCounted === true) {
        return { bookingId, status: "COMPLETED", alreadyCompleted: true };
      }
    } else if (booking.status !== "CONFIRMED") {
      throw new HttpsError(
        "failed-precondition",
        `Only CONFIRMED bookings can be completed (current status: ${booking.status}).`
      );
    }

    const tripRef = db.collection("trips").doc(booking.tripId);
    const passengerProfileRef = db.collection("public_profiles").doc(booking.passengerId);
    const actorUserRef = db.collection("users").doc(uid);

    const [tripSnap, profileSnap, actorUserSnap] = await Promise.all([
      tx.get(tripRef),
      tx.get(passengerProfileRef),
      tx.get(actorUserRef),
    ]);

    if (tripSnap.exists) {
      const trip = tripSnap.data();
      if (trip.status === "CANCELLED" || trip.cancellationStatus === "IN_PROGRESS") {
        throw new HttpsError("failed-precondition", "Cannot complete a booking on a cancelled trip.");
      }
      if (trip.completionStatus === "IN_PROGRESS") {
        throw new HttpsError(
          "failed-precondition",
          "Trip completion is currently in progress. Please retry in a moment."
        );
      }
    }

    const shouldIncrementPassenger = booking.passengerStatsCounted !== true;
    const updates = {
      status: "COMPLETED",
      awaitingParty: "NONE",
      completedBy: uid,
      passengerStatsCounted: true,
      updatedAt: FieldValue.serverTimestamp(),
    };
    if (!booking.completedAt) {
      updates.completedAt = FieldValue.serverTimestamp();
    }
    tx.update(bookingRef, updates);

    for (const lockId of getBookingLockIds(booking)) {
      tx.delete(db.collection("booking_locks").doc(lockId));
    }

    if (shouldIncrementPassenger && profileSnap.exists) {
      const currentCompleted =
        typeof profileSnap.data()?.completedJourneys === "number"
          ? profileSnap.data().completedJourneys
          : 0;
      tx.update(passengerProfileRef, {
        completedJourneys: currentCompleted + 1,
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    const actorName = safeName(actorUserSnap.data()?.fullName, booking.passengerName || "Passenger");
    tx.set(
      db
        .collection("users")
        .doc(booking.driverId)
        .collection("notifications")
        .doc(`notif_complete_booking_${bookingId}`),
      buildNotificationPayload({
        recipientId: booking.driverId,
        actorId: uid,
        type: "BOOKING_COMPLETED",
        title: "Passenger Marked Journey Completed",
        body: `${actorName} marked ${booking.pickupName} -> ${booking.destinationName} completed.`,
        bookingId,
        tripId: booking.tripId,
      })
    );

    return {
      bookingId,
      status: "COMPLETED",
      passengerStatsIncremented: shouldIncrementPassenger && profileSnap.exists,
    };
  });
}

/**
 * Flags a CONFIRMED booking as DISPUTED.
 * Strictly rejects COMPLETED bookings so recorded completion statistics remain consistent.
 */
async function disputeBooking(db, uid, data) {
  const bookingId = requireValidId(data?.bookingId, "bookingId");
  const reason = optionalTrimmedString(data?.reason, 200) || "Disputed by participant";
  const bookingRef = db.collection("bookings").doc(bookingId);

  return db.runTransaction(async (tx) => {
    const bookingSnap = await tx.get(bookingRef);
    if (!bookingSnap.exists) {
      throw new HttpsError("not-found", "Booking not found.");
    }
    const booking = bookingSnap.data();

    if (!Array.isArray(booking.participantUids) || !booking.participantUids.includes(uid)) {
      throw new HttpsError("permission-denied", "Only booking participants can flag a dispute.");
    }
    if (booking.status === "DISPUTED") {
      return { bookingId, status: "DISPUTED", alreadyDisputed: true };
    }
    if (booking.status === "COMPLETED") {
      throw new HttpsError(
        "failed-precondition",
        "Completed bookings cannot be marked disputed; please submit a Safety Report instead."
      );
    }
    if (booking.status !== "CONFIRMED") {
      throw new HttpsError(
        "failed-precondition",
        "Only confirmed bookings can be flagged as disputed."
      );
    }

    tx.update(bookingRef, {
      status: "DISPUTED",
      awaitingParty: "NONE",
      disputedBy: uid,
      disputeReason: reason,
      disputedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    for (const lockId of getBookingLockIds(booking)) {
      tx.delete(db.collection("booking_locks").doc(lockId));
    }

    return { bookingId, status: "DISPUTED" };
  });
}

module.exports = {
  getBookingLockIds,
  requestSeat,
  offerSeat,
  acceptBooking,
  confirmBooking,
  rejectBooking,
  cancelBooking,
  completeBooking,
  disputeBooking,
};

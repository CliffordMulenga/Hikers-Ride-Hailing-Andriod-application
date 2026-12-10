"use strict";

const { FieldValue, HttpsError } = require("../firebase");
const { MAX_BATCH_WRITES } = require("../config");
const { requireValidId, safeName, buildNotificationPayload } = require("../validators");
const { getBookingLockIds } = require("./bookingService");

/**
 * Cancels a passenger's ride request and cleans up any active pending offers.
 * Rejects cancellation if a booking for the request is already CONFIRMED.
 */
async function cancelRideRequest(db, uid, data) {
  const requestId = requireValidId(data?.requestId, "requestId");
  const reqRef = db.collection("ride_requests").doc(requestId);

  const stage1 = await db.runTransaction(async (tx) => {
    const [reqSnap, passengerSnap] = await Promise.all([
      tx.get(reqRef),
      tx.get(db.collection("users").doc(uid)),
    ]);
    if (!reqSnap.exists) {
      throw new HttpsError("not-found", "Ride request not found.");
    }
    const req = reqSnap.data();

    if (req.passengerId !== uid) {
      throw new HttpsError(
        "permission-denied",
        "Only the passenger who created this request can cancel it."
      );
    }
    if (req.status === "CANCELLED") {
      return {
        alreadyCancelled: true,
        passengerName: safeName(passengerSnap.data()?.fullName, req.passengerName || "Passenger"),
      };
    }
    if (req.status === "EXPIRED") {
      throw new HttpsError("failed-precondition", "This ride request has already expired.");
    }

    const confirmedQuery = db
      .collection("bookings")
      .where("rideRequestId", "==", requestId)
      .where("status", "==", "CONFIRMED")
      .limit(1);
    const confirmedSnap = await tx.get(confirmedQuery);
    if (!confirmedSnap.empty) {
      throw new HttpsError(
        "failed-precondition",
        "You have a confirmed booking on this ride request. Please cancel the booking first."
      );
    }

    tx.update(reqRef, {
      status: "CANCELLED",
      matchedBookingId: FieldValue.delete(),
      cancelledAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    return {
      alreadyCancelled: false,
      passengerName: safeName(passengerSnap.data()?.fullName, req.passengerName || "Passenger"),
    };
  });

  if (stage1.alreadyCancelled) {
    return { requestId, status: "CANCELLED", alreadyCancelled: true, cancelledOffersCount: 0 };
  }

  let cancelledOffersCount = 0;

  while (true) {
    const pendingOffersSnap = await db
      .collection("bookings")
      .where("rideRequestId", "==", requestId)
      .where("status", "in", ["PENDING_DRIVER", "PENDING_PASSENGER"])
      .limit(150)
      .get();

    if (pendingOffersSnap.empty) {
      break;
    }

    let batch = db.batch();
    let batchWrites = 0;

    for (const doc of pendingOffersSnap.docs) {
      const booking = doc.data();
      const lockIds = getBookingLockIds(booking);
      const opsForBooking = 2 + lockIds.length;

      if (batchWrites > 0 && batchWrites + opsForBooking > MAX_BATCH_WRITES) {
        await batch.commit();
        batch = db.batch();
        batchWrites = 0;
      }

      batch.update(doc.ref, {
        status: "CANCELLED",
        awaitingParty: "NONE",
        cancelledBy: uid,
        cancellationReason: "RIDE_REQUEST_CANCELLED",
        cancelledAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });

      const notifRef = db
        .collection("users")
        .doc(booking.driverId)
        .collection("notifications")
        .doc(`notif_req_cancel_${requestId}_${doc.id}`);
      batch.set(
        notifRef,
        buildNotificationPayload({
          recipientId: booking.driverId,
          actorId: uid,
          type: "BOOKING_CANCELLED",
          title: "Ride Request Cancelled",
          body: `${stage1.passengerName} cancelled their ride request (${booking.pickupName} -> ${booking.destinationName}).`,
          bookingId: doc.id,
          tripId: booking.tripId,
        })
      );

      for (const lockId of lockIds) {
        batch.delete(db.collection("booking_locks").doc(lockId));
      }

      batchWrites += opsForBooking;
      cancelledOffersCount += 1;
    }

    if (batchWrites > 0) {
      await batch.commit();
    }
  }

  return {
    requestId,
    status: "CANCELLED",
    alreadyCancelled: false,
    cancelledOffersCount,
  };
}

module.exports = {
  cancelRideRequest,
};

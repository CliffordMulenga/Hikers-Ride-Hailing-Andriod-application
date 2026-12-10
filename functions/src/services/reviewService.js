"use strict";

const { FieldValue, HttpsError } = require("../firebase");
const {
  requireValidId,
  requireIntInRange,
  optionalTrimmedString,
  safeName,
} = require("../validators");

/**
 * Submits a verified post-journey review for a COMPLETED booking.
 * Aggregates ONLY ratingTotal and ratingCount on public_profiles (never completedJourneys).
 */
async function submitReview(db, uid, data) {
  const bookingId = requireValidId(data?.bookingId, "bookingId");
  const rating = requireIntInRange(data?.rating, "rating", 1, 5);
  const comment = optionalTrimmedString(data?.comment, 400) || "";

  const bookingRef = db.collection("bookings").doc(bookingId);
  const reviewId = `rev_${bookingId}_${uid}`;
  const reviewRef = db.collection("reviews").doc(reviewId);
  const reviewerUserRef = db.collection("users").doc(uid);

  return db.runTransaction(async (tx) => {
    const [bookingSnap, existingReviewSnap, reviewerSnap] = await Promise.all([
      tx.get(bookingRef),
      tx.get(reviewRef),
      tx.get(reviewerUserRef),
    ]);

    if (!bookingSnap.exists) {
      throw new HttpsError("not-found", "Booking not found.");
    }
    const booking = bookingSnap.data();

    if (!Array.isArray(booking.participantUids) || !booking.participantUids.includes(uid)) {
      throw new HttpsError("permission-denied", "Only booking participants can submit a review.");
    }
    if (booking.status !== "COMPLETED") {
      throw new HttpsError(
        "failed-precondition",
        "Reviews can only be submitted after a booking is COMPLETED."
      );
    }
    if (existingReviewSnap.exists) {
      throw new HttpsError("already-exists", "You have already reviewed this booking.");
    }

    const isPassengerReviewing = uid === booking.passengerId;
    const revieweeId = isPassengerReviewing ? booking.driverId : booking.passengerId;
    const roleReviewed = isPassengerReviewing ? "DRIVER" : "PASSENGER";
    const revieweeProfileRef = db.collection("public_profiles").doc(revieweeId);
    const revieweeProfileSnap = await tx.get(revieweeProfileRef);

    const reviewerName = safeName(
      reviewerSnap.data()?.fullName,
      isPassengerReviewing ? booking.passengerName : booking.driverName
    );

    tx.set(reviewRef, {
      bookingId,
      reviewerId: uid,
      revieweeId,
      reviewerName,
      roleReviewed,
      rating,
      comment,
      publicVisible: true,
      createdAt: FieldValue.serverTimestamp(),
    });

    if (revieweeProfileSnap.exists) {
      const profile = revieweeProfileSnap.data() || {};
      const ratingTotal = typeof profile.ratingTotal === "number" ? profile.ratingTotal : 0;
      const ratingCount = typeof profile.ratingCount === "number" ? profile.ratingCount : 0;

      tx.update(revieweeProfileRef, {
        ratingTotal: ratingTotal + rating,
        ratingCount: ratingCount + 1,
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    return { reviewId, revieweeId, rating };
  });
}

module.exports = {
  submitReview,
};

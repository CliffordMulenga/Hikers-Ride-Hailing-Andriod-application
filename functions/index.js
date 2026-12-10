"use strict";

const { onCall } = require("firebase-functions/v2/https");
const { FUNCTIONS_REGION } = require("./src/config");
const { getDb } = require("./src/firebase");
const { requireAuth } = require("./src/validators");
const bookingService = require("./src/services/bookingService");
const tripService = require("./src/services/tripService");
const rideRequestService = require("./src/services/rideRequestService");
const reviewService = require("./src/services/reviewService");

function createCallable(handler) {
  return onCall({ region: FUNCTIONS_REGION }, async (request) => {
    const uid = requireAuth(request);
    const db = getDb();
    return handler(db, uid, request.data || {});
  });
}

exports.requestSeat = createCallable((db, uid, data) =>
  bookingService.requestSeat(db, uid, data)
);
exports.offerSeat = createCallable((db, uid, data) =>
  bookingService.offerSeat(db, uid, data)
);
exports.acceptBooking = createCallable((db, uid, data) =>
  bookingService.acceptBooking(db, uid, data)
);
exports.confirmBooking = createCallable((db, uid, data) =>
  bookingService.confirmBooking(db, uid, data)
);
exports.rejectBooking = createCallable((db, uid, data) =>
  bookingService.rejectBooking(db, uid, data)
);
exports.cancelBooking = createCallable((db, uid, data) =>
  bookingService.cancelBooking(db, uid, data)
);
exports.completeBooking = createCallable((db, uid, data) =>
  bookingService.completeBooking(db, uid, data)
);
exports.disputeBooking = createCallable((db, uid, data) =>
  bookingService.disputeBooking(db, uid, data)
);

exports.cancelTrip = createCallable((db, uid, data) =>
  tripService.cancelTrip(db, uid, data)
);
exports.completeTrip = createCallable((db, uid, data) =>
  tripService.completeTrip(db, uid, data)
);
exports.updateTripDetails = createCallable((db, uid, data) =>
  tripService.updateTripDetails(db, uid, data)
);

exports.cancelRideRequest = createCallable((db, uid, data) =>
  rideRequestService.cancelRideRequest(db, uid, data)
);

exports.submitReview = createCallable((db, uid, data) =>
  reviewService.submitReview(db, uid, data)
);

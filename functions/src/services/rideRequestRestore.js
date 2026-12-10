"use strict";

const { FieldValue } = require("../firebase");

/**
 * Computes the safe conditional update for a Flow B RideRequest when a linked
 * booking is rejected, cancelled, or expires.
 *
 * Prevents stale bookings from overwriting a newer booking's match and never
 * resurrects a CANCELLED or EXPIRED request.
 */
function computeRideRequestRestoreUpdate(reqData, bookingId, nowMs) {
  if (!reqData) return null;
  if (reqData.status !== "MATCHED") return null;
  if (reqData.matchedBookingId !== bookingId) return null;

  const expiresAt = typeof reqData.expiresAtMillis === "number" ? reqData.expiresAtMillis : 0;
  const nextStatus = expiresAt > nowMs ? "OPEN" : "EXPIRED";

  return {
    status: nextStatus,
    matchedBookingId: FieldValue.delete(),
    updatedAt: FieldValue.serverTimestamp(),
  };
}

module.exports = {
  computeRideRequestRestoreUpdate,
};

"use strict";

/**
 * Centralized backend configuration constants.
 * FUNCTIONS_REGION remains configurable until live Firestore DB location is confirmed in Firebase Console.
 */
const DATABASE_ID =
  process.env.HIKERS_FIRESTORE_DATABASE_ID ||
  "ai-studio-android-hikers-1e76b7d8-3e4f-4640-80e7-4ba5fc53bf07";

const FUNCTIONS_REGION = process.env.HIKERS_FUNCTIONS_REGION || "europe-west1";

const RESERVATION_HOLD_MILLIS = 30 * 60 * 1000;

// Keep comfortably under Firestore's 500-operation commit limit.
const MAX_BATCH_WRITES = 400;
const MAX_TX_BOOKINGS_PER_CHUNK = 75;

module.exports = {
  DATABASE_ID,
  FUNCTIONS_REGION,
  RESERVATION_HOLD_MILLIS,
  MAX_BATCH_WRITES,
  MAX_TX_BOOKINGS_PER_CHUNK,
};

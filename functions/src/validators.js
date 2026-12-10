"use strict";

const crypto = require("node:crypto");
const { HttpsError, FieldValue } = require("./firebase");

const VALID_ID_REGEX = /^[a-zA-Z0-9_-]{1,128}$/;
const ISO_DATE_REGEX = /^\d{4}-\d{2}-\d{2}$/;
const TIME_24H_REGEX = /^([01]\d|2[0-3]):[0-5]\d$/;

function newId(prefix) {
  return `${prefix}_${crypto.randomUUID().replace(/-/g, "").slice(0, 16)}`;
}

function requireAuth(request) {
  const uid = request?.auth?.uid;
  if (typeof uid !== "string" || uid.trim().length === 0) {
    throw new HttpsError("unauthenticated", "Authentication is required.");
  }
  return uid;
}

function requireValidId(value, fieldName) {
  if (typeof value !== "string" || !VALID_ID_REGEX.test(value.trim())) {
    throw new HttpsError("invalid-argument", `Invalid ${fieldName}.`);
  }
  return value.trim();
}

function requireNonEmptyString(value, fieldName, maxLength) {
  if (typeof value !== "string") {
    throw new HttpsError("invalid-argument", `${fieldName} must be a string.`);
  }
  const trimmed = value.trim();
  if (trimmed.length === 0 || trimmed.length > maxLength) {
    throw new HttpsError(
      "invalid-argument",
      `${fieldName} must be 1 to ${maxLength} characters.`
    );
  }
  return trimmed;
}

function optionalTrimmedString(value, maxLength) {
  if (value === undefined || value === null) return null;
  if (typeof value !== "string") {
    throw new HttpsError("invalid-argument", "Optional text field must be a string.");
  }
  const trimmed = value.trim();
  if (trimmed.length === 0) return null;
  return trimmed.slice(0, maxLength);
}

function requireIntInRange(value, fieldName, min, max) {
  if (typeof value !== "number" || !Number.isInteger(value) || value < min || value > max) {
    throw new HttpsError(
      "invalid-argument",
      `${fieldName} must be an integer between ${min} and ${max}.`
    );
  }
  return value;
}

function requireIsoDate(value, fieldName = "departureDate") {
  if (typeof value !== "string" || !ISO_DATE_REGEX.test(value.trim())) {
    throw new HttpsError("invalid-argument", `${fieldName} must use YYYY-MM-DD format.`);
  }
  return value.trim();
}

function requireTime24h(value, fieldName = "departureTime") {
  if (typeof value !== "string" || !TIME_24H_REGEX.test(value.trim())) {
    throw new HttpsError("invalid-argument", `${fieldName} must use HH:mm 24-hour format.`);
  }
  return value.trim();
}

function safeName(value, fallback) {
  if (typeof value === "string" && value.trim().length > 0) {
    return value.trim().slice(0, 80);
  }
  return fallback;
}

/**
 * Explicit trip readiness check:
 * Rejects whenever status !== 'ACTIVE', cancellationStatus === 'IN_PROGRESS',
 * or completionStatus === 'IN_PROGRESS'.
 * Values of 'NONE' or absent do NOT block operations.
 */
function assertTripAcceptingOperations(tripData) {
  if (!tripData) {
    throw new HttpsError("not-found", "Trip not found.");
  }
  if (tripData.status !== "ACTIVE") {
    throw new HttpsError("failed-precondition", "This trip is no longer active.");
  }
  if (tripData.cancellationStatus === "IN_PROGRESS") {
    throw new HttpsError("failed-precondition", "This trip is currently being cancelled.");
  }
  if (tripData.completionStatus === "IN_PROGRESS") {
    throw new HttpsError("failed-precondition", "This trip is currently being completed.");
  }
}

function tripPassengerLockId(tripId, passengerId) {
  return `lock_trip_${tripId}_pax_${passengerId}`;
}

function rideRequestTripLockId(rideRequestId, tripId) {
  return `lock_req_${rideRequestId}_trip_${tripId}`;
}

async function verifyPhoneOnFile(tx, db, uid, roleLabel) {
  const userRef = db.collection("users").doc(uid);
  const userSnap = await tx.get(userRef);
  if (!userSnap.exists) {
    throw new HttpsError(
      "failed-precondition",
      `Please complete your profile before ${roleLabel}.`
    );
  }
  const userData = userSnap.data() || {};
  const phone = typeof userData.phoneNumber === "string" ? userData.phoneNumber.trim() : "";
  if (phone.length < 7) {
    throw new HttpsError(
      "failed-precondition",
      "Please add your phone number in Profile before continuing."
    );
  }
  return {
    uid,
    fullName: safeName(userData.fullName, "Hikers User"),
    phoneNumber: phone.slice(0, 20),
  };
}

async function assertNotBlocked(tx, db, uidA, uidB) {
  const blockABRef = db.collection("users").doc(uidA).collection("blocks").doc(uidB);
  const blockBARef = db.collection("users").doc(uidB).collection("blocks").doc(uidA);
  const [blockAB, blockBA] = await Promise.all([tx.get(blockABRef), tx.get(blockBARef)]);
  if (blockAB.exists || blockBA.exists) {
    throw new HttpsError(
      "permission-denied",
      "Cannot create a booking because one participant has blocked the other."
    );
  }
}

function buildContactPayload({ bookingId, ownerId, displayName, phoneNumber, participantUids }) {
  return {
    bookingId,
    ownerId,
    displayName: safeName(displayName, "Hikers User"),
    phoneNumber: String(phoneNumber || "").slice(0, 20),
    participantUids,
    updatedAt: FieldValue.serverTimestamp(),
  };
}

function buildNotificationPayload({
  recipientId,
  actorId,
  type,
  title,
  body,
  bookingId = null,
  tripId = null,
}) {
  const payload = {
    recipientId,
    actorId,
    type,
    title: String(title).slice(0, 100),
    body: String(body).slice(0, 300),
    readFlag: false,
    createdAt: FieldValue.serverTimestamp(),
  };
  if (bookingId) payload.bookingId = bookingId;
  if (tripId) payload.tripId = tripId;
  return payload;
}

module.exports = {
  newId,
  requireAuth,
  requireValidId,
  requireNonEmptyString,
  optionalTrimmedString,
  requireIntInRange,
  requireIsoDate,
  requireTime24h,
  safeName,
  assertTripAcceptingOperations,
  tripPassengerLockId,
  rideRequestTripLockId,
  verifyPhoneOnFile,
  assertNotBlocked,
  buildContactPayload,
  buildNotificationPayload,
};

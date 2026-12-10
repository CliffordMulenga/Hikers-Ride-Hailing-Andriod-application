"use strict";

const { initializeApp, getApps, getApp } = require("firebase-admin/app");
const { getFirestore, FieldValue, Timestamp } = require("firebase-admin/firestore");
const { HttpsError } = require("firebase-functions/v2/https");
const { DATABASE_ID } = require("./config");

function getOrInitAdminApp() {
  if (getApps().length > 0) {
    return getApp();
  }
  const projectId =
    process.env.GCLOUD_PROJECT ||
    process.env.GOOGLE_CLOUD_PROJECT ||
    undefined;
  return projectId ? initializeApp({ projectId }) : initializeApp();
}

/**
 * Returns the Firestore Admin instance bound strictly to the named Hikers database.
 * Note: In firebase-admin@14.5.1, getFirestore(app, databaseId) is marked @beta in TS declarations
 * and delegates to @google-cloud/firestore with options.databaseId.
 * Never falls back silently to (default).
 */
function getDb(databaseId = DATABASE_ID) {
  if (typeof databaseId !== "string" || databaseId.trim().length === 0) {
    throw new Error("Hikers backend requires an explicit non-empty named Firestore databaseId.");
  }
  const trimmed = databaseId.trim();
  if (trimmed === "(default)") {
    throw new Error("Refusing to bind Hikers backend to '(default)' database.");
  }

  const app = getOrInitAdminApp();
  const db = getFirestore(app, trimmed);

  if (!db || db.databaseId !== trimmed) {
    throw new Error(
      `Firestore named-database mismatch: expected '${trimmed}', got '${db && db.databaseId}'.`
    );
  }
  return db;
}

module.exports = {
  getDb,
  FieldValue,
  Timestamp,
  HttpsError,
};

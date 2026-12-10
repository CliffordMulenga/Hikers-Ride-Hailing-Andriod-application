const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = (() => {
  try {
    return require("@firebase/rules-unit-testing");
  } catch {
    return require("/usr/local/lib/node_modules/@firebase/rules-unit-testing");
  }
})();
const {
  getFirestore: getClientFirestore,
  connectFirestoreEmulator,
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  collection,
  query,
  where,
  getDocs,
} = require("/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules/firebase/firestore");
const path = require("node:path");
const {
  initializeApp: initializeAdminApp,
  getApps: getAdminApps,
  deleteApp: deleteAdminApp,
} = require(require.resolve("firebase-admin/app", {
  paths: [__dirname, path.join(__dirname, "functions")],
}));
const {
  getFirestore: getAdminFirestore,
} = require(require.resolve("firebase-admin/firestore", {
  paths: [__dirname, path.join(__dirname, "functions")],
}));
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");

const PROJECT_ID = process.env.GCP_PROJECT || "demo-hikers-rules";
const DATABASE_ID = "ai-studio-android-hikers-1e76b7d8-3e4f-4640-80e7-4ba5fc53bf07";
const DRIVER_UID = "driver_mwansa_01";
const PASSENGER_UID = "passenger_chanda_02";
const INTRUDER_UID = "intruder_bwalya_03";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);
process.env.FIRESTORE_EMULATOR_HOST = `${emulatorHost}:${emulatorPort}`;

let testEnv;
let adminApp;
let adminDb;

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

async function loadNamedDbRules(rules) {
  const resp = await fetch(
    `http://${emulatorHost}:${emulatorPort}/emulator/v1/projects/${PROJECT_ID}/databases/${DATABASE_ID}:securityRules`,
    {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ rules: { files: [{ name: "firestore.rules", content: rules }] } }),
    }
  );
  if (!resp.ok) {
    throw new Error(`Failed to load named DB rules: ${await resp.text()}`);
  }
  const body = await resp.json().catch(() => ({}));
  if (Array.isArray(body.issues) && body.issues.some((i) => i.severity === "ERROR")) {
    throw new Error(`Firestore rules compile errors: ${JSON.stringify(body.issues)}`);
  }
}

async function clearNamedDb() {
  const resp = await fetch(
    `http://${emulatorHost}:${emulatorPort}/emulator/v1/projects/${PROJECT_ID}/databases/${DATABASE_ID}/documents`,
    { method: "DELETE" }
  );
  if (!resp.ok) {
    throw new Error(`Failed to clear named DB: ${await resp.text()}`);
  }
}

function namedClientDb(uid) {
  const ctx = uid ? testEnv.authenticatedContext(uid) : testEnv.unauthenticatedContext();
  const app = ctx.firestore().app;
  const db = getClientFirestore(app, DATABASE_ID);
  if (uid) {
    connectFirestoreEmulator(db, emulatorHost, emulatorPort, {
      mockUserToken: { user_id: uid, sub: uid, firebase: { sign_in_provider: "google.com" } },
    });
  } else {
    connectFirestoreEmulator(db, emulatorHost, emulatorPort);
  }
  return db;
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
  await loadNamedDbRules(rules);

  adminApp =
    getAdminApps().find((a) => a.name === "rules-seed-app") ||
    initializeAdminApp({ projectId: PROJECT_ID }, "rules-seed-app");
  adminDb = getAdminFirestore(adminApp, DATABASE_ID);
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
  if (adminApp) await deleteAdminApp(adminApp);
});

beforeEach(async () => {
  await clearNamedDb();
});

test("Unauthenticated users are denied across all collections on named database", async () => {
  const unauthDb = namedClientDb(null);
  await assertFails(getDoc(doc(unauthDb, "users", DRIVER_UID)));
  await assertFails(getDocs(query(collection(unauthDb, "trips"), where("status", "==", "ACTIVE"))));
  await assertFails(
    getDocs(query(collection(unauthDb, "ride_requests"), where("status", "==", "OPEN")))
  );
  await assertFails(
    getDocs(
      query(
        collection(unauthDb, "bookings"),
        where("participantUids", "array-contains", DRIVER_UID)
      )
    )
  );
  await assertFails(getDocs(query(collection(unauthDb, "vehicles"), where("driverId", "==", DRIVER_UID))));
});

test("UserAccount & PublicProfile: owner isolation, no phoneVerified self-set, no counter tampering", async () => {
  const driverDb = namedClientDb(DRIVER_UID);
  const passengerDb = namedClientDb(PASSENGER_UID);
  const ts = pastDate(5000);

  await assertSucceeds(
    setDoc(doc(driverDb, "users", DRIVER_UID), {
      userId: DRIVER_UID,
      fullName: "Mwansa Phiri",
      email: "mwansa@example.com",
      phoneNumber: "+260977112233",
      phoneVerified: false,
      preferredMode: "DRIVER",
      homeTownId: "lusaka",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject setting phoneVerified = true
  await assertFails(
    updateDoc(doc(driverDb, "users", DRIVER_UID), {
      phoneVerified: true,
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user read of private user doc must fail
  await assertFails(getDoc(doc(passengerDb, "users", DRIVER_UID)));

  // Public profile create succeeds at 0 stats
  await assertSucceeds(
    setDoc(doc(driverDb, "public_profiles", DRIVER_UID), {
      userId: DRIVER_UID,
      displayName: "Mwansa Phiri",
      hasPhoneOnFile: true,
      ratingTotal: 0,
      ratingCount: 0,
      completedJourneys: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Neither owner nor another user may mutate ratingTotal, ratingCount, or completedJourneys
  await assertFails(
    updateDoc(doc(driverDb, "public_profiles", DRIVER_UID), {
      completedJourneys: 10,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    updateDoc(doc(passengerDb, "public_profiles", DRIVER_UID), {
      ratingTotal: 5,
      ratingCount: 1,
      completedJourneys: 1,
      updatedAt: pastDate(1000),
    })
  );

  // Owner can update allowed display fields only
  await assertSucceeds(
    updateDoc(doc(driverDb, "public_profiles", DRIVER_UID), {
      bio: "Lusaka - Ndola weekly driver",
      updatedAt: pastDate(500),
    })
  );

  await assertSucceeds(getDoc(doc(passengerDb, "public_profiles", DRIVER_UID)));
  await assertFails(getDocs(collection(passengerDb, "public_profiles")));
});

test("Notifications: direct client creation is blocked; recipient can read, mark readFlag, and delete", async () => {
  const driverDb = namedClientDb(DRIVER_UID);
  const passengerDb = namedClientDb(PASSENGER_UID);
  const ts = pastDate(4000);

  // Client cannot forge notification for another user OR self
  await assertFails(
    setDoc(doc(passengerDb, "users", DRIVER_UID, "notifications", "notif_forged"), {
      recipientId: DRIVER_UID,
      actorId: PASSENGER_UID,
      type: "NEW_BOOKING_REQUEST",
      title: "Fake Request",
      body: "Forged client notification",
      readFlag: false,
      createdAt: ts,
    })
  );
  await assertFails(
    setDoc(doc(driverDb, "users", DRIVER_UID, "notifications", "notif_self"), {
      recipientId: DRIVER_UID,
      actorId: DRIVER_UID,
      type: "BOOKING_CONFIRMED",
      title: "Self Alert",
      body: "Self notification",
      readFlag: false,
      createdAt: ts,
    })
  );

  // Seed notification via Admin SDK
  await adminDb
    .collection("users")
    .doc(DRIVER_UID)
    .collection("notifications")
    .doc("notif_valid_1")
    .set({
      recipientId: DRIVER_UID,
      actorId: PASSENGER_UID,
      type: "NEW_BOOKING_REQUEST",
      title: "New Request",
      body: "Chanda requested 1 seat.",
      readFlag: false,
      createdAt: ts,
    });

  // Intruder/passenger cannot read or update driver's notification
  await assertFails(getDoc(doc(passengerDb, "users", DRIVER_UID, "notifications", "notif_valid_1")));

  // Driver can read, update readFlag only, and delete
  await assertSucceeds(getDoc(doc(driverDb, "users", DRIVER_UID, "notifications", "notif_valid_1")));
  await assertSucceeds(
    updateDoc(doc(driverDb, "users", DRIVER_UID, "notifications", "notif_valid_1"), {
      readFlag: true,
    })
  );
  await assertFails(
    updateDoc(doc(driverDb, "users", DRIVER_UID, "notifications", "notif_valid_1"), {
      title: "Tampered",
    })
  );
  await assertSucceeds(deleteDoc(doc(driverDb, "users", DRIVER_UID, "notifications", "notif_valid_1")));
});

test("Trips: driver can publish ACTIVE trip, but direct client updates/cancellations/seat edits are denied", async () => {
  const driverDb = namedClientDb(DRIVER_UID);
  const passengerDb = namedClientDb(PASSENGER_UID);
  const ts = pastDate(5000);

  await assertSucceeds(
    setDoc(doc(driverDb, "vehicles", "veh_01"), {
      driverId: DRIVER_UID,
      registrationNumber: "BAD 4821 ZM",
      make: "Toyota",
      model: "Corolla",
      color: "Silver",
      vehicleType: "SEDAN",
      passengerCapacity: 4,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    setDoc(doc(driverDb, "trips", "trip_01"), {
      driverId: DRIVER_UID,
      driverName: "Mwansa Phiri",
      driverHasPhone: true,
      driverRatingAvg: 0,
      driverRatingCount: 0,
      vehicleId: "veh_01",
      vehicleSummary: "Silver Toyota Corolla · BAD 4821 ZM",
      originId: "lusaka",
      originName: "Lusaka",
      destinationId: "ndola",
      destinationName: "Ndola",
      stopIds: ["lusaka", "kabwe", "ndola"],
      stopNames: ["Lusaka", "Kabwe", "Ndola"],
      departureDate: "2026-12-10",
      departureTime: "07:30",
      totalSeats: 3,
      availableSeats: 3,
      pricePerSeatZmw: 220,
      smokingAllowed: false,
      petsAllowed: false,
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Neither passenger nor driver may directly mutate availableSeats or status on Firestore
  await assertFails(
    updateDoc(doc(passengerDb, "trips", "trip_01"), {
      availableSeats: 0,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    updateDoc(doc(driverDb, "trips", "trip_01"), {
      status: "CANCELLED",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    updateDoc(doc(driverDb, "trips", "trip_01"), {
      pricePerSeatZmw: 300,
      updatedAt: pastDate(1000),
    })
  );
});

test("RideRequests: client edits allowed only while OPEN; protected statuses MATCHED/EXPIRED/CANCELLED and matchedBookingId denied", async () => {
  const passengerDb = namedClientDb(PASSENGER_UID);
  const ts = pastDate(5000);

  await assertSucceeds(
    setDoc(doc(passengerDb, "ride_requests", "req_01"), {
      passengerId: PASSENGER_UID,
      passengerName: "Chanda Banda",
      passengerHasPhone: true,
      pickupId: "lusaka",
      pickupName: "Lusaka",
      destinationId: "kitwe",
      destinationName: "Kitwe",
      travelDate: "2026-12-12",
      departurePreference: "SCHEDULED",
      preferredTime: "08:00",
      seatsNeeded: 1,
      status: "OPEN",
      expiresAtMillis: Date.now() + 3600000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Editing open request details succeeds while keeping status OPEN
  await assertSucceeds(
    updateDoc(doc(passengerDb, "ride_requests", "req_01"), {
      seatsNeeded: 2,
      updatedAt: pastDate(1000),
    })
  );

  // Client cannot set status to MATCHED, EXPIRED, CANCELLED, or set matchedBookingId
  await assertFails(
    updateDoc(doc(passengerDb, "ride_requests", "req_01"), {
      status: "MATCHED",
      updatedAt: pastDate(800),
    })
  );
  await assertFails(
    updateDoc(doc(passengerDb, "ride_requests", "req_01"), {
      status: "EXPIRED",
      updatedAt: pastDate(800),
    })
  );
  await assertFails(
    updateDoc(doc(passengerDb, "ride_requests", "req_01"), {
      status: "CANCELLED",
      updatedAt: pastDate(800),
    })
  );
  await assertFails(
    updateDoc(doc(passengerDb, "ride_requests", "req_01"), {
      matchedBookingId: "book_fake",
      updatedAt: pastDate(800),
    })
  );

  // Once backend marks req_01 MATCHED, client cannot reopen it to OPEN
  await adminDb.collection("ride_requests").doc("req_01").update({
    status: "MATCHED",
    matchedBookingId: "book_real",
  });
  await assertFails(
    updateDoc(doc(passengerDb, "ride_requests", "req_01"), {
      status: "OPEN",
      updatedAt: pastDate(500),
    })
  );
});

test("Bookings, Locks, Contacts & Reviews: client writes denied; contacts gated behind CONFIRMED/COMPLETED", async () => {
  const driverDb = namedClientDb(DRIVER_UID);
  const passengerDb = namedClientDb(PASSENGER_UID);
  const intruderDb = namedClientDb(INTRUDER_UID);
  const ts = pastDate(8000);

  // Client cannot directly create booking, booking_lock, contact, or review
  await assertFails(
    setDoc(doc(passengerDb, "bookings", "book_client"), {
      tripId: "trip_01",
      driverId: DRIVER_UID,
      passengerId: PASSENGER_UID,
      participantUids: [DRIVER_UID, PASSENGER_UID],
      status: "CONFIRMED",
    })
  );
  await assertFails(
    setDoc(doc(passengerDb, "booking_locks", "lock_1"), { bookingId: "book_client" })
  );
  await assertFails(
    setDoc(doc(passengerDb, "reviews", "rev_client"), {
      bookingId: "book_client",
      reviewerId: PASSENGER_UID,
      revieweeId: DRIVER_UID,
      rating: 5,
    })
  );

  // Admin seeds a PENDING_DRIVER booking and both contacts
  await adminDb.collection("bookings").doc("book_01").set({
    tripId: "trip_01",
    driverId: DRIVER_UID,
    driverName: "Mwansa Phiri",
    passengerId: PASSENGER_UID,
    passengerName: "Chanda Banda",
    participantUids: [DRIVER_UID, PASSENGER_UID],
    pickupId: "lusaka",
    pickupName: "Lusaka",
    destinationId: "ndola",
    destinationName: "Ndola",
    departureDate: "2026-12-10",
    departureTime: "07:30",
    vehicleSummary: "Silver Toyota Corolla",
    seatsReserved: 1,
    pricePerSeatZmw: 220,
    initiatedBy: "PASSENGER",
    awaitingParty: "DRIVER",
    status: "PENDING_DRIVER",
    reservationExpiresAtMillis: Date.now() + 900000,
    createdAt: ts,
    updatedAt: ts,
  });
  await adminDb.collection("bookings").doc("book_01").collection("contacts").doc(DRIVER_UID).set({
    bookingId: "book_01",
    ownerId: DRIVER_UID,
    displayName: "Mwansa Phiri",
    phoneNumber: "+260977112233",
    participantUids: [DRIVER_UID, PASSENGER_UID],
    updatedAt: ts,
  });

  // Passenger cannot read driver's contact before CONFIRMED
  await assertFails(
    getDoc(doc(passengerDb, "bookings", "book_01", "contacts", DRIVER_UID))
  );
  // Client cannot update booking status directly
  await assertFails(
    updateDoc(doc(passengerDb, "bookings", "book_01"), { status: "CONFIRMED" })
  );
  // Client cannot write contact directly
  await assertFails(
    setDoc(doc(passengerDb, "bookings", "book_01", "contacts", PASSENGER_UID), {
      bookingId: "book_01",
      ownerId: PASSENGER_UID,
      displayName: "Fake",
      phoneNumber: "+260999999999",
      participantUids: [DRIVER_UID, PASSENGER_UID],
      updatedAt: ts,
    })
  );

  // Admin transitions booking to CONFIRMED -> passenger can now read driver's contact, intruder still denied
  await adminDb.collection("bookings").doc("book_01").update({ status: "CONFIRMED", awaitingParty: "NONE" });
  await assertSucceeds(
    getDoc(doc(passengerDb, "bookings", "book_01", "contacts", DRIVER_UID))
  );
  await assertFails(
    getDoc(doc(intruderDb, "bookings", "book_01", "contacts", DRIVER_UID))
  );
  await assertFails(getDoc(doc(intruderDb, "bookings", "book_01")));

  // Participant reads public reviews ok; client review write still denied
  await assertSucceeds(getDoc(doc(driverDb, "bookings", "book_01")));
  await assertFails(
    setDoc(doc(passengerDb, "reviews", "rev_01"), {
      bookingId: "book_01",
      reviewerId: PASSENGER_UID,
      revieweeId: DRIVER_UID,
      reviewerName: "Chanda Banda",
      roleReviewed: "DRIVER",
      rating: 5,
      comment: "Bypass",
      publicVisible: true,
      createdAt: ts,
    })
  );
});

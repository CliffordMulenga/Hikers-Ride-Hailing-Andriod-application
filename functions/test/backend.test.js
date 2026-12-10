"use strict";

const { test, before, beforeEach, after } = require("node:test");
const assert = require("node:assert/strict");
const { deleteApp, getApps } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");

const { DATABASE_ID } = require("../src/config");
const { getDb, FieldValue } = require("../src/firebase");
const bookingService = require("../src/services/bookingService");
const tripService = require("../src/services/tripService");
const rideRequestService = require("../src/services/rideRequestService");
const reviewService = require("../src/services/reviewService");

const PROJECT_ID = process.env.GCLOUD_PROJECT || "demo-hikers-backend";
process.env.GCLOUD_PROJECT = PROJECT_ID;
process.env.FIRESTORE_EMULATOR_HOST = process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085";

const [EMULATOR_HOST, EMULATOR_PORT] = process.env.FIRESTORE_EMULATOR_HOST.split(":");

let db;
let defaultDb;

async function clearNamedDatabase() {
  const resp = await fetch(
    `http://${EMULATOR_HOST}:${EMULATOR_PORT}/emulator/v1/projects/${PROJECT_ID}/databases/${DATABASE_ID}/documents`,
    { method: "DELETE" }
  );
  if (!resp.ok) {
    throw new Error(`Failed to clear emulator named DB: ${await resp.text()}`);
  }
}

async function seedUser(uid, { fullName, phoneNumber = "+260977000111", preferredMode = "PASSENGER" }) {
  const now = FieldValue.serverTimestamp();
  await db.collection("users").doc(uid).set({
    userId: uid,
    fullName,
    phoneNumber,
    phoneVerified: false,
    preferredMode,
    createdAt: now,
    updatedAt: now,
  });
  await db.collection("public_profiles").doc(uid).set({
    userId: uid,
    displayName: fullName,
    hasPhoneOnFile: phoneNumber.length > 0,
    ratingTotal: 0,
    ratingCount: 0,
    completedJourneys: 0,
    createdAt: now,
    updatedAt: now,
  });
}

async function seedTrip(tripId, driverId, { totalSeats = 3, availableSeats = 3, cancellationStatus, completionStatus } = {}) {
  const now = FieldValue.serverTimestamp();
  const payload = {
    driverId,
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
    stopIds: ["lusaka", "kabwe", "kapiri_mposhi", "ndola"],
    stopNames: ["Lusaka", "Kabwe", "Kapiri Mposhi", "Ndola"],
    departureDate: "2026-12-15",
    departureTime: "07:00",
    totalSeats,
    availableSeats,
    pricePerSeatZmw: 220,
    smokingAllowed: false,
    petsAllowed: false,
    status: "ACTIVE",
    createdAt: now,
    updatedAt: now,
  };
  if (cancellationStatus !== undefined) payload.cancellationStatus = cancellationStatus;
  if (completionStatus !== undefined) payload.completionStatus = completionStatus;
  await db.collection("trips").doc(tripId).set(payload);
}

async function seedRideRequest(requestId, passengerId, { seatsNeeded = 1, status = "OPEN", expiresAtMillis = Date.now() + 3600_000, matchedBookingId } = {}) {
  const now = FieldValue.serverTimestamp();
  const payload = {
    passengerId,
    passengerName: "Chanda Banda",
    passengerHasPhone: true,
    pickupId: "kabwe",
    pickupName: "Kabwe",
    destinationId: "ndola",
    destinationName: "Ndola",
    travelDate: "2026-12-15",
    departurePreference: "SCHEDULED",
    preferredTime: "08:30",
    seatsNeeded,
    status,
    expiresAtMillis,
    createdAt: now,
    updatedAt: now,
  };
  if (matchedBookingId) payload.matchedBookingId = matchedBookingId;
  await db.collection("ride_requests").doc(requestId).set(payload);
}

before(async () => {
  db = getDb(DATABASE_ID);
  defaultDb = getFirestore(getApps()[0], "(default)");
});

beforeEach(async () => {
  await clearNamedDatabase();
});

after(async () => {
  for (const app of getApps()) {
    await deleteApp(app);
  }
});

test("Named Firestore database startup guard and emulator isolation", async () => {
  assert.throws(() => getDb(""), /non-empty/);
  assert.throws(() => getDb("(default)"), /default/);
  assert.equal(db.databaseId, DATABASE_ID);

  await seedUser("driver_iso", { fullName: "Isolation Driver", preferredMode: "DRIVER" });
  const namedSnap = await db.collection("users").doc("driver_iso").get();
  const defaultSnap = await defaultDb.collection("users").doc("driver_iso").get();

  assert.equal(namedSnap.exists, true);
  assert.equal(defaultSnap.exists, false);
});

test("Flow A lifecycle, phoneVerified preservation, duplicate rejection, and contact sync", async () => {
  await seedUser("driver_1", { fullName: "Mwansa Phiri", phoneNumber: "+260977111111", preferredMode: "DRIVER" });
  await seedUser("pax_1", { fullName: "Chanda Banda", phoneNumber: "+260966222222" });
  await seedTrip("trip_a", "driver_1", { totalSeats: 3, availableSeats: 3, cancellationStatus: "NONE", completionStatus: "NONE" });

  // cancellationStatus: NONE and completionStatus: NONE must NOT block requestSeat
  const reqRes = await bookingService.requestSeat(db, "pax_1", {
    tripId: "trip_a",
    pickupId: "lusaka",
    pickupName: "Lusaka",
    destinationId: "ndola",
    destinationName: "Ndola",
    seatsRequested: 2,
    notes: "2 bags",
  });
  assert.equal(reqRes.status, "PENDING_DRIVER");

  // Duplicate seat request on same trip by same passenger is rejected
  await assert.rejects(
    () =>
      bookingService.requestSeat(db, "pax_1", {
        tripId: "trip_a",
        pickupId: "lusaka",
        pickupName: "Lusaka",
        destinationId: "ndola",
        destinationName: "Ndola",
        seatsRequested: 1,
      }),
    (err) => err.code === "already-exists"
  );

  // Wrong party cannot accept
  await assert.rejects(
    () => bookingService.acceptBooking(db, "pax_1", { bookingId: reqRes.bookingId }),
    (err) => err.code === "permission-denied"
  );

  const acceptRes = await bookingService.acceptBooking(db, "driver_1", { bookingId: reqRes.bookingId });
  assert.equal(acceptRes.status, "PENDING_PASSENGER");

  const confirmRes = await bookingService.confirmBooking(db, "pax_1", { bookingId: reqRes.bookingId });
  assert.equal(confirmRes.status, "CONFIRMED");

  const tripSnap = await db.collection("trips").doc("trip_a").get();
  assert.equal(tripSnap.data().availableSeats, 1);

  // Contacts populated from private users/{uid} docs, and phoneVerified stayed false
  const driverContact = await db.collection("bookings").doc(reqRes.bookingId).collection("contacts").doc("driver_1").get();
  const paxContact = await db.collection("bookings").doc(reqRes.bookingId).collection("contacts").doc("pax_1").get();
  assert.equal(driverContact.data().phoneNumber, "+260977111111");
  assert.equal(paxContact.data().phoneNumber, "+260966222222");

  const paxUser = await db.collection("users").doc("pax_1").get();
  assert.equal(paxUser.data().phoneVerified, false);
});

test("Concurrent confirmBooking race prevents seat overbooking", async () => {
  await seedUser("driver_race", { fullName: "Driver Race", preferredMode: "DRIVER" });
  await seedUser("pax_r1", { fullName: "Pax One", phoneNumber: "+260977000001" });
  await seedUser("pax_r2", { fullName: "Pax Two", phoneNumber: "+260977000002" });
  await seedTrip("trip_race", "driver_race", { totalSeats: 1, availableSeats: 1 });

  const b1 = await bookingService.requestSeat(db, "pax_r1", {
    tripId: "trip_race",
    pickupId: "lusaka",
    pickupName: "Lusaka",
    destinationId: "ndola",
    destinationName: "Ndola",
    seatsRequested: 1,
  });
  const b2 = await bookingService.requestSeat(db, "pax_r2", {
    tripId: "trip_race",
    pickupId: "lusaka",
    pickupName: "Lusaka",
    destinationId: "ndola",
    destinationName: "Ndola",
    seatsRequested: 1,
  });

  await bookingService.acceptBooking(db, "driver_race", { bookingId: b1.bookingId });
  await bookingService.acceptBooking(db, "driver_race", { bookingId: b2.bookingId });

  const results = await Promise.allSettled([
    bookingService.confirmBooking(db, "pax_r1", { bookingId: b1.bookingId }),
    bookingService.confirmBooking(db, "pax_r2", { bookingId: b2.bookingId }),
  ]);

  const fulfilled = results.filter((r) => r.status === "fulfilled");
  const rejected = results.filter((r) => r.status === "rejected");
  assert.equal(fulfilled.length, 1);
  assert.equal(rejected.length, 1);
  assert.equal(rejected[0].reason.code, "failed-precondition");

  const tripSnap = await db.collection("trips").doc("trip_race").get();
  assert.equal(tripSnap.data().availableSeats, 0);
});

test("Booking vs Trip completion semantics: multi-passenger once-per-trip driver stat, passenger once-per-booking, retries, and dispute rules", async () => {
  await seedUser("driver_comp", { fullName: "Driver Comp", preferredMode: "DRIVER" });
  await seedUser("pax_c1", { fullName: "Pax 1", phoneNumber: "+260977100001" });
  await seedUser("pax_c2", { fullName: "Pax 2", phoneNumber: "+260977100002" });
  await seedUser("pax_c3", { fullName: "Pax 3", phoneNumber: "+260977100003" });
  await seedUser("pax_c4", { fullName: "Pax 4 Pending", phoneNumber: "+260977100004" });
  await seedTrip("trip_comp", "driver_comp", { totalSeats: 4, availableSeats: 4 });

  // Create and confirm bookings for pax_c1, pax_c2, pax_c3; leave pax_c4 PENDING_DRIVER
  const b1 = await bookingService.requestSeat(db, "pax_c1", {
    tripId: "trip_comp",
    pickupId: "lusaka",
    pickupName: "Lusaka",
    destinationId: "ndola",
    destinationName: "Ndola",
    seatsRequested: 1,
  });
  await bookingService.acceptBooking(db, "driver_comp", { bookingId: b1.bookingId });
  await bookingService.confirmBooking(db, "pax_c1", { bookingId: b1.bookingId });

  const b2 = await bookingService.requestSeat(db, "pax_c2", {
    tripId: "trip_comp",
    pickupId: "lusaka",
    pickupName: "Lusaka",
    destinationId: "ndola",
    destinationName: "Ndola",
    seatsRequested: 1,
  });
  await bookingService.acceptBooking(db, "driver_comp", { bookingId: b2.bookingId });
  await bookingService.confirmBooking(db, "pax_c2", { bookingId: b2.bookingId });

  const b3 = await bookingService.requestSeat(db, "pax_c3", {
    tripId: "trip_comp",
    pickupId: "lusaka",
    pickupName: "Lusaka",
    destinationId: "ndola",
    destinationName: "Ndola",
    seatsRequested: 1,
  });
  await bookingService.acceptBooking(db, "driver_comp", { bookingId: b3.bookingId });
  await bookingService.confirmBooking(db, "pax_c3", { bookingId: b3.bookingId });

  const b4Pending = await bookingService.requestSeat(db, "pax_c4", {
    tripId: "trip_comp",
    pickupId: "lusaka",
    pickupName: "Lusaka",
    destinationId: "ndola",
    destinationName: "Ndola",
    seatsRequested: 1,
  });

  // Driver CANNOT unilaterally complete an individual passenger booking
  await assert.rejects(
    () => bookingService.completeBooking(db, "driver_comp", { bookingId: b1.bookingId }),
    (err) => err.code === "permission-denied"
  );

  // Passenger 1 completes their own booking -> increments ONLY pax_c1, NOT driver_comp, NOT trip status
  await bookingService.completeBooking(db, "pax_c1", { bookingId: b1.bookingId });
  // Repeated completeBooking call is idempotent
  await bookingService.completeBooking(db, "pax_c1", { bookingId: b1.bookingId });

  assert.equal((await db.collection("public_profiles").doc("pax_c1").get()).data().completedJourneys, 1);
  assert.equal((await db.collection("public_profiles").doc("driver_comp").get()).data().completedJourneys, 0);
  assert.equal((await db.collection("trips").doc("trip_comp").get()).data().status, "ACTIVE");

  // Completed booking CANNOT be disputed
  await assert.rejects(
    () => bookingService.disputeBooking(db, "driver_comp", { bookingId: b1.bookingId }),
    (err) => err.code === "failed-precondition"
  );

  // Passenger 3 flags CONFIRMED booking as DISPUTED -> must NOT count toward completedJourneys
  await bookingService.disputeBooking(db, "pax_c3", { bookingId: b3.bookingId });

  // Simulate interrupted completeTrip (chunk size 1 throws before chunk 2), then resume
  let failOnce = true;
  await assert.rejects(
    () =>
      tripService.completeTrip(
        db,
        "driver_comp",
        { tripId: "trip_comp" },
        Date.now(),
        {
          maxBookingsPerChunk: 1,
          onBeforeChunkCommit: async ({ phase }) => {
            if (failOnce && phase === "PENDING") {
              failOnce = false;
              throw new Error("Simulated mid-completeTrip crash");
            }
          },
        }
      ),
    /Simulated mid-completeTrip crash/
  );

  const midTrip = (await db.collection("trips").doc("trip_comp").get()).data();
  assert.equal(midTrip.status, "COMPLETED");
  assert.equal(midTrip.completionStatus, "IN_PROGRESS");

  // Resume completeTrip -> finishes pending cleanup and increments driver once
  const resumeRes = await tripService.completeTrip(db, "driver_comp", { tripId: "trip_comp" }, Date.now(), {
    maxBookingsPerChunk: 1,
  });
  assert.equal(resumeRes.completionStatus, "COMPLETED");
  assert.equal(resumeRes.driverStatsIncremented, true);

  // Repeated completeTrip call is idempotent
  const repeatRes = await tripService.completeTrip(db, "driver_comp", { tripId: "trip_comp" });
  assert.equal(repeatRes.alreadyCompleted, true);
  assert.equal(repeatRes.driverStatsIncremented, false);

  // Verify final counts: driver == 1 (for whole trip), pax_c1 == 1, pax_c2 == 1, pax_c3 (DISPUTED) == 0, pax_c4 (PENDING->CANCELLED) == 0
  assert.equal((await db.collection("public_profiles").doc("driver_comp").get()).data().completedJourneys, 1);
  assert.equal((await db.collection("public_profiles").doc("pax_c1").get()).data().completedJourneys, 1);
  assert.equal((await db.collection("public_profiles").doc("pax_c2").get()).data().completedJourneys, 1);
  assert.equal((await db.collection("public_profiles").doc("pax_c3").get()).data().completedJourneys, 0);
  assert.equal((await db.collection("public_profiles").doc("pax_c4").get()).data().completedJourneys, 0);
  assert.equal((await db.collection("bookings").doc(b3.bookingId).get()).data().status, "DISPUTED");
  assert.equal((await db.collection("bookings").doc(b4Pending.bookingId).get()).data().status, "CANCELLED");

  // Submit review on completed b2: updates ratingTotal/ratingCount ONLY, NOT completedJourneys
  await reviewService.submitReview(db, "pax_c2", {
    bookingId: b2.bookingId,
    rating: 5,
    comment: "Safe driving!",
  });
  await assert.rejects(
    () => reviewService.submitReview(db, "pax_c2", { bookingId: b2.bookingId, rating: 4 }),
    (err) => err.code === "already-exists"
  );
  const driverProfile = (await db.collection("public_profiles").doc("driver_comp").get()).data();
  assert.equal(driverProfile.ratingTotal, 5);
  assert.equal(driverProfile.ratingCount, 1);
  assert.equal(driverProfile.completedJourneys, 1);
});

test("Empty or all-disputed trip completed via completeTrip does not increment driver completedJourneys", async () => {
  await seedUser("driver_zero", { fullName: "Driver Zero", preferredMode: "DRIVER" });
  await seedUser("pax_disp", { fullName: "Pax Disputed", phoneNumber: "+260977300001" });
  await seedTrip("trip_empty", "driver_zero", { totalSeats: 2, availableSeats: 2 });
  await seedTrip("trip_all_disp", "driver_zero", { totalSeats: 2, availableSeats: 2 });

  const b = await bookingService.requestSeat(db, "pax_disp", {
    tripId: "trip_all_disp",
    pickupId: "lusaka",
    pickupName: "Lusaka",
    destinationId: "ndola",
    destinationName: "Ndola",
    seatsRequested: 1,
  });
  await bookingService.acceptBooking(db, "driver_zero", { bookingId: b.bookingId });
  await bookingService.confirmBooking(db, "pax_disp", { bookingId: b.bookingId });
  await bookingService.disputeBooking(db, "pax_disp", { bookingId: b.bookingId });

  const r1 = await tripService.completeTrip(db, "driver_zero", { tripId: "trip_empty" });
  const r2 = await tripService.completeTrip(db, "driver_zero", { tripId: "trip_all_disp" });

  assert.equal(r1.driverStatsIncremented, false);
  assert.equal(r2.driverStatsIncremented, false);
  assert.equal((await db.collection("public_profiles").doc("driver_zero").get()).data().completedJourneys, 0);
});

test("cancelTrip write-budgeted batching, crash interruption recovery, zero duplicate alerts, and concurrent booking rejection", async () => {
  await seedUser("driver_can", { fullName: "Driver Cancel", preferredMode: "DRIVER" });
  await seedTrip("trip_can", "driver_can", { totalSeats: 6, availableSeats: 6 });

  const passengerIds = ["pax_k1", "pax_k2", "pax_k3", "pax_k4", "pax_k5"];
  const bookingIds = [];
  for (const pid of passengerIds) {
    await seedUser(pid, { fullName: `Passenger ${pid}`, phoneNumber: "+260977400001" });
    const res = await bookingService.requestSeat(db, pid, {
      tripId: "trip_can",
      pickupId: "lusaka",
      pickupName: "Lusaka",
      destinationId: "ndola",
      destinationName: "Ndola",
      seatsRequested: 1,
    });
    bookingIds.push(res.bookingId);
  }
  // Confirm first two, leave 3 pending
  await bookingService.acceptBooking(db, "driver_can", { bookingId: bookingIds[0] });
  await bookingService.confirmBooking(db, "pax_k1", { bookingId: bookingIds[0] });
  await bookingService.acceptBooking(db, "driver_can", { bookingId: bookingIds[1] });
  await bookingService.confirmBooking(db, "pax_k2", { bookingId: bookingIds[1] });

  // Simulate interruption after first batch (maxWritesPerBatch=6 forces multiple batches)
  let crashOnSecondBatch = true;
  await assert.rejects(
    () =>
      tripService.cancelTrip(db, "driver_can", { tripId: "trip_can", reason: "Vehicle breakdown" }, Date.now(), {
        maxWritesPerBatch: 6,
        onBeforeBatchCommit: async ({ batchesCommitted }) => {
          if (crashOnSecondBatch && batchesCommitted === 1) {
            crashOnSecondBatch = false;
            throw new Error("Simulated mid-cancelTrip failure");
          }
        },
      }),
    /Simulated mid-cancelTrip failure/
  );

  // During IN_PROGRESS cancellation, trip must reject any concurrent booking / accept / confirm
  const midTrip = (await db.collection("trips").doc("trip_can").get()).data();
  assert.equal(midTrip.status, "CANCELLED");
  assert.equal(midTrip.cancellationStatus, "IN_PROGRESS");

  await seedUser("pax_late", { fullName: "Late Pax", phoneNumber: "+260977400099" });
  await assert.rejects(
    () =>
      bookingService.requestSeat(db, "pax_late", {
        tripId: "trip_can",
        pickupId: "lusaka",
        pickupName: "Lusaka",
        destinationId: "ndola",
        destinationName: "Ndola",
        seatsRequested: 1,
      }),
    (err) => err.code === "failed-precondition"
  );

  // Resume cancelTrip -> processes remaining bookings across batches and marks COMPLETED
  const resumed = await tripService.cancelTrip(
    db,
    "driver_can",
    { tripId: "trip_can", reason: "Vehicle breakdown" },
    Date.now(),
    { maxWritesPerBatch: 6 }
  );
  assert.equal(resumed.cancellationStatus, "COMPLETED");
  assert.ok(resumed.batchesCommitted >= 1);

  // Repeat call is idempotent
  const idemp = await tripService.cancelTrip(db, "driver_can", { tripId: "trip_can" });
  assert.equal(idemp.alreadyCancelled, true);

  // Every affected passenger has cancelled booking AND strictly 1 trip-cancellation notification (no duplicates)
  for (let i = 0; i < passengerIds.length; i++) {
    const bSnap = await db.collection("bookings").doc(bookingIds[i]).get();
    assert.equal(bSnap.data().status, "CANCELLED");

    const notifsSnap = await db
      .collection("users")
      .doc(passengerIds[i])
      .collection("notifications")
      .where("type", "==", "BOOKING_CANCELLED")
      .where("tripId", "==", "trip_can")
      .get();
    assert.equal(notifsSnap.size, 1);
  }
});

test("Flow B ride request reopening, expiry guard, and matchedBookingId stale-booking protection", async () => {
  await seedUser("driver_b1", { fullName: "Driver B1", preferredMode: "DRIVER" });
  await seedUser("driver_b2", { fullName: "Driver B2", preferredMode: "DRIVER" });
  await seedUser("pax_b", { fullName: "Passenger B", phoneNumber: "+260977500001" });
  await seedTrip("trip_b1", "driver_b1", { totalSeats: 3, availableSeats: 3 });
  await seedTrip("trip_b2", "driver_b2", { totalSeats: 3, availableSeats: 3 });

  const futureExpiry = Date.now() + 3600_000;
  await seedRideRequest("req_b", "pax_b", { seatsNeeded: 1, status: "OPEN", expiresAtMillis: futureExpiry });

  // Offer 1 accepted -> request becomes MATCHED with matchedBookingId = offer1
  const offer1 = await bookingService.offerSeat(db, "driver_b1", {
    tripId: "trip_b1",
    rideRequestId: "req_b",
  });
  await bookingService.acceptBooking(db, "pax_b", { bookingId: offer1.bookingId });
  let reqDoc = (await db.collection("ride_requests").doc("req_b").get()).data();
  assert.equal(reqDoc.status, "MATCHED");
  assert.equal(reqDoc.matchedBookingId, offer1.bookingId);

  // Driver rejects offer1 -> request reopens to OPEN cleanly
  await bookingService.rejectBooking(db, "driver_b1", { bookingId: offer1.bookingId });
  reqDoc = (await db.collection("ride_requests").doc("req_b").get()).data();
  assert.equal(reqDoc.status, "OPEN");
  assert.equal(reqDoc.matchedBookingId, undefined);

  // Now Driver B2 offers and passenger accepts -> request MATCHED to offer2
  const offer2 = await bookingService.offerSeat(db, "driver_b2", {
    tripId: "trip_b2",
    rideRequestId: "req_b",
  });
  await bookingService.acceptBooking(db, "pax_b", { bookingId: offer2.bookingId });

  // Seed an older stale booking pointing to req_b with status PENDING_DRIVER and cancel it:
  // matchedBookingId belongs to offer2, so cancelling staleBooking MUST NOT reopen req_b!
  await db.collection("bookings").doc("stale_old_booking").set({
    tripId: "trip_b1",
    rideRequestId: "req_b",
    driverId: "driver_b1",
    driverName: "Driver B1",
    passengerId: "pax_b",
    passengerName: "Passenger B",
    participantUids: ["driver_b1", "pax_b"],
    pickupId: "kabwe",
    pickupName: "Kabwe",
    destinationId: "ndola",
    destinationName: "Ndola",
    departureDate: "2026-12-15",
    departureTime: "07:00",
    vehicleSummary: "Silver Toyota Corolla",
    seatsReserved: 1,
    pricePerSeatZmw: 220,
    initiatedBy: "DRIVER",
    awaitingParty: "DRIVER",
    status: "PENDING_DRIVER",
    reservationExpiresAtMillis: Date.now() + 600_000,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  });
  await bookingService.cancelBooking(db, "driver_b1", { bookingId: "stale_old_booking" });

  reqDoc = (await db.collection("ride_requests").doc("req_b").get()).data();
  assert.equal(reqDoc.status, "MATCHED");
  assert.equal(reqDoc.matchedBookingId, offer2.bookingId);

  // If offer2 expires past request's own expiry, request transitions to EXPIRED (not OPEN)
  await assert.rejects(
    () =>
      bookingService.confirmBooking(
        db,
        "driver_b2",
        { bookingId: offer2.bookingId },
        futureExpiry + 5000
      ),
    (err) => err.code === "deadline-exceeded"
  );
  reqDoc = (await db.collection("ride_requests").doc("req_b").get()).data();
  assert.equal(reqDoc.status, "EXPIRED");
});

test("cancelRideRequest cancels pending offers and blocks cancellation when confirmed booking exists", async () => {
  await seedUser("driver_rr", { fullName: "Driver RR", preferredMode: "DRIVER" });
  await seedUser("pax_rr", { fullName: "Pax RR", phoneNumber: "+260977600001" });
  await seedTrip("trip_rr", "driver_rr", { totalSeats: 3, availableSeats: 3 });
  await seedRideRequest("req_rr", "pax_rr", { seatsNeeded: 1 });

  const offer = await bookingService.offerSeat(db, "driver_rr", {
    tripId: "trip_rr",
    rideRequestId: "req_rr",
  });

  const cancelRes = await rideRequestService.cancelRideRequest(db, "pax_rr", { requestId: "req_rr" });
  assert.equal(cancelRes.status, "CANCELLED");
  assert.equal(cancelRes.cancelledOffersCount, 1);
  assert.equal((await db.collection("bookings").doc(offer.bookingId).get()).data().status, "CANCELLED");

  // Request with CONFIRMED booking cannot be cancelled via cancelRideRequest
  await seedRideRequest("req_rr_conf", "pax_rr", { seatsNeeded: 1 });
  const offerConf = await bookingService.offerSeat(db, "driver_rr", {
    tripId: "trip_rr",
    rideRequestId: "req_rr_conf",
  });
  await bookingService.acceptBooking(db, "pax_rr", { bookingId: offerConf.bookingId });
  await bookingService.confirmBooking(db, "driver_rr", { bookingId: offerConf.bookingId });

  await assert.rejects(
    () => rideRequestService.cancelRideRequest(db, "pax_rr", { requestId: "req_rr_conf" }),
    (err) => err.code === "failed-precondition"
  );
});

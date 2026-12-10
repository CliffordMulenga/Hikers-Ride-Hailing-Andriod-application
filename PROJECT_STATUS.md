# Hikers — Project Status

## Implemented
- Google Sign-In authentication via Jetpack Credential Manager (`GetSignInWithGoogleOption` + silent `GetGoogleIdOption`) and Firebase Auth.
- Single-account Passenger / Driver mode switching persisted via DataStore and Firestore user profile.
- Zambian intercity location catalogue (`LocationCatalog` covering 37 towns across 10 provinces + 4 popular highway corridors).
- Driver Vehicle CRUD (`/vehicles/{vehicleId}`).
- Ordered-stop Driver Trip publishing, editing, cancellation, and completion (`/trips/{tripId}`).
- Passenger Ride Request publishing (`SCHEDULED` and `LEAVING_NOW` with 4-hour expiry) and cancellation (`/ride_requests/{requestId}`).
- Bidirectional Ordered Route Matching (`RouteMatchingEngine` for Passenger -> Trips and Driver -> Ride Requests).
- Two-way mutual Booking Confirmation lifecycle (`Flow A` & `Flow B`) with atomic Firestore transactions for seat availability.
- Rule-enforced post-confirmation contact exchange (`/bookings/{bookingId}/contacts/{ownerId}`) with native Call and SMS intents.
- Persistent in-app notification inbox (`/users/{userId}/notifications/{notificationId}`).
- Post-completion reviews (`/reviews/{reviewId}`), safety reporting (`/reports/{reportId}`), user blocking (`/users/{userId}/blocks/{blockedUserId}`), and private emergency contact check-in sharing.
- Room local cache for recent passenger route searches (`HikersDatabase`).

## Partially Implemented
- **Push Notifications**: Persistent in-app notification records are stored and streamed via Firestore; remote background push delivery via Firebase Cloud Messaging (FCM) server triggers requires configuring Cloud Functions / Firebase Console manually.
- **Phone Verification**: Phone numbers are normalized and validated to Zambian E.164 `+260` format, and `phoneVerified` defaults to `false` (honestly shown without claiming independent identity/SMS OTP verification).

## Not Implemented (Version 1 Exclusions & Deferred Items)
- In-app payments and fare collection (excluded per v1 spec).
- Live GPS tracking and turn-by-turn route mapping (excluded per v1 spec).
- In-app chat messaging (excluded per v1 spec; replaced by post-confirmation phone/SMS sharing).
- Standalone Node.js / Express / PostgreSQL server (replaced in this AI Studio Android build by Firebase Auth + Cloud Firestore + Security Rules).

## Tested and Verified
- Firestore Security Rules unit tests (`firestore.test.js` via `@firebase/rules-unit-testing` against local Firestore emulator on port `8085`).
- JVM domain unit tests (`HikersDomainTest`) for ordered route matching, seat/block filtering, and `+260` phone normalization.
- Android Kotlin compilation (`compile_applet`).

## Not Yet Verified
- End-to-end interactive UI walkthrough on a physical device or streaming emulator (agent environment has no `adb`/emulator access).

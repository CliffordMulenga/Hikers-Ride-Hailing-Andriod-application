# Hikers — Testing Strategy

1. **Firestore Security Rules Tests (`firestore.test.js`)**: Executed with `node --test` against the local single-database Firestore emulator (`127.0.0.1:8085`). Verifies unauthenticated denial, private PII isolation, vehicle/trip ownership, query filter enforcement, Flow A & Flow B state transitions, post-confirmation contact gating, and completion-gated reviews.
2. **Domain Unit Tests (`HikersDomainTest.kt`)**: Executed via `gradle :app:testDebugUnitTest`. Verifies forward-only ordered route matching, reverse route rejection, seat sufficiency, block-list exclusion, `LEAVING_NOW` expiry, and Zambian `+260` phone normalization.
3. **Compilation Gate**: Verified via `compile_applet` (`assembleDebug`).
4. **Manual Verification Checklist**: Test Google Sign-In, vehicle registration, trip publishing, ride request posting, and two-account Flow A/B booking confirmation on the streaming Android emulator.

# Hikers — Architecture Overview

## Client Architecture (Android / Kotlin / Jetpack Compose)
- **Presentation Layer**: Jetpack Compose screens (`AuthScreen`, `DashboardScreen`, `PublishScreen`, `BookingsScreen`, `ProfileAndSafetyScreen`) adhering to Material Design 3 and adaptive `NavigationBar` / `NavigationRail` layouts.
- **State Layer**: `HikersViewModel` exposes `StateFlow<UiState<T>>` streams with two-tier `CancellationException` / `FirebaseFirestoreException` unwrapping and `SharingStarted.WhileSubscribed(5000L)`.
- **Domain Layer**: Pure Kotlin business rules (`LocationCatalog`, `RouteMatchingEngine`, `ZambiaFormatters`, `@Keep @IgnoreExtraProperties` models).
- **Data Layer**:
  - `HikersRepository`: Communicates with the named Cloud Firestore database (`R.string.firestore_database_id`) using real-time `Query.snapshots()`, atomic `runTransaction` for booking confirmation and seat availability, and `runBatch` for coupled notification writes.
  - `UserPreferencesDataStore` & `HikersDatabase` (Room): Persist active mode, home town preference, and recent route searches locally.

## Cloud Backend (Firebase Auth + Cloud Firestore)
- In the AI Studio Android runtime, backend authorization, schema validation, and transactional integrity are enforced by `firestore.rules` and Cloud Firestore transactions rather than an external Express/PostgreSQL server.
- All timestamps use server-side `FieldValue.serverTimestamp()` (UTC) and display in `Africa/Lusaka` (CAT).

# Hikers — Data & Repository Contract

In the Google AI Studio Android build, `HikersRepository` communicates directly with the provisioned Cloud Firestore database (`R.string.firestore_database_id`) authenticated via Firebase Auth (Google Sign-In).

## Operations Mapping
- **Auth**: `GoogleAuthManager` (`CredentialManager` + `Firebase.auth`)
- **Profile & Safety**: `ensureAccountInitialized`, `observeUserAccount`, `updateProfileAndSafety`, `updatePreferredMode`
- **Vehicles**: `observeMyVehicles`, `saveVehicle`, `deleteVehicle`
- **Trips**: `observeActiveTrips`, `observeMyTrips`, `publishTrip`, `updateTripDetails`, `updateTripStatus`
- **Ride Requests**: `observeOpenRideRequests`, `observeMyRideRequests`, `publishRideRequest`, `cancelRideRequest`
- **Bookings & Contacts**: `observeMyBookings`, `requestSeatOnTrip`, `offerSeatForRideRequest`, `acceptBookingStep`, `confirmBookingAtomic`, `rejectBooking`, `cancelBookingAtomic`, `completeBooking`, `markBookingDisputed`, `getConfirmedContacts`
- **Notifications, Reviews & Safety**: `observeNotifications`, `markNotificationRead`, `observePublicReviews`, `submitReview`, `observeBlockedUsers`, `blockUser`, `unblockUser`, `submitUserReport`

# Hikers — Zambia Intercity Ride-Sharing

Hikers is an Android application built with Jetpack Compose and Firebase Cloud Firestore that connects passengers travelling between towns in Zambia with private drivers who have available seats along the same highway corridor.

## Core Capabilities

- **Single Account, Dual Mode**: Sign in once with Google (Jetpack Credential Manager) and switch between **Passenger Mode** and **Driver Mode** at any time.
- **Ordered Route Matching**: Drivers publish ordered intermediate stops (for example, `Lusaka -> Kabwe -> Kapiri Mposhi -> Serenje -> Ndola`). Passengers match only when both pickup and destination appear in forward order (`indexOf(pickup) < indexOf(destination)`).
- **Two-Way Booking & Mutual Confirmation**:
  - **Flow A**: Passenger requests a seat -> Driver accepts -> Passenger confirms -> Seats decrement atomically in a Firestore transaction.
  - **Flow B**: Driver sends a seat offer to a matching passenger request -> Passenger accepts -> Driver confirms -> Seats decrement atomically.
- **Post-Confirmation Contact Sharing**: Phone numbers are stored in `/bookings/{bookingId}/contacts/{ownerId}` and guarded by Firestore Security Rules so neither party can read the other's phone number until the booking status is `CONFIRMED` or `COMPLETED`.
- **Trust & Safety**: Post-completion reviews (enforced in security rules), user reporting, user blocking, vehicle records, and private emergency contact check-in sharing.
- **Africa/Lusaka Time & ZMW Currency**: Departure dates/times display in CAT (`Africa/Lusaka`) and fares display in Zambian Kwacha (`K`).

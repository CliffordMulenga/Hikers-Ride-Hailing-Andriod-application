# Hikers — Database Schema & Business Rules

See `firebase-blueprint.json` for the formal JSON Schema Intermediate Representation and `firestore.rules` for server-side enforcement.

## Collections
- `/users/{userId}`: Owner-only private account, `+260` phone number, and emergency contact details.
- `/users/{userId}/blocks/{blockedUserId}`: User block list.
- `/users/{userId}/notifications/{notificationId}`: Persistent booking lifecycle notifications.
- `/public_profiles/{userId}`: Public non-PII trust summary (displayName, bio, aggregate rating, completed journeys).
- `/vehicles/{vehicleId}`: Driver vehicles (registration plate, make, model, colour, type, passenger capacity).
- `/trips/{tripId}`: Published trips with ordered `stopIds` and `stopNames`, seat counts, ZMW pricing, and policies.
- `/ride_requests/{requestId}`: Passenger ride requests (`SCHEDULED` or `LEAVING_NOW`).
- `/bookings/{bookingId}`: Two-way mutual confirmation records (`PENDING_DRIVER`, `PENDING_PASSENGER`, `CONFIRMED`, `REJECTED`, `CANCELLED`, `EXPIRED`, `COMPLETED`, `DISPUTED`).
- `/bookings/{bookingId}/contacts/{contactOwnerId}`: Contact phone numbers readable by participants **only** when the parent booking status is `CONFIRMED` or `COMPLETED`.
- `/reviews/{reviewId}`: Reviews permitted **only** when the referenced booking status is `COMPLETED`.
- `/reports/{reportId}`: Safety and conduct reports.

## Key Business Rules
1. **Ordered Route Matching**: `stopIds.indexOf(pickupId) >= 0 && stopIds.indexOf(destinationId) > stopIds.indexOf(pickupId)`.
2. **Mutual Confirmation**: Neither Flow A nor Flow B transitions directly to `CONFIRMED` on creation; the non-initiating party accepts first, and the initiating party confirms second inside an atomic transaction that decrements `availableSeats`.
3. **Contact Gating**: Public trip/request documents and unconfirmed booking documents never store phone numbers; `/bookings/{bookingId}/contacts` is locked by `firestore.rules` until `CONFIRMED` or `COMPLETED`.

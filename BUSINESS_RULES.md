# Hikers — Business Rules

1. **Ordered Route Matching**: A trip matches a passenger origin and destination only when both exist in `trip.stopIds` and `stopIds.indexOf(pickupId) < stopIds.indexOf(destinationId)`.
2. **Seat Availability Integrity**: `0 <= availableSeats <= totalSeats <= vehicle.passengerCapacity`. Seat decrement on confirmation and restoration on cancellation run inside Firestore atomic transactions.
3. **Two-Way Mutual Confirmation**:
   - **Flow A (Passenger Request)**: Passenger creates `PENDING_DRIVER` -> Driver accepts (`PENDING_PASSENGER`) -> Passenger confirms (`CONFIRMED`).
   - **Flow B (Driver Offer)**: Driver creates `PENDING_PASSENGER` -> Passenger accepts (`PENDING_DRIVER`) -> Driver confirms (`CONFIRMED`).
4. **Contact Visibility**: Phone numbers are omitted from public `/trips` and `/ride_requests` and locked inside `/bookings/{bookingId}/contacts/{ownerId}` until `CONFIRMED` or `COMPLETED`.
5. **Reviews & Safety**: Reviews require `booking.status == COMPLETED`. Blocked users are excluded from route matching results.

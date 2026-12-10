package com.example.domain

/**
 * Pure route matching engine implementing Section 5 & Section 8 of the Hikers specification.
 *
 * Route matching NEVER relies on destination equality alone. It strictly verifies:
 * 1. Pickup exists in the ordered trip stopIds.
 * 2. Destination exists in the ordered trip stopIds.
 * 3. indexOf(pickup) < indexOf(destination) (forward directional ordering).
 * 4. Trip is ACTIVE and has sufficient availableSeats.
 * 5. Travel date / leaving-now window is compatible.
 * 6. Neither party has blocked the other.
 */
object RouteMatchingEngine {

    fun matchesOrderedRoute(
        stopIds: List<String>,
        pickupId: String,
        destinationId: String
    ): Boolean {
        if (pickupId.isBlank() || destinationId.isBlank() || pickupId == destinationId) {
            return false
        }
        val pickupIdx = stopIds.indexOf(pickupId)
        val destinationIdx = stopIds.indexOf(destinationId)
        return pickupIdx >= 0 && destinationIdx >= 0 && pickupIdx < destinationIdx
    }

    /**
     * Direction A: Passenger discovers compatible Driver Trips.
     */
    fun findMatchingTrips(
        trips: List<Trip>,
        pickupId: String?,
        destinationId: String?,
        travelDate: String?,
        seatsNeeded: Int,
        blockedUserIds: Set<String>,
        currentUserId: String
    ): List<Trip> {
        return trips.filter { trip ->
            if (trip.status != TripStatus.ACTIVE.name) return@filter false
            if (trip.availableSeats < seatsNeeded.toLong()) return@filter false
            if (trip.driverId in blockedUserIds) return@filter false
            // Allow viewing own trips in browse only if desired? Better to exclude own trips when searching as passenger
            if (trip.driverId == currentUserId) return@filter false

            val dateMatches = travelDate.isNullOrBlank() || trip.departureDate == travelDate
            if (!dateMatches) return@filter false

            when {
                !pickupId.isNullOrBlank() && !destinationId.isNullOrBlank() ->
                    matchesOrderedRoute(trip.stopIds, pickupId, destinationId)
                !pickupId.isNullOrBlank() ->
                    trip.stopIds.indexOf(pickupId) in 0 until (trip.stopIds.size - 1)
                !destinationId.isNullOrBlank() ->
                    trip.stopIds.indexOf(destinationId) > 0
                else -> true
            }
        }.sortedWith(compareBy({ it.departureDate }, { it.departureTime }))
    }

    /**
     * Direction B: Driver discovers compatible open Passenger RideRequests for a given active Trip.
     */
    fun findMatchingRequestsForTrip(
        trip: Trip,
        requests: List<RideRequest>,
        blockedUserIds: Set<String>,
        nowUtcMillis: Long = System.currentTimeMillis()
    ): List<RideRequest> {
        if (trip.status != TripStatus.ACTIVE.name || trip.availableSeats <= 0L) return emptyList()
        return requests.filter { req ->
            if (req.status != RideRequestStatus.OPEN.name) return@filter false
            if (req.passengerId == trip.driverId) return@filter false
            if (req.passengerId in blockedUserIds) return@filter false
            if (req.seatsNeeded > trip.availableSeats) return@filter false
            if (req.departurePreference == DeparturePreference.LEAVING_NOW.name && req.expiresAtMillis < nowUtcMillis) {
                return@filter false
            }
            val dateCompatible = req.travelDate == trip.departureDate ||
                (req.departurePreference == DeparturePreference.LEAVING_NOW.name &&
                    trip.departureDate == ZambiaFormatters.todayLusakaDate())
            if (!dateCompatible) return@filter false

            matchesOrderedRoute(trip.stopIds, req.pickupId, req.destinationId)
        }.sortedWith(compareByDescending<RideRequest> { it.departurePreference == DeparturePreference.LEAVING_NOW.name }
            .thenBy { it.preferredTime })
    }
}

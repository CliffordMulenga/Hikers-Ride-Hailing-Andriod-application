package com.example

import com.example.domain.DeparturePreference
import com.example.domain.RideRequest
import com.example.domain.RideRequestStatus
import com.example.domain.RouteMatchingEngine
import com.example.domain.Trip
import com.example.domain.TripStatus
import com.example.domain.ZambiaFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HikersDomainTest {

    private val lusakaToNdolaTrip = Trip(
        id = "trip_1",
        driverId = "driver_a",
        driverName = "Mwansa Phiri",
        originId = "lusaka",
        originName = "Lusaka",
        destinationId = "ndola",
        destinationName = "Ndola",
        stopIds = listOf("lusaka", "kabwe", "kapiri_mposhi", "serenje", "ndola"),
        stopNames = listOf("Lusaka", "Kabwe", "Kapiri Mposhi", "Serenje", "Ndola"),
        departureDate = "2026-12-06",
        departureTime = "07:30",
        totalSeats = 3,
        availableSeats = 2,
        pricePerSeatZmw = 220,
        status = TripStatus.ACTIVE.name
    )

    @Test
    fun orderedRouteMatching_allowsForwardSubsegments_andRejectsReverse() {
        assertTrue(RouteMatchingEngine.matchesOrderedRoute(lusakaToNdolaTrip.stopIds, "kabwe", "ndola"))
        assertTrue(RouteMatchingEngine.matchesOrderedRoute(lusakaToNdolaTrip.stopIds, "kapiri_mposhi", "serenje"))
        assertFalse(RouteMatchingEngine.matchesOrderedRoute(lusakaToNdolaTrip.stopIds, "ndola", "kabwe"))
        assertFalse(RouteMatchingEngine.matchesOrderedRoute(lusakaToNdolaTrip.stopIds, "kabwe", "kabwe"))
        assertFalse(RouteMatchingEngine.matchesOrderedRoute(lusakaToNdolaTrip.stopIds, "livingstone", "ndola"))
    }

    @Test
    fun passengerTripSearch_filtersSeatsBlocksAndDirection() {
        val results = RouteMatchingEngine.findMatchingTrips(
            trips = listOf(lusakaToNdolaTrip),
            pickupId = "kabwe",
            destinationId = "ndola",
            travelDate = "2026-12-06",
            seatsNeeded = 2,
            blockedUserIds = emptySet(),
            currentUserId = "passenger_b"
        )
        assertEquals(1, results.size)

        val tooManySeats = RouteMatchingEngine.findMatchingTrips(
            trips = listOf(lusakaToNdolaTrip),
            pickupId = "kabwe",
            destinationId = "ndola",
            travelDate = "2026-12-06",
            seatsNeeded = 3,
            blockedUserIds = emptySet(),
            currentUserId = "passenger_b"
        )
        assertTrue(tooManySeats.isEmpty())

        val blockedDriver = RouteMatchingEngine.findMatchingTrips(
            trips = listOf(lusakaToNdolaTrip),
            pickupId = "kabwe",
            destinationId = "ndola",
            travelDate = "2026-12-06",
            seatsNeeded = 1,
            blockedUserIds = setOf("driver_a"),
            currentUserId = "passenger_b"
        )
        assertTrue(blockedDriver.isEmpty())
    }

    @Test
    fun driverRequestMatching_respectsOrderedStopsAndLeavingNowExpiry() {
        val now = 1_700_000_000_000L
        val validReq = RideRequest(
            id = "req_1",
            passengerId = "pass_1",
            pickupId = "kapiri_mposhi",
            destinationId = "serenje",
            travelDate = "2026-12-06",
            departurePreference = DeparturePreference.SCHEDULED.name,
            preferredTime = "09:00",
            seatsNeeded = 2,
            status = RideRequestStatus.OPEN.name,
            expiresAtMillis = now + 60_000L
        )
        val reverseReq = validReq.copy(id = "req_rev", pickupId = "ndola", destinationId = "kabwe")
        val expiredLeavingNow = validReq.copy(
            id = "req_exp",
            departurePreference = DeparturePreference.LEAVING_NOW.name,
            expiresAtMillis = now - 10_000L
        )

        val matched = RouteMatchingEngine.findMatchingRequestsForTrip(
            trip = lusakaToNdolaTrip,
            requests = listOf(validReq, reverseReq, expiredLeavingNow),
            blockedUserIds = emptySet(),
            nowUtcMillis = now
        )
        assertEquals(listOf("req_1"), matched.map { it.id })
    }

    @Test
    fun zambianPhoneNormalization_formatsLocalAndInternational() {
        assertEquals("+260977123456", ZambiaFormatters.normalizeZambianPhone("0977 123-456"))
        assertEquals("+260966554433", ZambiaFormatters.normalizeZambianPhone("+260966554433"))
        assertEquals("+260771234567", ZambiaFormatters.normalizeZambianPhone("260771234567"))
        assertNull(ZambiaFormatters.normalizeZambianPhone("12345"))
    }
}

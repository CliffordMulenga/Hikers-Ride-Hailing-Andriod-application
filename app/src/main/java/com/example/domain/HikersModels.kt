package com.example.domain

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AppMode { PASSENGER, DRIVER }

enum class VehicleType(val label: String) {
    SEDAN("Sedan"),
    SUV("SUV"),
    MINIBUS("Minibus"),
    PICKUP("Pickup / Double Cab"),
    HATCHBACK("Hatchback")
}

enum class TripStatus { ACTIVE, COMPLETED, CANCELLED }

enum class DeparturePreference(val label: String) {
    SCHEDULED("Scheduled"),
    LEAVING_NOW("Leaving Now")
}

enum class RideRequestStatus { OPEN, MATCHED, CANCELLED, EXPIRED }

enum class BookingInitiator { PASSENGER, DRIVER }

enum class BookingAwaitingParty { DRIVER, PASSENGER, NONE }

enum class BookingStatus(val label: String) {
    PENDING_DRIVER("Awaiting Driver"),
    PENDING_PASSENGER("Awaiting Passenger"),
    CONFIRMED("Confirmed"),
    REJECTED("Rejected"),
    CANCELLED("Cancelled"),
    EXPIRED("Expired"),
    COMPLETED("Completed"),
    DISPUTED("Disputed")
}

enum class NotificationType {
    NEW_BOOKING_REQUEST,
    BOOKING_ACCEPTED,
    BOOKING_REJECTED,
    DRIVER_SEAT_OFFER,
    OFFER_ACCEPTED,
    CONFIRMATION_REQUIRED,
    BOOKING_CONFIRMED,
    BOOKING_CANCELLED,
    BOOKING_COMPLETED
}

enum class ReportReason(val label: String) {
    NO_SHOW("No-show"),
    UNSAFE_DRIVING("Unsafe driving"),
    HARASSMENT("Harassment or misconduct"),
    INACCURATE_VEHICLE("Inaccurate vehicle details"),
    OTHER("Other safety concern")
}

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == raw } ?: default

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String? = null,
    val phoneNumber: String = "",
    val phoneVerified: Boolean = false,
    val preferredMode: String = AppMode.PASSENGER.name,
    val homeTownId: String? = null,
    val emergencyContactName: String? = null,
    val emergencyContactPhone: String? = null,
    val emergencyContactRelation: String? = null,
    val bio: String? = null,
    val photoUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val bio: String? = null,
    val hasPhoneOnFile: Boolean = false,
    val ratingTotal: Long = 0L,
    val ratingCount: Long = 0L,
    val completedJourneys: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val averageRating: Double
        get() = if (ratingCount > 0L) ratingTotal.toDouble() / ratingCount.toDouble() else 0.0
}

@Keep
@IgnoreExtraProperties
data class UserBlock(
    @DocumentId val id: String = "",
    val blockerId: String = "",
    val blockedUserId: String = "",
    val blockedUserName: String = "",
    val reason: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val recipientId: String = "",
    val actorId: String = "",
    val type: String = NotificationType.NEW_BOOKING_REQUEST.name,
    val title: String = "",
    val body: String = "",
    val bookingId: String? = null,
    val tripId: String? = null,
    val readFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Vehicle(
    @DocumentId val id: String = "",
    val driverId: String = "",
    val registrationNumber: String = "",
    val make: String = "",
    val model: String = "",
    val color: String = "",
    val vehicleType: String = VehicleType.SEDAN.name,
    val passengerCapacity: Long = 4L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun summary(): String = "$color $make $model · $registrationNumber"
}

@Keep
@IgnoreExtraProperties
data class Trip(
    @DocumentId val id: String = "",
    val driverId: String = "",
    val driverName: String = "",
    val driverHasPhone: Boolean = false,
    val driverRatingAvg: Double = 0.0,
    val driverRatingCount: Long = 0L,
    val vehicleId: String = "",
    val vehicleSummary: String = "",
    val originId: String = "",
    val originName: String = "",
    val destinationId: String = "",
    val destinationName: String = "",
    val stopIds: List<String> = emptyList(),
    val stopNames: List<String> = emptyList(),
    val departureDate: String = "",
    val departureTime: String = "",
    val totalSeats: Long = 1L,
    val availableSeats: Long = 1L,
    val pricePerSeatZmw: Long = 0L,
    val luggagePolicy: String? = null,
    val smokingAllowed: Boolean = false,
    val petsAllowed: Boolean = false,
    val additionalNotes: String? = null,
    val status: String = TripStatus.ACTIVE.name,
    val cancellationStatus: String? = null,
    val completionStatus: String? = null,
    val driverJourneyStatsCounted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RideRequest(
    @DocumentId val id: String = "",
    val passengerId: String = "",
    val passengerName: String = "",
    val passengerHasPhone: Boolean = false,
    val pickupId: String = "",
    val pickupName: String = "",
    val destinationId: String = "",
    val destinationName: String = "",
    val travelDate: String = "",
    val departurePreference: String = DeparturePreference.SCHEDULED.name,
    val preferredTime: String = "",
    val seatsNeeded: Long = 1L,
    val luggageDetails: String? = null,
    val notes: String? = null,
    val status: String = RideRequestStatus.OPEN.name,
    val matchedBookingId: String? = null,
    val expiresAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Booking(
    @DocumentId val id: String = "",
    val tripId: String = "",
    val rideRequestId: String? = null,
    val driverId: String = "",
    val driverName: String = "",
    val passengerId: String = "",
    val passengerName: String = "",
    val participantUids: List<String> = emptyList(),
    val pickupId: String = "",
    val pickupName: String = "",
    val destinationId: String = "",
    val destinationName: String = "",
    val departureDate: String = "",
    val departureTime: String = "",
    val vehicleSummary: String = "",
    val seatsReserved: Long = 1L,
    val pricePerSeatZmw: Long = 0L,
    val initiatedBy: String = BookingInitiator.PASSENGER.name,
    val awaitingParty: String = BookingAwaitingParty.DRIVER.name,
    val status: String = BookingStatus.PENDING_DRIVER.name,
    val reservationExpiresAtMillis: Long = 0L,
    val notes: String? = null,
    val passengerStatsCounted: Boolean = false,
    val cancellationReason: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): BookingStatus = safeEnum(status, BookingStatus.PENDING_DRIVER)
    fun initiatorEnum(): BookingInitiator = safeEnum(initiatedBy, BookingInitiator.PASSENGER)
    fun awaitingEnum(): BookingAwaitingParty = safeEnum(awaitingParty, BookingAwaitingParty.NONE)
    fun isContactExchangeAllowed(): Boolean {
        val st = statusEnum()
        return st == BookingStatus.CONFIRMED || st == BookingStatus.COMPLETED
    }
}

@Keep
@IgnoreExtraProperties
data class BookingContact(
    @DocumentId val id: String = "",
    val bookingId: String = "",
    val ownerId: String = "",
    val displayName: String = "",
    val phoneNumber: String = "",
    val participantUids: List<String> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Review(
    @DocumentId val id: String = "",
    val bookingId: String = "",
    val reviewerId: String = "",
    val revieweeId: String = "",
    val reviewerName: String = "",
    val roleReviewed: String = "DRIVER",
    val rating: Long = 5L,
    val comment: String = "",
    val publicVisible: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val reportedUserId: String = "",
    val bookingId: String? = null,
    val reason: String = ReportReason.OTHER.name,
    val details: String = "",
    val status: String = "OPEN",
    @ServerTimestamp val createdAt: Timestamp? = null
)

fun mapOfNonNull(vararg pairs: Pair<String, Any?>): Map<String, Any> {
    val result = LinkedHashMap<String, Any>()
    for ((k, v) in pairs) {
        if (v != null) result[k] = v
    }
    return result
}

fun serverTimestampValue(): Any = FieldValue.serverTimestamp()

package com.example.ui.state

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.HikersDatabase
import com.example.data.local.RecentRouteSearchEntity
import com.example.data.local.UserPreferencesDataStore
import com.example.data.remote.HikersRepository
import com.example.domain.AppMode
import com.example.domain.AppNotification
import com.example.domain.Booking
import com.example.domain.BookingContact
import com.example.domain.DeparturePreference
import com.example.domain.LocationCatalog
import com.example.domain.PublicProfile
import com.example.domain.ReportReason
import com.example.domain.Review
import com.example.domain.RideRequest
import com.example.domain.RouteMatchingEngine
import com.example.domain.Trip
import com.example.domain.UserAccount
import com.example.domain.UserBlock
import com.example.domain.Vehicle
import com.example.domain.VehicleType
import com.example.domain.ZambiaFormatters
import com.example.domain.safeEnum
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TripSearchFilter(
    val pickupId: String? = null,
    val destinationId: String? = null,
    val travelDate: String? = null,
    val seatsNeeded: Int = 1
)

class HikersViewModel(
    private val repository: HikersRepository,
    private val preferences: UserPreferencesDataStore,
    private val localDb: HikersDatabase,
    private val currentUserId: String,
    private val firebaseUser: FirebaseUser?
) : ViewModel() {

    private companion object {
        const val TAG = "HikersVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }

    private fun <T> Flow<T>.asUiState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val userAccountState: StateFlow<UiState<UserAccount?>> =
        repository.observeUserAccount(currentUserId).asUiState("profile")

    val publicProfileState: StateFlow<UiState<PublicProfile?>> =
        repository.observePublicProfile(currentUserId).asUiState("public profile")

    val myVehiclesState: StateFlow<UiState<List<Vehicle>>> =
        repository.observeMyVehicles(currentUserId).asUiState("vehicles")

    val activeTripsState: StateFlow<UiState<List<Trip>>> =
        repository.observeActiveTrips(currentUserId).asUiState("trips")

    val myTripsState: StateFlow<UiState<List<Trip>>> =
        repository.observeMyTrips(currentUserId).asUiState("my trips")

    val openRequestsState: StateFlow<UiState<List<RideRequest>>> =
        repository.observeOpenRideRequests(currentUserId).asUiState("ride requests")

    val myRequestsState: StateFlow<UiState<List<RideRequest>>> =
        repository.observeMyRideRequests(currentUserId).asUiState("my requests")

    val myBookingsState: StateFlow<UiState<List<Booking>>> =
        repository.observeMyBookings(currentUserId).asUiState("bookings")

    val notificationsState: StateFlow<UiState<List<AppNotification>>> =
        repository.observeNotifications(currentUserId).asUiState("notifications")

    val blockedUsersState: StateFlow<UiState<List<UserBlock>>> =
        repository.observeBlockedUsers(currentUserId).asUiState("blocked users")

    val publicReviewsState: StateFlow<UiState<List<Review>>> =
        repository.observePublicReviews(currentUserId).asUiState("reviews")

    val recentSearches: StateFlow<List<RecentRouteSearchEntity>> =
        localDb.recentRouteSearchDao().observeRecentSearches()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val activeMode: StateFlow<AppMode> = combine(
        preferences.preferredMode,
        userAccountState
    ) { prefMode, accountState ->
        val accountMode = (accountState as? UiState.Success)?.data?.preferredMode
        if (accountMode != null) safeEnum(accountMode, prefMode) else prefMode
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), AppMode.PASSENGER)

    private val _searchFilter = MutableStateFlow(TripSearchFilter())
    val searchFilter: StateFlow<TripSearchFilter> = _searchFilter.asStateFlow()

    val matchingTrips: StateFlow<List<Trip>> = combine(
        activeTripsState,
        _searchFilter,
        blockedUsersState
    ) { tripsState, filter, blocksState ->
        val trips = (tripsState as? UiState.Success)?.data ?: emptyList()
        val blockedIds = ((blocksState as? UiState.Success)?.data ?: emptyList())
            .map { it.blockedUserId }.toSet()
        RouteMatchingEngine.findMatchingTrips(
            trips = trips,
            pickupId = filter.pickupId,
            destinationId = filter.destinationId,
            travelDate = filter.travelDate,
            seatsNeeded = filter.seatsNeeded,
            blockedUserIds = blockedIds,
            currentUserId = currentUserId
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    private val _bookingContacts = MutableStateFlow<Map<String, List<BookingContact>>>(emptyMap())
    val bookingContacts: StateFlow<Map<String, List<BookingContact>>> = _bookingContacts.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        viewModelScope.launch {
            firebaseUser?.let { user ->
                repository.ensureAccountInitialized(user).onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Account setup error"
                }
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun switchMode(mode: AppMode) {
        viewModelScope.launch {
            preferences.setPreferredMode(mode)
            repository.updatePreferredMode(mode)
        }
    }

    fun updateSearchFilter(
        pickupId: String?,
        destinationId: String?,
        travelDate: String?,
        seatsNeeded: Int
    ) {
        _searchFilter.value = TripSearchFilter(
            pickupId = pickupId?.takeIf { it.isNotBlank() },
            destinationId = destinationId?.takeIf { it.isNotBlank() },
            travelDate = travelDate?.takeIf { it.isNotBlank() },
            seatsNeeded = seatsNeeded.coerceIn(1, 6)
        )
        if (!pickupId.isNullOrBlank() && !destinationId.isNullOrBlank()) {
            viewModelScope.launch {
                localDb.recentRouteSearchDao().upsert(
                    RecentRouteSearchEntity(
                        routeKey = "${pickupId}_$destinationId",
                        pickupId = pickupId,
                        pickupName = LocationCatalog.nameFor(pickupId),
                        destinationId = destinationId,
                        destinationName = LocationCatalog.nameFor(destinationId),
                        searchedAtMillis = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun clearSearchFilter() {
        _searchFilter.value = TripSearchFilter()
    }

    private fun currentAccountOrNull(): UserAccount? =
        (userAccountState.value as? UiState.Success)?.data

    private fun currentPublicProfileOrNull(): PublicProfile? =
        (publicProfileState.value as? UiState.Success)?.data

    private fun runAction(
        successMessage: String? = null,
        onSuccess: () -> Unit = {},
        block: suspend () -> Result<Any?>
    ) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = block()
                result.onSuccess {
                    if (successMessage != null) _snackbarMessage.value = successMessage
                    onSuccess()
                }.onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Operation failed"
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun saveProfile(
        fullName: String,
        phone: String,
        homeTownId: String,
        bio: String,
        emergencyName: String,
        emergencyPhone: String,
        emergencyRelation: String,
        onDone: () -> Unit = {}
    ) = runAction("Profile & safety details saved", onDone) {
        preferences.setHomeTownId(homeTownId)
        repository.updateProfileAndSafety(
            fullName = fullName,
            rawPhone = phone,
            homeTownId = homeTownId,
            bio = bio,
            emergencyName = emergencyName,
            rawEmergencyPhone = emergencyPhone,
            emergencyRelation = emergencyRelation
        )
    }

    fun saveVehicle(
        existingId: String?,
        registrationNumber: String,
        make: String,
        model: String,
        color: String,
        vehicleType: VehicleType,
        passengerCapacity: Int,
        onDone: () -> Unit = {}
    ) = runAction(if (existingId == null) "Vehicle added" else "Vehicle updated", onDone) {
        repository.saveVehicle(
            existingId = existingId,
            registrationNumber = registrationNumber,
            make = make,
            model = model,
            color = color,
            vehicleType = vehicleType,
            passengerCapacity = passengerCapacity
        )
    }

    fun deleteVehicle(vehicleId: String) = runAction("Vehicle removed") {
        repository.deleteVehicle(vehicleId)
    }

    fun publishTrip(
        vehicle: Vehicle,
        stopIds: List<String>,
        departureDate: String,
        departureTime: String,
        availableSeats: Int,
        pricePerSeatZmw: Int,
        luggagePolicy: String,
        smokingAllowed: Boolean,
        petsAllowed: Boolean,
        additionalNotes: String,
        onDone: () -> Unit = {}
    ) {
        val account = currentAccountOrNull()
        if (account == null) {
            _snackbarMessage.value = "Account still loading, please try again."
            return
        }
        val stopNames = stopIds.map { LocationCatalog.nameFor(it) }
        runAction("Trip published! Passengers along this route can now find it.", onDone) {
            repository.publishTrip(
                account = account,
                publicProfile = currentPublicProfileOrNull(),
                vehicle = vehicle,
                stopIds = stopIds,
                stopNames = stopNames,
                departureDate = departureDate,
                departureTime = departureTime,
                availableSeats = availableSeats,
                pricePerSeatZmw = pricePerSeatZmw,
                luggagePolicy = luggagePolicy,
                smokingAllowed = smokingAllowed,
                petsAllowed = petsAllowed,
                additionalNotes = additionalNotes
            )
        }
    }

    fun updateTripDetails(
        trip: Trip,
        departureDate: String,
        departureTime: String,
        totalSeats: Int,
        pricePerSeatZmw: Int,
        luggagePolicy: String,
        smokingAllowed: Boolean,
        petsAllowed: Boolean,
        additionalNotes: String,
        onDone: () -> Unit = {}
    ) = runAction("Trip updated", onDone) {
        repository.updateTripDetails(
            trip = trip,
            departureDate = departureDate,
            departureTime = departureTime,
            newTotalSeats = totalSeats,
            pricePerSeatZmw = pricePerSeatZmw,
            luggagePolicy = luggagePolicy,
            smokingAllowed = smokingAllowed,
            petsAllowed = petsAllowed,
            additionalNotes = additionalNotes
        )
    }

    fun cancelTrip(tripId: String) = runAction("Trip cancelled") {
        repository.cancelTrip(tripId)
    }

    fun completeTrip(tripId: String) = runAction("Trip marked completed") {
        repository.completeTrip(tripId)
    }

    fun publishRideRequest(
        pickupId: String,
        destinationId: String,
        travelDate: String,
        departurePreference: DeparturePreference,
        preferredTime: String,
        seatsNeeded: Int,
        luggageDetails: String,
        notes: String,
        onDone: () -> Unit = {}
    ) {
        val account = currentAccountOrNull()
        if (account == null) {
            _snackbarMessage.value = "Account still loading, please try again."
            return
        }
        runAction("Ride request posted!", onDone) {
            repository.publishRideRequest(
                account = account,
                pickupId = pickupId,
                pickupName = LocationCatalog.nameFor(pickupId),
                destinationId = destinationId,
                destinationName = LocationCatalog.nameFor(destinationId),
                travelDate = travelDate,
                departurePreference = departurePreference,
                preferredTime = preferredTime,
                seatsNeeded = seatsNeeded,
                luggageDetails = luggageDetails,
                notes = notes
            )
        }
    }

    fun cancelRideRequest(requestId: String) = runAction("Ride request cancelled") {
        repository.cancelRideRequest(requestId)
    }

    fun requestSeatOnTrip(
        trip: Trip,
        pickupId: String,
        destinationId: String,
        seatsRequested: Int,
        notes: String,
        onDone: () -> Unit = {}
    ) {
        val account = currentAccountOrNull()
        if (account == null) {
            _snackbarMessage.value = "Profile still loading."
            return
        }
        runAction("Seat request sent to ${trip.driverName}!", onDone) {
            repository.requestSeatOnTrip(
                passengerAccount = account,
                trip = trip,
                pickupId = pickupId,
                pickupName = LocationCatalog.nameFor(pickupId),
                destinationId = destinationId,
                destinationName = LocationCatalog.nameFor(destinationId),
                seatsRequested = seatsRequested,
                notes = notes
            )
        }
    }

    fun offerSeatForRequest(
        trip: Trip,
        rideRequest: RideRequest,
        onDone: () -> Unit = {}
    ) {
        val account = currentAccountOrNull()
        if (account == null) {
            _snackbarMessage.value = "Profile still loading."
            return
        }
        runAction("Seat offer sent to ${rideRequest.passengerName}!", onDone) {
            repository.offerSeatForRideRequest(
                driverAccount = account,
                trip = trip,
                rideRequest = rideRequest
            )
        }
    }

    fun acceptBookingStep(booking: Booking) {
        val account = currentAccountOrNull()
        if (account == null) {
            _snackbarMessage.value = "Profile still loading."
            return
        }
        if (account.phoneNumber.isBlank()) {
            _snackbarMessage.value = "Please add your phone number in Profile first."
            return
        }
        runAction("Accepted! Awaiting final mutual confirmation.") {
            repository.acceptBookingStep(booking.id)
        }
    }

    fun confirmBooking(booking: Booking) {
        val account = currentAccountOrNull()
        if (account == null) {
            _snackbarMessage.value = "Profile still loading."
            return
        }
        if (account.phoneNumber.isBlank()) {
            _snackbarMessage.value = "Please add your phone number in Profile first."
            return
        }
        runAction("Booking confirmed! Contact details unlocked.", { loadBookingContacts(booking.id) }) {
            repository.confirmBookingAtomic(booking.id)
        }
    }

    fun rejectBooking(booking: Booking) {
        runAction("Booking declined") {
            repository.rejectBooking(booking.id)
        }
    }

    fun cancelBooking(booking: Booking) {
        runAction("Booking cancelled") {
            repository.cancelBookingAtomic(booking.id)
        }
    }

    fun completeBooking(booking: Booking) {
        runAction("Journey marked completed. You can leave a review now!") {
            repository.completeBooking(booking.id)
        }
    }

    fun disputeBooking(bookingId: String) = runAction("Booking flagged as disputed") {
        repository.markBookingDisputed(bookingId)
    }

    fun loadBookingContacts(bookingId: String) {
        viewModelScope.launch {
            repository.getConfirmedContacts(bookingId).onSuccess { contacts ->
                _bookingContacts.value = _bookingContacts.value + (bookingId to contacts)
            }
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(currentUserId, notificationId)
        }
    }

    fun submitReview(booking: Booking, rating: Int, comment: String, onDone: () -> Unit = {}) {
        runAction("Review submitted. Thank you!", onDone) {
            repository.submitReview(booking, rating, comment)
        }
    }

    fun blockUser(targetUid: String, targetName: String, reason: String) =
        runAction("$targetName blocked. Their listings are now hidden.") {
            repository.blockUser(targetUid, targetName, reason)
        }

    fun unblockUser(targetUid: String) = runAction("User unblocked") {
        repository.unblockUser(targetUid)
    }

    fun submitReport(
        reportedUserId: String,
        bookingId: String?,
        reason: ReportReason,
        details: String,
        onDone: () -> Unit = {}
    ) = runAction("Safety report submitted for review.", onDone) {
        repository.submitUserReport(reportedUserId, bookingId, reason, details)
    }
}

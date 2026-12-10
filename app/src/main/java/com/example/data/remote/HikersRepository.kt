package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.R
import com.example.domain.AppMode
import com.example.domain.AppNotification
import com.example.domain.Booking
import com.example.domain.BookingContact
import com.example.domain.BookingStatus
import com.example.domain.DeparturePreference
import com.example.domain.PublicProfile
import com.example.domain.ReportReason
import com.example.domain.Review
import com.example.domain.RideRequest
import com.example.domain.RideRequestStatus
import com.example.domain.Trip
import com.example.domain.TripStatus
import com.example.domain.UserAccount
import com.example.domain.UserBlock
import com.example.domain.Vehicle
import com.example.domain.VehicleType
import com.example.domain.ZambiaFormatters
import com.example.domain.mapOfNonNull
import com.example.domain.serverTimestampValue
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class HikersRepository(
    private val db: FirebaseFirestore,
    private val functions: FirebaseFunctions,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        functions = FirebaseFunctions.getInstance(
            context.applicationContext.getString(R.string.firebase_functions_region)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "User must be signed in with Google before accessing Firestore." }
        return uid
    }

    private fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private suspend fun callFunction(
        name: String,
        payload: Map<String, Any?>
    ): Map<*, *> {
        requireUserId()
        return try {
            val result = functions.getHttpsCallable(name).call(payload).await()
            (result.data as? Map<*, *>) ?: emptyMap<String, Any?>()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fnError = generateSequence(e as Throwable) { it.cause }
                .filterIsInstance<FirebaseFunctionsException>()
                .firstOrNull()
            if (fnError != null) {
                Log.e("HikersFunctions", "Callable $name failed [${fnError.code}]: ${fnError.message}", fnError)
                val friendly = when (fnError.code) {
                    FirebaseFunctionsException.Code.UNAUTHENTICATED ->
                        "Please sign in with Google to continue."
                    FirebaseFunctionsException.Code.PERMISSION_DENIED,
                    FirebaseFunctionsException.Code.FAILED_PRECONDITION,
                    FirebaseFunctionsException.Code.ALREADY_EXISTS,
                    FirebaseFunctionsException.Code.DEADLINE_EXCEEDED,
                    FirebaseFunctionsException.Code.NOT_FOUND,
                    FirebaseFunctionsException.Code.INVALID_ARGUMENT,
                    FirebaseFunctionsException.Code.ABORTED ->
                        fnError.message?.takeIf { it.isNotBlank() } ?: "Unable to complete action."
                    FirebaseFunctionsException.Code.UNAVAILABLE ->
                        "Service temporarily unavailable. Please check your connection and retry."
                    else ->
                        "Backend service error (${fnError.code.name}). Please try again shortly."
                }
                throw IllegalStateException(friendly, fnError)
            }
            Log.e("HikersFunctions", "Callable $name failed: ${e.message}", e)
            throw e
        }
    }

    private fun <T> Flow<T>.logFirestoreErrors(
        expectedUid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // --- Account & Profile Initialization ---

    suspend fun ensureAccountInitialized(firebaseUser: FirebaseUser): Result<Unit> {
        val uid = firebaseUser.uid
        val userPath = "users/$uid"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Authenticated user mismatch." }
            val userRef = db.collection("users").document(uid)
            val publicRef = db.collection("public_profiles").document(uid)
            val userSnap = userRef.get().await()
            val displayName = (firebaseUser.displayName?.takeIf { it.isNotBlank() } ?: "Hikers Traveller").take(80)

            if (!userSnap.exists()) {
                val payload = mapOfNonNull(
                    "userId" to uid,
                    "fullName" to displayName,
                    "email" to firebaseUser.email?.take(120),
                    "phoneNumber" to "",
                    "phoneVerified" to false,
                    "preferredMode" to AppMode.PASSENGER.name,
                    "homeTownId" to "lusaka",
                    "photoUrl" to firebaseUser.photoUrl?.toString()?.take(500),
                    "createdAt" to serverTimestampValue(),
                    "updatedAt" to serverTimestampValue()
                )
                userRef.set(payload).await()
            }

            val publicSnap = publicRef.get().await()
            if (!publicSnap.exists()) {
                val publicPayload = mapOfNonNull(
                    "userId" to uid,
                    "displayName" to displayName,
                    "photoUrl" to firebaseUser.photoUrl?.toString()?.take(500),
                    "hasPhoneOnFile" to false,
                    "ratingTotal" to 0L,
                    "ratingCount" to 0L,
                    "completedJourneys" to 0L,
                    "createdAt" to serverTimestampValue(),
                    "updatedAt" to serverTimestampValue()
                )
                publicRef.set(publicPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            Result.failure(e)
        }
    }

    fun observeUserAccount(userId: String): Flow<UserAccount?> = flow {
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { it.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(userId, OperationType.GET, path)
        )
    }

    fun observePublicProfile(userId: String): Flow<PublicProfile?> = flow {
        val uid = requireUserId()
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "public_profiles/$userId"
        emitAll(
            db.collection("public_profiles").document(userId)
                .snapshots()
                .map { it.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    suspend fun getPublicProfile(userId: String): Result<PublicProfile?> {
        val path = "public_profiles/$userId"
        return try {
            requireUserId()
            val snap = db.collection("public_profiles").document(userId).get().await()
            Result.success(snap.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfileAndSafety(
        fullName: String,
        rawPhone: String,
        homeTownId: String,
        bio: String,
        emergencyName: String,
        rawEmergencyPhone: String,
        emergencyRelation: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val userPath = "users/$uid"
        return try {
            requireUserId()
            val cleanName = fullName.trim()
            require(cleanName.length in 1..80) { "Full name must be 1 to 80 characters." }

            val normalizedPhone = if (rawPhone.isBlank()) "" else {
                ZambiaFormatters.normalizeZambianPhone(rawPhone)
                    ?: throw IllegalArgumentException("Enter a valid Zambian phone number (e.g. 0977123456 or +260977123456).")
            }

            val normalizedEmergencyPhone = if (rawEmergencyPhone.isBlank()) "" else {
                ZambiaFormatters.normalizeZambianPhone(rawEmergencyPhone)
                    ?: throw IllegalArgumentException("Enter a valid Zambian emergency contact number (+260...).")
            }

            val userUpdates = mapOfNonNull(
                "fullName" to cleanName,
                "phoneNumber" to normalizedPhone,
                "homeTownId" to homeTownId.take(64),
                "bio" to bio.trim().take(300),
                "emergencyContactName" to emergencyName.trim().take(80),
                "emergencyContactPhone" to normalizedEmergencyPhone,
                "emergencyContactRelation" to emergencyRelation.trim().take(40),
                "updatedAt" to serverTimestampValue()
            )
            val publicUpdates = mapOfNonNull(
                "displayName" to cleanName,
                "bio" to bio.trim().take(300),
                "hasPhoneOnFile" to normalizedPhone.isNotBlank(),
                "updatedAt" to serverTimestampValue()
            )
            db.runBatch { batch ->
                batch.update(db.collection("users").document(uid), userUpdates)
                batch.update(db.collection("public_profiles").document(uid), publicUpdates)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userPath)
            Result.failure(e)
        }
    }

    suspend fun updatePreferredMode(mode: AppMode): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            requireUserId()
            db.collection("users").document(uid).update(
                mapOf(
                    "preferredMode" to mode.name,
                    "updatedAt" to serverTimestampValue()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Vehicles CRUD ---

    fun observeMyVehicles(userId: String): Flow<List<Vehicle>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "vehicles"
        emitAll(
            db.collection("vehicles")
                .whereEqualTo("driverId", userId)
                .snapshots()
                .map { snap -> snap.toObjects(Vehicle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    suspend fun saveVehicle(
        existingId: String?,
        registrationNumber: String,
        make: String,
        model: String,
        color: String,
        vehicleType: VehicleType,
        passengerCapacity: Int
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val vehicleId = existingId?.takeIf { it.isNotBlank() } ?: newId("veh")
        val path = "vehicles/$vehicleId"
        return try {
            requireUserId()
            val cleanReg = registrationNumber.trim().uppercase()
            val cleanMake = make.trim()
            val cleanModel = model.trim()
            val cleanColor = color.trim()
            require(cleanReg.length in 3..20) { "Registration number must be 3 to 20 characters." }
            require(cleanMake.length in 1..40) { "Vehicle make is required." }
            require(cleanModel.length in 1..40) { "Vehicle model is required." }
            require(cleanColor.length in 1..30) { "Vehicle colour is required." }
            require(passengerCapacity in 1..14) { "Passenger capacity must be between 1 and 14." }

            val docRef = db.collection("vehicles").document(vehicleId)
            if (existingId.isNullOrBlank()) {
                val payload = mapOf(
                    "driverId" to uid,
                    "registrationNumber" to cleanReg,
                    "make" to cleanMake,
                    "model" to cleanModel,
                    "color" to cleanColor,
                    "vehicleType" to vehicleType.name,
                    "passengerCapacity" to passengerCapacity.toLong(),
                    "createdAt" to serverTimestampValue(),
                    "updatedAt" to serverTimestampValue()
                )
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "registrationNumber" to cleanReg,
                    "make" to cleanMake,
                    "model" to cleanModel,
                    "color" to cleanColor,
                    "vehicleType" to vehicleType.name,
                    "passengerCapacity" to passengerCapacity.toLong(),
                    "updatedAt" to serverTimestampValue()
                )
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteVehicle(vehicleId: String): Result<Unit> {
        val path = "vehicles/$vehicleId"
        return try {
            requireUserId()
            require(vehicleId.isNotBlank())
            db.collection("vehicles").document(vehicleId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Trips ---

    fun observeActiveTrips(currentUserId: String): Flow<List<Trip>> = flow {
        if (currentUserId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "trips"
        emitAll(
            db.collection("trips")
                .whereEqualTo("status", TripStatus.ACTIVE.name)
                .snapshots()
                .map { snap -> snap.toObjects(Trip::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(currentUserId, OperationType.LIST, path)
        )
    }

    fun observeMyTrips(userId: String): Flow<List<Trip>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "trips"
        emitAll(
            db.collection("trips")
                .whereEqualTo("driverId", userId)
                .snapshots()
                .map { snap -> snap.toObjects(Trip::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    suspend fun publishTrip(
        account: UserAccount,
        publicProfile: PublicProfile?,
        vehicle: Vehicle,
        stopIds: List<String>,
        stopNames: List<String>,
        departureDate: String,
        departureTime: String,
        availableSeats: Int,
        pricePerSeatZmw: Int,
        luggagePolicy: String,
        smokingAllowed: Boolean,
        petsAllowed: Boolean,
        additionalNotes: String
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val tripId = newId("trip")
        val path = "trips/$tripId"
        return try {
            requireUserId()
            require(account.phoneNumber.isNotBlank()) { "Please add your phone number in Profile before publishing a trip." }
            require(stopIds.size in 2..15 && stopIds.size == stopNames.size) { "Select at least a start and destination town (max 15 stops)." }
            require(stopIds.first() != stopIds.last()) { "Origin and destination must be different towns." }
            require(stopIds.distinct().size == stopIds.size) { "Each stop in the route must be unique." }
            require(ZambiaFormatters.isValidIsoDate(departureDate)) { "Enter departure date as YYYY-MM-DD." }
            require(ZambiaFormatters.isValidTime24h(departureTime)) { "Enter departure time as HH:mm (24-hour)." }
            require(availableSeats in 1..vehicle.passengerCapacity.toInt()) { "Seats must be between 1 and vehicle capacity (${vehicle.passengerCapacity})." }
            require(pricePerSeatZmw in 1..50000) { "Price per seat must be between K1 and K50,000." }

            val payload = mapOfNonNull(
                "driverId" to uid,
                "driverName" to account.fullName.ifBlank { "Hikers Driver" }.take(80),
                "driverHasPhone" to account.phoneNumber.isNotBlank(),
                "driverRatingAvg" to (publicProfile?.averageRating ?: 0.0),
                "driverRatingCount" to (publicProfile?.ratingCount ?: 0L),
                "vehicleId" to vehicle.id,
                "vehicleSummary" to vehicle.summary().take(120),
                "originId" to stopIds.first(),
                "originName" to stopNames.first(),
                "destinationId" to stopIds.last(),
                "destinationName" to stopNames.last(),
                "stopIds" to stopIds,
                "stopNames" to stopNames,
                "departureDate" to departureDate,
                "departureTime" to departureTime,
                "totalSeats" to availableSeats.toLong(),
                "availableSeats" to availableSeats.toLong(),
                "pricePerSeatZmw" to pricePerSeatZmw.toLong(),
                "luggagePolicy" to luggagePolicy.trim().take(120).takeIf { it.isNotEmpty() },
                "smokingAllowed" to smokingAllowed,
                "petsAllowed" to petsAllowed,
                "additionalNotes" to additionalNotes.trim().take(300).takeIf { it.isNotEmpty() },
                "status" to TripStatus.ACTIVE.name,
                "createdAt" to serverTimestampValue(),
                "updatedAt" to serverTimestampValue()
            )
            db.collection("trips").document(tripId).set(payload).await()
            Result.success(tripId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTripDetails(
        trip: Trip,
        departureDate: String,
        departureTime: String,
        newTotalSeats: Int,
        pricePerSeatZmw: Int,
        luggagePolicy: String,
        smokingAllowed: Boolean,
        petsAllowed: Boolean,
        additionalNotes: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(trip.driverId == uid) { "Only the trip driver can edit this trip." }
            check(trip.status == TripStatus.ACTIVE.name) { "Only active trips can be edited." }
            val bookedSeats = (trip.totalSeats - trip.availableSeats).coerceAtLeast(0L).toInt()
            require(newTotalSeats >= bookedSeats) {
                "Cannot reduce total seats below $bookedSeats already confirmed seat(s)."
            }
            require(newTotalSeats in 1..14) { "Total seats must be 1 to 14." }
            require(pricePerSeatZmw in 1..50000) { "Price must be K1 to K50,000." }
            require(ZambiaFormatters.isValidIsoDate(departureDate)) { "Invalid departure date." }
            require(ZambiaFormatters.isValidTime24h(departureTime)) { "Invalid departure time." }

            callFunction(
                "updateTripDetails",
                mapOfNonNull(
                    "tripId" to trip.id,
                    "departureDate" to departureDate,
                    "departureTime" to departureTime,
                    "totalSeats" to newTotalSeats,
                    "pricePerSeatZmw" to pricePerSeatZmw,
                    "luggagePolicy" to luggagePolicy.trim().take(120).takeIf { it.isNotEmpty() },
                    "smokingAllowed" to smokingAllowed,
                    "petsAllowed" to petsAllowed,
                    "additionalNotes" to additionalNotes.trim().take(300).takeIf { it.isNotEmpty() }
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun cancelTrip(tripId: String, reason: String? = null): Result<Unit> {
        return try {
            require(tripId.isNotBlank()) { "Trip ID is required." }
            callFunction(
                "cancelTrip",
                mapOfNonNull(
                    "tripId" to tripId,
                    "reason" to reason?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun completeTrip(tripId: String): Result<Unit> {
        return try {
            require(tripId.isNotBlank()) { "Trip ID is required." }
            callFunction("completeTrip", mapOf("tripId" to tripId))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Ride Requests ---

    fun observeOpenRideRequests(currentUserId: String): Flow<List<RideRequest>> = flow {
        if (currentUserId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "ride_requests"
        emitAll(
            db.collection("ride_requests")
                .whereEqualTo("status", RideRequestStatus.OPEN.name)
                .snapshots()
                .map { snap -> snap.toObjects(RideRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(currentUserId, OperationType.LIST, path)
        )
    }

    fun observeMyRideRequests(userId: String): Flow<List<RideRequest>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "ride_requests"
        emitAll(
            db.collection("ride_requests")
                .whereEqualTo("passengerId", userId)
                .snapshots()
                .map { snap -> snap.toObjects(RideRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    suspend fun publishRideRequest(
        account: UserAccount,
        pickupId: String,
        pickupName: String,
        destinationId: String,
        destinationName: String,
        travelDate: String,
        departurePreference: DeparturePreference,
        preferredTime: String,
        seatsNeeded: Int,
        luggageDetails: String,
        notes: String
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val reqId = newId("req")
        val path = "ride_requests/$reqId"
        return try {
            requireUserId()
            require(account.phoneNumber.isNotBlank()) { "Please add your phone number in Profile before posting a ride request." }
            require(pickupId.isNotBlank() && destinationId.isNotBlank() && pickupId != destinationId) {
                "Pickup and destination towns must be different."
            }
            val effectiveDate = if (departurePreference == DeparturePreference.LEAVING_NOW) {
                ZambiaFormatters.todayLusakaDate()
            } else {
                require(ZambiaFormatters.isValidIsoDate(travelDate)) { "Enter travel date as YYYY-MM-DD." }
                travelDate
            }
            val effectiveTime = if (departurePreference == DeparturePreference.LEAVING_NOW) {
                ZambiaFormatters.nowLusakaTime()
            } else {
                require(ZambiaFormatters.isValidTime24h(preferredTime)) { "Enter preferred time as HH:mm." }
                preferredTime
            }
            require(seatsNeeded in 1..6) { "Seats needed must be between 1 and 6." }

            val nowMillis = System.currentTimeMillis()
            val expiresAtMillis = if (departurePreference == DeparturePreference.LEAVING_NOW) {
                nowMillis + 4L * 60L * 60L * 1000L // 4 hours window for Leaving Now
            } else {
                nowMillis + 7L * 24L * 60L * 60L * 1000L
            }

            val payload = mapOfNonNull(
                "passengerId" to uid,
                "passengerName" to account.fullName.ifBlank { "Hikers Passenger" }.take(80),
                "passengerHasPhone" to account.phoneNumber.isNotBlank(),
                "pickupId" to pickupId,
                "pickupName" to pickupName,
                "destinationId" to destinationId,
                "destinationName" to destinationName,
                "travelDate" to effectiveDate,
                "departurePreference" to departurePreference.name,
                "preferredTime" to effectiveTime,
                "seatsNeeded" to seatsNeeded.toLong(),
                "luggageDetails" to luggageDetails.trim().take(120).takeIf { it.isNotEmpty() },
                "notes" to notes.trim().take(300).takeIf { it.isNotEmpty() },
                "status" to RideRequestStatus.OPEN.name,
                "expiresAtMillis" to expiresAtMillis,
                "createdAt" to serverTimestampValue(),
                "updatedAt" to serverTimestampValue()
            )
            db.collection("ride_requests").document(reqId).set(payload).await()
            Result.success(reqId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelRideRequest(requestId: String): Result<Unit> {
        return try {
            require(requestId.isNotBlank()) { "Ride request ID is required." }
            callFunction("cancelRideRequest", mapOf("requestId" to requestId))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Bookings & Two-Way Mutual Confirmation Lifecycle ---

    fun observeMyBookings(userId: String): Flow<List<Booking>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "bookings"
        emitAll(
            db.collection("bookings")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap -> snap.toObjects(Booking::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    /**
     * Flow A Step 2: Passenger requests a seat on a published Trip -> PENDING_DRIVER.
     */
    suspend fun requestSeatOnTrip(
        passengerAccount: UserAccount,
        trip: Trip,
        pickupId: String,
        pickupName: String,
        destinationId: String,
        destinationName: String,
        seatsRequested: Int,
        notes: String
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            requireUserId()
            require(passengerAccount.phoneNumber.isNotBlank()) {
                "Please add your phone number in Profile before requesting a seat."
            }
            require(trip.driverId != uid) { "You cannot book a seat on your own trip." }
            require(seatsRequested in 1..6 && seatsRequested <= trip.availableSeats) {
                "Requested seats ($seatsRequested) exceed available seats (${trip.availableSeats})."
            }

            val response = callFunction(
                "requestSeat",
                mapOfNonNull(
                    "tripId" to trip.id,
                    "pickupId" to pickupId,
                    "pickupName" to pickupName,
                    "destinationId" to destinationId,
                    "destinationName" to destinationName,
                    "seatsRequested" to seatsRequested,
                    "notes" to notes.trim().take(300).takeIf { it.isNotEmpty() }
                )
            )
            val bookingId = response["bookingId"] as? String ?: ""
            Result.success(bookingId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Flow B Step 2: Driver offers a seat on their active Trip for a matching RideRequest -> PENDING_PASSENGER.
     */
    suspend fun offerSeatForRideRequest(
        driverAccount: UserAccount,
        trip: Trip,
        rideRequest: RideRequest
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            requireUserId()
            require(driverAccount.phoneNumber.isNotBlank()) {
                "Please add your phone number in Profile before offering a seat."
            }
            require(trip.driverId == uid) { "Select one of your own active trips." }
            require(rideRequest.passengerId != uid) { "You cannot offer a seat to your own request." }
            require(trip.availableSeats >= rideRequest.seatsNeeded) {
                "Trip only has ${trip.availableSeats} available seat(s)."
            }

            val response = callFunction(
                "offerSeat",
                mapOf(
                    "tripId" to trip.id,
                    "rideRequestId" to rideRequest.id
                )
            )
            val bookingId = response["bookingId"] as? String ?: ""
            Result.success(bookingId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Step 4 (Accept):
     * - Flow A: Driver accepts PENDING_DRIVER -> PENDING_PASSENGER (asks passenger to confirm)
     * - Flow B: Passenger accepts PENDING_PASSENGER -> PENDING_DRIVER (asks driver to confirm)
     */
    suspend fun acceptBookingStep(bookingId: String): Result<Unit> {
        return try {
            require(bookingId.isNotBlank()) { "Booking ID is required." }
            callFunction("acceptBooking", mapOf("bookingId" to bookingId))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Step 6 (Final Mutual Confirmation with Atomic Seat Decrement Transaction on Server):
     * - Flow A: Passenger confirms PENDING_PASSENGER -> CONFIRMED
     * - Flow B: Driver confirms PENDING_DRIVER -> CONFIRMED
     */
    suspend fun confirmBookingAtomic(bookingId: String): Result<Unit> {
        return try {
            require(bookingId.isNotBlank()) { "Booking ID is required." }
            callFunction("confirmBooking", mapOf("bookingId" to bookingId))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun rejectBooking(bookingId: String): Result<Unit> {
        return try {
            require(bookingId.isNotBlank()) { "Booking ID is required." }
            callFunction("rejectBooking", mapOf("bookingId" to bookingId))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun cancelBookingAtomic(bookingId: String, reason: String? = null): Result<Unit> {
        return try {
            require(bookingId.isNotBlank()) { "Booking ID is required." }
            callFunction(
                "cancelBooking",
                mapOfNonNull(
                    "bookingId" to bookingId,
                    "reason" to reason?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun completeBooking(bookingId: String): Result<Unit> {
        return try {
            require(bookingId.isNotBlank()) { "Booking ID is required." }
            callFunction("completeBooking", mapOf("bookingId" to bookingId))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markBookingDisputed(bookingId: String, reason: String? = null): Result<Unit> {
        return try {
            require(bookingId.isNotBlank()) { "Booking ID is required." }
            callFunction(
                "disputeBooking",
                mapOfNonNull(
                    "bookingId" to bookingId,
                    "reason" to reason?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Post-Confirmation Contact Exchange ---

    suspend fun getConfirmedContacts(bookingId: String): Result<List<BookingContact>> {
        val path = "bookings/$bookingId/contacts"
        return try {
            val uid = requireUserId()
            val snap = db.collection("bookings").document(bookingId)
                .collection("contacts")
                .whereArrayContains("participantUids", uid)
                .get()
                .await()
            val contacts = snap.toObjects(BookingContact::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(contacts)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    // --- Notifications ---

    fun observeNotifications(userId: String): Flow<List<AppNotification>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/notifications"
        emitAll(
            db.collection("users").document(userId)
                .collection("notifications")
                .snapshots()
                .map { snap -> snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    suspend fun markNotificationRead(userId: String, notificationId: String): Result<Unit> {
        val path = "users/$userId/notifications/$notificationId"
        return try {
            requireUserId()
            db.collection("users").document(userId)
                .collection("notifications").document(notificationId)
                .update("readFlag", true)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Reviews, Reports & Blocks ---

    fun observePublicReviews(currentUserId: String): Flow<List<Review>> = flow {
        if (currentUserId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "reviews"
        emitAll(
            db.collection("reviews")
                .whereEqualTo("publicVisible", true)
                .snapshots()
                .map { snap -> snap.toObjects(Review::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(currentUserId, OperationType.LIST, path)
        )
    }

    suspend fun submitReview(
        booking: Booking,
        rating: Int,
        comment: String
    ): Result<Unit> {
        return try {
            require(booking.statusEnum() == BookingStatus.COMPLETED) {
                "Reviews can only be submitted after a journey is marked Completed."
            }
            require(rating in 1..5) { "Rating must be 1 to 5 stars." }
            callFunction(
                "submitReview",
                mapOf(
                    "bookingId" to booking.id,
                    "rating" to rating,
                    "comment" to comment.trim().take(400)
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeBlockedUsers(userId: String): Flow<List<UserBlock>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/blocks"
        emitAll(
            db.collection("users").document(userId)
                .collection("blocks")
                .snapshots()
                .map { snap -> snap.toObjects(UserBlock::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    suspend fun blockUser(blockedUserId: String, blockedUserName: String, reason: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/blocks/$blockedUserId"
        return try {
            requireUserId()
            require(blockedUserId != uid) { "Cannot block yourself." }
            db.collection("users").document(uid)
                .collection("blocks").document(blockedUserId)
                .set(
                    mapOfNonNull(
                        "blockerId" to uid,
                        "blockedUserId" to blockedUserId,
                        "blockedUserName" to blockedUserName.ifBlank { "User" }.take(80),
                        "reason" to reason.trim().take(200).takeIf { it.isNotEmpty() },
                        "createdAt" to serverTimestampValue()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(blockedUserId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/blocks/$blockedUserId"
        return try {
            requireUserId()
            db.collection("users").document(uid)
                .collection("blocks").document(blockedUserId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun submitUserReport(
        reportedUserId: String,
        bookingId: String?,
        reason: ReportReason,
        details: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val reportId = newId("rep")
        val path = "reports/$reportId"
        return try {
            requireUserId()
            require(reportedUserId != uid) { "Cannot report yourself." }
            val cleanDetails = details.trim()
            require(cleanDetails.length in 5..500) { "Please provide at least 5 characters describing the issue." }
            db.collection("reports").document(reportId).set(
                mapOfNonNull(
                    "reporterId" to uid,
                    "reportedUserId" to reportedUserId,
                    "bookingId" to bookingId?.takeIf { it.isNotBlank() },
                    "reason" to reason.name,
                    "details" to cleanDetails,
                    "status" to "OPEN",
                    "createdAt" to serverTimestampValue()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}

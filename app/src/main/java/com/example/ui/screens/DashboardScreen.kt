package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AirlineSeatReclineNormal
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SmokeFree
import androidx.compose.material.icons.filled.SmokingRooms
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.RecentRouteSearchEntity
import com.example.domain.AppMode
import com.example.domain.AppNotification
import com.example.domain.Booking
import com.example.domain.BookingStatus
import com.example.domain.LocationCatalog
import com.example.domain.RideRequest
import com.example.domain.RideRequestStatus
import com.example.domain.RouteMatchingEngine
import com.example.domain.Trip
import com.example.domain.TripStatus
import com.example.domain.UserAccount
import com.example.domain.UserBlock
import com.example.domain.ZambiaFormatters
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ModeSwitcherPill
import com.example.ui.components.RideRequestCard
import com.example.ui.components.RouteStopsStrip
import com.example.ui.components.TownPickerSheet
import com.example.ui.components.TripCard
import com.example.ui.state.TripSearchFilter
import com.example.ui.state.UiState

@Composable
fun DashboardScreen(
    activeMode: AppMode,
    userAccount: UserAccount?,
    searchFilter: TripSearchFilter,
    matchingTrips: List<Trip>,
    activeTripsState: UiState<List<Trip>>,
    myTripsState: UiState<List<Trip>>,
    openRequestsState: UiState<List<RideRequest>>,
    myRequestsState: UiState<List<RideRequest>>,
    myBookingsState: UiState<List<Booking>>,
    notificationsState: UiState<List<AppNotification>>,
    blockedUsersState: UiState<List<UserBlock>>,
    recentSearches: List<RecentRouteSearchEntity>,
    onSwitchMode: (AppMode) -> Unit,
    onUpdateSearchFilter: (String?, String?, String?, Int) -> Unit,
    onClearSearchFilter: () -> Unit,
    onRequestSeat: (Trip, String, String, Int, String, () -> Unit) -> Unit,
    onOfferSeat: (Trip, RideRequest, () -> Unit) -> Unit,
    onCancelRideRequest: (String) -> Unit,
    onCancelTrip: (String) -> Unit,
    onCompleteTrip: (String) -> Unit,
    onMarkNotificationRead: (String) -> Unit,
    onNavigateToPublish: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToBookings: () -> Unit
) {
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var selectedTripForBooking by remember { mutableStateOf<Trip?>(null) }
    var selectedRequestForOffer by remember { mutableStateOf<RideRequest?>(null) }

    val notifications = (notificationsState as? UiState.Success)?.data ?: emptyList()
    val unreadCount = notifications.count { !it.readFlag }
    val needsPhoneBanner = userAccount != null && userAccount.phoneNumber.isBlank()

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Header Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ModeSwitcherPill(
                    activeMode = activeMode,
                    onSwitchMode = onSwitchMode
                )
                IconButton(
                    onClick = { showNotificationsSheet = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("notifications_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (unreadCount > 0) {
                                Badge { Text(unreadCount.coerceAtMost(99).toString()) }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Notifications,
                            contentDescription = "Notifications"
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = needsPhoneBanner) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateToProfile)
                    .testTag("missing_phone_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Add your +260 phone number in Profile to publish trips or confirm bookings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Setup",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (activeMode == AppMode.PASSENGER) {
            PassengerDashboardContent(
                searchFilter = searchFilter,
                matchingTrips = matchingTrips,
                activeTripsState = activeTripsState,
                myRequestsState = myRequestsState,
                recentSearches = recentSearches,
                onUpdateSearchFilter = onUpdateSearchFilter,
                onClearSearchFilter = onClearSearchFilter,
                onSelectTrip = { selectedTripForBooking = it },
                onCancelRideRequest = onCancelRideRequest,
                onNavigateToPublish = onNavigateToPublish
            )
        } else {
            DriverDashboardContent(
                myTripsState = myTripsState,
                openRequestsState = openRequestsState,
                myBookingsState = myBookingsState,
                blockedUsersState = blockedUsersState,
                onOfferSeatClick = { selectedRequestForOffer = it },
                onCancelTrip = onCancelTrip,
                onCompleteTrip = onCompleteTrip,
                onNavigateToPublish = onNavigateToPublish,
                onNavigateToBookings = onNavigateToBookings
            )
        }
    }

    if (showNotificationsSheet) {
        NotificationsBottomSheet(
            notifications = notifications,
            onMarkRead = onMarkNotificationRead,
            onDismiss = { showNotificationsSheet = false },
            onOpenBookings = {
                showNotificationsSheet = false
                onNavigateToBookings()
            }
        )
    }

    selectedTripForBooking?.let { trip ->
        TripDetailAndRequestSheet(
            trip = trip,
            initialPickupId = searchFilter.pickupId ?: trip.originId,
            initialDestId = searchFilter.destinationId ?: trip.destinationId,
            initialSeats = searchFilter.seatsNeeded,
            onDismiss = { selectedTripForBooking = null },
            onConfirmRequest = { pickupId, destId, seats, notes ->
                onRequestSeat(trip, pickupId, destId, seats, notes) {
                    selectedTripForBooking = null
                    onNavigateToBookings()
                }
            }
        )
    }

    selectedRequestForOffer?.let { req ->
        val myActiveTrips = ((myTripsState as? UiState.Success)?.data ?: emptyList())
            .filter {
                it.status == TripStatus.ACTIVE.name &&
                    it.availableSeats >= req.seatsNeeded &&
                    RouteMatchingEngine.matchesOrderedRoute(it.stopIds, req.pickupId, req.destinationId)
            }
        OfferSeatDialog(
            rideRequest = req,
            compatibleTrips = myActiveTrips,
            onDismiss = { selectedRequestForOffer = null },
            onOffer = { trip ->
                onOfferSeat(trip, req) {
                    selectedRequestForOffer = null
                    onNavigateToBookings()
                }
            }
        )
    }
}

@Composable
private fun PassengerDashboardContent(
    searchFilter: TripSearchFilter,
    matchingTrips: List<Trip>,
    activeTripsState: UiState<List<Trip>>,
    myRequestsState: UiState<List<RideRequest>>,
    recentSearches: List<RecentRouteSearchEntity>,
    onUpdateSearchFilter: (String?, String?, String?, Int) -> Unit,
    onClearSearchFilter: () -> Unit,
    onSelectTrip: (Trip) -> Unit,
    onCancelRideRequest: (String) -> Unit,
    onNavigateToPublish: () -> Unit
) {
    var pickerTarget by remember { mutableStateOf<String?>(null) }
    var draftPickupId by remember(searchFilter.pickupId) { mutableStateOf(searchFilter.pickupId) }
    var draftDestId by remember(searchFilter.destinationId) { mutableStateOf(searchFilter.destinationId) }
    var draftDate by remember(searchFilter.travelDate) { mutableStateOf(searchFilter.travelDate ?: "") }
    var draftSeats by remember(searchFilter.seatsNeeded) { mutableIntStateOf(searchFilter.seatsNeeded) }

    val myRequests = ((myRequestsState as? UiState.Success)?.data ?: emptyList())
        .filter { it.status == RideRequestStatus.OPEN.name || it.status == RideRequestStatus.MATCHED.name }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Find an Intercity Ride",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Ordered stop-by-stop route matching",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (searchFilter.pickupId != null || searchFilter.destinationId != null || searchFilter.travelDate != null) {
                            IconButton(
                                onClick = {
                                    draftPickupId = null
                                    draftDestId = null
                                    draftDate = ""
                                    draftSeats = 1
                                    onClearSearchFilter()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear filters")
                            }
                        }
                    }

                    // Pickup & Destination Pickers with Swap
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TownSelectorField(
                                label = "Pickup town",
                                selectedTownId = draftPickupId,
                                placeholder = "Any starting town",
                                onClick = { pickerTarget = "pickup" },
                                testTag = "search_pickup_button"
                            )
                            TownSelectorField(
                                label = "Destination town",
                                selectedTownId = draftDestId,
                                placeholder = "Any destination",
                                onClick = { pickerTarget = "destination" },
                                testTag = "search_destination_button"
                            )
                        }
                        IconButton(
                            onClick = {
                                val oldP = draftPickupId
                                draftPickupId = draftDestId
                                draftDestId = oldP
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                                .testTag("swap_route_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapVert,
                                contentDescription = "Swap pickup and destination",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // Date quick chips + Seats stepper
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())
                        ) {
                            val today = ZambiaFormatters.todayLusakaDate()
                            FilterChip(
                                selected = draftDate.isBlank(),
                                onClick = { draftDate = "" },
                                label = { Text("Any Date") }
                            )
                            FilterChip(
                                selected = draftDate == today,
                                onClick = { draftDate = today },
                                label = { Text("Today") }
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (draftSeats > 1) draftSeats-- },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Remove, contentDescription = "Fewer seats")
                            }
                            Text(
                                text = "$draftSeats seat${if (draftSeats > 1) "s" else ""}",
                                style = MaterialTheme.typography.labelLarge
                            )
                            IconButton(
                                onClick = { if (draftSeats < 6) draftSeats++ },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "More seats")
                            }
                        }
                    }

                    Button(
                        onClick = {
                            onUpdateSearchFilter(
                                draftPickupId,
                                draftDestId,
                                draftDate.ifBlank { null },
                                draftSeats
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("search_trips_button")
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Search Matching Trips")
                    }
                }
            }
        }

        // Recent searches & popular Zambian corridors
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (recentSearches.isNotEmpty()) "Recent & Popular Corridors" else "Popular Zambian Corridors",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    recentSearches.forEach { recent ->
                        AssistChip(
                            onClick = {
                                draftPickupId = recent.pickupId
                                draftDestId = recent.destinationId
                                onUpdateSearchFilter(recent.pickupId, recent.destinationId, draftDate.ifBlank { null }, draftSeats)
                            },
                            label = { Text("${recent.pickupName} → ${recent.destinationName}") }
                        )
                    }
                    LocationCatalog.popularCorridors.forEach { corridor ->
                        val fromId = corridor.stopIds.first()
                        val toId = corridor.stopIds.last()
                        AssistChip(
                            onClick = {
                                draftPickupId = fromId
                                draftDestId = toId
                                onUpdateSearchFilter(fromId, toId, draftDate.ifBlank { null }, draftSeats)
                            },
                            leadingIcon = { Icon(Icons.Filled.Route, null, Modifier.size(16.dp)) },
                            label = { Text("${LocationCatalog.nameFor(fromId)} → ${LocationCatalog.nameFor(toId)}") }
                        )
                    }
                }
            }
        }

        // My Open Ride Requests
        if (myRequests.isNotEmpty()) {
            item {
                Text(
                    text = "My Active Ride Requests",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            items(myRequests, key = { "myreq_${it.id}" }) { req ->
                RideRequestCard(
                    request = req,
                    actionLabel = if (req.status == RideRequestStatus.OPEN.name) "Cancel Request" else null,
                    onActionClick = if (req.status == RideRequestStatus.OPEN.name) {
                        { onCancelRideRequest(req.id) }
                    } else null
                )
            }
        }

        // Matching Trips Results
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Available Trips (${matchingTrips.size})",
                    style = MaterialTheme.typography.titleLarge
                )
                TextButton(onClick = onNavigateToPublish) {
                    Text("Post Request Instead")
                }
            }
        }

        when (activeTripsState) {
            is UiState.Loading -> {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Text(
                            text = activeTripsState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                if (matchingTrips.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = "No matching trips right now",
                            subtitle = "Post a ride request for this route so drivers heading your direction can send you a seat offer.",
                            actionLabel = "Post Ride Request",
                            onAction = onNavigateToPublish
                        )
                    }
                } else {
                    items(matchingTrips, key = { it.id }) { trip ->
                        TripCard(
                            trip = trip,
                            highlightPickupName = searchFilter.pickupId?.let { LocationCatalog.nameFor(it) },
                            highlightDestName = searchFilter.destinationId?.let { LocationCatalog.nameFor(it) },
                            onClick = { onSelectTrip(trip) }
                        )
                    }
                }
            }
        }
    }

    if (pickerTarget != null) {
        val isPickup = pickerTarget == "pickup"
        TownPickerSheet(
            title = if (isPickup) "Select Pickup Town" else "Select Destination Town",
            selectedTownId = if (isPickup) draftPickupId else draftDestId,
            excludedTownIds = setOfNotNull(if (isPickup) draftDestId else draftPickupId),
            onSelect = { town ->
                if (isPickup) draftPickupId = town.id else draftDestId = town.id
                pickerTarget = null
            },
            onDismiss = { pickerTarget = null }
        )
    }
}

@Composable
private fun DriverDashboardContent(
    myTripsState: UiState<List<Trip>>,
    openRequestsState: UiState<List<RideRequest>>,
    myBookingsState: UiState<List<Booking>>,
    blockedUsersState: UiState<List<UserBlock>>,
    onOfferSeatClick: (RideRequest) -> Unit,
    onCancelTrip: (String) -> Unit,
    onCompleteTrip: (String) -> Unit,
    onNavigateToPublish: () -> Unit,
    onNavigateToBookings: () -> Unit
) {
    val myTrips = (myTripsState as? UiState.Success)?.data ?: emptyList()
    val activeDriverTrips = myTrips.filter { it.status == TripStatus.ACTIVE.name }
    val openRequests = (openRequestsState as? UiState.Success)?.data ?: emptyList()
    val blockedIds = ((blockedUsersState as? UiState.Success)?.data ?: emptyList()).map { it.blockedUserId }.toSet()
    val bookings = (myBookingsState as? UiState.Success)?.data ?: emptyList()
    val pendingDriverActions = bookings.count { it.statusEnum() == BookingStatus.PENDING_DRIVER }

    var selectedTripFilterId by remember { mutableStateOf<String?>(null) }
    val tripsForMatching = if (selectedTripFilterId != null) {
        activeDriverTrips.filter { it.id == selectedTripFilterId }
    } else activeDriverTrips

    val matchedRequests = remember(tripsForMatching, openRequests, blockedIds) {
        tripsForMatching.flatMap { trip ->
            RouteMatchingEngine.findMatchingRequestsForTrip(trip, openRequests, blockedIds)
        }.distinctBy { it.id }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Summary Stats Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DriverStatTile(
                    label = "Active Trips",
                    value = activeDriverTrips.size.toString(),
                    modifier = Modifier.weight(1f),
                    onClick = {}
                )
                DriverStatTile(
                    label = "Action Needed",
                    value = pendingDriverActions.toString(),
                    highlight = pendingDriverActions > 0,
                    modifier = Modifier.weight(1f),
                    onClick = onNavigateToBookings
                )
                DriverStatTile(
                    label = "Matches",
                    value = matchedRequests.size.toString(),
                    modifier = Modifier.weight(1f),
                    onClick = {}
                )
            }
        }

        // My Published Trips
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "My Published Trips",
                    style = MaterialTheme.typography.titleLarge
                )
                FilledTonalButton(
                    onClick = onNavigateToPublish,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("driver_publish_trip_cta")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Publish Trip")
                }
            }
        }

        if (myTrips.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No trips published yet",
                    subtitle = "Publish your next intercity drive with ordered town stops so passengers along your route can book seats.",
                    actionLabel = "Publish a Trip",
                    onAction = onNavigateToPublish
                )
            }
        } else {
            items(myTrips.sortedByDescending { it.createdAt?.seconds ?: 0L }, key = { it.id }) { trip ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${trip.originName} → ${trip.destinationName}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${ZambiaFormatters.formatDateForDisplay(trip.departureDate)} · ${trip.departureTime} CAT · ${ZambiaFormatters.formatZmw(trip.pricePerSeatZmw)}/seat",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = when (trip.status) {
                                    TripStatus.ACTIVE.name -> MaterialTheme.colorScheme.primaryContainer
                                    TripStatus.COMPLETED.name -> MaterialTheme.colorScheme.secondaryContainer
                                    else -> MaterialTheme.colorScheme.errorContainer
                                }
                            ) {
                                Text(
                                    text = trip.status,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        RouteStopsStrip(stopNames = trip.stopNames)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${trip.availableSeats} of ${trip.totalSeats} seats open",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (trip.status == TripStatus.ACTIVE.name) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { onCancelTrip(trip.id) }) {
                                        Text("Cancel")
                                    }
                                    Button(onClick = { onCompleteTrip(trip.id) }) {
                                        Text("Complete")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Direction B: Matching Passenger Requests
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Matching Passenger Requests",
                    style = MaterialTheme.typography.titleLarge
                )
                if (activeDriverTrips.size > 1) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedTripFilterId == null,
                            onClick = { selectedTripFilterId = null },
                            label = { Text("All My Active Trips") }
                        )
                        activeDriverTrips.forEach { trip ->
                            FilterChip(
                                selected = selectedTripFilterId == trip.id,
                                onClick = { selectedTripFilterId = trip.id },
                                label = { Text("${trip.originName} → ${trip.destinationName}") }
                            )
                        }
                    }
                }
            }
        }

        if (matchedRequests.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = if (activeDriverTrips.isEmpty()) {
                            "Publish an active trip to automatically discover passenger requests along your route."
                        } else {
                            "No open passenger requests match your active routes right now."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(matchedRequests, key = { "matchreq_${it.id}" }) { req ->
                RideRequestCard(
                    request = req,
                    actionLabel = "Offer Seat",
                    onActionClick = { onOfferSeatClick(req) }
                )
            }
        }
    }
}

@Composable
private fun DriverStatTile(
    label: String,
    value: String,
    highlight: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = if (highlight) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = if (highlight) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun TownSelectorField(
    label: String,
    selectedTownId: String?,
    placeholder: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.LocationOn,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = selectedTownId?.let { LocationCatalog.nameFor(it) } ?: placeholder,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selectedTownId != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripDetailAndRequestSheet(
    trip: Trip,
    initialPickupId: String,
    initialDestId: String,
    initialSeats: Int,
    onDismiss: () -> Unit,
    onConfirmRequest: (String, String, Int, String) -> Unit
) {
    val validPickupId = if (initialPickupId in trip.stopIds && trip.stopIds.indexOf(initialPickupId) < trip.stopIds.lastIndex) {
        initialPickupId
    } else trip.originId

    val validDestId = if (
        initialDestId in trip.stopIds &&
        trip.stopIds.indexOf(initialDestId) > trip.stopIds.indexOf(validPickupId)
    ) {
        initialDestId
    } else trip.destinationId

    var pickupId by remember { mutableStateOf(validPickupId) }
    var destId by remember { mutableStateOf(validDestId) }
    var seats by remember { mutableIntStateOf(initialSeats.coerceIn(1, trip.availableSeats.toInt().coerceAtLeast(1))) }
    var notes by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "${trip.originName} → ${trip.destinationName}",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "${ZambiaFormatters.formatDateForDisplay(trip.departureDate)} at ${trip.departureTime} CAT",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            RouteStopsStrip(
                stopNames = trip.stopNames,
                highlightStart = LocationCatalog.nameFor(pickupId),
                highlightEnd = LocationCatalog.nameFor(destId)
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.DirectionsCar, null, tint = MaterialTheme.colorScheme.primary)
                        Text(trip.vehicleSummary, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        text = "Driver: ${trip.driverName} · Phone stays private until mutual confirmation",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                if (trip.smokingAllowed) Icons.Filled.SmokingRooms else Icons.Filled.SmokeFree,
                                null,
                                Modifier.size(16.dp)
                            )
                            Text(if (trip.smokingAllowed) "Smoking OK" else "No Smoking", style = MaterialTheme.typography.labelSmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Filled.Pets, null, Modifier.size(16.dp))
                            Text(if (trip.petsAllowed) "Pets OK" else "No Pets", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (!trip.luggagePolicy.isNullOrBlank()) {
                        Text("Luggage: ${trip.luggagePolicy}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (!trip.additionalNotes.isNullOrBlank()) {
                        Text("Note: ${trip.additionalNotes}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // Pick boarding & alighting stop along this route
            Text("Your Boarding & Drop-off Stops", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                trip.stopIds.dropLast(1).forEachIndexed { idx, stopId ->
                    FilterChip(
                        selected = pickupId == stopId,
                        onClick = {
                            pickupId = stopId
                            if (trip.stopIds.indexOf(destId) <= idx) {
                                destId = trip.stopIds.last()
                            }
                        },
                        label = { Text("From: ${trip.stopNames[idx]}") }
                    )
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val minDestIdx = trip.stopIds.indexOf(pickupId) + 1
                for (idx in minDestIdx until trip.stopIds.size) {
                    val stopId = trip.stopIds[idx]
                    FilterChip(
                        selected = destId == stopId,
                        onClick = { destId = stopId },
                        label = { Text("To: ${trip.stopNames[idx]}") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.AirlineSeatReclineNormal, null, tint = MaterialTheme.colorScheme.primary)
                    Text("Seats to request", style = MaterialTheme.typography.titleSmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (seats > 1) seats-- }, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Filled.Remove, contentDescription = "Decrease seats")
                    }
                    Text("$seats", style = MaterialTheme.typography.titleMedium)
                    IconButton(
                        onClick = { if (seats < trip.availableSeats.toInt() && seats < 6) seats++ },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Increase seats")
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Pickup landmark or luggage note (optional)") },
                maxLines = 2,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = { onConfirmRequest(pickupId, destId, seats, notes) },
                enabled = trip.availableSeats > 0,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_seat_request_button")
            ) {
                Text("Request $seats Seat(s) · ${ZambiaFormatters.formatZmw(trip.pricePerSeatZmw * seats)}")
            }
        }
    }
}

@Composable
private fun OfferSeatDialog(
    rideRequest: RideRequest,
    compatibleTrips: List<Trip>,
    onDismiss: () -> Unit,
    onOffer: (Trip) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Offer Seat to ${rideRequest.passengerName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${rideRequest.pickupName} → ${rideRequest.destinationName} (${rideRequest.seatsNeeded} seat(s))",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (compatibleTrips.isEmpty()) {
                    Text(
                        text = "None of your active trips have enough seats along this stop sequence.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text("Select which active trip to offer:", style = MaterialTheme.typography.labelLarge)
                    compatibleTrips.forEach { trip ->
                        Surface(
                            onClick = { onOffer(trip) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "${trip.originName} → ${trip.destinationName}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${trip.departureDate} ${trip.departureTime} CAT · ${trip.availableSeats} left · ${ZambiaFormatters.formatZmw(trip.pricePerSeatZmw)}/seat",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationsBottomSheet(
    notifications: List<AppNotification>,
    onMarkRead: (String) -> Unit,
    onDismiss: () -> Unit,
    onOpenBookings: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Notifications", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onOpenBookings) { Text("Go to Bookings") }
            }
            if (notifications.isEmpty()) {
                Text(
                    text = "No notifications yet. Booking requests, seat offers, and confirmations will appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(notifications.sortedByDescending { it.createdAt?.seconds ?: 0L }, key = { it.id }) { notif ->
                        Surface(
                            onClick = {
                                if (!notif.readFlag) onMarkRead(notif.id)
                                onOpenBookings()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (notif.readFlag) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(notif.title, style = MaterialTheme.typography.titleSmall)
                                    notif.createdAt?.let {
                                        Text(
                                            text = ZambiaFormatters.formatUtcMillisInLusaka(it.toDate().time),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(notif.body, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

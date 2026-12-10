package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.AppMode
import com.example.domain.DeparturePreference
import com.example.domain.LocationCatalog
import com.example.domain.Vehicle
import com.example.domain.ZambiaFormatters
import com.example.ui.components.RouteStopsStrip
import com.example.ui.components.TownPickerSheet
import com.example.ui.state.UiState

@Composable
fun PublishScreen(
    activeMode: AppMode,
    vehiclesState: UiState<List<Vehicle>>,
    isBusy: Boolean,
    onPublishTrip: (
        vehicle: Vehicle,
        stopIds: List<String>,
        departureDate: String,
        departureTime: String,
        availableSeats: Int,
        pricePerSeatZmw: Int,
        luggagePolicy: String,
        smokingAllowed: Boolean,
        petsAllowed: Boolean,
        additionalNotes: String
    ) -> Unit,
    onPublishRideRequest: (
        pickupId: String,
        destinationId: String,
        travelDate: String,
        departurePreference: DeparturePreference,
        preferredTime: String,
        seatsNeeded: Int,
        luggageDetails: String,
        notes: String
    ) -> Unit,
    onNavigateToVehicles: () -> Unit
) {
    var selectedTab by remember(activeMode) { mutableStateOf(activeMode) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Publish on Hikers",
            style = MaterialTheme.typography.headlineMedium
        )

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = selectedTab == AppMode.PASSENGER,
                onClick = { selectedTab = AppMode.PASSENGER },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                modifier = Modifier.testTag("publish_tab_request")
            ) {
                Text("Ride Request")
            }
            SegmentedButton(
                selected = selectedTab == AppMode.DRIVER,
                onClick = { selectedTab = AppMode.DRIVER },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                modifier = Modifier.testTag("publish_tab_trip")
            ) {
                Text("Driver Trip")
            }
        }

        if (selectedTab == AppMode.DRIVER) {
            PublishTripForm(
                vehiclesState = vehiclesState,
                isBusy = isBusy,
                onPublishTrip = onPublishTrip,
                onNavigateToVehicles = onNavigateToVehicles
            )
        } else {
            PublishRideRequestForm(
                isBusy = isBusy,
                onPublishRideRequest = onPublishRideRequest
            )
        }
    }
}

@Composable
private fun PublishTripForm(
    vehiclesState: UiState<List<Vehicle>>,
    isBusy: Boolean,
    onPublishTrip: (Vehicle, List<String>, String, String, Int, Int, String, Boolean, Boolean, String) -> Unit,
    onNavigateToVehicles: () -> Unit
) {
    val vehicles = (vehiclesState as? UiState.Success)?.data ?: emptyList()
    var selectedVehicleId by remember(vehicles) { mutableStateOf(vehicles.firstOrNull()?.id) }
    val selectedVehicle = vehicles.firstOrNull { it.id == selectedVehicleId } ?: vehicles.firstOrNull()

    var originId by remember { mutableStateOf("lusaka") }
    var destinationId by remember { mutableStateOf("ndola") }
    val intermediateStops = remember { mutableStateListOf("kabwe", "kapiri_mposhi") }
    var pickerMode by remember { mutableStateOf<String?>(null) }

    var departureDate by remember { mutableStateOf(ZambiaFormatters.todayLusakaDate()) }
    var departureTime by remember { mutableStateOf("07:00") }
    var seatsText by remember(selectedVehicle?.id) {
        mutableStateOf((selectedVehicle?.passengerCapacity?.coerceAtMost(3L) ?: 3L).toString())
    }
    var priceText by remember { mutableStateOf("220") }
    var luggagePolicy by remember { mutableStateOf("1 medium bag per passenger") }
    var smokingAllowed by remember { mutableStateOf(false) }
    var petsAllowed by remember { mutableStateOf(false) }
    var additionalNotes by remember { mutableStateOf("") }

    val fullStopIds = remember(originId, destinationId, intermediateStops.toList()) {
        (listOf(originId) + intermediateStops.filter { it != originId && it != destinationId } + listOf(destinationId)).distinct()
    }
    val fullStopNames = fullStopIds.map { LocationCatalog.nameFor(it) }

    if (vehicles.isEmpty()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.DirectionsCar, contentDescription = null)
                    Text("Register a Vehicle First", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = "Drivers must attach a registered vehicle (e.g. make, model, colour, plate number) before publishing a trip.",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    onClick = onNavigateToVehicles,
                    modifier = Modifier.testTag("add_vehicle_from_publish_button")
                ) {
                    Text("Add Vehicle in Profile")
                }
            }
        }
        return
    }

    // Vehicle selector
    Text("Select Vehicle", style = MaterialTheme.typography.titleSmall)
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        vehicles.forEach { v ->
            FilterChip(
                selected = selectedVehicle?.id == v.id,
                onClick = { selectedVehicleId = v.id },
                label = { Text("${v.color} ${v.make} ${v.model} (${v.registrationNumber})") }
            )
        }
    }

    // Quick corridor presets
    Text("Quick Zambian Route Presets", style = MaterialTheme.typography.labelLarge)
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LocationCatalog.popularCorridors.forEach { corridor ->
            AssistChip(
                onClick = {
                    originId = corridor.stopIds.first()
                    destinationId = corridor.stopIds.last()
                    intermediateStops.clear()
                    if (corridor.stopIds.size > 2) {
                        intermediateStops.addAll(corridor.stopIds.subList(1, corridor.stopIds.lastIndex))
                    }
                },
                leadingIcon = { Icon(Icons.Filled.Route, null, Modifier.size(16.dp)) },
                label = { Text(corridor.title) }
            )
        }
    }

    // Ordered Route Builder
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Ordered Route Stops", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Passengers match only in forward stop order.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            TownSelectorField(
                label = "Starting Town",
                selectedTownId = originId,
                placeholder = "Select origin",
                onClick = { pickerMode = "origin" },
                testTag = "trip_origin_picker"
            )

            if (intermediateStops.isNotEmpty()) {
                Text("Intermediate Stops (In Order)", style = MaterialTheme.typography.labelMedium)
                intermediateStops.forEachIndexed { index, stopId ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${index + 1}. ${LocationCatalog.nameFor(stopId)}",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            val item = intermediateStops.removeAt(index)
                                            intermediateStops.add(index - 1, item)
                                        }
                                    },
                                    enabled = index > 0
                                ) {
                                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Move stop up", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        if (index < intermediateStops.lastIndex) {
                                            val item = intermediateStops.removeAt(index)
                                            intermediateStops.add(index + 1, item)
                                        }
                                    },
                                    enabled = index < intermediateStops.lastIndex
                                ) {
                                    Icon(Icons.Filled.ArrowDownward, contentDescription = "Move stop down", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { intermediateStops.removeAt(index) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove stop", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { pickerMode = "intermediate" },
                modifier = Modifier.fillMaxWidth().testTag("add_intermediate_stop_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Intermediate Town")
            }

            TownSelectorField(
                label = "Destination Town",
                selectedTownId = destinationId,
                placeholder = "Select destination",
                onClick = { pickerMode = "destination" },
                testTag = "trip_destination_picker"
            )

            RouteStopsStrip(stopNames = fullStopNames)
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = departureDate,
            onValueChange = { departureDate = it },
            label = { Text("Date (YYYY-MM-DD)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).testTag("trip_date_input")
        )
        OutlinedTextField(
            value = departureTime,
            onValueChange = { departureTime = it },
            label = { Text("Time (HH:mm CAT)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).testTag("trip_time_input")
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = seatsText,
            onValueChange = { seatsText = it.filter { ch -> ch.isDigit() } },
            label = { Text("Available Seats") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).testTag("trip_seats_input")
        )
        OutlinedTextField(
            value = priceText,
            onValueChange = { priceText = it.filter { ch -> ch.isDigit() } },
            label = { Text("Price / Seat (ZMW)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).testTag("trip_price_input")
        )
    }

    OutlinedTextField(
        value = luggagePolicy,
        onValueChange = { luggagePolicy = it },
        label = { Text("Luggage policy (optional)") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Smoking allowed", style = MaterialTheme.typography.bodyMedium)
        Switch(checked = smokingAllowed, onCheckedChange = { smokingAllowed = it })
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Pets allowed", style = MaterialTheme.typography.bodyMedium)
        Switch(checked = petsAllowed, onCheckedChange = { petsAllowed = it })
    }

    OutlinedTextField(
        value = additionalNotes,
        onValueChange = { additionalNotes = it },
        label = { Text("Additional notes / meeting point (optional)") },
        maxLines = 3,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    )

    Button(
        onClick = {
            selectedVehicle?.let { vehicle ->
                onPublishTrip(
                    vehicle,
                    fullStopIds,
                    departureDate.trim(),
                    departureTime.trim(),
                    seatsText.toIntOrNull() ?: 1,
                    priceText.toIntOrNull() ?: 100,
                    luggagePolicy,
                    smokingAllowed,
                    petsAllowed,
                    additionalNotes
                )
            }
        },
        enabled = !isBusy && selectedVehicle != null && fullStopIds.size >= 2,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag("publish_trip_submit_button")
    ) {
        Text("Publish Trip")
    }

    if (pickerMode != null) {
        val excluded = when (pickerMode) {
            "origin" -> setOf(destinationId)
            "destination" -> setOf(originId)
            else -> fullStopIds.toSet()
        }
        TownPickerSheet(
            title = when (pickerMode) {
                "origin" -> "Select Starting Town"
                "destination" -> "Select Destination Town"
                else -> "Add Intermediate Town"
            },
            selectedTownId = null,
            excludedTownIds = excluded,
            onSelect = { town ->
                when (pickerMode) {
                    "origin" -> {
                        originId = town.id
                        intermediateStops.remove(town.id)
                    }
                    "destination" -> {
                        destinationId = town.id
                        intermediateStops.remove(town.id)
                    }
                    else -> intermediateStops.add(town.id)
                }
                pickerMode = null
            },
            onDismiss = { pickerMode = null }
        )
    }
}

@Composable
private fun PublishRideRequestForm(
    isBusy: Boolean,
    onPublishRideRequest: (String, String, String, DeparturePreference, String, Int, String, String) -> Unit
) {
    var pickupId by remember { mutableStateOf("kabwe") }
    var destinationId by remember { mutableStateOf("ndola") }
    var pickerMode by remember { mutableStateOf<String?>(null) }

    var preference by remember { mutableStateOf(DeparturePreference.SCHEDULED) }
    var travelDate by remember { mutableStateOf(ZambiaFormatters.todayLusakaDate()) }
    var preferredTime by remember { mutableStateOf("08:00") }
    var seatsText by remember { mutableStateOf("1") }
    var luggageDetails by remember { mutableStateOf("1 backpack / small suitcase") }
    var notes by remember { mutableStateOf("") }

    TownSelectorField(
        label = "Pickup Town",
        selectedTownId = pickupId,
        placeholder = "Select pickup",
        onClick = { pickerMode = "pickup" },
        testTag = "request_pickup_picker"
    )
    TownSelectorField(
        label = "Destination Town",
        selectedTownId = destinationId,
        placeholder = "Select destination",
        onClick = { pickerMode = "destination" },
        testTag = "request_destination_picker"
    )

    Text("Departure Preference", style = MaterialTheme.typography.titleSmall)
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        DeparturePreference.entries.forEachIndexed { idx, pref ->
            SegmentedButton(
                selected = preference == pref,
                onClick = { preference = pref },
                shape = SegmentedButtonDefaults.itemShape(idx, DeparturePreference.entries.size),
                modifier = Modifier.testTag("pref_${pref.name.lowercase()}")
            ) {
                Text(pref.label)
            }
        }
    }

    if (preference == DeparturePreference.LEAVING_NOW) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Text(
                text = "Leaving Now requests stay active for 4 hours using today's Zambia CAT timestamp.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(12.dp)
            )
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = travelDate,
                onValueChange = { travelDate = it },
                label = { Text("Date (YYYY-MM-DD)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("request_date_input")
            )
            OutlinedTextField(
                value = preferredTime,
                onValueChange = { preferredTime = it },
                label = { Text("Time (HH:mm CAT)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("request_time_input")
            )
        }
    }

    OutlinedTextField(
        value = seatsText,
        onValueChange = { seatsText = it.filter { ch -> ch.isDigit() } },
        label = { Text("Number of Passengers (1-6)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("request_seats_input")
    )

    OutlinedTextField(
        value = luggageDetails,
        onValueChange = { luggageDetails = it },
        label = { Text("Luggage details (optional)") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    )

    OutlinedTextField(
        value = notes,
        onValueChange = { notes = it },
        label = { Text("Additional notes (optional)") },
        maxLines = 3,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    )

    Button(
        onClick = {
            onPublishRideRequest(
                pickupId,
                destinationId,
                travelDate.trim(),
                preference,
                preferredTime.trim(),
                seatsText.toIntOrNull() ?: 1,
                luggageDetails,
                notes
            )
        },
        enabled = !isBusy && pickupId != destinationId,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag("publish_request_submit_button")
    ) {
        Text("Post Ride Request")
    }

    if (pickerMode != null) {
        val isPickup = pickerMode == "pickup"
        TownPickerSheet(
            title = if (isPickup) "Select Pickup Town" else "Select Destination Town",
            selectedTownId = if (isPickup) pickupId else destinationId,
            excludedTownIds = setOf(if (isPickup) destinationId else pickupId),
            onSelect = { town ->
                if (isPickup) pickupId = town.id else destinationId = town.id
                pickerMode = null
            },
            onDismiss = { pickerMode = null }
        )
    }
}

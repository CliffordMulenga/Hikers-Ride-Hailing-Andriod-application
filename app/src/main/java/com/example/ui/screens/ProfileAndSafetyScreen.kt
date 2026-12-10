package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.LocationCatalog
import com.example.domain.PublicProfile
import com.example.domain.Review
import com.example.domain.UserAccount
import com.example.domain.UserBlock
import com.example.domain.Vehicle
import com.example.domain.VehicleType
import com.example.domain.safeEnum
import com.example.ui.components.TownPickerSheet
import com.example.ui.state.UiState
import java.util.Locale

@Composable
fun ProfileAndSafetyScreen(
    currentUserId: String,
    userAccountState: UiState<UserAccount?>,
    publicProfileState: UiState<PublicProfile?>,
    vehiclesState: UiState<List<Vehicle>>,
    blockedUsersState: UiState<List<UserBlock>>,
    reviewsState: UiState<List<Review>>,
    isBusy: Boolean,
    onSaveProfile: (String, String, String, String, String, String, String) -> Unit,
    onSaveVehicle: (String?, String, String, String, String, VehicleType, Int, () -> Unit) -> Unit,
    onDeleteVehicle: (String) -> Unit,
    onUnblockUser: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val account = (userAccountState as? UiState.Success)?.data
    val publicProfile = (publicProfileState as? UiState.Success)?.data
    val vehicles = (vehiclesState as? UiState.Success)?.data ?: emptyList()
    val blocks = (blockedUsersState as? UiState.Success)?.data ?: emptyList()
    val myReviews = ((reviewsState as? UiState.Success)?.data ?: emptyList())
        .filter { it.revieweeId == currentUserId }

    var fullName by remember(account?.fullName) { mutableStateOf(account?.fullName ?: "") }
    var phone by remember(account?.phoneNumber) { mutableStateOf(account?.phoneNumber ?: "") }
    var homeTownId by remember(account?.homeTownId) { mutableStateOf(account?.homeTownId ?: "lusaka") }
    var bio by remember(account?.bio) { mutableStateOf(account?.bio ?: "") }
    var emergencyName by remember(account?.emergencyContactName) { mutableStateOf(account?.emergencyContactName ?: "") }
    var emergencyPhone by remember(account?.emergencyContactPhone) { mutableStateOf(account?.emergencyContactPhone ?: "") }
    var emergencyRelation by remember(account?.emergencyContactRelation) { mutableStateOf(account?.emergencyContactRelation ?: "") }

    var showHomeTownPicker by remember { mutableStateOf(false) }
    var vehicleDialogTarget by remember { mutableStateOf<Vehicle?>(null) }
    var showAddVehicleDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Header + Sign Out
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Profile & Safety", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = account?.email ?: "Signed in with Google",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Sign Out")
            }
        }

        // Public Trust Summary
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Filled.Star, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(20.dp))
                        Text(
                            text = if ((publicProfile?.ratingCount ?: 0L) > 0L) {
                                String.format(Locale.US, "%.1f", publicProfile?.averageRating ?: 0.0)
                            } else "New",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    Text("${publicProfile?.ratingCount ?: 0} reviews", style = MaterialTheme.typography.labelSmall)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${publicProfile?.completedJourneys ?: 0}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text("Completed", style = MaterialTheme.typography.labelSmall)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (account?.phoneNumber?.isNotBlank() == true) "On File" else "Missing",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (account?.phoneNumber?.isNotBlank() == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = if (account?.phoneVerified == true) "Phone Verified" else "Phone Status",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        // Account & Phone Details
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Person, null, tint = MaterialTheme.colorScheme.primary)
                    Text("Account Information", style = MaterialTheme.typography.titleMedium)
                }

                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Full Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("profile_name_input")
                )

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Zambian Phone (+26097XXXXXXX)") },
                    leadingIcon = { Icon(Icons.Filled.Phone, null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("profile_phone_input")
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Filled.Info, null, Modifier.size(16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "Phone numbers are normalized to +260 format and remain hidden until a booking is mutually confirmed. Account sign-in is backed by Google; independent vehicle inspection is not claimed in v1.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                TownSelectorField(
                    label = "Home Town",
                    selectedTownId = homeTownId,
                    placeholder = "Select home town",
                    onClick = { showHomeTownPicker = true },
                    testTag = "profile_hometown_picker"
                )

                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Travel bio (optional)") },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Emergency Contact Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.HealthAndSafety, null, tint = MaterialTheme.colorScheme.secondary)
                    Text("Emergency Contact", style = MaterialTheme.typography.titleMedium)
                }
                OutlinedTextField(
                    value = emergencyName,
                    onValueChange = { emergencyName = it },
                    label = { Text("Trusted Contact Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("emergency_name_input")
                )
                OutlinedTextField(
                    value = emergencyPhone,
                    onValueChange = { emergencyPhone = it },
                    label = { Text("Emergency Phone (+260...)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("emergency_phone_input")
                )
                OutlinedTextField(
                    value = emergencyRelation,
                    onValueChange = { emergencyRelation = it },
                    label = { Text("Relationship (e.g. Sister, Spouse)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (emergencyPhone.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$emergencyPhone"))
                                context.startActivity(intent)
                            },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Call, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Call Contact")
                        }
                        FilledTonalButton(
                            onClick = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "Hikers Safety Check-in: Travelling from ${LocationCatalog.nameFor(homeTownId)} via Hikers intercity ride-sharing."
                                    )
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Journey Status"))
                            },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Share, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share Check-in")
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                onSaveProfile(
                    fullName,
                    phone,
                    homeTownId,
                    bio,
                    emergencyName,
                    emergencyPhone,
                    emergencyRelation
                )
            },
            enabled = !isBusy,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("save_profile_button")
        ) {
            Text("Save Profile & Safety Details")
        }

        // My Vehicles (Driver Records)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.DirectionsCar, null, tint = MaterialTheme.colorScheme.primary)
                        Text("My Vehicles (${vehicles.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    FilledTonalButton(
                        onClick = { showAddVehicleDialog = true },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("add_vehicle_button")
                    ) {
                        Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }

                if (vehicles.isEmpty()) {
                    Text(
                        text = "No vehicles added yet. Add a vehicle to publish driver trips.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    vehicles.forEach { vehicle ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${vehicle.color} ${vehicle.make} ${vehicle.model}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "${vehicle.registrationNumber} · ${safeEnum(vehicle.vehicleType, VehicleType.SEDAN).label} · ${vehicle.passengerCapacity} seats",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row {
                                    IconButton(
                                        onClick = { vehicleDialogTarget = vehicle },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit vehicle")
                                    }
                                    IconButton(
                                        onClick = { onDeleteVehicle(vehicle.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete vehicle", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Reviews Received
        if (myReviews.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Recent Reviews (${myReviews.size})", style = MaterialTheme.typography.titleMedium)
                    myReviews.take(5).forEach { rev ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(rev.reviewerName, style = MaterialTheme.typography.titleSmall)
                                    Text("${rev.rating}/5 ★", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
                                }
                                if (rev.comment.isNotBlank()) {
                                    Text(rev.comment, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Blocked Users
        if (blocks.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Block, null, tint = MaterialTheme.colorScheme.error)
                        Text("Blocked Users (${blocks.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    blocks.forEach { blk ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(blk.blockedUserName, style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = { onUnblockUser(blk.blockedUserId) }) {
                                Text("Unblock")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showHomeTownPicker) {
        TownPickerSheet(
            title = "Select Home Town",
            selectedTownId = homeTownId,
            onSelect = { town ->
                homeTownId = town.id
                showHomeTownPicker = false
            },
            onDismiss = { showHomeTownPicker = false }
        )
    }

    if (showAddVehicleDialog || vehicleDialogTarget != null) {
        VehicleEditorDialog(
            existing = vehicleDialogTarget,
            onDismiss = {
                showAddVehicleDialog = false
                vehicleDialogTarget = null
            },
            onSave = { reg, make, model, color, type, cap ->
                onSaveVehicle(vehicleDialogTarget?.id, reg, make, model, color, type, cap) {
                    showAddVehicleDialog = false
                    vehicleDialogTarget = null
                }
            }
        )
    }
}

@Composable
private fun VehicleEditorDialog(
    existing: Vehicle?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, VehicleType, Int) -> Unit
) {
    var reg by remember { mutableStateOf(existing?.registrationNumber ?: "") }
    var make by remember { mutableStateOf(existing?.make ?: "") }
    var model by remember { mutableStateOf(existing?.model ?: "") }
    var color by remember { mutableStateOf(existing?.color ?: "") }
    var type by remember { mutableStateOf(safeEnum(existing?.vehicleType, VehicleType.SEDAN)) }
    var capacityText by remember { mutableStateOf((existing?.passengerCapacity ?: 4L).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Vehicle" else "Edit Vehicle") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = reg,
                    onValueChange = { reg = it },
                    label = { Text("Registration Plate (e.g. BAD 4821 ZM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("vehicle_reg_input")
                )
                OutlinedTextField(
                    value = make,
                    onValueChange = { make = it },
                    label = { Text("Make (e.g. Toyota)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("vehicle_make_input")
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Model (e.g. Corolla)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("vehicle_model_input")
                )
                OutlinedTextField(
                    value = color,
                    onValueChange = { color = it },
                    label = { Text("Colour (e.g. Silver)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("vehicle_color_input")
                )
                Text("Vehicle Type", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VehicleType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = capacityText,
                    onValueChange = { capacityText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Passenger Capacity (1-14)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("vehicle_capacity_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        reg,
                        make,
                        model,
                        color,
                        type,
                        capacityText.toIntOrNull() ?: 4
                    )
                },
                modifier = Modifier.testTag("vehicle_save_button")
            ) {
                Text("Save Vehicle")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

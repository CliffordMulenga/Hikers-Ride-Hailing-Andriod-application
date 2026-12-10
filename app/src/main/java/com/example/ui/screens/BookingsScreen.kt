package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.Booking
import com.example.domain.BookingAwaitingParty
import com.example.domain.BookingContact
import com.example.domain.BookingInitiator
import com.example.domain.BookingStatus
import com.example.domain.ReportReason
import com.example.domain.ZambiaFormatters
import com.example.ui.components.BookingStatusBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StarRatingSelector
import com.example.ui.state.UiState

private enum class BookingFilterTab(val label: String) {
    ACTION_NEEDED("Action Needed"),
    CONFIRMED("Confirmed"),
    ALL("All")
}

@Composable
fun BookingsScreen(
    currentUserId: String,
    bookingsState: UiState<List<Booking>>,
    bookingContacts: Map<String, List<BookingContact>>,
    onLoadContacts: (String) -> Unit,
    onAcceptStep: (Booking) -> Unit,
    onConfirmBooking: (Booking) -> Unit,
    onRejectBooking: (Booking) -> Unit,
    onCancelBooking: (Booking) -> Unit,
    onCompleteBooking: (Booking) -> Unit,
    onDisputeBooking: (String) -> Unit,
    onSubmitReview: (Booking, Int, String, () -> Unit) -> Unit,
    onSubmitReport: (String, String?, ReportReason, String, () -> Unit) -> Unit,
    onBlockUser: (String, String, String) -> Unit,
    onExploreClick: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf(BookingFilterTab.ALL) }
    var reviewTarget by remember { mutableStateOf<Booking?>(null) }
    var reportTarget by remember { mutableStateOf<Booking?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Bookings & Confirmations", style = MaterialTheme.typography.headlineMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BookingFilterTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedFilter == tab,
                        onClick = { selectedFilter = tab },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag("bookings_filter_${tab.name.lowercase()}")
                    )
                }
            }
        }

        when (bookingsState) {
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = bookingsState.message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            is UiState.Success -> {
                val allBookings = bookingsState.data.sortedByDescending { it.updatedAt?.seconds ?: 0L }
                val filtered = allBookings.filter { booking ->
                    val status = booking.statusEnum()
                    when (selectedFilter) {
                        BookingFilterTab.ACTION_NEEDED -> {
                            val isDriver = booking.driverId == currentUserId
                            (isDriver && status == BookingStatus.PENDING_DRIVER) ||
                                (!isDriver && status == BookingStatus.PENDING_PASSENGER)
                        }
                        BookingFilterTab.CONFIRMED -> status == BookingStatus.CONFIRMED || status == BookingStatus.COMPLETED
                        BookingFilterTab.ALL -> true
                    }
                }

                if (filtered.isEmpty()) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            title = "No bookings in this view",
                            subtitle = "Request a seat on a matching trip or send a seat offer to a passenger request to start a mutual booking.",
                            actionLabel = "Explore Trips",
                            onAction = onExploreClick
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(filtered, key = { it.id }) { booking ->
                            if (booking.isContactExchangeAllowed() && !bookingContacts.containsKey(booking.id)) {
                                LaunchedEffect(booking.id, booking.status) {
                                    onLoadContacts(booking.id)
                                }
                            }
                            BookingLifecycleCard(
                                currentUserId = currentUserId,
                                booking = booking,
                                contacts = bookingContacts[booking.id] ?: emptyList(),
                                onAcceptStep = { onAcceptStep(booking) },
                                onConfirmBooking = { onConfirmBooking(booking) },
                                onRejectBooking = { onRejectBooking(booking) },
                                onCancelBooking = { onCancelBooking(booking) },
                                onCompleteBooking = { onCompleteBooking(booking) },
                                onDisputeBooking = { onDisputeBooking(booking.id) },
                                onLeaveReview = { reviewTarget = booking },
                                onReportOrBlock = { reportTarget = booking }
                            )
                        }
                    }
                }
            }
        }
    }

    reviewTarget?.let { booking ->
        ReviewModalDialog(
            booking = booking,
            currentUserId = currentUserId,
            onDismiss = { reviewTarget = null },
            onSubmit = { rating, comment ->
                onSubmitReview(booking, rating, comment) {
                    reviewTarget = null
                }
            }
        )
    }

    reportTarget?.let { booking ->
        val otherUid = if (currentUserId == booking.driverId) booking.passengerId else booking.driverId
        val otherName = if (currentUserId == booking.driverId) booking.passengerName else booking.driverName
        ReportAndBlockDialog(
            targetUserName = otherName,
            onDismiss = { reportTarget = null },
            onSubmitReport = { reason, details ->
                onSubmitReport(otherUid, booking.id, reason, details) {
                    reportTarget = null
                }
            },
            onBlockUser = {
                onBlockUser(otherUid, otherName, "Blocked from booking ${booking.id}")
                reportTarget = null
            }
        )
    }
}

@Composable
private fun BookingLifecycleCard(
    currentUserId: String,
    booking: Booking,
    contacts: List<BookingContact>,
    onAcceptStep: () -> Unit,
    onConfirmBooking: () -> Unit,
    onRejectBooking: () -> Unit,
    onCancelBooking: () -> Unit,
    onCompleteBooking: () -> Unit,
    onDisputeBooking: () -> Unit,
    onLeaveReview: () -> Unit,
    onReportOrBlock: () -> Unit
) {
    val context = LocalContext.current
    val isDriver = booking.driverId == currentUserId
    val status = booking.statusEnum()
    val initiator = booking.initiatorEnum()
    val awaiting = booking.awaitingEnum()

    val isMyTurn = (isDriver && awaiting == BookingAwaitingParty.DRIVER) ||
        (!isDriver && awaiting == BookingAwaitingParty.PASSENGER)
    val isFinalConfirmStep = (initiator == BookingInitiator.PASSENGER && status == BookingStatus.PENDING_PASSENGER && !isDriver) ||
        (initiator == BookingInitiator.DRIVER && status == BookingStatus.PENDING_DRIVER && isDriver)
    val isInitialAcceptStep = (initiator == BookingInitiator.PASSENGER && status == BookingStatus.PENDING_DRIVER && isDriver) ||
        (initiator == BookingInitiator.DRIVER && status == BookingStatus.PENDING_PASSENGER && !isDriver)

    val counterpartName = if (isDriver) booking.passengerName else booking.driverName
    val counterpartContact = contacts.firstOrNull { it.ownerId != currentUserId }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("booking_card_${booking.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(
            width = if (isMyTurn) 1.5.dp else 1.dp,
            color = if (isMyTurn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = if (initiator == BookingInitiator.PASSENGER) "Seat Request (Flow A)" else "Driver Seat Offer (Flow B)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "${booking.pickupName} → ${booking.destinationName}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${ZambiaFormatters.formatDateForDisplay(booking.departureDate)} · ${booking.departureTime} CAT",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BookingStatusBadge(status = status)
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isDriver) "Passenger: ${booking.passengerName}" else "Driver: ${booking.driverName}",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "${booking.vehicleSummary} · ${booking.seatsReserved} seat(s) · ${ZambiaFormatters.formatZmw(booking.pricePerSeatZmw * booking.seatsReserved)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!booking.notes.isNullOrBlank()) {
                    Text(
                        text = "Note: ${booking.notes}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // Mutual confirmation guidance or post-confirmation contact sharing
            if (!booking.isContactExchangeAllowed()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = when {
                                isInitialAcceptStep -> "$counterpartName is waiting for your Accept/Reject response."
                                isFinalConfirmStep -> "Accepted! Tap Confirm Journey to reserve seats & exchange phone numbers."
                                status == BookingStatus.PENDING_DRIVER -> "Waiting for ${booking.driverName} to respond."
                                status == BookingStatus.PENDING_PASSENGER -> "Waiting for ${booking.passengerName} to respond."
                                else -> "Contact information is hidden for ${status.label.lowercase()} bookings."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                // CONFIRMED or COMPLETED: Contact details unlocked!
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Contact Details Unlocked",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        if (counterpartContact != null) {
                            Text(
                                text = "${counterpartContact.displayName}: ${counterpartContact.phoneNumber}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${counterpartContact.phoneNumber}"))
                                        context.startActivity(intent)
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("call_contact_${booking.id}")
                                ) {
                                    Icon(Icons.Filled.Call, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Call")
                                }
                                FilledTonalButton(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${counterpartContact.phoneNumber}"))
                                        context.startActivity(intent)
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("sms_contact_${booking.id}")
                                ) {
                                    Icon(Icons.Filled.Message, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("SMS")
                                }
                            }
                        } else {
                            Text(
                                text = "Waiting for $counterpartName's phone number to sync…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isInitialAcceptStep) {
                    OutlinedButton(
                        onClick = onRejectBooking,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("reject_booking_${booking.id}")
                    ) {
                        Text("Reject")
                    }
                    Button(
                        onClick = onAcceptStep,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("accept_booking_${booking.id}")
                    ) {
                        Text("Accept")
                    }
                } else if (isFinalConfirmStep) {
                    OutlinedButton(
                        onClick = onCancelBooking,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("cancel_booking_${booking.id}")
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = onConfirmBooking,
                        modifier = Modifier.weight(1.4f).minimumInteractiveComponentSize().testTag("confirm_booking_${booking.id}")
                    ) {
                        Text("Confirm Journey")
                    }
                } else if (status == BookingStatus.PENDING_DRIVER || status == BookingStatus.PENDING_PASSENGER) {
                    OutlinedButton(
                        onClick = onCancelBooking,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("cancel_booking_${booking.id}")
                    ) {
                        Text("Cancel Request")
                    }
                } else if (status == BookingStatus.CONFIRMED) {
                    OutlinedButton(
                        onClick = onCancelBooking,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("cancel_booking_${booking.id}")
                    ) {
                        Text("Cancel")
                    }
                    if (!isDriver) {
                        Button(
                            onClick = onCompleteBooking,
                            modifier = Modifier.weight(1.3f).minimumInteractiveComponentSize().testTag("complete_booking_${booking.id}")
                        ) {
                            Text("Mark Completed")
                        }
                    }
                } else if (status == BookingStatus.COMPLETED) {
                    Button(
                        onClick = onLeaveReview,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("review_booking_${booking.id}")
                    ) {
                        Icon(Icons.Filled.Star, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Leave Review")
                    }
                }
            }

            if (status == BookingStatus.CONFIRMED || status == BookingStatus.COMPLETED) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (status == BookingStatus.CONFIRMED) {
                        TextButton(onClick = onDisputeBooking) {
                            Text("Flag Dispute")
                        }
                    }
                    TextButton(
                        onClick = onReportOrBlock,
                        modifier = Modifier.testTag("safety_booking_${booking.id}")
                    ) {
                        Icon(Icons.Filled.Flag, null, Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Report / Block")
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewModalDialog(
    booking: Booking,
    currentUserId: String,
    onDismiss: () -> Unit,
    onSubmit: (Int, String) -> Unit
) {
    val targetName = if (currentUserId == booking.passengerId) booking.driverName else booking.passengerName
    var rating by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rate $targetName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Share feedback for ${booking.pickupName} → ${booking.destinationName}.",
                    style = MaterialTheme.typography.bodySmall
                )
                StarRatingSelector(rating = rating, onRatingChanged = { rating = it })
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Review comment") },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("review_comment_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(rating, comment) },
                modifier = Modifier.testTag("submit_review_button")
            ) {
                Text("Submit Review")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ReportAndBlockDialog(
    targetUserName: String,
    onDismiss: () -> Unit,
    onSubmitReport: (ReportReason, String) -> Unit,
    onBlockUser: () -> Unit
) {
    var selectedReason by remember { mutableStateOf(ReportReason.NO_SHOW) }
    var details by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Safety Actions: $targetUserName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Report conduct or block user from future matches:", style = MaterialTheme.typography.bodySmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReportReason.entries.forEach { reason ->
                        FilterChip(
                            selected = selectedReason == reason,
                            onClick = { selectedReason = reason },
                            label = { Text(reason.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Describe what happened (min 5 chars)") },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = onBlockUser,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Block, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Block $targetUserName")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmitReport(selectedReason, details) },
                enabled = details.trim().length >= 5
            ) {
                Text("Submit Report")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

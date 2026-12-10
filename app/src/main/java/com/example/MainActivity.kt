package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.AuthScreen
import com.example.auth.GoogleAuthManager
import com.example.data.local.HikersDatabase
import com.example.data.local.UserPreferencesDataStore
import com.example.data.remote.HikersRepository
import com.example.domain.AppMode
import com.example.domain.BookingStatus
import com.example.ui.screens.BookingsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HikersSplashScreen
import com.example.ui.screens.ProfileAndSafetyScreen
import com.example.ui.screens.PublishScreen
import com.example.ui.state.HikersViewModel
import com.example.ui.state.UiState
import com.example.ui.theme.HikersTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.flow.first

const val ROUTE_SPLASH = "splash"
const val ROUTE_AUTH = "auth"
const val ROUTE_MAIN = "main"

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_PUBLISH = "publish"
const val ROUTE_BOOKINGS = "bookings"
const val ROUTE_PROFILE = "profile"

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HikersTheme {
                HikersAppRoot()
            }
        }
    }
}

@Composable
fun HikersAppRoot(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var authStateInitialized by remember { mutableStateOf(false) }
    var currentUser by remember { mutableStateOf(auth.currentUser) }
    var preferencesLoaded by remember { mutableStateOf(false) }
    var autoSignInChecked by remember { mutableStateOf(auth.currentUser != null) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
            authStateInitialized = true
            if (firebaseAuth.currentUser != null) {
                autoSignInChecked = true
            }
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(context) {
        runCatching { UserPreferencesDataStore(context).preferredMode.first() }
        preferencesLoaded = true
    }

    LaunchedEffect(authStateInitialized, currentUser) {
        if (authStateInitialized && currentUser == null && !autoSignInChecked) {
            GoogleAuthManager.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    currentUser = auth.currentUser
                    autoSignInChecked = true
                },
                onUnauthenticated = {
                    autoSignInChecked = true
                },
                scope = scope
            )
        }
    }

    val isStartupReady = authStateInitialized && preferencesLoaded && autoSignInChecked
    val rootNavController = rememberNavController()

    LaunchedEffect(isStartupReady, currentUser) {
        if (!isStartupReady) return@LaunchedEffect
        val targetRoute = if (currentUser == null) ROUTE_AUTH else ROUTE_MAIN
        val activeRoute = rootNavController.currentBackStackEntry?.destination?.route
        if (activeRoute != targetRoute) {
            rootNavController.navigate(targetRoute) {
                if (activeRoute != null) {
                    popUpTo(activeRoute) { inclusive = true }
                }
                launchSingleTop = true
            }
        }
    }

    NavHost(
        navController = rootNavController,
        startDestination = ROUTE_SPLASH
    ) {
        composable(ROUTE_SPLASH) {
            HikersSplashScreen()
        }
        composable(ROUTE_AUTH) {
            AuthScreen(
                autoSignInOnLaunch = false,
                onAuthSuccess = {}
            )
        }
        composable(ROUTE_MAIN) {
            val user = currentUser
            if (user != null) {
                key(user.uid) {
                    AuthenticatedHikersShell(
                        currentUserId = user.uid,
                        firebaseUser = user
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedHikersShell(
    currentUserId: String,
    firebaseUser: FirebaseUser
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: HikersViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val functionsRegion = app.getString(R.string.firebase_functions_region)
                val db = FirebaseFirestore.getInstance(databaseId)
                val functions = FirebaseFunctions.getInstance(functionsRegion)
                HikersViewModel(
                    repository = HikersRepository(db, functions),
                    preferences = UserPreferencesDataStore(app),
                    localDb = HikersDatabase.getInstance(app),
                    currentUserId = currentUserId,
                    firebaseUser = firebaseUser
                )
            }
        }
    )

    val activeMode by viewModel.activeMode.collectAsStateWithLifecycle()
    val userAccountState by viewModel.userAccountState.collectAsStateWithLifecycle()
    val publicProfileState by viewModel.publicProfileState.collectAsStateWithLifecycle()
    val myVehiclesState by viewModel.myVehiclesState.collectAsStateWithLifecycle()
    val activeTripsState by viewModel.activeTripsState.collectAsStateWithLifecycle()
    val myTripsState by viewModel.myTripsState.collectAsStateWithLifecycle()
    val openRequestsState by viewModel.openRequestsState.collectAsStateWithLifecycle()
    val myRequestsState by viewModel.myRequestsState.collectAsStateWithLifecycle()
    val myBookingsState by viewModel.myBookingsState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val blockedUsersState by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val publicReviewsState by viewModel.publicReviewsState.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val searchFilter by viewModel.searchFilter.collectAsStateWithLifecycle()
    val matchingTrips by viewModel.matchingTrips.collectAsStateWithLifecycle()
    val bookingContacts by viewModel.bookingContacts.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val bookings = (myBookingsState as? UiState.Success)?.data ?: emptyList()
    val actionNeededCount = bookings.count { b ->
        val st = b.statusEnum()
        (b.driverId == currentUserId && st == BookingStatus.PENDING_DRIVER) ||
            (b.passengerId == currentUserId && st == BookingStatus.PENDING_PASSENGER)
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val tabs = remember(activeMode) {
        listOf(
            NavTab(
                route = ROUTE_DASHBOARD,
                label = if (activeMode == AppMode.PASSENGER) "Explore" else "Drive",
                selectedIcon = if (activeMode == AppMode.PASSENGER) Icons.Filled.Explore else Icons.Filled.DirectionsCar,
                unselectedIcon = if (activeMode == AppMode.PASSENGER) Icons.Outlined.Explore else Icons.Outlined.DirectionsCar
            ),
            NavTab(
                route = ROUTE_PUBLISH,
                label = "Publish",
                selectedIcon = Icons.Filled.AddCircle,
                unselectedIcon = Icons.Outlined.AddCircleOutline
            ),
            NavTab(
                route = ROUTE_BOOKINGS,
                label = "Bookings",
                selectedIcon = Icons.Filled.BookmarkAdded,
                unselectedIcon = Icons.Outlined.BookmarkBorder
            ),
            NavTab(
                route = ROUTE_PROFILE,
                label = "Profile",
                selectedIcon = Icons.Filled.Person,
                unselectedIcon = Icons.Outlined.Person
            )
        )
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (tab.route == ROUTE_BOOKINGS && actionNeededCount > 0) {
                                                Badge { Text(actionNeededCount.toString()) }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    }
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (tab.route == ROUTE_BOOKINGS && actionNeededCount > 0) {
                                                Badge { Text(actionNeededCount.toString()) }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    }
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_DASHBOARD,
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxSize()
                    ) {
                        composable(ROUTE_DASHBOARD) {
                            DashboardScreen(
                                activeMode = activeMode,
                                userAccount = (userAccountState as? UiState.Success)?.data,
                                searchFilter = searchFilter,
                                matchingTrips = matchingTrips,
                                activeTripsState = activeTripsState,
                                myTripsState = myTripsState,
                                openRequestsState = openRequestsState,
                                myRequestsState = myRequestsState,
                                myBookingsState = myBookingsState,
                                notificationsState = notificationsState,
                                blockedUsersState = blockedUsersState,
                                recentSearches = recentSearches,
                                onSwitchMode = viewModel::switchMode,
                                onUpdateSearchFilter = viewModel::updateSearchFilter,
                                onClearSearchFilter = viewModel::clearSearchFilter,
                                onRequestSeat = viewModel::requestSeatOnTrip,
                                onOfferSeat = viewModel::offerSeatForRequest,
                                onCancelRideRequest = viewModel::cancelRideRequest,
                                onCancelTrip = viewModel::cancelTrip,
                                onCompleteTrip = viewModel::completeTrip,
                                onMarkNotificationRead = viewModel::markNotificationRead,
                                onNavigateToPublish = { navigateTopLevel(ROUTE_PUBLISH) },
                                onNavigateToProfile = { navigateTopLevel(ROUTE_PROFILE) },
                                onNavigateToBookings = { navigateTopLevel(ROUTE_BOOKINGS) }
                            )
                        }

                        composable(ROUTE_PUBLISH) {
                            PublishScreen(
                                activeMode = activeMode,
                                vehiclesState = myVehiclesState,
                                isBusy = isBusy,
                                onPublishTrip = { vehicle, stops, date, time, seats, price, luggage, smoke, pets, notes ->
                                    viewModel.publishTrip(
                                        vehicle, stops, date, time, seats, price, luggage, smoke, pets, notes
                                    ) {
                                        navigateTopLevel(ROUTE_DASHBOARD)
                                    }
                                },
                                onPublishRideRequest = { pickup, dest, date, pref, time, seats, luggage, notes ->
                                    viewModel.publishRideRequest(
                                        pickup, dest, date, pref, time, seats, luggage, notes
                                    ) {
                                        navigateTopLevel(ROUTE_DASHBOARD)
                                    }
                                },
                                onNavigateToVehicles = { navigateTopLevel(ROUTE_PROFILE) }
                            )
                        }

                        composable(ROUTE_BOOKINGS) {
                            BookingsScreen(
                                currentUserId = currentUserId,
                                bookingsState = myBookingsState,
                                bookingContacts = bookingContacts,
                                onLoadContacts = viewModel::loadBookingContacts,
                                onAcceptStep = viewModel::acceptBookingStep,
                                onConfirmBooking = viewModel::confirmBooking,
                                onRejectBooking = viewModel::rejectBooking,
                                onCancelBooking = viewModel::cancelBooking,
                                onCompleteBooking = viewModel::completeBooking,
                                onDisputeBooking = viewModel::disputeBooking,
                                onSubmitReview = viewModel::submitReview,
                                onSubmitReport = viewModel::submitReport,
                                onBlockUser = viewModel::blockUser,
                                onExploreClick = { navigateTopLevel(ROUTE_DASHBOARD) }
                            )
                        }

                        composable(ROUTE_PROFILE) {
                            ProfileAndSafetyScreen(
                                currentUserId = currentUserId,
                                userAccountState = userAccountState,
                                publicProfileState = publicProfileState,
                                vehiclesState = myVehiclesState,
                                blockedUsersState = blockedUsersState,
                                reviewsState = publicReviewsState,
                                isBusy = isBusy,
                                onSaveProfile = { name, phone, home, bio, eName, ePhone, eRel ->
                                    viewModel.saveProfile(name, phone, home, bio, eName, ePhone, eRel)
                                },
                                onSaveVehicle = viewModel::saveVehicle,
                                onDeleteVehicle = viewModel::deleteVehicle,
                                onUnblockUser = viewModel::unblockUser,
                                onSignOut = {
                                    GoogleAuthManager.signOut(credentialManager, scope)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

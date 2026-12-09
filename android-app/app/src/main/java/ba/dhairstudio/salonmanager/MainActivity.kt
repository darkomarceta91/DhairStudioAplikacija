package ba.dhairstudio.salonmanager

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ba.dhairstudio.salonmanager.data.model.Appointment
import ba.dhairstudio.salonmanager.notifications.NotificationHelper
import ba.dhairstudio.salonmanager.ui.screens.*
import ba.dhairstudio.salonmanager.ui.theme.DHairStudioTheme
import ba.dhairstudio.salonmanager.ui.theme.SalonBlush
import ba.dhairstudio.salonmanager.ui.theme.SalonIvory
import ba.dhairstudio.salonmanager.viewmodel.SalonViewModel

class MainActivity : ComponentActivity() {

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureChannel(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            DHairStudioTheme {
                val vm: SalonViewModel = viewModel()
                val uiState by vm.uiState.collectAsStateWithLifecycle()

                if (!uiState.isSignedIn) {
                    SignInScreen(state = uiState, onSignIn = vm::signIn)
                } else {
                    MainScaffold(vm = vm)
                }
            }
        }
    }
}

@Composable
private fun MainScaffold(vm: SalonViewModel) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    var currentTab by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedAppointment by remember { mutableStateOf<Appointment?>(null) }

    Scaffold(
        containerColor = SalonIvory,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = SalonBlush,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Novi termin")
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == 0,
                    onClick = { currentTab = 0 },
                    icon = { Icon(Icons.Default.Today, contentDescription = null) },
                    label = { Text("Danas") }
                )
                NavigationBarItem(
                    selected = currentTab == 1,
                    onClick = { currentTab = 1 },
                    icon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                    label = { Text("Kalendar") }
                )
                NavigationBarItem(
                    selected = currentTab == 2,
                    onClick = { currentTab = 2 },
                    icon = { Icon(Icons.Default.People, contentDescription = null) },
                    label = { Text("Klijenti") }
                )
                NavigationBarItem(
                    selected = currentTab == 3,
                    onClick = { currentTab = 3 },
                    icon = { Icon(Icons.Default.Menu, contentDescription = null) },
                    label = { Text("Više") }
                )
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (currentTab) {
                0 -> TodayScreen(
                    state = state,
                    todayIso = vm.todayDate(),
                    onSelectAppointment = { selectedAppointment = it }
                )
                1 -> CalendarScreen(
                    state = state,
                    todayIso = vm.todayDate(),
                    onSelectAppointment = { selectedAppointment = it }
                )
                2 -> CustomersScreen(
                    state = state,
                    onSelectCustomer = { }
                )
                else -> MoreScreen(
                    state = state,
                    onToggleNotifications = vm::toggleNotifications,
                    onSignOut = vm::signOut
                )
            }
        }
    }

    if (showAddDialog) {
        AddAppointmentDialog(
            state = state,
            todayIso = vm.todayDate(),
            onDismiss = { showAddDialog = false },
            onSave = vm::saveAppointment
        )
    }

    selectedAppointment?.let { apt ->
        AppointmentDetailDialog(
            appointment = apt,
            onDismiss = { selectedAppointment = null },
            onUpdateStatus = { status, price, details ->
                vm.updateStatus(apt.id, status, price, details)
            }
        )
    }
}

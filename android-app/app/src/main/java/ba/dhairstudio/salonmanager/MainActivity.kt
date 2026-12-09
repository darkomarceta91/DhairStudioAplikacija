package ba.dhairstudio.salonmanager

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ba.dhairstudio.salonmanager.data.model.Appointment
import ba.dhairstudio.salonmanager.data.model.Customer
import ba.dhairstudio.salonmanager.data.model.PaymentMethod
import ba.dhairstudio.salonmanager.notifications.NotificationHelper
import ba.dhairstudio.salonmanager.ui.screens.*
import ba.dhairstudio.salonmanager.ui.theme.DHairStudioTheme
import ba.dhairstudio.salonmanager.ui.theme.SalonBlush
import ba.dhairstudio.salonmanager.ui.theme.SalonIvory
import ba.dhairstudio.salonmanager.ui.theme.SalonRedSoft
import ba.dhairstudio.salonmanager.utils.MessageTemplateType
import ba.dhairstudio.salonmanager.utils.SalonFormatters
import ba.dhairstudio.salonmanager.viewmodel.SalonViewModel

private data class NotificationDeepLink(
    val appointmentId: String,
    val openReminder: Boolean,
    val fromNotification: Boolean
)

private data class AppointmentDraftRequest(
    val editingAppointment: Appointment? = null,
    val prefillDateIso: String = SalonFormatters.todayIso(),
    val prefillStartTime: String = "10:00",
    val prefillEmployeeId: String? = null,
    val prefillCustomerId: String? = null
)

private data class ReminderSheetTarget(
    val appointment: Appointment? = null,
    val customer: Customer? = null,
    val template: MessageTemplateType = MessageTemplateType.PODSJETNIK,
    val isAutoReminder: Boolean = false
)

class MainActivity : ComponentActivity() {

    private var deepLinkState = mutableStateOf<NotificationDeepLink?>(null)

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Permission status is refreshed on lifecycle resume inside Compose
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureChannel(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        extractDeepLink(intent)

        setContent {
            DHairStudioTheme {
                val vm: SalonViewModel = viewModel()
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                val lifecycleOwner = LocalLifecycleOwner.current

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            vm.refreshDeviceReminderStatus()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                if (uiState.isAuthChecking) {
                    Surface(
                        color = SalonIvory,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Učitavanje salona...",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    }
                } else if (!uiState.hasActiveFirebaseSession) {
                    LoginScreen(
                        isSigningIn = uiState.isSigningIn,
                        loginError = uiState.loginError,
                        onLogin = vm::signInWithUsername,
                        onClearError = vm::clearLoginError
                    )
                } else if (uiState.needsEmailVerification) {
                    EmailVerificationScreen(
                        email = uiState.unverifiedEmail,
                        isBusy = uiState.isVerificationBusy,
                        statusMessage = uiState.verificationMessage,
                        errorMessage = uiState.verificationError,
                        onResendVerification = vm::resendVerificationEmail,
                        onCheckVerification = vm::checkEmailVerification,
                        onSignOut = vm::signOut
                    )
                } else if (uiState.needsAdminProfileLink) {
                    PendingProfileScreen(
                        uid = uiState.profileLinkUid,
                        email = uiState.profileLinkEmail,
                        isMissingProfileDoc = uiState.isMissingProfileDoc,
                        isBusy = uiState.isCheckingProfile,
                        errorMessage = uiState.profileLinkError,
                        onRecheck = vm::recheckUserProfile,
                        onSignOut = vm::signOut
                    )
                } else {
                    MainScaffold(
                        vm = vm,
                        pendingDeepLink = deepLinkState.value,
                        onConsumeDeepLink = { deepLinkState.value = null },
                        onRequestNotifPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLink(intent)
    }

    private fun extractDeepLink(intent: Intent?) {
        val aptId = intent?.getStringExtra("appointmentId")?.takeIf { it.isNotBlank() } ?: return
        deepLinkState.value = NotificationDeepLink(
            appointmentId = aptId,
            openReminder = intent.getBooleanExtra("openReminder", true),
            fromNotification = intent.getBooleanExtra("fromNotification", false)
        )
    }
}

@Composable
private fun MainScaffold(
    vm: SalonViewModel,
    pendingDeepLink: NotificationDeepLink?,
    onConsumeDeepLink: () -> Unit,
    onRequestNotifPermission: () -> Unit
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by remember { mutableIntStateOf(0) } // 0=Danas, 1=Kalendar, 2=Klijentice, 3=Više
    var moreDestination by remember { mutableStateOf(MoreDestination.HUB) }
    var targetCustomerId by remember { mutableStateOf<String?>(null) }

    var draftRequest by remember { mutableStateOf<AppointmentDraftRequest?>(null) }
    var selectedAppointmentId by remember { mutableStateOf<String?>(null) }
    var checkoutAppointmentId by remember { mutableStateOf<String?>(null) }
    var reminderTarget by remember { mutableStateOf<ReminderSheetTarget?>(null) }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            vm.clearMessages()
        }
    }

    LaunchedEffect(pendingDeepLink, state.appointments) {
        val dl = pendingDeepLink ?: return@LaunchedEffect
        val matched = state.appointments.firstOrNull { it.id == dl.appointmentId }
        if (matched != null) {
            selectedAppointmentId = matched.id
            if (dl.openReminder) {
                reminderTarget = ReminderSheetTarget(
                    appointment = matched,
                    template = MessageTemplateType.PODSJETNIK,
                    isAutoReminder = true
                )
            }
            if (dl.fromNotification) {
                vm.logReminderShown(matched.id)
            }
            onConsumeDeepLink()
        } else if (dl.appointmentId == "test-preview") {
            currentTab = 3
            moreDestination = MoreDestination.REMINDERS
            onConsumeDeepLink()
        }
    }

    val selectedAppointment = remember(selectedAppointmentId, state.appointments) {
        selectedAppointmentId?.let { id -> state.appointments.firstOrNull { it.id == id } }
    }
    val checkoutAppointment = remember(checkoutAppointmentId, state.appointments) {
        checkoutAppointmentId?.let { id -> state.appointments.firstOrNull { it.id == id } }
    }

    Scaffold(
        containerColor = SalonIvory,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (currentTab == 0 || currentTab == 1) {
                FloatingActionButton(
                    onClick = {
                        draftRequest = AppointmentDraftRequest(prefillDateIso = vm.todayDate())
                    },
                    containerColor = SalonBlush,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Novi termin")
                }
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
                    label = { Text("Klijentice") }
                )
                NavigationBarItem(
                    selected = currentTab == 3,
                    onClick = {
                        currentTab = 3
                        moreDestination = MoreDestination.HUB
                    },
                    icon = { Icon(Icons.Default.Menu, contentDescription = null) },
                    label = { Text("Više") }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {

            state.syncError?.let { err ->
                Surface(
                    color = SalonRedSoft,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = err,
                            color = Color(0xFF9E2F2F),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = vm::clearMessages) {
                            Text("Zatvori")
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (currentTab) {
                    0 -> TodayScreen(
                        state = state,
                        todayIso = vm.todayDate(),
                        onSelectAppointment = { selectedAppointmentId = it.id },
                        onEditAppointment = { apt ->
                            draftRequest = AppointmentDraftRequest(editingAppointment = apt)
                        },
                        onStartTreatment = vm::startTreatment,
                        onCheckoutAppointment = { checkoutAppointmentId = it.id },
                        onOpenCustomerProfile = { custId ->
                            targetCustomerId = custId
                            currentTab = 2
                        },
                        onOpenReminderMessage = { apt, tpl ->
                            reminderTarget = ReminderSheetTarget(appointment = apt, template = tpl)
                        },
                        onAddAppointmentWithPrefill = { d, t, empId ->
                            draftRequest = AppointmentDraftRequest(
                                prefillDateIso = d,
                                prefillStartTime = t,
                                prefillEmployeeId = empId
                            )
                        },
                        onOpenRemindersScreen = {
                            currentTab = 3
                            moreDestination = MoreDestination.REMINDERS
                        },
                        onOpenMessagesScreen = {
                            currentTab = 3
                            moreDestination = MoreDestination.MESSAGES
                        }
                    )

                    1 -> CalendarScreen(
                        state = state,
                        todayIso = vm.todayDate(),
                        onSelectAppointment = { selectedAppointmentId = it.id },
                        onAddAppointmentWithPrefill = { d, t, empId ->
                            draftRequest = AppointmentDraftRequest(
                                prefillDateIso = d,
                                prefillStartTime = t,
                                prefillEmployeeId = empId
                            )
                        }
                    )

                    2 -> CustomersScreen(
                        state = state,
                        initialSelectedCustomerId = targetCustomerId,
                        onClearInitialCustomer = { targetCustomerId = null },
                        onCreateCustomer = vm::createCustomer,
                        onUpdateCustomerFields = vm::updateCustomerFields,
                        onAdjustLoyaltyPoints = vm::adjustCustomerLoyaltyPoints,
                        onSelectAppointment = { selectedAppointmentId = it.id },
                        onOpenMessageForCustomer = { cust, tpl ->
                            reminderTarget = ReminderSheetTarget(customer = cust, template = tpl)
                        },
                        onBookNextForCustomer = { cust, dateIso ->
                            draftRequest = AppointmentDraftRequest(
                                prefillDateIso = dateIso,
                                prefillCustomerId = cust.id
                            )
                        }
                    )

                    else -> when (moreDestination) {
                        MoreDestination.HUB -> MoreMenuScreen(
                            state = state,
                            onSelectDestination = { moreDestination = it }
                        )
                        MoreDestination.FINANCE_DEBTS -> AnalyticsFinanceScreen(
                            state = state,
                            todayIso = vm.todayDate(),
                            focusDebtsFirst = true,
                            onBack = { moreDestination = MoreDestination.HUB },
                            onSelectAppointment = { selectedAppointmentId = it.id },
                            onQuickCashDebtSettle = { apt ->
                                vm.recordFollowUpPayment(
                                    appointment = apt,
                                    amountBam = apt.effectiveDebtAmountBam(),
                                    method = PaymentMethod.GOTOVINA,
                                    note = "Brza naplata duga"
                                )
                            }
                        )
                        MoreDestination.ANALYTICS -> AnalyticsFinanceScreen(
                            state = state,
                            todayIso = vm.todayDate(),
                            focusDebtsFirst = false,
                            onBack = { moreDestination = MoreDestination.HUB },
                            onSelectAppointment = { selectedAppointmentId = it.id },
                            onQuickCashDebtSettle = { apt ->
                                vm.recordFollowUpPayment(
                                    appointment = apt,
                                    amountBam = apt.effectiveDebtAmountBam(),
                                    method = PaymentMethod.GOTOVINA,
                                    note = "Brza naplata duga"
                                )
                            }
                        )
                        MoreDestination.LOYALTY -> LoyaltyScreen(
                            state = state,
                            onBack = { moreDestination = MoreDestination.HUB },
                            onSaveLoyaltySettings = vm::updateLoyaltySettings,
                            onOpenCustomerProfile = { custId ->
                                targetCustomerId = custId
                                currentTab = 2
                            }
                        )
                        MoreDestination.SERVICES -> ServicesScreen(
                            state = state,
                            onBack = { moreDestination = MoreDestination.HUB },
                            onSeedStarterServices = vm::seedStarterServices,
                            onCreateService = vm::createService,
                            onUpdateServiceFields = vm::updateServiceFields,
                            onDeleteService = vm::deleteService
                        )
                        MoreDestination.EMPLOYEES -> EmployeesScreen(
                            state = state,
                            onBack = { moreDestination = MoreDestination.HUB },
                            onCreateEmployee = vm::createEmployee,
                            onUpdateEmployeeFields = vm::updateEmployeeFields,
                            onUpdateEmployeeSchedule = vm::updateEmployeeSchedule
                        )
                        MoreDestination.MATERIALS -> MaterialsScreen(
                            state = state,
                            onBack = { moreDestination = MoreDestination.HUB },
                            onCreateMaterial = vm::createMaterial,
                            onUpdateQuantity = vm::updateMaterialQuantity,
                            onRestockMaterial = vm::restockMaterial,
                            onDeleteMaterial = vm::deleteMaterial
                        )
                        MoreDestination.REMINDERS -> RemindersScreen(
                            state = state,
                            onBack = { moreDestination = MoreDestination.HUB },
                            onToggleNotifications = vm::toggleNotifications,
                            onUpdateMinutesBefore = vm::updateReminderMinutesBefore,
                            onRequestNotificationPermission = onRequestNotifPermission,
                            onTriggerManualSync = vm::triggerManualBackgroundSync,
                            onSendTestNotification = vm::sendTestReminderNotification,
                            onOpenAppointmentById = { aptId -> selectedAppointmentId = aptId },
                            onSendMessageForAppointmentId = { aptId ->
                                state.appointments.firstOrNull { it.id == aptId }?.let { apt ->
                                    reminderTarget = ReminderSheetTarget(
                                        appointment = apt,
                                        template = MessageTemplateType.PODSJETNIK
                                    )
                                }
                            }
                        )
                        MoreDestination.MESSAGES -> MessagesScreen(
                            state = state,
                            todayIso = vm.todayDate(),
                            onBack = { moreDestination = MoreDestination.HUB },
                            onOpenReminderForAppointment = { apt, tpl ->
                                reminderTarget = ReminderSheetTarget(appointment = apt, template = tpl)
                            },
                            onOpenMessageForCustomer = { cust, tpl ->
                                reminderTarget = ReminderSheetTarget(customer = cust, template = tpl)
                            }
                        )
                        MoreDestination.SETTINGS -> SettingsScreen(
                            state = state,
                            onBack = { moreDestination = MoreDestination.HUB },
                            onUpdateWorkingHours = vm::updateWorkingHours,
                            onUpdateSlotInterval = vm::updateSlotInterval,
                            onToggleNotifications = vm::toggleNotifications,
                            onUpdateMinutesBefore = vm::updateReminderMinutesBefore,
                            onOpenRemindersScreen = { moreDestination = MoreDestination.REMINDERS },
                            onSignOut = vm::signOut
                        )
                    }
                }
            }
        }
    }

    draftRequest?.let { req ->
        AddEditAppointmentSheet(
            state = state,
            editingAppointment = req.editingAppointment,
            prefillDateIso = req.prefillDateIso,
            prefillStartTime = req.prefillStartTime,
            prefillEmployeeId = req.prefillEmployeeId,
            prefillCustomerId = req.prefillCustomerId,
            onDismiss = { draftRequest = null },
            onCreateAppointment = { draft, fName, lName, onDone ->
                vm.createAppointmentWithCustomer(draft, fName, lName) { savedApt, offerImmediate ->
                    if (offerImmediate) {
                        reminderTarget = ReminderSheetTarget(
                            appointment = savedApt,
                            template = MessageTemplateType.PODSJETNIK,
                            isAutoReminder = true
                        )
                    }
                    onDone(savedApt, offerImmediate)
                }
            },
            onUpdatePartial = vm::updateAppointmentPartial
        )
    }

    selectedAppointment?.let { apt ->
        AppointmentDetailSheet(
            appointment = apt,
            state = state,
            onDismiss = { selectedAppointmentId = null },
            onStartTreatment = vm::startTreatment,
            onOpenCheckout = { target ->
                selectedAppointmentId = null
                checkoutAppointmentId = target.id
            },
            onOpenCustomerProfile = { custId ->
                selectedAppointmentId = null
                targetCustomerId = custId
                currentTab = 2
            },
            onOpenReminderMessage = { target, tpl ->
                reminderTarget = ReminderSheetTarget(appointment = target, template = tpl)
            },
            onOpenEdit = { target ->
                selectedAppointmentId = null
                draftRequest = AppointmentDraftRequest(editingAppointment = target)
            },
            onCopyAppointment = { target ->
                selectedAppointmentId = null
                draftRequest = AppointmentDraftRequest(
                    prefillDateIso = target.date,
                    prefillStartTime = target.startTime,
                    prefillEmployeeId = target.employeeId,
                    prefillCustomerId = target.customerId
                )
            },
            onRepeatFourWeeks = { target ->
                selectedAppointmentId = null
                draftRequest = AppointmentDraftRequest(
                    prefillDateIso = SalonFormatters.addDaysIso(target.date, 28),
                    prefillStartTime = target.startTime,
                    prefillEmployeeId = target.employeeId,
                    prefillCustomerId = target.customerId
                )
            },
            onUpdateStatus = vm::updateStatus,
            onUpdatePartial = vm::updateAppointmentPartial,
            onRecordFollowUpPayment = vm::recordFollowUpPayment,
            onDeleteAppointment = vm::deleteAppointment
        )
    }

    checkoutAppointment?.let { apt ->
        CheckoutSheet(
            appointment = apt,
            state = state,
            onDismiss = { checkoutAppointmentId = null },
            onCompleteCheckout = vm::completeTreatmentAndCheckout,
            onBookNextVisit = { cust, nextIso ->
                draftRequest = AppointmentDraftRequest(
                    prefillDateIso = nextIso,
                    prefillCustomerId = cust?.id
                )
            }
        )
    }

    reminderTarget?.let { target ->
        ReminderSendModalSheet(
            appointment = target.appointment,
            customer = target.customer,
            initialTemplate = target.template,
            isAutoReminder = target.isAutoReminder,
            reminderMinutesBefore = state.reminderMinutesBefore,
            onDismiss = { reminderTarget = null },
            onLogChannelOpened = vm::logReminderChannelOpened,
            onLogSkipped = vm::logReminderSkipped
        )
    }
}

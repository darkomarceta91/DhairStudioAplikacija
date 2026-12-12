package ba.dhairstudio.salonmanager.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ba.dhairstudio.salonmanager.BuildConfig
import ba.dhairstudio.salonmanager.data.firebase.AuthUsernameMapper
import ba.dhairstudio.salonmanager.data.firebase.FirebaseService
import ba.dhairstudio.salonmanager.data.firebase.UsernameResolution
import ba.dhairstudio.salonmanager.data.local.ReminderLocalStore
import ba.dhairstudio.salonmanager.data.local.ReminderPreferencesState
import ba.dhairstudio.salonmanager.data.local.ScheduledAlarmRecord
import ba.dhairstudio.salonmanager.data.model.*
import ba.dhairstudio.salonmanager.data.repository.CheckoutRequest
import ba.dhairstudio.salonmanager.data.repository.MissingUserProfileException
import ba.dhairstudio.salonmanager.data.repository.SalonRepository
import ba.dhairstudio.salonmanager.notifications.AppointmentReminderScheduler
import ba.dhairstudio.salonmanager.notifications.NotificationHelper
import ba.dhairstudio.salonmanager.notifications.ReminderPermissionStatus
import ba.dhairstudio.salonmanager.notifications.SalonSyncWorker
import ba.dhairstudio.salonmanager.utils.SalonFormatters
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.round

data class SalonUiState(
    val isLoading: Boolean = true,
    val isAuthChecking: Boolean = true,
    val hasActiveFirebaseSession: Boolean = false,
    val needsEmailVerification: Boolean = false,
    val unverifiedEmail: String? = null,
    val isVerificationBusy: Boolean = false,
    val verificationMessage: String? = null,
    val verificationError: String? = null,
    val needsAdminProfileLink: Boolean = false,
    val isMissingProfileDoc: Boolean = false,
    val profileLinkUid: String? = null,
    val profileLinkEmail: String? = null,
    val isCheckingProfile: Boolean = false,
    val profileLinkError: String? = null,
    val isSigningIn: Boolean = false,
    val loginError: String? = null,
    val currentUser: StaffUser? = null,
    val appointments: List<Appointment> = emptyList(),
    val customers: List<Customer> = emptyList(),
    val services: List<ServiceItem> = emptyList(),
    val employees: List<Employee> = emptyList(),
    val materials: List<MaterialItem> = emptyList(),
    val settings: SalonSettings = SalonSettings(workingHours = SalonFormatters.defaultWorkingHours()),
    val hasSettingsDoc: Boolean = false,
    val reminderPermissions: ReminderPermissionStatus = ReminderPermissionStatus(true, true, true),
    val reminderPrefsState: ReminderPreferencesState = ReminderPreferencesState(
        salonId = BuildConfig.SALON_ID,
        notificationsEnabled = true,
        reminderMinutesBefore = 60,
        lastSyncAtMillis = 0L,
        lastSyncStatus = "Sinhronizacija još nije pokrenuta",
        lastSyncError = null
    ),
    val scheduledAlarms: List<ScheduledAlarmRecord> = emptyList(),
    val syncError: String? = null,
    val statusMessage: String? = null
) {
    val notificationsEnabled: Boolean
        get() = settings.notificationsEnabled

    val reminderMinutesBefore: Int
        get() = settings.reminderMinutesBefore

    val isOwner: Boolean
        get() = currentUser?.isOwner == true
}

class SalonViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val firebaseService = FirebaseService()
    private val repository = SalonRepository(firebaseService)
    private val localStore = ReminderLocalStore.getInstance(appContext)
    private val reminderScheduler = AppointmentReminderScheduler(appContext)

    private val _uiState = MutableStateFlow(
        SalonUiState(
            reminderPermissions = NotificationHelper.getPermissionStatus(appContext),
            reminderPrefsState = localStore.getPreferencesState(),
            scheduledAlarms = localStore.getScheduledAlarms()
        )
    )
    val uiState: StateFlow<SalonUiState> = _uiState.asStateFlow()

    private var streamsJob: Job? = null
    private var initialVerificationSentForUid: String? = null

    init {
        NotificationHelper.ensureChannel(appContext)
        observeAuthAndSync()
    }

    private fun observeAuthAndSync() {
        viewModelScope.launch {
            firebaseService.observeAuthUser().collectLatest { user ->
                streamsJob?.cancel()
                if (user == null || user.isAnonymous) {
                    if (user?.isAnonymous == true) {
                        firebaseService.signOut()
                    }
                    initialVerificationSentForUid = null
                    SalonSyncWorker.cancelAllSyncWork(appContext)
                    reminderScheduler.cancelAllAlarms()
                    _uiState.update {
                        SalonUiState(
                            isLoading = false,
                            isAuthChecking = false,
                            hasActiveFirebaseSession = false,
                            needsEmailVerification = false,
                            isSigningIn = it.isSigningIn,
                            loginError = it.loginError,
                            reminderPermissions = NotificationHelper.getPermissionStatus(appContext),
                            reminderPrefsState = localStore.getPreferencesState(),
                            scheduledAlarms = localStore.getScheduledAlarms()
                        )
                    }
                } else if (
                    user.email?.lowercase() == "draganamarceta1996@gmail.com" &&
                    user.uid != AuthUsernameMapper.EXPECTED_DRAGANA_UID
                ) {
                    firebaseService.signOut()
                    SalonSyncWorker.cancelAllSyncWork(appContext)
                    reminderScheduler.cancelAllAlarms()
                    _uiState.update {
                        SalonUiState(
                            isLoading = false,
                            isAuthChecking = false,
                            hasActiveFirebaseSession = false,
                            needsEmailVerification = false,
                            isSigningIn = false,
                            loginError = "Prijavljeni nalog nema očekivani postojeći Firebase UID. Zaustavljeno radi zaštite podataka.",
                            reminderPermissions = NotificationHelper.getPermissionStatus(appContext),
                            reminderPrefsState = localStore.getPreferencesState(),
                            scheduledAlarms = localStore.getScheduledAlarms()
                        )
                    }
                } else if (!user.isEmailVerified) {
                    SalonSyncWorker.cancelAllSyncWork(appContext)
                    reminderScheduler.cancelAllAlarms()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isAuthChecking = false,
                            hasActiveFirebaseSession = true,
                            needsEmailVerification = true,
                            unverifiedEmail = user.email,
                            needsAdminProfileLink = false,
                            isMissingProfileDoc = false,
                            profileLinkError = null,
                            isSigningIn = false,
                            loginError = null,
                            syncError = null
                        )
                    }
                    if (initialVerificationSentForUid != user.uid) {
                        initialVerificationSentForUid = user.uid
                        firebaseService.sendEmailVerification()
                            .onSuccess {
                                _uiState.update {
                                    it.copy(
                                        verificationMessage = "Verifikacioni e-mail je poslan na ${user.email ?: "vašu e-mail adresu"}. Otvorite link u poruci, pa dodirnite „Provjeri verifikaciju“.",
                                        verificationError = null
                                    )
                                }
                            }
                    }
                } else {
                    loadVerifiedUserAndBind(user)
                }
            }
        }
    }

    private suspend fun loadVerifiedUserAndBind(user: com.google.firebase.auth.FirebaseUser) {
        if (user.isAnonymous || !user.isEmailVerified) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isAuthChecking = false,
                    hasActiveFirebaseSession = !user.isAnonymous,
                    needsEmailVerification = !user.isAnonymous,
                    unverifiedEmail = user.email,
                    needsAdminProfileLink = false,
                    isCheckingProfile = false,
                    verificationError = "Potrebna je verifikacija e-mail adrese prije pristupa salonu."
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isLoading = true,
                isAuthChecking = false,
                hasActiveFirebaseSession = true,
                needsEmailVerification = false,
                unverifiedEmail = null,
                isVerificationBusy = false,
                verificationMessage = null,
                verificationError = null,
                needsAdminProfileLink = false,
                isCheckingProfile = false,
                profileLinkError = null,
                isSigningIn = false,
                loginError = null,
                syncError = null
            )
        }
        repository.ensureUserProfile(user)
            .onSuccess { profile ->
                _uiState.update {
                    it.copy(
                        isAuthChecking = false,
                        hasActiveFirebaseSession = true,
                        needsEmailVerification = false,
                        needsAdminProfileLink = false,
                        isMissingProfileDoc = false,
                        profileLinkUid = null,
                        profileLinkEmail = null,
                        isCheckingProfile = false,
                        profileLinkError = null,
                        isSigningIn = false,
                        loginError = null,
                        currentUser = profile,
                        isLoading = false
                    )
                }
                SalonSyncWorker.schedulePeriodicSync(appContext)
                bindSalonStreams(profile.salonId)
            }
            .onFailure { err ->
                val isMissing = err is MissingUserProfileException
                val msg = if (err is com.google.firebase.firestore.FirebaseFirestoreException) {
                    FirebaseService.mapFirestoreError(err, "users/${user.uid}")
                } else {
                    err.localizedMessage ?: FirebaseService.mapFirestoreError(err, "users/${user.uid}")
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isAuthChecking = false,
                        hasActiveFirebaseSession = true,
                        needsEmailVerification = false,
                        needsAdminProfileLink = true,
                        isMissingProfileDoc = isMissing,
                        profileLinkUid = user.uid,
                        profileLinkEmail = user.email,
                        isCheckingProfile = false,
                        profileLinkError = msg,
                        isSigningIn = false,
                        currentUser = null,
                        syncError = msg
                    )
                }
            }
    }

    fun recheckUserProfile() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isCheckingProfile = true, profileLinkError = null)
            }
            firebaseService.reloadCurrentUser()
                .onSuccess { reloaded ->
                    if (!reloaded.isEmailVerified) {
                        _uiState.update {
                            it.copy(
                                isCheckingProfile = false,
                                needsEmailVerification = true,
                                needsAdminProfileLink = false,
                                unverifiedEmail = reloaded.email,
                                verificationError = "E-mail adresa ovog naloga još nije verifikovana."
                            )
                        }
                    } else {
                        loadVerifiedUserAndBind(reloaded)
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isCheckingProfile = false,
                            profileLinkError = "Provjera profila nije uspjela: ${err.localizedMessage ?: "pokušajte ponovo."}"
                        )
                    }
                }
        }
    }

    fun resendVerificationEmail() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isVerificationBusy = true, verificationError = null)
            }
            firebaseService.sendEmailVerification()
                .onSuccess {
                    val email = firebaseService.auth.currentUser?.email
                    _uiState.update {
                        it.copy(
                            isVerificationBusy = false,
                            verificationMessage = "Verifikacioni e-mail je ponovo poslan na ${email ?: "vašu e-mail adresu"}.",
                            verificationError = null
                        )
                    }
                }
                .onFailure { err ->
                    val tooMany = err is com.google.firebase.FirebaseTooManyRequestsException
                    _uiState.update {
                        it.copy(
                            isVerificationBusy = false,
                            verificationError = if (tooMany) {
                                "Verifikacioni e-mail je već nedavno poslan. Provjerite inbox ili sačekajte minut."
                            } else {
                                "Slanje verifikacionog e-maila nije uspjelo. Pokušajte ponovo."
                            }
                        )
                    }
                }
        }
    }

    fun checkEmailVerification() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isVerificationBusy = true, verificationError = null)
            }
            firebaseService.reloadCurrentUser()
                .onSuccess { reloaded ->
                    if (!reloaded.isEmailVerified) {
                        _uiState.update {
                            it.copy(
                                isVerificationBusy = false,
                                verificationError = "E-mail još nije verifikovan. Otvorite verifikacioni link iz e-maila i pokušajte ponovo."
                            )
                        }
                    } else {
                        loadVerifiedUserAndBind(reloaded)
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isVerificationBusy = false,
                            verificationError = "Provjera verifikacije nije uspjela: ${err.localizedMessage ?: "pokušajte ponovo."}"
                        )
                    }
                }
        }
    }

    fun signInWithUsername(username: String, password: String) {
        val trimmedUser = username.trim()
        if (trimmedUser.isEmpty() || password.isEmpty()) {
            _uiState.update { it.copy(loginError = "Unesite korisničko ime i lozinku.") }
            return
        }

        val email = when (val res = AuthUsernameMapper.resolveEmail(trimmedUser)) {
            is UsernameResolution.Success -> res.email
            UsernameResolution.InvalidUsername -> {
                _uiState.update { it.copy(loginError = "Neispravno korisničko ime ili lozinka.") }
                return
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSigningIn = true, loginError = null, syncError = null) }
            firebaseService.signInWithEmailAndPassword(email, password)
                .onSuccess { signedInUser ->
                    if (
                        signedInUser.email?.lowercase() == "draganamarceta1996@gmail.com" &&
                        signedInUser.uid != AuthUsernameMapper.EXPECTED_DRAGANA_UID
                    ) {
                        firebaseService.signOut()
                        _uiState.update {
                            it.copy(
                                isSigningIn = false,
                                loginError = "Prijavljeni nalog nema očekivani postojeći Firebase UID. Zaustavljeno radi zaštite podataka."
                            )
                        }
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSigningIn = false,
                            loginError = err.message ?: err.localizedMessage ?: "Prijava nije uspjela."
                        )
                    }
                }
        }
    }

    fun clearLoginError() {
        _uiState.update { it.copy(loginError = null) }
    }

    fun signOut() {
        firebaseService.signOut()
    }

    private fun bindSalonStreams(salonId: String) {
        streamsJob?.cancel()
        streamsJob = viewModelScope.launch {
            launch {
                repository.observeSettings(salonId)
                    .catch { err ->
                        _uiState.update {
                            it.copy(syncError = FirebaseService.mapFirestoreError(err, "settings/$salonId"))
                        }
                    }
                    .collect { loadedSettings ->
                        if (loadedSettings != null) {
                            val normalized = if (loadedSettings.workingHours.isEmpty()) {
                                loadedSettings.copy(workingHours = SalonFormatters.defaultWorkingHours())
                            } else {
                                loadedSettings
                            }
                            _uiState.update {
                                it.copy(settings = normalized, hasSettingsDoc = true)
                            }
                            rescheduleAllLoadedAppointments()
                        } else {
                            _uiState.update { it.copy(hasSettingsDoc = false) }
                        }
                    }
            }

            launch {
                repository.observeAppointments(salonId)
                    .catch { err ->
                        _uiState.update {
                            it.copy(syncError = FirebaseService.mapFirestoreError(err, "appointments"))
                        }
                    }
                    .collect { list ->
                        _uiState.update { it.copy(appointments = list) }
                        rescheduleAllLoadedAppointments()
                    }
            }

            launch {
                repository.observeCustomers(salonId)
                    .catch { err ->
                        _uiState.update {
                            it.copy(syncError = FirebaseService.mapFirestoreError(err, "customers"))
                        }
                    }
                    .collect { list ->
                        _uiState.update { it.copy(customers = list) }
                    }
            }

            launch {
                repository.observeServices(salonId)
                    .catch { err ->
                        _uiState.update {
                            it.copy(syncError = FirebaseService.mapFirestoreError(err, "services"))
                        }
                    }
                    .collect { list ->
                        _uiState.update { it.copy(services = list) }
                    }
            }

            launch {
                repository.observeEmployees(salonId)
                    .catch { err ->
                        _uiState.update {
                            it.copy(syncError = FirebaseService.mapFirestoreError(err, "employees"))
                        }
                    }
                    .collect { list ->
                        _uiState.update { it.copy(employees = list) }
                    }
            }

            launch {
                repository.observeMaterials(salonId)
                    .catch { err ->
                        _uiState.update {
                            it.copy(syncError = FirebaseService.mapFirestoreError(err, "materials"))
                        }
                    }
                    .collect { list ->
                        _uiState.update { it.copy(materials = list) }
                    }
            }
        }
    }

    private fun rescheduleAllLoadedAppointments() {
        val state = _uiState.value
        val salonId = state.currentUser?.salonId ?: BuildConfig.SALON_ID
        reminderScheduler.syncAndScheduleAll(
            appointments = state.appointments,
            salonId = salonId,
            enabled = state.settings.notificationsEnabled,
            minutesBefore = state.settings.reminderMinutesBefore
        )
        localStore.recordSyncResult(
            success = true,
            statusLabel = "Aktivna realtime sinhronizacija (${state.appointments.size} termina)"
        )
        refreshDeviceReminderStatus()
    }

    fun refreshDeviceReminderStatus() {
        _uiState.update {
            it.copy(
                reminderPermissions = NotificationHelper.getPermissionStatus(appContext),
                reminderPrefsState = localStore.getPreferencesState(),
                scheduledAlarms = localStore.getScheduledAlarms()
            )
        }
    }

    fun triggerManualBackgroundSync() {
        SalonSyncWorker.enqueueImmediateSync(appContext)
        rescheduleAllLoadedAppointments()
        _uiState.update {
            it.copy(statusMessage = "Lokalni podsjetnici i WorkManager sinhronizacija su osvježeni.")
        }
    }

    fun sendTestReminderNotification() {
        NotificationHelper.showAppointmentReminder(
            context = appContext,
            appointmentId = "test-preview",
            customerName = "Marija Đurić",
            startTime = "10:00",
            serviceName = "Balayage",
            minutesBefore = _uiState.value.settings.reminderMinutesBefore,
            requestCode = 999999
        )
        _uiState.update { it.copy(statusMessage = "Testna obavijest je poslana na uređaj.") }
    }

    private fun requireActiveSession(): Boolean {
        if (firebaseService.auth.currentUser == null) {
            _uiState.update {
                it.copy(
                    syncError = "Nema aktivne Firebase sesije na ovom uređaju — izmjena nije upisana u zaštićenu bazu."
                )
            }
            return false
        }
        return true
    }

    fun findCustomerByPhone(phone: String): Customer? {
        val target = SalonFormatters.normalizePhoneDigits(phone)
        if (target.length < 6) return null
        return _uiState.value.customers.firstOrNull {
            SalonFormatters.normalizePhoneDigits(it.phone) == target
        }
    }

    fun hasConflict(candidate: Appointment, ignoreId: String? = null): Boolean {
        return SalonFormatters.hasAppointmentConflict(
            appointments = _uiState.value.appointments,
            ignoreId = ignoreId ?: candidate.id.takeIf { it.isNotBlank() },
            date = candidate.date,
            startTime = candidate.startTime,
            durationMinutes = candidate.durationMinutes,
            employeeId = candidate.employeeId
        ) != null
    }

    fun createAppointmentWithCustomer(
        draft: Appointment,
        firstNameIfNew: String = "",
        lastNameIfNew: String = "",
        onCreated: (Appointment, Boolean) -> Unit = { _, _ -> }
    ) {
        if (!requireActiveSession()) return
        if (hasConflict(draft)) {
            _uiState.update { it.copy(syncError = "Odabrana frizerka već ima termin u tom periodu.") }
            return
        }
        viewModelScope.launch {
            val salonId = _uiState.value.currentUser?.salonId ?: BuildConfig.SALON_ID
            var customerId = draft.customerId
            var finalName = draft.customerName
            var finalPhone = draft.customerPhone

            if (customerId.isBlank()) {
                val matched = findCustomerByPhone(draft.customerPhone)
                if (matched != null) {
                    customerId = matched.id
                    finalName = matched.fullName
                    finalPhone = matched.phone
                } else {
                    val splitParts = draft.customerName.trim().split(Regex("\\s+"))
                    val first = firstNameIfNew.ifBlank { splitParts.firstOrNull().orEmpty() }.ifBlank { "Klijent" }
                    val last = lastNameIfNew.ifBlank {
                        if (splitParts.size > 1) splitParts.drop(1).joinToString(" ") else ""
                    }
                    val newCust = Customer(
                        salonId = salonId,
                        firstName = first,
                        lastName = last,
                        phone = draft.customerPhone,
                        firstVisitDate = draft.date.ifBlank { todayDate() }
                    )
                    val custRes = repository.createCustomer(newCust)
                    if (custRes.isFailure) {
                        _uiState.update {
                            it.copy(
                                syncError = FirebaseService.mapFirestoreError(
                                    custRes.exceptionOrNull()!!,
                                    "customers"
                                )
                            )
                        }
                        return@launch
                    }
                    customerId = custRes.getOrThrow()
                    finalName = "$first $last".trim()
                }
            }

            val ready = draft.copy(
                salonId = salonId,
                customerId = customerId,
                customerName = finalName,
                customerPhone = finalPhone
            )

            repository.createAppointment(ready)
                .onSuccess { newId ->
                    val savedApt = ready.copy(id = newId)
                    val st = _uiState.value
                    reminderScheduler.scheduleSingleAppointment(
                        savedApt,
                        st.settings.notificationsEnabled,
                        st.settings.reminderMinutesBefore
                    )
                    refreshDeviceReminderStatus()
                    _uiState.update { it.copy(statusMessage = "Termin je sačuvan.", syncError = null) }

                    // Check if appointment starts today within reminder window (like PWA)
                    val offerImmediateReminder = shouldOfferImmediateReminder(
                        savedApt,
                        st.settings.reminderMinutesBefore
                    )
                    onCreated(savedApt, offerImmediateReminder)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(syncError = FirebaseService.mapFirestoreError(err, "appointments"))
                    }
                }
        }
    }

    private fun shouldOfferImmediateReminder(apt: Appointment, minutesBefore: Int): Boolean {
        if (apt.date != todayDate()) return false
        val start = runCatching {
            val d = java.time.LocalDate.parse(apt.date)
            val t = LocalTime.parse(apt.startTime)
            LocalDateTime.of(d, t).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull() ?: return false
        val diffMin = (start - System.currentTimeMillis()) / 60_000.0
        return diffMin > 0.0 && diffMin <= minutesBefore.toDouble()
    }

    fun updateAppointmentPartial(appointmentId: String, changedFields: Map<String, Any>) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            repository.updateAppointmentFields(appointmentId, changedFields)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Izmjene termina su sačuvane.", syncError = null) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(syncError = FirebaseService.mapFirestoreError(err, "appointments/$appointmentId"))
                    }
                }
        }
    }

    fun startTreatment(appointment: Appointment) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            repository.startTreatment(appointment)
                .onSuccess {
                    reminderScheduler.cancelReminder(appointment.id)
                    refreshDeviceReminderStatus()
                    _uiState.update {
                        it.copy(
                            statusMessage = "Tretman za ${appointment.customerName} je započet.",
                            syncError = null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(syncError = FirebaseService.mapFirestoreError(err, "appointments/${appointment.id}"))
                    }
                }
        }
    }

    fun completeTreatmentAndCheckout(
        request: CheckoutRequest,
        onCompleted: (Double, String?) -> Unit = { _, _ -> }
    ) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            repository.completeTreatmentAndCheckout(request)
                .onSuccess { pointsEarned ->
                    reminderScheduler.cancelReminder(request.appointment.id)
                    refreshDeviceReminderStatus()
                    val ptsText = if (pointsEarned > 0) " (+${pointsEarned.toInt()} bodova)" else ""
                    _uiState.update {
                        it.copy(
                            statusMessage = "Tretman završen i naplata evidentirana$ptsText.",
                            syncError = null
                        )
                    }
                    onCompleted(pointsEarned, request.nextVisitSuggestedDate)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(syncError = FirebaseService.mapFirestoreError(err, "checkout"))
                    }
                }
        }
    }

    fun recordFollowUpPayment(
        appointment: Appointment,
        amountBam: Double,
        method: PaymentMethod,
        note: String
    ) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            val state = _uiState.value
            val cust = state.customers.firstOrNull { it.id == appointment.customerId }
            repository.recordFollowUpPayment(
                appointment = appointment,
                amountBam = amountBam,
                method = method,
                note = note,
                loyaltySettings = state.settings.loyaltySettings,
                customer = cust
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        statusMessage = "Uplata od ${SalonFormatters.formatBam(amountBam)} je evidentirana.",
                        syncError = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(syncError = FirebaseService.mapFirestoreError(err, "appointments/${appointment.id}"))
                }
            }
        }
    }

    fun updateStatus(
        appointmentId: String,
        status: AppointmentStatus,
        finalPriceBam: Double? = null,
        treatmentDetails: TreatmentFormula? = null
    ) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            val state = _uiState.value
            val apt = state.appointments.firstOrNull { it.id == appointmentId }
            val cust = apt?.let { a -> state.customers.firstOrNull { it.id == a.customerId } }
            repository.updateAppointmentStatus(
                appointmentId = appointmentId,
                status = status,
                finalPriceBam = finalPriceBam,
                treatmentDetails = treatmentDetails,
                appointment = apt,
                customer = cust,
                loyaltySettings = state.settings.loyaltySettings
            )
                .onSuccess { earned ->
                    if (status != AppointmentStatus.ZAKAZANO && status != AppointmentStatus.POTVRDJENO) {
                        reminderScheduler.cancelReminder(appointmentId)
                        refreshDeviceReminderStatus()
                    }
                    val extra = if (status == AppointmentStatus.ZAVRSENO && earned > 0.0) {
                        " (+${earned.toInt()} bodova lojalnosti)"
                    } else {
                        ""
                    }
                    _uiState.update {
                        it.copy(
                            statusMessage = "Status termina ažuriran: ${status.label}$extra.",
                            syncError = null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(syncError = FirebaseService.mapFirestoreError(err, "appointments/$appointmentId"))
                    }
                }
        }
    }

    fun redeemLoyaltyReward(
        appointmentId: String,
        onResult: (Result<Triple<Double, Double, Double>>) -> Unit = {}
    ) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            val state = _uiState.value
            val apt = state.appointments.firstOrNull { it.id == appointmentId }
            if (apt == null) {
                onResult(Result.failure(IllegalStateException("Termin nije pronađen.")))
                return@launch
            }
            val cust = state.customers.firstOrNull { it.id == apt.customerId }
            if (cust == null) {
                onResult(Result.failure(IllegalStateException("Klijentica nije pronađena.")))
                return@launch
            }
            val res = repository.redeemCustomerLoyaltyReward(
                appointment = apt,
                customer = cust,
                loyaltySettings = state.settings.loyaltySettings,
                isOwner = state.isOwner
            )
            res.onSuccess { (discBam, discPct, _) ->
                _uiState.update {
                    it.copy(
                        statusMessage = "Popust lojalnosti -${discPct.toInt()}% (-${SalonFormatters.formatBam(discBam)}) je primijenjen.",
                        syncError = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(syncError = err.localizedMessage ?: "Primjena popusta nije uspjela.")
                }
            }
            onResult(res)
        }
    }

    fun verifyActionPassword(
        password: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            firebaseService.verifyActionPassword(password)
                .onSuccess { onSuccess() }
                .onFailure { err ->
                    onError(err.localizedMessage ?: "Provjera lozinke nije uspjela.")
                }
        }
    }

    fun deleteAppointment(appointmentId: String) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            repository.deleteAppointment(appointmentId)
                .onSuccess {
                    reminderScheduler.cancelReminder(appointmentId)
                    refreshDeviceReminderStatus()
                    _uiState.update { it.copy(statusMessage = "Termin je trajno obrisan.", syncError = null) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(syncError = FirebaseService.mapFirestoreError(err, "appointments/$appointmentId"))
                    }
                }
        }
    }

    fun deleteAppointmentsBatch(appointmentIds: List<String>) {
        if (!requireActiveSession() || appointmentIds.isEmpty()) return
        viewModelScope.launch {
            repository.deleteAppointmentsBatch(appointmentIds)
                .onSuccess {
                    appointmentIds.forEach { reminderScheduler.cancelReminder(it) }
                    refreshDeviceReminderStatus()
                    _uiState.update {
                        it.copy(
                            statusMessage = "Trajno obrisano ${appointmentIds.size} termina.",
                            syncError = null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(syncError = FirebaseService.mapFirestoreError(err, "appointments/batch"))
                    }
                }
        }
    }

    fun deleteCustomer(customerId: String, deleteLinkedAppointments: Boolean = true) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            val linkedIds = if (deleteLinkedAppointments) {
                _uiState.value.appointments.filter { it.customerId == customerId }.map { it.id }
            } else {
                emptyList()
            }
            repository.deleteCustomerWithAppointments(customerId, linkedIds)
                .onSuccess {
                    linkedIds.forEach { reminderScheduler.cancelReminder(it) }
                    refreshDeviceReminderStatus()
                    _uiState.update {
                        it.copy(statusMessage = "Klijentica je trajno obrisana.", syncError = null)
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(syncError = FirebaseService.mapFirestoreError(err, "customers/$customerId"))
                    }
                }
        }
    }

    fun deleteCustomersBatch(customerIds: List<String>, deleteLinkedAppointments: Boolean = true) {
        if (!requireActiveSession() || customerIds.isEmpty()) return
        viewModelScope.launch {
            val idSet = customerIds.toSet()
            val linkedIds = if (deleteLinkedAppointments) {
                _uiState.value.appointments.filter { it.customerId in idSet }.map { it.id }
            } else {
                emptyList()
            }
            repository.deleteCustomersBatch(customerIds, linkedIds)
                .onSuccess {
                    linkedIds.forEach { reminderScheduler.cancelReminder(it) }
                    refreshDeviceReminderStatus()
                    _uiState.update {
                        it.copy(
                            statusMessage = "Trajno obrisano ${customerIds.size} klijentica.",
                            syncError = null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(syncError = FirebaseService.mapFirestoreError(err, "customers/batch"))
                    }
                }
        }
    }

    fun logReminderShown(appointmentId: String) {
        viewModelScope.launch {
            repository.updateAppointmentReminderLog(
                appointmentId,
                ReminderLog(
                    notificationShownAt = Instant.now().toString(),
                    statusLabel = "Notifikacija prikazana"
                )
            )
        }
    }

    fun logReminderChannelOpened(appointmentId: String, channel: MessagingChannel) {
        viewModelScope.launch {
            val existing = _uiState.value.appointments.firstOrNull { it.id == appointmentId }?.reminderLog
            repository.updateAppointmentReminderLog(
                appointmentId,
                ReminderLog(
                    notificationShownAt = existing?.notificationShownAt,
                    selectedChannel = channel.wireValue,
                    appOpenedAt = Instant.now().toString(),
                    statusLabel = "Aplikacija otvorena · Slanje nije potvrđeno"
                )
            )
        }
    }

    fun logReminderSkipped(appointmentId: String) {
        viewModelScope.launch {
            val existing = _uiState.value.appointments.firstOrNull { it.id == appointmentId }?.reminderLog
            repository.updateAppointmentReminderLog(
                appointmentId,
                ReminderLog(
                    notificationShownAt = existing?.notificationShownAt,
                    selectedChannel = MessagingChannel.PRESKOCENO.wireValue,
                    appOpenedAt = existing?.appOpenedAt,
                    statusLabel = "Preskočeno slanje"
                )
            )
        }
    }

    // ── Customers ────────────────────────────────────────────────────────────────────────────

    fun createCustomer(customer: Customer, onCreated: (String) -> Unit = {}) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            val salonId = _uiState.value.currentUser?.salonId ?: BuildConfig.SALON_ID
            repository.createCustomer(customer.copy(salonId = salonId))
                .onSuccess { id ->
                    _uiState.update { it.copy(statusMessage = "Nova klijentica je dodana.", syncError = null) }
                    onCreated(id)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "customers")) }
                }
        }
    }

    fun updateCustomerFields(customerId: String, fields: Map<String, Any>) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            repository.updateCustomerFields(customerId, fields)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Podaci klijentice su ažurirani.", syncError = null) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "customers/$customerId")) }
                }
        }
    }

    fun adjustCustomerLoyaltyPoints(customer: Customer, delta: Double, reason: String) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            repository.adjustCustomerLoyaltyPoints(customer, delta, reason)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Bodovi lojalnosti su ažurirani.", syncError = null) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "customers/${customer.id}")) }
                }
        }
    }

    // ── Services ─────────────────────────────────────────────────────────────────────────────

    fun createService(service: ServiceItem, onCreated: (String) -> Unit = {}) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            val salonId = _uiState.value.currentUser?.salonId ?: BuildConfig.SALON_ID
            repository.createService(service.copy(salonId = salonId))
                .onSuccess { id ->
                    _uiState.update { it.copy(statusMessage = "Usluga je dodana.", syncError = null) }
                    onCreated(id)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "services")) }
                }
        }
    }

    fun updateServiceFields(serviceId: String, fields: Map<String, Any>) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            repository.updateServiceFields(serviceId, fields)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Usluga je ažurirana.", syncError = null) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "services/$serviceId")) }
                }
        }
    }

    fun deleteService(serviceId: String) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            repository.deleteService(serviceId)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Usluga je uklonjena.", syncError = null) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "services/$serviceId")) }
                }
        }
    }

    fun seedStarterServices() {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            val salonId = _uiState.value.currentUser?.salonId ?: BuildConfig.SALON_ID
            repository.seedMissingStarterServices(salonId)
                .onSuccess { added ->
                    val msg = if (added > 0) "Dodano $added modernih salonskih usluga." else "Sve početne usluge su već u cjenovniku."
                    _uiState.update { it.copy(statusMessage = msg, syncError = null) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "services")) }
                }
        }
    }

    // ── Employees ────────────────────────────────────────────────────────────────────────────

    fun createEmployee(employee: Employee) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            val salonId = _uiState.value.currentUser?.salonId ?: BuildConfig.SALON_ID
            repository.createEmployee(employee.copy(salonId = salonId))
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Nova zaposlena je dodana u tim.", syncError = null) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "employees")) }
                }
        }
    }

    fun updateEmployeeFields(employeeId: String, fields: Map<String, Any>) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            repository.updateEmployeeFields(employeeId, fields)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Podaci zaposlene su ažurirani.", syncError = null) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "employees/$employeeId")) }
                }
        }
    }

    fun updateEmployeeSchedule(employeeId: String, schedule: Map<String, DaySchedule>) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            repository.updateEmployeeSchedule(employeeId, schedule)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Raspored zaposlene je sačuvan.", syncError = null) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "employees/$employeeId")) }
                }
        }
    }

    // ── Materials ────────────────────────────────────────────────────────────────────────────

    fun createMaterial(material: MaterialItem) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            val salonId = _uiState.value.currentUser?.salonId ?: BuildConfig.SALON_ID
            repository.createMaterial(material.copy(salonId = salonId))
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Artikal je dodan na zalihe.", syncError = null) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "materials")) }
                }
        }
    }

    fun updateMaterialQuantity(materialId: String, newQuantity: Double) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            repository.updateMaterialQuantity(materialId, newQuantity)
                .onFailure { err ->
                    _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "materials/$materialId")) }
                }
        }
    }

    fun restockMaterial(material: MaterialItem, addQty: Double, addCostBam: Double?) {
        if (!requireActiveSession()) return
        if (addQty <= 0.0) return
        viewModelScope.launch {
            val newQty = round((material.quantity + addQty) * 100.0) / 100.0
            val fields = mutableMapOf<String, Any>(
                "quantity" to newQty,
                "lastPurchaseDate" to todayDate()
            )
            if (addCostBam != null && addCostBam > 0.0) {
                val totalCost = round(((material.purchasePriceBam ?: 0.0) + addCostBam) * 100.0) / 100.0
                fields["purchasePriceBam"] = totalCost
            }
            repository.updateMaterialFields(material.id, fields)
                .onSuccess {
                    _uiState.update {
                        it.copy(statusMessage = "Nabavka evidentirana (+$addQty ${material.unit}).", syncError = null)
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "materials/${material.id}")) }
                }
        }
    }

    fun deleteMaterial(materialId: String) {
        if (!requireActiveSession()) return
        viewModelScope.launch {
            repository.deleteMaterial(materialId)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Artikal je uklonjen sa zaliha.", syncError = null) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "materials/$materialId")) }
                }
        }
    }

    // ── Settings ─────────────────────────────────────────────────────────────────────────────

    fun toggleNotifications(enabled: Boolean) {
        val current = _uiState.value
        val salonId = current.currentUser?.salonId ?: BuildConfig.SALON_ID
        val updatedSettings = current.settings.copy(notificationsEnabled = enabled)
        _uiState.update { it.copy(settings = updatedSettings) }
        rescheduleAllLoadedAppointments()

        if (current.hasSettingsDoc && current.currentUser?.isOwner == true) {
            viewModelScope.launch {
                repository.updateSettingsFields(salonId, mapOf("notificationsEnabled" to enabled))
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(syncError = FirebaseService.mapFirestoreError(err, "settings/$salonId"))
                        }
                    }
            }
        }
    }

    fun updateReminderMinutesBefore(minutes: Int) {
        val clamped = minutes.coerceIn(5, 1440)
        val current = _uiState.value
        val salonId = current.currentUser?.salonId ?: BuildConfig.SALON_ID
        val updatedSettings = current.settings.copy(reminderMinutesBefore = clamped)
        _uiState.update { it.copy(settings = updatedSettings) }
        rescheduleAllLoadedAppointments()

        if (current.hasSettingsDoc && current.currentUser?.isOwner == true) {
            viewModelScope.launch {
                repository.updateSettingsFields(salonId, mapOf("reminderMinutesBefore" to clamped))
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(syncError = FirebaseService.mapFirestoreError(err, "settings/$salonId"))
                        }
                    }
            }
        }
    }

    fun updateWorkingHours(workingHours: Map<String, DaySchedule>) {
        val current = _uiState.value
        val salonId = current.currentUser?.salonId ?: BuildConfig.SALON_ID
        _uiState.update { it.copy(settings = current.settings.copy(workingHours = workingHours)) }
        if (current.hasSettingsDoc && current.currentUser?.isOwner == true) {
            viewModelScope.launch {
                repository.updateWorkingHours(salonId, workingHours)
                    .onSuccess {
                        _uiState.update { it.copy(statusMessage = "Radno vrijeme je sačuvano.", syncError = null) }
                    }
                    .onFailure { err ->
                        _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "settings/$salonId")) }
                    }
            }
        }
    }

    fun updateSlotInterval(minutes: Int) {
        val normalized = if (minutes == 15) 15 else 30
        val current = _uiState.value
        val salonId = current.currentUser?.salonId ?: BuildConfig.SALON_ID
        _uiState.update { it.copy(settings = current.settings.copy(slotIntervalMinutes = normalized)) }
        if (current.hasSettingsDoc && current.currentUser?.isOwner == true) {
            viewModelScope.launch {
                repository.updateSettingsFields(salonId, mapOf("slotIntervalMinutes" to normalized))
                    .onSuccess {
                        _uiState.update { it.copy(statusMessage = "Interval termina ažuriran ($normalized min).", syncError = null) }
                    }
                    .onFailure { err ->
                        _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "settings/$salonId")) }
                    }
            }
        }
    }

    fun updateLoyaltySettings(loyalty: LoyaltySettings) {
        val current = _uiState.value
        val salonId = current.currentUser?.salonId ?: BuildConfig.SALON_ID
        _uiState.update { it.copy(settings = current.settings.copy(loyaltySettings = loyalty)) }
        if (current.hasSettingsDoc && current.currentUser?.isOwner == true) {
            viewModelScope.launch {
                repository.updateLoyaltySettings(salonId, loyalty)
                    .onSuccess {
                        _uiState.update { it.copy(statusMessage = "Pravila programa lojalnosti su sačuvana.", syncError = null) }
                    }
                    .onFailure { err ->
                        _uiState.update { it.copy(syncError = FirebaseService.mapFirestoreError(err, "settings/$salonId")) }
                    }
            }
        }
    }

    fun todayDate(): String = SalonFormatters.todayIso()

    fun clearMessages() {
        _uiState.update {
            it.copy(
                syncError = null,
                statusMessage = null
            )
        }
    }
}

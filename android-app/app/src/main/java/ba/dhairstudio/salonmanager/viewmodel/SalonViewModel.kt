package ba.dhairstudio.salonmanager.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ba.dhairstudio.salonmanager.data.firebase.FirebaseService
import ba.dhairstudio.salonmanager.data.model.*
import ba.dhairstudio.salonmanager.data.repository.SalonRepository
import ba.dhairstudio.salonmanager.notifications.AppointmentReminderScheduler
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate

data class SalonUiState(
    val isLoading: Boolean = true,
    val isSignedIn: Boolean = false,
    val currentUser: StaffUser? = null,
    val appointments: List<Appointment> = emptyList(),
    val customers: List<Customer> = emptyList(),
    val services: List<ServiceItem> = emptyList(),
    val employees: List<Employee> = emptyList(),
    val materials: List<MaterialItem> = emptyList(),
    val notificationsEnabled: Boolean = true,
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

class SalonViewModel(application: Application) : AndroidViewModel(application) {
    private val firebaseService = FirebaseService()
    private val repository = SalonRepository(firebaseService)
    private val reminderScheduler = AppointmentReminderScheduler(application)

    private val _uiState = MutableStateFlow(SalonUiState())
    val uiState: StateFlow<SalonUiState> = _uiState.asStateFlow()

    init {
        observeAuthAndSync()
    }

    private fun observeAuthAndSync() {
        viewModelScope.launch {
            firebaseService.observeAuthUser().collectLatest { user ->
                if (user == null) {
                    _uiState.update { it.copy(isLoading = false, isSignedIn = false, currentUser = null) }
                } else {
                    val profile = runCatching { repository.fetchUserProfile(user.uid) }.getOrNull()
                        ?: StaffUser(
                            uid = user.uid,
                            email = user.email.orEmpty(),
                            name = user.displayName ?: "Osoblje salona",
                            role = "stylist",
                            salonId = "dhair-banjaluka"
                        )
                    _uiState.update { it.copy(isSignedIn = true, currentUser = profile, isLoading = false) }
                    bindSalonStreams(profile.salonId)
                }
            }
        }
    }

    private fun bindSalonStreams(salonId: String) {
        viewModelScope.launch {
            repository.observeAppointments(salonId).collect { list ->
                _uiState.update { it.copy(appointments = list) }
                val enabled = _uiState.value.notificationsEnabled
                list.forEach { reminderScheduler.scheduleReminder(it, enabled, 60) }
            }
        }
        viewModelScope.launch {
            repository.observeCustomers(salonId).collect { list ->
                _uiState.update { it.copy(customers = list) }
            }
        }
        viewModelScope.launch {
            repository.observeServices(salonId).collect { list ->
                _uiState.update { it.copy(services = list) }
            }
        }
        viewModelScope.launch {
            repository.observeEmployees(salonId).collect { list ->
                _uiState.update { it.copy(employees = list) }
            }
        }
        viewModelScope.launch {
            repository.observeMaterials(salonId).collect { list ->
                _uiState.update { it.copy(materials = list) }
            }
        }
    }

    fun signIn(email: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            firebaseService.signInWithEmail(email, password)
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.localizedMessage ?: "Greška pri prijavi.")
                    }
                }
        }
    }

    fun signOut() = firebaseService.signOut()

    fun hasConflict(candidate: Appointment): Boolean {
        val candStart = toMinutes(candidate.startTime)
        val candEnd = candStart + candidate.durationMinutes
        return _uiState.value.appointments.any { existing ->
            existing.id != candidate.id &&
                existing.date == candidate.date &&
                existing.employeeId == candidate.employeeId &&
                existing.statusEnum().isActive() &&
                candStart < toMinutes(existing.startTime) + existing.durationMinutes &&
                candEnd > toMinutes(existing.startTime)
        }
    }

    fun saveAppointment(appointment: Appointment) {
        if (hasConflict(appointment)) {
            _uiState.update { it.copy(errorMessage = "Odabrana frizerka već ima termin u tom periodu.") }
            return
        }
        viewModelScope.launch {
            repository.saveAppointment(appointment)
                .onSuccess {
                    reminderScheduler.scheduleReminder(
                        appointment.copy(id = it),
                        _uiState.value.notificationsEnabled,
                        60
                    )
                    _uiState.update { state -> state.copy(statusMessage = "Termin je sačuvan.") }
                }
                .onFailure { err ->
                    _uiState.update { state -> state.copy(errorMessage = err.localizedMessage) }
                }
        }
    }

    fun updateStatus(
        appointmentId: String,
        status: AppointmentStatus,
        finalPriceBam: Double? = null,
        treatmentDetails: TreatmentDetails? = null
    ) {
        viewModelScope.launch {
            repository.updateAppointmentStatus(appointmentId, status, finalPriceBam, treatmentDetails)
            if (!status.isActive()) reminderScheduler.cancelReminder(appointmentId)
        }
    }

    fun deleteAppointment(appointmentId: String) {
        viewModelScope.launch {
            repository.deleteAppointment(appointmentId)
            reminderScheduler.cancelReminder(appointmentId)
        }
    }

    fun saveCustomer(customer: Customer) {
        viewModelScope.launch { repository.saveCustomer(customer) }
    }

    fun saveService(service: ServiceItem) {
        viewModelScope.launch { repository.saveService(service) }
    }

    fun saveEmployee(employee: Employee) {
        viewModelScope.launch { repository.saveEmployee(employee) }
    }

    fun saveMaterial(material: MaterialItem) {
        viewModelScope.launch { repository.saveMaterial(material) }
    }

    fun toggleNotifications(enabled: Boolean) {
        _uiState.update { it.copy(notificationsEnabled = enabled) }
        _uiState.value.appointments.forEach {
            reminderScheduler.scheduleReminder(it, enabled, 60)
        }
    }

    fun todayDate(): String = LocalDate.now().toString()

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    private fun toMinutes(hhmm: String): Int {
        val parts = hhmm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 60 + m
    }
}

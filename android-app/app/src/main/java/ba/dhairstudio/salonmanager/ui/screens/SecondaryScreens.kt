package ba.dhairstudio.salonmanager.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ba.dhairstudio.salonmanager.data.model.*
import ba.dhairstudio.salonmanager.ui.theme.*
import ba.dhairstudio.salonmanager.viewmodel.SalonUiState

@Composable
fun CalendarScreen(
    state: SalonUiState,
    todayIso: String,
    onSelectAppointment: (Appointment) -> Unit
) {
    var selectedDate by remember { mutableStateOf(todayIso) }
    var selectedEmployeeId by remember { mutableStateOf("all") }

    val dayAppointments = remember(state.appointments, selectedDate, selectedEmployeeId) {
        state.appointments
            .filter { it.date == selectedDate }
            .filter { selectedEmployeeId == "all" || it.employeeId == selectedEmployeeId }
            .sortedBy { it.startTime }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(SalonIvory),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Kalendar termina", style = MaterialTheme.typography.headlineLarge)
            OutlinedTextField(
                value = selectedDate,
                onValueChange = { selectedDate = it },
                label = { Text("Datum (YYYY-MM-DD)") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
        }
        items(dayAppointments, key = { it.id }) { apt ->
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SalonCard),
                modifier = Modifier.fillMaxWidth().clickable { onSelectAppointment(apt) }
            ) {
                Row(
                    Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("${apt.startTime} · ${apt.customerName}", fontWeight = FontWeight.SemiBold)
                        Text("${apt.serviceName} · ${apt.employeeName}", style = MaterialTheme.typography.bodyMedium)
                    }
                    Text("${apt.priceBam.toInt()} KM", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun CustomersScreen(
    state: SalonUiState,
    onSelectCustomer: (Customer) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(state.customers, query) {
        state.customers.filter {
            query.isBlank() ||
                "${it.firstName} ${it.lastName}".contains(query, ignoreCase = true) ||
                it.phone.contains(query, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(SalonIvory),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Klijenti", style = MaterialTheme.typography.headlineLarge)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Pretraži po imenu ili telefonu") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
        }
        items(filtered, key = { it.id }) { cust ->
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SalonCard),
                modifier = Modifier.fillMaxWidth().clickable { onSelectCustomer(cust) }
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("${cust.firstName} ${cust.lastName}", fontWeight = FontWeight.SemiBold)
                    Text(cust.phone, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
fun MoreScreen(
    state: SalonUiState,
    onToggleNotifications: (Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    val totalRevenue = state.appointments.filter { it.statusEnum().isActive() }.sumOf { it.priceBam }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SalonIvory)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Više i poslovni pregled", style = MaterialTheme.typography.headlineLarge)

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = SalonCream)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Ukupni pregled prihoda", style = MaterialTheme.typography.titleMedium)
                Text("${totalRevenue.toInt()} KM", style = MaterialTheme.typography.headlineLarge)
                Text("${state.appointments.size} evidentiranih termina", style = MaterialTheme.typography.bodyMedium)
            }
        }

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = SalonCard)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Podsjetnici 1 sat prije termina", fontWeight = FontWeight.SemiBold)
                    Text("Lokalna Android obavijest za osoblje", style = MaterialTheme.typography.bodyMedium)
                }
                Switch(
                    checked = state.notificationsEnabled,
                    onCheckedChange = onToggleNotifications
                )
            }
        }

        OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Odjava (${state.currentUser?.email.orEmpty()})")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAppointmentDialog(
    state: SalonUiState,
    todayIso: String,
    onDismiss: () -> Unit,
    onSave: (Appointment) -> Unit
) {
    var customerName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(todayIso) }
    var startTime by remember { mutableStateOf("10:00") }
    val defaultService = state.services.firstOrNull()
    var serviceName by remember { mutableStateOf(defaultService?.name ?: "Šišanje") }
    var duration by remember { mutableStateOf((defaultService?.defaultDurationMinutes ?: 45).toString()) }
    var price by remember { mutableStateOf((defaultService?.defaultPriceBam?.toInt() ?: 30).toString()) }
    val defaultEmployee = state.employees.firstOrNull()
    var note by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SalonIvory) {
        Column(
            Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Novi termin", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = customerName, onValueChange = { customerName = it }, label = { Text("Ime i prezime klijenta") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Broj telefona") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Datum") }, modifier = Modifier.weight(1f))
                OutlinedTextField(value = startTime, onValueChange = { startTime = it }, label = { Text("Vrijeme (24h)") }, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = serviceName, onValueChange = { serviceName = it }, label = { Text("Usluga") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = duration, onValueChange = { duration = it }, label = { Text("Trajanje (min)") }, modifier = Modifier.weight(1f))
                OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text("Cijena (KM)") }, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Napomena") }, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    onSave(
                        Appointment(
                            customerName = customerName,
                            customerPhone = phone,
                            date = date,
                            startTime = startTime,
                            durationMinutes = duration.toIntOrNull() ?: 45,
                            serviceName = serviceName,
                            priceBam = price.toDoubleOrNull() ?: 0.0,
                            employeeId = defaultEmployee?.id ?: "emp-dragana",
                            employeeName = defaultEmployee?.name ?: "Dragana",
                            status = AppointmentStatus.POTVRDJENO.name,
                            note = note
                        )
                    )
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal)
            ) {
                Text("Sačuvaj termin")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppointmentDetailDialog(
    appointment: Appointment,
    onDismiss: () -> Unit,
    onUpdateStatus: (AppointmentStatus, Double?, TreatmentDetails?) -> Unit
) {
    var showTreatment by remember { mutableStateOf(false) }
    var dyeBrand by remember { mutableStateOf(appointment.treatmentDetails?.dyeBrand.orEmpty()) }
    var colorCode by remember { mutableStateOf(appointment.treatmentDetails?.colorCode.orEmpty()) }
    var formula by remember { mutableStateOf(appointment.treatmentDetails?.colorFormula.orEmpty()) }
    var finalPrice by remember { mutableStateOf(appointment.priceBam.toInt().toString()) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SalonIvory) {
        Column(
            Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(appointment.customerName, style = MaterialTheme.typography.titleLarge)
            Text("${appointment.date} u ${appointment.startTime} · ${appointment.serviceName}")

            OutlinedTextField(
                value = finalPrice,
                onValueChange = { finalPrice = it },
                label = { Text("Konačna cijena (KM)") },
                modifier = Modifier.fillMaxWidth()
            )

            TextButton(onClick = { showTreatment = !showTreatment }) {
                Text(if (showTreatment) "Sakrij detalje tretmana" else "Detalji tretmana (formula boje)")
            }

            AnimatedVisibility(visible = showTreatment) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = dyeBrand, onValueChange = { dyeBrand = it }, label = { Text("Brend boje") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = colorCode, onValueChange = { colorCode = it }, label = { Text("Šifra boje") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = formula, onValueChange = { formula = it }, label = { Text("Formula i omjer") }, modifier = Modifier.fillMaxWidth())
                }
            }

            Button(
                onClick = {
                    onUpdateStatus(
                        AppointmentStatus.ZAVRSENO,
                        finalPrice.toDoubleOrNull(),
                        TreatmentDetails(dyeBrand = dyeBrand, colorCode = colorCode, colorFormula = formula)
                    )
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal)
            ) {
                Text("Završi termin i sačuvaj")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

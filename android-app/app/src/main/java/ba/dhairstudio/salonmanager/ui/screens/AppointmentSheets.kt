package ba.dhairstudio.salonmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ba.dhairstudio.salonmanager.data.model.*
import ba.dhairstudio.salonmanager.data.repository.CheckoutRequest
import ba.dhairstudio.salonmanager.ui.theme.*
import ba.dhairstudio.salonmanager.utils.MessageTemplateType
import ba.dhairstudio.salonmanager.utils.SalonFormatters
import ba.dhairstudio.salonmanager.utils.SalonMessaging
import ba.dhairstudio.salonmanager.viewmodel.SalonUiState
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditAppointmentSheet(
    state: SalonUiState,
    editingAppointment: Appointment? = null,
    prefillDateIso: String,
    prefillStartTime: String = "10:00",
    prefillEmployeeId: String? = null,
    prefillCustomerId: String? = null,
    onDismiss: () -> Unit,
    onCreateAppointment: (
        draft: Appointment,
        firstNameIfNew: String,
        lastNameIfNew: String,
        onDone: (Appointment, Boolean) -> Unit
    ) -> Unit,
    onUpdatePartial: (String, Map<String, Any>) -> Unit
) {
    val activeEmployees = remember(state.employees) { state.employees.filter { it.active } }
    val activeServices = remember(state.services) { state.services.filter { it.active } }

    var clientMode by remember(editingAppointment?.id, prefillCustomerId) {
        mutableStateOf(
            if (editingAppointment != null || !prefillCustomerId.isNullOrBlank() || state.customers.isNotEmpty()) {
                "existing"
            } else {
                "new"
            }
        )
    }
    var customerSearch by remember { mutableStateOf("") }
    var selectedCustomerId by remember(editingAppointment?.id, prefillCustomerId) {
        mutableStateOf(editingAppointment?.customerId ?: prefillCustomerId.orEmpty())
    }
    var newFirstName by remember { mutableStateOf("") }
    var newLastName by remember { mutableStateOf("") }
    var newPhone by remember { mutableStateOf("") }

    var selectedServices by remember(editingAppointment?.id) {
        mutableStateOf(
            when {
                editingAppointment != null && editingAppointment.services.isNotEmpty() -> editingAppointment.services
                editingAppointment != null && editingAppointment.serviceName.isNotBlank() -> listOf(
                    AppointmentServiceItem(
                        serviceId = editingAppointment.serviceId.ifBlank { "custom-service" },
                        serviceName = editingAppointment.serviceName,
                        durationMinutes = editingAppointment.durationMinutes,
                        priceBam = editingAppointment.priceBam
                    )
                )
                activeServices.isNotEmpty() -> listOf(
                    AppointmentServiceItem(
                        serviceId = activeServices.first().id,
                        serviceName = activeServices.first().name,
                        durationMinutes = activeServices.first().defaultDurationMinutes,
                        priceBam = activeServices.first().defaultPriceBam
                    )
                )
                else -> emptyList()
            }
        )
    }

    var employeeId by remember(editingAppointment?.id, prefillEmployeeId) {
        mutableStateOf(
            editingAppointment?.employeeId
                ?: prefillEmployeeId
                ?: activeEmployees.firstOrNull()?.id.orEmpty()
        )
    }
    var dateIso by remember(editingAppointment?.id, prefillDateIso) {
        mutableStateOf(editingAppointment?.date ?: prefillDateIso)
    }
    var startTime by remember(editingAppointment?.id, prefillStartTime) {
        mutableStateOf(editingAppointment?.startTime ?: prefillStartTime)
    }
    var customDurationText by remember(editingAppointment?.id) {
        mutableStateOf(
            (editingAppointment?.durationMinutes ?: selectedServices.sumOf { it.durationMinutes }.coerceAtLeast(30)).toString()
        )
    }
    var customPriceText by remember(editingAppointment?.id) {
        mutableStateOf(
            (editingAppointment?.priceBam ?: selectedServices.sumOf { it.priceBam }).toString()
        )
    }
    var status by remember(editingAppointment?.id) {
        mutableStateOf(editingAppointment?.statusEnum() ?: AppointmentStatus.POTVRDJENO)
    }
    var note by remember(editingAppointment?.id) {
        mutableStateOf(editingAppointment?.note.orEmpty())
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val selectedEmp = remember(employeeId, state.employees) {
        state.employees.firstOrNull { it.id == employeeId } ?: activeEmployees.firstOrNull()
    }
    val durationMinutes = customDurationText.toIntOrNull()?.coerceIn(15, 600) ?: 45
    val priceBam = parseDecimalInput(customPriceText, 0.0).coerceIn(0.0, 10000.0)

    val daySlots = remember(state.appointments, dateIso, selectedEmp, durationMinutes, state.settings, editingAppointment?.id) {
        SalonFormatters.getDaySlotStatuses(
            appointments = state.appointments,
            date = dateIso,
            employee = selectedEmp,
            durationMinutes = durationMinutes,
            settings = state.settings,
            ignoreAppointmentId = editingAppointment?.id
        )
    }

    val conflictApt = remember(state.appointments, dateIso, startTime, durationMinutes, employeeId, editingAppointment?.id) {
        SalonFormatters.hasAppointmentConflict(
            appointments = state.appointments,
            ignoreId = editingAppointment?.id,
            date = dateIso,
            startTime = startTime,
            durationMinutes = durationMinutes,
            employeeId = employeeId
        )
    }

    val duplicatePhoneCustomer = remember(newPhone, state.customers) {
        val norm = SalonFormatters.normalizePhoneDigits(newPhone)
        if (norm.length < 6) null
        else state.customers.firstOrNull { SalonFormatters.normalizePhoneDigits(it.phone) == norm }
    }

    fun syncTotalsFromServices(list: List<AppointmentServiceItem>) {
        selectedServices = list
        if (list.isNotEmpty()) {
            customDurationText = list.sumOf { it.durationMinutes }.coerceIn(15, 600).toString()
            customPriceText = list.sumOf { it.priceBam }.toString()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SalonIvory
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editingAppointment == null) "Novi termin" else "Uređivanje termina",
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Zatvori") }
            }

            if (editingAppointment == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SalonChip(
                        label = "Postojeća klijentica",
                        selected = clientMode == "existing",
                        onClick = { clientMode = "existing" }
                    )
                    SalonChip(
                        label = "Nova klijentica",
                        selected = clientMode == "new",
                        onClick = { clientMode = "new" }
                    )
                }

                if (clientMode == "existing") {
                    OutlinedTextField(
                        value = customerSearch,
                        onValueChange = { customerSearch = it },
                        label = { Text("Pretraži klijenticu po imenu ili broju") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val matches = remember(state.customers, customerSearch) {
                        val q = customerSearch.trim().lowercase()
                        state.customers
                            .filter {
                                q.isBlank() || it.fullName.lowercase().contains(q) || it.phone.lowercase().contains(q)
                            }
                            .take(8)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        matches.forEach { cust ->
                            SalonChip(
                                label = "${cust.fullName} (${cust.phone})",
                                selected = selectedCustomerId == cust.id,
                                onClick = { selectedCustomerId = cust.id }
                            )
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newFirstName,
                            onValueChange = { newFirstName = it },
                            label = { Text("Ime *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = newLastName,
                            onValueChange = { newLastName = it },
                            label = { Text("Prezime") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = newPhone,
                        onValueChange = { newPhone = it },
                        label = { Text("Broj telefona *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    duplicatePhoneCustomer?.let { dup ->
                        Surface(
                            color = SalonAmberSoft,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    clientMode = "existing"
                                    selectedCustomerId = dup.id
                                }
                        ) {
                            Text(
                                text = "Pronađena postojeća klijentica (${dup.fullName}). Dodirnite za odabir postojećeg kartona.",
                                color = SalonAmberText,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Usluge", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeServices.forEach { srv ->
                        val isAdded = selectedServices.any { it.serviceId == srv.id }
                        SalonChip(
                            label = "${srv.name} (${SalonFormatters.formatBam(srv.defaultPriceBam)})",
                            selected = isAdded,
                            onClick = {
                                val next = if (isAdded) {
                                    selectedServices.filterNot { it.serviceId == srv.id }
                                } else {
                                    selectedServices + AppointmentServiceItem(
                                        serviceId = srv.id,
                                        serviceName = srv.name,
                                        durationMinutes = srv.defaultDurationMinutes,
                                        priceBam = srv.defaultPriceBam
                                    )
                                }
                                syncTotalsFromServices(next)
                            }
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = customDurationText,
                    onValueChange = { customDurationText = it },
                    label = { Text("Trajanje (min)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = customPriceText,
                    onValueChange = { customPriceText = it },
                    label = { Text("Cijena (KM)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            if (activeEmployees.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Frizerka", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        activeEmployees.forEach { emp ->
                            SalonChip(
                                label = emp.name,
                                selected = employeeId == emp.id,
                                onClick = { employeeId = emp.id }
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = { dateIso = SalonFormatters.addDaysIso(dateIso, -1) },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("-1 dan") }
                OutlinedTextField(
                    value = dateIso,
                    onValueChange = { dateIso = it },
                    label = { Text("Datum (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { dateIso = SalonFormatters.addDaysIso(dateIso, 1) },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("+1 dan") }
            }

            OutlinedTextField(
                value = startTime,
                onValueChange = { startTime = it },
                label = { Text("Vrijeme početka (HH:mm)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (daySlots.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    daySlots.forEach { slot ->
                        val bg = when {
                            startTime == slot.time -> SalonCharcoal
                            slot.isBreak -> SalonCream
                            slot.conflict != null -> SalonRedSoft
                            else -> SalonGreenSoft
                        }
                        val fg = when {
                            startTime == slot.time -> Color.White
                            slot.isBreak -> SalonTaupe
                            slot.conflict != null -> SalonRedText
                            else -> SalonGreen
                        }
                        Surface(
                            color = bg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.clickable(enabled = !slot.isBreak && slot.conflict == null) {
                                startTime = slot.time
                            }
                        ) {
                            Text(
                                text = slot.time,
                                color = fg,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            conflictApt?.let { c ->
                Surface(color = SalonRedSoft, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Konflikt rasporeda: ${selectedEmp?.name ?: "Frizerka"} već ima termin za ${c.customerName} u ${c.startTime}.",
                        color = SalonRedText,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(AppointmentStatus.ZAKAZANO, AppointmentStatus.POTVRDJENO).forEach { st ->
                    SalonChip(
                        label = st.label,
                        selected = status == st,
                        onClick = { status = st }
                    )
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Napomena uz termin") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            errorMsg?.let {
                Text(it, color = SalonRedText, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    if (conflictApt != null) {
                        errorMsg = "Odabrani termin se preklapa sa postojećim terminom."
                    } else {
                        val empName = selectedEmp?.name ?: "Dragana"
                        val empIdFinal = selectedEmp?.id ?: "emp-dragana"
                        val srvList = if (selectedServices.isNotEmpty()) {
                            selectedServices
                        } else {
                            listOf(
                                AppointmentServiceItem(
                                    serviceId = "custom-service",
                                    serviceName = "Frizerska usluga",
                                    durationMinutes = durationMinutes,
                                    priceBam = priceBam
                                )
                            )
                        }
                        val srvTitle = srvList.joinToString(" + ") { it.serviceName }

                        if (editingAppointment == null) {
                            var custId = ""
                            var custName = ""
                            var custPhone = ""
                            var validationError: String? = null
                            if (clientMode == "existing") {
                                val chosen = state.customers.firstOrNull { it.id == selectedCustomerId }
                                if (chosen == null) {
                                    validationError = "Odaberite postojeću klijenticu ili prebacite na 'Nova klijentica'."
                                } else {
                                    custId = chosen.id
                                    custName = chosen.fullName
                                    custPhone = chosen.phone
                                }
                            } else {
                                if (newFirstName.isBlank() || newPhone.isBlank()) {
                                    validationError = "Unesite ime i broj telefona nove klijentice."
                                } else {
                                    custName = "$newFirstName $newLastName".trim()
                                    custPhone = newPhone.trim()
                                }
                            }

                            if (validationError != null) {
                                errorMsg = validationError
                            } else {
                                val draft = Appointment(
                                    customerId = custId,
                                    customerName = custName,
                                    customerPhone = custPhone,
                                    date = dateIso.trim(),
                                    startTime = startTime.trim(),
                                    durationMinutes = durationMinutes,
                                    serviceId = srvList.first().serviceId,
                                    serviceName = srvTitle,
                                    services = srvList,
                                    priceBam = priceBam,
                                    discountBam = 0.0,
                                    finalAmountBam = priceBam,
                                    employeeId = empIdFinal,
                                    employeeName = empName,
                                    status = status.wireValue,
                                    note = note.trim()
                                )
                                onCreateAppointment(draft, newFirstName.trim(), newLastName.trim()) { _, _ ->
                                    onDismiss()
                                }
                            }
                        } else {
                            val changed = mutableMapOf<String, Any>()
                            if (dateIso.trim() != editingAppointment.date) changed["date"] = dateIso.trim()
                            if (startTime.trim() != editingAppointment.startTime) changed["startTime"] = startTime.trim()
                            if (durationMinutes != editingAppointment.durationMinutes) changed["durationMinutes"] = durationMinutes
                            if (priceBam != editingAppointment.priceBam) {
                                changed["priceBam"] = priceBam
                                changed["finalAmountBam"] = (priceBam - editingAppointment.discountBam).coerceAtLeast(0.0)
                            }
                            if (empIdFinal != editingAppointment.employeeId) {
                                changed["employeeId"] = empIdFinal
                                changed["employeeName"] = empName
                            }
                            if (srvTitle != editingAppointment.serviceName) {
                                changed["serviceId"] = srvList.first().serviceId
                                changed["serviceName"] = srvTitle
                                changed["services"] = srvList.map { s ->
                                    mapOf(
                                        "serviceId" to s.serviceId,
                                        "serviceName" to s.serviceName,
                                        "durationMinutes" to s.durationMinutes,
                                        "priceBam" to s.priceBam
                                    )
                                }
                            }
                            if (status.wireValue != editingAppointment.status) changed["status"] = status.wireValue
                            if (note.trim() != editingAppointment.note) changed["note"] = note.trim()

                            if (changed.isNotEmpty()) {
                                onUpdatePartial(editingAppointment.id, changed)
                            }
                            onDismiss()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text(if (editingAppointment == null) "Sačuvaj termin" else "Sačuvaj izmjene")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppointmentDetailSheet(
    appointment: Appointment,
    state: SalonUiState,
    onDismiss: () -> Unit,
    onStartTreatment: (Appointment) -> Unit,
    onOpenCheckout: (Appointment) -> Unit,
    onOpenCustomerProfile: (String) -> Unit,
    onOpenReminderMessage: (Appointment, MessageTemplateType) -> Unit,
    onOpenEdit: (Appointment) -> Unit,
    onCopyAppointment: (Appointment) -> Unit,
    onRepeatFourWeeks: (Appointment) -> Unit,
    onUpdateStatus: (String, AppointmentStatus, Double?, TreatmentFormula?) -> Unit,
    onUpdatePartial: (String, Map<String, Any>) -> Unit,
    onRecordFollowUpPayment: (Appointment, Double, PaymentMethod, String) -> Unit,
    onDeleteAppointment: (String) -> Unit
) {
    val context = LocalContext.current
    val st = appointment.statusEnum()
    val isCanceledOrNoShow = st == AppointmentStatus.OTKAZANO || st == AppointmentStatus.NIJE_DOSAO
    val debtBam = appointment.effectiveDebtAmountBam()

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(st, appointment.actualStartTimestamp) {
        if (st == AppointmentStatus.U_TOKU) {
            while (true) {
                delay(15_000L)
                nowMillis = System.currentTimeMillis()
            }
        }
    }

    var formulas by remember(appointment.id) {
        mutableStateOf(
            appointment.effectiveFormulas().ifEmpty {
                listOf(TreatmentFormula(treatmentType = "Bojenje / njega"))
            }
        )
    }
    var showFormulasEditor by remember(appointment.id) { mutableStateOf(false) }
    var followUpAmountText by remember(appointment.id, debtBam) {
        mutableStateOf(if (debtBam > 0.0) debtBam.toString() else "")
    }
    var followUpMethod by remember { mutableStateOf(PaymentMethod.GOTOVINA) }
    var followUpNote by remember { mutableStateOf("") }
    var showCancelDialog by remember { mutableStateOf(false) }
    var cancelReason by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val previousCustomerFormulas = remember(state.appointments, appointment.customerId, appointment.id) {
        state.appointments
            .filter { it.customerId == appointment.customerId && it.id != appointment.id }
            .sortedWith(compareByDescending<Appointment> { it.date }.thenByDescending { it.startTime })
            .firstOrNull { it.effectiveFormulas().isNotEmpty() }
            ?.effectiveFormulas()
            .orEmpty()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SalonIvory
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(appointment.customerName.ifBlank { "Klijentica" }, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "${SalonFormatters.formatDateDMY(appointment.date)} u ${appointment.startTime} · ${appointment.employeeName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SalonTaupe
                    )
                }
                StatusBadge(st)
            }

            if (st == AppointmentStatus.U_TOKU && appointment.actualStartTimestamp != null) {
                val mins = ((nowMillis - appointment.actualStartTimestamp) / 60_000L).coerceAtLeast(0L)
                Surface(color = SalonAmberSoft, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Tretman u toku · $mins min (od ${appointment.actualStartTime ?: appointment.startTime})",
                        style = MaterialTheme.typography.labelLarge,
                        color = SalonAmberText,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SalonCard),
                border = BorderStroke(1.dp, SalonBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Usluge: ${appointment.effectiveServicesLabel()}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Trajanje: ${SalonFormatters.formatDuration(appointment.durationMinutes)} · Iznos: ${SalonFormatters.formatBam(appointment.effectiveFinalAmountBam())}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SalonTaupe
                    )
                    if (appointment.note.isNotBlank()) {
                        Text("Napomena: ${appointment.note}", style = MaterialTheme.typography.bodySmall, color = SalonCharcoal)
                    }
                    appointment.cancellationReason?.takeIf { it.isNotBlank() }?.let {
                        Text("Razlog otkazivanja: $it", style = MaterialTheme.typography.bodySmall, color = SalonRedText)
                    }
                    if (st == AppointmentStatus.ZAVRSENO) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            PaymentBadge(appointment.effectivePaymentStatus(), debtBam)
                            Text(
                                text = "Plaćeno: ${SalonFormatters.formatBam(appointment.effectivePaidAmountBam())}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            if (!isCanceledOrNoShow && st != AppointmentStatus.ZAVRSENO) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (st != AppointmentStatus.U_TOKU) {
                        Button(
                            onClick = { onStartTreatment(appointment) },
                            colors = ButtonDefaults.buttonColors(containerColor = SalonBlush),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Započni tretman")
                        }
                    }
                    Button(
                        onClick = { onOpenCheckout(appointment) },
                        colors = ButtonDefaults.buttonColors(containerColor = SalonGold),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Završi i naplati")
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = { onOpenCustomerProfile(appointment.customerId) }) {
                    Text("Karton klijentice")
                }
                OutlinedButton(onClick = { SalonMessaging.launchPhoneDialer(context, appointment.customerPhone) }) {
                    Text("Pozovi")
                }
                OutlinedButton(onClick = { onOpenReminderMessage(appointment, MessageTemplateType.PODSJETNIK) }) {
                    Text("Pošalji poruku")
                }
                if (!isCanceledOrNoShow) {
                    OutlinedButton(onClick = { onOpenEdit(appointment) }) {
                        Text("Izmijeni")
                    }
                }
                OutlinedButton(onClick = { onCopyAppointment(appointment) }) {
                    Text("Kopiraj")
                }
                OutlinedButton(onClick = { onRepeatFourWeeks(appointment) }) {
                    Text("Ponovi +4 sed.")
                }
            }

            if (!isCanceledOrNoShow) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Promjena statusa i kašnjenje", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            AppointmentStatus.ZAKAZANO,
                            AppointmentStatus.POTVRDJENO,
                            AppointmentStatus.OTKAZANO,
                            AppointmentStatus.NIJE_DOSAO
                        ).forEach { target ->
                            SalonChip(
                                label = target.label,
                                selected = st == target,
                                onClick = {
                                    if (target == AppointmentStatus.OTKAZANO) {
                                        showCancelDialog = true
                                    } else {
                                        onUpdateStatus(appointment.id, target, null, null)
                                    }
                                }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0, 10, 15, 20, 30).forEach { delayMin ->
                            SalonChip(
                                label = if (delayMin == 0) "Bez kašnjenja" else "Kasni +$delayMin min",
                                selected = (appointment.delayMinutes ?: 0) == delayMin,
                                onClick = {
                                    onUpdatePartial(appointment.id, mapOf("delayMinutes" to delayMin))
                                }
                            )
                        }
                    }
                }
            }

            if (st == AppointmentStatus.ZAVRSENO && debtBam > 0.0) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonAmberSoft),
                    border = BorderStroke(1.dp, SalonGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Preostali dug: ${SalonFormatters.formatBam(debtBam)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = SalonAmberText
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = followUpAmountText,
                                onValueChange = { followUpAmountText = it },
                                label = { Text("Uplata (KM)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = followUpNote,
                                onValueChange = { followUpNote = it },
                                label = { Text("Napomena") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PaymentMethod.entries.forEach { m ->
                                SalonChip(
                                    label = m.label,
                                    selected = followUpMethod == m,
                                    onClick = { followUpMethod = m }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                val amt = parseDecimalInput(followUpAmountText, 0.0)
                                if (amt > 0.0) {
                                    onRecordFollowUpPayment(appointment, amt, followUpMethod, followUpNote)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Evidentiraj naknadnu uplatu")
                        }
                    }
                }
            }

            // Formula editor section
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SalonCard),
                border = BorderStroke(1.dp, SalonBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Formule boja i hemijski tretmani (${formulas.count { it.hasContent() }})", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { showFormulasEditor = !showFormulasEditor }) {
                            Text(if (showFormulasEditor) "Sakrij" else "Uredi")
                        }
                    }
                    if (!showFormulasEditor) {
                        val filled = formulas.filter { it.hasContent() }
                        if (filled.isEmpty()) {
                            Text("Još nema sačuvane formule za ovaj termin.", style = MaterialTheme.typography.bodySmall, color = SalonTaupe)
                        } else {
                            filled.forEachIndexed { idx, f ->
                                Text(
                                    text = "${idx + 1}. ${f.dyeBrand} ${f.colorCode} — ${f.colorFormula} (Hidrogen: ${f.developerStrength}, ${f.processingTimeMinutes} min)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SalonCharcoal
                                )
                            }
                        }
                    } else {
                        if (previousCustomerFormulas.isNotEmpty() && !isCanceledOrNoShow) {
                            OutlinedButton(
                                onClick = { formulas = previousCustomerFormulas.take(6) },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Ponovi prethodni tretman ove klijentice")
                            }
                        }
                        formulas.forEachIndexed { idx, item ->
                            Surface(color = SalonCream, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Formula ${idx + 1}", style = MaterialTheme.typography.labelLarge)
                                        if (formulas.size > 1) {
                                            TextButton(onClick = {
                                                formulas = formulas.filterIndexed { i, _ -> i != idx }
                                            }) { Text("Ukloni", color = SalonRedText) }
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedTextField(
                                            value = item.dyeBrand,
                                            onValueChange = { v ->
                                                formulas = formulas.mapIndexed { i, f -> if (i == idx) f.copy(dyeBrand = v) else f }
                                            },
                                            label = { Text("Brend") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = item.colorCode,
                                            onValueChange = { v ->
                                                formulas = formulas.mapIndexed { i, f -> if (i == idx) f.copy(colorCode = v) else f }
                                            },
                                            label = { Text("Nijansa") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    OutlinedTextField(
                                        value = item.colorFormula,
                                        onValueChange = { v ->
                                            formulas = formulas.mapIndexed { i, f -> if (i == idx) f.copy(colorFormula = v) else f }
                                        },
                                        label = { Text("Tačna formula i gramaža") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedTextField(
                                            value = item.developerStrength,
                                            onValueChange = { v ->
                                                formulas = formulas.mapIndexed { i, f -> if (i == idx) f.copy(developerStrength = v) else f }
                                            },
                                            label = { Text("Hidrogen (%)") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = item.processingTimeMinutes,
                                            onValueChange = { v ->
                                                formulas = formulas.mapIndexed { i, f -> if (i == idx) f.copy(processingTimeMinutes = v) else f }
                                            },
                                            label = { Text("Vrijeme (min)") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    OutlinedTextField(
                                        value = item.additionalNotes,
                                        onValueChange = { v ->
                                            formulas = formulas.mapIndexed { i, f -> if (i == idx) f.copy(additionalNotes = v) else f }
                                        },
                                        label = { Text("Napomena formule") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (formulas.size < 6) {
                                OutlinedButton(
                                    onClick = { formulas = formulas + TreatmentFormula() },
                                    modifier = Modifier.weight(1f)
                                ) { Text("+ Formula") }
                            }
                            if (!isCanceledOrNoShow) {
                                Button(
                                    onClick = {
                                        val clean = formulas.filter { it.hasContent() }.take(6)
                                        if (clean.isNotEmpty()) {
                                            val serialized = clean.map { f ->
                                                mapOf(
                                                    "treatmentType" to f.treatmentType,
                                                    "dyeBrand" to f.dyeBrand,
                                                    "productLine" to f.productLine,
                                                    "colorCode" to f.colorCode,
                                                    "colorFormula" to f.colorFormula,
                                                    "mixingRatio" to f.mixingRatio,
                                                    "developerStrength" to f.developerStrength,
                                                    "dyeAmountGrams" to f.dyeAmountGrams,
                                                    "developerAmountGrams" to f.developerAmountGrams,
                                                    "otherProducts" to f.otherProducts,
                                                    "usedMaterials" to f.usedMaterials,
                                                    "processingTimeMinutes" to f.processingTimeMinutes,
                                                    "additionalNotes" to f.additionalNotes
                                                )
                                            }
                                            onUpdatePartial(
                                                appointment.id,
                                                mapOf(
                                                    "treatmentFormulas" to serialized,
                                                    "treatmentDetails" to serialized.first()
                                                )
                                            )
                                            showFormulasEditor = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Sačuvaj formule") }
                            }
                        }
                    }
                }
            }

            if (state.isOwner) {
                TextButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = SalonRedText, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Obriši termin", color = SalonRedText)
                }
            }
        }
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("Otkazivanje termina") },
            text = {
                OutlinedTextField(
                    value = cancelReason,
                    onValueChange = { cancelReason = it },
                    label = { Text("Razlog otkazivanja (opcionalno)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val patch = mutableMapOf<String, Any>("status" to AppointmentStatus.OTKAZANO.wireValue)
                        if (cancelReason.isNotBlank()) patch["cancellationReason"] = cancelReason.trim()
                        onUpdatePartial(appointment.id, patch)
                        showCancelDialog = false
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SalonRedText)
                ) { Text("Potvrdi otkazivanje") }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) { Text("Nazad") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Obrisati termin?") },
            text = { Text("Trajno uklanjate termin za ${appointment.customerName} (${SalonFormatters.formatDateDMY(appointment.date)}).") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAppointment(appointment.id)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SalonRedText)
                ) { Text("Obriši") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Otkaži") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckoutSheet(
    appointment: Appointment,
    state: SalonUiState,
    onDismiss: () -> Unit,
    onCompleteCheckout: (CheckoutRequest, (Double, String?) -> Unit) -> Unit,
    onBookNextVisit: (Customer?, String) -> Unit
) {
    val activeServices = remember(state.services) { state.services.filter { it.active } }
    val customer = remember(state.customers, appointment.customerId) {
        state.customers.firstOrNull { it.id == appointment.customerId }
    }

    var selectedServices by remember(appointment.id) {
        mutableStateOf(
            if (appointment.services.isNotEmpty()) appointment.services
            else listOf(
                AppointmentServiceItem(
                    serviceId = appointment.serviceId.ifBlank { "custom-service" },
                    serviceName = appointment.serviceName.ifBlank { "Usluga salona" },
                    durationMinutes = appointment.durationMinutes,
                    priceBam = appointment.priceBam
                )
            )
        )
    }
    var discountText by remember(appointment.id) {
        mutableStateOf(if (appointment.discountBam > 0.0) appointment.discountBam.toString() else "0")
    }
    var paymentStatus by remember { mutableStateOf(PaymentStatus.PLACENO) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.GOTOVINA) }

    val subtotal = selectedServices.sumOf { it.priceBam }
    val discount = parseDecimalInput(discountText, 0.0).coerceIn(0.0, subtotal)
    val finalAmount = (subtotal - discount).coerceAtLeast(0.0)
    val remainingNeeded = (finalAmount - (appointment.paidAmountBam ?: 0.0)).coerceAtLeast(0.0)

    var paidNowText by remember(finalAmount) { mutableStateOf(remainingNeeded.toString()) }
    var paymentNote by remember { mutableStateOf("Naplata tretmana") }

    val defaultNextDays = remember(selectedServices, state.services) {
        selectedServices.mapNotNull { s ->
            state.services.firstOrNull { it.id == s.serviceId }?.recommendedIntervalDays?.takeIf { it > 0 }
        }.maxOrNull() ?: 30
    }
    var nextVisitDate by remember(appointment.id, defaultNextDays) {
        mutableStateOf(
            appointment.nextVisitSuggestedDate?.takeIf { it.isNotBlank() }
                ?: SalonFormatters.addDaysIso(SalonFormatters.todayIso(), defaultNextDays.toLong())
        )
    }

    var selectedMaterialUsages by remember { mutableStateOf<List<MaterialUsageEntry>>(emptyList()) }
    var confirmMaterialDeduction by remember { mutableStateOf(false) }

    var finishedSummary by remember { mutableStateOf<Pair<Double, String?>?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SalonIvory
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val summary = finishedSummary
            if (summary != null) {
                val (pts, nextIso) = summary
                Text("Naplata uspješno završena", style = MaterialTheme.typography.titleLarge, color = SalonGreen)
                Text(
                    text = if (pts > 0.0) "Dodijeljeno ${pts.toInt()} bodova lojalnosti klijentici ${appointment.customerName}."
                    else "Račun za ${appointment.customerName} je evidentiran.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!nextIso.isNullOrBlank()) {
                    Button(
                        onClick = {
                            onDismiss()
                            onBookNextVisit(customer, nextIso)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SalonBlush),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Zakaži narednu posjetu (${SalonFormatters.formatDateDMY(nextIso)})")
                    }
                }
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("Zatvori")
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Završetak tretmana i naplata", style = MaterialTheme.typography.titleLarge)
                        Text("${appointment.customerName} · ${appointment.employeeName}", style = MaterialTheme.typography.bodySmall, color = SalonTaupe)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Zatvori") }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Dodaj / ukloni usluge", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        activeServices.forEach { srv ->
                            val added = selectedServices.any { it.serviceId == srv.id }
                            SalonChip(
                                label = "${srv.name} (${SalonFormatters.formatBam(srv.defaultPriceBam)})",
                                selected = added,
                                onClick = {
                                    selectedServices = if (added && selectedServices.size > 1) {
                                        selectedServices.filterNot { it.serviceId == srv.id }
                                    } else if (!added) {
                                        selectedServices + AppointmentServiceItem(
                                            serviceId = srv.id,
                                            serviceName = srv.name,
                                            durationMinutes = srv.defaultDurationMinutes,
                                            priceBam = srv.defaultPriceBam
                                        )
                                    } else selectedServices
                                }
                            )
                        }
                    }
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonCard),
                    border = BorderStroke(1.dp, SalonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        selectedServices.forEachIndexed { idx, s ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(s.serviceName, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                OutlinedTextField(
                                    value = s.priceBam.toString(),
                                    onValueChange = { v ->
                                        val newPrice = parseDecimalInput(v, s.priceBam).coerceAtLeast(0.0)
                                        selectedServices = selectedServices.mapIndexed { i, item ->
                                            if (i == idx) item.copy(priceBam = newPrice) else item
                                        }
                                    },
                                    label = { Text("KM") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.width(100.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = SalonBorder)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = discountText,
                                onValueChange = { discountText = it },
                                label = { Text("Popust (KM)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text("Za naplatu", style = MaterialTheme.typography.labelSmall, color = SalonTaupe)
                                Text(
                                    text = SalonFormatters.formatBam(finalAmount),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = SalonCharcoal,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Status i način plaćanja", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaymentStatus.entries.forEach { ps ->
                            SalonChip(
                                label = ps.label,
                                selected = paymentStatus == ps,
                                onClick = {
                                    paymentStatus = ps
                                    paidNowText = when (ps) {
                                        PaymentStatus.PLACENO -> remainingNeeded.toString()
                                        PaymentStatus.DJELIMICNO -> (remainingNeeded / 2.0).toInt().toString()
                                        PaymentStatus.NIJE_PLACENO -> "0"
                                    }
                                }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaymentMethod.entries.forEach { pm ->
                            SalonChip(
                                label = pm.label,
                                selected = paymentMethod == pm,
                                onClick = { paymentMethod = pm }
                            )
                        }
                    }
                    if (paymentStatus != PaymentStatus.NIJE_PLACENO) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = paidNowText,
                                onValueChange = { paidNowText = it },
                                label = { Text("Uplaćeno sada (KM)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = paymentNote,
                                onValueChange = { paymentNote = it },
                                label = { Text("Opis uplate") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (state.materials.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SalonCard),
                        border = BorderStroke(1.dp, SalonBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Utrošak materijala (opcionalno)", style = MaterialTheme.typography.titleSmall)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                state.materials.forEach { mat ->
                                    val already = selectedMaterialUsages.any { it.materialId == mat.id }
                                    SalonChip(
                                        label = "${mat.name} (${mat.quantity} ${mat.unit})",
                                        selected = already,
                                        onClick = {
                                            selectedMaterialUsages = if (already) {
                                                selectedMaterialUsages.filterNot { it.materialId == mat.id }
                                            } else {
                                                selectedMaterialUsages + MaterialUsageEntry(
                                                    materialId = mat.id,
                                                    materialName = mat.name,
                                                    quantityUsed = 1.0,
                                                    unit = mat.unit
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                            selectedMaterialUsages.forEachIndexed { idx, entry ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${entry.materialName} (${entry.unit})", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                    OutlinedTextField(
                                        value = entry.quantityUsed.toString(),
                                        onValueChange = { v ->
                                            val q = parseDecimalInput(v, entry.quantityUsed).coerceAtLeast(0.0)
                                            selectedMaterialUsages = selectedMaterialUsages.mapIndexed { i, m ->
                                                if (i == idx) m.copy(quantityUsed = q) else m
                                            }
                                        },
                                        label = { Text("Utrošeno") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.width(110.dp)
                                    )
                                }
                            }
                            if (selectedMaterialUsages.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { confirmMaterialDeduction = !confirmMaterialDeduction }
                                ) {
                                    Checkbox(
                                        checked = confirmMaterialDeduction,
                                        onCheckedChange = { confirmMaterialDeduction = it }
                                    )
                                    Text(
                                        "Potvrđujem skidanje utrošenih količina sa zaliha salona.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = nextVisitDate,
                    onValueChange = { nextVisitDate = it },
                    label = { Text("Preporučeni datum naredne posjete (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        val paidNow = if (paymentStatus == PaymentStatus.NIJE_PLACENO) 0.0
                        else parseDecimalInput(paidNowText, remainingNeeded)

                        onCompleteCheckout(
                            CheckoutRequest(
                                appointment = appointment,
                                services = selectedServices,
                                discountBam = discount,
                                paidNowBam = paidNow,
                                paymentMethod = paymentMethod,
                                paymentStatus = paymentStatus,
                                paymentNote = paymentNote,
                                treatmentFormulas = appointment.effectiveFormulas(),
                                materialUsages = selectedMaterialUsages,
                                confirmMaterialDeduction = confirmMaterialDeduction,
                                nextVisitSuggestedDate = nextVisitDate.trim().takeIf { it.length == 10 },
                                loyaltySettings = state.settings.loyaltySettings,
                                customer = customer,
                                allMaterials = state.materials
                            )
                        ) { earnedPts, nextIso ->
                            finishedSummary = earnedPts to nextIso
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text("Završi tretman i potvrdi naplatu", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

package ba.dhairstudio.salonmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ba.dhairstudio.salonmanager.data.model.*
import ba.dhairstudio.salonmanager.ui.theme.*
import ba.dhairstudio.salonmanager.utils.MessageTemplateType
import ba.dhairstudio.salonmanager.utils.SalonFormatters
import ba.dhairstudio.salonmanager.utils.SalonMessaging
import ba.dhairstudio.salonmanager.viewmodel.SalonUiState
import kotlin.math.abs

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
    onCreateService: (ServiceItem, (String) -> Unit) -> Unit,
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
    val todayIso = remember { SalonFormatters.todayIso() }
    val tomorrowIso = remember(todayIso) { SalonFormatters.addDaysIso(todayIso, 1) }
    val dayAfterIso = remember(todayIso) { SalonFormatters.addDaysIso(todayIso, 2) }

    val loyaltyCfg = state.settings.loyaltySettings
    val loyaltyThreshold = loyaltyCfg.rewardThresholdPoints.coerceAtLeast(1.0)
    val loyaltyDiscountPct = loyaltyCfg.rewardDiscountPercent.coerceAtLeast(0.0).toInt()

    val prefillCustomerObj = remember(prefillCustomerId, state.customers) {
        prefillCustomerId?.let { id -> state.customers.firstOrNull { it.id == id } }
    }

    var selectedCustomerId by remember(editingAppointment?.id, prefillCustomerId) {
        mutableStateOf(editingAppointment?.customerId ?: prefillCustomerId.orEmpty())
    }
    var customerName by remember(editingAppointment?.id, prefillCustomerId) {
        mutableStateOf(
            editingAppointment?.customerName
                ?: prefillCustomerObj?.fullName.orEmpty()
        )
    }
    var customerPhone by remember(editingAppointment?.id, prefillCustomerId) {
        val raw = editingAppointment?.customerPhone ?: prefillCustomerObj?.phone.orEmpty()
        mutableStateOf(if (raw == "Bez broja") "" else raw)
    }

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
    var pickerServiceId by remember(editingAppointment?.id) {
        mutableStateOf(
            selectedServices.firstOrNull()?.serviceId
                ?: activeServices.firstOrNull()?.id.orEmpty()
        )
    }
    var serviceMenuExpanded by remember { mutableStateOf(false) }

    // Inline "Izmijeni" price editor state
    var isEditingServicePrice by remember { mutableStateOf(false) }
    var editServicePriceInput by remember { mutableStateOf("") }
    var serviceInfoMsg by remember { mutableStateOf<String?>(null) }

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
    var showExtras by remember(editingAppointment?.id) {
        mutableStateOf(!editingAppointment?.note.isNullOrBlank())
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

    // Live customer autocomplete
    val suggestedCustomers = remember(state.customers, customerName, customerPhone, selectedCustomerId, editingAppointment?.id) {
        if (editingAppointment != null || selectedCustomerId.isNotBlank()) emptyList()
        else {
            val qName = customerName.trim().lowercase()
            val qPhone = customerPhone.trim().lowercase()
            if (qName.isBlank() && qPhone.isBlank()) {
                state.customers.take(5)
            } else {
                state.customers.filter { c ->
                    val nameMatch = qName.isNotBlank() &&
                        (c.fullName.lowercase().contains(qName) || c.phone.lowercase().contains(qName))
                    val phoneMatch = qPhone.isNotBlank() && c.phone.lowercase().contains(qPhone)
                    nameMatch || phoneMatch
                }.take(6)
            }
        }
    }

    val selectedCustomerObj = remember(selectedCustomerId, state.customers) {
        state.customers.firstOrNull { it.id == selectedCustomerId }
    }

    val duplicatePhoneCustomer = remember(customerPhone, selectedCustomerId, state.customers) {
        if (editingAppointment != null || selectedCustomerId.isNotBlank()) null
        else {
            val norm = SalonFormatters.normalizePhoneDigits(customerPhone)
            if (norm.length < 6) null
            else state.customers.firstOrNull { SalonFormatters.normalizePhoneDigits(it.phone) == norm }
        }
    }

    fun syncTotalsFromServices(list: List<AppointmentServiceItem>) {
        selectedServices = list
        if (list.isNotEmpty()) {
            customDurationText = list.sumOf { it.durationMinutes }.coerceIn(15, 600).toString()
            customPriceText = list.sumOf { it.priceBam }.let { p ->
                if (p % 1.0 == 0.0) p.toInt().toString() else p.toString()
            }
        }
    }

    fun applyPrimaryService(srv: ServiceItem) {
        pickerServiceId = srv.id
        isEditingServicePrice = false
        serviceInfoMsg = null
        val item = AppointmentServiceItem(
            serviceId = srv.id,
            serviceName = srv.name,
            durationMinutes = srv.defaultDurationMinutes,
            priceBam = srv.defaultPriceBam
        )
        val next = if (selectedServices.size <= 1) listOf(item) else listOf(item) + selectedServices.drop(1)
        syncTotalsFromServices(next)
    }

    fun confirmServicePriceVariant() {
        val newPrice = parseDecimalInput(editServicePriceInput, -1.0)
        if (newPrice < 0.0) return
        val currentSrv = state.services.firstOrNull { it.id == pickerServiceId }
        val baseName = selectedServices.firstOrNull()?.serviceName ?: currentSrv?.name ?: "Usluga salona"
        val baseDuration = selectedServices.firstOrNull()?.durationMinutes
            ?: currentSrv?.defaultDurationMinutes
            ?: durationMinutes
        val baseCategory = currentSrv?.category ?: "Šišanje"

        val existingMatch = state.services.firstOrNull {
            it.name.trim().equals(baseName.trim(), ignoreCase = true) &&
                abs(it.defaultPriceBam - newPrice) < 0.01
        }

        if (existingMatch != null) {
            val updated = AppointmentServiceItem(
                serviceId = existingMatch.id,
                serviceName = existingMatch.name,
                durationMinutes = baseDuration,
                priceBam = newPrice
            )
            pickerServiceId = existingMatch.id
            val next = if (selectedServices.size <= 1) listOf(updated) else listOf(updated) + selectedServices.drop(1)
            syncTotalsFromServices(next)
            isEditingServicePrice = false
            serviceInfoMsg = "Odabrana je usluga \"${existingMatch.name}\" (${SalonFormatters.formatBam(newPrice)})."
        } else if (state.isOwner) {
            val draftSrv = ServiceItem(
                name = baseName,
                category = baseCategory,
                defaultDurationMinutes = baseDuration,
                defaultPriceBam = newPrice,
                active = true
            )
            onCreateService(draftSrv) { createdId ->
                val updated = AppointmentServiceItem(
                    serviceId = createdId,
                    serviceName = baseName,
                    durationMinutes = baseDuration,
                    priceBam = newPrice
                )
                pickerServiceId = createdId
                val next = if (selectedServices.size <= 1) listOf(updated) else listOf(updated) + selectedServices.drop(1)
                syncTotalsFromServices(next)
                isEditingServicePrice = false
                serviceInfoMsg = "Nova cijena (${SalonFormatters.formatBam(newPrice)}) za \"$baseName\" je zapamćena kao nova usluga za naredni put."
            }
        } else {
            val updated = AppointmentServiceItem(
                serviceId = pickerServiceId.ifBlank { "custom-service" },
                serviceName = baseName,
                durationMinutes = baseDuration,
                priceBam = newPrice
            )
            val next = if (selectedServices.size <= 1) listOf(updated) else listOf(updated) + selectedServices.drop(1)
            syncTotalsFromServices(next)
            isEditingServicePrice = false
            serviceInfoMsg = "Cijena za ovaj termin postavljena na ${SalonFormatters.formatBam(newPrice)}."
        }
    }

    // Static full-screen modal dialog (cannot be dragged/scrolled away)
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            color = SalonIvory,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .imePadding()
            ) {
                // Pinned Header
                Surface(
                    color = SalonCard,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, SalonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (editingAppointment == null) "Novi termin" else "Uređivanje termina",
                                style = MaterialTheme.typography.titleLarge,
                                color = SalonCharcoal
                            )
                            Text(
                                text = "D'Hair Studio · Brzo zakazivanje",
                                style = MaterialTheme.typography.labelSmall,
                                color = SalonGoldDeep
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Zatvori", tint = SalonCharcoal)
                        }
                    }
                }

                // Scrollable Form Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Client Input + Live Autocomplete
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = SalonCard),
                        border = BorderStroke(1.dp, SalonBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Klijentica", style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)
                                if (selectedCustomerId.isNotBlank() && editingAppointment == null) {
                                    TextButton(onClick = {
                                        selectedCustomerId = ""
                                        customerName = ""
                                        customerPhone = ""
                                    }) {
                                        Text("Promijeni", color = SalonGoldDeep)
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = customerName,
                                onValueChange = {
                                    customerName = it
                                    if (editingAppointment == null) selectedCustomerId = ""
                                },
                                label = { Text("Ime i prezime klijentice *") },
                                singleLine = true,
                                enabled = editingAppointment == null,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = customerPhone,
                                onValueChange = {
                                    customerPhone = it
                                    if (editingAppointment == null) selectedCustomerId = ""
                                },
                                label = { Text("Broj telefona (opcionalno)") },
                                singleLine = true,
                                enabled = editingAppointment == null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (selectedCustomerObj != null && loyaltyCfg.enabled && selectedCustomerObj.loyaltyPoints >= loyaltyThreshold) {
                                Surface(
                                    color = SalonGoldSoft,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, SalonGold),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Star, contentDescription = null, tint = SalonGoldButton, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "Kvota lojalnosti ispunjena (${selectedCustomerObj.loyaltyPoints.toInt()} bod.) · pravo na -$loyaltyDiscountPct% popusta.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SalonGoldDeep,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            duplicatePhoneCustomer?.let { dup ->
                                Surface(
                                    color = SalonGoldSoft,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, SalonGoldBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedCustomerId = dup.id
                                            customerName = dup.fullName
                                            customerPhone = if (dup.phone == "Bez broja") "" else dup.phone
                                        }
                                ) {
                                    Text(
                                        text = "Pronađena postojeća klijentica: ${dup.fullName}. Dodirnite za odabir.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SalonGoldDeep,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            if (suggestedCustomers.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Postojeće klijentice (dodirni za odabir):",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SalonTaupe
                                    )
                                    suggestedCustomers.forEach { cust ->
                                        val hasQuota = loyaltyCfg.enabled && cust.loyaltyPoints >= loyaltyThreshold
                                        Surface(
                                            color = if (hasQuota) SalonGoldLight else SalonStoneBg,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(
                                                width = if (hasQuota) 1.5.dp else 1.dp,
                                                color = if (hasQuota) SalonGold else SalonBorder
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    selectedCustomerId = cust.id
                                                    customerName = cust.fullName
                                                    customerPhone = if (cust.phone == "Bez broja") "" else cust.phone
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(cust.fullName, style = MaterialTheme.typography.labelLarge, color = SalonCharcoal)
                                                    if (cust.phone.isNotBlank() && cust.phone != "Bez broja") {
                                                        Text(cust.phone, style = MaterialTheme.typography.bodySmall, color = SalonTaupe)
                                                    }
                                                }
                                                if (hasQuota) {
                                                    Surface(color = SalonGoldButton, shape = RoundedCornerShape(6.dp)) {
                                                        Text(
                                                            text = "Nagrada -$loyaltyDiscountPct%",
                                                            color = Color.White,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Service Picker + "Izmijeni" Price Variant
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = SalonCard),
                        border = BorderStroke(1.dp, SalonBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Usluga i cijena", style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)

                            val currentDisplayLabel = selectedServices.firstOrNull()?.let {
                                "${it.serviceName} — ${SalonFormatters.formatBam(it.priceBam)}"
                            } ?: "Odaberi uslugu"

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    ExposedDropdownMenuBox(
                                        expanded = serviceMenuExpanded,
                                        onExpandedChange = { serviceMenuExpanded = !serviceMenuExpanded }
                                    ) {
                                        OutlinedTextField(
                                            value = currentDisplayLabel,
                                            onValueChange = {},
                                            readOnly = true,
                                            trailingIcon = {
                                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = serviceMenuExpanded)
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                                .fillMaxWidth()
                                        )
                                        ExposedDropdownMenu(
                                            expanded = serviceMenuExpanded,
                                            onDismissRequest = { serviceMenuExpanded = false }
                                        ) {
                                            activeServices.forEach { srv ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            "${srv.name} (${SalonFormatters.formatBam(srv.defaultPriceBam)})",
                                                            color = SalonCharcoal
                                                        )
                                                    },
                                                    onClick = {
                                                        applyPrimaryService(srv)
                                                        serviceMenuExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        if (isEditingServicePrice) {
                                            isEditingServicePrice = false
                                        } else {
                                            val cur = selectedServices.firstOrNull()?.priceBam ?: priceBam
                                            editServicePriceInput = if (cur % 1.0 == 0.0) cur.toInt().toString() else cur.toString()
                                            isEditingServicePrice = true
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, SalonGoldBorder),
                                    modifier = Modifier.height(54.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, tint = SalonGoldDeep, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Izmijeni", color = SalonGoldDeep, maxLines = 1, softWrap = false)
                                }
                            }

                            if (isEditingServicePrice) {
                                Surface(
                                    color = SalonGoldSoft,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, SalonGoldBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Nova cijena za ovu uslugu (čuva se i za naredni put):",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SalonGoldDeep
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedTextField(
                                                value = editServicePriceInput,
                                                onValueChange = { editServicePriceInput = it },
                                                label = { Text("Cijena (KM)") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Button(
                                                onClick = { confirmServicePriceVariant() },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = SalonCharcoal,
                                                    contentColor = SalonGoldBright
                                                ),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.height(52.dp)
                                            ) {
                                                Text("Sačuvaj cijenu", maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }
                                }
                            }

                            serviceInfoMsg?.let { msg ->
                                Surface(
                                    color = SalonGreenSoft,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SalonGreen,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Date & Time
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = SalonCard),
                        border = BorderStroke(1.dp, SalonBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Datum i vrijeme", style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)

                            if (activeEmployees.isNotEmpty()) {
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

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SalonChip("Danas", selected = dateIso == todayIso, onClick = { dateIso = todayIso })
                                SalonChip("Sutra", selected = dateIso == tomorrowIso, onClick = { dateIso = tomorrowIso })
                                SalonChip("Prekosutra", selected = dateIso == dayAfterIso, onClick = { dateIso = dayAfterIso })
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { dateIso = SalonFormatters.addDaysIso(dateIso, -1) },
                                    shape = RoundedCornerShape(12.dp)
                                ) { Text("-1", maxLines = 1, softWrap = false) }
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
                                ) { Text("+1", maxLines = 1, softWrap = false) }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = startTime,
                                    onValueChange = { startTime = it },
                                    label = { Text("Početak (HH:mm)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        val firstFree = daySlots.firstOrNull { it.conflict == null && !it.isBreak }
                                        if (firstFree != null) {
                                            startTime = firstFree.time
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, SalonGoldBorder),
                                    modifier = Modifier.height(54.dp)
                                ) {
                                    Text("Prvi slobodan", color = SalonGoldDeep, maxLines = 1, softWrap = false)
                                }
                            }

                            if (daySlots.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    daySlots.chunked(4).forEach { rowSlots ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            rowSlots.forEach { slot ->
                                                val isSel = startTime == slot.time
                                                val isTaken = slot.conflict != null
                                                val bg = when {
                                                    isSel -> SalonGoldButton
                                                    isTaken -> SalonCharcoal
                                                    else -> SalonCard
                                                }
                                                val fg = when {
                                                    isSel -> Color.White
                                                    isTaken -> SalonGoldBright
                                                    else -> SalonCharcoal
                                                }
                                                Surface(
                                                    color = bg,
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(1.dp, if (isSel) SalonGoldDeep else SalonBorder),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clickable(enabled = !isTaken) { startTime = slot.time }
                                                ) {
                                                    Text(
                                                        text = slot.time,
                                                        color = fg,
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontFeatureSettings = "tnum"
                                                        ),
                                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        modifier = Modifier
                                                            .padding(vertical = 8.dp)
                                                            .wrapContentWidth(Alignment.CenterHorizontally)
                                                    )
                                                }
                                            }
                                            repeat(4 - rowSlots.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }

                            conflictApt?.let { c ->
                                Surface(
                                    color = SalonStoneBg,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, SalonCharcoal),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Termin se preklapa: ${c.customerName} već ima termin u ${c.startTime}.",
                                        color = SalonCharcoal,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Collapsible Extras: price, duration, note
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = SalonCard),
                        border = BorderStroke(1.dp, SalonBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showExtras = !showExtras },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Dodatno: cijena, trajanje, napomena",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SalonCharcoal
                                )
                                Icon(
                                    imageVector = if (showExtras) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = SalonTaupe
                                )
                            }
                            if (showExtras) {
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
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(AppointmentStatus.ZAKAZANO, AppointmentStatus.POTVRDJENO).forEach { st ->
                                        SalonChip(label = st.label, selected = status == st, onClick = { status = st })
                                    }
                                }
                                OutlinedTextField(
                                    value = note,
                                    onValueChange = { note = it },
                                    label = { Text("Napomena uz termin") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    errorMsg?.let { err ->
                        Surface(
                            color = SalonStoneBg,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SalonCharcoal),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = err,
                                color = SalonCharcoal,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // Pinned Footer
                Surface(
                    color = SalonCard,
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, SalonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            if (conflictApt != null) {
                                errorMsg = "Odabrani termin se preklapa sa postojećim terminom."
                                return@Button
                            }
                            val empName = selectedEmp?.name ?: "Dragana"
                            val empIdFinal = selectedEmp?.id ?: "emp-dragana"
                            val srvList = if (selectedServices.isNotEmpty()) {
                                selectedServices.mapIndexed { idx, s ->
                                    if (idx == 0) s.copy(priceBam = priceBam, durationMinutes = durationMinutes) else s
                                }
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
                                val chosen = state.customers.firstOrNull { it.id == selectedCustomerId }
                                val trimmedName = customerName.trim()
                                val trimmedPhone = customerPhone.trim()
                                if (chosen == null && trimmedName.isBlank()) {
                                    errorMsg = "Unesite ime klijentice ili je odaberite sa liste."
                                    return@Button
                                }
                                val custId = chosen?.id.orEmpty()
                                val custName = chosen?.fullName ?: trimmedName
                                val custPhone = chosen?.phone ?: trimmedPhone.ifBlank { "Bez broja" }
                                val split = custName.split(Regex("\\s+"))
                                val firstName = split.firstOrNull().orEmpty().ifBlank { "Klijent" }
                                val lastName = if (split.size > 1) split.drop(1).joinToString(" ") else ""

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
                                    paidAmountBam = priceBam,
                                    paymentStatus = PaymentStatus.PLACENO.wireValue,
                                    employeeId = empIdFinal,
                                    employeeName = empName,
                                    status = status.wireValue,
                                    note = note.trim()
                                )
                                onCreateAppointment(draft, firstName, lastName) { _, _ ->
                                    onDismiss()
                                }
                            } else {
                                val changed = mutableMapOf<String, Any>()
                                if (dateIso.trim() != editingAppointment.date) changed["date"] = dateIso.trim()
                                if (startTime.trim() != editingAppointment.startTime) changed["startTime"] = startTime.trim()
                                if (durationMinutes != editingAppointment.durationMinutes) changed["durationMinutes"] = durationMinutes
                                if (priceBam != editingAppointment.priceBam) {
                                    val newFinal = (priceBam - editingAppointment.discountBam).coerceAtLeast(0.0)
                                    changed["priceBam"] = priceBam
                                    changed["finalAmountBam"] = newFinal
                                    changed["paidAmountBam"] = newFinal
                                    changed["paymentStatus"] = PaymentStatus.PLACENO.wireValue
                                }
                                if (empIdFinal != editingAppointment.employeeId) {
                                    changed["employeeId"] = empIdFinal
                                    changed["employeeName"] = empName
                                }
                                if (srvTitle != editingAppointment.serviceName || srvList != editingAppointment.services) {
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
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SalonCharcoal,
                            contentColor = SalonGoldBright
                        ),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SalonGold.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .height(52.dp)
                    ) {
                        Text(
                            text = if (editingAppointment == null) "Sačuvaj termin" else "Sačuvaj izmjene",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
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
    onRedeemLoyaltyReward: (String) -> Unit,
    onOpenCustomerProfile: (String) -> Unit,
    onOpenReminderMessage: (Appointment, MessageTemplateType) -> Unit,
    onOpenEdit: (Appointment) -> Unit,
    onCopyAppointment: (Appointment) -> Unit,
    onRepeatFourWeeks: (Appointment) -> Unit,
    onUpdateStatus: (String, AppointmentStatus, Double?, TreatmentFormula?) -> Unit,
    onUpdatePartial: (String, Map<String, Any>) -> Unit,
    onVerifyActionPassword: (String, () -> Unit, (String) -> Unit) -> Unit,
    onDeleteAppointment: (String) -> Unit
) {
    val context = LocalContext.current
    val st = appointment.statusEnum()
    val isCanceledOrNoShow = st == AppointmentStatus.OTKAZANO || st == AppointmentStatus.NIJE_DOSAO
    val customer = remember(state.customers, appointment.customerId) {
        state.customers.firstOrNull { it.id == appointment.customerId }
    }
    val loyaltyCfg = state.settings.loyaltySettings
    val threshold = loyaltyCfg.rewardThresholdPoints.coerceAtLeast(1.0)
    val rewardPct = loyaltyCfg.rewardDiscountPercent.coerceAtLeast(0.0).toInt()
    val hasLoyaltyDiscountApplied =
        appointment.discountBam > 0.0 && appointment.note.contains("Popust lojalnosti", ignoreCase = true)
    val canRedeemLoyalty = loyaltyCfg.enabled &&
        customer != null &&
        customer.loyaltyPoints >= threshold &&
        !hasLoyaltyDiscountApplied &&
        !isCanceledOrNoShow

    var priceInput by remember(appointment.id, appointment.priceBam) {
        mutableStateOf(
            if (appointment.priceBam % 1.0 == 0.0) appointment.priceBam.toInt().toString()
            else appointment.priceBam.toString()
        )
    }
    var formulas by remember(appointment.id) {
        mutableStateOf(
            appointment.effectiveFormulas().ifEmpty {
                listOf(TreatmentFormula(treatmentType = "Bojenje / njega"))
            }
        )
    }
    var showFormulasEditor by remember(appointment.id) { mutableStateOf(false) }
    var showCancelDialog by remember { mutableStateOf(false) }
    var cancelReason by remember { mutableStateOf("") }
    var showPasswordDelete by remember { mutableStateOf(false) }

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
                    Text(
                        appointment.customerName.ifBlank { "Klijentica" },
                        style = MaterialTheme.typography.titleLarge,
                        color = SalonCharcoal
                    )
                    Text(
                        text = "${SalonFormatters.formatDateDMY(appointment.date)} u ${appointment.startTime} · ${appointment.employeeName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SalonTaupe
                    )
                }
                StatusBadge(st)
            }

            if (canRedeemLoyalty && customer != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(LoyaltyGoldGradient)
                ) {
                    Surface(
                        color = Color.Transparent,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(2.dp, SalonGold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Star, contentDescription = null, tint = SalonGoldButton)
                                Text(
                                    text = "Kvota lojalnosti ispunjena (${customer.loyaltyPoints.toInt()} bod.)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SalonGoldDeep,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "Klijentica ima pravo na -$rewardPct% popusta. Iskoristite sada ili ostavite za narednu posjetu.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SalonCharcoal
                            )
                            Button(
                                onClick = { onRedeemLoyaltyReward(appointment.id) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SalonCharcoal,
                                    contentColor = SalonGoldBright
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Iskoristi popust sada (-$rewardPct%)")
                            }
                        }
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SalonCard),
                border = BorderStroke(1.dp, SalonBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Usluge: ${appointment.effectiveServicesLabel()}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Trajanje: ${SalonFormatters.formatDuration(appointment.durationMinutes)} · Iznos: ${SalonFormatters.formatBam(appointment.effectiveFinalAmountBam())}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = SalonTaupe
                    )
                    if (appointment.discountBam > 0.0) {
                        Text(
                            text = "Popust: -${SalonFormatters.formatBam(appointment.discountBam)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = SalonGoldDeep
                        )
                    }
                    if (appointment.note.isNotBlank()) {
                        Text("Napomena: ${appointment.note}", style = MaterialTheme.typography.bodySmall, color = SalonCharcoal)
                    }
                    appointment.cancellationReason?.takeIf { it.isNotBlank() }?.let {
                        Text("Razlog otkazivanja: $it", style = MaterialTheme.typography.bodySmall, color = SalonTaupe)
                    }

                    HorizontalDivider(color = SalonBorder, modifier = Modifier.padding(vertical = 4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = priceInput,
                            onValueChange = { priceInput = it },
                            label = { Text("Cijena usluge (KM)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val nextPrice = parseDecimalInput(priceInput, appointment.priceBam).coerceIn(0.0, 10000.0)
                                val nextFinal = (nextPrice - appointment.discountBam).coerceAtLeast(0.0)
                                onUpdatePartial(
                                    appointment.id,
                                    mapOf(
                                        "priceBam" to nextPrice,
                                        "finalAmountBam" to nextFinal,
                                        "paidAmountBam" to nextFinal,
                                        "paymentStatus" to PaymentStatus.PLACENO.wireValue
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SalonCharcoal,
                                contentColor = SalonGoldBright
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(52.dp)
                        ) {
                            Text("Sačuvaj cijenu", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            if (!isCanceledOrNoShow && st != AppointmentStatus.ZAVRSENO) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onUpdateStatus(appointment.id, AppointmentStatus.ZAVRSENO, null, null)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SalonGreen, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Označi završeno", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = { showCancelDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SalonCharcoal.copy(alpha = 0.35f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Otkaži termin", color = SalonCharcoal, maxLines = 1, softWrap = false)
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
                    Text("Karton klijentice", maxLines = 1, softWrap = false)
                }
                OutlinedButton(onClick = { SalonMessaging.launchPhoneDialer(context, appointment.customerPhone) }) {
                    Text("Pozovi", maxLines = 1, softWrap = false)
                }
                OutlinedButton(onClick = { onOpenReminderMessage(appointment, MessageTemplateType.PODSJETNIK) }) {
                    Text("Pošalji poruku", maxLines = 1, softWrap = false)
                }
                if (!isCanceledOrNoShow) {
                    OutlinedButton(onClick = { onOpenEdit(appointment) }) {
                        Text("Izmijeni", maxLines = 1, softWrap = false)
                    }
                }
                OutlinedButton(onClick = { onCopyAppointment(appointment) }) {
                    Text("Kopiraj", maxLines = 1, softWrap = false)
                }
                OutlinedButton(onClick = { onRepeatFourWeeks(appointment) }) {
                    Text("Ponovi +4 sed.", maxLines = 1, softWrap = false)
                }
            }

            if (!isCanceledOrNoShow) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Status i eventualno kašnjenje", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            AppointmentStatus.ZAKAZANO,
                            AppointmentStatus.POTVRDJENO,
                            AppointmentStatus.ZAVRSENO,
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
                        Text(
                            "Formule boja i tretmani (${formulas.count { it.hasContent() }})",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showFormulasEditor = !showFormulasEditor }) {
                            Text(if (showFormulasEditor) "Sakrij" else "Uredi", color = SalonGoldDeep)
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
                                Text("Preuzmi prošlu formulu")
                            }
                        }
                        formulas.forEachIndexed { idx, item ->
                            Surface(color = SalonStoneBg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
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
                                            }) { Text("Ukloni", color = SalonTaupe) }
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
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SalonCharcoal,
                                        contentColor = SalonGoldBright
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Sačuvaj") }
                            }
                        }
                    }
                }
            }

            if (state.isOwner) {
                OutlinedButton(
                    onClick = { showPasswordDelete = true },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SalonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = SalonCharcoal, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Trajno obriši termin (lozinka)", color = SalonCharcoal)
                }
            }
        }
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            containerColor = SalonCard,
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
                    colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal, contentColor = SalonGoldBright)
                ) { Text("Potvrdi otkazivanje") }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) { Text("Nazad", color = SalonCharcoal) }
            }
        )
    }

    if (showPasswordDelete) {
        PasswordConfirmDialog(
            title = "Trajno brisanje termina",
            description = "Unesite lozinku naloga kako biste trajno obrisali termin za ${appointment.customerName} (${SalonFormatters.formatDateDMY(appointment.date)} u ${appointment.startTime}).",
            confirmLabel = "Trajno obriši",
            onDismiss = { showPasswordDelete = false },
            onConfirmWithPassword = { password, _, onError, onSuccess ->
                onVerifyActionPassword(
                    password,
                    {
                        onDeleteAppointment(appointment.id)
                        onSuccess()
                        onDismiss()
                    },
                    onError
                )
            }
        )
    }
}

package ba.dhairstudio.salonmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ba.dhairstudio.salonmanager.data.model.Appointment
import ba.dhairstudio.salonmanager.data.model.AppointmentStatus
import ba.dhairstudio.salonmanager.data.model.Customer
import ba.dhairstudio.salonmanager.ui.theme.*
import ba.dhairstudio.salonmanager.utils.MessageTemplateType
import ba.dhairstudio.salonmanager.utils.SalonFormatters
import ba.dhairstudio.salonmanager.utils.SalonMessaging
import ba.dhairstudio.salonmanager.viewmodel.SalonUiState
import java.time.LocalDate

@Composable
fun CalendarScreen(
    state: SalonUiState,
    todayIso: String,
    onSelectAppointment: (Appointment) -> Unit,
    onAddAppointmentWithPrefill: (dateIso: String, startTime: String, employeeId: String?) -> Unit
) {
    var selectedDate by remember { mutableStateOf(todayIso) }
    var viewMode by remember { mutableStateOf("day") } // "day" | "week" | "month"
    var employeeFilter by remember { mutableStateOf("all") }

    val activeEmployees = remember(state.employees) { state.employees.filter { it.active } }
    val selectedEmp = remember(activeEmployees, employeeFilter) {
        if (employeeFilter != "all") activeEmployees.firstOrNull { it.id == employeeFilter }
        else activeEmployees.firstOrNull()
    }

    val dayAppointments = remember(state.appointments, selectedDate, employeeFilter) {
        state.appointments
            .filter { it.date == selectedDate }
            .filter { employeeFilter == "all" || it.employeeId == employeeFilter }
            .sortedBy { SalonFormatters.timeToMinutes(it.startTime) }
    }

    val slotStatuses = remember(state.appointments, selectedDate, selectedEmp, state.settings) {
        SalonFormatters.getDaySlotStatuses(
            appointments = state.appointments,
            date = selectedDate,
            employee = selectedEmp,
            durationMinutes = state.settings.slotIntervalMinutes,
            settings = state.settings
        )
    }

    val effSchedule = remember(selectedDate, state.settings, selectedEmp) {
        SalonFormatters.getEffectiveSchedule(selectedDate, state.settings, selectedEmp)
    }

    val weekDates = remember(selectedDate) { SalonFormatters.getWeekDatesIso(selectedDate) }
    val monthDate = remember(selectedDate) {
        runCatching { LocalDate.parse(selectedDate) }.getOrElse { LocalDate.now() }
    }
    val monthCells = remember(monthDate.year, monthDate.monthValue) {
        SalonFormatters.getMonthCalendarGrid(monthDate.year, monthDate.monthValue)
    }

    val loyaltyCfg = state.settings.loyaltySettings
    val loyaltyThreshold = loyaltyCfg.rewardThresholdPoints.coerceAtLeast(1.0)
    val loyaltyDiscountPct = loyaltyCfg.rewardDiscountPercent.coerceAtLeast(0.0).toInt()

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(SalonIvory)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Kalendar termina", style = MaterialTheme.typography.titleLarge, color = SalonCharcoal)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SalonChip(label = "Dan", selected = viewMode == "day", onClick = { viewMode = "day" })
                    SalonChip(label = "Sedmica", selected = viewMode == "week", onClick = { viewMode = "week" })
                    SalonChip(label = "Mjesec", selected = viewMode == "month", onClick = { viewMode = "month" })
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonCard),
                    border = BorderStroke(1.dp, SalonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            selectedDate = when (viewMode) {
                                "week" -> SalonFormatters.addDaysIso(selectedDate, -7)
                                "month" -> monthDate.minusMonths(1).withDayOfMonth(1).toString()
                                else -> SalonFormatters.addDaysIso(selectedDate, -1)
                            }
                        }) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Prethodni period", tint = SalonCharcoal)
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedDate = todayIso }
                        ) {
                            val titleText = when (viewMode) {
                                "month" -> "${SalonFormatters.MONTH_NAMES[monthDate.monthValue - 1]} ${monthDate.year}"
                                "week" -> "${SalonFormatters.formatDateDMY(weekDates.first())} – ${SalonFormatters.formatDateDMY(weekDates.last())}"
                                else -> SalonFormatters.formatLongDate(selectedDate)
                            }
                            Text(titleText, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, color = SalonCharcoal)
                            Text("Dodirni za danas", style = MaterialTheme.typography.labelSmall, color = SalonGoldDeep)
                        }
                        IconButton(onClick = {
                            selectedDate = when (viewMode) {
                                "week" -> SalonFormatters.addDaysIso(selectedDate, 7)
                                "month" -> monthDate.plusMonths(1).withDayOfMonth(1).toString()
                                else -> SalonFormatters.addDaysIso(selectedDate, 1)
                            }
                        }) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Sljedeći period", tint = SalonCharcoal)
                        }
                    }
                }

                // 7-day quick strip in Dan view
                if (viewMode == "day") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        weekDates.forEach { iso ->
                            val dow = SalonFormatters.getJsDayOfWeek(iso)
                            val shortName = SalonFormatters.DAY_NAMES_SHORT[dow]
                            val dayNum = iso.takeLast(2).toIntOrNull()?.toString() ?: iso
                            val cnt = state.appointments.count {
                                it.date == iso && it.statusEnum().isActive() &&
                                    (employeeFilter == "all" || it.employeeId == employeeFilter)
                            }
                            val isSel = iso == selectedDate
                            Surface(
                                color = if (isSel) SalonCharcoal else SalonCard,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (isSel) SalonGold else SalonBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedDate = iso }
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp)
                                ) {
                                    Text(
                                        text = shortName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSel) SalonGoldBright else SalonTaupe,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = dayNum,
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        color = if (isSel) Color.White else SalonCharcoal,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (cnt > 0) "$cnt" else "·",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (cnt > 0) (if (isSel) SalonGoldBright else SalonGoldDeep) else SalonTaupe
                                    )
                                }
                            }
                        }
                    }
                }

                if (activeEmployees.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SalonChip(
                            label = "Sve frizerke",
                            selected = employeeFilter == "all",
                            onClick = { employeeFilter = "all" }
                        )
                        activeEmployees.forEach { emp ->
                            SalonChip(
                                label = emp.name,
                                selected = employeeFilter == emp.id,
                                onClick = { employeeFilter = emp.id }
                            )
                        }
                    }
                }
            }
        }

        if (viewMode == "week") {
            items(weekDates) { iso ->
                val count = state.appointments.count {
                    it.date == iso && it.statusEnum().isActive() &&
                        (employeeFilter == "all" || it.employeeId == employeeFilter)
                }
                val isSelected = iso == selectedDate
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) SalonGoldSoft else SalonCard
                    ),
                    border = BorderStroke(1.dp, if (isSelected) SalonGold else SalonBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selectedDate = iso
                            viewMode = "day"
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = SalonFormatters.formatLongDate(iso),
                                style = MaterialTheme.typography.titleMedium,
                                color = SalonCharcoal
                            )
                            Text(
                                text = if (iso == todayIso) "Danas" else "Dodirni za detalje dana",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (iso == todayIso) SalonGoldDeep else SalonTaupe
                            )
                        }
                        Surface(
                            color = if (count > 0) SalonCharcoal else SalonCream,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "$count termina",
                                color = if (count > 0) SalonGoldBright else SalonTaupe,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        } else if (viewMode == "month") {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonCard),
                    border = BorderStroke(1.dp, SalonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            listOf("Pon", "Uto", "Sri", "Čet", "Pet", "Sub", "Ned").forEach { d ->
                                Text(
                                    text = d,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SalonTaupe,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        monthCells.chunked(7).forEach { weekRow ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                weekRow.forEach { cellIso ->
                                    if (cellIso == null) {
                                        Spacer(Modifier.weight(1f).height(46.dp))
                                    } else {
                                        val count = state.appointments.count {
                                            it.date == cellIso && it.statusEnum().isActive() &&
                                                (employeeFilter == "all" || it.employeeId == employeeFilter)
                                        }
                                        val dayNum = cellIso.takeLast(2).toIntOrNull()?.toString() ?: cellIso
                                        val isSel = cellIso == selectedDate
                                        val isToday = cellIso == todayIso
                                        Surface(
                                            color = when {
                                                isSel -> SalonCharcoal
                                                isToday -> SalonGoldSoft
                                                else -> SalonIvory
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            border = if (isToday && !isSel) BorderStroke(1.dp, SalonGold) else null,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .clickable {
                                                    selectedDate = cellIso
                                                    viewMode = "day"
                                                }
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = dayNum,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (isSel) Color.White else SalonCharcoal,
                                                    fontWeight = if (isSel || isToday) FontWeight.Bold else FontWeight.Normal
                                                )
                                                if (count > 0) {
                                                    Text(
                                                        text = "• $count",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (isSel) SalonGoldBright else SalonGoldDeep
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
            }
        } else {
            item {
                Surface(
                    color = SalonGoldSoft,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SalonGoldBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val info = if (!effSchedule.enabled) {
                        "Neradni dan prema rasporedu"
                    } else {
                        "Radno vrijeme: ${effSchedule.start}–${effSchedule.end}"
                    }
                    Text(
                        text = info,
                        style = MaterialTheme.typography.bodySmall,
                        color = SalonGoldDeep,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (dayAppointments.isNotEmpty()) {
                item {
                    Text(
                        text = "Termini (${dayAppointments.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = SalonCharcoal
                    )
                }
                items(dayAppointments, key = { it.id }) { apt ->
                    val endMin = SalonFormatters.timeToMinutes(apt.startTime) + apt.durationMinutes
                    val st = apt.statusEnum()
                    val cust = state.customers.firstOrNull { it.id == apt.customerId }
                    val hasDiscount = apt.discountBam > 0.0 && apt.note.contains("Popust lojalnosti", ignoreCase = true)
                    val isLoyaltyHighlight = loyaltyCfg.enabled &&
                        cust != null &&
                        cust.loyaltyPoints >= loyaltyThreshold &&
                        !hasDiscount &&
                        st.isActive() &&
                        st != AppointmentStatus.ZAVRSENO

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .then(
                                if (isLoyaltyHighlight) Modifier.background(LoyaltyGoldGradient)
                                else Modifier.background(SalonCard)
                            )
                    ) {
                        Surface(
                            color = Color.Transparent,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(if (isLoyaltyHighlight) 2.dp else 1.dp, if (isLoyaltyHighlight) SalonGold else SalonBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectAppointment(apt) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    if (isLoyaltyHighlight) {
                                        Text(
                                            text = "Kvota lojalnosti (-$loyaltyDiscountPct%)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SalonGoldDeep,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = "${apt.startTime}–${SalonFormatters.minutesToTime(endMin)} · ${apt.customerName}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        color = SalonCharcoal
                                    )
                                    Text(
                                        text = "${apt.effectiveServicesLabel()} · ${apt.employeeName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SalonTaupe
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    StatusBadge(st)
                                    Text(
                                        text = SalonFormatters.formatBam(apt.effectiveFinalAmountBam()),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = FontFamily.SansSerif,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = SalonGoldDeep,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (slotStatuses.isNotEmpty()) {
                item {
                    Text(
                        text = "Satnica i dostupnost (${selectedEmp?.name ?: "Frizerka"})",
                        style = MaterialTheme.typography.titleMedium,
                        color = SalonCharcoal,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = SalonCard),
                        border = BorderStroke(1.dp, SalonBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            slotStatuses.chunked(4).forEach { rowSlots ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rowSlots.forEach { slot ->
                                        val isTaken = slot.conflict != null
                                        val bg = if (isTaken) SalonCharcoal else SalonCard
                                        val fg = if (isTaken) SalonGoldBright else SalonCharcoal
                                        Surface(
                                            color = bg,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, if (isTaken) SalonGold.copy(alpha = 0.4f) else SalonBorder),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable {
                                                    if (slot.conflict != null) {
                                                        onSelectAppointment(slot.conflict)
                                                    } else {
                                                        onAddAppointmentWithPrefill(
                                                            selectedDate,
                                                            slot.time,
                                                            selectedEmp?.id
                                                        )
                                                    }
                                                }
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                            ) {
                                                Text(
                                                    text = slot.time,
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontFeatureSettings = "tnum"
                                                    ),
                                                    color = fg,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                                Text(
                                                    text = if (isTaken) "Zauzeto" else "Slobodno",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isTaken) SalonGoldBright.copy(alpha = 0.85f) else SalonTaupe,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                    repeat(4 - rowSlots.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CustomersScreen(
    state: SalonUiState,
    initialSelectedCustomerId: String? = null,
    onClearInitialCustomer: () -> Unit = {},
    onCreateCustomer: (Customer, (String) -> Unit) -> Unit,
    onUpdateCustomerFields: (String, Map<String, Any>) -> Unit,
    onDeleteCustomer: (String, Boolean) -> Unit,
    onVerifyActionPassword: (String, () -> Unit, (String) -> Unit) -> Unit,
    onAdjustLoyaltyPoints: (Customer, Double, String) -> Unit,
    onSelectAppointment: (Appointment) -> Unit,
    onOpenMessageForCustomer: (Customer, MessageTemplateType) -> Unit,
    onBookNextForCustomer: (Customer, String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var selectedCustomerId by remember { mutableStateOf<String?>(initialSelectedCustomerId) }
    var showAddCustomer by remember { mutableStateOf(false) }

    LaunchedEffect(initialSelectedCustomerId) {
        if (!initialSelectedCustomerId.isNullOrBlank()) {
            selectedCustomerId = initialSelectedCustomerId
            onClearInitialCustomer()
        }
    }

    val activeProfile = remember(selectedCustomerId, state.customers) {
        selectedCustomerId?.let { id -> state.customers.firstOrNull { it.id == id } }
    }

    val loyaltyCfg = state.settings.loyaltySettings
    val threshold = loyaltyCfg.rewardThresholdPoints.coerceAtLeast(1.0)

    if (activeProfile != null) {
        CustomerProfileView(
            customer = activeProfile,
            state = state,
            onBack = { selectedCustomerId = null },
            onUpdateCustomerFields = onUpdateCustomerFields,
            onDeleteCustomer = { custId, deleteApts ->
                onDeleteCustomer(custId, deleteApts)
                selectedCustomerId = null
            },
            onVerifyActionPassword = onVerifyActionPassword,
            onAdjustLoyaltyPoints = onAdjustLoyaltyPoints,
            onSelectAppointment = onSelectAppointment,
            onOpenMessageForCustomer = onOpenMessageForCustomer,
            onBookNextForCustomer = onBookNextForCustomer
        )
    } else {
        val filtered = remember(state.customers, search) {
            val q = search.trim().lowercase()
            val sorted = state.customers.sortedBy { it.fullName.lowercase() }
            if (q.isBlank()) sorted
            else sorted.filter {
                it.fullName.lowercase().contains(q) ||
                    it.phone.lowercase().contains(q) ||
                    it.notes.lowercase().contains(q)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(SalonIvory)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Klijentice (${state.customers.size})", style = MaterialTheme.typography.titleLarge, color = SalonCharcoal)
                    Text("Kartoni, istorija posjeta, formule i lojalnost", style = MaterialTheme.typography.bodySmall, color = SalonTaupe)
                }
                Button(
                    onClick = { showAddCustomer = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SalonCharcoal,
                        contentColor = SalonGoldBright
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Nova", maxLines = 1, softWrap = false)
                }
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Pretraži po imenu, telefonu ili napomeni...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = SalonTaupe) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            Spacer(Modifier.height(8.dp))

            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.id }) { cust ->
                    val visits = state.appointments.filter { it.customerId == cust.id && it.statusEnum().isActive() }
                    val totalSpent = visits.filter { it.statusEnum() == AppointmentStatus.ZAVRSENO }
                        .sumOf { it.effectiveFinalAmountBam() }
                    val nearBirthday = isBirthdayNearOrToday(cust)
                    val rewardReady = loyaltyCfg.enabled && cust.loyaltyPoints >= threshold

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .then(
                                if (rewardReady) Modifier.background(LoyaltyGoldGradient)
                                else Modifier.background(SalonCard)
                            )
                    ) {
                        Surface(
                            color = Color.Transparent,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(if (rewardReady) 2.dp else 1.dp, if (rewardReady) SalonGold else SalonBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedCustomerId = cust.id }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = cust.fullName.ifBlank { "Klijentica" },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = SalonCharcoal
                                        )
                                        if (nearBirthday) {
                                            Surface(color = SalonGoldSoft, shape = RoundedCornerShape(999.dp)) {
                                                Text(
                                                    text = "Rođendan",
                                                    color = SalonGoldDeep,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = cust.phone.ifBlank { "Bez broja telefona" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SalonTaupe
                                    )
                                    Text(
                                        text = "${visits.size} posjeta · Ukupno ${SalonFormatters.formatBam(totalSpent)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = SalonGoldDeep,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                if (loyaltyCfg.enabled) {
                                    Surface(
                                        color = if (rewardReady) SalonGoldButton else SalonGoldSoft,
                                        shape = RoundedCornerShape(12.dp),
                                        border = if (!rewardReady) BorderStroke(1.dp, SalonGoldBorder) else null
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            if (rewardReady) {
                                                Icon(Icons.Default.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                            }
                                            Text(
                                                text = "${cust.loyaltyPoints.toInt()} bod.",
                                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                                color = if (rewardReady) Color.White else SalonCharcoal,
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
                }
            }
        }

        if (showAddCustomer) {
            AddCustomerDialog(
                existingCustomers = state.customers,
                onDismiss = { showAddCustomer = false },
                onSave = { newCust ->
                    onCreateCustomer(newCust) { createdId ->
                        showAddCustomer = false
                        selectedCustomerId = createdId
                    }
                }
            )
        }
    }
}

@Composable
fun CustomerProfileView(
    customer: Customer,
    state: SalonUiState,
    onBack: () -> Unit,
    onUpdateCustomerFields: (String, Map<String, Any>) -> Unit,
    onDeleteCustomer: (String, Boolean) -> Unit,
    onVerifyActionPassword: (String, () -> Unit, (String) -> Unit) -> Unit,
    onAdjustLoyaltyPoints: (Customer, Double, String) -> Unit,
    onSelectAppointment: (Appointment) -> Unit,
    onOpenMessageForCustomer: (Customer, MessageTemplateType) -> Unit,
    onBookNextForCustomer: (Customer, String) -> Unit
) {
    val context = LocalContext.current
    var isEditing by remember(customer.id) { mutableStateOf(false) }
    var firstName by remember(customer) { mutableStateOf(customer.firstName) }
    var lastName by remember(customer) { mutableStateOf(customer.lastName) }
    var phone by remember(customer) { mutableStateOf(customer.phone) }
    var birthDate by remember(customer) { mutableStateOf(customer.birthDate.orEmpty()) }
    var preferences by remember(customer) { mutableStateOf(customer.preferences.orEmpty()) }
    var notes by remember(customer) { mutableStateOf(customer.notes) }

    var loyaltyDeltaText by remember { mutableStateOf("10") }
    var loyaltyReason by remember { mutableStateOf("") }
    var showPasswordDelete by remember { mutableStateOf(false) }

    val customerApts = remember(state.appointments, customer.id) {
        state.appointments
            .filter { it.customerId == customer.id }
            .sortedWith(compareByDescending<Appointment> { it.date }.thenByDescending { it.startTime })
    }
    val finishedApts = remember(customerApts) {
        customerApts.filter { it.statusEnum() == AppointmentStatus.ZAVRSENO }
    }
    val totalSpent = remember(finishedApts) { finishedApts.sumOf { it.effectiveFinalAmountBam() } }
    val formulaCount = remember(customerApts) { customerApts.sumOf { it.effectiveFormulas().size } }
    val recommendedNextDate = remember(customerApts) {
        customerApts.firstOrNull { !it.nextVisitSuggestedDate.isNullOrBlank() }?.nextVisitSuggestedDate
            ?: SalonFormatters.addDaysIso(SalonFormatters.todayIso(), 28)
    }
    val threshold = state.settings.loyaltySettings.rewardThresholdPoints.coerceAtLeast(1.0)
    val rewardReady = state.settings.loyaltySettings.enabled && customer.loyaltyPoints >= threshold

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(SalonIvory)
    ) {
        item {
            ModuleHeaderBar(
                title = customer.fullName.ifBlank { "Karton klijentice" },
                subtitle = "Prva posjeta: ${SalonFormatters.formatDateDMY(customer.firstVisitDate).ifBlank { "—" }}",
                onBack = onBack,
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { isEditing = !isEditing },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (isEditing) "Otkaži" else "Uredi", maxLines = 1, softWrap = false)
                        }
                        if (state.isOwner) {
                            OutlinedButton(
                                onClick = { showPasswordDelete = true },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Obriši", tint = SalonCharcoal, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { SalonMessaging.launchPhoneDialer(context, customer.phone) },
                    colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Pozovi", maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = { onOpenMessageForCustomer(customer, MessageTemplateType.NAREDNA_POSJETA) },
                    colors = ButtonDefaults.buttonColors(containerColor = SalonGoldButton, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Message, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Poruka", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = { onBookNextForCustomer(customer, recommendedNextDate) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Zakaži", maxLines = 1, softWrap = false)
                }
            }
        }

        if (isEditing) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonCard),
                    border = BorderStroke(1.dp, SalonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Uređivanje podataka", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = firstName,
                                onValueChange = { firstName = it },
                                label = { Text("Ime") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = lastName,
                                onValueChange = { lastName = it },
                                label = { Text("Prezime") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Telefon") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = birthDate,
                            onValueChange = { birthDate = it },
                            label = { Text("Datum rođenja (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = preferences,
                            onValueChange = { preferences = it },
                            label = { Text("Preferencije (kosa, alergije, stil)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Napomene") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val patch = mutableMapOf<String, Any>(
                                    "firstName" to firstName.trim().ifBlank { "Klijent" },
                                    "lastName" to lastName.trim(),
                                    "phone" to phone.trim().ifBlank { "Bez broja" },
                                    "notes" to notes.trim()
                                )
                                if (preferences.trim().isNotEmpty()) patch["preferences"] = preferences.trim()
                                if (birthDate.trim().length == 10) patch["birthDate"] = birthDate.trim()
                                onUpdateCustomerFields(customer.id, patch)
                                isEditing = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal, contentColor = SalonGoldBright),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Sačuvaj izmjene kartona")
                        }
                    }
                }
            }
        } else {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonCard),
                    border = BorderStroke(1.dp, SalonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Telefon: ${customer.phone.ifBlank { "—" }}", style = MaterialTheme.typography.bodyMedium)
                        customer.birthDate?.takeIf { it.isNotBlank() }?.let { bd ->
                            val badge = if (isBirthdayNearOrToday(customer)) " · Rođendanski popust aktivan" else ""
                            Text(
                                text = "Rođendan: ${SalonFormatters.formatDateDMY(bd)}$badge",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (badge.isNotBlank()) SalonGoldDeep else SalonTaupe
                            )
                        }
                        customer.preferences?.takeIf { it.isNotBlank() }?.let {
                            Text("Preferencije: $it", style = MaterialTheme.typography.bodySmall, color = SalonCharcoal)
                        }
                        if (customer.notes.isNotBlank()) {
                            Text("Napomena: ${customer.notes}", style = MaterialTheme.typography.bodySmall, color = SalonTaupe)
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiMetricCard(
                        title = "Završene posjete",
                        value = finishedApts.size.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Ukupno",
                        value = SalonFormatters.formatBam(totalSpent),
                        accentColor = SalonGoldDeep,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiMetricCard(
                        title = "Sačuvane formule",
                        value = formulaCount.toString(),
                        accentColor = SalonCharcoal,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Bodovi lojalnosti",
                        value = "${customer.loyaltyPoints.toInt()} bod.",
                        subtitle = if (rewardReady) "Kvota ispunjena!" else "Prag: ${threshold.toInt()}",
                        containerColor = if (rewardReady) SalonGoldSoft else SalonCard,
                        borderColor = if (rewardReady) SalonGold else SalonBorder,
                        accentColor = if (rewardReady) SalonGoldDeep else SalonCharcoal,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (state.isOwner && state.settings.loyaltySettings.enabled) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonCard),
                    border = BorderStroke(1.dp, SalonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Ručna korekcija bodova (vlasnica)", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = loyaltyDeltaText,
                                onValueChange = { loyaltyDeltaText = it },
                                label = { Text("Bodovi") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.width(100.dp)
                            )
                            OutlinedTextField(
                                value = loyaltyReason,
                                onValueChange = { loyaltyReason = it },
                                label = { Text("Razlog korekcije") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val pts = kotlin.math.abs(parseDecimalInput(loyaltyDeltaText, 10.0))
                                    if (pts > 0.0) {
                                        onAdjustLoyaltyPoints(
                                            customer,
                                            pts,
                                            loyaltyReason.ifBlank { "Dodatni bodovi lojalnosti" }
                                        )
                                        loyaltyReason = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SalonGreen, contentColor = Color.White),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("+ Dodaj bodove", maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = {
                                    val pts = kotlin.math.abs(parseDecimalInput(loyaltyDeltaText, 10.0))
                                    if (pts > 0.0) {
                                        onAdjustLoyaltyPoints(
                                            customer,
                                            -pts,
                                            loyaltyReason.ifBlank { "Iskorištena nagrada / popust" }
                                        )
                                        loyaltyReason = ""
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("- Umanji", maxLines = 1, softWrap = false)
                            }
                        }

                        if (customer.loyaltyAdjustments.isNotEmpty()) {
                            HorizontalDivider(color = SalonBorder)
                            customer.loyaltyAdjustments.take(5).forEach { adj ->
                                val sign = if (adj.delta >= 0) "+" else ""
                                Text(
                                    text = "${SalonFormatters.formatDateDMY(adj.date)}: $sign${adj.delta.toInt()} bod. — ${adj.reason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SalonTaupe
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("Istorija tretmana i formula boja (${customerApts.size})", style = MaterialTheme.typography.titleMedium)
        }

        items(customerApts, key = { it.id }) { apt ->
            val formulas = apt.effectiveFormulas()
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SalonCard),
                border = BorderStroke(1.dp, SalonBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectAppointment(apt) }
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${SalonFormatters.formatDateDMY(apt.date)} u ${apt.startTime} · ${apt.employeeName}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        StatusBadge(apt.statusEnum())
                    }
                    Text(
                        text = "${apt.effectiveServicesLabel()} · ${SalonFormatters.formatBam(apt.effectiveFinalAmountBam())}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = SalonCharcoal
                    )
                    formulas.forEachIndexed { idx, f ->
                        Surface(
                            color = SalonStoneBg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                val header = listOfNotNull(
                                    "Formula ${idx + 1}",
                                    f.treatmentType.takeIf { it.isNotBlank() },
                                    f.dyeBrand.takeIf { it.isNotBlank() },
                                    f.colorCode.takeIf { it.isNotBlank() }
                                ).joinToString(" · ")
                                Text(header, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                val recipe = listOfNotNull(
                                    f.colorFormula.takeIf { it.isNotBlank() },
                                    f.developerStrength.takeIf { it.isNotBlank() }?.let { "Hidrogen: $it" },
                                    f.mixingRatio.takeIf { it.isNotBlank() }?.let { "Omjer: $it" },
                                    f.processingTimeMinutes.takeIf { it.isNotBlank() }?.let { "$it min" }
                                ).joinToString(" · ")
                                if (recipe.isNotBlank()) {
                                    Text(recipe, style = MaterialTheme.typography.bodySmall, color = SalonCharcoal)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPasswordDelete) {
        PasswordConfirmDialog(
            title = "Trajno brisanje klijentice",
            description = "Unesite lozinku naloga kako biste trajno obrisali klijenticu ${customer.fullName}.",
            confirmLabel = "Trajno obriši",
            extraCheckboxLabel = "Obriši i sve njene termine (${customerApts.size})",
            onDismiss = { showPasswordDelete = false },
            onConfirmWithPassword = { password, deleteLinked, onError, onSuccess ->
                onVerifyActionPassword(
                    password,
                    {
                        onDeleteCustomer(customer.id, deleteLinked)
                        onSuccess()
                    },
                    onError
                )
            }
        )
    }
}

@Composable
private fun AddCustomerDialog(
    existingCustomers: List<Customer>,
    onDismiss: () -> Unit,
    onSave: (Customer) -> Unit
) {
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var birthDate by remember { mutableStateOf("") }
    var preferences by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val duplicateMatch = remember(phone, existingCustomers) {
        val norm = SalonFormatters.normalizePhoneDigits(phone)
        if (norm.length < 6) null
        else existingCustomers.firstOrNull { SalonFormatters.normalizePhoneDigits(it.phone) == norm }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SalonCard,
        title = { Text("Nova klijentica", color = SalonCharcoal) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = firstName,
                    onValueChange = { firstName = it },
                    label = { Text("Ime *") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = lastName,
                    onValueChange = { lastName = it },
                    label = { Text("Prezime") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Telefon (opcionalno)") },
                    singleLine = true
                )
                duplicateMatch?.let { dup ->
                    Surface(color = SalonGoldSoft, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, SalonGoldBorder)) {
                        Text(
                            text = "Napomena: Ovaj broj već pripada klijentici ${dup.fullName}.",
                            color = SalonGoldDeep,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = birthDate,
                    onValueChange = { birthDate = it },
                    label = { Text("Datum rođenja (YYYY-MM-DD)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = preferences,
                    onValueChange = { preferences = it },
                    label = { Text("Preferencije") }
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Napomena") }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (firstName.isNotBlank()) {
                        onSave(
                            Customer(
                                firstName = firstName.trim(),
                                lastName = lastName.trim(),
                                phone = phone.trim().ifBlank { "Bez broja" },
                                birthDate = birthDate.trim().takeIf { it.length == 10 },
                                preferences = preferences.trim().takeIf { it.isNotBlank() },
                                notes = notes.trim(),
                                firstVisitDate = SalonFormatters.todayIso()
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal, contentColor = SalonGoldBright)
            ) {
                Text("Sačuvaj")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Otkaži", color = SalonCharcoal) }
        }
    )
}

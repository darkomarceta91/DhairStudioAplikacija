package ba.dhairstudio.salonmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ba.dhairstudio.salonmanager.R
import ba.dhairstudio.salonmanager.data.model.Appointment
import ba.dhairstudio.salonmanager.data.model.AppointmentStatus
import ba.dhairstudio.salonmanager.ui.theme.*
import ba.dhairstudio.salonmanager.utils.MessageTemplateType
import ba.dhairstudio.salonmanager.utils.SalonFormatters
import ba.dhairstudio.salonmanager.utils.SalonMessaging
import ba.dhairstudio.salonmanager.utils.TimelineGap
import ba.dhairstudio.salonmanager.viewmodel.SalonUiState
import kotlinx.coroutines.delay

@Composable
fun SignInScreen(
    state: SalonUiState,
    onGoogleSignIn: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SalonIvory)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = SalonCard),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            border = BorderStroke(1.dp, SalonBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 200.dp, height = 128.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(SalonIvory)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.dhair_logo),
                        contentDescription = "D'Hair Studio logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Text(
                    "Banja Luka · Salon Manager",
                    color = SalonGold,
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    "Dobrodošli u D’Hair Studio",
                    style = MaterialTheme.typography.headlineLarge,
                    textAlign = TextAlign.Center
                )
                Text(
                    "Prijavite se putem Google naloga za sinhronizaciju termina, klijentica, formula boja i nativnih Android podsjetnika.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )

                state.authError?.let { errorMsg ->
                    Surface(
                        color = SalonRedSoft,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMsg,
                            color = SalonRedText,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Button(
                    onClick = onGoogleSignIn,
                    enabled = !state.isSigningIn,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    if (state.isSigningIn) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Prijavljivanje...")
                    } else {
                        Text("Prijavi se sa Google nalogom", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private sealed class TodayTimelineItem {
    abstract val sortMinutes: Int

    data class AptItem(override val sortMinutes: Int, val appointment: Appointment) : TodayTimelineItem()
    data class GapItem(override val sortMinutes: Int, val gap: TimelineGap) : TodayTimelineItem()
}

@Composable
fun TodayScreen(
    state: SalonUiState,
    todayIso: String,
    onSelectAppointment: (Appointment) -> Unit,
    onEditAppointment: (Appointment) -> Unit,
    onStartTreatment: (Appointment) -> Unit,
    onCheckoutAppointment: (Appointment) -> Unit,
    onOpenCustomerProfile: (String) -> Unit,
    onOpenReminderMessage: (Appointment, MessageTemplateType) -> Unit,
    onAddAppointmentWithPrefill: (dateIso: String, startTime: String, employeeId: String?) -> Unit,
    onOpenRemindersScreen: () -> Unit,
    onOpenMessagesScreen: () -> Unit
) {
    val context = LocalContext.current
    var employeeFilter by remember { mutableStateOf("all") }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val nowHHMM = remember(nowMillis) { SalonFormatters.currentTimeHHMM() }
    val salonOpenState = remember(state.settings, nowMillis) {
        SalonFormatters.isSalonOpenNow(state.settings)
    }

    val todaysAll = remember(state.appointments, todayIso, employeeFilter) {
        state.appointments
            .filter { it.date == todayIso }
            .filter { employeeFilter == "all" || it.employeeId == employeeFilter }
            .sortedBy { SalonFormatters.timeToMinutes(it.startTime) }
    }

    val activeToday = remember(todaysAll) { todaysAll.filter { it.statusEnum().isActive() } }
    val finishedCount = remember(todaysAll) {
        todaysAll.count { it.statusEnum() == AppointmentStatus.ZAVRSENO }
    }
    val inProgressCount = remember(todaysAll) {
        todaysAll.count { it.statusEnum() == AppointmentStatus.U_TOKU }
    }
    val todayRevenue = remember(todaysAll) {
        todaysAll
            .filter { it.statusEnum() == AppointmentStatus.ZAVRSENO }
            .sumOf { it.effectivePaidAmountBam() }
    }

    val nextClient = remember(state.appointments, todayIso, nowHHMM, employeeFilter) {
        SalonFormatters.findNextClientAppointment(
            appointments = state.appointments,
            todayIso = todayIso,
            nowHHMM = nowHHMM,
            employeeFilter = employeeFilter
        )
    }

    val timelineItems = remember(todaysAll, state.settings, state.employees, employeeFilter, nextClient) {
        val empObj = if (employeeFilter != "all") {
            state.employees.firstOrNull { it.id == employeeFilter }
        } else {
            null
        }
        val schedule = SalonFormatters.getEffectiveSchedule(todayIso, state.settings, empObj)
        val gaps = SalonFormatters.computeFreeGapsForDay(todaysAll, schedule, minGapMinutes = 30)

        val merged = mutableListOf<TodayTimelineItem>()
        todaysAll
            .filter { it.id != nextClient?.id }
            .forEach { apt ->
                merged.add(TodayTimelineItem.AptItem(SalonFormatters.timeToMinutes(apt.startTime), apt))
            }
        gaps.forEach { gap ->
            merged.add(TodayTimelineItem.GapItem(SalonFormatters.timeToMinutes(gap.startTime), gap))
        }
        merged.sortedBy { item: TodayTimelineItem -> item.sortMinutes }
    }

    val activeEmployees = remember(state.employees) { state.employees.filter { it.active } }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(SalonIvory)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.dhair_logo),
                        contentDescription = "D'Hair Studio",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Column {
                        Text(
                            text = "Danas u salonu",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = SalonFormatters.formatLongDate(todayIso),
                            style = MaterialTheme.typography.bodySmall,
                            color = SalonTaupe
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onOpenMessagesScreen) {
                        Icon(Icons.Default.Message, contentDescription = "Poruke", tint = SalonCharcoal)
                    }
                    IconButton(onClick = onOpenRemindersScreen) {
                        BadgedBox(
                            badge = {
                                if (!state.reminderPermissions.allGranted) {
                                    Badge(containerColor = SalonBlush)
                                }
                            }
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = "Podsjetnici", tint = SalonCharcoal)
                        }
                    }
                }
            }
        }

        item {
            Surface(
                color = if (salonOpenState.open) SalonGreenSoft else SalonAmberSoft,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    1.dp,
                    if (salonOpenState.open) SalonGreen.copy(alpha = 0.25f) else SalonGold.copy(alpha = 0.35f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (salonOpenState.open) SalonGreen else SalonAmberText)
                        )
                        Text(
                            text = salonOpenState.detail,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (salonOpenState.open) SalonGreen else SalonAmberText
                        )
                    }
                    state.currentUser?.let { user ->
                        Text(
                            text = user.name.split(" ").firstOrNull().orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = SalonTaupe
                        )
                    }
                }
            }
        }

        if (activeEmployees.isNotEmpty()) {
            item {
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

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KpiMetricCard(
                        title = "Aktivni termini",
                        value = activeToday.size.toString(),
                        subtitle = "Ukupno danas: ${todaysAll.size}",
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Završeni",
                        value = finishedCount.toString(),
                        subtitle = if (inProgressCount > 0) "U toku: $inProgressCount" else "Naplaćeno",
                        accentColor = SalonGreen,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KpiMetricCard(
                        title = "Tretmani u toku",
                        value = inProgressCount.toString(),
                        accentColor = SalonAmberText,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Današnji promet",
                        value = SalonFormatters.formatBam(todayRevenue),
                        accentColor = SalonBlush,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (nextClient != null) {
            item {
                val emp = state.employees.firstOrNull { it.id == nextClient.employeeId }
                val elapsedMinutes = if (nextClient.statusEnum() == AppointmentStatus.U_TOKU && nextClient.actualStartTimestamp != null) {
                    ((nowMillis - nextClient.actualStartTimestamp) / 60_000L).coerceAtLeast(0L).toInt()
                } else {
                    null
                }
                val endMin = SalonFormatters.timeToMinutes(nextClient.startTime) + nextClient.durationMinutes

                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonCharcoal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectAppointment(nextClient) }
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (nextClient.statusEnum() == AppointmentStatus.U_TOKU) {
                                    "TRETMAN U TOKU"
                                } else {
                                    "SLJEDEĆA KLIJENTICA"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = SalonGold,
                                fontWeight = FontWeight.Bold
                            )
                            StatusBadge(nextClient.statusEnum())
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EmployeeAvatar(employee = emp, size = 48.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = nextClient.customerName.ifBlank { "Klijentica" },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                                Text(
                                    text = "${nextClient.startTime}–${SalonFormatters.minutesToTime(endMin)} · ${nextClient.effectiveServicesLabel()}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SalonCream
                                )
                                Text(
                                    text = "Frizerka: ${nextClient.employeeName} · ${SalonFormatters.formatBam(nextClient.effectiveFinalAmountBam())}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SalonGold
                                )
                            }
                        }

                        if (elapsedMinutes != null) {
                            Surface(
                                color = Color.White.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "Trajanje uživo: $elapsedMinutes min (počelo u ${nextClient.actualStartTime ?: nextClient.startTime})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SalonAmberSoft,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (nextClient.statusEnum() == AppointmentStatus.ZAKAZANO ||
                                nextClient.statusEnum() == AppointmentStatus.POTVRDJENO
                            ) {
                                Button(
                                    onClick = { onStartTreatment(nextClient) },
                                    colors = ButtonDefaults.buttonColors(containerColor = SalonBlush),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Započni")
                                }
                            }
                            Button(
                                onClick = { onCheckoutAppointment(nextClient) },
                                colors = ButtonDefaults.buttonColors(containerColor = SalonGold),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Naplati")
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onOpenCustomerProfile(nextClient.customerId) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Karton")
                            }
                            OutlinedButton(
                                onClick = { SalonMessaging.launchPhoneDialer(context, nextClient.customerPhone) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Pozovi")
                            }
                            OutlinedButton(
                                onClick = { onOpenReminderMessage(nextClient, MessageTemplateType.PODSJETNIK) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Poruka")
                            }
                            OutlinedButton(
                                onClick = { onEditAppointment(nextClient) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Izmijeni")
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Raspored i slobodni blokovi",
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = {
                    onAddAppointmentWithPrefill(
                        todayIso,
                        "10:00",
                        employeeFilter.takeIf { it != "all" }
                    )
                }) {
                    Text("+ Novi termin")
                }
            }
        }

        if (timelineItems.isEmpty() && nextClient == null) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonCard),
                    border = BorderStroke(1.dp, SalonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Nema zakazanih termina za danas.", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Pritisnite + da zakažete novi termin u kalendaru salona.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SalonTaupe,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(timelineItems) { item ->
                when (item) {
                    is TodayTimelineItem.AptItem -> {
                        val apt = item.appointment
                        val emp = state.employees.firstOrNull { it.id == apt.employeeId }
                        val endMin = SalonFormatters.timeToMinutes(apt.startTime) + apt.durationMinutes
                        val debt = apt.effectiveDebtAmountBam()
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = SalonCard),
                            border = BorderStroke(1.dp, SalonBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectAppointment(apt) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.width(56.dp)
                                ) {
                                    Text(
                                        text = apt.startTime,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = SalonBlush
                                    )
                                    Text(
                                        text = SalonFormatters.minutesToTime(endMin),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SalonTaupe
                                    )
                                }
                                EmployeeAvatar(employee = emp, size = 38.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = apt.customerName.ifBlank { "Klijentica" },
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${apt.effectiveServicesLabel()} · ${apt.employeeName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SalonTaupe,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(top = 4.dp)
                                    ) {
                                        StatusBadge(apt.statusEnum())
                                        if (apt.statusEnum() == AppointmentStatus.ZAVRSENO) {
                                            PaymentBadge(apt.effectivePaymentStatus(), debt)
                                        }
                                    }
                                }
                                Text(
                                    text = SalonFormatters.formatBam(apt.effectiveFinalAmountBam()),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    is TodayTimelineItem.GapItem -> {
                        val gap = item.gap
                        Surface(
                            color = SalonCream.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SalonBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onAddAppointmentWithPrefill(
                                        todayIso,
                                        gap.startTime,
                                        employeeFilter.takeIf { it != "all" }
                                    )
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Slobodan termin: ${gap.startTime} – ${gap.endTime}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SalonGreen
                                    )
                                    Text(
                                        text = "Trajanje bloka: ${SalonFormatters.formatDuration(gap.durationMinutes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SalonTaupe
                                    )
                                }
                                Text(
                                    text = "+ Zakaži",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SalonBlush,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

package ba.dhairstudio.salonmanager.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ba.dhairstudio.salonmanager.R
import ba.dhairstudio.salonmanager.data.model.Appointment
import ba.dhairstudio.salonmanager.data.model.AppointmentStatus
import ba.dhairstudio.salonmanager.ui.theme.*
import ba.dhairstudio.salonmanager.utils.MessageTemplateType
import ba.dhairstudio.salonmanager.utils.SalonFormatters
import ba.dhairstudio.salonmanager.utils.SalonMessaging
import ba.dhairstudio.salonmanager.viewmodel.SalonUiState
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    state: SalonUiState,
    todayIso: String,
    onSelectAppointment: (Appointment) -> Unit,
    onEditAppointment: (Appointment) -> Unit,
    onUpdateStatus: (String, AppointmentStatus) -> Unit,
    onRedeemLoyaltyReward: (String) -> Unit,
    onOpenCustomerProfile: (String) -> Unit,
    onOpenReminderMessage: (Appointment, MessageTemplateType) -> Unit,
    onAddAppointmentWithPrefill: (dateIso: String, startTime: String, employeeId: String?) -> Unit,
    onOpenRemindersScreen: () -> Unit,
    onOpenMessagesScreen: () -> Unit,
    onToggleNotifications: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var employeeFilter by remember { mutableStateOf("all") }
    var plannerDate by remember(todayIso) { mutableStateOf(todayIso) }
    var expandedIds by remember { mutableStateOf(emptySet<String>()) }
    var confirmFinishApt by remember { mutableStateOf<Appointment?>(null) }
    var confirmCancelApt by remember { mutableStateOf<Appointment?>(null) }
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

    val tomorrowIso = remember(todayIso) { SalonFormatters.addDaysIso(todayIso, 1) }
    val dayAfterIso = remember(todayIso) { SalonFormatters.addDaysIso(todayIso, 2) }
    val activeEmployees = remember(state.employees) { state.employees.filter { it.active } }

    val todaysAppointments = remember(state.appointments, todayIso, employeeFilter) {
        state.appointments
            .filter { it.date == todayIso }
            .filter { employeeFilter == "all" || it.employeeId == employeeFilter }
            .filter {
                val st = it.statusEnum()
                st != AppointmentStatus.OTKAZANO && st != AppointmentStatus.NIJE_DOSAO
            }
            .sortedBy { SalonFormatters.timeToMinutes(it.startTime) }
    }

    val upcomingToday = remember(todaysAppointments) {
        todaysAppointments.filter { it.statusEnum() != AppointmentStatus.ZAVRSENO }
    }
    val finishedTodayCount = remember(todaysAppointments) {
        todaysAppointments.count { it.statusEnum() == AppointmentStatus.ZAVRSENO }
    }
    val nextClient = remember(state.appointments, todayIso, nowHHMM, employeeFilter) {
        SalonFormatters.findNextClientAppointment(
            appointments = state.appointments,
            todayIso = todayIso,
            nowHHMM = nowHHMM,
            employeeFilter = employeeFilter
        )
    }

    val todayPlannerEmp = remember(activeEmployees, employeeFilter) {
        if (employeeFilter != "all") activeEmployees.firstOrNull { it.id == employeeFilter }
        else activeEmployees.firstOrNull()
    }

    val todayFreeSlotsCount = remember(state.appointments, todayIso, todayPlannerEmp, state.settings) {
        SalonFormatters.getDaySlotStatuses(
            appointments = state.appointments,
            date = todayIso,
            employee = todayPlannerEmp,
            durationMinutes = 30,
            settings = state.settings
        ).count { it.conflict == null && !it.isBreak }
    }

    val plannerDayApts = remember(state.appointments, plannerDate, employeeFilter) {
        state.appointments
            .filter { it.date == plannerDate }
            .filter { employeeFilter == "all" || it.employeeId == employeeFilter }
            .sortedBy { SalonFormatters.timeToMinutes(it.startTime) }
    }
    val plannerSchedule = remember(plannerDate, state.settings, todayPlannerEmp) {
        SalonFormatters.getEffectiveSchedule(plannerDate, state.settings, todayPlannerEmp)
    }
    val plannerGaps = remember(plannerDayApts, plannerSchedule) {
        SalonFormatters.computeFreeGapsForDay(plannerDayApts, plannerSchedule, minGapMinutes = 30)
    }
    val plannerSlots = remember(state.appointments, plannerDate, todayPlannerEmp, state.settings) {
        SalonFormatters.getDaySlotStatuses(
            appointments = state.appointments,
            date = plannerDate,
            employee = todayPlannerEmp,
            durationMinutes = state.settings.slotIntervalMinutes,
            settings = state.settings
        )
    }

    val dueReminderApt = remember(upcomingToday, nowHHMM, state.notificationsEnabled, state.reminderMinutesBefore) {
        if (!state.notificationsEnabled) null
        else {
            val nowMin = SalonFormatters.timeToMinutes(nowHHMM)
            upcomingToday.firstOrNull { apt ->
                val alreadyLogged = !apt.reminderLog?.selectedChannel.isNullOrBlank()
                val diff = SalonFormatters.timeToMinutes(apt.startTime) - nowMin
                !alreadyLogged && diff in 1..state.reminderMinutesBefore
            }
        }
    }

    val loyaltyCfg = state.settings.loyaltySettings
    val loyaltyThreshold = loyaltyCfg.rewardThresholdPoints.coerceAtLeast(1.0)
    val loyaltyDiscountPct = loyaltyCfg.rewardDiscountPercent.coerceAtLeast(0.0).toInt()

    val firstName = remember(state.currentUser?.name) {
        val raw = state.currentUser?.name?.trim().orEmpty()
        raw.split(Regex("\\s+")).firstOrNull()?.takeIf { it.isNotBlank() } ?: "Dragana"
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(SalonIvory)
    ) {
        // 1. Hero Section
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(HeroCardGradient)
            ) {
                Surface(
                    color = Color.Transparent,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, SalonGold.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.dhair_logo),
                                    contentDescription = "D'Hair Studio",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${SalonFormatters.formatLongDate(todayIso)} · $nowHHMM",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = SalonTaupe
                                    )
                                    Text(
                                        text = "Dobrodošla, $firstName",
                                        style = MaterialTheme.typography.headlineLarge.copy(
                                            fontSize = 24.sp,
                                            lineHeight = 30.sp
                                        ),
                                        color = SalonCharcoal
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(if (salonOpenState.open) SalonGreen else SalonGoldButton)
                                        )
                                        Text(
                                            text = salonOpenState.detail,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (salonOpenState.open) SalonGreen else SalonGoldDeep,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(onClick = onOpenMessagesScreen) {
                                    Icon(Icons.Default.Message, contentDescription = "Poruke", tint = SalonCharcoal)
                                }
                                IconButton(onClick = onOpenRemindersScreen) {
                                    BadgedBox(
                                        badge = {
                                            if (!state.reminderPermissions.allGranted) {
                                                Badge(containerColor = SalonGoldButton)
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.Notifications, contentDescription = "Podsjetnici", tint = SalonCharcoal)
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = {
                                onAddAppointmentWithPrefill(
                                    todayIso,
                                    "10:00",
                                    employeeFilter.takeIf { it != "all" }
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SalonCharcoal,
                                contentColor = SalonGoldBright
                            ),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SalonGold.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Novi termin",
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            KpiMetricCard(
                                title = "Danas",
                                value = upcomingToday.size.toString(),
                                subtitle = if (finishedTodayCount > 0) "Završeno: $finishedTodayCount" else "Aktivno",
                                containerColor = SalonCard,
                                borderColor = SalonBorder,
                                accentColor = SalonCharcoal,
                                modifier = Modifier.weight(1f)
                            )
                            KpiMetricCard(
                                title = "Sljedeći",
                                value = nextClient?.startTime ?: "—",
                                subtitle = nextClient?.customerName?.split(" ")?.firstOrNull() ?: "Nema uskoro",
                                containerColor = SalonCharcoal,
                                titleColor = SalonGoldBright,
                                accentColor = Color.White,
                                borderColor = SalonGold.copy(alpha = 0.4f),
                                modifier = Modifier.weight(1f)
                            )
                            KpiMetricCard(
                                title = "Slobodno",
                                value = todayFreeSlotsCount.toString(),
                                subtitle = "termina danas",
                                containerColor = SalonGoldSoft,
                                titleColor = SalonGoldDeep,
                                accentColor = SalonCharcoal,
                                borderColor = SalonGoldBorder,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Reminder 1h banner when due
        dueReminderApt?.let { apt ->
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonGoldLight),
                    border = BorderStroke(1.5.dp, SalonGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = SalonGoldSoft,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SalonGoldBorder),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = SalonGoldButton,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Podsjetnik pred termin (${apt.startTime})",
                                style = MaterialTheme.typography.titleSmall,
                                color = SalonCharcoal,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${apt.customerName} · ${apt.effectiveServicesLabel()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SalonTaupe
                            )
                        }
                        Button(
                            onClick = { onOpenReminderMessage(apt, MessageTemplateType.PODSJETNIK) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SalonCharcoal,
                                contentColor = SalonGoldBright
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("Pošalji", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // Employee filter if multiple active stylists
        if (activeEmployees.size > 1) {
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

        // 2. Section: "Ovo su sljedeći termini"
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ovo su sljedeći termini",
                        style = MaterialTheme.typography.titleLarge,
                        color = SalonCharcoal
                    )
                    Text(
                        text = "${todaysAppointments.size} danas",
                        style = MaterialTheme.typography.labelMedium,
                        color = SalonGoldDeep,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "Dodirni za detalje · prevuci desno (Gotovo) ili lijevo (Otkaži)",
                    style = MaterialTheme.typography.bodySmall,
                    color = SalonTaupe
                )
            }
        }

        if (todaysAppointments.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonCard),
                    border = BorderStroke(1.dp, SalonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Danas nema zakazanih termina.", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Odaberite slobodno vrijeme u planeru ispod ili dodajte novi termin.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SalonTaupe,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            itemsIndexed(todaysAppointments, key = { _, apt -> apt.id }) { idx, apt ->
                val st = apt.statusEnum()
                val isFinished = st == AppointmentStatus.ZAVRSENO
                val isNext = nextClient?.id == apt.id && !isFinished
                val isExpanded = apt.id in expandedIds
                val customer = state.customers.firstOrNull { it.id == apt.customerId }
                val hasLoyaltyDiscountApplied =
                    apt.discountBam > 0.0 && apt.note.contains("Popust lojalnosti", ignoreCase = true)
                val showLoyaltyHighlight = loyaltyCfg.enabled &&
                    customer != null &&
                    customer.loyaltyPoints >= loyaltyThreshold &&
                    !hasLoyaltyDiscountApplied &&
                    !isFinished
                val endTime = SalonFormatters.minutesToTime(
                    SalonFormatters.timeToMinutes(apt.startTime) + apt.durationMinutes
                )

                val dismissState = rememberSwipeToDismissBoxState(
                    confirmValueChange = { value ->
                        when (value) {
                            SwipeToDismissBoxValue.StartToEnd -> {
                                if (!isFinished) confirmFinishApt = apt
                                false
                            }
                            SwipeToDismissBoxValue.EndToStart -> {
                                if (!isFinished) confirmCancelApt = apt
                                false
                            }
                            SwipeToDismissBoxValue.Settled -> false
                        }
                    }
                )

                SwipeToDismissBox(
                    state = dismissState,
                    enableDismissFromStartToEnd = !isFinished,
                    enableDismissFromEndToStart = !isFinished,
                    backgroundContent = {
                        val dir = dismissState.dismissDirection
                        val bgColor = when (dir) {
                            SwipeToDismissBoxValue.StartToEnd -> SalonGreenSoft
                            SwipeToDismissBoxValue.EndToStart -> SalonCharcoal
                            SwipeToDismissBoxValue.Settled -> Color.Transparent
                        }
                        Surface(
                            color = bgColor,
                            shape = RoundedCornerShape(18.dp),
                            border = if (dir == SwipeToDismissBoxValue.EndToStart) {
                                BorderStroke(1.dp, SalonGold)
                            } else if (dir == SwipeToDismissBoxValue.StartToEnd) {
                                BorderStroke(1.dp, SalonGreen.copy(alpha = 0.4f))
                            } else null,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 20.dp),
                                horizontalArrangement = when (dir) {
                                    SwipeToDismissBoxValue.StartToEnd -> Arrangement.Start
                                    SwipeToDismissBoxValue.EndToStart -> Arrangement.End
                                    SwipeToDismissBoxValue.Settled -> Arrangement.Center
                                },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                when (dir) {
                                    SwipeToDismissBoxValue.StartToEnd -> {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = SalonGreen)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Završi termin",
                                            color = SalonGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    SwipeToDismissBoxValue.EndToStart -> {
                                        Text(
                                            text = "Otkaži termin",
                                            color = SalonGoldBright,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Icon(Icons.Default.Close, contentDescription = null, tint = SalonGoldBright)
                                    }
                                    SwipeToDismissBoxValue.Settled -> Unit
                                }
                            }
                        }
                    }
                ) {
                    val cardModifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .then(
                            if (showLoyaltyHighlight) Modifier.background(LoyaltyGoldGradient)
                            else Modifier.background(
                                if (isFinished) SalonStoneBg.copy(alpha = 0.85f) else SalonCard
                            )
                        )
                        .clickable {
                            expandedIds = if (isExpanded) expandedIds - apt.id else expandedIds + apt.id
                        }

                    Surface(
                        color = Color.Transparent,
                        shape = RoundedCornerShape(18.dp),
                        border = when {
                            showLoyaltyHighlight -> BorderStroke(2.dp, SalonGold)
                            isNext -> BorderStroke(1.5.dp, SalonGoldBorder)
                            else -> BorderStroke(1.dp, SalonBorder)
                        },
                        modifier = cardModifier
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Collapsed summary row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        if (isNext || idx == 0 && !isFinished) {
                                            Surface(
                                                color = SalonCharcoal,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "SLJEDEĆA",
                                                    color = SalonGoldBright,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        StatusBadge(st)
                                        if (showLoyaltyHighlight) {
                                            Surface(
                                                color = SalonGoldButton,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "KVOTA LOJALNOSTI (-$loyaltyDiscountPct%)",
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = apt.customerName.ifBlank { "Klijentica" },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SalonCharcoal,
                                        fontWeight = FontWeight.SemiBold
                                    )

                                    Text(
                                        text = "${apt.startTime}–$endTime · ${apt.effectiveServicesLabel()}",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = SalonTaupe,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = SalonFormatters.formatBam(apt.effectiveFinalAmountBam()),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = FontFamily.SansSerif,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = SalonGoldDeep,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = if (isExpanded) "Skupi" else "Proširi",
                                        tint = SalonTaupe,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            AnimatedVisibility(visible = isExpanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    HorizontalDivider(color = SalonBorder)

                                    if (showLoyaltyHighlight && customer != null) {
                                        Surface(
                                            color = SalonGoldSoft,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, SalonGold),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(
                                                        Icons.Default.Star,
                                                        contentDescription = null,
                                                        tint = SalonGoldButton,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Column {
                                                        Text(
                                                            text = "Osvojena nagrada (${customer.loyaltyPoints.toInt()} bod.)",
                                                            style = MaterialTheme.typography.labelLarge,
                                                            color = SalonGoldDeep
                                                        )
                                                        Text(
                                                            text = "Možete iskoristiti -$loyaltyDiscountPct% sada ili ostaviti za sljedeći put.",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = SalonCharcoal
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.width(8.dp))
                                                Button(
                                                    onClick = { onRedeemLoyaltyReward(apt.id) },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = SalonCharcoal,
                                                        contentColor = SalonGoldBright
                                                    ),
                                                    shape = RoundedCornerShape(10.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                                ) {
                                                    Text("Iskoristi", maxLines = 1, softWrap = false)
                                                }
                                            }
                                        }
                                    }

                                    Text(
                                        text = "Frizerka: ${apt.employeeName} · Trajanje: ${SalonFormatters.formatDuration(apt.durationMinutes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SalonTaupe
                                    )
                                    if (apt.note.isNotBlank()) {
                                        Text(
                                            text = "Napomena: ${apt.note}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SalonCharcoal
                                        )
                                    }

                                    if (!isFinished) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = { confirmFinishApt = apt },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = SalonGreen,
                                                    contentColor = Color.White
                                                ),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Gotovo", maxLines = 1, softWrap = false)
                                            }
                                            OutlinedButton(
                                                onClick = { confirmCancelApt = apt },
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(1.dp, SalonCharcoal.copy(alpha = 0.35f)),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Default.Close, contentDescription = null, tint = SalonCharcoal, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Otkaži", color = SalonCharcoal, maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { SalonMessaging.launchPhoneDialer(context, apt.customerPhone) },
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Pozovi", maxLines = 1, softWrap = false)
                                        }
                                        OutlinedButton(
                                            onClick = { onOpenReminderMessage(apt, MessageTemplateType.PODSJETNIK) },
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Default.Message, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Poruka", maxLines = 1, softWrap = false)
                                        }
                                        OutlinedButton(
                                            onClick = { onSelectAppointment(apt) },
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("Detalji", maxLines = 1, softWrap = false)
                                        }
                                        OutlinedButton(
                                            onClick = { onEditAppointment(apt) },
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("Izmijeni", maxLines = 1, softWrap = false)
                                        }
                                        OutlinedButton(
                                            onClick = { onOpenCustomerProfile(apt.customerId) },
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("Karton", maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Section: "Zakaži novi termin" & Quick Planner
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = SalonCard),
                border = BorderStroke(1.dp, SalonBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Zakaži novi termin",
                                style = MaterialTheme.typography.titleLarge,
                                color = SalonCharcoal
                            )
                            Text(
                                text = "Brzi planer slobodnih termina",
                                style = MaterialTheme.typography.bodySmall,
                                color = SalonTaupe
                            )
                        }
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = SalonGoldButton)
                    }

                    Button(
                        onClick = {
                            onAddAppointmentWithPrefill(
                                plannerDate,
                                "10:00",
                                todayPlannerEmp?.id
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SalonGoldButton,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Zakaži novi termin", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SalonChip(
                            label = "Danas",
                            selected = plannerDate == todayIso,
                            onClick = { plannerDate = todayIso }
                        )
                        SalonChip(
                            label = "Sutra",
                            selected = plannerDate == tomorrowIso,
                            onClick = { plannerDate = tomorrowIso }
                        )
                        SalonChip(
                            label = "Prekosutra",
                            selected = plannerDate == dayAfterIso,
                            onClick = { plannerDate = dayAfterIso }
                        )
                        SalonChip(
                            label = "←",
                            selected = false,
                            onClick = { plannerDate = SalonFormatters.addDaysIso(plannerDate, -1) }
                        )
                        SalonChip(
                            label = "→",
                            selected = false,
                            onClick = { plannerDate = SalonFormatters.addDaysIso(plannerDate, 1) }
                        )
                    }

                    Text(
                        text = "${SalonFormatters.formatLongDate(plannerDate)} · ${
                            if (plannerSchedule.enabled) "${plannerSchedule.start}–${plannerSchedule.end}"
                            else "Neradni dan"
                        }",
                        style = MaterialTheme.typography.labelMedium,
                        color = SalonGoldDeep,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (plannerGaps.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            plannerGaps.forEach { gap ->
                                Surface(
                                    color = SalonGoldSoft,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, SalonGoldBorder),
                                    modifier = Modifier.clickable {
                                        onAddAppointmentWithPrefill(
                                            plannerDate,
                                            gap.startTime,
                                            todayPlannerEmp?.id
                                        )
                                    }
                                ) {
                                    Text(
                                        text = "${gap.startTime}–${gap.endTime} (${SalonFormatters.formatDuration(gap.durationMinutes)})",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = SalonCharcoal,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (plannerSlots.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            plannerSlots.chunked(4).forEach { rowSlots ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rowSlots.forEach { slot ->
                                        val isTaken = slot.conflict != null
                                        val bg = if (isTaken) SalonCharcoal else SalonCard
                                        val fg = if (isTaken) SalonGoldBright else SalonCharcoal
                                        val border = if (isTaken) SalonGold.copy(alpha = 0.45f) else SalonBorder

                                        Surface(
                                            color = bg,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, border),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable {
                                                    if (slot.conflict != null) {
                                                        onSelectAppointment(slot.conflict)
                                                    } else {
                                                        onAddAppointmentWithPrefill(
                                                            plannerDate,
                                                            slot.time,
                                                            todayPlannerEmp?.id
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
                                                    style = MaterialTheme.typography.labelMedium.copy(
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

        // 4. Quick reminder toggle card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SalonCard),
                border = BorderStroke(1.dp, SalonBorder),
                modifier = Modifier.fillMaxWidth()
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
                            text = "Podsjetnik ${state.reminderMinutesBefore} min prije termina",
                            style = MaterialTheme.typography.titleSmall,
                            color = SalonCharcoal
                        )
                        Text(
                            text = "Obavijest za slanje poruke klijentici pred početak",
                            style = MaterialTheme.typography.bodySmall,
                            color = SalonTaupe
                        )
                    }
                    Switch(
                        checked = state.notificationsEnabled,
                        onCheckedChange = onToggleNotifications,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = SalonGoldButton
                        )
                    )
                }
            }
        }
    }

    // Confirm Finish Dialog
    confirmFinishApt?.let { apt ->
        AlertDialog(
            onDismissRequest = { confirmFinishApt = null },
            containerColor = SalonCard,
            title = { Text("Da li ste završili sa terminom?", color = SalonCharcoal) },
            text = {
                Text(
                    "Termin za ${apt.customerName} (${apt.startTime}) će biti označen kao završen, a preostalo vrijeme će se osloboditi.",
                    color = SalonBody
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateStatus(apt.id, AppointmentStatus.ZAVRSENO)
                        confirmFinishApt = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SalonGreen, contentColor = Color.White)
                ) {
                    Text("Da, završeno", maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmFinishApt = null }) {
                    Text("Odustani", color = SalonCharcoal)
                }
            }
        )
    }

    // Confirm Cancel Dialog
    confirmCancelApt?.let { apt ->
        AlertDialog(
            onDismissRequest = { confirmCancelApt = null },
            containerColor = SalonCard,
            title = { Text("Da li želite otkazati termin?", color = SalonCharcoal) },
            text = {
                Text(
                    "Termin za ${apt.customerName} (${apt.startTime}) će biti otkazan i slobodan za nove rezervacije.",
                    color = SalonBody
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateStatus(apt.id, AppointmentStatus.OTKAZANO)
                        confirmCancelApt = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal, contentColor = SalonGoldBright)
                ) {
                    Text("Da, otkaži", maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancelApt = null }) {
                    Text("Nazad", color = SalonCharcoal)
                }
            }
        )
    }
}

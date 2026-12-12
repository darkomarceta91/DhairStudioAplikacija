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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ba.dhairstudio.salonmanager.data.model.Appointment
import ba.dhairstudio.salonmanager.data.model.AppointmentStatus
import ba.dhairstudio.salonmanager.data.model.Customer
import ba.dhairstudio.salonmanager.data.model.MessagingChannel
import ba.dhairstudio.salonmanager.notifications.NotificationHelper
import ba.dhairstudio.salonmanager.ui.theme.*
import ba.dhairstudio.salonmanager.utils.ChannelLaunchOutcome
import ba.dhairstudio.salonmanager.utils.MessageTemplateType
import ba.dhairstudio.salonmanager.utils.SalonFormatters
import ba.dhairstudio.salonmanager.utils.SalonMessaging
import ba.dhairstudio.salonmanager.viewmodel.SalonUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderSendModalSheet(
    appointment: Appointment?,
    customer: Customer?,
    initialTemplate: MessageTemplateType,
    isAutoReminder: Boolean,
    reminderMinutesBefore: Int,
    onDismiss: () -> Unit,
    onLogChannelOpened: (String, MessagingChannel) -> Unit,
    onLogSkipped: (String) -> Unit
) {
    val context = LocalContext.current
    val resolvedName = appointment?.customerName?.ifBlank { null }
        ?: customer?.fullName?.ifBlank { null }
        ?: "Klijentica"
    val resolvedPhone = appointment?.customerPhone?.ifBlank { null }
        ?: customer?.phone.orEmpty()
    val resolvedDate = appointment?.date ?: SalonFormatters.todayIso()
    val resolvedTime = appointment?.startTime ?: "10:00"
    val resolvedServices = appointment?.effectiveServicesLabel()?.ifBlank { null } ?: "Frizerska usluga"
    val resolvedSuggestedDate = appointment?.nextVisitSuggestedDate

    var selectedTemplate by remember(appointment?.id, customer?.id, initialTemplate) {
        mutableStateOf(initialTemplate)
    }
    var messageBody by remember(appointment?.id, customer?.id, initialTemplate) {
        mutableStateOf(
            if (appointment != null) {
                SalonMessaging.buildAppointmentMessage(initialTemplate, appointment)
            } else {
                SalonMessaging.buildFormalSalonMessage(
                    type = initialTemplate,
                    customerName = resolvedName,
                    dateIso = resolvedDate,
                    startTime = resolvedTime,
                    serviceNames = resolvedServices,
                    suggestedDate = resolvedSuggestedDate
                )
            }
        )
    }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var unavailableChannelDialog by remember { mutableStateOf<ChannelLaunchOutcome.AppUnavailable?>(null) }

    fun applyTemplate(type: MessageTemplateType) {
        selectedTemplate = type
        messageBody = if (appointment != null) {
            SalonMessaging.buildAppointmentMessage(type, appointment)
        } else {
            SalonMessaging.buildFormalSalonMessage(
                type = type,
                customerName = resolvedName,
                dateIso = resolvedDate,
                startTime = resolvedTime,
                serviceNames = resolvedServices,
                suggestedDate = resolvedSuggestedDate
            )
        }
    }

    fun launchChannel(channel: MessagingChannel) {
        val outcome = SalonMessaging.launchMessagingChannel(
            context = context,
            channel = channel,
            phone = resolvedPhone,
            messageText = messageBody
        )
        when (outcome) {
            is ChannelLaunchOutcome.Opened -> {
                feedbackMessage = outcome.infoMessage
                appointment?.id?.takeIf { it.isNotBlank() }?.let { aptId ->
                    onLogChannelOpened(aptId, channel)
                }
            }
            is ChannelLaunchOutcome.AppUnavailable -> {
                unavailableChannelDialog = outcome
            }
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isAutoReminder) {
                            "Podsjetnik $reminderMinutesBefore min prije termina"
                        } else {
                            "Slanje poruke klijentici"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = SalonCharcoal
                    )
                    Text(
                        text = if (appointment != null) {
                            "$resolvedName · ${SalonFormatters.formatDateDMY(resolvedDate)} u $resolvedTime · $resolvedServices"
                        } else {
                            "$resolvedName · ${resolvedPhone.ifBlank { "Broj nije unesen" }}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SalonTaupe
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Zatvori", tint = SalonCharcoal)
                }
            }

            if (isAutoReminder) {
                Surface(
                    color = SalonGoldSoft,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SalonGoldBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = SalonGoldButton
                        )
                        Text(
                            text = "Termin uskoro počinje! Odaberite kanal ispod kako biste otvorili pripremljenu poruku i potvrdili slanje.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SalonCharcoal
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Vrsta poruke",
                    style = MaterialTheme.typography.labelLarge,
                    color = SalonCharcoal
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MessageTemplateType.entries.forEach { tpl ->
                        SalonChip(
                            label = tpl.label,
                            selected = selectedTemplate == tpl,
                            onClick = { applyTemplate(tpl) }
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Broj telefona", style = MaterialTheme.typography.labelSmall, color = SalonTaupe)
                        Text(
                            text = resolvedPhone.ifBlank { "Broj nije upisan" },
                            style = MaterialTheme.typography.titleMedium,
                            color = SalonCharcoal
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (resolvedPhone.isNotBlank() && resolvedPhone != "Bez broja") {
                            OutlinedButton(
                                onClick = { SalonMessaging.launchPhoneDialer(context, resolvedPhone) },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Pozovi", maxLines = 1, softWrap = false)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val combined = if (resolvedPhone.isNotBlank() && resolvedPhone != "Bez broja") {
                                    "$resolvedPhone\n\n$messageBody"
                                } else {
                                    messageBody
                                }
                                SalonMessaging.copyToClipboard(context, "D'Hair Studio poruka", combined)
                                feedbackMessage = "Tekst poruke i broj su kopirani u clipboard."
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Kopiraj", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = messageBody,
                onValueChange = { messageBody = it },
                label = { Text("Tekst poruke (možete urediti prije otvaranja)") },
                minLines = 6,
                maxLines = 10,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                color = SalonStoneBg,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = SalonTaupe, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Aplikacija nikada ne šalje poruke automatski bez Vaše potvrde. Slanje potvrđujete direktno u Viberu, WhatsAppu ili SMS-u.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SalonTaupe
                    )
                }
            }

            feedbackMessage?.let { msg ->
                Surface(
                    color = SalonGreenSoft,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        color = SalonGreen,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { launchChannel(MessagingChannel.VIBER) },
                    colors = ButtonDefaults.buttonColors(containerColor = SalonViberPurple, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Viber", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = { launchChannel(MessagingChannel.WHATSAPP) },
                    colors = ButtonDefaults.buttonColors(containerColor = SalonWhatsAppGreen, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("WhatsApp", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = { launchChannel(MessagingChannel.SMS) },
                    colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal, contentColor = SalonGoldBright),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("SMS", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
            }

            if (appointment != null) {
                TextButton(
                    onClick = {
                        onLogSkipped(appointment.id)
                        onDismiss()
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Preskoči slanje za ovaj termin", color = SalonTaupe)
                }
            }
        }
    }

    unavailableChannelDialog?.let { missing ->
        AlertDialog(
            onDismissRequest = { unavailableChannelDialog = null },
            containerColor = SalonCard,
            title = { Text("${missing.channel.label} nije dostupan", color = SalonCharcoal) },
            text = { Text(missing.fallbackMessage, color = SalonBody) },
            confirmButton = {
                TextButton(onClick = {
                    unavailableChannelDialog = null
                    launchChannel(MessagingChannel.SMS)
                }) {
                    Text("Otvori SMS", color = SalonGoldDeep)
                }
            },
            dismissButton = {
                TextButton(onClick = { unavailableChannelDialog = null }) {
                    Text("Zatvori", color = SalonCharcoal)
                }
            }
        )
    }
}

@Composable
fun MessagesScreen(
    state: SalonUiState,
    todayIso: String,
    onBack: (() -> Unit)? = null,
    onOpenReminderForAppointment: (Appointment, MessageTemplateType) -> Unit,
    onOpenMessageForCustomer: (Customer, MessageTemplateType) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Termini, 1 = Klijentice

    val upcomingApts = remember(state.appointments, todayIso) {
        state.appointments
            .filter {
                it.date >= todayIso &&
                    (it.statusEnum() == AppointmentStatus.ZAKAZANO ||
                        it.statusEnum() == AppointmentStatus.POTVRDJENO)
            }
            .sortedWith(compareBy<Appointment>({ it.date }, { it.startTime }))
    }

    val filteredApts = remember(upcomingApts, search) {
        val q = search.trim().lowercase()
        if (q.isBlank()) upcomingApts
        else upcomingApts.filter {
            it.customerName.lowercase().contains(q) ||
                it.customerPhone.lowercase().contains(q) ||
                it.effectiveServicesLabel().lowercase().contains(q)
        }
    }

    val filteredCustomers = remember(state.customers, search) {
        val q = search.trim().lowercase()
        val sorted = state.customers.sortedBy { it.fullName.lowercase() }
        if (q.isBlank()) sorted
        else sorted.filter {
            it.fullName.lowercase().contains(q) || it.phone.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SalonIvory)
    ) {
        ModuleHeaderBar(
            title = "Poruke klijenticama",
            subtitle = "Viber, WhatsApp i SMS predlošci — bez automatskog slanja",
            onBack = onBack
        )

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Pretraži po imenu, broju ili usluzi...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = SalonTaupe) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SalonChip(
                    label = "Predstojeći termini (${filteredApts.size})",
                    selected = selectedSection == 0,
                    onClick = { selectedSection = 0 }
                )
                SalonChip(
                    label = "Sve klijentice (${filteredCustomers.size})",
                    selected = selectedSection == 1,
                    onClick = { selectedSection = 1 }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (selectedSection == 0) {
                if (filteredApts.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SalonCard),
                            border = BorderStroke(1.dp, SalonBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Nema aktivnih budućih termina za slanje podsjetnika.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(filteredApts, key = { it.id }) { apt ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = SalonCard),
                            border = BorderStroke(1.dp, SalonBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = apt.customerName.ifBlank { "Klijentica" },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = SalonCharcoal
                                        )
                                        Text(
                                            text = "${SalonFormatters.formatDateDMY(apt.date)} · ${apt.startTime} · ${apt.effectiveServicesLabel()}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SalonTaupe
                                        )
                                    }
                                    StatusBadge(apt.statusEnum())
                                }

                                apt.reminderLog?.let { log ->
                                    if (log.statusLabel.isNotBlank()) {
                                        Text(
                                            text = "Evidencija: ${log.statusLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SalonGoldDeep
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { onOpenReminderForAppointment(apt, MessageTemplateType.PODSJETNIK) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = SalonCharcoal,
                                            contentColor = SalonGoldBright
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Message, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Podsjetnik", maxLines = 1, softWrap = false)
                                    }
                                    OutlinedButton(
                                        onClick = { onOpenReminderForAppointment(apt, MessageTemplateType.POTVRDA) },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Potvrda", maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                items(filteredCustomers, key = { it.id }) { cust ->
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
                                Text(cust.fullName.ifBlank { "Klijentica" }, style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)
                                Text(
                                    text = cust.phone.ifBlank { "Broj nije unesen" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SalonTaupe
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { onOpenMessageForCustomer(cust, MessageTemplateType.NAREDNA_POSJETA) },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Naredna", maxLines = 1, softWrap = false)
                                }
                                Button(
                                    onClick = { onOpenMessageForCustomer(cust, MessageTemplateType.ZAHVALNICA) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SalonCharcoal,
                                        contentColor = SalonGoldBright
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Poruka", maxLines = 1, softWrap = false)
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
fun RemindersScreen(
    state: SalonUiState,
    onBack: (() -> Unit)? = null,
    onToggleNotifications: (Boolean) -> Unit,
    onUpdateMinutesBefore: (Int) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onTriggerManualSync: () -> Unit,
    onSendTestNotification: () -> Unit,
    onOpenAppointmentById: (String) -> Unit,
    onSendMessageForAppointmentId: (String) -> Unit
) {
    val context = LocalContext.current
    val perms = state.reminderPermissions
    val prefs = state.reminderPrefsState
    val timeFormatter = remember {
        DateTimeFormatter.ofPattern("dd.MM.yyyy. u HH:mm").withZone(ZoneId.systemDefault())
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(SalonIvory)
    ) {
        item {
            ModuleHeaderBar(
                title = "Podsjetnici i sinhronizacija",
                subtitle = "Nativni AlarmManager podsjetnici za zaključan ekran i rad u pozadini",
                onBack = onBack
            )
        }

        if (!perms.allGranted) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonGoldSoft),
                    border = BorderStroke(1.dp, SalonGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = SalonGoldButton)
                            Text(
                                "Nedostaju sistemske dozvole za tačne podsjetnike",
                                style = MaterialTheme.typography.titleSmall,
                                color = SalonGoldDeep,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (!perms.postNotificationsGranted || !perms.systemNotificationsEnabled) {
                            Text(
                                "• Dozvola za prikaz obavijesti nije odobrena. Bez nje Android neće prikazati podsjetnik na zaključanom ekranu.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SalonCharcoal
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!perms.postNotificationsGranted) {
                                    Button(
                                        onClick = onRequestNotificationPermission,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = SalonCharcoal,
                                            contentColor = SalonGoldBright
                                        )
                                    ) {
                                        Text("Dozvoli obavijesti")
                                    }
                                }
                                OutlinedButton(onClick = {
                                    context.startActivity(NotificationHelper.buildAppNotificationSettingsIntent(context))
                                }) {
                                    Text("Postavke obavijesti")
                                }
                            }
                        }
                        if (!perms.canScheduleExactAlarms) {
                            Text(
                                "• Dozvola za tačne alarme (SCHEDULE_EXACT_ALARM) nije odobrena. Android može odgoditi podsjetnik dok je uređaj u Doze režimu.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SalonCharcoal
                            )
                            Button(
                                onClick = {
                                    context.startActivity(NotificationHelper.buildExactAlarmSettingsIntent(context))
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SalonGoldButton,
                                    contentColor = Color.White
                                )
                            ) {
                                Text("Odobri tačne alarme")
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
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
                            Text("Lokalni podsjetnici na uređaju", style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)
                            Text(
                                text = if (state.isOwner) {
                                    "Interval i status se dijele sa PWA postavkama salona."
                                } else {
                                    "Aktivne postavke salona (vlasnica uređuje globalne postavke)."
                                },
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

                    Text("Vrijeme podsjetnika prije termina", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(30, 45, 60, 90, 120).forEach { mins ->
                            SalonChip(
                                label = "$mins min",
                                selected = state.reminderMinutesBefore == mins,
                                onClick = { onUpdateMinutesBefore(mins) }
                            )
                        }
                    }

                    HorizontalDivider(color = SalonBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onSendTestNotification,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Test obavijest", maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = onTriggerManualSync,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SalonCharcoal,
                                contentColor = SalonGoldBright
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sinhronizuj", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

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
                    Text("Status lokalnog keša i pozadinske sinhronizacije", style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)
                    val lastSyncText = if (prefs.lastSyncAtMillis > 0L) {
                        timeFormatter.format(Instant.ofEpochMilli(prefs.lastSyncAtMillis))
                    } else {
                        "Još nije izvršena"
                    }
                    Text("Posljednja sinhronizacija: $lastSyncText", style = MaterialTheme.typography.bodySmall)
                    Text("Status: ${prefs.lastSyncStatus}", style = MaterialTheme.typography.bodySmall, color = SalonGreen)
                    prefs.lastSyncError?.let { err ->
                        Text("Greška: $err", style = MaterialTheme.typography.bodySmall, color = SalonCharcoal)
                    }
                    Text(
                        text = "Periodična WorkManager sinhronizacija osvježava termine svakih ~15 min dok postoji mreža, a BootCompletedReceiver obnavlja alarme nakon restarta telefona.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SalonTaupe
                    )
                }
            }
        }

        item {
            Text(
                text = "Zakazani lokalni alarmi (${state.scheduledAlarms.size})",
                style = MaterialTheme.typography.titleMedium,
                color = SalonCharcoal,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (state.scheduledAlarms.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonCard),
                    border = BorderStroke(1.dp, SalonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Trenutno nema budućih termina zakazanih za alarm na ovom uređaju.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(state.scheduledAlarms, key = { it.appointmentId }) { alarm ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonCard),
                    border = BorderStroke(1.dp, SalonBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAppointmentById(alarm.appointmentId) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(alarm.customerName.ifBlank { "Klijentica" }, style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)
                            Text(
                                text = "Termin: ${SalonFormatters.formatDateDMY(alarm.dateIso)} u ${alarm.startTime} · ${alarm.servicesSummary}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SalonTaupe,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Alarm: ${timeFormatter.format(Instant.ofEpochMilli(alarm.triggerAtMillis))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SalonGoldDeep,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        OutlinedButton(
                            onClick = { onSendMessageForAppointmentId(alarm.appointmentId) },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Poruka", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

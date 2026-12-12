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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.ui.unit.dp
import ba.dhairstudio.salonmanager.data.model.*
import ba.dhairstudio.salonmanager.notifications.NotificationHelper
import ba.dhairstudio.salonmanager.ui.theme.*
import ba.dhairstudio.salonmanager.utils.SalonFormatters
import ba.dhairstudio.salonmanager.viewmodel.SalonUiState
import kotlin.math.round

// ── 4. Usluge ────────────────────────────────────────────────────────────────────────────────

@Composable
fun ServicesScreen(
    state: SalonUiState,
    onBack: () -> Unit,
    onSeedStarterServices: () -> Unit,
    onCreateService: (ServiceItem) -> Unit,
    onUpdateServiceFields: (String, Map<String, Any>) -> Unit,
    onDeleteService: (String) -> Unit
) {
    var selectedCategory by remember { mutableStateOf("Sve") }
    var editingService by remember { mutableStateOf<ServiceItem?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val categories = remember(state.services) {
        listOf("Sve") + state.services.map { it.category }.distinct().sorted()
    }
    val filtered = remember(state.services, selectedCategory) {
        state.services
            .filter { selectedCategory == "Sve" || it.category == selectedCategory }
            .sortedWith(compareByDescending<ServiceItem> { it.active }.thenBy { it.name.lowercase() })
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(SalonIvory)
    ) {
        item {
            ModuleHeaderBar(
                title = "Usluge i cjenovnik",
                subtitle = "Trajanje, cijene u KM i interval preporučene posjete",
                onBack = onBack,
                trailing = {
                    if (state.isOwner) {
                        Button(
                            onClick = { showCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SalonCharcoal,
                                contentColor = SalonGoldBright
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("+ Nova", maxLines = 1, softWrap = false) }
                    }
                }
            )
        }

        if (state.isOwner) {
            item {
                OutlinedButton(
                    onClick = onSeedStarterServices,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Učitaj nedostajuće standardne salonske usluge (17)")
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    SalonChip(
                        label = cat,
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat }
                    )
                }
            }
        }

        items(filtered, key = { it.id }) { srv ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (srv.active) SalonCard else SalonStoneBg
                ),
                border = BorderStroke(1.dp, SalonBorder),
                modifier = Modifier.fillMaxWidth()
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(srv.name, style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)
                            Text(
                                text = "${srv.category} · ${SalonFormatters.formatDuration(srv.defaultDurationMinutes)}" +
                                    (srv.recommendedIntervalDays?.takeIf { it > 0 }?.let { " · Ponoviti za $it d." } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = SalonTaupe
                            )
                        }
                        Text(
                            text = SalonFormatters.formatBam(srv.defaultPriceBam),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.SansSerif,
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.Bold,
                            color = SalonGoldDeep
                        )
                    }
                    srv.description?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = SalonBody)
                    }
                    if (state.isOwner) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { editingService = srv },
                                shape = RoundedCornerShape(10.dp)
                            ) { Text("Uredi") }
                            OutlinedButton(
                                onClick = {
                                    onUpdateServiceFields(srv.id, mapOf("active" to !srv.active))
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) { Text(if (srv.active) "Arhiviraj" else "Aktiviraj") }
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { onDeleteService(srv.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Obriši", tint = SalonCharcoal)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingService != null) {
        ServiceEditDialog(
            initial = editingService,
            onDismiss = {
                showCreateDialog = false
                editingService = null
            },
            onSave = { srv ->
                val target = editingService
                if (target == null) {
                    onCreateService(srv)
                } else {
                    val patch = mutableMapOf<String, Any>(
                        "name" to srv.name,
                        "category" to srv.category,
                        "defaultDurationMinutes" to srv.defaultDurationMinutes,
                        "defaultPriceBam" to srv.defaultPriceBam,
                        "active" to srv.active
                    )
                    srv.description?.let { patch["description"] = it }
                    srv.recommendedIntervalDays?.let { patch["recommendedIntervalDays"] = it }
                    onUpdateServiceFields(target.id, patch)
                }
                showCreateDialog = false
                editingService = null
            }
        )
    }
}

@Composable
private fun ServiceEditDialog(
    initial: ServiceItem?,
    onDismiss: () -> Unit,
    onSave: (ServiceItem) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: "Šišanje") }
    var durationText by remember { mutableStateOf((initial?.defaultDurationMinutes ?: 45).toString()) }
    var priceText by remember { mutableStateOf((initial?.defaultPriceBam ?: 30.0).toString()) }
    var intervalText by remember { mutableStateOf((initial?.recommendedIntervalDays ?: 30).toString()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SalonCard,
        title = { Text(if (initial == null) "Nova usluga" else "Uređivanje usluge", color = SalonCharcoal) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Naziv usluge *") })
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Kategorija") })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = durationText,
                        onValueChange = { durationText = it },
                        label = { Text("Minuta") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("Cijena (KM)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = intervalText,
                    onValueChange = { intervalText = it },
                    label = { Text("Preporučeni povratak (dana)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Opis") })
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            ServiceItem(
                                id = initial?.id.orEmpty(),
                                name = name.trim(),
                                category = category.trim().ifBlank { "Šišanje" },
                                defaultDurationMinutes = durationText.toIntOrNull()?.coerceIn(15, 600) ?: 45,
                                defaultPriceBam = parseDecimalInput(priceText, 30.0).coerceIn(0.0, 10000.0),
                                recommendedIntervalDays = intervalText.toIntOrNull()?.coerceIn(0, 365),
                                description = description.trim().takeIf { it.isNotBlank() },
                                active = initial?.active ?: true
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal, contentColor = SalonGoldBright)
            ) { Text("Sačuvaj") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Otkaži", color = SalonCharcoal) } }
    )
}

// ── 5. Zaposlene ─────────────────────────────────────────────────────────────────────────────

@Composable
fun EmployeesScreen(
    state: SalonUiState,
    onBack: () -> Unit,
    onCreateEmployee: (Employee) -> Unit,
    onUpdateEmployeeFields: (String, Map<String, Any>) -> Unit,
    onUpdateEmployeeSchedule: (String, Map<String, DaySchedule>) -> Unit
) {
    var editingScheduleEmp by remember { mutableStateOf<Employee?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(SalonIvory)
    ) {
        item {
            ModuleHeaderBar(
                title = "Tim i radne smjene",
                subtitle = "Frizerke, uloge i sedmični rasporedi po danima",
                onBack = onBack,
                trailing = {
                    if (state.isOwner) {
                        Button(
                            onClick = { showAddDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SalonCharcoal,
                                contentColor = SalonGoldBright
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("+ Nova", maxLines = 1, softWrap = false) }
                    }
                }
            )
        }

        items(state.employees, key = { it.id }) { emp ->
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
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EmployeeAvatar(employee = emp, size = 50.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(emp.name, style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)
                            Text(
                                text = "${emp.title} · ${if (emp.role == "owner") "Vlasnica" else "Frizerka"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SalonTaupe
                            )
                            if (emp.phone.isNotBlank()) {
                                Text(emp.phone, style = MaterialTheme.typography.labelSmall, color = SalonGoldDeep)
                            }
                        }
                        if (state.isOwner) {
                            Switch(
                                checked = emp.active,
                                onCheckedChange = { active ->
                                    onUpdateEmployeeFields(emp.id, mapOf("active" to active))
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = SalonGoldButton
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SalonFormatters.WEEKDAYS_MON_TO_SUN.forEach { dow ->
                            val ds = emp.schedule[dow.toString()] ?: SalonFormatters.defaultWorkingHours()[dow.toString()]
                            val dayShort = SalonFormatters.DAY_NAMES_SHORT[dow]
                            Surface(
                                color = if (ds?.enabled == true) SalonGoldSoft else SalonGreySoft,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (ds?.enabled == true) SalonGoldBorder else SalonBorder)
                            ) {
                                Text(
                                    text = if (ds?.enabled == true) "$dayShort ${ds.start}-${ds.end}" else "$dayShort slobodan",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (ds?.enabled == true) SalonCharcoal else SalonTaupe,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (state.isOwner) {
                        OutlinedButton(
                            onClick = { editingScheduleEmp = emp },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Uredi radno vrijeme (Pon–Ned)")
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddEmployeeDialog(
            onDismiss = { showAddDialog = false },
            onSave = { emp ->
                onCreateEmployee(emp)
                showAddDialog = false
            }
        )
    }

    editingScheduleEmp?.let { emp ->
        ScheduleEditorDialog(
            title = "Raspored: ${emp.name}",
            initialSchedule = emp.schedule.ifEmpty { SalonFormatters.defaultWorkingHours() },
            onDismiss = { editingScheduleEmp = null },
            onSave = { newMap ->
                onUpdateEmployeeSchedule(emp.id, newMap)
                editingScheduleEmp = null
            }
        )
    }
}

@Composable
private fun AddEmployeeDialog(
    onDismiss: () -> Unit,
    onSave: (Employee) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("Frizer stilista") }
    var phone by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("stylist") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SalonCard,
        title = { Text("Nova zaposlena", color = SalonCharcoal) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Ime i prezime *") })
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Titula") })
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Telefon") })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SalonChip(label = "Frizerka", selected = role == "stylist", onClick = { role = "stylist" })
                    SalonChip(label = "Vlasnica", selected = role == "owner", onClick = { role = "owner" })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            Employee(
                                name = name.trim(),
                                title = title.trim().ifBlank { "Frizer stilista" },
                                phone = phone.trim(),
                                role = role,
                                active = true,
                                schedule = SalonFormatters.defaultWorkingHours()
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal, contentColor = SalonGoldBright)
            ) { Text("Sačuvaj") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Otkaži", color = SalonCharcoal) } }
    )
}

@Composable
fun ScheduleEditorDialog(
    title: String,
    initialSchedule: Map<String, DaySchedule>,
    onDismiss: () -> Unit,
    onSave: (Map<String, DaySchedule>) -> Unit
) {
    var workingMap by remember(initialSchedule) {
        mutableStateOf(
            SalonFormatters.WEEKDAYS_MON_TO_SUN.associate { dow ->
                val key = dow.toString()
                val existing = initialSchedule[key] ?: SalonFormatters.defaultWorkingHours()[key]!!
                key to existing.copy(breakStart = null, breakEnd = null)
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SalonCard,
        title = { Text(title, color = SalonCharcoal) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SalonFormatters.WEEKDAYS_MON_TO_SUN.forEach { dow ->
                    val key = dow.toString()
                    val ds = workingMap[key] ?: DaySchedule()
                    Surface(
                        color = SalonStoneBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SalonBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(SalonFormatters.DAY_NAMES_FULL[dow], style = MaterialTheme.typography.titleSmall, color = SalonCharcoal)
                                Switch(
                                    checked = ds.enabled,
                                    onCheckedChange = { en ->
                                        workingMap = workingMap + (key to ds.copy(enabled = en, breakStart = null, breakEnd = null))
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = SalonGoldButton
                                    )
                                )
                            }
                            if (ds.enabled) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = ds.start,
                                        onValueChange = { v ->
                                            workingMap = workingMap + (key to ds.copy(start = v, breakStart = null, breakEnd = null))
                                        },
                                        label = { Text("Od") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = ds.end,
                                        onValueChange = { v ->
                                            workingMap = workingMap + (key to ds.copy(end = v, breakStart = null, breakEnd = null))
                                        },
                                        label = { Text("Do") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(workingMap) },
                colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal, contentColor = SalonGoldBright)
            ) { Text("Sačuvaj") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Otkaži", color = SalonCharcoal) } }
    )
}

// ── 7. Zalihe ────────────────────────────────────────────────────────────────────────────────

@Composable
fun MaterialsScreen(
    state: SalonUiState,
    onBack: () -> Unit,
    onCreateMaterial: (MaterialItem) -> Unit,
    onUpdateQuantity: (String, Double) -> Unit,
    onRestockMaterial: (MaterialItem, Double, Double?) -> Unit,
    onDeleteMaterial: (String) -> Unit
) {
    var filterMode by remember { mutableStateOf("all") } // all | low
    var selectedCategory by remember { mutableStateOf("Sve") }
    var showAddDialog by remember { mutableStateOf(false) }
    var restockingItem by remember { mutableStateOf<MaterialItem?>(null) }

    val categories = remember(state.materials) {
        listOf("Sve") + state.materials.map { it.category }.distinct().sorted()
    }
    val lowCount = remember(state.materials) {
        state.materials.count { it.quantity <= it.minThreshold }
    }
    val filtered = remember(state.materials, filterMode, selectedCategory) {
        state.materials
            .filter { filterMode == "all" || it.quantity <= it.minThreshold }
            .filter { selectedCategory == "Sve" || it.category == selectedCategory }
            .sortedBy { it.name.lowercase() }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(SalonIvory)
    ) {
        item {
            ModuleHeaderBar(
                title = "Zalihe materijala",
                subtitle = "Boje, hidrogeni, njega i nabavke (decimalne količine)",
                onBack = onBack,
                trailing = {
                    if (state.isOwner) {
                        Button(
                            onClick = { showAddDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SalonCharcoal,
                                contentColor = SalonGoldBright
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("+ Artikal", maxLines = 1, softWrap = false) }
                    }
                }
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SalonChip(
                        label = "Svi artikli (${state.materials.size})",
                        selected = filterMode == "all",
                        onClick = { filterMode = "all" }
                    )
                    SalonChip(
                        label = "Nedostaju ($lowCount)",
                        selected = filterMode == "low",
                        onClick = { filterMode = "low" }
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        SalonChip(
                            label = cat,
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat }
                        )
                    }
                }
            }
        }

        items(filtered, key = { it.id }) { mat ->
            val isLow = mat.quantity <= mat.minThreshold
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = if (isLow) SalonGoldSoft else SalonCard),
                border = BorderStroke(if (isLow) 1.5.dp else 1.dp, if (isLow) SalonGold else SalonBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${mat.name}${if (mat.brand.isNotBlank()) " · ${mat.brand}" else ""}",
                                style = MaterialTheme.typography.titleMedium,
                                color = SalonCharcoal
                            )
                            Text(
                                text = "${mat.category} · Min. prag: ${mat.minThreshold} ${mat.unit}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SalonTaupe
                            )
                            mat.purchasePriceBam?.let { cost ->
                                Text(
                                    text = "Trošak nabavke: ${SalonFormatters.formatBam(cost)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SalonGoldDeep
                                )
                            }
                        }
                        Surface(
                            color = if (isLow) SalonGoldButton else SalonGreenSoft,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "${mat.quantity} ${mat.unit}",
                                color = if (isLow) Color.White else SalonGreen,
                                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                val next = (round((mat.quantity - 0.5) * 100.0) / 100.0).coerceAtLeast(0.0)
                                onUpdateQuantity(mat.id, next)
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("-0.5") }
                        OutlinedButton(
                            onClick = {
                                val next = round((mat.quantity + 0.5) * 100.0) / 100.0
                                onUpdateQuantity(mat.id, next)
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("+0.5") }
                        if (state.isOwner) {
                            Button(
                                onClick = { restockingItem = mat },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SalonCharcoal,
                                    contentColor = SalonGoldBright
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) { Text("Nabavka") }
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { onDeleteMaterial(mat.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Obriši", tint = SalonCharcoal)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddMaterialDialog(
            onDismiss = { showAddDialog = false },
            onSave = { mat ->
                onCreateMaterial(mat)
                showAddDialog = false
            }
        )
    }

    restockingItem?.let { mat ->
        RestockMaterialDialog(
            material = mat,
            onDismiss = { restockingItem = null },
            onConfirm = { qty, cost ->
                onRestockMaterial(mat, qty, cost)
                restockingItem = null
            }
        )
    }
}

@Composable
private fun AddMaterialDialog(
    onDismiss: () -> Unit,
    onSave: (MaterialItem) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Boje za kosu") }
    var qtyText by remember { mutableStateOf("2") }
    var unit by remember { mutableStateOf("kom") }
    var thresholdText by remember { mutableStateOf("1") }
    var priceText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SalonCard,
        title = { Text("Novi artikal zaliha", color = SalonCharcoal) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Naziv artikla *") })
                OutlinedTextField(value = brand, onValueChange = { brand = it }, label = { Text("Brend") })
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Kategorija") })
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("Količina") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Jedinica") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = thresholdText,
                        onValueChange = { thresholdText = it },
                        label = { Text("Min. prag") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("Cijena nabavke (KM)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            MaterialItem(
                                name = name.trim(),
                                brand = brand.trim(),
                                category = category.trim().ifBlank { "Boje za kosu" },
                                quantity = parseDecimalInput(qtyText, 0.0).coerceAtLeast(0.0),
                                unit = unit.trim().ifBlank { "kom" },
                                minThreshold = parseDecimalInput(thresholdText, 1.0).coerceAtLeast(0.0),
                                purchasePriceBam = priceText.takeIf { it.isNotBlank() }?.let { parseDecimalInput(it, 0.0) },
                                lastPurchaseDate = SalonFormatters.todayIso()
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal, contentColor = SalonGoldBright)
            ) { Text("Sačuvaj") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Otkaži", color = SalonCharcoal) } }
    )
}

@Composable
private fun RestockMaterialDialog(
    material: MaterialItem,
    onDismiss: () -> Unit,
    onConfirm: (Double, Double?) -> Unit
) {
    var addQtyText by remember { mutableStateOf("2") }
    var costText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SalonCard,
        title = { Text("Nabavka: ${material.name}", color = SalonCharcoal) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = addQtyText,
                    onValueChange = { addQtyText = it },
                    label = { Text("Dodaj količinu (${material.unit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    value = costText,
                    onValueChange = { costText = it },
                    label = { Text("Trošak nabavke u KM (opcionalno)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = parseDecimalInput(addQtyText, 0.0)
                    if (qty > 0.0) {
                        val cost = costText.takeIf { it.isNotBlank() }?.let { parseDecimalInput(it, 0.0) }
                        onConfirm(qty, cost)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal, contentColor = SalonGoldBright)
            ) { Text("Evidentiraj nabavku") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Otkaži", color = SalonCharcoal) } }
    )
}

// ── 8. Promet i Statistika (bez dugovanja) ───────────────────────────────────────────────────

@Composable
fun AnalyticsFinanceScreen(
    state: SalonUiState,
    todayIso: String,
    onBack: () -> Unit
) {
    var period by remember { mutableStateOf("month") } // day | week | month | year | all

    val periodRange = remember(period, todayIso) {
        when (period) {
            "day" -> todayIso to todayIso
            "week" -> {
                val week = SalonFormatters.getWeekDatesIso(todayIso)
                week.first() to week.last()
            }
            "month" -> "${todayIso.take(7)}-01" to "${todayIso.take(7)}-31"
            "year" -> "${todayIso.take(4)}-01-01" to "${todayIso.take(4)}-12-31"
            else -> "0000-01-01" to "9999-12-31"
        }
    }

    val periodApts = remember(state.appointments, periodRange) {
        state.appointments.filter { it.date >= periodRange.first && it.date <= periodRange.second }
    }
    val finished = remember(periodApts) { periodApts.filter { it.statusEnum() == AppointmentStatus.ZAVRSENO } }
    val canceledOrNoShow = remember(periodApts) {
        periodApts.count { it.statusEnum() == AppointmentStatus.OTKAZANO || it.statusEnum() == AppointmentStatus.NIJE_DOSAO }
    }

    val realizedRevenue = remember(finished) { finished.sumOf { it.effectiveFinalAmountBam() } }
    val totalDiscounts = remember(finished) { finished.sumOf { it.discountBam } }
    val avgBill = if (finished.isNotEmpty()) realizedRevenue / finished.size else 0.0
    val uniqueClients = remember(finished) { finished.map { it.customerId }.distinct().size }

    val inventorySpend = remember(state.materials, periodRange) {
        state.materials
            .filter { m ->
                val d = m.lastPurchaseDate
                d != null && d >= periodRange.first && d <= periodRange.second
            }
            .sumOf { it.purchasePriceBam ?: 0.0 }
    }

    val topServices = remember(finished) {
        val counts = mutableMapOf<String, Pair<Int, Double>>()
        for (apt in finished) {
            val list = if (apt.services.isNotEmpty()) apt.services else listOf(
                AppointmentServiceItem(serviceName = apt.serviceName, priceBam = apt.effectiveFinalAmountBam())
            )
            for (s in list) {
                val cur = counts[s.serviceName] ?: (0 to 0.0)
                counts[s.serviceName] = (cur.first + 1) to (cur.second + s.priceBam)
            }
        }
        counts.entries.sortedByDescending { it.value.second }.take(5)
    }

    val topEmployees = remember(finished) {
        val stats = mutableMapOf<String, Pair<Int, Double>>()
        for (apt in finished) {
            val name = apt.employeeName.ifBlank { "Osoblje" }
            val cur = stats[name] ?: (0 to 0.0)
            stats[name] = (cur.first + 1) to (cur.second + apt.effectiveFinalAmountBam())
        }
        stats.entries.sortedByDescending { it.value.second }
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
                title = "Promet i statistika",
                subtitle = "Ostvareni promet salona, najtraženije usluge i učinak tima",
                onBack = onBack
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "day" to "Danas",
                    "week" to "Sedmica",
                    "month" to "Mjesec",
                    "year" to "Godina",
                    "all" to "Sve"
                ).forEach { (key, label) ->
                    SalonChip(label = label, selected = period == key, onClick = { period = key })
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiMetricCard(
                        title = "Ostvareni promet",
                        value = SalonFormatters.formatBam(realizedRevenue),
                        subtitle = "${finished.size} završenih termina",
                        containerColor = SalonCharcoal,
                        titleColor = SalonGoldBright,
                        accentColor = Color.White,
                        borderColor = SalonGold.copy(alpha = 0.45f),
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Prosječan termin",
                        value = SalonFormatters.formatBam(avgBill),
                        subtitle = "Popusti: ${SalonFormatters.formatBam(totalDiscounts)}",
                        containerColor = SalonGoldSoft,
                        titleColor = SalonGoldDeep,
                        accentColor = SalonCharcoal,
                        borderColor = SalonGoldBorder,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiMetricCard(
                        title = "Jedinstvenih klijentica",
                        value = uniqueClients.toString(),
                        accentColor = SalonCharcoal,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Otkazano / Nije došlo",
                        value = canceledOrNoShow.toString(),
                        accentColor = SalonTaupe,
                        modifier = Modifier.weight(1f)
                    )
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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Troškovi materijala u periodu", style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)
                    Text(
                        text = SalonFormatters.formatBam(inventorySpend),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = FontFamily.SansSerif,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold,
                        color = SalonGoldDeep
                    )
                    Text(
                        "Evidentirane nabavke preparata i boja odvojeno od ostvarenog prometa.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SalonTaupe
                    )
                }
            }
        }

        if (topServices.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonCard),
                    border = BorderStroke(1.dp, SalonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Najtraženije usluge", style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)
                        topServices.forEach { (name, pair) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("$name (${pair.first}x)", modifier = Modifier.weight(1f), color = SalonBody)
                                Text(
                                    text = SalonFormatters.formatBam(pair.second),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = FontFamily.SansSerif,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    color = SalonGoldDeep
                                )
                            }
                        }
                    }
                }
            }
        }

        if (topEmployees.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonCard),
                    border = BorderStroke(1.dp, SalonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Učinak po frizerkama", style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)
                        topEmployees.forEach { (name, pair) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("$name (${pair.first} termina)", modifier = Modifier.weight(1f), color = SalonBody)
                                Text(
                                    text = SalonFormatters.formatBam(pair.second),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = FontFamily.SansSerif,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    color = SalonCharcoal
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── 9. Lojalnost ─────────────────────────────────────────────────────────────────────────────

@Composable
fun LoyaltyScreen(
    state: SalonUiState,
    onBack: () -> Unit,
    onSaveLoyaltySettings: (LoyaltySettings) -> Unit,
    onOpenCustomerProfile: (String) -> Unit
) {
    val cfg = state.settings.loyaltySettings
    var enabled by remember(cfg) { mutableStateOf(cfg.enabled) }
    var perVisitText by remember(cfg) { mutableStateOf(cfg.pointsPerVisit.toInt().toString()) }
    var per10BamText by remember(cfg) { mutableStateOf(cfg.pointsPer10Bam.toInt().toString()) }
    var thresholdText by remember(cfg) { mutableStateOf(cfg.rewardThresholdPoints.toInt().toString()) }
    var rewardPctText by remember(cfg) { mutableStateOf(cfg.rewardDiscountPercent.toInt().toString()) }
    var regularPctText by remember(cfg) { mutableStateOf(cfg.regularCustomerDiscountPercent.toInt().toString()) }
    var birthdayPctText by remember(cfg) { mutableStateOf(cfg.birthdayDiscountPercent.toInt().toString()) }
    var perksNote by remember(cfg) { mutableStateOf(cfg.specialPerksNote) }

    val rankedCustomers = remember(state.customers) {
        state.customers.sortedByDescending { it.loyaltyPoints }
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
                title = "Program lojalnosti",
                subtitle = "Pravila bodovanja, kvota za popust i bodovi klijentica",
                onBack = onBack
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SalonCard),
                border = BorderStroke(1.dp, SalonBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Program lojalnosti aktivan", style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)
                        Switch(
                            checked = enabled,
                            onCheckedChange = { enabled = it },
                            enabled = state.isOwner,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = SalonGoldButton
                            )
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = perVisitText,
                            onValueChange = { perVisitText = it },
                            label = { Text("Bodovi / posjeta") },
                            enabled = state.isOwner,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = per10BamText,
                            onValueChange = { per10BamText = it },
                            label = { Text("Bodovi / 10 KM") },
                            enabled = state.isOwner,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = thresholdText,
                            onValueChange = { thresholdText = it },
                            label = { Text("Prag nagrade") },
                            enabled = state.isOwner,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = rewardPctText,
                            onValueChange = { rewardPctText = it },
                            label = { Text("Popust nagrada %") },
                            enabled = state.isOwner,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = regularPctText,
                            onValueChange = { regularPctText = it },
                            label = { Text("Stalne klijentice %") },
                            enabled = state.isOwner,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = birthdayPctText,
                            onValueChange = { birthdayPctText = it },
                            label = { Text("Rođendan %") },
                            enabled = state.isOwner,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = perksNote,
                        onValueChange = { perksNote = it },
                        label = { Text("Opis pogodnosti") },
                        enabled = state.isOwner,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (state.isOwner) {
                        Button(
                            onClick = {
                                onSaveLoyaltySettings(
                                    LoyaltySettings(
                                        enabled = enabled,
                                        pointsPerVisit = parseDecimalInput(perVisitText, 10.0),
                                        pointsPer10Bam = parseDecimalInput(per10BamText, 1.0),
                                        rewardThresholdPoints = parseDecimalInput(thresholdText, 100.0).coerceAtLeast(1.0),
                                        rewardDiscountPercent = parseDecimalInput(rewardPctText, 15.0),
                                        regularCustomerDiscountPercent = parseDecimalInput(regularPctText, 10.0),
                                        birthdayDiscountPercent = parseDecimalInput(birthdayPctText, 20.0),
                                        specialPerksNote = perksNote.trim()
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SalonCharcoal,
                                contentColor = SalonGoldBright
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Sačuvaj pravila lojalnosti") }
                    }
                }
            }
        }

        item {
            Text("Bodovi klijentica (${rankedCustomers.size})", style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)
        }

        items(rankedCustomers, key = { it.id }) { cust ->
            val ready = cust.loyaltyPoints >= cfg.rewardThresholdPoints.coerceAtLeast(1.0)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .then(if (ready) Modifier.background(LoyaltyGoldGradient) else Modifier.background(SalonCard))
            ) {
                Surface(
                    color = Color.Transparent,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(if (ready) 2.dp else 1.dp, if (ready) SalonGold else SalonBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenCustomerProfile(cust.id) }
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
                            Text(cust.phone, style = MaterialTheme.typography.bodySmall, color = SalonTaupe)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (ready) {
                                    Icon(Icons.Default.Star, contentDescription = null, tint = SalonGoldButton, modifier = Modifier.size(16.dp))
                                }
                                Text(
                                    text = "${cust.loyaltyPoints.toInt()} bod.",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = if (ready) SalonGoldDeep else SalonCharcoal
                                )
                            }
                            if (ready) {
                                Text(
                                    "Kvota ispunjena!",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SalonGoldDeep,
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

// ── 12. Podešavanja + Brisanje unosa uz lozinku ──────────────────────────────────────────────

@Composable
fun SettingsScreen(
    state: SalonUiState,
    onBack: () -> Unit,
    onUpdateWorkingHours: (Map<String, DaySchedule>) -> Unit,
    onUpdateSlotInterval: (Int) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onUpdateMinutesBefore: (Int) -> Unit,
    onOpenRemindersScreen: () -> Unit,
    onVerifyActionPassword: (String, () -> Unit, (String) -> Unit) -> Unit,
    onDeleteAppointmentsBatch: (List<String>) -> Unit,
    onDeleteCustomersBatch: (List<String>, Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var showHoursDialog by remember { mutableStateOf(false) }

    // Bulk cleanup state (owner only)
    var cleanupTab by remember { mutableIntStateOf(0) } // 0 = Termini, 1 = Klijentice
    var selectedAptIds by remember { mutableStateOf(emptySet<String>()) }
    var selectedCustomerIds by remember { mutableStateOf(emptySet<String>()) }
    var showBulkPasswordConfirm by remember { mutableStateOf(false) }

    val sortedApts = remember(state.appointments) {
        state.appointments.sortedWith(compareByDescending<Appointment> { it.date }.thenByDescending { it.startTime })
    }
    val sortedCustomers = remember(state.customers) {
        state.customers.sortedBy { it.fullName.lowercase() }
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
                title = "Podešavanja salona",
                subtitle = "${state.settings.salonName} · ${state.settings.address}",
                onBack = onBack
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SalonCard),
                border = BorderStroke(1.dp, SalonBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Radno vrijeme salona (Pon–Ned)", style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)
                    SalonFormatters.WEEKDAYS_MON_TO_SUN.forEach { dow ->
                        val ds = state.settings.workingHours[dow.toString()]
                            ?: SalonFormatters.defaultWorkingHours()[dow.toString()]!!
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(SalonFormatters.DAY_NAMES_FULL[dow], style = MaterialTheme.typography.bodyMedium)
                            val desc = if (!ds.enabled) "Zatvoreno" else "${ds.start}–${ds.end}"
                            Text(
                                desc,
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = SalonTaupe
                            )
                        }
                    }
                    if (state.isOwner) {
                        Button(
                            onClick = { showHoursDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SalonCharcoal,
                                contentColor = SalonGoldBright
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Uredi radno vrijeme") }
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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Interval kalendara i podsjetnici", style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SalonChip(
                            label = "15 min",
                            selected = state.settings.slotIntervalMinutes == 15,
                            onClick = { if (state.isOwner) onUpdateSlotInterval(15) }
                        )
                        SalonChip(
                            label = "30 min",
                            selected = state.settings.slotIntervalMinutes != 15,
                            onClick = { if (state.isOwner) onUpdateSlotInterval(30) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Podsjetnici za termine", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = state.notificationsEnabled,
                            onCheckedChange = onToggleNotifications,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = SalonGoldButton
                            )
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(30, 45, 60, 90).forEach { mins ->
                            SalonChip(
                                label = "$mins min prije",
                                selected = state.reminderMinutesBefore == mins,
                                onClick = { onUpdateMinutesBefore(mins) }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenRemindersScreen,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Otvori ekran podsjetnika i dozvola") }
                    OutlinedButton(
                        onClick = {
                            context.startActivity(NotificationHelper.buildExactAlarmSettingsIntent(context))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Sistemska dozvola za tačne alarme") }
                }
            }
        }

        if (state.isOwner) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonCard),
                    border = BorderStroke(1.dp, SalonGoldBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = SalonGoldButton, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Upravljanje i brisanje unosa",
                                style = MaterialTheme.typography.titleMedium,
                                color = SalonCharcoal
                            )
                        }
                        Text(
                            text = "Uklonite testne ili stare termine i klijentice. Svako brisanje zahtijeva potvrdu lozinkom naloga.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SalonTaupe
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SalonChip(
                                label = "Termini (${sortedApts.size})",
                                selected = cleanupTab == 0,
                                onClick = { cleanupTab = 0 }
                            )
                            SalonChip(
                                label = "Klijentice (${sortedCustomers.size})",
                                selected = cleanupTab == 1,
                                onClick = { cleanupTab = 1 }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (cleanupTab == 0) selectedAptIds = sortedApts.map { it.id }.toSet()
                                    else selectedCustomerIds = sortedCustomers.map { it.id }.toSet()
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Označi sve", maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (cleanupTab == 0) selectedAptIds = emptySet()
                                    else selectedCustomerIds = emptySet()
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Poništi izbor", maxLines = 1, softWrap = false)
                            }
                        }

                        Surface(
                            color = SalonStoneBg,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SalonBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (cleanupTab == 0) {
                                    if (sortedApts.isEmpty()) {
                                        Text("Nema unijetih termina.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                                    } else {
                                        sortedApts.forEach { apt ->
                                            val checked = apt.id in selectedAptIds
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        selectedAptIds = if (checked) selectedAptIds - apt.id else selectedAptIds + apt.id
                                                    }
                                                    .padding(vertical = 2.dp)
                                            ) {
                                                Checkbox(
                                                    checked = checked,
                                                    onCheckedChange = { isCh ->
                                                        selectedAptIds = if (isCh) selectedAptIds + apt.id else selectedAptIds - apt.id
                                                    },
                                                    colors = CheckboxDefaults.colors(checkedColor = SalonGoldButton)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${apt.customerName.ifBlank { "Klijentica" }} · ${SalonFormatters.formatDateDMY(apt.date)} ${apt.startTime}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = SalonCharcoal
                                                    )
                                                    Text(
                                                        text = "${apt.effectiveServicesLabel()} (${apt.statusEnum().label})",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = SalonTaupe
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    if (sortedCustomers.isEmpty()) {
                                        Text("Nema unijetih klijentica.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                                    } else {
                                        sortedCustomers.forEach { cust ->
                                            val checked = cust.id in selectedCustomerIds
                                            val aptCount = state.appointments.count { it.customerId == cust.id }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        selectedCustomerIds = if (checked) selectedCustomerIds - cust.id else selectedCustomerIds + cust.id
                                                    }
                                                    .padding(vertical = 2.dp)
                                            ) {
                                                Checkbox(
                                                    checked = checked,
                                                    onCheckedChange = { isCh ->
                                                        selectedCustomerIds = if (isCh) selectedCustomerIds + cust.id else selectedCustomerIds - cust.id
                                                    },
                                                    colors = CheckboxDefaults.colors(checkedColor = SalonGoldButton)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = cust.fullName.ifBlank { "Klijentica" },
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = SalonCharcoal
                                                    )
                                                    Text(
                                                        text = "${cust.phone.ifBlank { "Bez broja" }} · $aptCount termina",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = SalonTaupe
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val selectedCount = if (cleanupTab == 0) selectedAptIds.size else selectedCustomerIds.size
                        Button(
                            onClick = { showBulkPasswordConfirm = true },
                            enabled = selectedCount > 0,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SalonCharcoal,
                                contentColor = SalonGoldBright
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Obriši označeno ($selectedCount)")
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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Firebase sesija i nalog", style = MaterialTheme.typography.titleMedium, color = SalonCharcoal)
                    val u = state.currentUser
                    if (u != null) {
                        Text(
                            text = "${u.name} (${u.email})",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = if (u.isOwner) "Uloga: Vlasnica salona" else "Uloga: Frizerka",
                            style = MaterialTheme.typography.bodySmall,
                            color = SalonGoldDeep
                        )
                    } else {
                        Text(
                            text = "Aktivna Firebase sesija · Provjera korisničkog profila.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SalonGoldDeep
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Odjavi se")
                    }
                }
            }
        }
    }

    if (showHoursDialog) {
        ScheduleEditorDialog(
            title = "Radno vrijeme salona",
            initialSchedule = state.settings.workingHours.ifEmpty { SalonFormatters.defaultWorkingHours() },
            onDismiss = { showHoursDialog = false },
            onSave = { updated ->
                onUpdateWorkingHours(updated)
                showHoursDialog = false
            }
        )
    }

    if (showBulkPasswordConfirm) {
        val isApts = cleanupTab == 0
        val count = if (isApts) selectedAptIds.size else selectedCustomerIds.size
        PasswordConfirmDialog(
            title = if (isApts) "Obriši označene termine ($count)" else "Obriši označene klijentice ($count)",
            description = if (isApts) {
                "Unesite lozinku naloga kako biste trajno uklonili $count označenih termina."
            } else {
                "Unesite lozinku naloga kako biste trajno uklonili $count označenih klijentica."
            },
            confirmLabel = "Trajno obriši ($count)",
            extraCheckboxLabel = if (isApts) null else "Obriši i sve povezane termine odabranih klijentica",
            onDismiss = { showBulkPasswordConfirm = false },
            onConfirmWithPassword = { password, deleteLinked, onError, onSuccess ->
                onVerifyActionPassword(
                    password,
                    {
                        if (isApts) {
                            onDeleteAppointmentsBatch(selectedAptIds.toList())
                            selectedAptIds = emptySet()
                        } else {
                            onDeleteCustomersBatch(selectedCustomerIds.toList(), deleteLinked)
                            selectedCustomerIds = emptySet()
                        }
                        onSuccess()
                    },
                    onError
                )
            }
        )
    }
}

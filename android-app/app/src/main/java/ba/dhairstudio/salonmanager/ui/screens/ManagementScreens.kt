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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
        contentPadding = PaddingValues(16.dp),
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
                            colors = ButtonDefaults.buttonColors(containerColor = SalonBlush),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("+ Nova") }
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
                    containerColor = if (srv.active) SalonCard else SalonCream.copy(alpha = 0.6f)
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
                            Text(srv.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${srv.category} · ${SalonFormatters.formatDuration(srv.defaultDurationMinutes)}" +
                                    (srv.recommendedIntervalDays?.takeIf { it > 0 }?.let { " · Ponoviti za $it d." } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = SalonTaupe
                            )
                        }
                        Text(
                            text = SalonFormatters.formatBam(srv.defaultPriceBam),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SalonBlush
                        )
                    }
                    srv.description?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = SalonCharcoal)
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
                                Icon(Icons.Default.Delete, contentDescription = "Obriši", tint = SalonRedText)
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
        title = { Text(if (initial == null) "Nova usluga" else "Uređivanje usluge") },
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
                colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal)
            ) { Text("Sačuvaj") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Otkaži") } }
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
        contentPadding = PaddingValues(16.dp),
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
                            colors = ButtonDefaults.buttonColors(containerColor = SalonBlush),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("+ Nova") }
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
                            Text(emp.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${emp.title} · ${if (emp.role == "owner") "Vlasnica" else "Frizerka"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SalonTaupe
                            )
                            if (emp.phone.isNotBlank()) {
                                Text(emp.phone, style = MaterialTheme.typography.labelSmall, color = SalonGold)
                            }
                        }
                        if (state.isOwner) {
                            Switch(
                                checked = emp.active,
                                onCheckedChange = { active ->
                                    onUpdateEmployeeFields(emp.id, mapOf("active" to active))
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
                        SalonFormatters.WEEKDAYS_MON_TO_SUN.forEach { dow ->
                            val ds = emp.schedule[dow.toString()] ?: SalonFormatters.defaultWorkingHours()[dow.toString()]
                            val dayShort = SalonFormatters.DAY_NAMES_SHORT[dow]
                            Surface(
                                color = if (ds?.enabled == true) SalonCream else SalonGreySoft,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (ds?.enabled == true) "$dayShort ${ds.start}-${ds.end}" else "$dayShort slobodan",
                                    style = MaterialTheme.typography.labelSmall,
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
                            Text("Uredi smjene i pauze (Pon–Ned)")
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
        title = { Text("Nova zaposlena") },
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
                colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal)
            ) { Text("Sačuvaj") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Otkaži") } }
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
                key to (initialSchedule[key] ?: SalonFormatters.defaultWorkingHours()[key]!!)
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SalonFormatters.WEEKDAYS_MON_TO_SUN.forEach { dow ->
                    val key = dow.toString()
                    val ds = workingMap[key] ?: DaySchedule()
                    Surface(color = SalonCream, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(SalonFormatters.DAY_NAMES_FULL[dow], style = MaterialTheme.typography.titleSmall)
                                Switch(
                                    checked = ds.enabled,
                                    onCheckedChange = { en ->
                                        workingMap = workingMap + (key to ds.copy(enabled = en))
                                    }
                                )
                            }
                            if (ds.enabled) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = ds.start,
                                        onValueChange = { v -> workingMap = workingMap + (key to ds.copy(start = v)) },
                                        label = { Text("Od") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = ds.end,
                                        onValueChange = { v -> workingMap = workingMap + (key to ds.copy(end = v)) },
                                        label = { Text("Do") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = ds.breakStart.orEmpty(),
                                        onValueChange = { v ->
                                            workingMap = workingMap + (key to ds.copy(breakStart = v.takeIf { it.isNotBlank() }))
                                        },
                                        label = { Text("Pauza od") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = ds.breakEnd.orEmpty(),
                                        onValueChange = { v ->
                                            workingMap = workingMap + (key to ds.copy(breakEnd = v.takeIf { it.isNotBlank() }))
                                        },
                                        label = { Text("Pauza do") },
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
                colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal)
            ) { Text("Sačuvaj") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Otkaži") } }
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
        contentPadding = PaddingValues(16.dp),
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
                            colors = ButtonDefaults.buttonColors(containerColor = SalonBlush),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("+ Artikal") }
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
                colors = CardDefaults.cardColors(containerColor = if (isLow) SalonRedSoft.copy(alpha = 0.45f) else SalonCard),
                border = BorderStroke(1.dp, if (isLow) SalonRedText.copy(alpha = 0.4f) else SalonBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${mat.name}${if (mat.brand.isNotBlank()) " · ${mat.brand}" else ""}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${mat.category} · Min. prag: ${mat.minThreshold} ${mat.unit}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SalonTaupe
                            )
                            mat.purchasePriceBam?.let { cost ->
                                Text(
                                    text = "Trošak nabavke: ${SalonFormatters.formatBam(cost)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SalonGold
                                )
                            }
                        }
                        Surface(
                            color = if (isLow) SalonRedSoft else SalonGreenSoft,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "${mat.quantity} ${mat.unit}",
                                color = if (isLow) SalonRedText else SalonGreen,
                                style = MaterialTheme.typography.titleSmall,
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
                                colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal),
                                shape = RoundedCornerShape(10.dp)
                            ) { Text("Nabavka") }
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { onDeleteMaterial(mat.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Obriši", tint = SalonRedText)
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
        title = { Text("Novi artikal zaliha") },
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
                colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal)
            ) { Text("Sačuvaj") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Otkaži") } }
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
        title = { Text("Nabavka: ${material.name}") },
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
                colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal)
            ) { Text("Evidentiraj nabavku") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Otkaži") } }
    )
}

// ── 8. Statistika & Dugovanja ────────────────────────────────────────────────────────────────

@Composable
fun AnalyticsFinanceScreen(
    state: SalonUiState,
    todayIso: String,
    focusDebtsFirst: Boolean = false,
    onBack: () -> Unit,
    onSelectAppointment: (Appointment) -> Unit,
    onQuickCashDebtSettle: (Appointment) -> Unit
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

    val realizedRevenue = remember(finished) { finished.sumOf { it.effectivePaidAmountBam() } }
    val totalDiscounts = remember(finished) { finished.sumOf { it.discountBam } }
    val avgBill = if (finished.isNotEmpty()) realizedRevenue / finished.size else 0.0
    val uniqueClients = remember(finished) { finished.map { it.customerId }.distinct().size }

    var cashTotal = 0.0
    var cardTotal = 0.0
    var otherTotal = 0.0
    for (apt in finished) {
        if (apt.payments.isNotEmpty()) {
            for (p in apt.payments) {
                when (p.methodEnum()) {
                    PaymentMethod.GOTOVINA -> cashTotal += p.amountBam
                    PaymentMethod.KARTICA -> cardTotal += p.amountBam
                    PaymentMethod.DRUGO -> otherTotal += p.amountBam
                }
            }
        } else {
            val paid = apt.effectivePaidAmountBam()
            when (PaymentMethod.fromWire(apt.paymentMethod)) {
                PaymentMethod.GOTOVINA -> cashTotal += paid
                PaymentMethod.KARTICA -> cardTotal += paid
                PaymentMethod.DRUGO -> otherTotal += paid
            }
        }
    }

    val allDebts = remember(state.appointments) {
        state.appointments
            .filter { it.statusEnum() == AppointmentStatus.ZAVRSENO && it.effectiveDebtAmountBam() > 0.0 }
            .sortedByDescending { it.date }
    }
    val totalDebt = remember(allDebts) { allDebts.sumOf { it.effectiveDebtAmountBam() } }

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
            stats[name] = (cur.first + 1) to (cur.second + apt.effectivePaidAmountBam())
        }
        stats.entries.sortedByDescending { it.value.second }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(SalonIvory)
    ) {
        item {
            ModuleHeaderBar(
                title = if (focusDebtsFirst) "Finansije i dugovanja" else "Statistika salona",
                subtitle = "Naplaćeni promet, dugovanja klijentica i učinak tima",
                onBack = onBack
            )
        }

        if (focusDebtsFirst && allDebts.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonAmberSoft),
                    border = BorderStroke(1.dp, SalonGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Otvorena dugovanja (${allDebts.size}) · Ukupno ${SalonFormatters.formatBam(totalDebt)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = SalonAmberText
                        )
                        allDebts.forEach { apt ->
                            val debt = apt.effectiveDebtAmountBam()
                            Surface(
                                color = SalonCard,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectAppointment(apt) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(apt.customerName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${SalonFormatters.formatDateDMY(apt.date)} · Dug: ${SalonFormatters.formatBam(debt)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SalonRedText
                                        )
                                    }
                                    Button(
                                        onClick = { onQuickCashDebtSettle(apt) },
                                        colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal),
                                        shape = RoundedCornerShape(10.dp)
                                    ) { Text("Naplati") }
                                }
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
                        title = "Realizovani promet",
                        value = SalonFormatters.formatBam(realizedRevenue),
                        subtitle = "${finished.size} završenih termina",
                        accentColor = SalonGreen,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Prosječan račun",
                        value = SalonFormatters.formatBam(avgBill),
                        subtitle = "Popusti: ${SalonFormatters.formatBam(totalDiscounts)}",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiMetricCard(
                        title = "Jedinstvenih klijentica",
                        value = uniqueClients.toString(),
                        accentColor = SalonBlush,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Otkazano / Nije došlo",
                        value = canceledOrNoShow.toString(),
                        accentColor = SalonRedText,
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
                    Text("Struktura naplate i nabavke", style = MaterialTheme.typography.titleMedium)
                    Text("Gotovina: ${SalonFormatters.formatBam(cashTotal)}", style = MaterialTheme.typography.bodyMedium)
                    Text("Kartica: ${SalonFormatters.formatBam(cardTotal)}", style = MaterialTheme.typography.bodyMedium)
                    Text("Drugo: ${SalonFormatters.formatBam(otherTotal)}", style = MaterialTheme.typography.bodyMedium)
                    HorizontalDivider(color = SalonBorder, modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        "Evidentirani troškovi nabavke materijala (odvojeno od prometa): ${SalonFormatters.formatBam(inventorySpend)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SalonTaupe
                    )
                }
            }
        }

        if (!focusDebtsFirst && allDebts.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonAmberSoft),
                    border = BorderStroke(1.dp, SalonGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Otvorena dugovanja (${allDebts.size}) · ${SalonFormatters.formatBam(totalDebt)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = SalonAmberText
                        )
                        allDebts.forEach { apt ->
                            val debt = apt.effectiveDebtAmountBam()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectAppointment(apt) },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${apt.customerName} (${SalonFormatters.formatDateDMY(apt.date)})", modifier = Modifier.weight(1f))
                                Text(SalonFormatters.formatBam(debt), color = SalonRedText, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(8.dp))
                                TextButton(onClick = { onQuickCashDebtSettle(apt) }) { Text("Naplati") }
                            }
                        }
                    }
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
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Najtraženije usluge", style = MaterialTheme.typography.titleMedium)
                        topServices.forEach { (name, pair) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("$name (${pair.first}x)", modifier = Modifier.weight(1f))
                                Text(SalonFormatters.formatBam(pair.second), fontWeight = FontWeight.SemiBold)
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
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Učinak po frizerkama", style = MaterialTheme.typography.titleMedium)
                        topEmployees.forEach { (name, pair) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("$name (${pair.first} termina)", modifier = Modifier.weight(1f))
                                Text(SalonFormatters.formatBam(pair.second), fontWeight = FontWeight.SemiBold, color = SalonBlush)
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
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(SalonIvory)
    ) {
        item {
            ModuleHeaderBar(
                title = "Program lojalnosti",
                subtitle = "Pravila bodovanja, popusti i pregled bodova klijentica",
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
                        Text("Program lojalnosti aktivan", style = MaterialTheme.typography.titleMedium)
                        Switch(checked = enabled, onCheckedChange = { enabled = it }, enabled = state.isOwner)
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
                            colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Sačuvaj pravila lojalnosti") }
                    }
                }
            }
        }

        item {
            Text("Bodovi klijentica (${rankedCustomers.size})", style = MaterialTheme.typography.titleMedium)
        }

        items(rankedCustomers, key = { it.id }) { cust ->
            val ready = cust.loyaltyPoints >= cfg.rewardThresholdPoints.coerceAtLeast(1.0)
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SalonCard),
                border = BorderStroke(1.dp, SalonBorder),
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
                        Text(cust.fullName.ifBlank { "Klijentica" }, style = MaterialTheme.typography.titleMedium)
                        Text(cust.phone, style = MaterialTheme.typography.bodySmall, color = SalonTaupe)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${cust.loyaltyPoints.toInt()} bod.",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (ready) SalonGreen else SalonCharcoal
                        )
                        if (ready) {
                            Text("Pravo na nagradu!", style = MaterialTheme.typography.labelSmall, color = SalonGreen)
                        }
                    }
                }
            }
        }
    }
}

// ── 12. Podešavanja ──────────────────────────────────────────────────────────────────────────

@Composable
fun SettingsScreen(
    state: SalonUiState,
    onBack: () -> Unit,
    onUpdateWorkingHours: (Map<String, DaySchedule>) -> Unit,
    onUpdateSlotInterval: (Int) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onUpdateMinutesBefore: (Int) -> Unit,
    onOpenRemindersScreen: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var showHoursDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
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
                    Text("Radno vrijeme salona (Pon–Ned)", style = MaterialTheme.typography.titleMedium)
                    SalonFormatters.WEEKDAYS_MON_TO_SUN.forEach { dow ->
                        val ds = state.settings.workingHours[dow.toString()]
                            ?: SalonFormatters.defaultWorkingHours()[dow.toString()]!!
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(SalonFormatters.DAY_NAMES_FULL[dow], style = MaterialTheme.typography.bodyMedium)
                            val desc = if (!ds.enabled) "Zatvoreno"
                            else if (!ds.breakStart.isNullOrBlank() && !ds.breakEnd.isNullOrBlank()) {
                                "${ds.start}–${ds.end} (Pauza ${ds.breakStart}–${ds.breakEnd})"
                            } else "${ds.start}–${ds.end}"
                            Text(desc, style = MaterialTheme.typography.bodySmall, color = SalonTaupe)
                        }
                    }
                    if (state.isOwner) {
                        Button(
                            onClick = { showHoursDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Uredi radno vrijeme i pauze") }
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
                    Text("Interval kalendara i podsjetnici", style = MaterialTheme.typography.titleMedium)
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
                        Switch(checked = state.notificationsEnabled, onCheckedChange = onToggleNotifications)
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

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SalonCard),
                border = BorderStroke(1.dp, SalonBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Firebase sesija i nalog", style = MaterialTheme.typography.titleMedium)
                    val u = state.currentUser
                    if (u != null) {
                        Text(
                            text = "${u.name} (${u.email})",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = if (u.isOwner) "Uloga: Vlasnica salona" else "Uloga: Frizerka",
                            style = MaterialTheme.typography.bodySmall,
                            color = SalonGold
                        )
                    } else {
                        Text(
                            text = "Aktivna Firebase sesija · Provjera korisničkog profila.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SalonAmberText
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
}

package ba.dhairstudio.salonmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import ba.dhairstudio.salonmanager.data.model.AppointmentStatus
import ba.dhairstudio.salonmanager.ui.theme.*
import ba.dhairstudio.salonmanager.utils.SalonFormatters
import ba.dhairstudio.salonmanager.viewmodel.SalonUiState

enum class MoreDestination {
    HUB,
    FINANCE_DEBTS,
    ANALYTICS,
    LOYALTY,
    SERVICES,
    EMPLOYEES,
    MATERIALS,
    REMINDERS,
    MESSAGES,
    SETTINGS
}

private data class MoreMenuTile(
    val dest: MoreDestination,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val badge: String? = null
)

@Composable
fun MoreMenuScreen(
    state: SalonUiState,
    onSelectDestination: (MoreDestination) -> Unit,
    onSignOut: () -> Unit
) {
    val openDebts = state.appointments.filter {
        it.statusEnum() == AppointmentStatus.ZAVRSENO && it.effectiveDebtAmountBam() > 0.0
    }
    val lowMaterials = state.materials.count { it.quantity <= it.minThreshold }

    val tiles = listOf(
        MoreMenuTile(
            dest = MoreDestination.REMINDERS,
            title = "Podsjetnici i sinhronizacija",
            subtitle = "AlarmManager obavijesti, zaključan ekran i dozvole",
            icon = Icons.Default.Notifications,
            badge = "${state.scheduledAlarms.size} alarma"
        ),
        MoreMenuTile(
            dest = MoreDestination.MESSAGES,
            title = "Poruke klijenticama",
            subtitle = "Viber, WhatsApp i SMS pripremljeni predlošci",
            icon = Icons.Default.Message
        ),
        MoreMenuTile(
            dest = MoreDestination.FINANCE_DEBTS,
            title = "Naplata i dugovanja",
            subtitle = "Otvorena dugovanja i naknadne uplate klijentica",
            icon = Icons.Default.Payments,
            badge = if (openDebts.isNotEmpty()) "${openDebts.size} duga" else null
        ),
        MoreMenuTile(
            dest = MoreDestination.ANALYTICS,
            title = "Statistika salona",
            subtitle = "Promet po periodima, načini plaćanja i učinak tima",
            icon = Icons.Default.BarChart
        ),
        MoreMenuTile(
            dest = MoreDestination.LOYALTY,
            title = "Program lojalnosti",
            subtitle = "Bodovi po posjeti, prag nagrada i popusti",
            icon = Icons.Default.Star
        ),
        MoreMenuTile(
            dest = MoreDestination.SERVICES,
            title = "Usluge i cjenovnik",
            subtitle = "${state.services.count { it.active }} aktivnih usluga salona",
            icon = Icons.Default.ContentCut
        ),
        MoreMenuTile(
            dest = MoreDestination.EMPLOYEES,
            title = "Zaposlene i smjene",
            subtitle = "${state.employees.count { it.active }} aktivnih frizerki",
            icon = Icons.Default.Badge
        ),
        MoreMenuTile(
            dest = MoreDestination.MATERIALS,
            title = "Zalihe materijala",
            subtitle = "Boje, hidrogeni, preparati i nabavke",
            icon = Icons.Default.Inventory2,
            badge = if (lowMaterials > 0) "$lowMaterials nisko" else null
        ),
        MoreMenuTile(
            dest = MoreDestination.SETTINGS,
            title = "Podešavanja salona",
            subtitle = "Radno vrijeme Pon–Ned, intervali i nalog",
            icon = Icons.Default.Settings
        )
    )

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(SalonIvory)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Moduli salona", style = MaterialTheme.typography.titleLarge)
                state.currentUser?.let { u ->
                    Text(
                        text = "${u.name} · ${if (u.isOwner) "Vlasnica" else "Frizerka"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SalonGold
                    )
                }
            }
        }

        items(tiles) { tile ->
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SalonCard),
                border = BorderStroke(1.dp, SalonBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectDestination(tile.dest) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = SalonBlushSoft,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(tile.icon, contentDescription = null, tint = SalonBlush)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tile.title, style = MaterialTheme.typography.titleMedium)
                        Text(tile.subtitle, style = MaterialTheme.typography.bodySmall, color = SalonTaupe)
                    }
                    tile.badge?.let { b ->
                        Surface(color = SalonCream, shape = RoundedCornerShape(999.dp)) {
                            Text(
                                text = b,
                                style = MaterialTheme.typography.labelSmall,
                                color = SalonCharcoal,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = SalonTaupe)
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SalonRedText),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                Text("Odjavi se (${SalonFormatters.formatDateDMY(SalonFormatters.todayIso())})")
            }
        }
    }
}

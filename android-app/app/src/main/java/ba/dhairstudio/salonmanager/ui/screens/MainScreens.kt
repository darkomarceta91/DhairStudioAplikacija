package ba.dhairstudio.salonmanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ba.dhairstudio.salonmanager.data.model.Appointment
import ba.dhairstudio.salonmanager.data.model.AppointmentStatus
import ba.dhairstudio.salonmanager.ui.theme.*
import ba.dhairstudio.salonmanager.viewmodel.SalonUiState
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun SignInScreen(
    state: SalonUiState,
    onSignIn: (String, String) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SalonIvory)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("D'Hair Studio", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(4.dp))
        Text("Salon Manager · Banja Luka", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(24.dp))

        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = SalonCard)
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email adresa osoblja") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Lozinka") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                state.errorMessage?.let {
                    Text(it, color = Color(0xFF9E2F2F), style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = { onSignIn(email, password) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SalonCharcoal)
                ) {
                    Text("Prijava u salon")
                }
            }
        }
    }
}

@Composable
fun TodayScreen(
    state: SalonUiState,
    todayIso: String,
    onSelectAppointment: (Appointment) -> Unit
) {
    val todayList = remember(state.appointments, todayIso) {
        state.appointments.filter { it.date == todayIso }.sortedBy { it.startTime }
    }
    val activeCount = todayList.count { it.statusEnum().isActive() }
    val completedCount = todayList.count { it.statusEnum() == AppointmentStatus.ZAVRSENO }
    val expectedRevenue = todayList.filter { it.statusEnum().isActive() }.sumOf { it.priceBam }
    val displayDate = runCatching {
        LocalDate.parse(todayIso).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
    }.getOrDefault(todayIso)

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(SalonIvory),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = SalonCard)
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(displayDate, color = SalonGold, style = MaterialTheme.typography.labelLarge)
                    Text(
                        "Dobrodošla, ${state.currentUser?.name ?: "Dragana"}",
                        style = MaterialTheme.typography.headlineLarge
                    )
                    Text("D'Hair Studio · Banja Luka", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryCard("Ukupno termina", "$activeCount", Modifier.weight(1f))
                SummaryCard("Završeni", "$completedCount", Modifier.weight(1f))
                SummaryCard("Prihod", "${expectedRevenue.toInt()} KM", Modifier.weight(1f))
            }
        }

        item {
            Text("Dnevni raspored", style = MaterialTheme.typography.titleLarge)
        }

        if (todayList.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = SalonCard)
                ) {
                    Text(
                        "Nema zakazanih termina za danas. Pritisnite + da dodate termin.",
                        modifier = Modifier.padding(20.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            items(todayList, key = { it.id }) { apt ->
                val bg = when (apt.statusEnum()) {
                    AppointmentStatus.POTVRDJENO -> SalonBlushSoft
                    AppointmentStatus.ZAVRSENO -> SalonGreySoft
                    AppointmentStatus.ZAKAZANO -> SalonAmberSoft
                    AppointmentStatus.OTKAZANO, AppointmentStatus.NIJE_DOSAO -> SalonRedSoft
                    AppointmentStatus.U_TOKU -> SalonCream
                }
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = bg),
                    modifier = Modifier.fillMaxWidth().clickable { onSelectAppointment(apt) }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${apt.startTime} · ${apt.customerName}",
                                fontWeight = FontWeight.SemiBold,
                                color = SalonCharcoal
                            )
                            Text(
                                "${apt.serviceName} · ${apt.employeeName} · ${apt.durationMinutes} min",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                apt.statusEnum().label,
                                style = MaterialTheme.typography.labelMedium,
                                color = SalonTaupe
                            )
                        }
                        Text(
                            "${apt.priceBam.toInt()} KM",
                            fontWeight = FontWeight.Bold,
                            color = SalonCharcoal
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SalonCard)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = SalonTaupe)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

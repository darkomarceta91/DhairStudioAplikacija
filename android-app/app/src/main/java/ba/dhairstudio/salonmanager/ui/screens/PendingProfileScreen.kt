package ba.dhairstudio.salonmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ba.dhairstudio.salonmanager.BuildConfig
import ba.dhairstudio.salonmanager.ui.theme.*

@Composable
fun PendingProfileScreen(
    uid: String?,
    email: String?,
    isMissingProfileDoc: Boolean,
    isBusy: Boolean,
    errorMessage: String?,
    onRecheck: () -> Unit,
    onSignOut: () -> Unit
) {
    val safeUid = uid ?: "Nepoznat UID"
    val safeEmail = email ?: "draganamarceta1996@gmail.com"

    Surface(
        color = SalonIvory,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = SalonCard),
                border = BorderStroke(1.dp, SalonBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Povezivanje profila salona",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "D'Hair Studio · Administratorska autorizacija",
                        style = MaterialTheme.typography.bodySmall,
                        color = SalonTaupe,
                        textAlign = TextAlign.Center
                    )

                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            color = SalonStoneBg,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SalonCharcoal.copy(alpha = 0.2f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage,
                                color = SalonCharcoal,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Surface(
                        color = SalonIvory,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, SalonBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "E-mail je verifikovan, ali klijent ne dodjeljuje sam sebi ulogu vlasnika.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = SalonCharcoal
                            )
                            Text(
                                text = if (isMissingProfileDoc) {
                                    "Administrator treba u Firebase Firestore konzoli kreirati dokument:"
                                } else {
                                    "Provjerite dokument korisničkog profila u Firebase Firestore konzoli:"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = SalonTaupe
                            )
                            Text(
                                text = "users/$safeUid",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = SalonCharcoal
                            )
                            Text(
                                text = "uid: $safeUid\nemail: $safeEmail\nname: Dragana\nrole: owner\nsalonId: ${BuildConfig.SALON_ID}\nactive: true",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = SalonTaupe
                            )
                        }
                    }

                    Button(
                        onClick = onRecheck,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, SalonGold.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SalonCharcoal,
                            contentColor = SalonGoldBright
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text(
                            text = if (isBusy) "Provjera pristupa..." else "Provjeri pristup ponovo",
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    TextButton(
                        onClick = onSignOut,
                        enabled = !isBusy
                    ) {
                        Text("Odjavi se", color = SalonTaupe)
                    }
                }
            }
        }
    }
}

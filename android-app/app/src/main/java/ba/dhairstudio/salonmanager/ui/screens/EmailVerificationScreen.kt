package ba.dhairstudio.salonmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ba.dhairstudio.salonmanager.ui.theme.*

@Composable
fun EmailVerificationScreen(
    email: String?,
    isBusy: Boolean,
    statusMessage: String?,
    errorMessage: String?,
    onResendVerification: () -> Unit,
    onCheckVerification: () -> Unit,
    onSignOut: () -> Unit
) {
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
                    .widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Potvrda e-mail adrese",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "D'Hair Studio · Zaštita pristupa salonu",
                        style = MaterialTheme.typography.bodySmall,
                        color = SalonTaupe,
                        textAlign = TextAlign.Center
                    )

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
                                text = buildString {
                                    append("E-mail adresa ovog Firebase naloga")
                                    if (!email.isNullOrBlank()) {
                                        append(" ($email)")
                                    }
                                    append(" još nije verifikovana.")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = SalonCharcoal
                            )
                            Text(
                                text = "Otvorite verifikacioni link u e-mail sandučetu, a zatim dodirnite „Provjeri verifikaciju“.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SalonTaupe
                            )
                        }
                    }

                    if (!statusMessage.isNullOrBlank()) {
                        Surface(
                            color = SalonGreenSoft,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = statusMessage,
                                color = SalonGreen,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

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

                    Button(
                        onClick = onCheckVerification,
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
                            text = if (isBusy) "Provjeravanje..." else "Provjeri verifikaciju",
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = onResendVerification,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = "Pošalji ponovo verifikacioni email",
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

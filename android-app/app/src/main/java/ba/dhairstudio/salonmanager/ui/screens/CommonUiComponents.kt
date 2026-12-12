package ba.dhairstudio.salonmanager.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ba.dhairstudio.salonmanager.R
import ba.dhairstudio.salonmanager.data.model.AppointmentStatus
import ba.dhairstudio.salonmanager.data.model.Customer
import ba.dhairstudio.salonmanager.data.model.Employee
import ba.dhairstudio.salonmanager.ui.theme.*
import java.time.LocalDate
import java.util.Locale

// Intentional status & brand accents (zero red/pink anywhere in UI)
val SalonGreen = Color(0xFF1F6B3D)
val SalonGreenSoft = Color(0xFFE9F5EE)
val SalonViberPurple = Color(0xFF7360F2)
val SalonWhatsAppGreen = Color(0xFF25D366)

val LoyaltyGoldGradient: Brush = Brush.linearGradient(
    colors = listOf(SalonGoldLight, SalonGoldSoft)
)

val HeroCardGradient: Brush = Brush.linearGradient(
    colors = listOf(SalonCard, SalonGoldSoft)
)

@DrawableRes
fun resolveEmployeeDrawable(employee: Employee?): Int {
    val avatar = employee?.avatar?.lowercase().orEmpty()
    val name = employee?.name?.lowercase().orEmpty()
    return when {
        "ana" in avatar || "ana" in name -> R.drawable.stylist_ana
        "milica" in avatar || "milica" in name -> R.drawable.stylist_milica
        "jelena" in avatar || "jelena" in name || "dragana" in avatar || "dragana" in name -> R.drawable.stylist_jelena
        else -> R.drawable.stylist_jelena
    }
}

@Composable
fun EmployeeAvatar(
    employee: Employee?,
    size: Dp = 40.dp
) {
    Image(
        painter = painterResource(id = resolveEmployeeDrawable(employee)),
        contentDescription = employee?.name ?: "Frizerka",
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .border(1.dp, SalonGoldBorder, CircleShape)
    )
}

fun statusBadgeColors(status: AppointmentStatus): Pair<Color, Color> = when (status) {
    AppointmentStatus.ZAKAZANO -> SalonGoldSoft to SalonGoldDeep
    AppointmentStatus.POTVRDJENO -> SalonGreenSoft to SalonGreen
    AppointmentStatus.U_TOKU -> SalonGoldTint to SalonGoldDeep
    AppointmentStatus.ZAVRSENO -> SalonCharcoal to SalonGoldBright
    AppointmentStatus.OTKAZANO -> SalonStoneBg to SalonCharcoal
    AppointmentStatus.NIJE_DOSAO -> SalonGreySoft to SalonTaupe
}

@Composable
fun StatusBadge(status: AppointmentStatus) {
    val (bg, fg) = statusBadgeColors(status)
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        border = if (status == AppointmentStatus.ZAKAZANO) BorderStroke(1.dp, SalonGoldBorder) else null
    ) {
        Text(
            text = status.label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun SalonChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) SalonCharcoal else SalonCard,
        contentColor = if (selected) SalonGoldBright else SalonCharcoal,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (selected) SalonGold.copy(alpha = 0.6f) else SalonBorder),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
        )
    }
}

@Composable
fun KpiMetricCard(
    title: String,
    value: String,
    subtitle: String? = null,
    accentColor: Color = SalonCharcoal,
    containerColor: Color = SalonCard,
    titleColor: Color = SalonTaupe,
    borderColor: Color = SalonBorder,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = titleColor,
                fontWeight = FontWeight.Medium,
                maxLines = 2
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontFeatureSettings = "tnum",
                    fontSize = 20.sp,
                    lineHeight = 24.sp
                ),
                color = accentColor,
                fontWeight = FontWeight.Bold,
                maxLines = 2
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    color = titleColor,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
fun ModuleHeaderBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (onBack != null) {
            Surface(
                color = SalonCard,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SalonBorder),
                modifier = Modifier
                    .size(42.dp)
                    .clickable(onClick = onBack)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Nazad",
                        tint = SalonCharcoal
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = SalonCharcoal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SalonTaupe,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun PasswordConfirmDialog(
    title: String,
    description: String,
    confirmLabel: String = "Potvrdi i obriši",
    extraCheckboxLabel: String? = null,
    onDismiss: () -> Unit,
    onConfirmWithPassword: (password: String, extraChecked: Boolean, onError: (String) -> Unit, onSuccess: () -> Unit) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var extraChecked by remember { mutableStateOf(true) }
    var isBusy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = SalonCard),
            border = BorderStroke(1.dp, SalonGoldBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = SalonGoldSoft,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SalonGoldBorder),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Lock,
                                contentDescription = null,
                                tint = SalonGoldButton,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = SalonCharcoal,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = SalonBody
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMsg = null
                    },
                    label = { Text("Lozinka naloga") },
                    singleLine = true,
                    enabled = !isBusy,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Prikaži lozinku",
                                tint = SalonTaupe
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (!extraCheckboxLabel.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isBusy) { extraChecked = !extraChecked }
                            .padding(vertical = 2.dp)
                    ) {
                        Checkbox(
                            checked = extraChecked,
                            onCheckedChange = { extraChecked = it },
                            enabled = !isBusy,
                            colors = CheckboxDefaults.colors(
                                checkedColor = SalonGoldButton,
                                checkmarkColor = Color.White
                            )
                        )
                        Text(
                            text = extraCheckboxLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = SalonCharcoal
                        )
                    }
                }

                if (!errorMsg.isNullOrBlank()) {
                    Surface(
                        color = SalonStoneBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SalonCharcoal.copy(alpha = 0.2f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMsg.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = SalonCharcoal,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SalonBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text("Odustani", color = SalonCharcoal, maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = {
                            if (password.isBlank()) {
                                errorMsg = "Unesite lozinku za potvrdu brisanja."
                                return@Button
                            }
                            isBusy = true
                            errorMsg = null
                            onConfirmWithPassword(
                                password,
                                extraChecked,
                                { err ->
                                    isBusy = false
                                    errorMsg = err
                                },
                                {
                                    isBusy = false
                                    onDismiss()
                                }
                            )
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SalonCharcoal,
                            contentColor = SalonGoldBright
                        ),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(46.dp)
                    ) {
                        Text(
                            text = if (isBusy) "Provjera..." else confirmLabel,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

fun isBirthdayNearOrToday(customer: Customer): Boolean {
    val bd = customer.birthDate?.trim().orEmpty()
    if (bd.length < 10) return false
    val today = LocalDate.now()
    val monthDay = bd.substring(5, 10) // MM-DD
    for (offset in -2L..7L) {
        val check = today.plusDays(offset)
        val mmdd = String.format(Locale.US, "%02d-%02d", check.monthValue, check.dayOfMonth)
        if (mmdd == monthDay) return true
    }
    return false
}

fun parseDecimalInput(raw: String, fallback: Double = 0.0): Double {
    return raw.trim().replace(',', '.').toDoubleOrNull() ?: fallback
}

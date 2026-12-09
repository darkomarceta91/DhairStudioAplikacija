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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ba.dhairstudio.salonmanager.R
import ba.dhairstudio.salonmanager.data.model.AppointmentStatus
import ba.dhairstudio.salonmanager.data.model.Customer
import ba.dhairstudio.salonmanager.data.model.Employee
import ba.dhairstudio.salonmanager.data.model.PaymentStatus
import ba.dhairstudio.salonmanager.ui.theme.*
import ba.dhairstudio.salonmanager.utils.SalonFormatters
import java.time.LocalDate
import java.util.Locale

val SalonGreen = Color(0xFF1E6E46)
val SalonGreenSoft = Color(0xFFE7F4ED)
val SalonBlue = Color(0xFF28558F)
val SalonBlueSoft = Color(0xFFE9F0FA)
val SalonAmberText = Color(0xFF8C5313)
val SalonRedText = Color(0xFF9E2F2F)
val SalonBorder = Color(0xFFE6DDD1)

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
            .border(1.dp, SalonBorder, CircleShape)
    )
}

fun statusBadgeColors(status: AppointmentStatus): Pair<Color, Color> = when (status) {
    AppointmentStatus.ZAKAZANO -> SalonBlueSoft to SalonBlue
    AppointmentStatus.POTVRDJENO -> SalonGreenSoft to SalonGreen
    AppointmentStatus.U_TOKU -> SalonAmberSoft to SalonAmberText
    AppointmentStatus.ZAVRSENO -> SalonBlushSoft to Color(0xFF8F3F46)
    AppointmentStatus.OTKAZANO -> SalonRedSoft to SalonRedText
    AppointmentStatus.NIJE_DOSAO -> SalonGreySoft to SalonTaupe
}

fun paymentStatusColors(status: PaymentStatus): Pair<Color, Color> = when (status) {
    PaymentStatus.PLACENO -> SalonGreenSoft to SalonGreen
    PaymentStatus.DJELIMICNO -> SalonAmberSoft to SalonAmberText
    PaymentStatus.NIJE_PLACENO -> SalonRedSoft to SalonRedText
}

@Composable
fun StatusBadge(status: AppointmentStatus) {
    val (bg, fg) = statusBadgeColors(status)
    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = status.label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun PaymentBadge(status: PaymentStatus, debtBam: Double = 0.0) {
    val (bg, fg) = paymentStatusColors(status)
    val label = if (status == PaymentStatus.DJELIMICNO && debtBam > 0.0) {
        "Dug ${SalonFormatters.formatBam(debtBam)}"
    } else {
        status.label
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
        contentColor = if (selected) Color.White else SalonCharcoal,
        shape = RoundedCornerShape(999.dp),
        border = if (selected) null else BorderStroke(1.dp, SalonBorder),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@Composable
fun KpiMetricCard(
    title: String,
    value: String,
    subtitle: String? = null,
    accentColor: Color = SalonCharcoal,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SalonCard),
        border = BorderStroke(1.dp, SalonBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = SalonTaupe,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accentColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = SalonTaupe,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(SalonCard)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Nazad",
                    tint = SalonCharcoal
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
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

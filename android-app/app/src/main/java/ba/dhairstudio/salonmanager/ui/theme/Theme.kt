package ba.dhairstudio.salonmanager.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Luxury Black, White & Champagne Gold Palette (identical to web/PWA app)
val SalonIvory = Color(0xFFFAF8F4)
val SalonCream = Color(0xFFF3EAD8)
val SalonGoldSoft = Color(0xFFF7F1E4)
val SalonGoldTint = Color(0xFFEFE4CC)
val SalonGoldLight = Color(0xFFFFFDF7)
val SalonGoldBorder = Color(0xFFDEC68E)
val SalonCard = Color(0xFFFFFFFF)
val SalonCharcoal = Color(0xFF141210)
val SalonCharcoalSoft = Color(0xFF29241F)
val SalonTaupe = Color(0xFF6F675E)
val SalonBody = Color(0xFF4D463F)
val SalonGold = Color(0xFFC59B43)
val SalonGoldBright = Color(0xFFE4C67D)
val SalonGoldButton = Color(0xFFB5892F)
val SalonGoldButtonPressed = Color(0xFF9A7222)
val SalonGoldDeep = Color(0xFF7A5A1B)
val SalonGreySoft = Color(0xFFEFECE8)
val SalonStoneBg = Color(0xFFF5F2ED)
val SalonBorder = Color(0xFFE6DFD3)

private val DHairColorScheme = lightColorScheme(
    primary = SalonCharcoal,
    onPrimary = SalonIvory,
    primaryContainer = SalonGoldSoft,
    onPrimaryContainer = SalonGoldDeep,
    secondary = SalonGoldButton,
    onSecondary = Color.White,
    secondaryContainer = SalonCream,
    onSecondaryContainer = SalonCharcoal,
    tertiary = SalonGold,
    onTertiary = SalonCharcoal,
    background = SalonIvory,
    onBackground = SalonCharcoal,
    surface = SalonCard,
    onSurface = SalonCharcoal,
    surfaceVariant = SalonGoldSoft,
    onSurfaceVariant = SalonTaupe,
    outline = SalonBorder
)

private val DHairTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        color = SalonCharcoal
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        color = SalonCharcoal
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = SalonCharcoal
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = SalonBody
    )
)

@Composable
fun DHairStudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DHairColorScheme,
        typography = DHairTypography,
        content = content
    )
}

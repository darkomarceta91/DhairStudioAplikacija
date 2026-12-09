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

val SalonIvory = Color(0xFFFAF7F2)
val SalonCream = Color(0xFFF3EDE3)
val SalonCard = Color(0xFFFFFFFF)
val SalonCharcoal = Color(0xFF221F1D)
val SalonTaupe = Color(0xFF6E655F)
val SalonBlush = Color(0xFFC4797F)
val SalonBlushSoft = Color(0xFFF9EBEC)
val SalonGold = Color(0xFFB5915B)
val SalonAmberSoft = Color(0xFFFDF1E4)
val SalonGreySoft = Color(0xFFEFECE8)
val SalonRedSoft = Color(0xFFFBEAEA)

private val DHairColorScheme = lightColorScheme(
    primary = SalonBlush,
    onPrimary = Color.White,
    primaryContainer = SalonBlushSoft,
    onPrimaryContainer = Color(0xFF8F3F46),
    secondary = SalonGold,
    onSecondary = Color.White,
    secondaryContainer = SalonCream,
    onSecondaryContainer = SalonCharcoal,
    background = SalonIvory,
    onBackground = SalonCharcoal,
    surface = SalonCard,
    onSurface = SalonCharcoal,
    surfaceVariant = SalonCream,
    onSurfaceVariant = SalonTaupe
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
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = SalonCharcoal
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = SalonTaupe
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

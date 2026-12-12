package kz.sitetracker.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kz.sitetracker.R

// The palette of the Site Tracker web app (frontend/src/styles.css), so both clients look like one product.
val Concrete = Color(0xFFE5E7E2)
val Plaster = Color(0xFFF6F7F3)
val Ink = Color(0xFF1B2A2F)
val InkSoft = Color(0xFF4F5F64)
val Line = Color(0xFFC3C9C1)
val Field = Color(0xFF7D8A86)
val Flag = Color(0xFFFF6A13)
val FlagDeep = Color(0xFFB8470A)
val Active = Color(0xFF2E7D4F)
val Paused = Color(0xFFC98A00)
val Completed = Color(0xFF3C6E9F)
val Low = Color(0xFF7C8B90)
val High = Color(0xFFC0332B)
val Danger = Color(0xFFA12A1E)
val DangerSoft = Color(0xFFFBE9E6)
val NoticeSoft = Color(0xFFE1F0E6)

val Good = Active
val Warning = Paused

val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold)
)

/** Headings use the condensed face, as on the web. */
val BarlowCondensed = FontFamily(
    Font(R.font.barlow_condensed_semi_bold, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold)
)

private val Colors = lightColorScheme(
    primary = Flag,
    onPrimary = Ink,
    primaryContainer = Color(0xFFFFE3D1),
    onPrimaryContainer = Ink,
    secondary = Ink,
    onSecondary = Plaster,
    secondaryContainer = Concrete,
    onSecondaryContainer = Ink,
    tertiary = FlagDeep,
    background = Concrete,
    onBackground = Ink,
    surface = Plaster,
    onSurface = Ink,
    surfaceVariant = Color(0xFFDFE3DC),
    onSurfaceVariant = InkSoft,
    surfaceContainer = Plaster,
    surfaceContainerHigh = Plaster,
    surfaceContainerHighest = Color(0xFFDFE3DC),
    outline = Field,
    outlineVariant = Line,
    error = Danger,
    onError = Color.White,
    errorContainer = DangerSoft,
    onErrorContainer = Danger
)

private val Typo = Typography(
    displaySmall = TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 42.sp),
    headlineLarge = TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 23.sp),
    titleSmall = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 15.sp)
)

// Square-ish corners like the web's 2-3px radius.
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(3.dp),
    medium = RoundedCornerShape(3.dp),
    large = RoundedCornerShape(4.dp),
    extraLarge = RoundedCornerShape(4.dp)
)

/** Light only, like the web app: a high-contrast palette meant to be readable outdoors on a work site. */
@Composable
fun SiteTrackerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = Typo, shapes = AppShapes, content = content)
}

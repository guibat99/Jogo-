package com.zonadecapa.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zonadecapa.R

val ObsidianBg = Color(0xFF0F1419)
val ObsidianHud = Color(0xB80F1419)
val ObsidianSurface = Color(0xE0182029)
val TacticalAmber = Color(0xFFFF7A00)
val TacticalAmberLight = Color(0xFFFFA033)
val CapaCrimson = Color(0xFFFF2A3C)
val GlooCyan = Color(0xFF00D4FF)
val BodyGold = Color(0xFFFFD60A)
val BooyahGold = Color(0xFFFFB703)
val SafeGreen = Color(0xFF39D98A)
val SlateBorder = Color(0x38FFFFFF)
val MutedText = Color(0xFFB5C2CE)

val ChakraPetchFamily = FontFamily(
    Font(R.font.chakra_petch, FontWeight.Normal),
    Font(R.font.chakra_petch, FontWeight.SemiBold),
    Font(R.font.chakra_petch, FontWeight.Bold)
)

val BarlowFamily = FontFamily(
    Font(R.font.barlow, FontWeight.Normal),
    Font(R.font.barlow, FontWeight.Medium),
    Font(R.font.barlow, FontWeight.SemiBold),
    Font(R.font.barlow, FontWeight.Bold)
)

private val ZonaDarkColors = darkColorScheme(
    primary = TacticalAmber,
    onPrimary = Color(0xFF140A00),
    secondary = GlooCyan,
    onSecondary = Color(0xFF00141A),
    tertiary = BooyahGold,
    onTertiary = Color(0xFF1A1200),
    error = CapaCrimson,
    onError = Color.White,
    background = ObsidianBg,
    onBackground = Color(0xFFF3F6F9),
    surface = ObsidianSurface,
    onSurface = Color(0xFFF3F6F9),
    surfaceVariant = Color(0xFF212C37),
    onSurfaceVariant = MutedText,
    outline = SlateBorder
)

val ZonaTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = ChakraPetchFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 42.sp,
        lineHeight = 46.sp,
        letterSpacing = 1.5.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = ChakraPetchFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 28.sp,
        letterSpacing = 1.sp
    ),
    titleMedium = TextStyle(
        fontFamily = ChakraPetchFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.6.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = BarlowFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = BarlowFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = ChakraPetchFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.8.sp
    ),
    labelSmall = TextStyle(
        fontFamily = BarlowFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.4.sp
    )
)

val ZonaShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp)
)

@Composable
fun ZonaDeCapaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ZonaDarkColors,
        typography = ZonaTypography,
        shapes = ZonaShapes,
        content = content
    )
}

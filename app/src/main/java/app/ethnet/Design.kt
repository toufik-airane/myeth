package app.ethnet

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val Paper = Color(0xFF0D1011)
internal val Wash = Color(0xFF212526)
internal val Hairline = Color(0xFF34393A)
internal val Ink = Color(0xFFF4F6F5)
internal val Muted = Color(0xFFA8B1B0)
internal val Gain = Color(0xFF65DEB9)
internal val Loss = Color(0xFFFF9387)
internal const val MASK = "••••••"

internal val compactWidth: Boolean
    @Composable get() = LocalConfiguration.current.screenWidthDp < 380 * LocalDensity.current.fontScale

internal val pageInset: Dp
    @Composable get() = if (compactWidth) 16.dp else 24.dp

private val colors = darkColorScheme(
    primary = Ink, onPrimary = Paper, secondary = Gain, onSecondary = Paper,
    background = Paper, onBackground = Ink, surface = Paper, onSurface = Ink,
    surfaceVariant = Wash, onSurfaceVariant = Muted, surfaceContainer = Color(0xFF16191A),
    outline = Muted, outlineVariant = Hairline, error = Loss, onError = Paper, surfaceTint = Paper,
)

@OptIn(ExperimentalTextApi::class)
private val sans = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(R.font.dm_sans, weight = weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    },
)

private fun type(size: Int, height: Int, tracking: Double, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = sans, fontSize = size.sp, lineHeight = height.sp,
    letterSpacing = tracking.sp, fontWeight = weight, fontFeatureSettings = "tnum",
)

private val typography = Typography(
    headlineLarge = type(42, 46, -2.0, FontWeight.SemiBold),
    headlineMedium = type(27, 34, -1.1, FontWeight.SemiBold),
    headlineSmall = type(23, 30, -.85, FontWeight.SemiBold),
    titleMedium = type(16, 22, -.35, FontWeight.SemiBold),
    bodyLarge = type(16, 24, -.25),
    bodyMedium = type(14, 20, -.15),
    bodySmall = type(12, 17, -.05),
    labelLarge = type(15, 21, -.25, FontWeight.SemiBold),
    labelMedium = type(13, 18, -.15, FontWeight.Medium),
    labelSmall = type(12, 16, -.1, FontWeight.SemiBold),
)

@Composable
internal fun EthnetTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}

@Composable
internal fun EtherMark(size: Dp) {
    Image(painterResource(R.drawable.ether), contentDescription = null, modifier = Modifier.size(size))
}

@Composable
internal fun ActionButton(label: String, add: Boolean = false, destructive: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick, shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = if (destructive) Loss else Ink),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        if (add) {
            Icon(Icons.Rounded.Add, null, Modifier.size(21.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(label, fontSize = 16.sp)
    }
}

private val ether = NumberFormat.getNumberInstance(Locale.US).apply {
    maximumFractionDigits = 6
    roundingMode = RoundingMode.HALF_UP
}
private val microEth = BigDecimal("0.000001")

internal fun eth(value: BigDecimal?): String = when {
    value == null -> "—"
    value.signum() > 0 && value < microEth -> "<0.000001 ETH"
    else -> "${ether.format(value)} ETH"
}

internal fun String.shortAddress() = "${take(6)}…${takeLast(5)}"

internal fun timestamp(millis: Long, pattern: String): String = DateTimeFormatter.ofPattern(pattern, Locale.US)
    .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(millis))

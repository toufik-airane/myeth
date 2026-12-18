package app.ethnet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Decorative portfolio covers, intentionally free of sample balances and account numbers.
@Composable
internal fun PortfolioArtwork() {
    BoxWithConstraints(
        Modifier.widthIn(max = 410.dp).fillMaxWidth().aspectRatio(360f / 285f).clearAndSetSemantics { },
    ) {
        val unit = maxWidth / 360
        fun cover(x: Int, y: Int, angle: Float) = Modifier.offset(unit * x, unit * y)
            .size(unit * 255, unit * 159).graphicsLayer {
                rotationZ = angle
                shape = RoundedCornerShape(unit * 18)
                shadowElevation = (unit * 12).toPx()
                clip = true
            }

        Box(cover(34, 35, -13f).background(Brush.linearGradient(listOf(Color(0xFFBDEFE0), Color(0xFF72CEB7))))) {
            Canvas(Modifier.matchParentSize()) {
                scale(size.width / 255f, pivot = Offset.Zero) {
                    for (i in 0..36) {
                        drawCircle(Color.White.copy(.56f), 52f + 3f * i, Offset(227f, 127f + i * .9f), style = Stroke(.65f))
                    }
                }
            }
            Icon(painterResource(R.drawable.mark), null, Modifier.padding(unit * 19).size(unit * 26), tint = Paper)
        }
        Box(cover(71, 89, 9f).background(Brush.linearGradient(listOf(Color(0xFF414B4A), Color(0xFF1E2424))))) {
            Canvas(Modifier.matchParentSize()) {
                scale(size.width / 255f, pivot = Offset.Zero) {
                    val mint = Color(0xFF85E4C7)
                    val line = Path().apply {
                        moveTo(-2f, 128f)
                        cubicTo(12f, 129f, 19f, 110f, 31f, 111f)
                        cubicTo(46f, 111f, 48f, 120f, 60f, 117f)
                        cubicTo(76f, 113f, 74f, 90f, 94f, 91f)
                        cubicTo(106f, 92f, 112f, 100f, 123f, 93f)
                        cubicTo(134f, 87f, 139f, 65f, 152f, 71f)
                        cubicTo(166f, 78f, 170f, 91f, 184f, 80f)
                        cubicTo(201f, 69f, 214f, 48f, 233f, 45f)
                    }
                    drawPath(line, mint, style = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    line.lineTo(233f, 160f)
                    line.lineTo(-2f, 160f)
                    line.close()
                    drawPath(line, Brush.verticalGradient(listOf(mint.copy(.35f), Color.Transparent), 44f, 157f))
                    drawCircle(mint.copy(.2f), 9f, Offset(233f, 45f))
                    drawCircle(mint, 4f, Offset(233f, 45f))
                }
            }
            Row(Modifier.padding(unit * 17), verticalAlignment = Alignment.CenterVertically) {
                EtherMark(unit * 23)
                Spacer(Modifier.width(unit * 5))
                Text("Ethereum", fontSize = (unit.value * 15).sp, letterSpacing = (-.45).sp, color = Ink, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private val accountColors = listOf(
    Color(0xFF00866C), Color(0xFF6662B9), Color(0xFF4377B6),
    Color(0xFFBE6735), Color(0xFFBD5078), Color(0xFF74833E),
)

@Composable
internal fun Identicon(address: String) {
    val hash = remember(address) { address.hashCode().toUInt() }
    val color = accountColors[(hash % accountColors.size.toUInt()).toInt()]
    Canvas(Modifier.size(43.dp).clip(CircleShape)) {
        drawRect(color.copy(.16f))
        rotate((hash shr 8).toFloat() % 360f) {
            drawCircle(color.copy(.44f), size.width * .51f, Offset(size.width * .25f, size.height * .76f))
            drawCircle(color, size.width * .46f, Offset(size.width * .82f, size.height * .74f))
            drawCircle(Ink.copy(.8f), size.width * .2f, Offset(size.width * .39f, size.height * .32f))
        }
    }
}

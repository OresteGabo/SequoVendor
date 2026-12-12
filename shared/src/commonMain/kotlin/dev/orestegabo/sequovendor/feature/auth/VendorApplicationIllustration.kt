package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign

@Composable
internal fun VendorApplicationIllustration(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val paper = lerp(colors.surface, colors.tertiaryContainer, .27f)
    val amber = lerp(colors.tertiaryContainer, colors.tertiary, .27f)
    val ink = lerp(colors.onTertiaryContainer, colors.tertiary, .25f)
    val glass = lerp(colors.primaryContainer, paper, .35f)

    Canvas(
        modifier.fillMaxWidth().height(136.dp).background(
            brush = Brush.linearGradient(
                listOf(lerp(paper, colors.tertiaryContainer, .60f), paper),
            ),
            shape = SequoDesign.CardShape,
        ),
    ) {
        val fit = minOf(size.width / 240f, size.height / 136f)
        translate((size.width - 240f * fit) / 2f, (size.height - 136f * fit) / 2f) {
            scale(fit, pivot = Offset.Zero) {
                drawOval(ink.copy(alpha = .10f), Offset(41f, 113f), Size(158f, 11f))
                for ((point, radius) in listOf(
                    Offset(43f, 70f) to 5f,
                    Offset(190f, 36f) to 8f,
                    Offset(205f, 56f) to 4f,
                )) {
                    val sparkle = Path().apply {
                        moveTo(point.x, point.y - radius)
                        quadraticTo(point.x + 1f, point.y - 1f, point.x + radius, point.y)
                        quadraticTo(point.x + 1f, point.y + 1f, point.x, point.y + radius)
                        quadraticTo(point.x - 1f, point.y + 1f, point.x - radius, point.y)
                        quadraticTo(point.x - 1f, point.y - 1f, point.x, point.y - radius)
                        close()
                    }
                    drawPath(sparkle, amber)
                }

                val clock = Offset(70f, 38f)
                drawCircle(amber, 19f, clock)
                drawCircle(ink, 19f, clock, style = Stroke(1.6f))
                drawCircle(paper, 15.5f, clock)
                drawLine(ink, Offset(70f, 30f), clock, 1.7f, StrokeCap.Round)
                drawLine(ink, clock, Offset(65f, 42f), 1.7f, StrokeCap.Round)
                drawCircle(ink, 1.6f, clock)

                val facade = Offset(76f, 57f)
                val facadeSize = Size(94f, 59f)
                drawRoundRect(paper, facade, facadeSize, CornerRadius(3f))
                drawRoundRect(ink, facade, facadeSize, CornerRadius(3f), style = Stroke(1.7f))
                drawRoundRect(amber, Offset(86f, 77f), Size(23f, 39f), CornerRadius(2f))
                drawRoundRect(ink, Offset(86f, 77f), Size(23f, 39f), CornerRadius(2f), style = Stroke(1.5f))
                drawRoundRect(paper, Offset(90f, 82f), Size(15f, 16f), CornerRadius(1f))
                drawCircle(ink, 1.4f, Offset(103f, 104f))

                val window = Offset(117f, 77f)
                val windowSize = Size(42f, 27f)
                drawRoundRect(glass, window, windowSize, CornerRadius(2f))
                drawLine(paper, Offset(121f, 91f), Offset(133f, 80f), 3f, StrokeCap.Round)
                drawLine(paper, Offset(123f, 99f), Offset(143f, 80f), 2f, StrokeCap.Round)
                drawLine(ink, Offset(138f, 78f), Offset(138f, 103f), 1.4f)
                drawRoundRect(ink, window, windowSize, CornerRadius(2f), style = Stroke(1.5f))
                drawLine(amber, Offset(116f, 106f), Offset(160f, 106f), 3f, StrokeCap.Round)

                drawRoundRect(amber, Offset(78f, 37f), Size(90f, 12f), CornerRadius(3f))
                drawRoundRect(ink, Offset(78f, 37f), Size(90f, 12f), CornerRadius(3f), style = Stroke(1.6f))
                repeat(7) { index ->
                    val topLeft = 78f + index * (90f / 7f)
                    val left = 66f + index * 16f
                    val awningStripe = Path().apply {
                        moveTo(topLeft, 45f)
                        lineTo(topLeft + 90f / 7f, 45f)
                        lineTo(left + 16f, 62f)
                        quadraticTo(left + 16f, 71f, left + 8f, 71f)
                        quadraticTo(left, 71f, left, 62f)
                        close()
                    }
                    drawPath(awningStripe, if (index % 2 == 0) amber else paper)
                    drawPath(awningStripe, ink, style = Stroke(1.25f))
                }
                drawLine(ink.copy(alpha = .7f), Offset(57f, 116f), Offset(184f, 116f), 1.6f, StrokeCap.Round)

                val lens = Offset(171f, 88f)
                drawLine(colors.primary, Offset(181f, 99f), Offset(196f, 114f), 7f, StrokeCap.Round)
                drawCircle(glass.copy(alpha = .75f), 13f, lens)
                drawCircle(colors.primary, 13f, lens, style = Stroke(3f))
                drawLine(paper, Offset(165f, 87f), Offset(170f, 82f), 2.4f, StrokeCap.Round)
            }
        }
    }
}

package com.gelgo.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 달토의 기분 — 프로토타입 v3 마스코트와 같은 7가지 */
enum class Mood { HAPPY, WAVE, CHEER, THINK, SLEEPY, WORRY, PROMISE }

private val N = Color(0xFF0E2470)
private val ST = Color(0xFFE0B13C)
private val BodyBrush = Brush.radialGradient(
    listOf(Color(0xFFFFF6CC), Color(0xFFFBE27F), Color(0xFFF1C64A)),
    center = Offset(48f, 52f), radius = 52f,
)

/**
 * 달토 — 달처럼 둥근 토큰 요정. 새끼손가락 약속을 지키면 머리 위 별이 반짝인다.
 * 120×120 좌표계(프로토타입 SVG viewBox)에 그린 뒤 크기에 맞춰 늘린다.
 */
@Composable
fun Dalto(mood: Mood = Mood.HAPPY, size: Dp = 64.dp, bob: Boolean = true, modifier: Modifier = Modifier) {
    val anim by rememberInfiniteTransition(label = "bob").animateFloat(
        initialValue = 0f, targetValue = -3f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "bobY",
    )
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension / 120f
        val bobY = if (bob) anim else 0f
        translate(top = bobY * s) {
            scale(s, s, pivot = Offset.Zero) { drawDalto(mood) }
        }
    }
}

private fun path(block: Path.() -> Unit) = Path().apply(block)

private fun DrawScope.arm(cx: Float, cy: Float, rot: Float) {
    rotate(rot, pivot = Offset(cx, cy)) {
        drawOval(BodyBrush, Offset(cx - 7.5f, cy - 12f), Size(15f, 24f))
        drawOval(ST, Offset(cx - 7.5f, cy - 12f), Size(15f, 24f), style = Stroke(2f))
    }
}

private fun DrawScope.ovalEye(x: Float, y: Float) {
    drawOval(N, Offset(x - 4.4f, y - 5.6f), Size(8.8f, 11.2f))
    drawCircle(Color.White, 1.6f, Offset(x + 1.5f, y - 2f))
}

private fun DrawScope.line(p: Path, color: Color, w: Float) =
    drawPath(p, color, style = Stroke(w, cap = StrokeCap.Round))

private fun DrawScope.drawDalto(mood: Mood) {
    // 장식
    when (mood) {
        Mood.CHEER -> {
            val sp = path {
                moveTo(10f, 30f); lineTo(12f, 35f); lineTo(17f, 37f); lineTo(12f, 39f); lineTo(10f, 44f)
                lineTo(8f, 39f); lineTo(3f, 37f); lineTo(8f, 35f); close()
                moveTo(108f, 22f); lineTo(109.6f, 26f); lineTo(113.6f, 27.6f); lineTo(109.6f, 29.2f); lineTo(108f, 33.2f)
                lineTo(106.4f, 29.2f); lineTo(102.4f, 27.6f); lineTo(106.4f, 26f); close()
            }
            drawPath(sp, Color(0xFFFDE899)); drawPath(sp, ST, style = Stroke(1f))
        }
        Mood.WORRY -> {
            val drop = path { moveTo(90f, 44f); quadraticBezierTo(85f, 52f, 90f, 55f); quadraticBezierTo(95f, 52f, 90f, 44f); close() }
            drawPath(drop, Color(0xFF9CD3F5))
        }
        Mood.THINK -> {
            val q = path {
                moveTo(97f, 22f); quadraticBezierTo(97f, 15f, 104f, 15f); quadraticBezierTo(111f, 15f, 111f, 21f)
                quadraticBezierTo(111f, 26f, 104f, 28f); lineTo(104f, 32f)
            }
            line(q, N, 3f)
            drawCircle(N, 1.9f, Offset(104f, 37.5f))
        }
        Mood.SLEEPY -> {
            val z1 = path { moveTo(88f, 24f); lineTo(97f, 24f); lineTo(88f, 33f); lineTo(97f, 33f) }
            val z2 = path { moveTo(101f, 12f); lineTo(107f, 12f); lineTo(101f, 18f); lineTo(107f, 18f) }
            line(z1, Color(0xFFF6D45E), 2.4f); line(z2, Color(0xFFF6D45E), 2f)
        }
        else -> Unit
    }

    // 팔
    when (mood) {
        Mood.CHEER -> { arm(22f, 42f, -32f); arm(98f, 42f, 32f) }
        Mood.WAVE -> { arm(23f, 76f, 28f); arm(99f, 44f, 30f) }
        Mood.PROMISE -> {
            arm(23f, 76f, 28f); arm(99f, 46f, 24f)
            val pinky = path { moveTo(103f, 36f); lineTo(108f, 25f) }
            line(pinky, ST, 7f); line(pinky, Color(0xFFFCE48E), 3.6f)
        }
        Mood.THINK -> { arm(23f, 76f, 28f); arm(80f, 88f, -70f) }
        else -> { arm(23f, 76f, 28f); arm(97f, 76f, -28f) }
    }

    // 발
    listOf(48f, 72f).forEach { x ->
        drawOval(Color(0xFFF1C64A), Offset(x - 9f, 104f - 5.5f), Size(18f, 11f))
        drawOval(ST, Offset(x - 9f, 104f - 5.5f), Size(18f, 11f), style = Stroke(1.5f))
    }

    // 더듬이 + 별
    line(path { moveTo(60f, 28f); lineTo(60f, 18f) }, ST, 3f)
    if (mood == Mood.PROMISE || mood == Mood.CHEER) drawCircle(Color(0xFFFDE899).copy(alpha = .45f), 11f, Offset(60f, 11f))
    val star = path {
        moveTo(60f, 3f); lineTo(62.8f, 9.2f); lineTo(69f, 12f); lineTo(62.8f, 14.8f); lineTo(60f, 21f)
        lineTo(57.2f, 14.8f); lineTo(51f, 12f); lineTo(57.2f, 9.2f); close()
    }
    drawPath(star, Color(0xFFFDE899), style = Fill)
    drawPath(star, ST, style = Stroke(1.6f))

    // 몸통
    drawCircle(BodyBrush, 38f, Offset(60f, 66f))
    drawCircle(ST, 38f, Offset(60f, 66f), style = Stroke(2.2f))
    drawCircle(Color(0xFFFFF7D2).copy(alpha = .85f), 31f, Offset(60f, 66f), style = Stroke(2.4f))
    line(path { moveTo(33f, 54f); quadraticBezierTo(37f, 40f, 50f, 35f) }, Color.White.copy(alpha = .75f), 4f)
    drawOval(Color(0xFFF4A193).copy(alpha = .75f), Offset(34f, 70.4f), Size(12f, 7.2f))
    drawOval(Color(0xFFF4A193).copy(alpha = .75f), Offset(74f, 70.4f), Size(12f, 7.2f))

    // 눈썹·눈
    if (mood == Mood.WORRY) {
        line(path { moveTo(40f, 54f); lineTo(51f, 50f); moveTo(80f, 54f); lineTo(69f, 50f) }, N, 2.6f)
    }
    when (mood) {
        Mood.CHEER -> line(path {
            moveTo(41f, 64f); quadraticBezierTo(47f, 56f, 53f, 64f)
            moveTo(67f, 64f); quadraticBezierTo(73f, 56f, 79f, 64f)
        }, N, 3.2f)
        Mood.SLEEPY -> line(path {
            moveTo(41f, 63f); quadraticBezierTo(47f, 68f, 53f, 63f)
            moveTo(67f, 63f); quadraticBezierTo(73f, 68f, 79f, 63f)
        }, N, 3f)
        Mood.THINK -> { ovalEye(49f, 60f); ovalEye(75f, 60f) }
        else -> { ovalEye(47f, 63f); ovalEye(73f, 63f) }
    }

    // 입
    when (mood) {
        Mood.CHEER -> {
            drawPath(path { moveTo(51f, 72f); quadraticBezierTo(60f, 86f, 69f, 72f); close() }, N)
            drawPath(path { moveTo(55f, 79f); quadraticBezierTo(60f, 83f, 65f, 79f); quadraticBezierTo(60f, 76f, 55f, 79f); close() }, Color(0xFFF08C7E))
        }
        Mood.SLEEPY -> drawOval(N, Offset(56.6f, 73.4f), Size(6.8f, 5.2f))
        Mood.THINK -> line(path { moveTo(55f, 77f); lineTo(66f, 75f) }, N, 3f)
        Mood.WORRY -> line(path {
            moveTo(51f, 78f); quadraticBezierTo(55.5f, 73f, 60f, 78f); quadraticBezierTo(64.5f, 83f, 69f, 78f)
        }, N, 2.8f)
        else -> line(path { moveTo(53f, 74f); quadraticBezierTo(60f, 81f, 67f, 74f) }, N, 3f)
    }
}

package com.geolgo.app.ui.theme

import androidx.compose.material3.MaterialTheme
import com.geolgo.app.R
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 걸고 팔레트 (UI 개편 2단계): 로고·마스코트·배경에 있는 색만 쓴다.
 * 남색(모자·로고 바탕), 부드러운 하늘색(배경), 크림, 연노랑(모자 별·로고 달).
 * 예전 이름(Butter, Navy …)은 다른 화면이 그대로 쓰도록 남기고 값만 바꿨다.
 */
object G {
    val Navy = Color(0xFF26315E)
    val NavyD = Color(0xFF1B2448)
    val Navy2 = Color(0xFF3B4A82)
    val NavySoft = Color(0xFFE8EEF9)   // 부드러운 하늘색
    val Sky = Color(0xFFCFDDF3)
    val Butter = Color(0xFFFFE8A6)     // 연노랑 (로고의 달)
    val ButterD = Color(0xFFF3D07A)
    val ButterL = Color(0xFFFFF6DC)
    val Cream = Color(0xFFFFF9EF)
    val Ink = Color(0xFF2A2F4F)
    val Muted = Color(0xFF7A7F98)
    val Line = Color(0xFFEDE6D8)
    val Coral = Color(0xFFEE9A8E)      // 볼터치 (알림 배지 정도에만)
    val Green = Color(0xFF3FA57A)
    val Orange = Color(0xFFE8A33B)
    val Red = Color(0xFFE5484D)
    val White = Color.White
}

/** 그라데이션. screen = 화면 배경(버튼 제외): 위 하늘색 → 가운데 크림 → 아래 연노랑 */
object GBrush {
    val screen = Brush.verticalGradient(
        0f to Color(0xFFEDF2FB),
        0.5f to Color(0xFFFFF9EF),
        1f to Color(0xFFFFF2D6),
    )
    val primary = Brush.verticalGradient(listOf(G.Navy2, G.Navy))
    val butter = Brush.verticalGradient(listOf(Color(0xFFFFF7DE), G.Butter))
    val soft = Brush.verticalGradient(listOf(Color.White, Color(0xFFF7F9FE)))
}

/** 로고 글씨체: Fredoka Bold (둥글고 귀여운 영문, SIL OFL) */
val LogoFont = FontFamily(Font(R.font.fredoka_bold, FontWeight.Bold))

object GText {
    val display = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = G.Navy)
    val section = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = G.Ink)
    val body = TextStyle(fontSize = 15.sp, color = G.Ink, lineHeight = 22.sp)
    val bodyBold = body.copy(fontWeight = FontWeight.Bold)
    val small = TextStyle(fontSize = 13.sp, color = G.Muted, lineHeight = 19.sp)
    val tiny = TextStyle(fontSize = 12.sp, color = G.Muted)
}

@Composable
fun GelgoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = G.Navy,
            onPrimary = Color.White,
            secondary = G.ButterD,
            onSecondary = G.Navy,
            background = G.Cream,
            surface = Color.White,
            onSurface = G.Ink,
            onBackground = G.Ink,
            error = G.Red,
        ),
        content = content,
    )
}

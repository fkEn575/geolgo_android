package com.gelgo.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** 프로토타입 v3 색 (CSS 변수와 같은 값) */
object G {
    val Navy = Color(0xFF0E2470)
    val NavyD = Color(0xFF08184F)
    val Navy2 = Color(0xFF1D3A8F)
    val NavySoft = Color(0xFFE7EBF7)
    val Butter = Color(0xFFFDE899)
    val ButterD = Color(0xFFF6D45E)
    val ButterL = Color(0xFFFFF7D9)
    val Cream = Color(0xFFFFFCF2)
    val Ink = Color(0xFF16204A)
    val Muted = Color(0xFF6B7394)
    val Line = Color(0xFFE6E2D3)
    val Coral = Color(0xFFEE7A68)
    val Green = Color(0xFF2E9E6A)
    val Orange = Color(0xFFE8A33B)
    val Red = Color(0xFFE5484D)
    val White = Color.White
}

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

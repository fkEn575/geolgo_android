package com.gelgo.app.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.gelgo.app.domain.TokenTransaction
import com.gelgo.app.ui.theme.G
import com.gelgo.app.ui.theme.GText
import java.util.Base64

/** "**굵게**" 표기를 굵은 글씨로 바꾼 문장 */
fun rich(text: String, boldColor: Color = G.Navy): AnnotatedString = buildAnnotatedString {
    val parts = text.split("**")
    parts.forEachIndexed { i, p ->
        if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = boldColor)) { append(p) } else append(p)
    }
}

@Composable
fun GCard(
    modifier: Modifier = Modifier,
    background: Color = Color.White,
    border: Color = G.Line,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .border(1.dp, border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
        content = content,
    )
}

@Composable
fun SectionTitle(title: String, trailing: String? = null, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
        Text(title, style = GText.section, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, style = GText.small)
    }
}

enum class BtnStyle { PRIMARY, YELLOW, LINE, GHOST, RED }

@Composable
fun GButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: BtnStyle = BtnStyle.PRIMARY,
    enabled: Boolean = true,
    small: Boolean = false,
) {
    val (bg, fg, bd) = when (style) {
        BtnStyle.PRIMARY -> Triple(G.Navy, Color.White, G.Navy)
        BtnStyle.YELLOW -> Triple(G.Butter, G.Navy, G.ButterD)
        BtnStyle.LINE -> Triple(Color.White, G.Ink, G.Line)
        BtnStyle.GHOST -> Triple(G.NavySoft, G.Navy, G.NavySoft)
        BtnStyle.RED -> Triple(Color(0xFFFDECEA), G.Red, Color(0xFFF7C7C2))
    }
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (enabled) bg else bg.copy(alpha = .45f))
            .border(1.dp, if (enabled) bd else bd.copy(alpha = .45f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (small) 12.dp else 16.dp, vertical = if (small) 8.dp else 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = if (enabled) fg else fg.copy(alpha = .6f), fontWeight = FontWeight.Bold,
            fontSize = if (small) 13.sp else 15.sp, textAlign = TextAlign.Center,
        )
    }
}

enum class TagKind { NEUTRAL, YELLOW, ORANGE, GREEN, RED, NAVY }

@Composable
fun Tag(text: String, kind: TagKind = TagKind.NEUTRAL) {
    val (bg, fg) = when (kind) {
        TagKind.NEUTRAL -> G.NavySoft to G.Navy
        TagKind.YELLOW -> G.ButterL to Color(0xFF8A6A00)
        TagKind.ORANGE -> Color(0xFFFFF0E0) to Color(0xFFB45F06)
        TagKind.GREEN -> Color(0xFFE4F5EC) to G.Green
        TagKind.RED -> Color(0xFFFDECEA) to G.Red
        TagKind.NAVY -> G.Navy to Color.White
    }
    Text(
        text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(bg).padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

/** 달토 + 말풍선 */
@Composable
fun DaltoTalk(mood: Mood, text: AnnotatedString, warnLevel: Int = 0, dark: Boolean = false) {
    val bubbleBg = when {
        dark -> Color.White.copy(alpha = .1f)
        warnLevel >= 2 -> Color(0xFFFDECEA)
        warnLevel == 1 -> G.ButterL
        else -> Color.White
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Dalto(mood, 62.dp)
        Spacer(Modifier.width(8.dp))
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(bubbleBg)
                .border(1.dp, if (dark) Color.Transparent else G.Line, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
            Text("달토", color = Color(0xFFC9940A), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
            Text(text, color = if (dark) Color.White else G.Ink, fontSize = 14.5.sp, lineHeight = 21.sp)
        }
    }
}

/** 남색 큰 카드 (잔액) — 오른쪽 위에 달 */
@Composable
fun HeroCard(label: String, value: Int, meter: Float, chips: List<String>) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(G.Navy)
    ) {
        Canvas(Modifier.matchParentSize()) {
            // 프로토타입: 오른쪽 위로 30dp 삐져나간 지름 140dp 달
            val r = 70.dp.toPx()
            val c = Offset(size.width - 40.dp.toPx(), 40.dp.toPx())
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFFFF3BE), Color(0xFFF9D96A)), center = Offset(c.x - r * .2f, c.y - r * .2f), radius = r),
                radius = r, center = c, alpha = .95f,
            )
        }
        Column(Modifier.padding(20.dp)) {
            Text(label, color = Color(0xFFB9C5EE), fontSize = 13.sp)
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$value", color = G.Butter, fontSize = 52.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 56.sp)
                Text("토큰", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            }
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(10.dp).clip(RoundedCornerShape(99.dp)).background(Color.White.copy(alpha = .15f))) {
                Box(Modifier.fillMaxWidth(meter.coerceIn(0f, 1f)).height(10.dp).clip(RoundedCornerShape(99.dp)).background(G.Butter))
            }
            ChipsRow(chips)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipsRow(chips: List<String>) {
    FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        chips.forEach {
            Text(it, color = Color.White, fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(Color.White.copy(alpha = .12f)).padding(horizontal = 10.dp, vertical = 5.dp))
        }
    }
}

/** 앱 아이콘 — 이 기기에 설치돼 있으면 진짜 아이콘, 아니면 글자 아이콘 */
@Composable
fun AppIcon(pkg: String, label: String, color: Long, size: Dp = 44.dp) {
    val context = LocalContext.current
    val icon: ImageBitmap? = remember(pkg) {
        runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
    }
    if (icon != null) {
        Image(BitmapPainter(icon), label, Modifier.size(size).clip(RoundedCornerShape(size * 0.27f)))
    } else {
        Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.27f)).background(Color(color)), contentAlignment = Alignment.Center) {
            Text(label.take(1), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.42f).sp)
        }
    }
}

@Composable
fun Coin(size: Dp = 16.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFFFFF3BE), Color(0xFFF1C64A)))).border(1.dp, Color(0xFFE0B13C), CircleShape))
}

@Composable
fun Warn(text: String, level: Int) {
    val bg = if (level >= 2) Color(0xFFFDECEA) else G.ButterL
    val fg = if (level >= 2) G.Red else Color(0xFF8A6A00)
    Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp,
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(14.dp)).background(bg).padding(12.dp))
}

/** 칩 선택 줄 (배수·환산율 고르기) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { o ->
            val on = o == selected
            Text(
                label(o), fontWeight = FontWeight.Bold, fontSize = 13.sp,
                color = if (on) Color.White else G.Ink,
                modifier = Modifier.clip(RoundedCornerShape(99.dp))
                    .background(if (on) G.Navy else Color.White)
                    .border(1.dp, if (on) G.Navy else G.Line, RoundedCornerShape(99.dp))
                    .clickable { onSelect(o) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
fun LedgerRow(tx: TokenTransaction, timeText: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(tx.description, style = GText.body.copy(fontSize = 14.sp))
            Text(timeText, style = GText.tiny)
        }
        val plus = tx.amount > 0
        Text(
            (if (plus) "+" else "") + tx.amount, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp,
            color = if (plus) G.Green else G.Red,
        )
    }
}

@Composable
fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(G.Line))

@Composable
fun BytesImage(bytes: ByteArray?, modifier: Modifier = Modifier, crop: Boolean = true) {
    val bmp = remember(bytes) { bytes?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() } }
    if (bmp != null) Image(BitmapPainter(bmp), null, modifier, contentScale = if (crop) ContentScale.Crop else ContentScale.Fit)
    else Box(modifier.background(G.NavySoft), contentAlignment = Alignment.Center) { Text("사진 없음", style = GText.small) }
}

@Composable
fun Base64Image(b64: String?, modifier: Modifier = Modifier) {
    val bytes = remember(b64) { b64?.let { runCatching { Base64.getDecoder().decode(it) }.getOrNull() } }
    if (bytes != null) BytesImage(bytes, modifier, crop = false)
}

@Composable
fun RowScope.Stat(k: String, v: String) {
    Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(G.NavySoft).padding(12.dp)) {
        Text(k, style = GText.tiny)
        Text(v, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = G.Navy)
    }
}

fun fmtX(m: Double): String = "×" + if (m == Math.floor(m)) m.toInt().toString() else "%.1f".format(m)
fun fmtNum(d: Double): String = if (d == Math.floor(d)) d.toInt().toString() else "%.1f".format(d)
fun fmtMin(m: Int): String = if (m >= 60) "${m / 60}시간" + (if (m % 60 > 0) " ${m % 60}분" else "") else "${m}분"

fun ago(ts: Long, now: Long = System.currentTimeMillis()): String {
    val d = (now - ts) / 1000
    return when {
        d < 60 -> "방금"
        d < 3600 -> "${d / 60}분 전"
        d < 86400 -> "${d / 3600}시간 전"
        else -> "${d / 86400}일 전"
    }
}

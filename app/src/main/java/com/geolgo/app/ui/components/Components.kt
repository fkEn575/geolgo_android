package com.geolgo.app.ui.components

import androidx.compose.runtime.collectAsState
import com.geolgo.app.infra.AppContainer
import android.graphics.BitmapFactory
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Attractions
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.DinnerDining
import androidx.compose.material.icons.rounded.Fastfood
import androidx.compose.material.icons.rounded.Icecream
import androidx.compose.material.icons.rounded.LocalPizza
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.res.painterResource
import com.geolgo.app.R
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import com.geolgo.app.ui.theme.GBrush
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
import com.geolgo.app.domain.TokenTransaction
import com.geolgo.app.ui.theme.G
import com.geolgo.app.ui.theme.GText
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

/**
 * 둥근 알약 모양 버튼. 은은한 그라데이션 + 색이 살짝 도는 그림자, 누르면 살짝 작아진다.
 * 색 이름은 예전 그대로 두었다: PRIMARY=남색, YELLOW=연노랑, LINE=흰색, GHOST=하늘색.
 */
@Composable
fun GButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: BtnStyle = BtnStyle.PRIMARY,
    enabled: Boolean = true,
    small: Boolean = false,
    icon: ImageVector? = null,
) {
    val (bg, fg, glow) = when (style) {
        BtnStyle.PRIMARY -> Triple(GBrush.primary, Color.White, G.Navy2)
        BtnStyle.YELLOW -> Triple(GBrush.butter, G.Navy, G.ButterD)
        BtnStyle.LINE -> Triple(GBrush.soft, G.Ink, G.Line)
        BtnStyle.GHOST -> Triple(SolidColor(G.NavySoft), G.Navy, G.Sky)
        BtnStyle.RED -> Triple(SolidColor(Color(0xFFFDECEA)), G.Red, Color(0xFFF7C7C2))
    }
    val shape = RoundedCornerShape(50)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "btnScale")
    val lift = if (!enabled || style == BtnStyle.GHOST || style == BtnStyle.RED) 0.dp else if (small) 3.dp else 6.dp
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else .5f }
            .shadow(lift, shape, ambientColor = glow, spotColor = glow)
            .clip(shape)
            .background(bg)
            .then(if (style == BtnStyle.LINE) Modifier.border(1.dp, G.Line, shape) else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = if (small) 14.dp else 20.dp, vertical = if (small) 9.dp else 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, tint = fg, modifier = Modifier.padding(end = 6.dp).size(if (small) 16.dp else 19.dp))
            }
            Text(
                text, color = fg, fontWeight = FontWeight.Bold,
                fontSize = if (small) 13.sp else 16.sp, textAlign = TextAlign.Center,
            )
        }
    }
}

/** 단색 아이콘 + 글자 한 줄 (이모지 대신). 아이콘 색은 글자 색을 따른다. */
@Composable
fun IconText(
    icon: ImageVector, text: String, style: TextStyle = GText.small, modifier: Modifier = Modifier,
    tint: Color = style.color, textAlign: TextAlign? = null,
) {
    Row(modifier, verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = tint, modifier = Modifier.padding(top = 1.dp, end = 6.dp).size((style.fontSize.value + 3).dp))
        Text(text, style = style, textAlign = textAlign)
    }
}

/** 보상 아이콘: 저장값은 키("game" 등). 예전에 이모지로 저장된 보상도 같은 아이콘으로 보여 준다. */
val REWARD_ICON_KEYS = listOf("game", "icecream", "movie", "book", "pizza", "park", "shopping", "soccer", "art", "pet", "chicken", "pasta")

fun rewardIcon(key: String?): ImageVector = when (key) {
    "game", "🎮" -> Icons.Rounded.SportsEsports
    "icecream", "🍦" -> Icons.Rounded.Icecream
    "movie", "🎬" -> Icons.Rounded.Movie
    "book", "📚" -> Icons.AutoMirrored.Rounded.MenuBook
    "pizza", "🍕" -> Icons.Rounded.LocalPizza
    "park", "🎡" -> Icons.Rounded.Attractions
    "shopping", "🛍️", "🛍" -> Icons.Rounded.ShoppingBag
    "soccer", "⚽" -> Icons.Rounded.SportsSoccer
    "art", "🎨" -> Icons.Rounded.Palette
    "pet", "🐶" -> Icons.Rounded.Pets
    "chicken", "🍗" -> Icons.Rounded.Fastfood
    "pasta", "🍝" -> Icons.Rounded.DinnerDining
    else -> Icons.Rounded.CardGiftcard
}

/** 보상 아이콘을 연노랑 둥근 타일에 담아 보여 준다 */
@Composable
fun RewardIcon(key: String?, size: Dp = 46.dp, selected: Boolean = false) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * .32f)).background(if (selected) G.Navy else G.ButterL),
        contentAlignment = Alignment.Center,
    ) {
        Icon(rewardIcon(key), null, tint = if (selected) Color.White else G.Navy, modifier = Modifier.size(size * .52f))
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

/** 핑키 + 말풍선 */
@Composable
fun PinkyTalk(mood: Mood, text: AnnotatedString, warnLevel: Int = 0, dark: Boolean = false) {
    val bubbleBg = when {
        dark -> Color.White.copy(alpha = .1f)
        warnLevel >= 2 -> Color(0xFFFDECEA)
        warnLevel == 1 -> G.ButterL
        else -> Color.White
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        PinkyFace(50.dp)
        Spacer(Modifier.width(10.dp))
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(bubbleBg)
                .border(1.dp, if (dark) Color.Transparent else G.Line, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
            Text("핑키", color = if (dark) G.Butter else G.Navy2, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
            Text(text, color = if (dark) Color.White else G.Ink, fontSize = 14.5.sp, lineHeight = 21.sp)
        }
    }
}

/** 남색 큰 카드 (잔액) — 오른쪽 위에 핑키(상반신)가 빼꼼 */
@Composable
fun HeroCard(label: String, value: Int, meter: Float, chips: List<String>) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(G.Navy)
    ) {
        // 핑키 뒤 은은한 달빛 + 아래쪽은 카드 속으로 스르륵 사라지게
        Box(
            Modifier.align(Alignment.TopEnd).offset(x = 30.dp, y = (-30).dp).size(150.dp).clip(CircleShape)
                .background(Brush.radialGradient(listOf(G.Butter.copy(alpha = .55f), Color.Transparent))),
        )
        Image(
            painterResource(R.drawable.pinky_upper), null,
            Modifier.align(Alignment.TopEnd).padding(top = 6.dp).offset(x = 8.dp).size(128.dp)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(.65f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                },
            contentScale = ContentScale.Fit,
        )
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

/**
 * 앱 아이콘 — ① 이 기기에 설치돼 있으면 진짜 아이콘
 *            ② 자녀 폰이 올려 둔 아이콘 (보호자 폰에 그 앱이 없을 때, AppIconSync)
 *            ③ res/drawable-nodpi/appicon_<패키지 이름의 . 을 _ 로> 그림 (예: appicon_com_instagram_android.png)
 *            ④ 그것도 없으면 글자 아이콘
 */
@Composable
fun AppIcon(pkg: String, label: String, color: Long, size: Dp = 44.dp) {
    val context = LocalContext.current
    val remoteIcons by AppContainer.store.appIcons.collectAsState()
    val remoteBytes = remoteIcons[pkg]
    val local: ImageBitmap? = remember(pkg) {
        runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
    }
    val remote: ImageBitmap? = remember(pkg, remoteBytes) {
        if (local != null || remoteBytes == null) null
        else runCatching { BitmapFactory.decodeByteArray(remoteBytes, 0, remoteBytes.size)?.asImageBitmap() }.getOrNull()
    }
    val bundled: ImageBitmap? = remember(pkg) {
        runCatching {
            val id = context.resources.getIdentifier("appicon_" + pkg.replace('.', '_'), "drawable", context.packageName)
            if (id != 0) BitmapFactory.decodeResource(context.resources, id)?.asImageBitmap() else null
        }.getOrNull()
    }
    val icon = local ?: remote ?: bundled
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
fun Warn(text: String, level: Int, icon: ImageVector = Icons.Rounded.WarningAmber) {
    val bg = if (level >= 2) Color(0xFFFDECEA) else G.ButterL
    val fg = if (level >= 2) G.Red else Color(0xFF8A6A00)
    IconText(
        icon, text, TextStyle(color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp),
        Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(14.dp)).background(bg).padding(12.dp),
    )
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

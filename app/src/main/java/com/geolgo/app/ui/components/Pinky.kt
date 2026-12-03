package com.geolgo.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.geolgo.app.R
import com.geolgo.app.ui.theme.G

/** 핑키의 기분. 지금은 그림이 하나라 움직임만 조금 다르게 쓴다 (나중에 표정 그림을 넣을 자리). */
enum class Mood { HAPPY, WAVE, CHEER, THINK, SLEEPY, WORRY, PROMISE }

/** 핑키 — 걸고 마스코트(전신). 둥실둥실 떠 있다. */
@Composable
fun Pinky(mood: Mood = Mood.HAPPY, size: Dp = 64.dp, bob: Boolean = true, modifier: Modifier = Modifier) {
    val t by rememberInfiniteTransition(label = "pinky").animateFloat(
        0f, 1f, infiniteRepeatable(tween(if (mood == Mood.CHEER) 700 else 1600), RepeatMode.Reverse), label = "bob",
    )
    Image(
        painterResource(R.drawable.mascot), "핑키",
        modifier.size(size).graphicsLayer {
            if (bob) translationY = -this.size.height * .04f * t
            if (mood == Mood.CHEER || mood == Mood.WAVE) rotationZ = -3f + 6f * t
            if (mood == Mood.SLEEPY) alpha = .85f
        },
        contentScale = ContentScale.Fit,
    )
}

/** 핑키 얼굴만 동그랗게 — 화면 위쪽에서 작게 알려 줄 때 */
@Composable
fun PinkyFace(size: Dp = 48.dp, modifier: Modifier = Modifier) {
    Image(
        painterResource(R.drawable.pinky_face), "핑키",
        modifier.size(size).shadow(3.dp, CircleShape, ambientColor = G.Sky, spotColor = G.Navy2)
            .clip(CircleShape).border(2.dp, Color.White, CircleShape),
        contentScale = ContentScale.Crop,
    )
}

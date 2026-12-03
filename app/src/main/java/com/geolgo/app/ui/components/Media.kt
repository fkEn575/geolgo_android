package com.geolgo.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.exifinterface.media.ExifInterface
import com.geolgo.app.ui.theme.G
import com.geolgo.app.ui.theme.GText
import java.io.ByteArrayOutputStream
import java.util.Base64

object Photos {
    /** 사진을 긴 변 720px JPEG로 줄인다 (Firestore 문서 1MB 제한 안쪽) */
    fun compress(context: Context, uri: Uri, maxSide: Int = 720): ByteArray? = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bmp = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val rotation = resolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        val k = minOf(1f, maxSide.toFloat() / maxOf(bmp.width, bmp.height))
        val m = Matrix().apply { postScale(k, k); postRotate(rotation) }
        val out = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        ByteArrayOutputStream().use { os ->
            out.compress(Bitmap.CompressFormat.JPEG, 75, os)
            os.toByteArray()
        }
    }.getOrNull()
}

/** 손가락 서명 → 작은 PNG(Base64). 서명 기록의 signatureHash 에 함께 들어간다 */
@Composable
fun SignatureDialog(title: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var padSize by remember { mutableStateOf(IntSize.Zero) }
    val length = (strokes + listOf(current)).sumOf { s -> s.zipWithNext().sumOf { (a, b) -> (b - a).getDistance().toDouble() } }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(G.Cream).padding(18.dp)
        ) {
            Text(title, style = GText.section)
            Text("손가락으로 이름을 써 주세요.", style = GText.small, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
            Canvas(
                Modifier.fillMaxWidth().height(180.dp)
                    .clip(RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.Color.White)
                    .border(1.dp, G.Line, RoundedCornerShape(16.dp))
                    .onSizeChanged { padSize = it }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { current = listOf(it) },
                            onDrag = { change, _ -> current = current + change.position },
                            onDragEnd = { strokes.add(current); current = emptyList() },
                            onDragCancel = { strokes.add(current); current = emptyList() },
                        )
                    }
            ) {
                (strokes + listOf(current)).forEach { pts ->
                    if (pts.size < 2) return@forEach
                    val p = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
                    drawPath(p, G.Navy, style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GButton("지우기", { strokes.clear(); current = emptyList() }, Modifier.weight(1f), BtnStyle.LINE)
                GButton("서명 완료", {
                    onDone(renderSignature(strokes.toList(), padSize))
                }, Modifier.weight(1.5f), BtnStyle.PRIMARY, enabled = length > 40)
            }
        }
    }
}

private fun renderSignature(strokes: List<List<Offset>>, size: IntSize): String {
    val w = 240
    val h = if (size.width > 0) (240f * size.height / size.width).toInt().coerceAtLeast(60) else 90
    val k = if (size.width > 0) w.toFloat() / size.width else 1f
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val paint = Paint().apply {
        color = 0xFF0E2470.toInt(); strokeWidth = 3f; style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; isAntiAlias = true
    }
    strokes.filter { it.size >= 2 }.forEach { pts ->
        val p = android.graphics.Path().apply { moveTo(pts[0].x * k, pts[0].y * k); pts.drop(1).forEach { lineTo(it.x * k, it.y * k) } }
        c.drawPath(p, paint)
    }
    val os = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.PNG, 100, os)
    return Base64.getEncoder().encodeToString(os.toByteArray())
}

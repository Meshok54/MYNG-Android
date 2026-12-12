package ru.vlsu.myng.mobile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as BitmapCanvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect as PreviewRect
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.roundToInt

@Composable
internal fun AvatarCropDialog(photo: Bitmap, onCancel: () -> Unit, onConfirm: (Rect) -> Unit) {
    var zoom by remember(photo) { mutableFloatStateOf(1f) }
    var centerX by remember(photo) { mutableFloatStateOf(photo.width / 2f) }
    var centerY by remember(photo) { mutableFloatStateOf(photo.height / 2f) }
    val side = (minOf(photo.width, photo.height) / zoom).roundToInt().coerceAtLeast(1)
    val area = cropArea(photo, side, centerX, centerY)
    val image = remember(photo) { photo.asImageBitmap() }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Обрезать аватар") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Сдвиньте фото в круге и настройте масштаб.")
                Canvas(
                    Modifier.fillMaxWidth().aspectRatio(1f)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .semantics { contentDescription = "Предпросмотр аватара" }
                        .pointerInput(photo, side) {
                            detectDragGestures { event, delta ->
                                event.consume()
                                val half = side / 2f
                                val pixelsPerPoint = side.toFloat() / size.width
                                centerX = (centerX - delta.x * pixelsPerPoint).coerceIn(half, photo.width - half)
                                centerY = (centerY - delta.y * pixelsPerPoint).coerceIn(half, photo.height - half)
                            }
                        },
                ) {
                    clipPath(Path().apply { addOval(PreviewRect(0f, 0f, size.width, size.height)) }) {
                        drawImage(
                            image,
                            srcOffset = IntOffset(area.left, area.top),
                            srcSize = IntSize(area.width(), area.height()),
                            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                            filterQuality = FilterQuality.Medium,
                        )
                    }
                }
                Slider(
                    value = zoom,
                    onValueChange = { zoom = it },
                    valueRange = 1f..4f,
                    modifier = Modifier.semantics { contentDescription = "Масштаб аватара" },
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(area) }) { Text("Применить") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Отмена") } },
    )
}

private fun cropArea(photo: Bitmap, side: Int, centerX: Float, centerY: Float): Rect {
    val left = (centerX - side / 2f).roundToInt().coerceIn(0, photo.width - side)
    val top = (centerY - side / 2f).roundToInt().coerceIn(0, photo.height - side)
    return Rect(left, top, left + side, top + side)
}

internal fun decodeCropPhoto(bytes: ByteArray): Bitmap {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSampleSize(photoSampleSize(info.size.width, info.size.height))
        }
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val options = BitmapFactory.Options().apply { inSampleSize = photoSampleSize(bounds.outWidth, bounds.outHeight) }
    return requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)) {
        "Выберите растровое изображение."
    }
}

private fun photoSampleSize(width: Int, height: Int): Int {
    var sample = 1
    while (maxOf(width, height) / sample > 1536) sample *= 2
    return sample
}

internal fun cropAvatar(photo: Bitmap, area: Rect): ByteArray {
    val size = 512
    val square = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    BitmapCanvas(square).drawBitmap(photo, area, Rect(0, 0, size, size), Paint(Paint.FILTER_BITMAP_FLAG))
    return ByteArrayOutputStream().use { out ->
        check(square.compress(Bitmap.CompressFormat.PNG, 100, out))
        out.toByteArray()
    }
}

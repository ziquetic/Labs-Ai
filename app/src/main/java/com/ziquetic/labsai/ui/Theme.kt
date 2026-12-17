package com.ziquetic.labsai.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

val Black = Color(0xFF000000)
val Panel = Color(0xFF111111)
val SoftPanel = Color(0xFF191919)
val White = Color(0xFFF7F7F7)
val Muted = Color(0xFF858585)
val Line = Color(0xFF292929)
val ErrorRed = Color(0xFFFF6B6B)
val Accent = Color(0xFF8AB4FF)

@Composable
fun LabsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = White,
            onPrimary = Black,
            secondary = Accent,
            background = Black,
            onBackground = White,
            surface = Panel,
            onSurface = White,
            surfaceVariant = SoftPanel,
            onSurfaceVariant = Muted,
            outline = Line,
            error = ErrorRed
        ),
        content = content
    )
}

private fun decodeSampled(file: File, maxPx: Int): ImageBitmap? {
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxPx && bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(file.path, opts)?.asImageBitmap()
}

/** Loads a picture from disk off the main thread, down-sampled to roughly [maxPx]. */
@Composable
fun FileImage(
    file: File,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    maxPx: Int = 1024
) {
    val bmp by produceState<ImageBitmap?>(null, file.path, file.lastModified()) {
        value = withContext(Dispatchers.IO) { decodeSampled(file, maxPx) }
    }
    val b = bmp
    if (b != null) {
        Image(bitmap = b, contentDescription = null, modifier = modifier, contentScale = contentScale)
    } else {
        Box(modifier.background(SoftPanel))
    }
}

package app.handset.store.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.random.Random

/**
 * Generates and caches a 128x128 2% monochrome noise tile shader so thermal paper surfaces feel tactile.
 */
@Composable
fun rememberNoiseShader(alphaByte: Int = 7): Shader {
    return remember(alphaByte) {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val rng = Random(20261206)
        val pixels = IntArray(size * size)
        for (i in pixels.indices) {
            val luma = rng.nextInt(256)
            pixels[i] = (alphaByte shl 24) or (luma shl 16) or (luma shl 8) or luma
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }
}

fun Modifier.noiseTexture(shader: Shader): Modifier = drawWithCache {
    val paint = android.graphics.Paint().apply {
        setShader(shader)
    }
    onDrawBehind {
        drawContext.canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
    }
}

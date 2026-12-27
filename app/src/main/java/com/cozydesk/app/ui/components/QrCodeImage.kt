package com.cozydesk.app.ui.components

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val QrDarkCocoa = Color(0xFF3D2E24)
private val QrWarmIvory = Color(0xFFFFFBF5)

/**
 * 暖色系高对比二维码展示组件：
 * - 在 Dispatchers.Default 异步使用 ZXing 编码为 ImageBitmap，零主线程阻塞；
 * - 严格避开纯黑与纯白，采用深可可棕 (#3D2E24) 码点 + 暖象牙白 (#FFFBF5) 静区底板。
 */
@Composable
fun QrCodeImage(
    content: String,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 200.dp
) {
    val deskColors = CozyDeskTheme.colors
    val px = with(LocalDensity.current) {
        sizeDp.roundToPx().coerceAtLeast(160)
    }

    val qrBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = content,
        key2 = px
    ) {
        if (content.isBlank()) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            runCatching {
                val hints = mapOf(
                    EncodeHintType.CHARACTER_SET to "UTF-8",
                    EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                    EncodeHintType.MARGIN to 1
                )
                val bitMatrix = QRCodeWriter().encode(
                    content,
                    BarcodeFormat.QR_CODE,
                    px,
                    px,
                    hints
                )
                val width = bitMatrix.width
                val height = bitMatrix.height
                val darkArgb = QrDarkCocoa.toArgb()
                val lightArgb = QrWarmIvory.toArgb()
                val pixels = IntArray(width * height)
                for (y in 0 until height) {
                    val rowOffset = y * width
                    for (x in 0 until width) {
                        pixels[rowOffset + x] = if (bitMatrix[x, y]) darkArgb else lightArgb
                    }
                }
                createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                    setPixels(pixels, 0, width, 0, 0, width, height)
                }.asImageBitmap()
            }.getOrNull()
        }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = QrWarmIvory,
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Box(
            modifier = Modifier
                .padding(12.dp)
                .size(sizeDp),
            contentAlignment = Alignment.Center
        ) {
            val bitmap = qrBitmap
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "网易云登录二维码",
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.5.dp,
                    color = deskColors.primaryAccent,
                    trackColor = deskColors.trackInactive
                )
            }
        }
    }
}

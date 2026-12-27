package com.cozydesk.app.ui.components

import android.annotation.SuppressLint
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.cozydesk.app.domain.model.ThemeMode
import com.cozydesk.app.ui.theme.CozyDeskTheme

/**
 * 底层温馨小屋书桌场景：
 * 1. 优先自动检测并加载 `res/drawable-nodpi/bg_room_day` 与 `bg_room_night` 实景插画；
 * 2. 若暂未放入位图素材，则平滑降级为 Compose Canvas 绘制的程序化昼夜书房场景；
 * 3. 最上层始终叠加 18% 暖色径向暗角，确保左右两栏半透卡片文字清晰可读。
 */
@SuppressLint("DiscouragedApi")
@Composable
fun CozyRoomBackground(
    themeMode: ThemeMode,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val deskColors = CozyDeskTheme.colors

    // 动态检测用户是否已放入 bg_room_day / bg_room_night 资源（零代码改动的素材替换入口）
    val dayResId = remember(context) {
        context.resources.getIdentifier("bg_room_day", "drawable", context.packageName)
    }
    val nightResId = remember(context) {
        context.resources.getIdentifier("bg_room_night", "drawable", context.packageName)
    }

    val nightProgress by animateFloatAsState(
        targetValue = if (themeMode == ThemeMode.NIGHT) 1f else 0f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "roomNightProgress"
    )

    val hasDayAsset = dayResId != 0
    val hasNightAsset = nightResId != 0
    val shouldUseDrawable = (themeMode == ThemeMode.DAY && hasDayAsset) ||
        (themeMode == ThemeMode.NIGHT && hasNightAsset)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(deskColors.backgroundFallback)
    ) {
        if (shouldUseDrawable) {
            Crossfade(
                targetState = themeMode,
                animationSpec = tween(durationMillis = 650),
                label = "roomDrawableCrossfade"
            ) { mode ->
                val resId = if (mode == ThemeMode.NIGHT) nightResId else dayResId
                if (resId != 0) {
                    Image(
                        painter = painterResource(id = resId),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        } else {
            ProceduralCozyRoomCanvas(
                nightProgress = nightProgress,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 18% 边缘径向暗角（暖棕 / 深咖，严禁纯黑），提升前景卡片对比度
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = maxOf(size.width, size.height) * 0.78f
            drawRect(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        0.52f to Color.Transparent,
                        1.0f to deskColors.vignetteEdge
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.46f),
                    radius = radius
                )
            )
        }
    }
}

@Composable
private fun ProceduralCozyRoomCanvas(
    nightProgress: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // 1. 书房墙面渐变底色
        val wallTop = lerp(Color(0xFFF4E6D3), Color(0xFF211A16), nightProgress)
        val wallMid = lerp(Color(0xFFEBDBC6), Color(0xFF1B1512), nightProgress)
        val wallBottom = lerp(Color(0xFFDDC6AD), Color(0xFF16110E), nightProgress)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(wallTop, wallMid, wallBottom),
                startY = 0f,
                endY = h * 0.74f
            )
        )

        // 2. 墙面细腻暖色氛围光（午后斜阳 / 雨夜台灯漫反射）
        val ambientGlowCenter = Offset(
            x = w * lerpFloat(0.46f, 0.62f, nightProgress),
            y = h * lerpFloat(0.28f, 0.50f, nightProgress)
        )
        val ambientGlowColor = lerp(
            Color(0x47FFF1D6),
            Color(0x45E5A967),
            nightProgress
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(ambientGlowColor, Color.Transparent),
                center = ambientGlowCenter,
                radius = w * 0.46f
            ),
            radius = w * 0.46f,
            center = ambientGlowCenter
        )

        // 3. 中央木质大窗（聚焦在中栏呼吸区视野中心）
        val winLeft = w * 0.30f
        val winTop = h * 0.08f
        val winWidth = w * 0.40f
        val winHeight = h * 0.49f
        drawCozyWindow(
            left = winLeft,
            top = winTop,
            width = winWidth,
            height = winHeight,
            nightProgress = nightProgress
        )

        // 4. 午后斜射光束（随入夜平滑隐退）
        val sunbeamAlpha = (1f - nightProgress).coerceIn(0f, 1f) * 0.16f
        if (sunbeamAlpha > 0.005f) {
            val beamPath = Path().apply {
                moveTo(winLeft + winWidth * 0.12f, winTop + winHeight * 0.18f)
                lineTo(winLeft + winWidth * 0.88f, winTop + winHeight * 0.08f)
                lineTo(w * 0.86f, h * 0.92f)
                lineTo(w * 0.24f, h * 0.92f)
                close()
            }
            drawPath(
                path = beamPath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFFFF0D4).copy(alpha = sunbeamAlpha),
                        Color(0xFFFFE5BC).copy(alpha = sunbeamAlpha * 0.45f),
                        Color.Transparent
                    ),
                    start = Offset(winLeft + winWidth * 0.4f, winTop),
                    end = Offset(w * 0.56f, h * 0.92f)
                )
            )
        }

        // 5. 窗台与左侧小盆栽 + 叠放书本
        drawWindowSillAndProps(
            winLeft = winLeft,
            winTop = winTop,
            winWidth = winWidth,
            winHeight = winHeight,
            nightProgress = nightProgress
        )

        // 6. 透视木质书桌台面 + 亚麻桌垫
        drawWoodenDesk(
            nightProgress = nightProgress
        )

        // 7. 书桌右侧暖光复古台灯 + 钨丝光晕 + 热茶杯
        drawDeskLampAndMug(
            nightProgress = nightProgress
        )
    }
}

private fun DrawScope.drawCozyWindow(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    nightProgress: Float
) {
    val corner = CornerRadius(14f, 14f)

    // 窗外天空层次
    val skyTop = lerp(Color(0xFFD8D6C8), Color(0xFF171E28), nightProgress)
    val skyMid = lerp(Color(0xFFF3DEC1), Color(0xFF232530), nightProgress)
    val skyHorizon = lerp(Color(0xFFF8E8CE), Color(0xFF332B29), nightProgress)

    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(skyTop, skyMid, skyHorizon),
            startY = top,
            endY = top + height
        ),
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = corner
    )

    // 窗外柔光天体（午后暖阳 / 雨夜柔月）
    val celestialCenter = Offset(
        x = left + width * lerpFloat(0.28f, 0.72f, nightProgress),
        y = top + height * lerpFloat(0.27f, 0.25f, nightProgress)
    )
    val celestialGlow = lerp(Color(0x66FFF4DA), Color(0x3DF2E2C4), nightProgress)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(celestialGlow, Color.Transparent),
            center = celestialCenter,
            radius = width * 0.28f
        ),
        radius = width * 0.28f,
        center = celestialCenter
    )
    val orbColor = lerp(Color(0xFFFFF2D6), Color(0xFFEDE0C8), nightProgress)
    drawCircle(
        color = orbColor.copy(alpha = 0.85f),
        radius = width * lerpFloat(0.055f, 0.036f, nightProgress),
        center = celestialCenter
    )

    // 远山与屋檐剪影
    val farHillColor = lerp(Color(0xFFCBBBA4), Color(0xFF1F222A), nightProgress)
    val nearHillColor = lerp(Color(0xFFB39F88), Color(0xFF19191E), nightProgress)

    val farHill = Path().apply {
        moveTo(left, top + height)
        lineTo(left, top + height * 0.72f)
        cubicTo(
            left + width * 0.26f, top + height * 0.58f,
            left + width * 0.56f, top + height * 0.78f,
            left + width, top + height * 0.64f
        )
        lineTo(left + width, top + height)
        close()
    }
    drawPath(farHill, color = farHillColor)

    val nearHill = Path().apply {
        moveTo(left, top + height)
        lineTo(left, top + height * 0.84f)
        cubicTo(
            left + width * 0.34f, top + height * 0.72f,
            left + width * 0.70f, top + height * 0.88f,
            left + width, top + height * 0.76f
        )
        lineTo(left + width, top + height)
        close()
    }
    drawPath(nearHill, color = nearHillColor)

    // 雨夜窗外远处温暖灯火与玻璃细雨丝
    if (nightProgress > 0.05f) {
        val alpha = nightProgress.coerceIn(0f, 1f)
        val distantLights = listOf(
            Offset(left + width * 0.18f, top + height * 0.88f),
            Offset(left + width * 0.22f, top + height * 0.90f),
            Offset(left + width * 0.58f, top + height * 0.89f),
            Offset(left + width * 0.78f, top + height * 0.85f),
            Offset(left + width * 0.83f, top + height * 0.87f)
        )
        distantLights.forEach { pos ->
            drawCircle(
                color = Color(0xFFE5A967).copy(alpha = 0.65f * alpha),
                radius = 3.2f,
                center = pos
            )
        }

        // 玻璃上的斜向轻雨丝
        val rainColor = Color(0xFFD8CEBF).copy(alpha = 0.16f * alpha)
        val rainSeeds = listOf(
            0.12f to 0.15f, 0.24f to 0.38f, 0.36f to 0.20f, 0.44f to 0.56f,
            0.57f to 0.18f, 0.64f to 0.48f, 0.76f to 0.30f, 0.86f to 0.52f,
            0.20f to 0.66f, 0.70f to 0.68f, 0.32f to 0.74f, 0.52f to 0.34f
        )
        rainSeeds.forEachIndexed { idx, (rx, ry) ->
            val sx = left + width * rx
            val sy = top + height * ry
            val len = 18f + (idx % 3) * 10f
            drawLine(
                color = rainColor,
                start = Offset(sx, sy),
                end = Offset(sx - len * 0.28f, sy + len),
                strokeWidth = 1.6f,
                cap = StrokeCap.Round
            )
        }
    }

    // 木质窗格（十字木棂 + 外框）
    val frameColor = lerp(Color(0xFFB78E68), Color(0xFF3A2D24), nightProgress)
    val frameHighlight = lerp(Color(0xFFD1AC87), Color(0xFF524034), nightProgress)

    // 竖向中梃
    val midX = left + width * 0.5f
    drawLine(
        color = frameColor,
        start = Offset(midX, top),
        end = Offset(midX, top + height),
        strokeWidth = 12f
    )
    // 横向窗棂
    val barY = top + height * 0.56f
    drawLine(
        color = frameColor,
        start = Offset(left, barY),
        end = Offset(left + width, barY),
        strokeWidth = 10f
    )
    // 外框描边
    drawRoundRect(
        color = frameColor,
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = corner,
        style = Stroke(width = 16f)
    )
    drawRoundRect(
        color = frameHighlight.copy(alpha = 0.45f),
        topLeft = Offset(left + 7f, top + 7f),
        size = Size(width - 14f, height - 14f),
        cornerRadius = CornerRadius(8f, 8f),
        style = Stroke(width = 2f)
    )
}

private fun DrawScope.drawWindowSillAndProps(
    winLeft: Float,
    winTop: Float,
    winWidth: Float,
    winHeight: Float,
    nightProgress: Float
) {
    val sillY = winTop + winHeight + 4f
    val sillColor = lerp(Color(0xFFC59B74), Color(0xFF3E3026), nightProgress)
    val sillShadow = lerp(Color(0x336D4D33), Color(0x55120D0A), nightProgress)

    // 窗台底影
    drawRoundRect(
        color = sillShadow,
        topLeft = Offset(winLeft - 24f, sillY + 12f),
        size = Size(winWidth + 48f, 16f),
        cornerRadius = CornerRadius(8f, 8f)
    )
    // 窗台板
    drawRoundRect(
        color = sillColor,
        topLeft = Offset(winLeft - 26f, sillY),
        size = Size(winWidth + 52f, 18f),
        cornerRadius = CornerRadius(7f, 7f)
    )

    // 左侧小盆栽（陶土花盆 + 鼠尾草绿叶片）
    val potCenterX = winLeft + winWidth * 0.16f
    val potTopY = sillY - 34f
    val potColor = lerp(Color(0xFFC68462), Color(0xFF6B4837), nightProgress)
    val leafColor = lerp(Color(0xFF7A9A7E), Color(0xFF4F6953), nightProgress)
    val leafHighlight = lerp(Color(0xFF93B397), Color(0xFF6D8C71), nightProgress)

    // 叶片
    drawOval(
        color = leafColor,
        topLeft = Offset(potCenterX - 28f, potTopY - 26f),
        size = Size(28f, 18f)
    )
    drawOval(
        color = leafHighlight,
        topLeft = Offset(potCenterX - 10f, potTopY - 38f),
        size = Size(22f, 32f)
    )
    drawOval(
        color = leafColor,
        topLeft = Offset(potCenterX + 2f, potTopY - 24f),
        size = Size(26f, 18f)
    )

    // 陶土花盆梯形
    val potPath = Path().apply {
        moveTo(potCenterX - 18f, potTopY)
        lineTo(potCenterX + 18f, potTopY)
        lineTo(potCenterX + 13f, sillY)
        lineTo(potCenterX - 13f, sillY)
        close()
    }
    drawPath(potPath, color = potColor)

    // 右侧窗台叠放精装书
    val bookX = winLeft + winWidth * 0.72f
    val book1Color = lerp(Color(0xFFA98C72), Color(0xFF4F3E33), nightProgress)
    val book2Color = lerp(Color(0xFF7D9380), Color(0xFF3E4E42), nightProgress)
    drawRoundRect(
        color = book1Color,
        topLeft = Offset(bookX, sillY - 14f),
        size = Size(72f, 14f),
        cornerRadius = CornerRadius(3f, 3f)
    )
    drawRoundRect(
        color = book2Color,
        topLeft = Offset(bookX + 8f, sillY - 26f),
        size = Size(58f, 12f),
        cornerRadius = CornerRadius(3f, 3f)
    )
}

private fun DrawScope.drawWoodenDesk(nightProgress: Float) {
    val w = size.width
    val h = size.height
    val deskTopY = h * 0.70f

    val woodTop = lerp(Color(0xFFD5B08B), Color(0xFF3A2B22), nightProgress)
    val woodMid = lerp(Color(0xFFC29871), Color(0xFF2B2019), nightProgress)
    val woodFront = lerp(Color(0xFFAA7F5A), Color(0xFF211813), nightProgress)

    // 透视桌面
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(woodTop, woodMid, woodFront),
            startY = deskTopY,
            endY = h
        ),
        topLeft = Offset(0f, deskTopY),
        size = Size(w, h - deskTopY)
    )

    // 桌面前沿柔光倒角线
    val bevelColor = lerp(Color(0x55FFF3DE), Color(0x33E5A967), nightProgress)
    drawLine(
        color = bevelColor,
        start = Offset(0f, deskTopY + 1.5f),
        end = Offset(w, deskTopY + 1.5f),
        strokeWidth = 3f
    )

    // 细腻木纹水平线条
    val grainColor = lerp(Color(0x1F6A4A31), Color(0x22120C08), nightProgress)
    listOf(0.76f, 0.83f, 0.91f).forEach { yRatio ->
        drawLine(
            color = grainColor,
            start = Offset(w * 0.08f, h * yRatio),
            end = Offset(w * 0.92f, h * yRatio),
            strokeWidth = 2f
        )
    }

    // 书桌中央亚麻桌垫（正好位于中栏空白呼吸区下方）
    val matPath = Path().apply {
        moveTo(w * 0.36f, h * 0.75f)
        lineTo(w * 0.64f, h * 0.75f)
        lineTo(w * 0.69f, h * 0.96f)
        lineTo(w * 0.31f, h * 0.96f)
        close()
    }
    val matColor = lerp(Color(0x66EFE4D4), Color(0x6645382F), nightProgress)
    drawPath(matPath, color = matColor)
}

private fun DrawScope.drawDeskLampAndMug(nightProgress: Float) {
    val w = size.width
    val h = size.height
    val deskY = h * 0.74f

    // 复古台灯（位于中栏偏右书桌边沿，夜晚洒出大片琥珀暖光）
    val baseX = w * 0.625f
    val baseY = deskY + 8f
    val shadeCenter = Offset(w * 0.595f, h * 0.565f)

    // 台灯投射到桌面的大范围暖光晕（夜间强烈、日间微弱）
    val lampPoolAlpha = lerpFloat(0.08f, 0.42f, nightProgress)
    val poolCenter = Offset(w * 0.56f, h * 0.77f)
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFE5A967).copy(alpha = lampPoolAlpha),
                Color(0xFFE5A967).copy(alpha = lampPoolAlpha * 0.35f),
                Color.Transparent
            ),
            center = poolCenter,
            radius = w * 0.24f
        ),
        topLeft = Offset(poolCenter.x - w * 0.22f, poolCenter.y - h * 0.13f),
        size = Size(w * 0.44f, h * 0.26f)
    )

    // 台灯底座与支架
    val metalColor = lerp(Color(0xFF7B5D47), Color(0xFF5D4838), nightProgress)
    val brassAccent = lerp(Color(0xFFC5965E), Color(0xFFD9A668), nightProgress)

    // 灯杆（折线优雅曲线）
    val stemPath = Path().apply {
        moveTo(baseX, baseY)
        quadraticTo(baseX + 14f, h * 0.62f, shadeCenter.x + 12f, shadeCenter.y - 8f)
    }
    drawPath(
        path = stemPath,
        color = metalColor,
        style = Stroke(width = 7f, cap = StrokeCap.Round)
    )

    // 底座椭圆
    drawOval(
        color = metalColor,
        topLeft = Offset(baseX - 24f, baseY - 6f),
        size = Size(48f, 14f)
    )

    // 灯罩下方暖色光锥（夜间点亮）
    if (nightProgress > 0.05f) {
        val conePath = Path().apply {
            moveTo(shadeCenter.x - 24f, shadeCenter.y + 12f)
            lineTo(shadeCenter.x + 22f, shadeCenter.y + 12f)
            lineTo(shadeCenter.x + 92f, h * 0.84f)
            lineTo(shadeCenter.x - 110f, h * 0.84f)
            close()
        }
        drawPath(
            path = conePath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFE5A967).copy(alpha = 0.28f * nightProgress),
                    Color(0xFFE5A967).copy(alpha = 0.06f * nightProgress),
                    Color.Transparent
                ),
                startY = shadeCenter.y + 10f,
                endY = h * 0.84f
            )
        )
    }

    // 暖色灯罩梯形
    val shadeColor = lerp(Color(0xFFC87D55), Color(0xFFD69454), nightProgress)
    val shadePath = Path().apply {
        moveTo(shadeCenter.x - 14f, shadeCenter.y - 14f)
        lineTo(shadeCenter.x + 18f, shadeCenter.y - 14f)
        lineTo(shadeCenter.x + 30f, shadeCenter.y + 12f)
        lineTo(shadeCenter.x - 28f, shadeCenter.y + 12f)
        close()
    }
    drawPath(shadePath, color = shadeColor)
    drawLine(
        color = brassAccent,
        start = Offset(shadeCenter.x - 27f, shadeCenter.y + 12f),
        end = Offset(shadeCenter.x + 29f, shadeCenter.y + 12f),
        strokeWidth = 3f,
        cap = StrokeCap.Round
    )

    // 书桌中左热茶陶瓷杯 + 袅袅微气
    val mugX = w * 0.42f
    val mugY = deskY + 26f
    val mugColor = lerp(Color(0xFFF3E9DC), Color(0xFF7D6B5D), nightProgress)
    val steamColor = lerp(Color(0x55FFFBF5), Color(0x40F2E8DC), nightProgress)

    drawRoundRect(
        color = mugColor,
        topLeft = Offset(mugX, mugY - 22f),
        size = Size(26f, 24f),
        cornerRadius = CornerRadius(6f, 6f)
    )
    drawArc(
        color = mugColor,
        startAngle = -70f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(mugX + 20f, mugY - 17f),
        size = Size(12f, 14f),
        style = Stroke(width = 3.2f, cap = StrokeCap.Round)
    )

    val steam1 = Path().apply {
        moveTo(mugX + 9f, mugY - 28f)
        quadraticTo(mugX + 4f, mugY - 40f, mugX + 11f, mugY - 50f)
    }
    val steam2 = Path().apply {
        moveTo(mugX + 17f, mugY - 28f)
        quadraticTo(mugX + 22f, mugY - 38f, mugX + 16f, mugY - 48f)
    }
    drawPath(steam1, color = steamColor, style = Stroke(width = 2.2f, cap = StrokeCap.Round))
    drawPath(steam2, color = steamColor, style = Stroke(width = 2.2f, cap = StrokeCap.Round))
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float {
    return start + (stop - start) * fraction
}

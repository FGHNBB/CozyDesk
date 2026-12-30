package com.cozydesk.app.ui.components

import android.annotation.SuppressLint
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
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
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.ThemeMode
import com.cozydesk.app.ui.theme.CozyDeskTheme
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

private val FROSTED_GLASS_BLUR_RADIUS = 20.dp

private data class SceneRenderTarget(
    val scene: DeskScene,
    val customWallpaperPath: String?
)

/**
 * 底层温馨小屋书桌场景（Phase 5 多场景 + 自定义壁纸 + 低功耗微动效）：
 * 1. 支持 4 套内置场景（午后暖阳 / 雨夜台灯 / 雪山木屋 / 深夜图书馆），
 *    优先加载 `res/drawable-nodpi/bg_room_*` 实景插画，缺失时呈现精致程序化 Canvas；
 * 2. 支持 SAF 导入的自定义壁纸（持久化在 `filesDir/custom_wallpapers/`），
 *    提供 `0%–40%` 暗角遮罩调节与明暗色板切换；
 * 3. 场景切换采用 `Crossfade(500ms)` 平滑过渡；
 * 4. 严格尊重系统「移除动画」设置及设置页「省电静态背景」开关。
 */
@SuppressLint("DiscouragedApi")
@Composable
fun CozyRoomBackground(
    scene: DeskScene,
    themeMode: ThemeMode,
    customWallpaperPath: String?,
    customWallpaperScrimAlpha: Float,
    modifier: Modifier = Modifier,
    frostedGlassEnabled: Boolean = true
) {
    val context = LocalContext.current
    val deskColors = CozyDeskTheme.colors
    val motionConfig = LocalDeskMotionConfig.current

    val ambientPhase = if (motionConfig.allowAmbientBackgroundAnimations) {
        val transition = rememberInfiniteTransition(label = "cozyAmbientPhase")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "cozyAmbientPhaseValue"
        )
        phase
    } else {
        0.35f
    }

    val renderTarget = remember(scene, customWallpaperPath) {
        SceneRenderTarget(scene = scene, customWallpaperPath = customWallpaperPath)
    }
    val supportsNativeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val backgroundBlurModifier = if (frostedGlassEnabled && supportsNativeBlur) {
        Modifier
            .fillMaxSize()
            .blur(
                radius = FROSTED_GLASS_BLUR_RADIUS,
                edgeTreatment = BlurredEdgeTreatment.Rectangle
            )
    } else {
        Modifier.fillMaxSize()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(deskColors.backgroundFallback)
    ) {
        Crossfade(
            targetState = renderTarget,
            animationSpec = tween(durationMillis = 500),
            modifier = backgroundBlurModifier,
            label = "deskSceneCrossfade"
        ) { target ->
            val customFile = remember(target.customWallpaperPath) {
                target.customWallpaperPath
                    ?.takeIf { it.isNotBlank() }
                    ?.let { File(it) }
                    ?.takeIf { it.exists() && it.canRead() }
            }

            if (target.scene == DeskScene.CUSTOM_WALLPAPER && customFile != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(customFile)
                        .crossfade(false)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val resId = remember(context, target.scene) {
                    target.scene.drawableResName?.let { name ->
                        context.resources.getIdentifier(name, "drawable", context.packageName)
                    } ?: 0
                }
                if (resId != 0) {
                    Image(
                        painter = painterResource(id = resId),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    when (target.scene) {
                        DeskScene.AFTERNOON_SUN -> ProceduralCozyRoomCanvas(
                            nightProgress = 0f,
                            ambientPhase = ambientPhase,
                            modifier = Modifier.fillMaxSize()
                        )
                        DeskScene.RAINY_LAMP -> ProceduralCozyRoomCanvas(
                            nightProgress = 1f,
                            ambientPhase = ambientPhase,
                            modifier = Modifier.fillMaxSize()
                        )
                        DeskScene.SNOW_CABIN -> ProceduralSnowCabinCanvas(
                            ambientPhase = ambientPhase,
                            modifier = Modifier.fillMaxSize()
                        )
                        DeskScene.MIDNIGHT_LIBRARY -> ProceduralMidnightLibraryCanvas(
                            ambientPhase = ambientPhase,
                            modifier = Modifier.fillMaxSize()
                        )
                        DeskScene.CUSTOM_WALLPAPER -> ProceduralCozyRoomCanvas(
                            nightProgress = if (themeMode == ThemeMode.NIGHT) 1f else 0f,
                            ambientPhase = ambientPhase,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        // 轻柔暖色毛玻璃雾面叠加层（禁用纯白/纯黑；API 29-30 无 RenderEffect 时适当提高透明度兜底）
        if (frostedGlassEnabled) {
            val veilColor = if (themeMode == ThemeMode.NIGHT) {
                Color(0xFF28211C).copy(alpha = if (supportsNativeBlur) 0.16f else 0.28f)
            } else {
                Color(0xFFFFFBF5).copy(alpha = if (supportsNativeBlur) 0.14f else 0.26f)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(veilColor)
            )
        }

        // 自定义壁纸可调节全局柔光暗角遮罩（0%–40%，暖咖/暖棕非纯黑）
        if (scene == DeskScene.CUSTOM_WALLPAPER && customWallpaperScrimAlpha > 0.001f) {
            val scrimBase = if (themeMode == ThemeMode.NIGHT) {
                Color(0xFF1A1410)
            } else {
                Color(0xFF3A2B20)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimBase.copy(alpha = customWallpaperScrimAlpha.coerceIn(0f, 0.40f)))
            )
        }

        // 18% 边缘径向暗角（暖棕 / 深咖，严禁纯黑），提升前景卡片可读性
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
    ambientPhase: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val gentlePulse = 0.5f + 0.5f * sin(ambientPhase * TWO_PI).toFloat()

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

        // 2. 墙面细腻暖色氛围光（午后斜阳 / 雨夜台灯漫反射微呼吸）
        val ambientGlowCenter = Offset(
            x = w * lerpFloat(0.46f, 0.62f, nightProgress),
            y = h * lerpFloat(0.28f, 0.50f, nightProgress)
        )
        val ambientGlowColor = lerp(
            Color(0x47FFF1D6),
            Color(0x45E5A967),
            nightProgress
        ).copy(alpha = lerpFloat(0.26f, 0.34f, gentlePulse))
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
            nightProgress = nightProgress,
            ambientPhase = ambientPhase
        )

        // 4. 午后斜射光束（随入夜平滑隐退，日间微幅光影流动）
        val sunbeamAlpha = (1f - nightProgress).coerceIn(0f, 1f) * (0.14f + 0.04f * gentlePulse)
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
        drawWoodenDesk(nightProgress = nightProgress)

        // 7. 书桌右侧暖光复古台灯 + 钨丝光晕 + 热茶杯
        drawDeskLampAndMug(
            nightProgress = nightProgress,
            gentlePulse = gentlePulse
        )
    }
}

/**
 * 内置场景 3：雪山木屋（松林雪峰窗景 + 暖木小屋 + 壁炉微光 + 飘雪微动效）。
 */
@Composable
private fun ProceduralSnowCabinCanvas(
    ambientPhase: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val warmPulse = 0.5f + 0.5f * sin(ambientPhase * TWO_PI * 2f).toFloat()

        // 1. 暖松木原木墙面
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFDFC7AE), Color(0xFFD0B396), Color(0xFFBE9B7B)),
                startY = 0f,
                endY = h * 0.72f
            )
        )
        // 原木横拼纹理
        for (i in 1..6) {
            val y = h * (i * 0.105f)
            drawLine(
                color = Color(0x247A583B),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 2f
            )
        }

        // 2. 右侧壁炉余温柔光漫反射
        val hearthGlowCenter = Offset(w * 0.76f, h * 0.58f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFE5A464).copy(alpha = 0.24f + 0.08f * warmPulse),
                    Color(0xFFC87D55).copy(alpha = 0.10f),
                    Color.Transparent
                ),
                center = hearthGlowCenter,
                radius = w * 0.34f
            ),
            radius = w * 0.34f,
            center = hearthGlowCenter
        )

        // 3. 中央雪山大窗
        val winLeft = w * 0.26f
        val winTop = h * 0.07f
        val winWidth = w * 0.48f
        val winHeight = h * 0.50f
        val corner = CornerRadius(14f, 14f)

        // 清冽冬日晨空（柔浅蓝灰 -> 暖雪白）
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFB9CAD7), Color(0xFFDCE5EC), Color(0xFFF3ECE2)),
                startY = winTop,
                endY = winTop + winHeight
            ),
            topLeft = Offset(winLeft, winTop),
            size = Size(winWidth, winHeight),
            cornerRadius = corner
        )

        // 远景雪山主峰
        val farPeak = Path().apply {
            moveTo(winLeft, winTop + winHeight)
            lineTo(winLeft + winWidth * 0.18f, winTop + winHeight * 0.46f)
            lineTo(winLeft + winWidth * 0.38f, winTop + winHeight * 0.64f)
            lineTo(winLeft + winWidth * 0.62f, winTop + winHeight * 0.34f)
            lineTo(winLeft + winWidth * 0.84f, winTop + winHeight * 0.56f)
            lineTo(winLeft + winWidth, winTop + winHeight * 0.48f)
            lineTo(winLeft + winWidth, winTop + winHeight)
            close()
        }
        drawPath(farPeak, color = Color(0xFFBCC8D2))

        // 峰顶积雪受光面（暖雪象牙白，非纯白）
        val snowCap = Path().apply {
            moveTo(winLeft + winWidth * 0.62f, winTop + winHeight * 0.34f)
            lineTo(winLeft + winWidth * 0.72f, winTop + winHeight * 0.46f)
            lineTo(winLeft + winWidth * 0.64f, winTop + winHeight * 0.49f)
            lineTo(winLeft + winWidth * 0.56f, winTop + winHeight * 0.44f)
            close()
        }
        drawPath(snowCap, color = Color(0xFFF4EFE8))

        // 近景针叶松林剪影
        val pineColor = Color(0xFF5A6D68)
        val pineXs = listOf(0.08f, 0.16f, 0.25f, 0.74f, 0.83f, 0.92f)
        pineXs.forEachIndexed { idx, ratio ->
            val px = winLeft + winWidth * ratio
            val treeHeight = winHeight * (0.24f + (idx % 3) * 0.05f)
            val treeBaseY = winTop + winHeight
            val pinePath = Path().apply {
                moveTo(px, treeBaseY - treeHeight)
                lineTo(px + 22f, treeBaseY)
                lineTo(px - 22f, treeBaseY)
                close()
            }
            drawPath(pinePath, color = pineColor)
        }

        // 雪坡前景
        val snowSlope = Path().apply {
            moveTo(winLeft, winTop + winHeight)
            lineTo(winLeft, winTop + winHeight * 0.84f)
            cubicTo(
                winLeft + winWidth * 0.34f, winTop + winHeight * 0.76f,
                winLeft + winWidth * 0.68f, winTop + winHeight * 0.90f,
                winLeft + winWidth, winTop + winHeight * 0.80f
            )
            lineTo(winLeft + winWidth, winTop + winHeight)
            close()
        }
        drawPath(snowSlope, color = Color(0xFFEDE8E0))

        // 窗外缓缓飘落的细雪（低功耗循环）
        val snowColor = Color(0xFFF6F1EA).copy(alpha = 0.76f)
        SNOW_SEEDS.forEachIndexed { idx, (sxRatio, syRatio) ->
            val yRatio = (syRatio + ambientPhase * (0.7f + (idx % 3) * 0.15f)) % 1f
            val xDrift = sin((ambientPhase + idx * 0.17f) * TWO_PI).toFloat() * 0.015f
            val fx = winLeft + winWidth * (sxRatio + xDrift).coerceIn(0.04f, 0.96f)
            val fy = winTop + winHeight * yRatio.coerceIn(0.04f, 0.94f)
            drawCircle(
                color = snowColor,
                radius = 2.4f + (idx % 3) * 1.1f,
                center = Offset(fx, fy)
            )
        }

        // 厚实深胡桃木窗框与十字格
        val frameColor = Color(0xFF7D593D)
        drawLine(
            color = frameColor,
            start = Offset(winLeft + winWidth * 0.5f, winTop),
            end = Offset(winLeft + winWidth * 0.5f, winTop + winHeight),
            strokeWidth = 12f
        )
        drawLine(
            color = frameColor,
            start = Offset(winLeft, winTop + winHeight * 0.58f),
            end = Offset(winLeft + winWidth, winTop + winHeight * 0.58f),
            strokeWidth = 10f
        )
        drawRoundRect(
            color = frameColor,
            topLeft = Offset(winLeft, winTop),
            size = Size(winWidth, winHeight),
            cornerRadius = corner,
            style = Stroke(width = 16f)
        )

        // 窗台与热可可木桌
        drawWindowSillAndProps(
            winLeft = winLeft,
            winTop = winTop,
            winWidth = winWidth,
            winHeight = winHeight,
            nightProgress = 0.18f
        )
        drawWoodenDesk(nightProgress = 0.16f)
        drawDeskLampAndMug(nightProgress = 0.32f, gentlePulse = warmPulse)
    }
}

/**
 * 内置场景 4：深夜图书馆（胡桃木书架 + 拱形星空窗 + 复古绿罩银行家台灯）。
 */
@Composable
private fun ProceduralMidnightLibraryCanvas(
    ambientPhase: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val gentlePulse = 0.5f + 0.5f * sin(ambientPhase * TWO_PI).toFloat()

        // 1. 深沉胡桃木壁板背景
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF191513), Color(0xFF15110F), Color(0xFF110D0B)),
                startY = 0f,
                endY = h * 0.74f
            )
        )

        // 2. 左右两侧高大书架与暖色精装书脊剪影
        drawLibraryBookshelf(left = w * 0.02f, top = h * 0.05f, width = w * 0.25f, height = h * 0.66f)
        drawLibraryBookshelf(left = w * 0.73f, top = h * 0.05f, width = w * 0.25f, height = h * 0.66f)

        // 3. 中央拱形夜空窗
        val winLeft = w * 0.33f
        val winTop = h * 0.07f
        val winWidth = w * 0.34f
        val winHeight = h * 0.50f
        val archCorner = CornerRadius(winWidth * 0.45f, winWidth * 0.45f)

        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF121A26), Color(0xFF1A2230), Color(0xFF262228)),
                startY = winTop,
                endY = winTop + winHeight
            ),
            topLeft = Offset(winLeft, winTop),
            size = Size(winWidth, winHeight),
            cornerRadius = archCorner
        )

        // 轻柔星光闪烁
        STAR_SEEDS.forEachIndexed { idx, (sx, sy) ->
            val twinkle = 0.35f + 0.55f * (0.5f + 0.5f * sin((ambientPhase + idx * 0.23f) * TWO_PI).toFloat())
            drawCircle(
                color = Color(0xFFF2E6D0).copy(alpha = twinkle * 0.75f),
                radius = 1.8f + (idx % 2) * 1.1f,
                center = Offset(winLeft + winWidth * sx, winTop + winHeight * sy)
            )
        }

        // 弯月柔晕
        val moonCenter = Offset(winLeft + winWidth * 0.68f, winTop + winHeight * 0.26f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x38F2E2C4), Color.Transparent),
                center = moonCenter,
                radius = winWidth * 0.26f
            ),
            radius = winWidth * 0.26f,
            center = moonCenter
        )
        drawCircle(
            color = Color(0xFFEDE0C8).copy(alpha = 0.88f),
            radius = winWidth * 0.038f,
            center = moonCenter
        )

        // 窗框
        val frameColor = Color(0xFF33261E)
        drawLine(
            color = frameColor,
            start = Offset(winLeft + winWidth * 0.5f, winTop),
            end = Offset(winLeft + winWidth * 0.5f, winTop + winHeight),
            strokeWidth = 10f
        )
        drawLine(
            color = frameColor,
            start = Offset(winLeft, winTop + winHeight * 0.56f),
            end = Offset(winLeft + winWidth, winTop + winHeight * 0.56f),
            strokeWidth = 9f
        )
        drawRoundRect(
            color = frameColor,
            topLeft = Offset(winLeft, winTop),
            size = Size(winWidth, winHeight),
            cornerRadius = archCorner,
            style = Stroke(width = 14f)
        )

        // 4. 深色长书桌 + 墨绿复古台灯暖光晕
        drawWoodenDesk(nightProgress = 1f)

        val lampCenter = Offset(w * 0.61f, h * 0.57f)
        val poolCenter = Offset(w * 0.55f, h * 0.78f)
        val poolAlpha = 0.34f + 0.07f * gentlePulse
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFE5A967).copy(alpha = poolAlpha),
                    Color(0xFF86A88A).copy(alpha = poolAlpha * 0.22f),
                    Color.Transparent
                ),
                center = poolCenter,
                radius = w * 0.25f
            ),
            topLeft = Offset(poolCenter.x - w * 0.23f, poolCenter.y - h * 0.13f),
            size = Size(w * 0.46f, h * 0.26f)
        )

        // 银行家台灯黄铜支架与墨绿灯罩
        val brass = Color(0xFFC89B5E)
        drawLine(
            color = brass,
            start = Offset(lampCenter.x + 14f, h * 0.74f),
            end = Offset(lampCenter.x + 10f, lampCenter.y + 4f),
            strokeWidth = 6f,
            cap = StrokeCap.Round
        )
        drawOval(
            color = brass,
            topLeft = Offset(lampCenter.x - 10f, h * 0.732f),
            size = Size(48f, 14f)
        )
        drawRoundRect(
            color = Color(0xFF3E6351),
            topLeft = Offset(lampCenter.x - 24f, lampCenter.y - 12f),
            size = Size(54f, 22f),
            cornerRadius = CornerRadius(10f, 10f)
        )
        drawLine(
            color = Color(0xFFF2D399).copy(alpha = 0.85f),
            start = Offset(lampCenter.x - 20f, lampCenter.y + 10f),
            end = Offset(lampCenter.x + 26f, lampCenter.y + 10f),
            strokeWidth = 3f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawLibraryBookshelf(
    left: Float,
    top: Float,
    width: Float,
    height: Float
) {
    val shelfBg = Color(0xFF1F1814)
    val shelfWood = Color(0xFF34271F)
    val bookPalette = listOf(
        Color(0xFF4C392E),
        Color(0xFF3D4B41),
        Color(0xFF5D4032),
        Color(0xFF3A353B),
        Color(0xFF69503B)
    )

    drawRoundRect(
        color = shelfBg,
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(8f, 8f)
    )

    val rows = 4
    val rowHeight = height / rows
    for (r in 0 until rows) {
        val shelfY = top + (r + 1) * rowHeight
        var cursorX = left + 10f
        var idx = r * 7
        while (cursorX < left + width - 18f) {
            val bw = 12f + (idx % 3) * 5f
            val bh = rowHeight * (0.58f + (idx % 4) * 0.08f)
            if (cursorX + bw > left + width - 10f) break
            drawRoundRect(
                color = bookPalette[idx % bookPalette.size],
                topLeft = Offset(cursorX, shelfY - bh - 6f),
                size = Size(bw - 2f, bh),
                cornerRadius = CornerRadius(2f, 2f)
            )
            cursorX += bw + 1.5f
            idx++
        }
        drawRect(
            color = shelfWood,
            topLeft = Offset(left, shelfY - 6f),
            size = Size(width, 7f)
        )
    }
    drawRoundRect(
        color = shelfWood,
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(8f, 8f),
        style = Stroke(width = 8f)
    )
}

private fun DrawScope.drawCozyWindow(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    nightProgress: Float,
    ambientPhase: Float
) {
    val corner = CornerRadius(14f, 14f)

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

    // 雨夜窗外远处温暖灯火与流动玻璃细雨丝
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

        val rainColor = Color(0xFFD8CEBF).copy(alpha = 0.18f * alpha)
        RAIN_SEEDS.forEachIndexed { idx, (rx, ry) ->
            val animatedRy = (ry + ambientPhase * (1.8f + (idx % 3) * 0.45f)) % 0.88f
            val sx = left + width * rx
            val sy = top + height * (0.04f + animatedRy)
            val len = 16f + (idx % 3) * 9f
            drawLine(
                color = rainColor,
                start = Offset(sx, sy),
                end = Offset(sx - len * 0.26f, sy + len),
                strokeWidth = 1.6f,
                cap = StrokeCap.Round
            )
        }
    }

    val frameColor = lerp(Color(0xFFB78E68), Color(0xFF3A2D24), nightProgress)
    val frameHighlight = lerp(Color(0xFFD1AC87), Color(0xFF524034), nightProgress)

    val midX = left + width * 0.5f
    drawLine(
        color = frameColor,
        start = Offset(midX, top),
        end = Offset(midX, top + height),
        strokeWidth = 12f
    )
    val barY = top + height * 0.56f
    drawLine(
        color = frameColor,
        start = Offset(left, barY),
        end = Offset(left + width, barY),
        strokeWidth = 10f
    )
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

    drawRoundRect(
        color = sillShadow,
        topLeft = Offset(winLeft - 24f, sillY + 12f),
        size = Size(winWidth + 48f, 16f),
        cornerRadius = CornerRadius(8f, 8f)
    )
    drawRoundRect(
        color = sillColor,
        topLeft = Offset(winLeft - 26f, sillY),
        size = Size(winWidth + 52f, 18f),
        cornerRadius = CornerRadius(7f, 7f)
    )

    val potCenterX = winLeft + winWidth * 0.16f
    val potTopY = sillY - 34f
    val potColor = lerp(Color(0xFFC68462), Color(0xFF6B4837), nightProgress)
    val leafColor = lerp(Color(0xFF7A9A7E), Color(0xFF4F6953), nightProgress)
    val leafHighlight = lerp(Color(0xFF93B397), Color(0xFF6D8C71), nightProgress)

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

    val potPath = Path().apply {
        moveTo(potCenterX - 18f, potTopY)
        lineTo(potCenterX + 18f, potTopY)
        lineTo(potCenterX + 13f, sillY)
        lineTo(potCenterX - 13f, sillY)
        close()
    }
    drawPath(potPath, color = potColor)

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

    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(woodTop, woodMid, woodFront),
            startY = deskTopY,
            endY = h
        ),
        topLeft = Offset(0f, deskTopY),
        size = Size(w, h - deskTopY)
    )

    val bevelColor = lerp(Color(0x55FFF3DE), Color(0x33E5A967), nightProgress)
    drawLine(
        color = bevelColor,
        start = Offset(0f, deskTopY + 1.5f),
        end = Offset(w, deskTopY + 1.5f),
        strokeWidth = 3f
    )

    val grainColor = lerp(Color(0x1F6A4A31), Color(0x22120C08), nightProgress)
    listOf(0.76f, 0.83f, 0.91f).forEach { yRatio ->
        drawLine(
            color = grainColor,
            start = Offset(w * 0.08f, h * yRatio),
            end = Offset(w * 0.92f, h * yRatio),
            strokeWidth = 2f
        )
    }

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

private fun DrawScope.drawDeskLampAndMug(
    nightProgress: Float,
    gentlePulse: Float
) {
    val w = size.width
    val h = size.height
    val deskY = h * 0.74f

    val baseX = w * 0.625f
    val baseY = deskY + 8f
    val shadeCenter = Offset(w * 0.595f, h * 0.565f)

    val lampPoolAlpha = lerpFloat(0.08f, 0.38f + 0.06f * gentlePulse, nightProgress)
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

    val metalColor = lerp(Color(0xFF7B5D47), Color(0xFF5D4838), nightProgress)
    val brassAccent = lerp(Color(0xFFC5965E), Color(0xFFD9A668), nightProgress)

    val stemPath = Path().apply {
        moveTo(baseX, baseY)
        quadraticTo(baseX + 14f, h * 0.62f, shadeCenter.x + 12f, shadeCenter.y - 8f)
    }
    drawPath(
        path = stemPath,
        color = metalColor,
        style = Stroke(width = 7f, cap = StrokeCap.Round)
    )

    drawOval(
        color = metalColor,
        topLeft = Offset(baseX - 24f, baseY - 6f),
        size = Size(48f, 14f)
    )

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
                    Color(0xFFE5A967).copy(alpha = (0.25f + 0.05f * gentlePulse) * nightProgress),
                    Color(0xFFE5A967).copy(alpha = 0.06f * nightProgress),
                    Color.Transparent
                ),
                startY = shadeCenter.y + 10f,
                endY = h * 0.84f
            )
        )
    }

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

    val steamShift = (gentlePulse - 0.5f) * 4f
    val steam1 = Path().apply {
        moveTo(mugX + 9f, mugY - 28f)
        quadraticTo(mugX + 4f + steamShift, mugY - 40f, mugX + 11f - steamShift * 0.5f, mugY - 50f)
    }
    val steam2 = Path().apply {
        moveTo(mugX + 17f, mugY - 28f)
        quadraticTo(mugX + 22f - steamShift, mugY - 38f, mugX + 16f + steamShift * 0.5f, mugY - 48f)
    }
    drawPath(steam1, color = steamColor, style = Stroke(width = 2.2f, cap = StrokeCap.Round))
    drawPath(steam2, color = steamColor, style = Stroke(width = 2.2f, cap = StrokeCap.Round))
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float {
    return start + (stop - start) * fraction
}

private const val TWO_PI = (2.0 * PI).toFloat()

private val RAIN_SEEDS = listOf(
    0.12f to 0.15f, 0.24f to 0.38f, 0.36f to 0.20f, 0.44f to 0.56f,
    0.57f to 0.18f, 0.64f to 0.48f, 0.76f to 0.30f, 0.86f to 0.52f,
    0.20f to 0.66f, 0.70f to 0.68f, 0.32f to 0.74f, 0.52f to 0.34f
)

private val SNOW_SEEDS = listOf(
    0.09f to 0.12f, 0.18f to 0.45f, 0.27f to 0.24f, 0.36f to 0.68f,
    0.45f to 0.16f, 0.54f to 0.52f, 0.63f to 0.31f, 0.72f to 0.74f,
    0.81f to 0.19f, 0.90f to 0.58f, 0.31f to 0.84f, 0.68f to 0.08f
)

private val STAR_SEEDS = listOf(
    0.18f to 0.18f, 0.28f to 0.34f, 0.38f to 0.14f, 0.46f to 0.28f,
    0.55f to 0.16f, 0.78f to 0.18f, 0.84f to 0.38f, 0.24f to 0.46f,
    0.64f to 0.44f, 0.40f to 0.42f
)

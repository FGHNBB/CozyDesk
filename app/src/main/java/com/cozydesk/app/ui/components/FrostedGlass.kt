package com.cozydesk.app.ui.components

import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.cozydesk.app.ui.theme.CozyDeskTheme
import kotlin.math.roundToInt

/**
 * 同窗口毛玻璃采样状态：仅在存在已打开的二级菜单 / 浮层时记录底层画面，
 * 平时零额外 GPU 录制开销。
 */
@Stable
class BackdropBlurState internal constructor(
    val graphicsLayer: GraphicsLayer
) {
    var rootPositionInRoot by mutableStateOf(Offset.Zero)
    private var activeConsumers by mutableIntStateOf(0)

    val isActive: Boolean
        get() = activeConsumers > 0

    fun acquire() {
        activeConsumers += 1
    }

    fun release() {
        activeConsumers = (activeConsumers - 1).coerceAtLeast(0)
    }
}

@Composable
fun rememberBackdropBlurState(): BackdropBlurState {
    val graphicsLayer = rememberGraphicsLayer()
    return remember(graphicsLayer) { BackdropBlurState(graphicsLayer) }
}

val LocalBackdropBlurState = staticCompositionLocalOf<BackdropBlurState?> { null }

/**
 * 标记需要被二级毛玻璃浮层采样的底层内容（仅在二级浮层展开时录制）。
 */
fun Modifier.recordBackdrop(state: BackdropBlurState): Modifier = this
    .onGloballyPositioned { coords ->
        state.rootPositionInRoot = coords.positionInRoot()
    }
    .drawWithContent {
        if (state.isActive) {
            state.graphicsLayer.record {
                this@drawWithContent.drawContent()
            }
            drawLayer(state.graphicsLayer)
        } else {
            drawContent()
        }
    }

/**
 * 二级菜单 / 浮层专用的同窗口真实高斯模糊毛玻璃容器：
 * - API 31+：仅在当前圆角容器内部对正下方像素施加 GPU RenderEffect 高斯模糊，外部背景保持锐利；
 * - API 29-30 或无 Backdrop 采样源：自动降级为稍高不透明度的暖色半透面板，确保文字清晰可读；
 * - 全程 zero shadowElevation，避免 Android HWUI 半透明圆角阴影透出伪影。
 */
@Composable
fun FrostedGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    tintColor: Color = CozyDeskTheme.colors.surfaceCard,
    fallbackColor: Color = CozyDeskTheme.colors.surfaceCardElevated,
    border: BorderStroke? = BorderStroke(1.dp, CozyDeskTheme.colors.cardBorder),
    blurRadius: Dp = 22.dp,
    contentColor: Color = CozyDeskTheme.colors.textPrimary,
    content: @Composable BoxScope.() -> Unit
) {
    val backdropState = LocalBackdropBlurState.current
    val supportsNativeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val useBlur = supportsNativeBlur && backdropState != null && blurRadius > 0.dp
    val density = LocalDensity.current
    val blurRadiusPx = remember(density, blurRadius) { with(density) { blurRadius.toPx() } }
    var positionInRoot by remember { mutableStateOf(Offset.Zero) }

    if (useBlur) {
        DisposableEffect(backdropState) {
            backdropState.acquire()
            onDispose { backdropState.release() }
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                positionInRoot = coords.positionInRoot()
            }
            .clip(shape)
    ) {
        if (useBlur) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        clip = true
                        this.shape = shape
                        renderEffect = BlurEffect(
                            radiusX = blurRadiusPx,
                            radiusY = blurRadiusPx,
                            edgeTreatment = TileMode.Clamp
                        )
                    }
                    .drawBehind {
                        val offsetX = backdropState.rootPositionInRoot.x - positionInRoot.x
                        val offsetY = backdropState.rootPositionInRoot.y - positionInRoot.y
                        translate(left = offsetX, top = offsetY) {
                            drawLayer(backdropState.graphicsLayer)
                        }
                    }
            )
        }

        val overlayColor = if (useBlur) tintColor else fallbackColor
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(overlayColor)
                .let { mod ->
                    if (border != null) mod.border(border, shape) else mod
                }
        )

        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

/**
 * 同窗口二级下拉菜单宿主请求：避免 Compose Popup 独立 Window 导致无法共享 RenderNode 毛玻璃采样。
 */
@Immutable
data class OverlayMenuRequest(
    val id: String,
    val anchorBoundsInRoot: Rect,
    val width: Dp,
    val alignEnd: Boolean = false,
    val offsetY: Dp = 8.dp,
    val content: @Composable (dismiss: () -> Unit) -> Unit
)

@Stable
class OverlayMenuController {
    var activeRequest by mutableStateOf<OverlayMenuRequest?>(null)
        private set

    fun show(request: OverlayMenuRequest) {
        activeRequest = request
    }

    fun updateAnchorIfActive(id: String, boundsInRoot: Rect) {
        val current = activeRequest
        if (current != null && current.id == id && current.anchorBoundsInRoot != boundsInRoot) {
            activeRequest = current.copy(anchorBoundsInRoot = boundsInRoot)
        }
    }

    fun updateContentIfActive(id: String, content: @Composable (dismiss: () -> Unit) -> Unit) {
        val current = activeRequest
        if (current != null && current.id == id) {
            activeRequest = current.copy(content = content)
        }
    }

    fun dismiss(id: String? = null) {
        if (id == null || activeRequest?.id == id) {
            activeRequest = null
        }
    }
}

@Composable
fun rememberOverlayMenuController(): OverlayMenuController =
    remember { OverlayMenuController() }

val LocalOverlayMenuController = staticCompositionLocalOf<OverlayMenuController?> { null }

/**
 * 渲染在主窗口 Overlay 层的毛玻璃二级菜单宿主（自动贴合锚点并限制在窗口安全边距内）。
 */
@Composable
fun OverlayMenuHost(
    controller: OverlayMenuController,
    modifier: Modifier = Modifier
) {
    val request = controller.activeRequest
    val density = LocalDensity.current
    val deskColors = CozyDeskTheme.colors

    if (request != null) {
        BackHandler { controller.dismiss() }
    }

    AnimatedVisibility(
        visible = request != null,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(110)),
        modifier = modifier.fillMaxSize()
    ) {
        val active = request ?: return@AnimatedVisibility
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { controller.dismiss() }
                )
        ) {
            val edgeMarginPx = with(density) { 12.dp.roundToPx() }
            val containerWidthPx = with(density) { maxWidth.roundToPx() }
            val containerHeightPx = with(density) { maxHeight.roundToPx() }
            val menuWidthPx = with(density) { active.width.roundToPx() }
                .coerceAtMost((containerWidthPx - edgeMarginPx * 2).coerceAtLeast(1))
            val offsetYPx = with(density) { active.offsetY.roundToPx() }
            val anchor = active.anchorBoundsInRoot

            val desiredX = if (active.alignEnd) {
                anchor.right.roundToInt() - menuWidthPx
            } else {
                anchor.left.roundToInt()
            }
            val clampedX = desiredX.coerceIn(
                edgeMarginPx,
                (containerWidthPx - menuWidthPx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
            )
            var measuredHeightPx by remember(active.id) { mutableIntStateOf(0) }
            val desiredYBelow = anchor.bottom.roundToInt() + offsetYPx
            val clampedY = if (measuredHeightPx > 0 && desiredYBelow + measuredHeightPx + edgeMarginPx > containerHeightPx) {
                val desiredYAbove = anchor.top.roundToInt() - measuredHeightPx - offsetYPx
                desiredYAbove.coerceIn(
                    edgeMarginPx,
                    (containerHeightPx - measuredHeightPx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
                )
            } else {
                desiredYBelow.coerceAtLeast(edgeMarginPx)
            }

            val menuTint = if (deskColors.isNight) {
                deskColors.surfaceCard.copy(alpha = 0.72f)
            } else {
                deskColors.surfaceCard.copy(alpha = 0.76f)
            }

            FrostedGlassSurface(
                shape = RoundedCornerShape(22.dp),
                tintColor = menuTint,
                fallbackColor = deskColors.surfaceCardElevated,
                border = BorderStroke(1.dp, deskColors.cardBorder),
                blurRadius = 22.dp,
                modifier = Modifier
                    .offset { IntOffset(clampedX, clampedY) }
                    .width(with(density) { menuWidthPx.toDp() })
                    .onGloballyPositioned { coords ->
                        measuredHeightPx = coords.size.height
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                active.content { controller.dismiss() }
            }
        }
    }
}

/**
 * 为独立 Dialog 窗口启用 Android 12+ 官方圆角窗口背景高斯模糊（setBackgroundBlurRadius），
 * 仅模糊弹窗圆角范围内，外部保持原有半透明暗色遮罩与锐利背景。
 */
@Composable
fun DialogWindowBlurEffect(
    cornerRadius: Dp = 22.dp,
    blurRadius: Dp = 20.dp,
    backgroundColor: Color = CozyDeskTheme.colors.surfaceCardElevated.copy(alpha = 0.80f),
    dimAmount: Float = 0.28f
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val bgArgb = backgroundColor.toArgb()

    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        val cornerPx = with(density) { cornerRadius.toPx() }
        val blurPx = with(density) { blurRadius.roundToPx() }
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(dimAmount)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.setBackgroundDrawable(
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    this.cornerRadius = cornerPx
                    setColor(bgArgb)
                }
            )
            window.setBackgroundBlurRadius(blurPx)
        }
    }
}

/**
 * 书桌半透明面板容器（强制 `shadowElevation = 0.dp`，防 HWUI 半透明圆角阴影渗色伪影，见 4a6f7ca）。
 * 不暴露 `shadowElevation` 参数，从接口层杜绝误传非零阴影。
 */
@Composable
fun DeskSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    color: Color = CozyDeskTheme.colors.surfaceCard,
    contentColor: Color = contentColorFor(color),
    tonalElevation: Dp = 0.dp,
    border: BorderStroke? = null,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = color,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        shadowElevation = 0.dp,
        border = border,
        content = content
    )
}

/**
 * 可点击版书桌半透明面板容器（强制 `shadowElevation = 0.dp`）。
 */
@Composable
fun DeskSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(22.dp),
    color: Color = CozyDeskTheme.colors.surfaceCard,
    contentColor: Color = contentColorFor(color),
    tonalElevation: Dp = 0.dp,
    border: BorderStroke? = null,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        color = color,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        shadowElevation = 0.dp,
        border = border,
        interactionSource = interactionSource,
        content = content
    )
}

/**
 * 统一圆角毛玻璃对话框容器：
 * - 自动配对 [DialogWindowBlurEffect] 启用 API 31+ 圆角窗口背景高斯模糊；
 * - 内容容器固定走 [DeskSurface]（强制 `shadowElevation = 0.dp`）。
 */
@Composable
fun DeskDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    properties: DialogProperties = DialogProperties(),
    cornerRadius: Dp = 22.dp,
    shape: Shape = RoundedCornerShape(cornerRadius),
    color: Color = CozyDeskTheme.colors.surfaceCardElevated,
    border: BorderStroke? = BorderStroke(1.dp, CozyDeskTheme.colors.cardBorder),
    content: @Composable () -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = properties
    ) {
        DialogWindowBlurEffect(cornerRadius = cornerRadius)
        DeskSurface(
            modifier = modifier,
            shape = shape,
            color = color,
            border = border,
            content = content
        )
    }
}

package com.cozydesk.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.cozydesk.app.ui.theme.LocalStudyDeskColors

/**
 * 暖色系圆形头像展示组件（统一音乐抽屉与设置页头像渲染）：
 * - 未加载、空白地址或加载失败时展示基于 [LocalStudyDeskColors] 主强调色的占位图标；
 * - 使用 Coil 异步交叉淡入加载，严格避免纯白/纯黑硬编码。
 */
@Composable
fun WarmAvatarImage(
    url: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    placeholderIconSize: Dp = 16.dp
) {
    val deskColors = LocalStudyDeskColors.current
    var isLoaded by remember(url) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!isLoaded) {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                tint = deskColors.primaryAccent,
                modifier = Modifier.size(placeholderIconSize)
            )
        }
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(url)
                    .crossfade(true)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onSuccess = { isLoaded = true },
                onError = { isLoaded = false },
                onLoading = { isLoaded = false },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

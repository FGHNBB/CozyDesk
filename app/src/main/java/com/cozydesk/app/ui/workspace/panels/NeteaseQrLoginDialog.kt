package com.cozydesk.app.ui.workspace.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.cozydesk.app.domain.model.QrLoginState
import com.cozydesk.app.ui.components.DialogWindowBlurEffect
import com.cozydesk.app.ui.components.QrCodeImage
import com.cozydesk.app.ui.theme.CozyDeskTheme

/**
 * 网易云音乐扫码登录弹窗（暖色磨砂风格）：
 * - 完整覆盖 QrLoginState 全部 7 种状态；
 * - 通过 DisposableEffect 在弹窗退出时自动调用 onStopPolling，避免重复触发 onDismiss 且杜绝后台轮询泄漏。
 */
@Composable
fun NeteaseQrLoginDialog(
    qrLoginState: QrLoginState,
    onDismiss: () -> Unit,
    onStopPolling: () -> Unit,
    onRefreshQr: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val currentOnStopPolling by rememberUpdatedState(onStopPolling)

    DisposableEffect(Unit) {
        onDispose {
            currentOnStopPolling()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DialogWindowBlurEffect(cornerRadius = 20.dp)
        Surface(
            modifier = Modifier.width(380.dp),
            shape = RoundedCornerShape(20.dp),
            color = deskColors.surfaceCardElevated,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 弹窗顶部标题与关闭按钮
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(32.dp),
                        shape = CircleShape,
                        color = deskColors.primaryAccent.copy(alpha = 0.16f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                tint = deskColors.primaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "网易云扫码登录",
                            style = MaterialTheme.typography.titleMedium,
                            color = deskColors.textPrimary
                        )
                        Text(
                            text = "客户端直连 · Cookie 仅保存于本地设备",
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.textSecondary
                        )
                    }
                    Surface(
                        onClick = onDismiss,
                        modifier = Modifier.size(30.dp),
                        shape = CircleShape,
                        color = deskColors.trackInactive.copy(alpha = 0.7f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "关闭扫码弹窗",
                                tint = deskColors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // 状态机主体内容区
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when (qrLoginState) {
                        QrLoginState.Idle,
                        QrLoginState.Loading -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(38.dp),
                                    strokeWidth = 3.dp,
                                    color = deskColors.primaryAccent,
                                    trackColor = deskColors.trackInactive
                                )
                                Text(
                                    text = "正在获取网易云登录二维码...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = deskColors.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        is QrLoginState.Ready -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                QrCodeImage(
                                    content = qrLoginState.qrContent,
                                    sizeDp = 200.dp
                                )
                                Text(
                                    text = "请打开手机「网易云音乐」扫一扫登录",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = deskColors.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        is QrLoginState.WaitingConfirm -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.size(76.dp),
                                    shape = CircleShape,
                                    color = deskColors.primaryAccent.copy(alpha = 0.16f),
                                    border = BorderStroke(2.dp, deskColors.primaryAccent.copy(alpha = 0.55f))
                                ) {
                                    QrUserAvatar(
                                        avatarUrl = qrLoginState.avatarUrl,
                                        contentDescription = qrLoginState.nickname ?: "扫码用户头像"
                                    )
                                }

                                if (!qrLoginState.nickname.isNullOrBlank()) {
                                    Text(
                                        text = qrLoginState.nickname,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = deskColors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = deskColors.primaryAccent.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.35f))
                                ) {
                                    Text(
                                        text = "手机已扫码，请在手机端点击确认登录",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = deskColors.primaryAccent,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }

                        is QrLoginState.Expired -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    onClick = onRefreshQr,
                                    modifier = Modifier.size(200.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = deskColors.surfaceCard.copy(alpha = 0.72f),
                                    border = BorderStroke(1.dp, deskColors.cardBorder)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.QrCode2,
                                            contentDescription = null,
                                            tint = deskColors.textSecondary.copy(alpha = 0.35f),
                                            modifier = Modifier.size(64.dp)
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Button(
                                            onClick = onRefreshQr,
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = deskColors.primaryAccent,
                                                contentColor = deskColors.onPrimaryAccent
                                            )
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = "点击刷新二维码",
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = qrLoginState.message.ifBlank { "二维码已过期，请点击刷新" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = deskColors.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        is QrLoginState.Error -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.size(56.dp),
                                    shape = CircleShape,
                                    color = deskColors.primaryAccent.copy(alpha = 0.16f)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.ErrorOutline,
                                            contentDescription = null,
                                            tint = deskColors.primaryAccent,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = qrLoginState.message.ifBlank { "获取二维码失败，请检查网络后重试" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = deskColors.textPrimary,
                                    textAlign = TextAlign.Center
                                )

                                Button(
                                    onClick = onRefreshQr,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = deskColors.primaryAccent,
                                        contentColor = deskColors.onPrimaryAccent
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "重试",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }

                        is QrLoginState.Success -> {
                            val nicknameSuffix = qrLoginState.account.nickname
                                ?.takeIf { it.isNotBlank() }
                                ?.let { " $it" }
                                ?: ""
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.size(64.dp),
                                    shape = CircleShape,
                                    color = deskColors.secondaryAccent.copy(alpha = 0.18f)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "登录成功",
                                            tint = deskColors.secondaryAccent,
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = "登录成功，欢迎回来$nicknameSuffix",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = deskColors.textPrimary,
                                    textAlign = TextAlign.Center
                                )

                                Text(
                                    text = "正在同步你的网易云学习歌单...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = deskColors.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QrUserAvatar(
    avatarUrl: String?,
    contentDescription: String
) {
    val deskColors = CozyDeskTheme.colors
    var isLoaded by remember(avatarUrl) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!isLoaded) {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                tint = deskColors.primaryAccent,
                modifier = Modifier.size(34.dp)
            )
        }
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(avatarUrl)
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

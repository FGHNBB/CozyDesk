package com.cozydesk.app.ui.workspace.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cozydesk.app.ui.components.DialogWindowBlurEffect
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle

// 昼夜适配的暖红警示色，避免刺眼纯色并保证与暖纸/深咖背景的对比度
private val DayLogoutWarningAccent = Color(0xFFC94A38)
private val DayLogoutWarningText = Color(0xFFA93828)
private val NightLogoutWarningAccent = Color(0xFFE87664)
private val NightLogoutWarningText = Color(0xFFF29687)

/**
 * 网易云账号退出 / 清除公开 UID 二次确认弹窗：
 * - 复用 CozyDeskTheme.colors 昼夜暖色毛玻璃体系，配合暖红警示色醒目标注风险；
 * - 默认不勾选确认复选框，仅勾选后启用「确认退出登录」按钮；
 * - 取消或点击外部关闭时自动重置勾选状态。
 */
@Composable
fun NeteaseLogoutConfirmDialog(
    accountNickname: String? = null,
    accountUid: Long? = null,
    isPublicUidOnly: Boolean = false,
    onConfirmLogout: () -> Unit,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val warningAccent = if (deskColors.isNight) NightLogoutWarningAccent else DayLogoutWarningAccent
    val warningText = if (deskColors.isNight) NightLogoutWarningText else DayLogoutWarningText
    val warningContainerAlpha = if (deskColors.isNight) 0.14f else 0.09f
    val warningBorderAlpha = if (deskColors.isNight) 0.48f else 0.40f

    var isConfirmed by remember(accountNickname, accountUid, isPublicUidOnly) {
        mutableStateOf(false)
    }

    val handleDismiss = {
        isConfirmed = false
        onDismiss()
    }

    val displayNickname = accountNickname?.trim()?.takeIf { it.isNotEmpty() }
    val dialogTitle = if (isPublicUidOnly) "确认清除公开 UID" else "确认退出网易云账号"
    val warningHeadline = if (isPublicUidOnly) {
        "当前操作将会清除公开 UID"
    } else {
        "当前操作将会退出登录"
    }
    val warningBody = if (isPublicUidOnly) {
        "当前操作将会清除本机保存的公开 UID，并清空当前同步的网易云歌单列表，清除后需重新填写 UID 或扫码登录才能继续浏览歌单。"
    } else {
        "当前操作将会退出网易云音乐账号，并清除本机加密保存的登录凭据，退出后需重新扫码或导入 Cookie 才能继续播放网易云歌单。"
    }
    val checkboxLabel = if (isPublicUidOnly) {
        "我已知晓并确认清除当前公开 UID"
    } else {
        "我已知晓并确认退出当前网易云音乐账号"
    }
    val confirmButtonLabel = if (isPublicUidOnly) "确认清除 UID" else "确认退出登录"

    Dialog(
        onDismissRequest = handleDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DialogWindowBlurEffect()
        Surface(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 460.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = deskColors.surfaceCardElevated,
            border = BorderStroke(1.dp, warningAccent.copy(alpha = 0.32f)),
            shadowElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 弹窗顶部标题与关闭按钮
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(38.dp),
                        shape = CircleShape,
                        color = warningAccent.copy(alpha = if (deskColors.isNight) 0.18f else 0.13f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                tint = warningAccent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dialogTitle,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = deskColors.textPrimary
                        )
                        Text(
                            text = if (isPublicUidOnly) "高风险操作 · 将断开歌单同步" else "高风险操作 · 将退出账号登录",
                            style = MaterialTheme.typography.labelSmall,
                            color = warningText
                        )
                    }
                    Surface(
                        onClick = handleDismiss,
                        modifier = Modifier.size(32.dp),
                        shape = CircleShape,
                        color = deskColors.trackInactive.copy(alpha = 0.72f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "关闭确认弹窗",
                                tint = deskColors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // 醒目暖红警示卡片
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = warningAccent.copy(alpha = warningContainerAlpha),
                    border = BorderStroke(1.dp, warningAccent.copy(alpha = warningBorderAlpha))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = warningAccent,
                                modifier = Modifier.size(19.dp)
                            )
                            Text(
                                text = warningHeadline,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = warningText
                            )
                        }

                        Text(
                            text = warningBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = warningText
                        )

                        if (displayNickname != null || accountUid != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, warningAccent.copy(alpha = 0.28f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = when {
                                            displayNickname != null && accountUid != null ->
                                                "当前账号：$displayNickname"
                                            displayNickname != null ->
                                                "当前账号：$displayNickname"
                                            else ->
                                                "当前公开 UID：$accountUid"
                                        },
                                        style = if (displayNickname != null) {
                                            MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.Medium
                                            )
                                        } else {
                                            TabularNumberTextStyle.copy(
                                                fontSize = MaterialTheme.typography.labelMedium.fontSize,
                                                fontWeight = FontWeight.Medium
                                            )
                                        },
                                        color = deskColors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (displayNickname != null && accountUid != null) {
                                        Text(
                                            text = "UID: $accountUid",
                                            style = TabularNumberTextStyle.copy(
                                                fontSize = MaterialTheme.typography.labelSmall.fontSize
                                            ),
                                            color = deskColors.textSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 复选框确认行（整行可点击，对平板触控友好）
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .toggleable(
                            value = isConfirmed,
                            role = Role.Checkbox,
                            onValueChange = { isConfirmed = it }
                        ),
                    shape = RoundedCornerShape(14.dp),
                    color = if (isConfirmed) {
                        warningAccent.copy(alpha = if (deskColors.isNight) 0.14f else 0.08f)
                    } else {
                        deskColors.surfaceCard.copy(alpha = 0.72f)
                    },
                    border = BorderStroke(
                        width = if (isConfirmed) 1.5.dp else 1.dp,
                        color = if (isConfirmed) {
                            warningAccent.copy(alpha = 0.55f)
                        } else {
                            deskColors.cardBorder
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = isConfirmed,
                            onCheckedChange = null,
                            colors = CheckboxDefaults.colors(
                                checkedColor = warningAccent,
                                uncheckedColor = deskColors.textSecondary,
                                checkmarkColor = deskColors.onPrimaryAccent
                            )
                        )
                        Text(
                            text = checkboxLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isConfirmed) FontWeight.Medium else FontWeight.Normal
                            ),
                            color = deskColors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // 底部操作按钮组
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = handleDismiss,
                        modifier = Modifier.heightIn(min = 44.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "取消",
                            style = MaterialTheme.typography.labelLarge,
                            color = deskColors.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = {
                            if (isConfirmed) {
                                isConfirmed = false
                                onConfirmLogout()
                            }
                        },
                        enabled = isConfirmed,
                        modifier = Modifier.heightIn(min = 44.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = warningAccent,
                            contentColor = deskColors.onPrimaryAccent,
                            disabledContainerColor = deskColors.trackInactive,
                            disabledContentColor = deskColors.textSecondary.copy(alpha = 0.65f)
                        )
                    ) {
                        Text(
                            text = confirmButtonLabel,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

package com.cozydesk.app.ui.workspace.panels

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.NeteaseQualityLevel
import com.cozydesk.app.domain.model.NeteaseUiState
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.ui.components.WarmAvatarImage
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import com.cozydesk.app.ui.workspace.coordinator.NeteaseActions

@Composable
internal fun NeteaseDirectSettingsSection(
    preferences: UserPreferences,
    neteaseState: NeteaseUiState,
    neteaseActions: NeteaseActions
) {
    val deskColors = CozyDeskTheme.colors
    val account = neteaseState.account
    val selectedQuality = preferences.parsedNeteaseQuality

    var uidInput by remember(account.uid, account.isPublicUidOnly) {
        mutableStateOf(
            if (account.isPublicUidOnly && account.uid != null) account.uid.toString() else ""
        )
    }
    var cookieExpanded by remember { mutableStateOf(false) }
    var cookieInput by remember { mutableStateOf("") }
    var showLogoutConfirmDialog by remember { mutableStateOf(false) }
    var logoutDialogIsPublicUidOnly by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudQueue,
                contentDescription = null,
                tint = deskColors.primaryAccent,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = "网易云音乐直连",
                style = MaterialTheme.typography.titleSmall,
                color = deskColors.primaryAccent
            )
        }

        // 账号状态卡片
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.68f),
            border = BorderStroke(1.dp, deskColors.cardBorder)
        ) {
            when {
                account.isLoggedIn -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(44.dp),
                            shape = CircleShape,
                            color = deskColors.primaryAccent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, deskColors.cardBorder)
                        ) {
                            WarmAvatarImage(
                                url = account.avatarUrl,
                                contentDescription = account.nickname ?: "网易云头像",
                                placeholderIconSize = 22.dp
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = account.nickname?.takeIf { it.isNotBlank() } ?: "网易云用户",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = deskColors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = deskColors.secondaryAccent.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = "已登录",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = deskColors.secondaryAccent,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "UID: ${account.uid ?: "-"}",
                                style = TabularNumberTextStyle.copy(
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize
                                ),
                                color = deskColors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            onClick = {
                                logoutDialogIsPublicUidOnly = false
                                showLogoutConfirmDialog = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = deskColors.surfaceCard,
                            border = BorderStroke(1.dp, deskColors.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = "退出登录",
                                    tint = deskColors.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "退出登录（清空 Cookie）",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = deskColors.textSecondary
                                )
                            }
                        }
                    }
                }

                account.isPublicUidOnly && account.uid != null -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "当前为公开 UID 只读模式",
                                style = MaterialTheme.typography.titleSmall,
                                color = deskColors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "UID: ${account.uid} · 扫码登录可解锁私人歌单与更高音质",
                                style = TabularNumberTextStyle.copy(
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize
                                ),
                                color = deskColors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Surface(
                            onClick = {
                                logoutDialogIsPublicUidOnly = true
                                showLogoutConfirmDialog = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = deskColors.surfaceCard,
                            border = BorderStroke(1.dp, deskColors.cardBorder)
                        ) {
                            Text(
                                text = "清除 UID",
                                style = MaterialTheme.typography.labelMedium,
                                color = deskColors.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = neteaseActions::openQrLogin,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = deskColors.primaryAccent,
                                contentColor = deskColors.onPrimaryAccent
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("网易云扫码登录", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "未登录网易云账号",
                                style = MaterialTheme.typography.titleSmall,
                                color = deskColors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "客户端直连，无需外部后端",
                                style = MaterialTheme.typography.bodySmall,
                                color = deskColors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Button(
                            onClick = neteaseActions::openQrLogin,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = deskColors.primaryAccent,
                                contentColor = deskColors.onPrimaryAccent
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("网易云扫码登录", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // 播放音质 3 段选择胶囊
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.62f),
            border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.75f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "在线播放音质",
                        style = MaterialTheme.typography.bodyMedium,
                        color = deskColors.textPrimary
                    )
                    Text(
                        text = "优先按选定档位解析网易云直链，受限时自动回退可用音质",
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Surface(
                    modifier = Modifier
                        .width(252.dp)
                        .height(34.dp),
                    shape = RoundedCornerShape(11.dp),
                    color = deskColors.trackInactive.copy(alpha = 0.68f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        NeteaseQualityLevel.entries.forEach { level ->
                            val selected = level == selectedQuality
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { neteaseActions.updateQuality(level) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) deskColors.surfaceCardElevated else Color.Transparent,
                                shadowElevation = 0.dp
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = level.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) deskColors.primaryAccent else deskColors.textSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 自动跳过 VIP 试听开关
        SettingsSwitchRow(
            label = "自动跳过 VIP 试听曲目",
            subtitle = "播放到 30 秒 VIP 试听或无版权歌曲时自动跳转下一首，避免打断沉浸专注",
            checked = preferences.skipVipPreview,
            onCheckedChange = neteaseActions::setSkipVipPreview
        )

        // 辅助模式 1：仅填 UID 拉取公开歌单（免登录）
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.56f),
            border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.78f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "仅填 UID 拉取公开歌单（免登录）",
                    style = MaterialTheme.typography.labelLarge,
                    color = deskColors.textPrimary
                )
                Text(
                    text = "输入网易云数字用户 ID，无需扫码即可拉取该账号的公开自建与收藏歌单",
                    style = MaterialTheme.typography.bodySmall,
                    color = deskColors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = uidInput,
                        onValueChange = { raw -> uidInput = raw.filter { it.isDigit() }.take(20) },
                        placeholder = { Text("例如：32953014") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = deskColors.primaryAccent,
                            unfocusedBorderColor = deskColors.cardBorder,
                            focusedTextColor = deskColors.textPrimary,
                            unfocusedTextColor = deskColors.textPrimary,
                            cursorColor = deskColors.primaryAccent
                        )
                    )
                    Button(
                        onClick = { neteaseActions.applyPublicUid(uidInput.trim()) },
                        enabled = uidInput.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = deskColors.primaryAccent,
                            contentColor = deskColors.onPrimaryAccent
                        )
                    ) {
                        Text("应用 UID", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // 辅助模式 2：手动粘贴 Cookie（风控备选，可折叠）
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.56f),
            border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.78f))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { cookieExpanded = !cookieExpanded }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = deskColors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "手动粘贴 Cookie（风控备选）",
                            style = MaterialTheme.typography.labelLarge,
                            color = deskColors.textPrimary
                        )
                        Text(
                            text = "当扫码登录触发风控时，可粘贴网页端 MUSIC_U Cookie 直接鉴权",
                            style = MaterialTheme.typography.bodySmall,
                            color = deskColors.textSecondary
                        )
                    }
                    Icon(
                        imageVector = if (cookieExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (cookieExpanded) "收起手动 Cookie" else "展开手动 Cookie",
                        tint = deskColors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                AnimatedVisibility(visible = cookieExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = cookieInput,
                            onValueChange = { cookieInput = it },
                            placeholder = { Text("MUSIC_U=...; __csrf=...") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = deskColors.primaryAccent,
                                unfocusedBorderColor = deskColors.cardBorder,
                                focusedTextColor = deskColors.textPrimary,
                                unfocusedTextColor = deskColors.textPrimary,
                                cursorColor = deskColors.primaryAccent
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Button(
                                onClick = { neteaseActions.applyManualCookie(cookieInput.trim()) },
                                enabled = cookieInput.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = deskColors.primaryAccent,
                                    contentColor = deskColors.onPrimaryAccent
                                )
                            ) {
                                Text("保存并验证", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLogoutConfirmDialog) {
        NeteaseLogoutConfirmDialog(
            accountNickname = account.nickname,
            accountUid = account.uid,
            isPublicUidOnly = logoutDialogIsPublicUidOnly,
            onConfirmLogout = {
                showLogoutConfirmDialog = false
                neteaseActions.logout()
            },
            onDismiss = {
                showLogoutConfirmDialog = false
            }
        )
    }
}

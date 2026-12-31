package com.cozydesk.app.ui.workspace.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cozydesk.app.domain.model.CountdownPillDisplay
import com.cozydesk.app.domain.model.DeskCompanionTab
import com.cozydesk.app.domain.model.DeskCompanionUiState
import com.cozydesk.app.domain.model.NormalizedPoint
import com.cozydesk.app.domain.model.QuickNote
import com.cozydesk.app.domain.model.ScratchpadInkColor
import com.cozydesk.app.domain.model.ScratchpadStroke
import com.cozydesk.app.domain.model.ScratchpadStrokeWidth
import com.cozydesk.app.ui.components.DeskSurface
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import com.cozydesk.app.ui.workspace.coordinator.DeskCompanionActions

/**
 * 专注空间顶部细长倒数日胶囊（位于番茄钟横幅正下方、灵感便签/草稿纸卡片正上方）。
 */
@Composable
fun FocusCountdownPillBar(
    pill: CountdownPillDisplay?,
    compactLayout: Boolean,
    onOpenManager: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val accentColor = when {
        pill == null -> deskColors.textSecondary
        pill.isAllExpired -> deskColors.textSecondary
        pill.daysRemaining == 0L -> deskColors.primaryAccent
        else -> deskColors.primaryAccent
    }

    DeskSurface(
        onClick = onOpenManager,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = deskColors.surfaceCard,
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 16.dp,
                    vertical = if (compactLayout) 9.dp else 11.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .background(
                        color = accentColor.copy(alpha = 0.14f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Flag,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            }

            if (pill == null) {
                Text(
                    text = "添加备考 / 重要节点倒数日",
                    style = MaterialTheme.typography.labelLarge,
                    color = deskColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = deskColors.trackInactive.copy(alpha = 0.72f)
                ) {
                    Text(
                        text = "点击管理",
                        style = MaterialTheme.typography.labelSmall,
                        color = deskColors.textSecondary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            } else {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!pill.event.tag.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = deskColors.primaryAccent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = pill.event.tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = deskColors.primaryAccent,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = pill.event.title,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = deskColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (pill.isAllExpired) {
                        deskColors.trackInactive.copy(alpha = 0.72f)
                    } else {
                        deskColors.primaryAccent.copy(alpha = 0.16f)
                    }
                ) {
                    Text(
                        text = pill.displayText,
                        style = TabularNumberTextStyle.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (pill.isAllExpired) deskColors.textSecondary else deskColors.primaryAccent,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * 专注空间常驻「杂念速记 / 草稿纸」暖色磨砂卡片（可收起为小胶囊以展现锐利书房背景）。
 */
@Composable
fun FocusCompanionCard(
    state: DeskCompanionUiState,
    actions: DeskCompanionActions,
    compactLayout: Boolean,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val activeNotesCount = remember(state.quickNotes) {
        state.quickNotes.count { !it.convertedToTask }
    }

    if (!state.isPanelExpanded) {
        DeskSurface(
            onClick = actions.onTogglePanelExpanded,
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = deskColors.surfaceCard,
            border = BorderStroke(1.dp, deskColors.cardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = 16.dp,
                        vertical = if (compactLayout) 9.dp else 11.dp
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (state.selectedTab == DeskCompanionTab.QUICK_NOTES) {
                        Icons.Rounded.EditNote
                    } else {
                        Icons.Rounded.Draw
                    },
                    contentDescription = null,
                    tint = deskColors.primaryAccent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "杂念速记 · 草稿纸",
                    style = MaterialTheme.typography.labelLarge,
                    color = deskColors.textPrimary
                )
                if (activeNotesCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = deskColors.primaryAccent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "$activeNotesCount",
                            style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                            color = deskColors.primaryAccent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = "展开灵感便签与草稿纸",
                    tint = deskColors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        return
    }

    DeskSurface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 210.dp, max = if (compactLayout) 290.dp else 360.dp),
        shape = RoundedCornerShape(22.dp),
        color = deskColors.surfaceCard,
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (compactLayout) 12.dp else 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 顶部标签栏 + 收起按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompanionTabChip(
                    label = DeskCompanionTab.QUICK_NOTES.label,
                    badge = if (state.quickNotes.isNotEmpty()) "${state.quickNotes.size}" else null,
                    icon = Icons.Rounded.EditNote,
                    selected = state.selectedTab == DeskCompanionTab.QUICK_NOTES,
                    onClick = { actions.onSelectTab(DeskCompanionTab.QUICK_NOTES) }
                )
                CompanionTabChip(
                    label = DeskCompanionTab.SCRATCHPAD.label,
                    badge = "${state.scratchpad.currentPageIndex + 1}/${state.scratchpad.pages.size}",
                    icon = Icons.Rounded.Draw,
                    selected = state.selectedTab == DeskCompanionTab.SCRATCHPAD,
                    onClick = { actions.onSelectTab(DeskCompanionTab.SCRATCHPAD) }
                )
                Spacer(modifier = Modifier.weight(1f))
                Surface(
                    onClick = actions.onTogglePanelExpanded,
                    shape = RoundedCornerShape(10.dp),
                    color = deskColors.trackInactive.copy(alpha = 0.52f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ExpandLess,
                            contentDescription = "收起为小胶囊",
                            tint = deskColors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        if (!compactLayout) {
                            Text(
                                text = "收起",
                                style = MaterialTheme.typography.labelSmall,
                                color = deskColors.textSecondary
                            )
                        }
                    }
                }
            }

            when (state.selectedTab) {
                DeskCompanionTab.QUICK_NOTES -> {
                    QuickNotesTabContent(
                        notes = state.quickNotes,
                        onAddNote = actions.onAddQuickNote,
                        onConvertToTask = actions.onConvertNoteToTask,
                        onDeleteNote = actions.onDeleteQuickNote,
                        onNotifyCopied = actions.onNotifyNoteCopied,
                        modifier = Modifier.weight(1f)
                    )
                }

                DeskCompanionTab.SCRATCHPAD -> {
                    ScratchpadTabContent(
                        state = state,
                        actions = actions,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompanionTabChip(
    label: String,
    badge: String?,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            deskColors.primaryAccent.copy(alpha = 0.16f)
        } else {
            deskColors.trackInactive.copy(alpha = 0.42f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) {
                deskColors.primaryAccent.copy(alpha = 0.45f)
            } else {
                deskColors.cardBorder.copy(alpha = 0.55f)
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) deskColors.primaryAccent else deskColors.textSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) deskColors.primaryAccent else deskColors.textSecondary
            )
            if (badge != null) {
                Text(
                    text = badge,
                    style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                    color = if (selected) deskColors.primaryAccent else deskColors.textSecondary.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun QuickNotesTabContent(
    notes: List<QuickNote>,
    onAddNote: (String) -> Unit,
    onConvertToTask: (QuickNote) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onNotifyCopied: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val clipboardManager = LocalClipboardManager.current
    var draft by rememberSaveable { mutableStateOf("") }

    fun submitDraft() {
        val clean = draft.trim()
        if (clean.isEmpty()) return
        onAddNote(clean)
        draft = ""
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                singleLine = true,
                placeholder = {
                    Text(
                        text = "闪过一个杂念或灵感？回车速记，继续专注…",
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = deskColors.textPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submitDraft() }),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = deskColors.primaryAccent,
                    unfocusedBorderColor = deskColors.cardBorder,
                    focusedContainerColor = deskColors.surfaceCardElevated.copy(alpha = 0.65f),
                    unfocusedContainerColor = deskColors.surfaceCardElevated.copy(alpha = 0.45f),
                    cursorColor = deskColors.primaryAccent
                ),
                modifier = Modifier.weight(1f)
            )
            Surface(
                onClick = ::submitDraft,
                enabled = draft.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                color = if (draft.isNotBlank()) {
                    deskColors.primaryAccent
                } else {
                    deskColors.trackInactive.copy(alpha = 0.65f)
                }
            ) {
                Box(
                    modifier = Modifier.padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "保存便签",
                        tint = if (draft.isNotBlank()) deskColors.onPrimaryAccent else deskColors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (notes.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "想到什么随手记在这里，不打断当前番茄钟",
                    style = MaterialTheme.typography.bodySmall,
                    color = deskColors.textSecondary
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(items = notes, key = { it.id }) { note ->
                    QuickNoteRow(
                        note = note,
                        onConvertToTask = { onConvertToTask(note) },
                        onCopy = {
                            clipboardManager.setText(AnnotatedString(note.content))
                            onNotifyCopied()
                        },
                        onDelete = { onDeleteNote(note.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickNoteRow(
    note: QuickNote,
    onConvertToTask: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val isConverted = note.convertedToTask

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = if (isConverted) {
            deskColors.trackInactive.copy(alpha = 0.34f)
        } else {
            deskColors.surfaceCardElevated.copy(alpha = 0.68f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isConverted) {
                deskColors.cardBorder.copy(alpha = 0.45f)
            } else {
                deskColors.cardBorder.copy(alpha = 0.85f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = note.content,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        textDecoration = if (isConverted) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (isConverted) {
                        deskColors.textSecondary.copy(alpha = 0.72f)
                    } else {
                        deskColors.textPrimary
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (isConverted) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = deskColors.secondaryAccent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "已转待办",
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.secondaryAccent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            if (!isConverted) {
                Surface(
                    onClick = onConvertToTask,
                    shape = RoundedCornerShape(8.dp),
                    color = deskColors.secondaryAccent.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddTask,
                            contentDescription = "转为待办",
                            tint = deskColors.secondaryAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "转待办",
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.secondaryAccent
                        )
                    }
                }
            }

            IconButton(
                onClick = onCopy,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "复制内容",
                    tint = deskColors.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "删除便签",
                    tint = deskColors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScratchpadTabContent(
    state: DeskCompanionUiState,
    actions: DeskCompanionActions,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val doc = state.scratchpad
    val currentPage = doc.currentPage
    val currentInk by rememberUpdatedState(state.selectedInkColor)
    val currentWidth by rememberUpdatedState(state.selectedStrokeWidth)
    val onAddStrokeState by rememberUpdatedState(actions.onAddStroke)

    val livePoints = remember(currentPage.id) { mutableStateListOf<NormalizedPoint>() }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 工具栏：左侧页码导航 + 加页/删页/撤销，右侧 3 暖色墨水 + 2 笔触粗细，统一 32dp 高度并垂直居中对齐
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.align(Alignment.CenterVertically),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // 翻页
                Row(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(deskColors.trackInactive.copy(alpha = 0.55f))
                        .padding(horizontal = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = doc.currentPageIndex > 0) {
                                actions.onSelectPage(doc.currentPageIndex - 1)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronLeft,
                            contentDescription = "上一页",
                            tint = if (doc.currentPageIndex > 0) deskColors.textPrimary else deskColors.textSecondary.copy(alpha = 0.4f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = "${doc.currentPageIndex + 1}/${doc.pages.size}",
                        style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                        color = deskColors.textPrimary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = doc.currentPageIndex < doc.pages.lastIndex) {
                                actions.onSelectPage(doc.currentPageIndex + 1)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "下一页",
                            tint = if (doc.currentPageIndex < doc.pages.lastIndex) deskColors.textPrimary else deskColors.textSecondary.copy(alpha = 0.4f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                ScratchpadToolButton(
                    label = "加页",
                    icon = Icons.Rounded.Add,
                    enabled = true,
                    onClick = actions.onAddPage
                )
                ScratchpadToolButton(
                    label = "删页",
                    icon = Icons.Rounded.DeleteOutline,
                    enabled = doc.pages.size > 1 || currentPage.strokes.isNotEmpty(),
                    onClick = actions.onDeleteCurrentPage
                )
                ScratchpadToolButton(
                    label = "撤销",
                    icon = Icons.AutoMirrored.Rounded.Undo,
                    enabled = currentPage.strokes.isNotEmpty(),
                    onClick = actions.onUndoStroke
                )
            }

            Row(
                modifier = Modifier.align(Alignment.CenterVertically),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 3 种暖色墨水
                Row(
                    modifier = Modifier.height(32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ScratchpadInkColor.entries.forEach { ink ->
                        val swatchColor = Color(ink.colorHex(deskColors.isNight))
                        val selected = state.selectedInkColor == ink
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) deskColors.primaryAccent else deskColors.cardBorder,
                                    shape = CircleShape
                                )
                                .clickable { actions.onSelectInkColor(ink) }
                        )
                    }
                }

                // 2 档笔触粗细
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ScratchpadStrokeWidth.entries.forEach { width ->
                        val selected = state.selectedStrokeWidth == width
                        Box(
                            modifier = Modifier
                                .height(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) {
                                        deskColors.primaryAccent.copy(alpha = 0.18f)
                                    } else {
                                        deskColors.trackInactive.copy(alpha = 0.5f)
                                    }
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) {
                                        deskColors.primaryAccent.copy(alpha = 0.48f)
                                    } else {
                                        deskColors.cardBorder.copy(alpha = 0.5f)
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { actions.onSelectStrokeWidth(width) }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = width.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) deskColors.primaryAccent else deskColors.textSecondary
                            )
                        }
                    }
                }
            }
        }

        // 画布区域（归一化坐标 [0f..1f]，消费拖拽手势防与页面滚动冲突）
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(deskColors.surfaceCardElevated.copy(alpha = 0.78f))
                .border(1.dp, deskColors.cardBorder, RoundedCornerShape(14.dp))
                .pointerInput(currentPage.id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        livePoints.clear()
                        livePoints.add(
                            NormalizedPoint(
                                x = (down.position.x / w).coerceIn(0f, 1f),
                                y = (down.position.y / h).coerceIn(0f, 1f)
                            )
                        )
                        drag(down.id) { change ->
                            change.consume()
                            livePoints.add(
                                NormalizedPoint(
                                    x = (change.position.x / w).coerceIn(0f, 1f),
                                    y = (change.position.y / h).coerceIn(0f, 1f)
                                )
                            )
                        }
                        if (livePoints.isNotEmpty()) {
                            onAddStrokeState(
                                ScratchpadStroke(
                                    points = livePoints.toList(),
                                    colorId = currentInk.id,
                                    widthId = currentWidth.id
                                )
                            )
                            livePoints.clear()
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // 柔和点阵纸背景
                val dotColor = deskColors.textSecondary.copy(alpha = 0.14f)
                val spacingPx = 22.dp.toPx()
                val dotRadiusPx = 1.dp.toPx()
                var x = spacingPx
                while (x < size.width) {
                    var y = spacingPx
                    while (y < size.height) {
                        drawCircle(color = dotColor, radius = dotRadiusPx, center = Offset(x, y))
                        y += spacingPx
                    }
                    x += spacingPx
                }

                // 绘制已持久化的笔画
                currentPage.strokes.forEach { stroke ->
                    val ink = ScratchpadInkColor.fromId(stroke.colorId)
                    val width = ScratchpadStrokeWidth.fromId(stroke.widthId)
                    drawNormalizedStroke(
                        points = stroke.points,
                        color = Color(ink.colorHex(deskColors.isNight)),
                        strokeWidthPx = width.widthDp.dp.toPx()
                    )
                }

                // 绘制当前正在书写的实时笔画
                if (livePoints.isNotEmpty()) {
                    drawNormalizedStroke(
                        points = livePoints,
                        color = Color(currentInk.colorHex(deskColors.isNight)),
                        strokeWidthPx = currentWidth.widthDp.dp.toPx()
                    )
                }
            }

            if (currentPage.strokes.isEmpty() && livePoints.isEmpty()) {
                Text(
                    text = "随手演算或勾画思路（支持触控与手写笔，自动保存）",
                    style = MaterialTheme.typography.bodySmall,
                    color = deskColors.textSecondary.copy(alpha = 0.55f),
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }
}

@Composable
private fun ScratchpadToolButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Row(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(deskColors.trackInactive.copy(alpha = if (enabled) 0.55f else 0.28f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) deskColors.textPrimary else deskColors.textSecondary.copy(alpha = 0.4f),
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) deskColors.textPrimary else deskColors.textSecondary.copy(alpha = 0.4f)
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNormalizedStroke(
    points: List<NormalizedPoint>,
    color: Color,
    strokeWidthPx: Float
) {
    if (points.isEmpty()) return
    if (points.size == 1) {
        val pt = points.first()
        drawCircle(
            color = color,
            radius = strokeWidthPx / 2f,
            center = Offset(pt.x * size.width, pt.y * size.height)
        )
        return
    }
    val path = Path().apply {
        val first = points.first()
        moveTo(first.x * size.width, first.y * size.height)
        for (i in 1 until points.size) {
            val pt = points[i]
            lineTo(pt.x * size.width, pt.y * size.height)
        }
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = strokeWidthPx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

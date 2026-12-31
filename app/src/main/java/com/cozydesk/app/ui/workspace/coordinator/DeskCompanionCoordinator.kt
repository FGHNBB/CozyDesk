package com.cozydesk.app.ui.workspace.coordinator

import androidx.compose.runtime.Immutable
import com.cozydesk.app.data.repository.ScratchpadStore
import com.cozydesk.app.domain.model.CountdownEvent
import com.cozydesk.app.domain.model.DeskCompanionTab
import com.cozydesk.app.domain.model.DeskCompanionUiState
import com.cozydesk.app.domain.model.QuickNote
import com.cozydesk.app.domain.model.ScratchpadDocument
import com.cozydesk.app.domain.model.ScratchpadInkColor
import com.cozydesk.app.domain.model.ScratchpadStroke
import com.cozydesk.app.domain.model.ScratchpadStrokeWidth
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 专注空间伴随浮层（灵感便签、极简草稿纸）与倒数日管理窄域动作接口。
 */
@Immutable
data class DeskCompanionActions(
    val onTogglePanelExpanded: () -> Unit,
    val onSelectTab: (DeskCompanionTab) -> Unit,
    val onAddQuickNote: (String) -> Unit,
    val onConvertNoteToTask: (QuickNote) -> Unit,
    val onDeleteQuickNote: (Long) -> Unit,
    val onNotifyNoteCopied: () -> Unit,
    val onAddStroke: (ScratchpadStroke) -> Unit,
    val onUndoStroke: () -> Unit,
    val onAddPage: () -> Unit,
    val onDeleteCurrentPage: () -> Unit,
    val onSelectPage: (Int) -> Unit,
    val onSelectInkColor: (ScratchpadInkColor) -> Unit,
    val onSelectStrokeWidth: (ScratchpadStrokeWidth) -> Unit,
    val onOpenCountdownManager: () -> Unit,
    val onDismissCountdownManager: () -> Unit,
    val onAddCountdown: (title: String, targetEpochDay: Long, tag: String?, isFocus: Boolean) -> Unit,
    val onUpdateCountdown: (CountdownEvent) -> Unit,
    val onDeleteCountdown: (Long) -> Unit,
    val onToggleFocusCountdown: (CountdownEvent) -> Unit,
    val onSetShowFocusCountdownPill: (Boolean) -> Unit
) {
    companion object {
        val NoOp: DeskCompanionActions = DeskCompanionActions(
            onTogglePanelExpanded = {},
            onSelectTab = {},
            onAddQuickNote = {},
            onConvertNoteToTask = {},
            onDeleteQuickNote = {},
            onNotifyNoteCopied = {},
            onAddStroke = {},
            onUndoStroke = {},
            onAddPage = {},
            onDeleteCurrentPage = {},
            onSelectPage = {},
            onSelectInkColor = {},
            onSelectStrokeWidth = {},
            onOpenCountdownManager = {},
            onDismissCountdownManager = {},
            onAddCountdown = { _, _, _, _ -> },
            onUpdateCountdown = {},
            onDeleteCountdown = {},
            onToggleFocusCountdown = {},
            onSetShowFocusCountdownPill = {}
        )
    }
}

interface QuickNoteStorePort {
    fun observeAllNotes(): Flow<List<QuickNote>>
    suspend fun addNote(content: String): Long
    suspend fun markConvertedToTask(noteId: Long)
    suspend fun deleteNote(noteId: Long)
}

interface CountdownStorePort {
    fun observeAllEvents(): Flow<List<CountdownEvent>>
    fun observeTodayEpochDay(): Flow<Long>
    fun currentEpochDay(): Long
    suspend fun addEvent(
        title: String,
        targetEpochDay: Long,
        tag: String?,
        isFocus: Boolean
    ): Long
    suspend fun updateEvent(event: CountdownEvent)
    suspend fun setFocusEvent(eventId: Long)
    suspend fun clearFocusEvent()
    suspend fun deleteEvent(eventId: Long)
}

interface ScratchpadStorePort {
    fun load(): ScratchpadDocument
    fun save(document: ScratchpadDocument)
}

interface CompanionTaskPort {
    suspend fun addTask(
        title: String,
        subjectTag: String?,
        estimatedPomodoros: Int
    ): Long
}

interface CompanionPreferencesPort {
    suspend fun setShowFocusCountdownPill(show: Boolean)
}

private data class CompanionUiLocalState(
    val selectedTab: DeskCompanionTab = DeskCompanionTab.QUICK_NOTES,
    val isPanelExpanded: Boolean = true,
    val selectedInkColor: ScratchpadInkColor = ScratchpadInkColor.COCOA_INK,
    val selectedStrokeWidth: ScratchpadStrokeWidth = ScratchpadStrokeWidth.FINE,
    val isCountdownManagerOpen: Boolean = false
)

/**
 * 灵感便签、极简草稿纸与倒数日协调器（纯 Kotlin，可纯 JVM 单测）。
 * 所有操作均独立于番茄钟状态机，绝不中断正在运行的专注计时。
 */
class DeskCompanionCoordinator(
    private val scope: CoroutineScope,
    private val quickNotePort: QuickNoteStorePort,
    private val countdownPort: CountdownStorePort,
    private val scratchpadPort: ScratchpadStorePort,
    private val taskPort: CompanionTaskPort,
    private val preferencesPort: CompanionPreferencesPort,
    private val onNotice: (String) -> Unit,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val localUiState = MutableStateFlow(CompanionUiLocalState())
    private val scratchpadFlow = MutableStateFlow(ScratchpadDocument())

    val state: StateFlow<DeskCompanionUiState> = combine(
        quickNotePort.observeAllNotes(),
        countdownPort.observeAllEvents(),
        countdownPort.observeTodayEpochDay(),
        scratchpadFlow,
        localUiState
    ) { notes, events, todayEpochDay, scratchpad, local ->
        DeskCompanionUiState(
            quickNotes = notes,
            countdownEvents = events,
            todayEpochDay = todayEpochDay,
            scratchpad = scratchpad,
            selectedTab = local.selectedTab,
            isPanelExpanded = local.isPanelExpanded,
            selectedInkColor = local.selectedInkColor,
            selectedStrokeWidth = local.selectedStrokeWidth,
            isCountdownManagerOpen = local.isCountdownManagerOpen
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = DeskCompanionUiState(
            todayEpochDay = countdownPort.currentEpochDay()
        )
    )

    fun start() {
        scope.launch {
            val loaded = withContext(ioDispatcher) {
                runCatching { scratchpadPort.load() }.getOrDefault(ScratchpadDocument())
            }
            scratchpadFlow.value = loaded.sanitized()
        }
    }

    fun createActions(): DeskCompanionActions = DeskCompanionActions(
        onTogglePanelExpanded = ::togglePanelExpanded,
        onSelectTab = ::selectTab,
        onAddQuickNote = ::addQuickNote,
        onConvertNoteToTask = ::convertNoteToTask,
        onDeleteQuickNote = ::deleteQuickNote,
        onNotifyNoteCopied = ::notifyNoteCopied,
        onAddStroke = ::addStroke,
        onUndoStroke = ::undoStroke,
        onAddPage = ::addPage,
        onDeleteCurrentPage = ::deleteCurrentPage,
        onSelectPage = ::selectPage,
        onSelectInkColor = ::selectInkColor,
        onSelectStrokeWidth = ::selectStrokeWidth,
        onOpenCountdownManager = ::openCountdownManager,
        onDismissCountdownManager = ::dismissCountdownManager,
        onAddCountdown = ::addCountdown,
        onUpdateCountdown = ::updateCountdown,
        onDeleteCountdown = ::deleteCountdown,
        onToggleFocusCountdown = ::toggleFocusCountdown,
        onSetShowFocusCountdownPill = ::setShowFocusCountdownPill
    )

    fun togglePanelExpanded() {
        localUiState.update { it.copy(isPanelExpanded = !it.isPanelExpanded) }
    }

    fun selectTab(tab: DeskCompanionTab) {
        localUiState.update { it.copy(selectedTab = tab, isPanelExpanded = true) }
    }

    fun addQuickNote(content: String) {
        val clean = content.trim()
        if (clean.isEmpty()) return
        scope.launch {
            quickNotePort.addNote(clean)
        }
    }

    fun convertNoteToTask(note: QuickNote) {
        if (note.convertedToTask) {
            onNotice("该便签已转为待办")
            return
        }
        val clean = note.content.trim()
        if (clean.isEmpty()) return
        scope.launch {
            val createdId = taskPort.addTask(
                title = clean,
                subjectTag = "灵感",
                estimatedPomodoros = 1
            )
            if (createdId > 0L) {
                quickNotePort.markConvertedToTask(note.id)
                onNotice("已转为待办任务")
            }
        }
    }

    fun deleteQuickNote(noteId: Long) {
        scope.launch {
            quickNotePort.deleteNote(noteId)
        }
    }

    fun notifyNoteCopied() {
        onNotice("已复制便签内容")
    }

    fun addStroke(stroke: ScratchpadStroke) {
        updateAndPersistScratchpad { doc -> ScratchpadStore.addStroke(doc, stroke) }
    }

    fun undoStroke() {
        updateAndPersistScratchpad { doc -> ScratchpadStore.undoLastStroke(doc) }
    }

    fun addPage() {
        updateAndPersistScratchpad { doc -> ScratchpadStore.addPage(doc) }
    }

    fun deleteCurrentPage() {
        updateAndPersistScratchpad { doc -> ScratchpadStore.deleteCurrentPage(doc) }
    }

    fun selectPage(index: Int) {
        updateAndPersistScratchpad { doc -> ScratchpadStore.selectPage(doc, index) }
    }

    fun selectInkColor(color: ScratchpadInkColor) {
        localUiState.update { it.copy(selectedInkColor = color) }
    }

    fun selectStrokeWidth(width: ScratchpadStrokeWidth) {
        localUiState.update { it.copy(selectedStrokeWidth = width) }
    }

    fun openCountdownManager() {
        localUiState.update { it.copy(isCountdownManagerOpen = true) }
    }

    fun dismissCountdownManager() {
        localUiState.update { it.copy(isCountdownManagerOpen = false) }
    }

    fun addCountdown(
        title: String,
        targetEpochDay: Long,
        tag: String?,
        isFocus: Boolean
    ) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        scope.launch {
            countdownPort.addEvent(
                title = clean,
                targetEpochDay = targetEpochDay,
                tag = tag,
                isFocus = isFocus
            )
            onNotice("已添加倒数日：$clean")
        }
    }

    fun updateCountdown(event: CountdownEvent) {
        val clean = event.title.trim()
        if (clean.isEmpty()) return
        scope.launch {
            countdownPort.updateEvent(event.copy(title = clean))
            onNotice("已更新倒数日：$clean")
        }
    }

    fun deleteCountdown(eventId: Long) {
        scope.launch {
            countdownPort.deleteEvent(eventId)
            onNotice("已删除倒数日")
        }
    }

    fun toggleFocusCountdown(event: CountdownEvent) {
        scope.launch {
            if (event.isFocus) {
                countdownPort.clearFocusEvent()
            } else {
                countdownPort.setFocusEvent(event.id)
                onNotice("已设为焦点倒数日：${event.title}")
            }
        }
    }

    fun setShowFocusCountdownPill(show: Boolean) {
        scope.launch {
            preferencesPort.setShowFocusCountdownPill(show)
        }
    }

    private fun updateAndPersistScratchpad(
        transform: (ScratchpadDocument) -> ScratchpadDocument
    ) {
        var updated: ScratchpadDocument? = null
        scratchpadFlow.update { current ->
            val next = transform(current).sanitized()
            updated = next
            next
        }
        val toSave = updated ?: return
        scope.launch {
            withContext(ioDispatcher) {
                runCatching { scratchpadPort.save(toSave) }
            }
        }
    }
}

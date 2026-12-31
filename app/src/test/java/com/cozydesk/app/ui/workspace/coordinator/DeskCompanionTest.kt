package com.cozydesk.app.ui.workspace.coordinator

import com.cozydesk.app.data.repository.LocalCalendarClock
import com.cozydesk.app.data.repository.ScratchpadStore
import com.cozydesk.app.domain.model.CountdownCalculator
import com.cozydesk.app.domain.model.CountdownEvent
import com.cozydesk.app.domain.model.NormalizedPoint
import com.cozydesk.app.domain.model.QuickNote
import com.cozydesk.app.domain.model.ScratchpadDocument
import com.cozydesk.app.domain.model.ScratchpadInkColor
import com.cozydesk.app.domain.model.ScratchpadStroke
import com.cozydesk.app.domain.model.ScratchpadStrokeWidth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.ZoneOffset

class DeskCompanionTest {

    private class FakeQuickNoteStore : QuickNoteStorePort {
        private var nextId = 1L
        val notes = MutableStateFlow<List<QuickNote>>(emptyList())

        override fun observeAllNotes(): Flow<List<QuickNote>> = notes

        override suspend fun addNote(content: String): Long {
            val clean = content.trim()
            if (clean.isEmpty()) return -1L
            val id = nextId++
            val item = QuickNote(
                id = id,
                content = clean,
                convertedToTask = false,
                createdAt = id * 1000L,
                updatedAt = id * 1000L
            )
            notes.value = listOf(item) + notes.value
            return id
        }

        override suspend fun markConvertedToTask(noteId: Long) {
            notes.value = notes.value.map {
                if (it.id == noteId) it.copy(convertedToTask = true, updatedAt = it.updatedAt + 1L) else it
            }
        }

        override suspend fun deleteNote(noteId: Long) {
            notes.value = notes.value.filterNot { it.id == noteId }
        }
    }

    private class FakeCountdownStore(
        initialTodayEpochDay: Long = 20_600L
    ) : CountdownStorePort {
        private var nextId = 1L
        val events = MutableStateFlow<List<CountdownEvent>>(emptyList())
        val todayFlow = MutableStateFlow(initialTodayEpochDay)

        override fun observeAllEvents(): Flow<List<CountdownEvent>> = events
        override fun observeTodayEpochDay(): Flow<Long> = todayFlow
        override fun currentEpochDay(): Long = todayFlow.value

        override suspend fun addEvent(
            title: String,
            targetEpochDay: Long,
            tag: String?,
            isFocus: Boolean
        ): Long {
            val id = nextId++
            val base = if (isFocus) events.value.map { it.copy(isFocus = false) } else events.value
            val created = CountdownEvent(
                id = id,
                title = title.trim(),
                targetEpochDay = targetEpochDay,
                tag = tag?.trim()?.takeIf { it.isNotEmpty() },
                isFocus = isFocus,
                createdAt = id * 1000L,
                updatedAt = id * 1000L
            )
            events.value = (base + created).sortedBy { it.targetEpochDay }
            return id
        }

        override suspend fun updateEvent(event: CountdownEvent) {
            val base = if (event.isFocus) {
                events.value.map { it.copy(isFocus = false) }
            } else {
                events.value
            }
            events.value = base
                .map { if (it.id == event.id) event else it }
                .sortedBy { it.targetEpochDay }
        }

        override suspend fun setFocusEvent(eventId: Long) {
            events.value = events.value.map { it.copy(isFocus = it.id == eventId) }
        }

        override suspend fun clearFocusEvent() {
            events.value = events.value.map { it.copy(isFocus = false) }
        }

        override suspend fun deleteEvent(eventId: Long) {
            events.value = events.value.filterNot { it.id == eventId }
        }
    }

    private class FakeTaskPort : CompanionTaskPort {
        val createdTasks = mutableListOf<Triple<String, String?, Int>>()
        private var nextId = 100L

        override suspend fun addTask(
            title: String,
            subjectTag: String?,
            estimatedPomodoros: Int
        ): Long {
            createdTasks += Triple(title, subjectTag, estimatedPomodoros)
            return nextId++
        }
    }

    @Test
    fun quickNotes_crudAndConvertToTaskKeepsNoteWithDimmedBadgeState() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val noteStore = FakeQuickNoteStore()
        val countdownStore = FakeCountdownStore()
        val taskPort = FakeTaskPort()
        val notices = mutableListOf<String>()
        val tempDir = Files.createTempDirectory("cozydesk-notes-test").toFile()

        try {
            val store = ScratchpadStore(tempDir)
            val coordinator = DeskCompanionCoordinator(
                scope = scope,
                quickNotePort = noteStore,
                countdownPort = countdownStore,
                scratchpadPort = object : ScratchpadStorePort {
                    override fun load(): ScratchpadDocument = store.load()
                    override fun save(document: ScratchpadDocument) = store.save(document)
                },
                taskPort = taskPort,
                preferencesPort = object : CompanionPreferencesPort {
                    override suspend fun setShowFocusCountdownPill(show: Boolean) = Unit
                },
                onNotice = { notices += it },
                ioDispatcher = Dispatchers.Unconfined
            )
            coordinator.start()

            // 添加便签（空白自动忽略）
            coordinator.addQuickNote("   ")
            assertEquals(0, coordinator.state.value.quickNotes.size)

            coordinator.addQuickNote("查一下傅里叶变换边界条件")
            coordinator.addQuickNote("买新的手写笔笔尖")
            assertEquals(2, coordinator.state.value.quickNotes.size)

            val firstNote = coordinator.state.value.quickNotes.first { it.content.contains("傅里叶") }
            assertFalse(firstNote.convertedToTask)

            // 转为待办：创建真实任务且保留原便签并标记 convertedToTask = true
            coordinator.convertNoteToTask(firstNote)
            assertEquals(1, taskPort.createdTasks.size)
            assertEquals("查一下傅里叶变换边界条件", taskPort.createdTasks.single().first)

            val updatedNote = coordinator.state.value.quickNotes.first { it.id == firstNote.id }
            assertTrue("Converted note must remain in list with convertedToTask=true", updatedNote.convertedToTask)
            assertEquals(2, coordinator.state.value.quickNotes.size)

            // 重复转待办不会重复创建任务
            coordinator.convertNoteToTask(updatedNote)
            assertEquals(1, taskPort.createdTasks.size)

            // 删除便签
            coordinator.deleteQuickNote(updatedNote.id)
            assertEquals(1, coordinator.state.value.quickNotes.size)
        } finally {
            scope.cancel()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun scratchpadStore_multiPageAddDeleteUndoAndNormalizedCoordinatesRoundTrip() {
        val tempDir = Files.createTempDirectory("cozydesk-scratchpad-test").toFile()
        try {
            val store = ScratchpadStore(tempDir)
            assertEquals(
                File(File(tempDir, "scratchpad"), "pages.json").absolutePath,
                store.storageFile.absolutePath
            )

            // 默认 1 页
            var doc = store.load()
            assertEquals(1, doc.pages.size)
            assertEquals(0, doc.currentPageIndex)

            // 坐标越界与 NaN 自动归一化清洗到 [0f..1f]
            val stroke1 = ScratchpadStroke(
                points = listOf(
                    NormalizedPoint(-0.2f, 0.25f),
                    NormalizedPoint(0.5f, 1.4f),
                    NormalizedPoint(Float.NaN, 0.5f)
                ),
                colorId = ScratchpadInkColor.CARAMEL_AMBER.id,
                widthId = ScratchpadStrokeWidth.MEDIUM.id
            )
            doc = ScratchpadStore.addStroke(doc, stroke1)
            assertEquals(1, doc.currentPage.strokes.size)
            assertEquals(
                listOf(NormalizedPoint(0f, 0.25f), NormalizedPoint(0.5f, 1f)),
                doc.currentPage.strokes.single().points
            )

            // 再画一笔并撤销
            val stroke2 = ScratchpadStroke(
                points = listOf(NormalizedPoint(0.1f, 0.1f), NormalizedPoint(0.9f, 0.9f)),
                colorId = ScratchpadInkColor.SAGE_GREEN.id,
                widthId = ScratchpadStrokeWidth.FINE.id
            )
            doc = ScratchpadStore.addStroke(doc, stroke2)
            assertEquals(2, doc.currentPage.strokes.size)
            doc = ScratchpadStore.undoLastStroke(doc)
            assertEquals(1, doc.currentPage.strokes.size)

            // 加页并落盘持久化
            doc = ScratchpadStore.addPage(doc, newPageId = "page-2")
            assertEquals(2, doc.pages.size)
            assertEquals(1, doc.currentPageIndex)
            doc = ScratchpadStore.addStroke(doc, stroke2)
            store.save(doc)

            // 重新读取验证完整还原
            val reloaded = store.load()
            assertEquals(2, reloaded.pages.size)
            assertEquals(1, reloaded.currentPageIndex)
            assertEquals(1, reloaded.pages[0].strokes.size)
            assertEquals(1, reloaded.pages[1].strokes.size)
            assertEquals(ScratchpadInkColor.CARAMEL_AMBER.id, reloaded.pages[0].strokes.single().colorId)
            assertEquals(ScratchpadInkColor.SAGE_GREEN.id, reloaded.pages[1].strokes.single().colorId)

            // 删除第 2 页回到第 1 页；再删仅剩的 1 页时清空笔画但保持 1 页
            var afterDelete = ScratchpadStore.deleteCurrentPage(reloaded)
            assertEquals(1, afterDelete.pages.size)
            assertEquals(0, afterDelete.currentPageIndex)
            assertEquals(1, afterDelete.currentPage.strokes.size)

            afterDelete = ScratchpadStore.deleteCurrentPage(afterDelete)
            assertEquals(1, afterDelete.pages.size)
            assertEquals(0, afterDelete.currentPage.strokes.size)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun countdown_singleFocusInvariantAndExpiryFallbackRulesAndMidnightRollover() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val today = 20_600L
        val countdownStore = FakeCountdownStore(initialTodayEpochDay = today)
        val tempDir = Files.createTempDirectory("cozydesk-countdown-test").toFile()

        try {
            val store = ScratchpadStore(tempDir)
            val coordinator = DeskCompanionCoordinator(
                scope = scope,
                quickNotePort = FakeQuickNoteStore(),
                countdownPort = countdownStore,
                scratchpadPort = object : ScratchpadStorePort {
                    override fun load(): ScratchpadDocument = store.load()
                    override fun save(document: ScratchpadDocument) = store.save(document)
                },
                taskPort = FakeTaskPort(),
                preferencesPort = object : CompanionPreferencesPort {
                    override suspend fun setShowFocusCountdownPill(show: Boolean) = Unit
                },
                onNotice = {},
                ioDispatcher = Dispatchers.Unconfined
            )

            // 单焦点不变式：新增第二个 focus 自动清除第一个 focus
            coordinator.addCountdown("英语六级", today + 10L, "考试", isFocus = true)
            coordinator.addCountdown("考研初试", today + 30L, "考试", isFocus = true)
            val eventsAfterAdd = coordinator.state.value.countdownEvents
            assertEquals(1, eventsAfterAdd.count { it.isFocus })
            assertEquals("考研初试", eventsAfterAdd.first { it.isFocus }.title)

            // 未来焦点 -> 还有 30 天
            val pillFuture = coordinator.state.value.focusCountdownPill
            assertNotNull(pillFuture)
            assertEquals("考研初试", pillFuture!!.event.title)
            assertEquals("还有 30 天", pillFuture.displayText)
            assertFalse(pillFuture.isFallbackFromExpiredFocus)
            assertFalse(pillFuture.isAllExpired)

            // 切回英语六级为焦点并模拟跨零点到当天 -> 就是今天
            val cet6 = eventsAfterAdd.first { it.title == "英语六级" }
            coordinator.toggleFocusCountdown(cet6)
            assertEquals(1, coordinator.state.value.countdownEvents.count { it.isFocus })
            assertEquals("英语六级", coordinator.state.value.countdownEvents.first { it.isFocus }.title)

            countdownStore.todayFlow.value = today + 10L
            val pillToday = coordinator.state.value.focusCountdownPill!!
            assertEquals("英语六级", pillToday.event.title)
            assertEquals("就是今天", pillToday.displayText)

            // 再跨一天：焦点「英语六级」已过期 -> 自动回退到最近的未过期事件「考研初试」
            countdownStore.todayFlow.value = today + 11L
            val pillFallback = coordinator.state.value.focusCountdownPill!!
            assertEquals("考研初试", pillFallback.event.title)
            assertEquals("还有 19 天", pillFallback.displayText)
            assertTrue(pillFallback.isFallbackFromExpiredFocus)
            assertFalse(pillFallback.isAllExpired)

            // 全部事件均过期 -> 显示「已过去 N 天 · 点击管理」
            countdownStore.todayFlow.value = today + 35L
            val pillAllExpired = coordinator.state.value.focusCountdownPill!!
            assertTrue(pillAllExpired.isAllExpired)
            assertTrue(pillAllExpired.displayText.startsWith("已过去 "))
            assertTrue(pillAllExpired.displayText.endsWith(" 天 · 点击管理"))

            // LocalCalendarClock 跨零点自动发射新 epochDay
            val zone = ZoneOffset.UTC
            val day1 = LocalDate.of(2026, 6, 1)
            val day2 = day1.plusDays(1)
            var currentMs = day1.atTime(23, 59, 59).toInstant(zone).toEpochMilli()
            val clock = LocalCalendarClock(
                clockMillisProvider = { currentMs },
                zoneIdProvider = { zone },
                delayFn = { currentMs = day2.atStartOfDay(zone).toInstant().toEpochMilli() }
            )
            val emittedDays = clock.observeEpochDay().take(2).toList()
            assertEquals(listOf(day1.toEpochDay(), day2.toEpochDay()), emittedDays)
        } finally {
            scope.cancel()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun countdownCalculator_emptyAndDashboardTop3Ordering() {
        assertNull(CountdownCalculator.resolveFocusPill(emptyList(), 20_600L))

        val today = 20_600L
        val events = listOf(
            CountdownEvent(id = 1, title = "已过期旧节点", targetEpochDay = today - 5L),
            CountdownEvent(id = 2, title = "远期节点", targetEpochDay = today + 50L),
            CountdownEvent(id = 3, title = "最近节点", targetEpochDay = today + 2L),
            CountdownEvent(id = 4, title = "中期节点", targetEpochDay = today + 15L),
            CountdownEvent(id = 5, title = "超远期节点", targetEpochDay = today + 120L)
        )
        val top3 = CountdownCalculator.resolveDashboardTopEvents(events, today, limit = 3)
        assertEquals(listOf("最近节点", "中期节点", "远期节点"), top3.map { it.title })
    }
}

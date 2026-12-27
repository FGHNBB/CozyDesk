package com.cozydesk.app.core.di

import android.content.Context
import com.cozydesk.app.core.timer.PomodoroAlertHelper
import com.cozydesk.app.core.timer.PomodoroTimerEngine
import com.cozydesk.app.data.local.CozyDeskDatabase
import com.cozydesk.app.data.repository.FocusSessionRepository
import com.cozydesk.app.data.repository.InMemoryWorkspaceRepository
import com.cozydesk.app.data.repository.TaskRepository
import com.cozydesk.app.data.repository.UserPreferencesRepository
import com.cozydesk.app.data.repository.WorkspaceRepository

/**
 * 轻量级应用依赖容器（手动依赖注入，零额外编译器开销）。
 * 为 ViewModel 与 PomodoroForegroundService 提供统一的 Repository 与计时引擎单例。
 */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    val database: CozyDeskDatabase by lazy {
        CozyDeskDatabase.create(appContext)
    }

    val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }

    val taskRepository: TaskRepository by lazy {
        TaskRepository(database.taskDao())
    }

    val focusSessionRepository: FocusSessionRepository by lazy {
        FocusSessionRepository(database.focusSessionDao())
    }

    val workspacePreviewRepository: WorkspaceRepository by lazy {
        InMemoryWorkspaceRepository()
    }

    val pomodoroAlertHelper: PomodoroAlertHelper by lazy {
        PomodoroAlertHelper(appContext)
    }

    val pomodoroEngine: PomodoroTimerEngine by lazy {
        PomodoroTimerEngine(
            appContext = appContext,
            preferencesRepository = userPreferencesRepository,
            taskRepository = taskRepository,
            focusSessionRepository = focusSessionRepository,
            alertHelper = pomodoroAlertHelper
        )
    }
}

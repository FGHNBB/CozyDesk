package com.cozydesk.app

import android.app.Application
import com.cozydesk.app.core.di.AppContainer

/**
 * CozyDesk Application 入口，持有全局轻量依赖容器 AppContainer。
 */
class CozyDeskApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

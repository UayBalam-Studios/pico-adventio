package com.uaybalam.adventio.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.uaybalam.adventio.log.CyLog

class AdventioApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CyLog.evt("app_started")
        container = AppContainer(this)
        container.debugHooks.install(this)
        launch(::mainApp)
    }
}

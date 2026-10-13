package com.uaybalam.adventio.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CyLog.evt("app_started")
        launch(::mainApp)
    }
}

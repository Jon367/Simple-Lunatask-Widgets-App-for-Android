package com.jchoate.lunawidgets

import android.app.Application
import com.jchoate.lunawidgets.work.RefreshWorker

class LunaWidgetsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RefreshWorker.schedule(this)
    }
}

package com.apexdl.app

import android.app.Application
import com.apexdl.app.data.Downloads
import com.apexdl.app.engine.Engine
import com.apexdl.app.engine.UpdateWorker

class ApexApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Downloads.init(this)   // load history
        Engine.init(this)      // start python / yt-dlp / ffmpeg in the background
        UpdateWorker.schedule(this) // daily silent yt-dlp update
    }
}

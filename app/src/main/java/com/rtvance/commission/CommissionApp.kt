package com.rtvance.commission

import android.app.Application

class CommissionApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Background (the system camera is on top) or low memory while visible: free what can be reloaded.
        if (level >= TRIM_MEMORY_UI_HIDDEN || level >= TRIM_MEMORY_RUNNING_LOW) container.trimImageMemory()
    }
}

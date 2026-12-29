package com.unbolt.dev

import android.app.Application

/** Process entry point: installs the crash handler before any UI exists. */
class UnboltDevApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashHandler.install(this)
    }
}

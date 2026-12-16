package com.masud.musicplayer

import android.app.Application
import android.os.Process

/** Installs an app-level uncaught-exception logger before any Activity starts. */
class CrashReportApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        installCrashHandler()
    }

    private fun installCrashHandler() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                CrashLog.write(this, thread, error)
            } catch (_: Throwable) {
                // Never let a logging failure prevent Android's normal crash handling.
            }

            if (previousHandler != null) {
                previousHandler.uncaughtException(thread, error)
            } else {
                Process.killProcess(Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }
}

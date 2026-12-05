package com.soundos.dave

import android.app.Application
import java.io.File

class DaveApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val crashFile = File(filesDir, CRASH_LOG_FILE)
                crashFile.writeText("Thread: ${thread.name}\n${throwable.stackTraceToString()}")
            }
            prevHandler?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        const val CRASH_LOG_FILE = "last_crash.txt"
    }
}

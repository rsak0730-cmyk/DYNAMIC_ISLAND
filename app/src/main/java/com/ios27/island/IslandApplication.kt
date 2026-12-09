package com.ios27.island

import android.app.Application
import android.content.Context
import android.os.Process
import java.io.File
import java.time.Instant
import kotlin.system.exitProcess

/** Keeps a small, user-shareable local record of crashes without requiring adb or root. */
class IslandApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        installCrashRecorder()
    }

    private fun installCrashRecorder() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            recordFailure(this, "uncaught:${thread.name}", error)
            if (previous != null) previous.uncaughtException(thread, error)
            else {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }

    companion object {
        private const val REPORT_FILE = "last_app_failure.txt"
        private const val MAX_REPORT_CHARS = 48_000
        private val writeLock = Any()

        fun recordFailure(context: Context, source: String, error: Throwable) {
            synchronized(writeLock) {
                runCatching {
                    val stack = buildString {
                        appendLine("Dynamic Island diagnostic")
                        appendLine("Time: ${Instant.now()}")
                        appendLine("Source: $source")
                        appendLine("Android API: ${android.os.Build.VERSION.SDK_INT}")
                        appendLine("Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                        appendLine()
                        appendLine(error.stackTraceToString())
                    }.takeLast(MAX_REPORT_CHARS)
                    File(context.applicationContext.filesDir, REPORT_FILE).writeText(stack)
                }
            }
        }

        fun readLatestFailure(context: Context): String? = runCatching {
            File(context.applicationContext.filesDir, REPORT_FILE)
                .takeIf { it.isFile && it.length() > 0L }
                ?.readText()
        }.getOrNull()

        fun clearLatestFailure(context: Context) {
            runCatching { File(context.applicationContext.filesDir, REPORT_FILE).delete() }
        }
    }
}

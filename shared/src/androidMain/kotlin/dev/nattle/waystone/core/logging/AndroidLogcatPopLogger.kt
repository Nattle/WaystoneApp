package dev.nattle.waystone.core.logging

import android.util.Log
import com.orhanobut.logger.LogAdapter
import com.orhanobut.logger.Logger
import dev.nattle.packsanity.core.logging.PopLogger

actual fun createPlatformLogger(): PopLogger = AndroidLogcatPopLogger()

private class AndroidLogcatPopLogger : PopLogger {
    override fun debug(message: String) {
        Log.d(TAG, message)
    }

    override fun info(message: String) {
        if (message.startsWith(UI_STATE_PREFIX)) {
            UiLogcatAdapter.ensureConfigured()
            Logger.log(Logger.INFO, "WaystoneUi", message, null)
        } else {
            Log.i(TAG, message)
        }
    }

    override fun warn(message: String, throwable: Throwable?) {
        Log.w(TAG, message, throwable)
    }

    override fun error(message: String, throwable: Throwable?) {
        Log.e(TAG, message, throwable)
    }

    private companion object {
        const val TAG = "Waystone"
    }
}

/** One JSON record per line, without pretty-log borders or remote reporting. */
private object UiLogcatAdapter : LogAdapter {
    init {
        Logger.addLogAdapter(this)
    }

    fun ensureConfigured() = Unit

    override fun isLoggable(priority: Int, tag: String?): Boolean = tag == "WaystoneUi"

    override fun log(priority: Int, tag: String?, message: String) {
        Log.println(priority, "WaystoneUi", message)
    }
}

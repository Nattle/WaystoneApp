package dev.nattle.waystone

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.orhanobut.logger.AndroidLogAdapter

internal fun openTrackerPasswordPreferences(
    context: Context,
    open: (Context) -> SharedPreferences = ::createEncryptedPreferences,
): SharedPreferences? {
    return try {
        open(context).also {
            // Opening the keysets and decrypting an individual entry can fail independently.
            it.getString(SavedTrackerSessionKeys.KEY_PASSWORD, null)
        }
    } catch (failure: Exception) {
        // Keep the encrypted file and key intact so a later launch can retry.
        AndroidLogAdapter()
            .log(
                Log.WARN,
                SavedTrackerSessionKeys.LOG_TAG,
                "Saved passwords are unavailable for this launch.\n${Log.getStackTraceString(failure)}",
            )
        null
    }
}

@Suppress("DEPRECATION")
private fun createEncryptedPreferences(context: Context): SharedPreferences {
    val masterKey = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
    return EncryptedSharedPreferences.create(
        context,
        "tracker-password",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
}

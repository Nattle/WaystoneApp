package dev.nattle.waystone

import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity

class MainActivity : ComponentActivity() {
    private lateinit var coordinator: WaystoneAppCoordinator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        coordinator = WaystoneAppCoordinator(this)
        coordinator.onCreate()
    }

    override fun onStart() {
        super.onStart()
        coordinator.onStart()
    }

    override fun onStop() {
        coordinator.onStop()
        super.onStop()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Log.i(TAG, "Configuration changed in place: orientation=${newConfig.orientation}")
    }

    override fun onDestroy() {
        coordinator.onDestroy()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "Waystone"
    }
}

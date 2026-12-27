package dev.nattle.smoke

import android.net.LocalServerSocket
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import java.io.ByteArrayOutputStream
import org.json.JSONObject
import org.junit.Test

/** Instrument an empty host so the signed tracker can be stopped and replaced independently. */
class SmokeDriver {
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val editText = "android.widget.EditText"

    @Test
    fun drive() {
        val name = requireNotNull(InstrumentationRegistry.getArguments().getString("socket"))
        Configurator.getInstance().waitForIdleTimeout = 250
        val server = LocalServerSocket(name)
        try {
            server.accept().use { client ->
                val input = client.inputStream.bufferedReader()
                val output = client.outputStream.bufferedWriter()
                output.write("ready\n")
                output.flush()
                while (true) {
                    val request = JSONObject(input.readLine() ?: break)
                    val response = JSONObject()
                    try {
                        response.put("result", perform(request))
                    } catch (e: Exception) {
                        response.put("error", e.stackTraceToString())
                    }
                    output.write(response.toString())
                    output.newLine()
                    output.flush()
                }
            }
        } finally {
            server.close()
        }
    }

    private fun target(request: JSONObject): UiObject2? {
        if (request.optBoolean("editable")) {
            return device.findObject(By.clazz(editText).enabled(true))
        }
        val label = request.getString("label")
        val prefix = request.optBoolean("prefix")
        // Prefer accessible navigation buttons over same-named pack text.
        val description = if (prefix) By.descStartsWith(label) else By.desc(label)
        val text = if (prefix) By.textStartsWith(label) else By.text(label)
        for (selector in listOf(description, text)) {
            device
                .findObjects(selector.enabled(true))
                .firstOrNull {
                    it.className != editText && !it.visibleBounds.isEmpty
                }
                ?.let {
                    return it
                }
        }
        return null
    }

    private fun perform(request: JSONObject): Any {
        return when (request.getString("action")) {
            "tree" ->
                ByteArrayOutputStream().use {
                    device.dumpWindowHierarchy(it)
                    it.toString("UTF-8")
                }
            "click" -> {
                val node =
                    try {
                        target(request)
                    } catch (_: StaleObjectException) {
                        null
                    }
                if (node == null) return false
                node.click()
                true
            }
            "replace" -> {
                val selector = By.clazz(editText).focused(true).enabled(true)
                if (request.has("label"))
                    selector.hasDescendant(By.text(request.getString("label")))
                val field = device.findObject(selector) ?: return false
                val value = request.getString("value")
                if (field.text != value) field.text = value
                device.findObject(selector)?.text == value
            }
            else -> error("Unknown smoke action")
        }
    }
}

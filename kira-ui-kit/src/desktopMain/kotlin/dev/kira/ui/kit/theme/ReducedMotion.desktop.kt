package dev.kira.ui.kit.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

@Volatile
private var cachedMacReducesMotion: Boolean? = null

private val isMacOs: Boolean =
    System.getProperty("os.name").orEmpty().startsWith("Mac", ignoreCase = true)

/** macOS keeps "Reduce motion" in the universal-access defaults; read off the UI thread and cache. */
private fun readMacReducesMotionBlocking(): Boolean {
    if (!isMacOs) return false
    return try {
        val process = ProcessBuilder("defaults", "read", "com.apple.universalaccess", "reduceMotion")
            .redirectErrorStream(true)
            .start()
        try {
            if (!process.waitFor(2, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                return false
            }
            process.inputStream.bufferedReader().use { it.readText().trim() == "1" }
        } finally {
            process.destroy()
        }
    } catch (_: Throwable) {
        false
    }
}

@Composable
actual fun systemReducesMotion(): Boolean {
    if (!isMacOs) return false
    var reduced by remember { mutableStateOf(cachedMacReducesMotion ?: false) }
    LaunchedEffect(Unit) {
        val existing = cachedMacReducesMotion
        if (existing != null) {
            reduced = existing
        } else {
            val value = try {
                withContext(Dispatchers.IO) { readMacReducesMotionBlocking() }
            } catch (e: CancellationException) {
                throw e
            }
            cachedMacReducesMotion = value
            reduced = value
        }
    }
    return reduced
}

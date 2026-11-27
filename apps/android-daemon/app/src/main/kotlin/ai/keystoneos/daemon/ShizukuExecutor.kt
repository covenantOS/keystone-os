package ai.keystoneos.daemon

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Runs privileged Android shell commands (uid=2000) via Shizuku without root.
 * Used for high-speed input injection, Ghost Display activity launches,
 * and cross-display screenshots when Shizuku is authorized.
 */
object ShizukuExecutor {

    fun isAvailable(): Boolean {
        return try {
            Shizuku.pingBinder() &&
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
    }

    fun requestPermission(requestCode: Int = 4201) {
        try {
            if (Shizuku.pingBinder() &&
                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED
            ) {
                Shizuku.requestPermission(requestCode)
            }
        } catch (_: Throwable) {
            // Shizuku service not running
        }
    }

    fun exec(vararg command: String): String {
        if (!isAvailable()) {
            throw IllegalStateException("Shizuku is not authorized or not running.")
        }
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java
        )
        method.isAccessible = true
        val process = method.invoke(null, command, null, null) as Process
        val out = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
        val err = BufferedReader(InputStreamReader(process.errorStream)).use { it.readText() }
        val exitCode = process.waitFor()
        if (exitCode != 0 && err.isNotBlank()) {
            throw RuntimeException("Shizuku command failed ($exitCode): $err")
        }
        return out
    }
}

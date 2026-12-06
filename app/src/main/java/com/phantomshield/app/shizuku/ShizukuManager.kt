package com.phantomshield.app.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.phantomshield.app.utils.LogManager
import rikka.shizuku.Shizuku

/**
 * Thin wrapper around Shizuku (https://shizuku.rikka.app).
 *
 * Shizuku runs a helper process with ADB privileges. That is enough for the two things this app
 * cannot do on its own: granting WRITE_SECURE_SETTINGS, and toggling the accessibility service
 * without sending the user through Settings. It cannot filter input events - that still requires
 * the overlay - but it removes every manual step around it.
 */
object ShizukuManager {

    private const val TAG = "Shizuku"
    private const val REQUEST_CODE = 4001
    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

    data class ShellResult(val exitCode: Int, val stdout: String, val stderr: String) {
        val ok: Boolean get() = exitCode == 0
        fun summary(): String = when {
            ok && stdout.isNotBlank() -> stdout.trim()
            ok -> "OK"
            stderr.isNotBlank() -> stderr.trim()
            else -> "exit $exitCode"
        }
    }

    fun isInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    fun isReady(): Boolean = try {
        Shizuku.pingBinder()
    } catch (t: Throwable) {
        false
    }

    fun version(): Int = try {
        if (isReady()) Shizuku.getVersion() else 0
    } catch (t: Throwable) {
        0
    }

    fun hasPermission(): Boolean = try {
        isReady() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (t: Throwable) {
        false
    }

    fun requestPermission(onResult: (Boolean) -> Unit) {
        if (!isReady()) {
            onResult(false)
            return
        }
        val l = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE) {
                Shizuku.removeRequestPermissionResultListener(pendingListener)
                pendingListener = EMPTY_LISTENER
                onResult(grantResult == PackageManager.PERMISSION_GRANTED)
            }
        }
        pendingListener = l
        Shizuku.addRequestPermissionResultListener(l)
        Shizuku.requestPermission(REQUEST_CODE)
    }

    private val EMPTY_LISTENER =
        Shizuku.OnRequestPermissionResultListener { _, _ -> }

    private var pendingListener: Shizuku.OnRequestPermissionResultListener = EMPTY_LISTENER

    fun shell(vararg commands: String): ShellResult {
        if (!hasPermission()) {
            return ShellResult(-1, "", "Shizuku permission not granted")
        }
        return try {
            val process = Shizuku.newProcess(arrayOf("sh", "-c", commands.joinToString(" && ")), null, null)
            val stdout = process.inputStream.bufferedReader().use { it.readText() }
            val stderr = process.errorStream.bufferedReader().use { it.readText() }
            val code = process.waitFor()
            LogManager.i(TAG, "sh ${commands.joinToString(" && ")} -> $code")
            ShellResult(code, stdout, stderr)
        } catch (t: Throwable) {
            LogManager.e(TAG, "shell failed", t)
            ShellResult(-1, "", t.message ?: t.toString())
        }
    }

    fun grantWriteSecureSettings(context: Context): ShellResult =
        shell("pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS")

    fun enableAccessibilityService(context: Context, serviceClass: Class<*>): ShellResult {
        val component = ComponentName(context, serviceClass).flattenToString()
        val current = shell("settings get secure enabled_accessibility_services").summary()
        val merged = if (current.isBlank() || current == "null") component else "$current:$component"
        return shell(
            "settings put secure enabled_accessibility_services $merged",
            "settings put secure accessibility_enabled 1"
        )
    }

    fun disableAccessibilityService(context: Context, serviceClass: Class<*>): ShellResult {
        val component = ComponentName(context, serviceClass).flattenToString()
        return shell(
            "settings put secure enabled_accessibility_services " +
                "\$(settings get secure enabled_accessibility_services | tr ':' '\\n' | grep -v '$component' | paste -sd: -)"
        )
    }

    /** Touchscreen devices reported by the input service, useful to identify the digitiser. */
    fun touchDevices(): List<String> {
        val dump = shell("dumpsys input").stdout
        if (dump.isBlank()) return emptyList()
        return dump.lines()
            .filter { it.contains("Touch") || it.contains("touch") }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(12)
    }

    fun canGrantSecureSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        return context.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") ==
            PackageManager.PERMISSION_GRANTED
    }
}

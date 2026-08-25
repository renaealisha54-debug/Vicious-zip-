package com.rae.viciouszip.termux

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/**
 * Sends a genuine RUN_COMMAND intent to the Termux app (package com.termux).
 * Requirements for this to actually work on-device:
 *   1. Termux app installed.
 *   2. ~/.termux/termux.properties contains: allow-external-apps = true
 *      (then `termux-reload-settings` or restart Termux)
 *   3. The com.termux.permission.RUN_COMMAND runtime permission granted to
 *      THIS app (declaring it in the manifest alone is not enough - Android
 *      treats it as a dangerous runtime permission and Termux's service
 *      rejects the call with a SecurityException if it isn't granted, which
 *      previously crashed the app since nothing caught it).
 * This is the real, documented Termux:API contract - not a placeholder.
 */
object TermuxBridge {

    const val PERMISSION = "com.termux.permission.RUN_COMMAND"
    private const val TERMUX_PACKAGE = "com.termux"
    private const val RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService"
    private const val ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"

    fun isTermuxInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(TERMUX_PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /**
     * Runs [command] inside Termux's home directory using bash. Returns null on
     * success (intent sent) or a human-readable error string on failure - never
     * throws, so callers can show the real reason in their own UI log instead
     * of the whole app silently dying.
     */
    fun runCommand(
        context: Context,
        command: String,
        args: Array<String> = emptyArray(),
        workDir: String = "/data/data/com.termux/files/home",
        background: Boolean = true
    ): String? {
        if (!isTermuxInstalled(context)) {
            return "Termux isn't installed on this device."
        }
        if (!hasPermission(context)) {
            return "RUN_COMMAND permission not granted yet - request it first."
        }
        return try {
            val intent = Intent()
            intent.setClassName(TERMUX_PACKAGE, RUN_COMMAND_SERVICE)
            intent.action = ACTION_RUN_COMMAND
            intent.putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
            intent.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", command, *args))
            intent.putExtra("com.termux.RUN_COMMAND_WORKDIR", workDir)
            intent.putExtra("com.termux.RUN_COMMAND_BACKGROUND", background)
            intent.putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0")
            context.startService(intent)
            null
        } catch (e: SecurityException) {
            "Permission denied by Termux - check allow-external-apps=true in ~/.termux/termux.properties, then restart Termux."
        } catch (e: Exception) {
            "Failed to reach Termux: ${e.message}"
        }
    }

    /** Convenience: run a build inside a project directory sitting in Termux's storage. */
    fun runGradleBuild(context: Context, projectDir: String): String? {
        return runCommand(
            context = context,
            command = "cd '$projectDir' && ./gradlew assembleDebug",
            background = false
        )
    }
}

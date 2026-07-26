package com.rae.viciouszip.termux

import android.content.Context
import android.content.Intent

/**
 * Sends a genuine RUN_COMMAND intent to the Termux app (package com.termux).
 * Requirements for this to actually work on-device:
 *   1. Termux app installed.
 *   2. ~/.termux/termux.properties contains: allow-external-apps = true
 *      (then `termux-reload-settings` or restart Termux)
 *   3. User grants this app the RUN_COMMAND permission when prompted.
 * This is the real, documented Termux:API contract - not a placeholder.
 */
object TermuxBridge {

    private const val TERMUX_PACKAGE = "com.termux"
    private const val RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService"
    private const val ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"

    /**
     * Runs [command] (e.g. "ls -la") inside Termux's home directory using bash.
     * [background] = true keeps it silent/headless; false brings Termux to
     * the foreground so the user sees output live.
     */
    fun runCommand(
        context: Context,
        command: String,
        args: Array<String> = emptyArray(),
        workDir: String = "/data/data/com.termux/files/home",
        background: Boolean = true
    ) {
        val intent = Intent()
        intent.setClassName(TERMUX_PACKAGE, RUN_COMMAND_SERVICE)
        intent.action = ACTION_RUN_COMMAND
        intent.putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
        intent.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", command, *args))
        intent.putExtra("com.termux.RUN_COMMAND_WORKDIR", workDir)
        intent.putExtra("com.termux.RUN_COMMAND_BACKGROUND", background)
        intent.putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0")
        context.startService(intent)
    }

    /** Convenience: run a build inside a project directory sitting in Termux's storage. */
    fun runGradleBuild(context: Context, projectDir: String) {
        runCommand(
            context = context,
            command = "cd '$projectDir' && ./gradlew assembleDebug",
            background = false
        )
    }
}

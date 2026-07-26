package com.rae.viciouszip.shizuku

import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * This class is NOT started as a normal Android Service. Shizuku launches it in a
 * separate process running under the shell UID (2000) via Shizuku.bindUserService().
 * Every method below genuinely executes with shell privileges - this is real
 * command execution, not a simulation.
 */
class PrivilegedUserService : IPrivilegedService.Stub() {

    override fun execCommand(command: String): String {
        return try {
            val process = ProcessBuilder("sh", "-c", command)
                .redirectErrorStream(true)
                .start()

            val output = BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                reader.readText()
            }
            val exitCode = process.waitFor()
            "$exitCode\n$output"
        } catch (e: Exception) {
            "-1\n${e.stackTraceToString()}"
        }
    }

    override fun getRunningUid(): Int = android.os.Process.myUid()

    override fun destroy() {
        // Shizuku calls this (or unbinds) to tear the process down; nothing to clean up.
        System.exit(0)
    }
}

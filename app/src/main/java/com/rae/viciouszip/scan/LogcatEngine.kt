package com.rae.viciouszip.scan

import com.rae.viciouszip.shizuku.ShizukuManager
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Captures logcat output and turns crash traces, ANRs, and error-level lines
 * into ScanEngine.Finding objects so they render through the same Markdown
 * report as static-scan findings.
 *
 * Two capture paths:
 *  - captureRaw(): plain ProcessBuilder, own-process log only (Android
 *    restricts full-device READ_LOGS to system apps on unrooted devices).
 *  - captureViaShizuku(packageName): runs through ShizukuManager's
 *    privileged shell, so on a rooted/Shizuku-granted device it can pull a
 *    THIRD PARTY app's log by package name - this is the one that actually
 *    matters for debugging a separate app running on the same device.
 */
object LogcatEngine {

    /** Own-process capture. Works with zero setup, but only sees this app's own lines. */
    fun captureRaw(maxLines: Int = 2000): List<String> {
        return try {
            val process = ProcessBuilder("logcat", "-d", "-v", "threadtime")
                .redirectErrorStream(true)
                .start()
            val lines = BufferedReader(InputStreamReader(process.inputStream)).readLines()
            process.waitFor()
            if (lines.size > maxLines) lines.takeLast(maxLines) else lines
        } catch (e: Exception) {
            listOf("LogcatEngine: capture failed - ${e.message}")
        }
    }

    /**
     * Full-device capture for [packageName]'s process, via Shizuku's privileged
     * shell. Requires ShizukuManager already bound (permission granted + bind()
     * called) - if not, returns a single explanatory line instead of failing silently.
     */
    fun captureViaShizuku(packageName: String, maxLines: Int = 4000): List<String> {
        if (!ShizukuManager.hasPermission) {
            return listOf("LogcatEngine: Shizuku not permitted/bound - grant + bind first (Shizuku section above).")
        }
        val cmd = """
            pid=$(pidof $packageName 2>/dev/null | tr ' ' '\n' | head -n1)
            if [ -n "${'$'}pid" ]; then
                logcat -d -v threadtime --pid=${'$'}pid -t $maxLines
            else
                logcat -d -v threadtime -t $maxLines | grep -i "$packageName"
            fi
        """.trimIndent()
        val result = ShizukuManager.execCommand(cmd)
        if (result.exitCode != 0 && result.output.isBlank()) {
            return listOf("LogcatEngine: Shizuku command failed (exit=${result.exitCode}). Is $packageName installed/running?")
        }
        val lines = result.output.lines().filter { it.isNotBlank() }
        return if (lines.size > maxLines) lines.takeLast(maxLines) else lines
    }

    /** Parses this app's own logcat into Findings. */
    fun scan(maxLines: Int = 2000): List<ScanEngine.Finding> = parse(captureRaw(maxLines))

    /** Parses [packageName]'s logcat (via Shizuku) into Findings. */
    fun scanPackage(packageName: String, maxLines: Int = 4000): List<ScanEngine.Finding> =
        parse(captureViaShizuku(packageName, maxLines), sourceTag = packageName)

    private fun parse(lines: List<String>, sourceTag: String = "logcat"): List<ScanEngine.Finding> {
        val findings = mutableListOf<ScanEngine.Finding>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            when {
                line.contains("FATAL EXCEPTION") -> {
                    val trace = collectTrace(lines, i)
                    findings.add(
                        ScanEngine.Finding(
                            file = sourceTag,
                            line = i + 1,
                            severity = ScanEngine.Severity.CRITICAL,
                            rule = "crash-fatal-exception",
                            message = trace.firstOrNull()?.substringAfter(": ")?.take(160)
                                ?: "Fatal exception in logcat"
                        )
                    )
                    i += trace.size
                }
                line.contains("ANR in") -> {
                    findings.add(
                        ScanEngine.Finding(
                            file = sourceTag,
                            line = i + 1,
                            severity = ScanEngine.Severity.CRITICAL,
                            rule = "anr",
                            message = line.substringAfter("ANR in").trim().take(160)
                        )
                    )
                }
                Regex("""\bE\s+\S+:\s""").containsMatchIn(line) -> {
                    findings.add(
                        ScanEngine.Finding(
                            file = sourceTag,
                            line = i + 1,
                            severity = ScanEngine.Severity.WARNING,
                            rule = "logcat-error",
                            message = line.take(160)
                        )
                    )
                }
            }
            i++
        }
        return findings
    }

    /** From a FATAL EXCEPTION header, grabs following "at ..." / "Caused by:" lines as one trace block. */
    private fun collectTrace(lines: List<String>, startIdx: Int): List<String> {
        val trace = mutableListOf(lines[startIdx])
        var j = startIdx + 1
        while (j < lines.size) {
            val l = lines[j].trim()
            if (l.startsWith("at ") || l.startsWith("Caused by:") || l.startsWith("...")) {
                trace.add(lines[j])
                j++
            } else {
                break
            }
        }
        return trace
    }
}

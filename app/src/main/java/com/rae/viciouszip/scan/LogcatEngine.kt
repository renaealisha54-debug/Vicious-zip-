package com.rae.viciouszip.scan

import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Captures this app's own recent logcat output (Android restricts full-device
 * READ_LOGS to system apps, so this reads the calling process's own entries -
 * which is the correct scope for an on-device crash/error monitor) and turns
 * crash traces, ANRs, and error-level lines into ScanEngine.Finding objects
 * so they render through the same Markdown report as static-scan findings.
 */
object LogcatEngine {

    /** Runs `logcat -d` and returns the raw lines currently in the buffer, most-recent last. */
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
     * Parses raw logcat lines into Findings. Groups multi-line stack traces
     * under a single CRITICAL finding anchored at the "FATAL EXCEPTION" /
     * "ANR in" header line, and reports standalone E/ lines as WARNING.
     */
    fun scan(maxLines: Int = 2000): List<ScanEngine.Finding> {
        val lines = captureRaw(maxLines)
        val findings = mutableListOf<ScanEngine.Finding>()

        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            when {
                line.contains("FATAL EXCEPTION") -> {
                    val trace = collectTrace(lines, i)
                    findings.add(
                        ScanEngine.Finding(
                            file = "logcat",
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
                            file = "logcat",
                            line = i + 1,
                            severity = ScanEngine.Severity.CRITICAL,
                            rule = "anr",
                            message = line.substringAfter("ANR in").trim().take(160)
                        )
                    )
                }
                Regex("""^\S+\s+\S+\s+\d+\s+\d+\s+E\s""").containsMatchIn(line) -> {
                    findings.add(
                        ScanEngine.Finding(
                            file = "logcat",
                            line = i + 1,
                            severity = ScanEngine.Severity.WARNING,
                            rule = "logcat-error",
                            message = line.substringAfter("E ").take(160).ifBlank { line.take(160) }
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

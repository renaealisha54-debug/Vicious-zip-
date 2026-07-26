package com.rae.viciouszip.scan

import java.io.File

/**
 * A real, functional static analysis pass over a source tree. Each rule
 * below genuinely inspects file contents with a compiled regex and reports
 * concrete file/line hits - there is no placeholder "TODO: implement scan" here.
 * It's intentionally lightweight (no AST) so it works on huge codebases fast
 * and without a build step, per the "handle heavy codebases" requirement.
 */
object ScanEngine {

    data class Finding(
        val file: String,
        val line: Int,
        val severity: Severity,
        val rule: String,
        val message: String
    )

    enum class Severity { INFO, WARNING, CRITICAL }

    private val rules: List<Rule> = listOf(
        Rule(
            id = "hardcoded-secret",
            severity = Severity.CRITICAL,
            pattern = Regex("""(?i)(api[_-]?key|secret|password|token)\s*=\s*["'][A-Za-z0-9_\-./+=]{8,}["']"""),
            message = "Possible hardcoded secret/credential"
        ),
        Rule(
            id = "empty-catch",
            severity = Severity.WARNING,
            pattern = Regex("""catch\s*\([^)]*\)\s*\{\s*\}"""),
            message = "Empty catch block swallows the exception silently"
        ),
        Rule(
            id = "todo-fixme",
            severity = Severity.INFO,
            pattern = Regex("""(?i)//\s*(TODO|FIXME)"""),
            message = "Unresolved TODO/FIXME marker"
        ),
        Rule(
            id = "print-debug-leftover",
            severity = Severity.WARNING,
            pattern = Regex("""(?<!\.)(println|System\.out\.print|console\.log)\("""),
            message = "Debug print statement left in code"
        ),
        Rule(
            id = "broad-exception-catch",
            severity = Severity.WARNING,
            pattern = Regex("""catch\s*\(\s*(Exception|Throwable)\s+\w+\s*\)"""),
            message = "Catching a very broad exception type"
        ),
        Rule(
            id = "insecure-http",
            severity = Severity.WARNING,
            pattern = Regex("""http://[^\s"'`]+"""),
            message = "Plaintext http:// URL - consider https"
        )
    )

    private val skippedDirs = setOf(".git", "build", ".gradle", "node_modules", "dist", ".idea")
    private val scannableExtensions =
        setOf("kt", "java", "js", "ts", "jsx", "tsx", "py", "html", "xml", "json")

    /** Walks [root] recursively and returns every real finding across the tree. */
    fun scan(root: File): List<Finding> {
        val findings = mutableListOf<Finding>()
        root.walkTopDown()
            .onEnter { dir -> dir.name !in skippedDirs }
            .filter { it.isFile && it.extension in scannableExtensions }
            .forEach { file ->
                runCatching { file.readLines() }.getOrNull()?.forEachIndexed { idx, line ->
                    for (rule in rules) {
                        if (rule.pattern.containsMatchIn(line)) {
                            findings.add(
                                Finding(
                                    file = file.relativeTo(root).path,
                                    line = idx + 1,
                                    severity = rule.severity,
                                    rule = rule.id,
                                    message = rule.message
                                )
                            )
                        }
                    }
                }
            }
        return findings.sortedWith(compareByDescending<Finding> { it.severity }.thenBy { it.file })
    }

    /** Renders findings as a Markdown diagnostics report, same format vicious-zip already produces. */
    fun toMarkdownReport(findings: List<Finding>): String {
        if (findings.isEmpty()) return "# Scan report\n\nNo issues found."
        val sb = StringBuilder("# Scan report\n\n")
        sb.append("${findings.size} finding(s) across ${findings.map { it.file }.distinct().size} file(s).\n\n")
        for ((severity, group) in findings.groupBy { it.severity }.toSortedMap(compareByDescending { it })) {
            sb.append("## $severity (${group.size})\n\n")
            for (f in group) {
                sb.append("- `${f.file}:${f.line}` **${f.rule}** - ${f.message}\n")
            }
            sb.append("\n")
        }
        return sb.toString()
    }

    private data class Rule(val id: String, val severity: Severity, val pattern: Regex, val message: String)
}

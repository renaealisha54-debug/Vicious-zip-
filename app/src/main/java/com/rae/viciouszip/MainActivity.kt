package com.rae.viciouszip

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rae.viciouszip.github.GitHubClient
import com.rae.viciouszip.scan.LogcatEngine
import com.rae.viciouszip.scan.ScanEngine
import com.rae.viciouszip.settings.Settings
import com.rae.viciouszip.shizuku.ShizukuManager
import com.rae.viciouszip.termux.TermuxBridge
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ViciousZipScreen() }
    }
}

/**
 * Converts a folder picked via ACTION_OPEN_DOCUMENT_TREE into a plain
 * filesystem path so the existing java.io.File-based ScanEngine can use it
 * unchanged. Works for folders on primary (internal) storage; folders on
 * removable SD cards or other providers don't map to a direct path (SAF
 * intentionally hides that), so this returns null in that case and the
 * caller falls back to asking the user to type the path.
 */
private fun treeUriToPath(uri: Uri): String? {
    val docId = DocumentsContract.getTreeDocumentId(uri)
    val split = docId.split(":")
    if (split.size >= 2 && split[0].equals("primary", ignoreCase = true)) {
        val relative = split[1]
        val base = Environment.getExternalStorageDirectory().absolutePath
        return if (relative.isBlank()) base else "$base/$relative"
    }
    return null
}

@Composable
fun ViciousZipScreen() {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val saved = remember { Settings.load(context) }

    var log by remember { mutableStateOf("Ready.") }
    var scanPath by remember { mutableStateOf(saved.scanPath) }
    var recentScanPaths by remember { mutableStateOf(saved.recentScanPaths) }
    var findings by remember { mutableStateOf<List<ScanEngine.Finding>>(emptyList()) }
    var ghToken by remember { mutableStateOf(saved.ghToken) }
    var ghOwner by remember { mutableStateOf(saved.ghOwner) }
    var ghRepo by remember { mutableStateOf(saved.ghRepo) }
    var userName by remember { mutableStateOf(saved.name) }
    var userEmail by remember { mutableStateOf(saved.email) }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            val path = treeUriToPath(uri)
            if (path != null) {
                scanPath = path
            } else {
                log = "Picked a folder outside internal storage - SAF doesn't expose " +
                    "a direct path for it. Please type the path manually, or pick a " +
                    "folder under internal storage instead."
            }
        }
    }

    // Persist whenever any autofill field changes.
    LaunchedEffect(scanPath, recentScanPaths, ghToken, ghOwner, ghRepo, userName, userEmail) {
        Settings.save(
            context,
            Settings.Snapshot(
                ghToken = ghToken,
                ghOwner = ghOwner,
                ghRepo = ghRepo,
                scanPath = scanPath,
                recentScanPaths = recentScanPaths,
                name = userName,
                email = userEmail
            )
        )
    }

    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Vicious Zip", style = MaterialTheme.typography.headlineMedium)

                // --- Shizuku ---
                Text("Shizuku", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        ShizukuManager.requestPermission { granted ->
                            log = if (granted) "Shizuku permission granted." else "Shizuku permission denied or unavailable."
                            if (granted) scope.launch {
                                val bound = ShizukuManager.bind(context)
                                log += if (bound) "\nBound privileged service (uid check next)." else "\nFailed to bind privileged service."
                            }
                        }
                    }) { Text("Request + Bind") }

                    Button(onClick = {
                        val result = ShizukuManager.execCommand("id")
                        log = "exit=${result.exitCode}\n${result.output}"
                    }) { Text("Run `id` as shell") }
                }

                Divider()

                // --- Termux ---
                Text("Termux", style = MaterialTheme.typography.titleMedium)
                Button(onClick = {
                    TermuxBridge.runCommand(context, "echo hello from vicious zip && uname -a")
                    log = "Sent command to Termux (check Termux notification/output)."
                }) { Text("Run command in Termux") }

                Divider()

                // --- Scan ---
                Text("Code scan", style = MaterialTheme.typography.titleMedium)
                if (recentScanPaths.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        recentScanPaths.forEach { p ->
                            AssistChip(
                                onClick = { scanPath = p },
                                label = { Text(p.substringAfterLast('/')) }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = scanPath,
                        onValueChange = { scanPath = it },
                        label = { Text("Project path") },
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { folderPicker.launch(null) }) { Text("Browse") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val dir = File(scanPath)
                        if (!dir.exists()) {
                            log = "Path does not exist or isn't readable: $scanPath"
                        } else {
                            findings = ScanEngine.scan(dir)
                            recentScanPaths = Settings.withRecentPath(recentScanPaths, scanPath)
                            log = "Scan complete: ${findings.size} finding(s)."
                        }
                    }) { Text("Scan directory") }

                    Button(onClick = {
                        val logcatFindings = LogcatEngine.scan()
                        findings = findings + logcatFindings
                        log = "Logcat capture complete: ${logcatFindings.size} finding(s) added " +
                            "(own-process log only; ${findings.size} total)."
                    }) { Text("Capture logcat") }

                    Button(onClick = {
                        findings = emptyList()
                        log = "Findings cleared."
                    }) { Text("Clear") }
                }

                findings.take(50).forEach { f ->
                    Text("[${f.severity}] ${f.file}:${f.line} - ${f.rule}: ${f.message}",
                        style = MaterialTheme.typography.bodySmall)
                }

                Divider()

                // --- GitHub ---
                Text("GitHub", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(ghToken, { ghToken = it }, label = { Text("Personal access token") },
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(ghOwner, { ghOwner = it }, label = { Text("Owner") },
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(ghRepo, { ghRepo = it }, label = { Text("Repo") },
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(userName, { userName = it }, label = { Text("Commit author name") },
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(userEmail, { userEmail = it }, label = { Text("Commit author email") },
                    modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    scope.launch {
                        try {
                            val client = GitHubClient(ghToken)
                            val report = ScanEngine.toMarkdownReport(findings)
                            val existing = runCatching {
                                client.getFileContent(ghOwner, ghRepo, "SCAN_REPORT.md")
                            }.getOrNull()
                            client.putFileContent(
                                owner = ghOwner, repo = ghRepo, path = "SCAN_REPORT.md",
                                newText = report, commitMessage = "Update scan report",
                                existingSha = existing?.sha,
                                authorName = userName,
                                authorEmail = userEmail
                            )
                            log = "Pushed SCAN_REPORT.md to $ghOwner/$ghRepo."
                        } catch (e: Exception) {
                            log = "GitHub push failed: ${e.message}"
                        }
                    }
                }) { Text("Push scan report to GitHub") }

                Divider()
                Text("Log:", style = MaterialTheme.typography.titleSmall)
                Text(log, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

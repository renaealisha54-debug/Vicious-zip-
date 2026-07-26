package com.rae.viciouszip

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rae.viciouszip.github.GitHubClient
import com.rae.viciouszip.scan.ScanEngine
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

@Composable
fun ViciousZipScreen() {
    val scope = rememberCoroutineScope()
    var log by remember { mutableStateOf("Ready.") }
    var scanPath by remember { mutableStateOf("/sdcard/Download/my-project") }
    var findings by remember { mutableStateOf<List<ScanEngine.Finding>>(emptyList()) }
    var ghToken by remember { mutableStateOf("") }
    var ghOwner by remember { mutableStateOf("") }
    var ghRepo by remember { mutableStateOf("") }
    val context = androidx.compose.ui.platform.LocalContext.current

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
                OutlinedTextField(
                    value = scanPath,
                    onValueChange = { scanPath = it },
                    label = { Text("Project path") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = {
                    val dir = File(scanPath)
                    if (!dir.exists()) {
                        log = "Path does not exist or isn't readable: $scanPath"
                    } else {
                        findings = ScanEngine.scan(dir)
                        log = "Scan complete: ${findings.size} finding(s)."
                    }
                }) { Text("Scan directory") }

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
                                existingSha = existing?.sha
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

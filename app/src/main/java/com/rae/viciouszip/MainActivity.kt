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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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

private fun loadInstalledApps(context: android.content.Context): List<Pair<String, String>> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .map { it.activityInfo.loadLabel(pm).toString() to it.activityInfo.packageName }
        .distinctBy { it.second }
        .sortedBy { it.first.lowercase() }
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
    var targetPackage by remember { mutableStateOf("") }
    var ghToken by remember { mutableStateOf(saved.ghToken) }
    var ghOwner by remember { mutableStateOf(saved.ghOwner) }
    var ghRepo by remember { mutableStateOf(saved.ghRepo) }
    var userName by remember { mutableStateOf(saved.name) }
    var userEmail by remember { mutableStateOf(saved.email) }

    var apkInstallPath by remember { mutableStateOf("/sdcard/Download/vicious-zip-debug.apk") }
    var showAppPicker by remember { mutableStateOf(false) }
    var appSearchQuery by remember { mutableStateOf("") }
    var installedApps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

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

    val termuxPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        log = if (granted) {
            val err = TermuxBridge.runCommand(context, "echo hello from vicious zip && uname -a")
            err ?: "Sent command to Termux (check Termux notification/output)."
        } else {
            "RUN_COMMAND permission denied - Termux commands can't run without it."
        }
    }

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

    if (showAppPicker) {
        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            title = { Text("Pick target app") },
            text = {
                Column(Modifier.heightIn(max = 420.dp)) {
                    OutlinedTextField(
                        value = appSearchQuery,
                        onValueChange = { appSearchQuery = it },
                        label = { Text("Search") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    val filtered = installedApps.filter {
                        appSearchQuery.isBlank() ||
                            it.first.contains(appSearchQuery, ignoreCase = true) ||
                            it.second.contains(appSearchQuery, ignoreCase = true)
                    }
                    LazyColumn {
                        items(filtered) { (label, pkg) ->
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        targetPackage = pkg
                                        showAppPicker = false
                                        appSearchQuery = ""
                                    }
                                    .padding(vertical = 10.dp)
                            ) {
                                Text(label, style = MaterialTheme.typography.bodyMedium)
                                Text(pkg, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppPicker = false }) { Text("Close") }
            }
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = apkInstallPath,
                        onValueChange = { apkInstallPath = it },
                        label = { Text("APK path to install") },
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        val result = ShizukuManager.execCommand("pm install -r '$apkInstallPath'")
                        log = if (result.exitCode == 0) {
                            "Installed $apkInstallPath via Shizuku."
                        } else {
                            "Install failed (exit=${result.exitCode}): ${result.output}"
                        }
                    }) { Text("Install APK") }
                }

                Divider()

                Text("Termux", style = MaterialTheme.typography.titleMedium)
                Button(onClick = {
                    when {
                        !TermuxBridge.isTermuxInstalled(context) ->
                            log = "Termux isn't installed on this device."
                        TermuxBridge.hasPermission(context) -> {
                            val err = TermuxBridge.runCommand(context, "echo hello from vicious zip && uname -a")
                            log = err ?: "Sent command to Termux (check Termux notification/output)."
                        }
                        else -> termuxPermissionLauncher.launch(TermuxBridge.PERMISSION)
                    }
                }) { Text("Run command in Termux") }

                Divider()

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
                    }) { Text("Capture logcat (this app)") }

                    Button(onClick = {
                        findings = emptyList()
                        log = "Findings cleared."
                    }) { Text("Clear") }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = targetPackage,
                        onValueChange = { targetPackage = it },
                        label = { Text("Target app package") },
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        if (installedApps.isEmpty()) {
                            installedApps = loadInstalledApps(context)
                        }
                        showAppPicker = true
                    }) { Text("Pick app") }
                }
                Button(
                    onClick = {
                        if (targetPackage.isBlank()) {
                            log = "Enter or pick the target app's package name first."
                        } else {
                            val logcatFindings = LogcatEngine.scanPackage(targetPackage.trim())
                            findings = findings + logcatFindings
                            log = "Shizuku logcat capture for $targetPackage: " +
                                "${logcatFindings.size} finding(s) added (${findings.size} total)."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Capture via Shizuku") }

                findings.take(50).forEach { f ->
                    Text("[${f.severity}] ${f.file}:${f.line} - ${f.rule}: ${f.message}",
                        style = MaterialTheme.typography.bodySmall)
                }

                Divider()

                Text("GitHub", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = ghToken,
                    onValueChange = { ghToken = it },
                    label = { Text("GitHub personal access token") },
                    supportingText = { Text("Optional - only needed for \"Push scan report to GitHub\" below. Fine-grained PAT scoped to this repo, Contents: Read and write.") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(ghOwner, { ghOwner = it }, label = { Text("GitHub username") },
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(ghRepo, { ghRepo = it }, label = { Text("GitHub repo name") },
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(userName, { userName = it }, label = { Text("GitHub name") },
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(userEmail, { userEmail = it }, label = { Text("GitHub email") },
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

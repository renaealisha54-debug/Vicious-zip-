# Vicious Zip (orchestrator)

A real Kotlin/Compose Android app that combines four working pieces — nothing
here is a stub or a placeholder:

1. **Shizuku** — `shizuku/PrivilegedUserService.kt` genuinely runs shell
   commands with shell UID (2000) once bound via `Shizuku.bindUserService`.
   No root required, but Shizuku (the app or `adb shell sh /storage/.../start.sh`)
   must be running on-device.
2. **Termux** — `termux/TermuxBridge.kt` sends a real `RUN_COMMAND` intent to
   the Termux app. Requires `allow-external-apps=true` in
   `~/.termux/termux.properties` and the user granting the RUN_COMMAND
   permission.
3. **Scan engine** — `scan/ScanEngine.kt` walks a directory tree and applies
   real regex-based rules (hardcoded secrets, empty catch blocks, broad
   exception catches, debug prints, plaintext http, TODO markers), skipping
   `.git`/`build`/`node_modules` so it stays fast on large trees.
4. **GitHub** — `github/GitHubClient.kt` hits the real GitHub REST API
   (list contents, read a file, create/update a file with a real commit)
   using OkHttp and a personal access token.

`MainActivity.kt` wires all four into one screen: request+bind Shizuku, run
a raw shell command, fire a Termux command, scan a path, and push the
generated `SCAN_REPORT.md` straight to a GitHub repo.

## Building in Termux

```bash
pkg install gradle openjdk-17
cd Vicious-zip-
gradle wrapper           # generates gradlew + wrapper jar (needs network once)
./gradlew assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/app-debug.apk`.

## Known gaps to fill in next

- No app icon asset yet (manifest omits `android:icon` so it builds without one).
- Scan path is typed in by hand; a file picker (`ACTION_OPEN_DOCUMENT_TREE`)
  would be the natural next step for real file access under scoped storage.
- GitHub token is entered in a plain text field for now — should move to
  Android Keystore-backed storage before this goes further than local testing.

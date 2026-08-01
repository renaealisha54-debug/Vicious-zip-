package com.rae.viciouszip.settings

import android.content.Context
import android.content.SharedPreferences

/**
 * Persisted autofill values (GitHub token/owner/repo, scan path, name, email)
 * so the user doesn't retype them every time the app is reopened.
 *
 * NOTE: SharedPreferences here is stored in plaintext. That's fine for
 * owner/repo/path/name/email, but the GitHub token is a secret — see the
 * README's "known gaps" section. This is a stopgap until it's moved to
 * Android Keystore-backed storage.
 */
object Settings {
    private const val PREFS_NAME = "vicious_zip_settings"

    private const val KEY_GH_TOKEN = "gh_token"
    private const val KEY_GH_OWNER = "gh_owner"
    private const val KEY_GH_REPO = "gh_repo"
    private const val KEY_SCAN_PATH = "scan_path"
    private const val KEY_RECENT_PATHS = "recent_scan_paths"
    private const val KEY_NAME = "user_name"
    private const val KEY_EMAIL = "user_email"
    private const val MAX_RECENT = 5

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    data class Snapshot(
        val ghToken: String,
        val ghOwner: String,
        val ghRepo: String,
        val scanPath: String,
        val recentScanPaths: List<String>,
        val name: String,
        val email: String
    )

    fun load(context: Context): Snapshot {
        val p = prefs(context)
        val recent = p.getString(KEY_RECENT_PATHS, "")
            ?.split("\n")
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        return Snapshot(
            ghToken = p.getString(KEY_GH_TOKEN, "") ?: "",
            ghOwner = p.getString(KEY_GH_OWNER, "") ?: "",
            ghRepo = p.getString(KEY_GH_REPO, "") ?: "",
            scanPath = p.getString(KEY_SCAN_PATH, "/sdcard/Download/my-project") ?: "/sdcard/Download/my-project",
            recentScanPaths = recent,
            name = p.getString(KEY_NAME, "") ?: "",
            email = p.getString(KEY_EMAIL, "") ?: ""
        )
    }

    fun save(context: Context, snapshot: Snapshot) {
        prefs(context).edit()
            .putString(KEY_GH_TOKEN, snapshot.ghToken)
            .putString(KEY_GH_OWNER, snapshot.ghOwner)
            .putString(KEY_GH_REPO, snapshot.ghRepo)
            .putString(KEY_SCAN_PATH, snapshot.scanPath)
            .putString(KEY_RECENT_PATHS, snapshot.recentScanPaths.joinToString("\n"))
            .putString(KEY_NAME, snapshot.name)
            .putString(KEY_EMAIL, snapshot.email)
            .apply()
    }

    /** Adds [path] to the front of the recent-paths list, deduped, capped at [MAX_RECENT]. */
    fun withRecentPath(current: List<String>, path: String): List<String> {
        if (path.isBlank()) return current
        return (listOf(path) + current.filter { it != path }).take(MAX_RECENT)
    }
}

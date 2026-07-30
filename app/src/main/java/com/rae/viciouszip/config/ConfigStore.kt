package com.rae.viciouszip.config

import android.content.Context
import android.content.SharedPreferences

/**
 * Centralized, persisted configuration for every subsystem this app talks to
 * (GitHub, Shizuku, Termux, and scan defaults). Backed by a private
 * SharedPreferences file so values survive app restarts instead of resetting
 * to blank every launch.
 *
 * NOTE: the GitHub token is stored in plain (unencrypted) SharedPreferences.
 * That file lives in this app's private storage - not readable by other
 * apps on a non-rooted device - but it is not encrypted at rest. Migrate to
 * androidx.security's EncryptedSharedPreferences later if you want stronger
 * protection; kept simple for now to avoid another native-dependency build fight.
 */
object ConfigStore {
    private const val PREFS_NAME = "vicious_zip_config"

    private const val KEY_GITHUB_TOKEN = "github_token"
    private const val KEY_GITHUB_OWNER = "github_owner"
    private const val KEY_GITHUB_REPO = "github_repo"
    private const val KEY_SCAN_PATH = "scan_path"
    private const val KEY_TERMUX_COMMAND = "termux_command"
    private const val KEY_TERMUX_WORKDIR = "termux_workdir"
    private const val KEY_AUTO_BIND_SHIZUKU = "auto_bind_shizuku"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    data class Config(
        val githubToken: String = "",
        val githubOwner: String = "",
        val githubRepo: String = "",
        val scanPath: String = "/storage/emulated/0/Download",
        val termuxCommand: String = "echo hello from vicious zip && uname -a",
        val termuxWorkDir: String = "/data/data/com.termux/files/home",
        val autoBindShizuku: Boolean = false
    )

    fun load(context: Context): Config {
        val p = prefs(context)
        val defaults = Config()
        return Config(
            githubToken = p.getString(KEY_GITHUB_TOKEN, defaults.githubToken) ?: defaults.githubToken,
            githubOwner = p.getString(KEY_GITHUB_OWNER, defaults.githubOwner) ?: defaults.githubOwner,
            githubRepo = p.getString(KEY_GITHUB_REPO, defaults.githubRepo) ?: defaults.githubRepo,
            scanPath = p.getString(KEY_SCAN_PATH, defaults.scanPath) ?: defaults.scanPath,
            termuxCommand = p.getString(KEY_TERMUX_COMMAND, defaults.termuxCommand) ?: defaults.termuxCommand,
            termuxWorkDir = p.getString(KEY_TERMUX_WORKDIR, defaults.termuxWorkDir) ?: defaults.termuxWorkDir,
            autoBindShizuku = p.getBoolean(KEY_AUTO_BIND_SHIZUKU, defaults.autoBindShizuku)
        )
    }

    fun save(context: Context, config: Config) {
        prefs(context).edit()
            .putString(KEY_GITHUB_TOKEN, config.githubToken)
            .putString(KEY_GITHUB_OWNER, config.githubOwner)
            .putString(KEY_GITHUB_REPO, config.githubRepo)
            .putString(KEY_SCAN_PATH, config.scanPath)
            .putString(KEY_TERMUX_COMMAND, config.termuxCommand)
            .putString(KEY_TERMUX_WORKDIR, config.termuxWorkDir)
            .putBoolean(KEY_AUTO_BIND_SHIZUKU, config.autoBindShizuku)
            .apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }
}

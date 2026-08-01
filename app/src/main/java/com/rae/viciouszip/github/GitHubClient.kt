package com.rae.viciouszip.github

import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

/**
 * Talks to the real GitHub REST API (api.github.com). Requires a personal
 * access token with `repo` scope. Every call here hits the network for real -
 * list/read/write file contents against an actual repository.
 */
class GitHubClient(private val token: String) {

    private val client = OkHttpClient()
    private val jsonMedia = "application/json".toMediaType()

    private fun authRequest(url: String) = Request.Builder()
        .url(url)
        .header("Authorization", "Bearer $token")
        .header("Accept", "application/vnd.github+json")

    /** Lists files/dirs at [path] ("" = repo root) in owner/repo. */
    fun listContents(owner: String, repo: String, path: String = ""): List<GitHubEntry> {
        val url = "https://api.github.com/repos/$owner/$repo/contents/$path"
        client.newCall(authRequest(url).build()).execute().use { resp ->
            if (!resp.isSuccessful) throw GitHubException(resp.code, resp.message)
            val body = resp.body?.string().orEmpty()
            val arr = JSONArray(body)
            return (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                GitHubEntry(
                    name = obj.getString("name"),
                    path = obj.getString("path"),
                    type = obj.getString("type"),
                    sha = obj.getString("sha")
                )
            }
        }
    }

    /** Fetches and decodes a text file's real content from the repo. */
    fun getFileContent(owner: String, repo: String, path: String): FileContent {
        val url = "https://api.github.com/repos/$owner/$repo/contents/$path"
        client.newCall(authRequest(url).build()).execute().use { resp ->
            if (!resp.isSuccessful) throw GitHubException(resp.code, resp.message)
            val obj = JSONObject(resp.body?.string().orEmpty())
            val encoded = obj.getString("content").replace("\n", "")
            val decoded = String(Base64.getDecoder().decode(encoded))
            return FileContent(sha = obj.getString("sha"), text = decoded)
        }
    }

    /** Creates or updates a file in the repo with a real commit. */
    fun putFileContent(
        owner: String,
        repo: String,
        path: String,
        newText: String,
        commitMessage: String,
        existingSha: String?,
        branch: String = "main",
        authorName: String? = null,
        authorEmail: String? = null
    ) {
        val url = "https://api.github.com/repos/$owner/$repo/contents/$path"
        val body = JSONObject().apply {
            put("message", commitMessage)
            put("content", Base64.getEncoder().encodeToString(newText.toByteArray()))
            put("branch", branch)
            if (existingSha != null) put("sha", existingSha)
            if (!authorName.isNullOrBlank() && !authorEmail.isNullOrBlank()) {
                val committer = JSONObject().apply {
                    put("name", authorName)
                    put("email", authorEmail)
                }
                put("author", committer)
                put("committer", committer)
            }
        }
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json")
            .put(body.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw GitHubException(resp.code, resp.message)
        }
    }

    data class GitHubEntry(val name: String, val path: String, val type: String, val sha: String)
    data class FileContent(val sha: String, val text: String)
    class GitHubException(val code: Int, message: String) : Exception("GitHub API error $code: $message")
}

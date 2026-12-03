package com.manews.app.update

import com.google.gson.Gson

/** Contents of MaNews-update.json, published next to the APK (tools/publish-apk.ps1). */
data class UpdateManifest(
    val versionCode: Int = 0,
    val versionName: String? = null,
    val url: String? = null,
    val sha256: String? = null,
    val size: Long = 0,
    val notes: String? = null
)

/** A newer version that passed every check and may be downloaded. */
data class AppUpdate(
    val versionCode: Int,
    val versionName: String,
    val url: String,
    val sha256: String,
    val size: Long,
    val notes: String
)

/**
 * Returns the update described by [json], or null when it is not newer than [currentCode].
 * Throws IllegalArgumentException when the manifest is unreadable or points outside [baseUrl].
 */
fun parseUpdate(json: String, currentCode: Int, baseUrl: String): AppUpdate? {
    val manifest = try {
        Gson().fromJson(json, UpdateManifest::class.java)
    } catch (e: Exception) {
        throw IllegalArgumentException("Unreadable update manifest", e)
    }
    requireNotNull(manifest) { "Empty update manifest" }
    require(manifest.versionCode > 0) { "Missing versionCode" }
    if (manifest.versionCode <= currentCode) return null

    val url = manifest.url.orEmpty()
    val sha256 = manifest.sha256.orEmpty().lowercase()
    require(url.startsWith(baseUrl) && !url.contains("..")) { "APK address is not on the download server" }
    require(sha256.matches(Regex("[0-9a-f]{64}"))) { "Missing SHA-256" }
    require(manifest.size > 0) { "Missing size" }
    return AppUpdate(
        versionCode = manifest.versionCode,
        versionName = manifest.versionName?.takeIf { it.isNotBlank() } ?: manifest.versionCode.toString(),
        url = url,
        sha256 = sha256,
        size = manifest.size,
        notes = manifest.notes.orEmpty().trim()
    )
}

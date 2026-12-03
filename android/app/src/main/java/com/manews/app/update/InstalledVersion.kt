package com.manews.app.update

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat

/**
 * The version actually installed. Read from the package rather than BuildConfig, whose constants
 * are copied into callers and can stay stale in an incremental build.
 */
data class InstalledVersion(val code: Long, val name: String)

fun Context.installedVersion(): InstalledVersion {
    val info = packageManager.getPackageInfo(packageName, 0)
    return InstalledVersion(PackageInfoCompat.getLongVersionCode(info), info.versionName.orEmpty())
}

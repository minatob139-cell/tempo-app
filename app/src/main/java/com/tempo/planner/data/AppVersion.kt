package com.tempo.planner.data

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat

/** This app's version as Android knows it, and whether it was installed fresh (not updated over an older version). */
object AppVersion {
    fun code(ctx: Context): Int =
        PackageInfoCompat.getLongVersionCode(ctx.packageManager.getPackageInfo(ctx.packageName, 0)).toInt()

    /** True on a new install: Android sets both times at install, and only the update time changes on an update. */
    fun freshInstall(ctx: Context): Boolean =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).let { it.firstInstallTime == it.lastUpdateTime }
}

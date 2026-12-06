package com.explorash.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

internal object ExplorashAdbIntegration {
    const val PACKAGE_NAME = "com.explorash.adb"

    enum class LaunchResult { STARTED, NOT_INSTALLED, NO_LAUNCH_ACTIVITY, FAILED }

    @Suppress("DEPRECATION")
    fun isInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(PACKAGE_NAME, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    fun launchConsole(context: Context): LaunchResult {
        val packageManager = context.packageManager
        if (!isInstalled(context)) return LaunchResult.NOT_INSTALLED
        val packageLaunchIntent = packageManager.getLaunchIntentForPackage(PACKAGE_NAME)
            ?: return LaunchResult.NO_LAUNCH_ACTIVITY
        val target = packageLaunchIntent.component ?: return LaunchResult.NO_LAUNCH_ACTIVITY
        val explicitIntent = Intent(packageLaunchIntent).apply {
            component = target
            setPackage(PACKAGE_NAME)
        }
        return try {
            context.startActivity(explicitIntent)
            LaunchResult.STARTED
        } catch (_: ActivityNotFoundException) {
            LaunchResult.FAILED
        } catch (_: SecurityException) {
            LaunchResult.FAILED
        }
    }
}

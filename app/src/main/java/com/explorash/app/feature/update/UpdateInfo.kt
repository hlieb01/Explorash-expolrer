package com.explorash.app.feature.update

/** Metadata published by the update endpoint. */
data class UpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val changelog: String,
)

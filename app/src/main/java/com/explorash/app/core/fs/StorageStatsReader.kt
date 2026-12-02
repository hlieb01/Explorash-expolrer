package com.explorash.app.core.fs

import android.os.Environment
import android.os.StatFs

/** Values describe the primary shared-storage volume, not all physical device partitions. */
data class StorageUsage(
    val usedBytes: Long,
    val availableBytes: Long,
    val totalBytes: Long,
) {
    val usedFraction: Float
        get() = if (totalBytes > 0L) (usedBytes.toDouble() / totalBytes).toFloat().coerceIn(0f, 1f) else 0f
}

object StorageStatsReader {
    fun primarySharedStorage(): StorageUsage {
        val path = Environment.getExternalStorageDirectory().absolutePath
        val stat = StatFs(path)
        val total = stat.totalBytes.coerceAtLeast(0L)
        val available = stat.availableBytes.coerceIn(0L, total)
        return StorageUsage(
            usedBytes = (total - available).coerceAtLeast(0L),
            availableBytes = available,
            totalBytes = total,
        )
    }
}

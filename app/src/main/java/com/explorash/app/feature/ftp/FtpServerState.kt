package com.explorash.app.feature.ftp

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Ephemeral credentials are intentionally never persisted. */
data class FtpServerState(
    val running: Boolean = false,
    val address: String? = null,
    val username: String? = null,
    val password: String? = null,
    val error: String? = null,
)

object FtpServerStatus {
    private val mutableState = MutableStateFlow(FtpServerState())
    val state = mutableState.asStateFlow()

    internal fun update(value: FtpServerState) { mutableState.value = value }
    internal fun stopped(error: String? = null) { mutableState.value = FtpServerState(error = error) }
}

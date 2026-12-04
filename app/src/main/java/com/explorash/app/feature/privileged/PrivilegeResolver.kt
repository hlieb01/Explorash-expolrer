package com.explorash.app.feature.privileged

/**
 * Resolves the explicitly selected backend and reports its effective privilege level.
 * SUP_SYS_APP is deliberately not produced: it is reserved for a future system-app implementation.
 */
object PrivilegeResolver {
    /** Root is selected only by explicit opt-in; Shizuku remains the default independent of Root availability. */
    fun selectedBackend(rootOptIn: Boolean): BackendKind =
        if (rootOptIn) BackendKind.ROOT else BackendKind.SHIZUKU

    /** A selected but unavailable backend runs no operations; its process-level baseline is the app UID. */
    fun level(backend: BackendKind?, available: Boolean): PrivilegeLevel = when {
        backend == null -> PrivilegeLevel.STANDARD
        !available -> PrivilegeLevel.APP
        backend == BackendKind.SHIZUKU -> PrivilegeLevel.SHIZUKU_SHELL
        backend == BackendKind.ROOT -> PrivilegeLevel.ROOT
        else -> PrivilegeLevel.APP
    }
}

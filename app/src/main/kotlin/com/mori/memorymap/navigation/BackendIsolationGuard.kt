package com.mori.memorymap.navigation

/** Set only by debug emulator providers before Activity creation. A production entry cannot run inside a QA session. */
object BackendIsolationGuard {
    @Volatile var ownerEntryBlocked: Boolean = false
        internal set
}

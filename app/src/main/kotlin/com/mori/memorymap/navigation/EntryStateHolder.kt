package com.mori.memorymap.navigation

/**
 * In-memory UI state that must outlive a screen's composition but not its back-stack entry (UI12 D): a screen covered
 * by another entry leaves the composition, so `remember` state such as a list's scroll position is lost on Back.
 * Values are keyed by [BackStackEntry.id] plus a name, created on first use and dropped by [retain] when their entry
 * leaves the stack. Not saved: after process death or restoration the screen starts from its defaults.
 */
internal class EntryStateHolder {
    private val values = mutableMapOf<Long, MutableMap<String, Any>>()

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> get(entryId: Long, key: String, create: () -> T): T =
        values.getOrPut(entryId) { mutableMapOf() }.getOrPut(key, create) as T

    /** Keeps only the values of [live] entry ids. */
    fun retain(live: Set<Long>) {
        values.keys.retainAll(live)
    }

    fun clear() = values.clear()

    internal val entryIds: Set<Long> get() = values.keys
}

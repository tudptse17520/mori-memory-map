package com.mori.memorymap.navigation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mori.memorymap.feature.auth.DraftStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Root navigation state holder (Activity scope). Saves the route stack (names + stable arguments) and non-secret form
 * drafts in [saved], so configuration changes keep everything and process restoration returns to the same screen.
 * Protected routes require a live session on restoration and navigation. Each entry owns a [ViewModelStore]: popping the entry
 * clears it, which cancels that screen's work and drops late results. [trace] receives route names only (never
 * arguments or drafts); production passes nothing, the debug harness logs restoration and saves.
 */
class AppNavViewModel(
    private val saved: SavedStateHandle,
    private val sessionActive: () -> Boolean,
    private val trace: (String) -> Unit = {},
) : ViewModel() {
    private val mutable = MutableStateFlow(restore(sessionActive()))
    val state: StateFlow<AppNavState> = mutable.asStateFlow()
    private val stores = mutableMapOf<Long, ViewModelStore>()
    private val entryStates = EntryStateHolder()

    private fun restore(session: Boolean): AppNavState {
        val stored = saved.get<ArrayList<String>>(KEY_STACK)
        return AppNavigator.decode(stored, session).also { decoded ->
            trace("restore saved=${stored?.map(::routeName)} session=$session decoded=${decoded.stack.map { it.route }}")
        }
    }

    init {
        // A rejected restoration (no session, invalid stack) also drops the drafts of routes no longer shown.
        saved[KEY_STACK] = AppNavigator.encode(mutable.value)
        val liveRoutes = mutable.value.stack.mapTo(HashSet()) { it.route }
        saved.keys().filter { key -> key.startsWith(DRAFT) && AppRoute.entries.none { it in liveRoutes &&
            key.startsWith(draftPrefix(it)) } }.forEach { saved.remove<String>(it) }
    }

    fun navigate(from: AppRoute, to: AppRoute, clearStack: Boolean = false, argument: String? = null) =
        update(AppNavigator.navigate(mutable.value, from, to, clearStack, argument))

    fun back(from: AppRoute) {
        if (mutable.value.top.route == AppRoute.Login && from == AppRoute.Login) {
            pendingInvite.value?.let(::inviteOpened)
        }
        update(AppNavigator.back(mutable.value, from))
    }

    fun noticeShown(serial: Int) = update(AppNavigator.noticeShown(mutable.value, serial))

    internal val featureTourStep = saved.getStateFlow<Int?>("featureTourStep", null)
    internal fun featureTourStep(index: Int?) { saved["featureTourStep"] = index }

    val pendingInvite = saved.getStateFlow<String?>("pendingInvite", null)
    fun queueInvite(code: String) { saved["pendingInvite"] = code }
    fun inviteOpened(code: String) {
        if (pendingInvite.value == code) saved.set<String?>("pendingInvite", null)
    }

    fun storeFor(entry: BackStackEntry): ViewModelStore = stores.getOrPut(stateKey(entry)) { ViewModelStore() }

    /** UI state of [entry] named [key] (e.g. a list position), kept while the entry is on the stack ([EntryStateHolder]). */
    fun <T : Any> entryState(entry: BackStackEntry, key: String, create: () -> T): T =
        entryStates.get(stateKey(entry), key, create)

    /** Drafts of [route]; a route appears at most once on the stack, so the route name is a stable key. */
    fun drafts(route: AppRoute): DraftStore = object : DraftStore {
        override fun get(field: String): String? = saved.get<String>(draftKey(route, field))
        override fun set(field: String, value: String) {
            saved[draftKey(route, field)] = value
        }
    }

    fun checkSession() = update(mutable.value)

    private fun update(requested: AppNavState) {
        val old = mutable.value
        val new = if (requested.stack.any { it.route.requiresSession } && !sessionActive()) {
            requested.replaceAll(AppRoute.Onboarding, null)
        } else requested
        if (new == old) return
        mutable.value = new
        saved[KEY_STACK] = AppNavigator.encode(new)
        trace("save ${new.stack.map { it.route }}")
        val live = liveKeys(new.stack)
        stores.keys.filter { it !in live }.forEach { stores.remove(it)?.clear() }
        entryStates.retain(live)
        // The main tabs of a live Memory Map keep their drafts too: their screens stay alive while another tab shows.
        val liveRoutes = new.stack.mapTo(HashSet()) { it.route }
        if (new.stack.any { it.route == AppRoute.MemoryMap }) liveRoutes += MAIN_TABS
        old.stack.map { it.route }.filter { it !in liveRoutes }.forEach { route ->
            saved.keys().filter { it.startsWith(draftPrefix(route)) }.forEach { saved.remove<String>(it) }
        }
    }

    override fun onCleared() {
        stores.values.forEach { it.clear() }
        stores.clear()
        entryStates.clear()
    }

    companion object {
        /**
         * The key of an entry's ViewModels and UI state. A main tab other than the Map is keyed by its tab group and
         * route rather than its entry: leaving it for another tab pops its entry, yet its screen and state live on
         * while the group's Memory Map is on the stack (owner decision 2026-11-12, smooth tab switching).
         */
        internal fun stateKey(entry: BackStackEntry): Long {
            val group = entry.tabGroup
            return if (group == null || entry.route == AppRoute.MemoryMap) entry.id else tabKey(group, entry.route)
        }

        private fun tabKey(group: Long, route: AppRoute): Long = -(group * TAB_KEY_SPAN + route.ordinal + 1)

        /** Keys kept for [stack]: its entries, and every main tab of each Memory Map on it. */
        internal fun liveKeys(stack: List<BackStackEntry>): Set<Long> = buildSet {
            stack.forEach { add(stateKey(it)); add(it.id) }
            stack.filter { it.route == AppRoute.MemoryMap }.forEach { map ->
                (MAIN_TABS - AppRoute.MemoryMap).forEach { add(tabKey(map.id, it)) }
            }
        }

        private const val TAB_KEY_SPAN = 1_024L

        /** Factory for the Activity scope; [sessionActive] must come from the real session source. */
        fun factory(sessionActive: () -> Boolean, trace: (String) -> Unit = {}): ViewModelProvider.Factory =
            viewModelFactory { initializer { AppNavViewModel(createSavedStateHandle(), sessionActive, trace) } }

        private const val KEY_STACK = "nav.stack"
        private const val DRAFT = "draft."
        private fun draftPrefix(route: AppRoute) = "$DRAFT${route.name}."
        private fun routeName(saved: String) = saved.substringBefore('\u0000')
        private fun draftKey(route: AppRoute, field: String) = draftPrefix(route) + field
    }
}

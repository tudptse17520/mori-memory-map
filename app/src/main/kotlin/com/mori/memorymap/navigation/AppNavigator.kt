package com.mori.memorymap.navigation

import androidx.compose.runtime.Immutable

/**
 * One back-stack entry. [id] is unique for the process and keys per-entry state (ViewModels, saved drafts).
 * [argument] is the stable value a route declares in [AppRoute.argument] (null for the others).
 * [tabGroup]: for the four main tabs, the id of the Memory Map entry they belong to (the Map's own id for the Map).
 * Tabs of one group are kept alive together while that Map entry is on the stack (owner decision 2026-11-12).
 */
@Immutable
data class BackStackEntry(val route: AppRoute, val id: Long, val argument: String? = null, val tabGroup: Long? = null)

/**
 * The four main tabs (owner decision 2026-11-12: switching tabs must be smooth). Switching between them keeps a single
 * level above the Memory Map, so Back from any other tab returns to the Map, and their screens are kept alive.
 */
val MAIN_TABS: Set<AppRoute> = setOf(AppRoute.MemoryMap, AppRoute.Timeline, AppRoute.Friends, AppRoute.Profile)

/** The tab group an entry for [route] gets on [stack] (null when [route] is not a main tab or no Map is there). */
private fun groupFor(route: AppRoute, newId: Long, stack: List<BackStackEntry>): Long? = when {
    route == AppRoute.MemoryMap -> newId
    route in MAIN_TABS -> stack.firstOrNull { it.route == AppRoute.MemoryMap }?.id
    else -> null
}

/**
 * A request for a destination of the contract that is not built yet. [serial] keeps two equal requests distinct, so
 * each one is shown once; the host acknowledges it with [AppNavigator.noticeShown].
 */
@Immutable
data class UnavailableDestination(val route: AppRoute, val serial: Int)

@Immutable
data class AppNavState(
    val stack: List<BackStackEntry>,
    val unavailable: UnavailableDestination? = null,
    private val nextId: Long = stack.maxOfOrNull { it.id + 1 } ?: 0,
    private val serial: Int = 0,
) {
    init {
        require(stack.isNotEmpty())
    }

    val top: BackStackEntry get() = stack.last()

    internal fun push(route: AppRoute, argument: String?) =
        copy(stack = stack + BackStackEntry(route, nextId, argument, groupFor(route, nextId, stack)),
            nextId = nextId + 1)

    internal fun replaceAll(route: AppRoute, argument: String?) =
        copy(stack = listOf(BackStackEntry(route, nextId, argument, groupFor(route, nextId, emptyList()))),
            nextId = nextId + 1)

    internal fun popTo(index: Int) = copy(stack = stack.subList(0, index + 1))

    internal fun report(route: AppRoute) =
        copy(unavailable = UnavailableDestination(route, serial + 1), serial = serial + 1)
}

/**
 * Pure back-stack rules (no navigation dependency; see report UI02). Every navigation names the route it was issued
 * from: a request whose origin is no longer on top (second tap of a rapid double tap, a tap on the outgoing screen
 * during the transition, a late asynchronous result) is dropped, so routes are never duplicated or replayed.
 */
object AppNavigator {
    /** Separates a route name from its argument in the saved form (route names never contain it). */
    private const val ARGUMENT_SEPARATOR = '\u0000'

    fun start(): AppNavState = AppNavState(listOf(BackStackEntry(AppRoute.Onboarding, 0)))

    /**
     * [from] → [to]. A route already on the stack is returned to (no loop, no duplicate). [clearStack]: successful
     * authentication replaces the whole onboarding/auth stack so Back never returns to credentials.
     * A destination that is not built yet leaves the stack as it is and is reported through [AppNavState.unavailable].
     * A route that declares an [AppRoute.argument] is not entered without one.
     */
    fun navigate(
        state: AppNavState,
        from: AppRoute,
        to: AppRoute,
        clearStack: Boolean = false,
        argument: String? = null,
    ): AppNavState {
        val canSwitchArgument = to in setOf(AppRoute.Chat, AppRoute.GroupChat, AppRoute.MemoryDetail, AppRoute.SharedMemoryView)
        if (state.top.route != from || (from == to && (!canSwitchArgument || state.top.argument == argument))) return state
        if (!to.implemented) return state.report(to)
        if (to.argument != null && argument.isNullOrEmpty()) return state
        val entryArgument = if (to.argument != null) argument else null
        if (clearStack) return state.replaceAll(to, entryArgument)
        // A main tab from anywhere above the Memory Map: one level above the Map (or the Map itself), never a pile of
        // tabs. A tab already right above the Map is returned to as it is.
        val map = state.stack.indexOfFirst { it.route == AppRoute.MemoryMap }
        if (to in MAIN_TABS && map >= 0) {
            if (to == AppRoute.MemoryMap) return state.popTo(map)
            if (state.stack.getOrNull(map + 1)?.route == to) return state.popTo(map + 1)
            return state.popTo(map).push(to, entryArgument)
        }
        val existing = state.stack.indexOfLast { it.route == to }
        if (canSwitchArgument && existing >= 0 && state.stack[existing].argument != entryArgument) {
            return if (existing == 0) state.replaceAll(to, entryArgument)
            else state.popTo(existing - 1).push(to, entryArgument)
        }
        return if (existing >= 0) state.popTo(existing) else state.push(to, entryArgument)
    }

    /**
     * Back from [from] (ignored when [from] is not on top). A route with an [AppRoute.backTo] target returns to it when
     * it is on the stack (42:1295 → Login 42:1241); otherwise the top entry is popped. Only the root left: no change
     * (Back then belongs to the root screen / the system).
     */
    fun back(state: AppNavState, from: AppRoute): AppNavState {
        if (state.stack.size <= 1 || state.top.route != from) return state
        val target = from.backTo?.let { route -> state.stack.indexOfLast { it.route == route } } ?: -1
        return if (target >= 0) state.popTo(target) else state.copy(stack = state.stack.dropLast(1))
    }

    /**
     * Target of the "Cá nhân" tab. Figma links it to Profile 34:1487 only; a guest has no profile, so without a live
     * session the tab opens Login 42:1241 (UI05 technical addition), pushed above the Memory Map: Back returns there
     * and Register / Forgot password are reached from Login. Opening Login never creates or implies a session.
     */
    fun profileEntry(sessionActive: Boolean): AppRoute = if (sessionActive) AppRoute.Profile else AppRoute.Login

    internal fun afterAuthentication(newAccount: Boolean): AppRoute =
        if (newAccount) AppRoute.NewAccountIntroduction else AppRoute.MemoryMap

    fun noticeShown(state: AppNavState, serial: Int): AppNavState =
        if (state.unavailable?.serial == serial) state.copy(unavailable = null) else state

    /** Saved form: route name (+ argument) per entry; ids are regenerated on restore. Never contains secrets. */
    fun encode(state: AppNavState): ArrayList<String> = ArrayList(state.stack.map { entry ->
        if (entry.argument == null) entry.route.name else entry.route.name + ARGUMENT_SEPARATOR + entry.argument
    })

    /**
     * Restores a saved stack. Saved routes describe presentation only and never establish a session: when any
     * restored route [AppRoute.requiresSession] and [sessionActive] is false, the app starts over (Onboarding).
     * Unknown or unbuilt routes are dropped; duplicates or a missing required argument reject the whole stack.
     * A replacement root (e.g. Permission after registration) is valid; Onboarding need not be first.
     */
    fun decode(saved: List<String>?, sessionActive: Boolean = false): AppNavState {
        val entries = saved.orEmpty().mapNotNull { item ->
            val name = item.substringBefore(ARGUMENT_SEPARATOR)
            val argument = item.substringAfter(ARGUMENT_SEPARATOR, "").ifEmpty { null }
            AppRoute.entries.firstOrNull { it.name == name }?.takeIf { it.implemented }?.let { it to argument }
        }
        val routes = entries.map { it.first }
        if (routes.isEmpty() || routes.distinct().size != routes.size) return start()
        if (!sessionActive && routes.any { it.requiresSession }) return start()
        if (entries.any { (route, argument) -> route.argument != null && argument == null }) return start()
        val mapId = routes.indexOf(AppRoute.MemoryMap).takeIf { it >= 0 }?.toLong()
        return AppNavState(entries.mapIndexed { index, (route, argument) ->
            val group = mapId?.takeIf { route in MAIN_TABS && (route == AppRoute.MemoryMap || index > it) }
            BackStackEntry(route, index.toLong(), if (route.argument != null) argument else null, group)
        })
    }
}

package com.mori.memorymap.feature.live

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.friends.Friend
import com.mori.memorymap.feature.friends.FriendsRepository
import com.mori.memorymap.feature.friends.FriendsResult
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the map and the friend screens show of live location. */
@Immutable
data class LiveState(
    val friends: List<Friend> = emptyList(),
    val consents: List<LiveConsent> = emptyList(),
    val pins: List<LiveFriendPin> = emptyList(),
    /** The friend whose card is open on the map. */
    val selected: String? = null,
    /** The friend the camera follows. */
    val following: String? = null,
    /** Friends the camera follows by itself as soon as they start moving. */
    val autoFollow: Set<String> = emptySet(),
    /** A friend who just started moving (a short notice), with a serial so each start shows once. */
    val startedMoving: Pair<String, Int>? = null,
    /** The last consent change could not be saved (audit B7, 2026-11-18): shown until the next try. */
    val shareFailed: Boolean = false,
) {
    fun consentWith(friend: Friend): LiveConsent? = consents.firstOrNull { it.pairId == friend.pairId }
}

/**
 * Live location for the map and the friend screens (Mori+). Joins the friends (for names), the consents (live) and
 * the positions of friends shared both ways (live). [onSharingChanged] tells the app whether the user shares with
 * anyone, so the sending service runs only then.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveLocationViewModel(
    private val live: LiveLocationRepository,
    private val friendsRepository: FriendsRepository,
    private val onSharingChanged: (Boolean) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private val local = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = local.asStateFlow()
    private val previous = HashMap<String, LivePosition>()
    private var serial = 0

    init {
        viewModelScope.launch {
            (friendsRepository.overview() as? FriendsResult.Ok)?.value?.friends?.let { list -> local.update { it.copy(friends = list) } }
        }
        viewModelScope.launch {
            live.consents().collect { list ->
                local.update { it.copy(consents = list) }
                onSharingChanged(list.any { it.mine(clock()) })
            }
        }
        viewModelScope.launch {
            local.map { s -> s.consents.filter { it.mutual(clock()) }.map { it.pairId }.toSet() }.distinctUntilChanged()
                .flatMapLatest { pairs -> live.positions(pairs) }
                .collect { positions -> onPositions(positions) }
        }
    }

    private fun onPositions(positions: Map<String, LivePosition>) {
        val s = local.value
        var started: String? = null
        val pins = positions.values.map { p ->
            val moving = isMoving(p, previous[p.uid])
            val was = previous[p.uid]?.let { isMoving(it, null) } ?: false
            if (moving && !was) started = p.uid
            val name = s.friends.firstOrNull { it.uid == p.uid }?.name ?: "Mori"
            LiveFriendPin(p.uid, name, p.latitude, p.longitude, moving, p.speed, p.atMillis, friendHue(p.uid))
        }
        positions.values.forEach { previous[it.uid] = it }
        local.update { st ->
            val follow = st.following ?: started?.takeIf { it in st.autoFollow }
            st.copy(pins = pins, following = follow, startedMoving = started?.let { it to ++serial } ?: st.startedMoving)
        }
    }

    fun select(uid: String?) = local.update { it.copy(selected = uid) }
    fun follow(uid: String?) = local.update { it.copy(following = uid) }
    fun toggleAutoFollow(uid: String) = local.update { st ->
        st.copy(autoFollow = if (uid in st.autoFollow) st.autoFollow - uid else st.autoFollow + uid)
    }

    /** Agrees to share with [friend] for [span], or stops (null). */
    fun share(friend: Friend, span: LiveSpan?) {
        local.update { it.copy(shareFailed = false) }
        viewModelScope.launch {
            val saved = live.setConsent(friend.pairId, friend.uid, span?.let { liveUntil(it, clock(), ZoneId.systemDefault()) })
            local.update { it.copy(shareFailed = !saved) }
        }
    }
}

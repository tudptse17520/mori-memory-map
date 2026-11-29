package com.mori.memorymap.feature.friends

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.cloud.CloudFailure
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

enum class SafetyPage { CloseFriends, BlockedUsers, Block, Report, ReportContent }
enum class SafetyStep { Edit, Review, Done }
@Immutable
data class SafetyUiState(
    val loading: Boolean = true, val loaded: Boolean = false, val lists: SafetyLists = SafetyLists(), val friends: List<Friend> = emptyList(),
    val target: Friend? = null, val reportShareId: String? = null, val picked: Set<String> = emptySet(),
    val selectedBlocked: BlockedPerson? = null, val reason: ReportReason? = null,
    val step: SafetyStep = SafetyStep.Edit, val busy: Boolean = false, val failure: CloudFailure? = null,
)

class SafetyViewModel(
    val page: SafetyPage,
    private val safety: SocialSafetyRepository,
    private val friends: FriendsRepository,
    private val targetId: String? = null,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private val mutable = MutableStateFlow(SafetyUiState())
    val state: StateFlow<SafetyUiState> = mutable.asStateFlow()

    fun refresh() {
        if (mutable.value.busy || mutable.value.step == SafetyStep.Done) return
        mutable.update { it.copy(loading = true, failure = null) }
        viewModelScope.launch {
            val lists = safety.lists()
            val people = if (page == SafetyPage.BlockedUsers) FriendsResult.Ok(FriendsOverview()) else friends.overview()
            if (lists is FriendsResult.Ok && people is FriendsResult.Ok) {
                val overview = people.value
                val share = overview.received.firstOrNull { it.id == targetId }
                val pair = if (page == SafetyPage.ReportContent) share?.pairId else targetId
                val friend = overview.friends.firstOrNull { it.pairId == pair }
                mutable.update { it.copy(loading = false, loaded = true, lists = lists.value, friends = overview.friends,
                    picked = lists.value.close, target = friend, reportShareId = share?.id) }
            } else {
                mutable.update { it.copy(loading = false, failure = (lists as? FriendsResult.Failed)?.failure
                    ?: (people as? FriendsResult.Failed)?.failure ?: CloudFailure.Other) }
            }
        }
    }

    fun pick(uid: String) {
        val s = mutable.value
        if (s.busy || s.loading || s.step != SafetyStep.Edit || s.friends.none { it.uid == uid }) return
        mutable.update { it.copy(picked = if (uid in it.picked) it.picked - uid else it.picked + uid) }
    }
    fun reason(reason: ReportReason) {
        if (mutable.value.busy || mutable.value.step != SafetyStep.Edit) return
        mutable.update { it.copy(reason = reason) }
    }
    fun review() {
        if (mutable.value.busy || mutable.value.reason == null) return
        mutable.update { it.copy(step = SafetyStep.Review) }
    }
    fun selectBlocked(person: BlockedPerson) {
        if (!mutable.value.busy && person in mutable.value.lists.blocked) mutable.update { it.copy(selectedBlocked = person) }
    }
    fun cancelReview() {
        if (!mutable.value.busy) mutable.update { it.copy(step = SafetyStep.Edit, selectedBlocked = null, failure = null) }
    }

    fun submit() {
        val s = mutable.value
        if (s.busy || s.loading || !s.loaded || s.step == SafetyStep.Done) return
        if (page in setOf(SafetyPage.Block, SafetyPage.Report, SafetyPage.ReportContent) && s.target == null) return
        if (page in setOf(SafetyPage.Report, SafetyPage.ReportContent) && (s.step != SafetyStep.Review || s.reason == null)) return
        if (page == SafetyPage.BlockedUsers && s.selectedBlocked == null) return
        mutable.update { it.copy(busy = true, failure = null) }
        viewModelScope.launch {
            val result = when (page) {
                SafetyPage.CloseFriends -> safety.saveCloseFriends(s.picked.intersect(s.friends.map { it.uid }.toSet()))
                SafetyPage.BlockedUsers -> safety.unblock(checkNotNull(s.selectedBlocked).uid)
                SafetyPage.Block -> safety.block(checkNotNull(s.target))
                SafetyPage.Report, SafetyPage.ReportContent -> safety.report(checkNotNull(s.target).uid,
                    checkNotNull(s.reason), if (page == SafetyPage.ReportContent) s.reportShareId else null)
            }
            mutable.update {
                when (result) {
                    is FriendsResult.Failed -> it.copy(busy = false, failure = result.failure)
                    is FriendsResult.Ok -> if (page == SafetyPage.BlockedUsers) it.copy(busy = false,
                        selectedBlocked = null, lists = it.lists.copy(blocked = it.lists.blocked.filterNot { b -> b.uid == s.selectedBlocked?.uid }))
                        else it.copy(busy = false, step = SafetyStep.Done)
                }
            }
        }
    }
}

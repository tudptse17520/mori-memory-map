package com.mori.memorymap.feature.friends

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.MoriMotion

/** Figma 502:933/1000/1043/1067 and 530:775/795; actual server data, never the prototype's names. */
@Composable
internal fun SafetyScreen(vm: SafetyViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsState()
    LaunchedEffect(vm) { vm.refresh() }
    val title = stringResource(when (vm.page) {
        SafetyPage.CloseFriends -> R.string.safety_close_title
        SafetyPage.BlockedUsers -> R.string.safety_blocked_title
        SafetyPage.Block -> R.string.safety_block_title
        else -> R.string.safety_report_title
    })
    BackHandler(s.busy) { }
    val back = { if (!s.busy) { if (s.step == SafetyStep.Review || s.selectedBlocked != null) vm.cancelReview() else onBack() } }
    FriendsFrame(title, back, footer = { backdrop ->
        when {
            s.step == SafetyStep.Done -> Button(stringResource(R.string.safety_back), backdrop, onClick = onBack)
            s.loading -> Unit
            vm.page == SafetyPage.BlockedUsers && s.selectedBlocked == null ->
                Button(stringResource(R.string.safety_back_privacy), backdrop, onClick = onBack)
            else -> {
                val label = stringResource(when (vm.page) {
                    SafetyPage.CloseFriends -> R.string.safety_save_close
                    SafetyPage.BlockedUsers -> R.string.safety_unblock
                    SafetyPage.Block -> R.string.safety_block_action
                    else -> if (s.step == SafetyStep.Review) R.string.safety_send_report else R.string.safety_review_report
                })
                val targetReady = vm.page in setOf(SafetyPage.CloseFriends, SafetyPage.BlockedUsers) || s.target != null
                val enabled = !s.busy && s.failure == null && targetReady && (vm.page !in
                    setOf(SafetyPage.Report, SafetyPage.ReportContent) || s.reason != null)
                Button(if (s.busy) stringResource(R.string.safety_saving) else label, backdrop, enabled = enabled,
                    onClick = { if (vm.page in setOf(SafetyPage.Report, SafetyPage.ReportContent) && s.step == SafetyStep.Edit)
                        vm.review() else vm.submit() })
                Button(stringResource(R.string.friends_cancel), backdrop, primary = false, enabled = !s.busy, onClick = back)
            }
        }
    }) { backdrop ->
        // One page per step: Loading → Edit → Review → Done (or the blocked person picked), moved with the shared
        // smart-animate fade and a short rise so a step change reads as progress, not a jump.
        val page = when {
            s.loading -> 0
            s.step == SafetyStep.Done -> 3
            s.step == SafetyStep.Review || s.selectedBlocked != null -> 2
            else -> 1
        }
        AnimatedContent(page, Modifier.fillMaxWidth(), transitionSpec = {
            val rise = if (targetState > initialState) 1 else -1
            (fadeIn(MoriMotion.smartAnimate()) + slideInVertically(MoriMotion.smartAnimate()) { it / 12 * rise })
                .togetherWith(fadeOut(tween(MoriMotion.QUICK_MILLIS)))
                .using(SizeTransform(clip = false))
        }, label = "safetyStep") { shown ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (shown == 0) Secondary(stringResource(R.string.safety_loading)) else SafetyStepContent(s, vm, backdrop)
            }
        }
        s.failure?.let {
            Status(stringResource(friendsFailureText(it)))
            Button(stringResource(R.string.safety_retry), backdrop, primary = false, enabled = !s.busy) {
                if (!s.loaded) vm.refresh()
                else vm.submit()
            }
        }
    }
}

/** The content of one step; every success shown here was acknowledged by the server. */
@Composable
private fun SafetyStepContent(s: SafetyUiState, vm: SafetyViewModel, backdrop: CoreBackdropHandle) {
    when {
        s.step == SafetyStep.Done -> {
            DoneBadge()
            Heading(stringResource(when (vm.page) {
                SafetyPage.CloseFriends -> R.string.safety_close_saved
                SafetyPage.Block -> R.string.safety_block_done
                else -> R.string.safety_report_sent
            }))
            // Each finished step says what it changed: a report's review, the close list's privacy, a block's effect.
            Secondary(stringResource(when (vm.page) {
                SafetyPage.Report, SafetyPage.ReportContent -> R.string.safety_report_sent_body
                SafetyPage.CloseFriends -> R.string.safety_close_body
                else -> R.string.safety_no_private_delete
            }))
        }
        vm.page == SafetyPage.CloseFriends -> {
            Heading(stringResource(R.string.safety_close_heading))
            Secondary(stringResource(R.string.safety_close_body))
            if (s.friends.isEmpty()) Secondary(stringResource(R.string.safety_no_friends))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (friend in s.friends) ChoiceRow(friend.name, friend.uid in s.picked, ChoiceMark.Check, backdrop,
                    enabled = !s.busy, leading = { Initial(friend.name) }) { vm.pick(friend.uid) }
            }
        }
        vm.page == SafetyPage.BlockedUsers -> {
            val person = s.selectedBlocked
            Heading(stringResource(if (person == null) R.string.safety_blocked_heading else R.string.safety_unblock_heading))
            Secondary(stringResource(R.string.safety_unblock_body))
            if (person != null) PersonLine(person.name ?: stringResource(R.string.safety_anonymous), backdrop)
            else {
                if (s.lists.blocked.isEmpty()) Secondary(stringResource(R.string.safety_blocked_empty))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (blocked in s.lists.blocked) {
                        val name = blocked.name ?: stringResource(R.string.safety_anonymous)
                        PersonActionRow(name, stringResource(R.string.safety_unblock), backdrop) { vm.selectBlocked(blocked) }
                    }
                }
            }
        }
        s.target == null -> Secondary(stringResource(R.string.friends_not_friends))
        vm.page == SafetyPage.Block -> {
            Heading(stringResource(R.string.safety_block_heading, s.target.name))
            PersonLine(s.target.name, backdrop)
            InfoCard(stringResource(R.string.safety_stop_contact), stringResource(R.string.safety_stop_contact_body), backdrop)
            InfoCard(stringResource(R.string.safety_protected), stringResource(R.string.safety_no_private_delete), backdrop)
        }
        else -> {
            val review = s.step == SafetyStep.Review
            Heading(stringResource(if (review) R.string.safety_review_report else R.string.safety_report_heading))
            Secondary(stringResource(R.string.safety_report_body))
            PersonLine(s.target.name, backdrop)
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (reason in ReportReason.entries.filter { it != ReportReason.Other }) {
                    // In review only the chosen reason stays, still drawn as chosen (not as a disabled button).
                    if (review && s.reason != reason) continue
                    ChoiceRow(stringResource(reportReasonLabel(reason)), s.reason == reason, ChoiceMark.Radio, backdrop,
                        enabled = !s.busy && !review) { vm.reason(reason) }
                }
            }
        }
    }
}

private fun reportReasonLabel(reason: ReportReason): Int = when (reason) {
    ReportReason.Harassment -> R.string.safety_reason_harassment
    ReportReason.Inappropriate -> R.string.safety_reason_inappropriate
    ReportReason.Spam -> R.string.safety_reason_spam
    ReportReason.Other -> R.string.safety_reason_other
}

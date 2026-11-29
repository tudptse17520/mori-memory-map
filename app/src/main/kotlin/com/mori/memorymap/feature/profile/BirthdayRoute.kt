package com.mori.memorymap.feature.profile

import com.mori.memorymap.designsystem.MoriMotion
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import com.mori.memorymap.designsystem.moriPress
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.common.MoriInfoCard
import com.mori.memorymap.feature.common.MoriInfoPage
import com.mori.memorymap.feature.common.MoriPageAction
import com.mori.memorymap.feature.common.MoriPageCaption
import com.mori.memorymap.feature.common.MoriPageCard
import com.mori.memorymap.feature.common.MoriPageHeading
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


private const val DEFAULT_YEAR = 2000

/** Days in [month] of [year] (29 February only in a leap year); 31 for an unset month. Pure. */
fun daysIn(month: Int, year: Int): Int =
    if (month in 1..12) java.time.YearMonth.of(if (year in 1..9999) year else 2000, month).lengthOfMonth() else 31

enum class BirthdayPage { Overview, Picker, Problem, Saving, Success, Failure, Privacy }

@Immutable
data class BirthdayUiState(val page: BirthdayPage, val day: Int, val month: Int, val year: Int, val problem: BirthdayProblem? = null)

/** Birthday 485:203, 488:277…488:459. The saved value changes only when "Lưu ngày sinh" succeeded. */
class BirthdayViewModel(
    private val store: ProfileExtrasStore,
    private val today: () -> LocalDate = LocalDate::now,
    private val work: CoroutineDispatcher = Dispatchers.IO,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private val mutable = MutableStateFlow(BirthdayUiState(BirthdayPage.Overview, 0, 0, 0))
    val state: StateFlow<BirthdayUiState> = mutable.asStateFlow()
    val saved: StateFlow<Birthday?> = store.birthday

    /** Friends see the day and month (owner 2026-11-16); never the year. */
    val friends: StateFlow<Boolean> = store.birthdayFriends

    fun edit() {
        // The wheels open on the saved date, or on 1 January 2000 to turn from (UI21: no "—" to step away from).
        val value = saved.value
        mutable.value = BirthdayUiState(BirthdayPage.Picker, value?.day ?: 1, value?.month ?: 1, value?.year ?: DEFAULT_YEAR)
    }

    fun setDay(day: Int) = update { it.copy(day = day.coerceIn(1, daysIn(it.month, it.year))) }
    fun setMonth(month: Int) = update { it.copy(month = month, day = it.day.coerceIn(1, daysIn(month, it.year))) }
    fun setYear(year: Int) = update { it.copy(year = year, day = it.day.coerceIn(1, daysIn(it.month, year))) }

    fun setFriends(on: Boolean) {
        viewModelScope.launch { withContext(work) { store.setBirthdayFriends(on) } }
    }

    fun day(delta: Int) = update { it.copy(day = stepDay(it.day, delta)) }
    fun month(delta: Int) = update { it.copy(month = stepMonth(it.month, delta)) }
    fun year(delta: Int) = update { it.copy(year = stepYear(it.year, delta, today().year)) }
    private fun update(edit: (BirthdayUiState) -> BirthdayUiState) { mutable.value = edit(mutable.value) }

    fun backToPicker() = update { it.copy(page = BirthdayPage.Picker, problem = null) }
    fun overview() = update { it.copy(page = BirthdayPage.Overview, problem = null) }
    fun privacy() = update { it.copy(page = BirthdayPage.Privacy) }

    fun save() {
        val current = mutable.value
        if (current.page == BirthdayPage.Saving) return
        val problem = birthdayProblem(current.day, current.month, current.year, today())
        if (problem != null) {
            mutable.value = current.copy(page = BirthdayPage.Problem, problem = problem)
            return
        }
        mutable.value = current.copy(page = BirthdayPage.Saving)
        viewModelScope.launch {
            val ok = withContext(work) { store.saveBirthday(Birthday(current.day, current.month, current.year)) }
            update { it.copy(page = if (ok) BirthdayPage.Success else BirthdayPage.Failure) }
        }
    }
}

@Composable
internal fun BirthdayRoute(vm: BirthdayViewModel, onBack: () -> Unit, onPrivacy: () -> Unit) {
    val state by vm.state.collectAsState()
    val saved by vm.saved.collectAsState()
    val friends by vm.friends.collectAsState()
    val title = stringResource(R.string.birthday_title)
    val cancel = MoriPageAction(stringResource(R.string.birthday_cancel), vm::overview)
    BackHandler(state.page != BirthdayPage.Overview, vm::overview)
    when (state.page) {
        BirthdayPage.Overview -> {
            val value = saved
            if (value == null) MoriInfoPage(title, onBack,
                primary = MoriPageAction(stringResource(R.string.birthday_add), vm::edit),
                secondary = MoriPageAction(stringResource(R.string.birthday_later), onBack)) { backdrop ->
                MoriPageHeading(stringResource(R.string.birthday_special))
                MoriInfoCard(R.string.birthday_empty_1, R.string.birthday_empty_1_body, backdrop)
            } else MoriInfoPage(title, onBack,
                primary = MoriPageAction(stringResource(R.string.birthday_edit), vm::edit),
                secondary = MoriPageAction(stringResource(R.string.birthday_to_edit_profile), onBack)) { backdrop ->
                MoriPageHeading(stringResource(R.string.birthday_saved_heading))
                MoriInfoCard(stringResource(R.string.birthday_value, value.day, value.month, value.year),
                    stringResource(if (friends) R.string.birthday_friends_option else R.string.birthday_only_me), backdrop)
                MoriInfoCard(R.string.birthday_privacy, if (friends) R.string.birthday_privacy_friends_body else R.string.birthday_privacy_body, backdrop)
                com.mori.memorymap.feature.common.MoriPageLink(stringResource(R.string.birthday_who), vm::privacy)
            }
        }
        BirthdayPage.Picker -> MoriInfoPage(title, vm::overview,
            primary = MoriPageAction(stringResource(R.string.birthday_save), vm::save), secondary = cancel) { backdrop ->
            MoriPageHeading(stringResource(if (saved == null) R.string.birthday_intro else R.string.birthday_edit_intro))
            BirthdayWheels(state, backdrop, vm::setDay, vm::setMonth, vm::setYear)
            MoriPageCaption(stringResource(R.string.birthday_wheel_hint))
            MoriInfoCard(R.string.birthday_year_private_title, R.string.birthday_year_private, backdrop)
        }
        BirthdayPage.Problem -> {
            val (heading, card, body, action) = when (state.problem) {
                BirthdayProblem.Leap -> listOf(R.string.birthday_leap_heading, R.string.birthday_leap_1, R.string.birthday_leap_1_body, R.string.birthday_pick_year)
                BirthdayProblem.Invalid -> listOf(R.string.birthday_invalid_heading, R.string.birthday_invalid_1, R.string.birthday_invalid_1_body, R.string.birthday_fix)
                BirthdayProblem.Future -> listOf(R.string.birthday_future_heading, R.string.birthday_future_1, R.string.birthday_future_1_body, R.string.birthday_fix)
                else -> listOf(R.string.birthday_missing_heading, R.string.birthday_missing_1, R.string.birthday_missing_1_body, R.string.birthday_keep_choosing)
            }
            MoriInfoPage(title, vm::backToPicker, primary = MoriPageAction(stringResource(action), vm::backToPicker), secondary = cancel) { backdrop ->
                MoriPageHeading(stringResource(heading))
                MoriInfoCard(card, body, backdrop)
            }
        }
        BirthdayPage.Saving -> MoriInfoPage(title, vm::overview) { backdrop ->
            MoriPageHeading(stringResource(R.string.birthday_saving_heading))
            MoriInfoCard(R.string.birthday_saving_1, R.string.birthday_saving_1_body, backdrop)
        }
        BirthdayPage.Success -> MoriInfoPage(title, onBack,
            primary = MoriPageAction(stringResource(R.string.birthday_to_edit_profile), onBack),
            secondary = MoriPageAction(stringResource(R.string.birthday_view_privacy), onPrivacy)) { backdrop ->
            MoriPageHeading(stringResource(R.string.birthday_success_heading))
            MoriInfoCard(R.string.birthday_special, R.string.birthday_success_body, backdrop)
        }
        BirthdayPage.Failure -> MoriInfoPage(title, vm::backToPicker,
            primary = MoriPageAction(stringResource(R.string.birthday_retry), vm::save), secondary = cancel) { backdrop ->
            MoriPageHeading(stringResource(R.string.birthday_failure_heading))
            MoriInfoCard(R.string.birthday_failure_1, R.string.birthday_failure_1_body, backdrop)
        }
        BirthdayPage.Privacy -> MoriInfoPage(stringResource(R.string.birthday_who), vm::overview,
            primary = MoriPageAction(stringResource(R.string.birthday_privacy_ok), vm::overview)) { backdrop ->
            MoriPageHeading(stringResource(R.string.birthday_privacy_heading))
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AudienceChoice(R.string.birthday_only_me_title, R.string.birthday_privacy_only_me, !friends, backdrop) { vm.setFriends(false) }
                AudienceChoice(R.string.birthday_friends_option, R.string.birthday_privacy_friends_body, friends, backdrop) { vm.setFriends(true) }
            }
        }
    }
}

/** Day, month and year as three wheels on one card; the day wheel follows the month (29 February only in leap years). */
@Composable
private fun BirthdayWheels(state: BirthdayUiState, backdrop: CoreBackdropHandle, onDay: (Int) -> Unit, onMonth: (Int) -> Unit,
    onYear: (Int) -> Unit) {
    val thisYear = remember { java.time.LocalDate.now().year }
    val years = remember(thisYear) { (thisYear downTo 1920).toList() }
    val days = daysIn(state.month, state.year)
    MoriPageCard(backdrop) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.mori.memorymap.designsystem.MoriWheelPicker((1..days).map { it.toString() }, state.day - 1, { onDay(it + 1) },
                stringResource(R.string.birthday_day), Modifier.weight(1f))
            val months = (1..12).map { stringResource(R.string.birthday_month_short, it) }
            com.mori.memorymap.designsystem.MoriWheelPicker(months, state.month - 1, { onMonth(it + 1) },
                stringResource(R.string.birthday_month), Modifier.weight(1.4f))
            com.mori.memorymap.designsystem.MoriWheelPicker(years.map { it.toString() }, years.indexOf(state.year).coerceAtLeast(0),
                { onYear(years[it]) }, stringResource(R.string.birthday_year), Modifier.weight(1.3f))
        }
    }
}

/** One choice of who sees the birthday: a card that is a radio button; the chosen one has the warm border and a tick. */
@Composable
private fun AudienceChoice(title: Int, body: Int, chosen: Boolean, backdrop: CoreBackdropHandle, onPick: () -> Unit) {
    val border by animateColorAsState(if (chosen) MoriColorPrimitives.warm else androidx.compose.ui.graphics.Color.Transparent,
        MoriMotion.stiff(), label = "choice")
    val interaction = remember { MutableInteractionSource() }
    MoriPageCard(backdrop, Modifier.moriPress(interaction)
        .border(2.dp, border, androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
        .selectable(chosen, interaction, indication = null, role = Role.RadioButton, onClick = onPick)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(title), color = MoriColorPrimitives.globalText, style = MoriTypography.body)
                Text(stringResource(body), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
            }
            androidx.compose.animation.AnimatedVisibility(chosen,
                enter = androidx.compose.animation.scaleIn(MoriMotion.stiff()) + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.scaleOut() + androidx.compose.animation.fadeOut()) {
                Box(Modifier.size(24.dp).background(MoriColorPrimitives.warm, CircleShape), contentAlignment = Alignment.Center) {
                    Text("\u2713", color = androidx.compose.ui.graphics.Color.White, style = MoriTypography.caption)
                }
            }
        }
    }
}

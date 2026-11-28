package com.mori.memorymap.feature.streak

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.feature.common.MoriInfoCard
import com.mori.memorymap.feature.common.MoriInfoPage
import com.mori.memorymap.feature.common.MoriPageAction
import com.mori.memorymap.feature.common.MoriPageCaption
import com.mori.memorymap.feature.common.MoriPageCard
import com.mori.memorymap.feature.common.MoriPageHeading
import com.mori.memorymap.feature.common.MoriPageLink
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography

/** Details and rules 449:4663. */
@Composable
internal fun StreakRulesPage(onBack: () -> Unit, onCalendar: () -> Unit, onWhy: () -> Unit) {
    MoriInfoPage(stringResource(R.string.streak_title), onBack, onCalendar = onCalendar,
        primary = MoriPageAction(stringResource(R.string.streak_rules_why), onWhy),
        secondary = MoriPageAction(stringResource(R.string.streak_action_back), onBack)) { backdrop ->
        MoriPageCaption(stringResource(R.string.streak_personal))
        MoriPageHeading(stringResource(R.string.streak_rules_heading))
        MoriInfoCard(R.string.streak_rules_1, R.string.streak_rules_1_body, backdrop)
        MoriInfoCard(R.string.streak_rules_2, R.string.streak_rules_2_body, backdrop)
        MoriInfoCard(R.string.streak_rules_3, R.string.streak_rules_3_body, backdrop)
    }
}

/** Not counted 449:4690. */
@Composable
internal fun StreakNotCountedPage(onBack: () -> Unit, onCalendar: () -> Unit, onCapture: () -> Unit) {
    MoriInfoPage(stringResource(R.string.streak_title), onBack, onCalendar = onCalendar,
        primary = MoriPageAction(stringResource(R.string.streak_action_capture), onCapture),
        secondary = MoriPageAction(stringResource(R.string.streak_action_rules), onBack)) { backdrop ->
        MoriPageCaption(stringResource(R.string.streak_personal))
        MoriPageHeading(stringResource(R.string.streak_not_heading))
        MoriInfoCard(R.string.streak_not_1, R.string.streak_not_1_body, backdrop)
        MoriInfoCard(R.string.streak_not_2, R.string.streak_not_2_body, backdrop)
        MoriInfoCard(R.string.streak_not_3, R.string.streak_not_3_body, backdrop)
    }
}

/**
 * Recovery 449:4768, working (owner 2026-11-16): one recovery per milestone reached; yesterday can be restored today
 * only. With a recovery and a day to restore, the main action restores it; otherwise it says how many are left.
 */
@Composable
internal fun StreakRecoveryPage(onBack: () -> Unit, onCapture: () -> Unit, recovery: StreakRecovery? = null, onRecover: () -> Unit = {}) {
    val missed = recovery?.missedDay
    MoriInfoPage(stringResource(R.string.streak_title), onBack,
        primary = if (recovery?.canRecover == true && missed != null)
            MoriPageAction(stringResource(R.string.streak_recover_day, missed.dayOfMonth, missed.monthValue), onRecover)
        else MoriPageAction(stringResource(R.string.streak_action_capture), onCapture),
        secondary = MoriPageAction(stringResource(R.string.streak_action_back), onBack)) { backdrop ->
        MoriPageCaption(stringResource(R.string.streak_personal))
        MoriPageHeading(stringResource(R.string.streak_recovery_heading))
        MoriInfoCard(stringResource(R.string.streak_recovery_count_title, recovery?.available ?: 0),
            stringResource(R.string.streak_recovery_count_body, recovery?.earned ?: 0, recovery?.used ?: 0), backdrop)
        MoriInfoCard(stringResource(R.string.streak_recovery_rule_title), stringResource(when {
            recovery?.canRecover == true -> R.string.streak_recovery_now
            missed != null -> R.string.streak_recovery_none_left
            else -> R.string.streak_recovery_nothing
        }), backdrop)
    }
}

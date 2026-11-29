package com.mori.memorymap.feature.plus

import com.mori.memorymap.feature.onboarding.guideAnchor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.EntranceStyle
import com.mori.memorymap.designsystem.MoriEntranceHost
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.moriEntrance
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.countdown
import com.mori.memorymap.feature.memory.sealed
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * "Viên nang thời gian" (Mori+): every capsule, those still asleep first (soonest to open first; a place capsule after
 * the dated ones), then those opened. Each opens its memory (where a ready one plays its opening). Still: nothing moves
 * after the entrance.
 */
@Composable
internal fun CapsuleShelfScreen(repository: MemoryRepository, onOpen: (Memory) -> Unit, onBack: () -> Unit) {
    val all by repository.memories.collectAsState()
    val now = remember { System.currentTimeMillis() }
    val sleeping = all.orEmpty().filter { it.sealed }.sortedBy { it.capsule?.opensAtMillis ?: Long.MAX_VALUE }
    val opened = all.orEmpty().filter { it.capsule?.openedAtMillis != null }.sortedByDescending { it.capsule?.openedAtMillis }
    val format = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy") }
    MoriEntranceHost {
        Box(Modifier.fillMaxSize().background(CapsuleNight)) {
            StarField()
            Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val back = stringResource(R.string.detail_back)
                    Box(Modifier.size(44.dp).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = back },
                        contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.detail_icon_back), null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(Color.White))
                    }
                    Text(stringResource(R.string.capsule_seal_title), Modifier.weight(1f).semantics { heading() }, color = Color.White,
                        style = MoriTypography.title)
                }
                if (sleeping.isEmpty() && opened.isEmpty()) {
                    Canvas(Modifier.fillMaxWidth().padding(top = 24.dp).size(180.dp).moriEntrance(EntranceStyle.Pop)) {
                        drawCapsule(size.height * 0.95f, swirl = 1f, glow = 0.3f, seal = 0f)
                    }
                    Text(stringResource(R.string.capsule_shelf_empty), Modifier.padding(16.dp), color = Color(0xCCFFFFFF),
                        style = MoriTypography.secondary)
                }
                if (sleeping.isNotEmpty()) Section(stringResource(R.string.capsule_shelf_sleeping))
                sleeping.forEach { memory ->
                    val capsule = memory.capsule!!
                    val line = capsule.opensAtMillis?.let {
                        val days = countdown(now, it).days.toInt()
                        pluralStringResource(R.plurals.capsule_days_left, days, days)
                    } ?: stringResource(R.string.capsule_return_to, memory.placeName ?: stringResource(R.string.capsule_this_place))
                    ShelfRow(stringResource(R.string.capsule_sleeping), line, glow = 0.4f, onClick = { onOpen(memory) })
                }
                if (opened.isNotEmpty()) Section(stringResource(R.string.capsule_shelf_opened))
                opened.forEach { memory ->
                    val day = format.format(Instant.ofEpochMilli(memory.capsule!!.openedAtMillis!!).atZone(ZoneId.systemDefault()))
                    ShelfRow(memory.title ?: stringResource(R.string.timeline_untitled), day, glow = 0f, seal = 0f, onClick = { onOpen(memory) })
                }
            }
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, Modifier.padding(top = 10.dp, start = 4.dp).semantics { heading() }, color = Color(0xFFFFD27A),
        style = MoriTypography.caption, fontWeight = FontWeight.Bold)
}

@Composable
private fun ShelfRow(title: String, line: String, glow: Float, seal: Float = 1f, onClick: () -> Unit) {
    Row(Modifier.moriEntrance(EntranceStyle.Slide).fillMaxWidth().guideAnchor(title, body = line).clip(RoundedCornerShape(20.dp)).background(Color(0x1FFFFFFF))
        .clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(Modifier.size(44.dp, 64.dp)) { drawCapsule(size.height * 0.95f, swirl = 1.3f, glow = glow, seal = seal) }
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, style = MoriTypography.body, fontWeight = FontWeight.SemiBold)
            Text(line, color = Color(0xB3FFFFFF), style = MoriTypography.caption)
        }
    }
}

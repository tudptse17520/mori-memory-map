package com.mori.memorymap.feature.journey

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.memory.Audience
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The journey controls: the switch, who sees the road, a pause, and deleting the history. */
@Immutable
data class JourneyUi(
    val choice: JourneyChoice = JourneyChoice(),
    val map: JourneyMapState = JourneyMapState(),
    /** Location "all the time": recording comes back after a reboot. */
    val always: Boolean = false,
    val days: Int = 0,
    val deleting: Boolean = false,
    val deleted: Boolean = false,
)

class JourneyViewModel internal constructor(context: Context) : ViewModel() {
    private val context = context.applicationContext
    private val settings = JourneySettings.of(context)
    private val store = JourneyStore.of(context)
    private val extra = MutableStateFlow(Triple(JourneyService.always(context), 0, false to false))

    val state: StateFlow<JourneyUi> = combine(settings.flow, JourneyFeed.of(context).state, extra) { choice, map, more ->
        JourneyUi(choice, map, more.first, more.second, more.third.first, more.third.second)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), JourneyUi(settings.value))

    init { refresh() }

    /** Permissions or files may have changed (back from the system settings, a day recorded). */
    fun refresh() {
        viewModelScope.launch {
            val days = withContext(Dispatchers.IO) { store.days().size }
            extra.value = extra.value.copy(first = JourneyService.always(context), second = days)
        }
    }

    fun disclosed() = settings.update { it.copy(disclosed = true) }

    /** Turn recording on (after the explanation and the grants) or off. */
    fun setRecording(on: Boolean) {
        settings.update { it.copy(recording = on, pausedUntil = 0L) }
        if (on) JourneyService.ensure(context) else JourneyService.stopNow(context)
        JourneyUploader.of(context).poke(force = !on)
    }

    fun pause() {
        settings.update { it.copy(pausedUntil = System.currentTimeMillis() + JourneyService.PAUSE_MILLIS) }
        JourneyService.stopNow(context)
    }

    fun resume() {
        settings.update { it.copy(pausedUntil = 0L) }
        JourneyService.ensure(context)
    }

    fun setAudience(audience: Audience) {
        if (settings.value.audience == audience) return
        settings.update { it.copy(audience = audience) }
        JourneyUploader.of(context).audienceChanged()
    }

    /** "Xóa lịch sử hành trình": this device and the cloud. */
    fun deleteAll() {
        if (extra.value.third.first) return
        extra.value = extra.value.copy(third = true to false)
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.deleteAll() }
            val cloud = JourneyUploader.of(context).deleteCloud()
            extra.value = extra.value.copy(second = 0, third = false to cloud)
        }
    }

    fun deletedSeen() { extra.value = extra.value.copy(third = extra.value.third.first to false) }
}

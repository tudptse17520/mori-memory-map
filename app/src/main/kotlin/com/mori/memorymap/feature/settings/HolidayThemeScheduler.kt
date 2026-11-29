package com.mori.memorymap.feature.settings

import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Automatic seasonal decoration. No stored override, picker, preview, account, or network operation. */
class HolidayThemeScheduler(
    private val resolver: HolidayThemeResolver = HolidayThemeResolver(IcuLunarCalendarSource()),
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val locale: () -> Locale = Locale::getDefault,
) {
    private val current = MutableStateFlow(HolidayTheme.None)
    val theme: StateFlow<HolidayTheme> = current.asStateFlow()

    /** Host calls on resume and every minute while visible; date/zone changes need no interaction or restart. */
    fun refresh() { current.value = resolver.current(zone(), locale()) }
}

package com.mori.memorymap.feature.memory

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import com.mori.memorymap.R

@Composable
internal fun placeLabel(detail: String?, area: String?): String =
    detail?.takeIf { it.isNotBlank() }  // owner 2026-12-03: the exact address alone, no "Gần"
        ?: area?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.place_address_unavailable)

@Composable
internal fun placeLabel(lookup: PlaceLookup): String = when (lookup) {
    PlaceLookup.Unavailable -> stringResource(R.string.place_address_unavailable)
    PlaceLookup.Searching -> stringResource(R.string.place_address_searching)
    PlaceLookup.Disabled -> stringResource(R.string.place_address_turn_on)
    is PlaceLookup.Found -> placeLabel(lookup.address.detail, lookup.address.name)
}

/**
 * Owner 2026-12-03 ("vẫn chưa tìm được địa chỉ"): when place names are off (or never answered), a located memory has no
 * address only because none was asked. Says so, and a tap shows the one-time question again; nothing turns on by itself.
 */
@Composable
internal fun placeNamesOff(): Boolean {
    val control = LocalPlaceNameControl.current ?: return false
    val consent by control.consent.collectAsState()
    return consent != PlaceNameConsent.Allowed
}

internal fun androidx.compose.ui.Modifier.askPlaceNames(control: PlaceNameControl?, off: Boolean): androidx.compose.ui.Modifier =
    if (off && control != null) clickable(role = androidx.compose.ui.semantics.Role.Button) { control.ask() } else this

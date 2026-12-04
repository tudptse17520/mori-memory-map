package com.mori.memorymap.feature.stats

import com.mori.memorymap.designsystem.MoriBottomSheet
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.cloud.CloudServices
import com.mori.memorymap.feature.common.MoriPageCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * "Tỉnh thành" (owner decision 2026-11-15): where the person lives, optional, chosen in Edit profile and sent to
 * signals/{uid} for Mori Admin. Remembered on the device so the row shows the choice. "Bạn biết Mori từ" was removed
 * (owner 2026-11-16): nothing asks it any more, and the next save deletes a source sent before.
 */
object Origin {
    /** The 34 provinces and cities after the 2025 merger, then abroad. */
    val PROVINCES = listOf(
        "TP. Hồ Chí Minh", "Hà Nội", "Hải Phòng", "Đà Nẵng", "Cần Thơ", "Huế",
        "An Giang", "Bắc Ninh", "Cà Mau", "Cao Bằng", "Đắk Lắk", "Điện Biên", "Đồng Nai", "Đồng Tháp", "Gia Lai", "Hà Tĩnh",
        "Hưng Yên", "Khánh Hòa", "Lai Châu", "Lâm Đồng", "Lạng Sơn", "Lào Cai", "Nghệ An", "Ninh Bình", "Phú Thọ", "Quảng Ngãi",
        "Quảng Ninh", "Quảng Trị", "Sơn La", "Tây Ninh", "Thái Nguyên", "Thanh Hóa", "Tuyên Quang", "Vĩnh Long", "Nước ngoài",
    )

    private fun prefs(context: Context) = context.getSharedPreferences("mori-origin", Context.MODE_PRIVATE)
    fun province(context: Context): String? = prefs(context).getString("province", null)

    /** Saves on the device, then on signals/{uid}; false when it could not reach the cloud (the row keeps the choice). */
    suspend fun save(context: Context, province: String?): Boolean {
        prefs(context).edit().putString("province", province).remove("source").apply()
        val friends = runCatching { CloudServices.of(context).friends }.getOrNull() ?: return false
        return friends.writeOrigin(province, null) is com.mori.memorymap.feature.friends.FriendsResult.Ok
    }
}

/** The province row in Edit profile; it opens a short list. */
@Composable
internal fun OriginRows(backdrop: CoreBackdropHandle,
    /** Owner 2026-12-03 (Edit profile redesign): the page may draw the row in its own style. */
    row: (@Composable (title: Int, value: String, onClick: () -> Unit) -> Unit)? = null) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var province by remember { mutableStateOf(Origin.province(context)) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val none = stringResource(R.string.origin_none)
    fun save(p: String?) {
        province = p
        scope.launch { withContext(Dispatchers.IO) { Origin.save(context, p) } }
    }
    if (row != null) row(R.string.origin_province, province ?: none) { picking = "province" }
    else OriginRow(backdrop, R.string.origin_province, province ?: none) { picking = "province" }
    if (picking == "province") {
        Picker(R.string.origin_province, listOf<String?>(null) + Origin.PROVINCES, province, { it ?: none }) { save(it); picking = null }
    }
}

@Composable
private fun OriginRow(backdrop: CoreBackdropHandle, @StringRes title: Int, value: String, onClick: () -> Unit) {
    MoriPageCard(backdrop, Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(title), color = MoriColorPrimitives.globalText, style = MoriTypography.body)
            Text(value, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        }
    }
}

@Composable
private fun Picker(@StringRes title: Int, options: List<String?>, chosen: String?, label: @Composable (String?) -> String, onPick: (String?) -> Unit) {
    MoriBottomSheet(onDismissRequest = { onPick(chosen) }) {
        Column(Modifier.fillMaxWidth().background(MoriColorPrimitives.surface, RoundedCornerShape(24.dp)).padding(vertical = 12.dp)) {
            Text(stringResource(title), Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(options) { o ->
                    val on = o == chosen
                    Text(label(o), Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { onPick(o) }.semantics { selected = on }
                        .background(if (on) MoriColorPrimitives.softWarm else MoriColorPrimitives.surface)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                        color = if (on) MoriColorPrimitives.deepWarm else MoriColorPrimitives.globalText, style = MoriTypography.body)
                }
            }
        }
    }
}

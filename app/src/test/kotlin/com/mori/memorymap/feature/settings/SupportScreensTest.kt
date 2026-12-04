package com.mori.memorymap.feature.settings

import com.mori.memorymap.R
import com.mori.memorymap.feature.permission.PermissionGrant
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI15 C: Support 47 Permission Settings, 46 Privacy and Appearance 1076:3828 show only what is true of this build. */
class SupportScreensTest {
    private val module = File(System.getProperty("user.dir"))

    /** strings.xml as name → text (the unit tests have no Android resources to resolve). */
    private val strings: Map<String, String> = Regex("""<string name="([^"]+)">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
        .findAll(File(module, "src/main/res/values/strings.xml").readText())
        .associate { it.groupValues[1] to it.groupValues[2] }

    private val names: Map<Int, String> = R.string::class.java.fields.associate { it.getInt(null) to it.name }

    private fun text(id: Int) = strings.getValue(names.getValue(id))

    @Test
    fun everyGrantShowsAsOneOfTheThreeFigmaStatuses() {
        assertEquals(PermissionStatus.Allowed, statusOf(PermissionGrant.Full))
        assertEquals(PermissionStatus.Limited, statusOf(PermissionGrant.Limited))
        assertEquals(PermissionStatus.NotAllowed, statusOf(PermissionGrant.Denied))
        assertEquals(PermissionStatus.NotAllowed, statusOf(PermissionGrant.Blocked))
        assertEquals(PermissionGrant.Full, notificationGrant(enabled = true))
        assertEquals(PermissionGrant.Denied, notificationGrant(enabled = false))
        assertEquals(listOf("Đã cho phép", "Giới hạn", "Chưa cho phép"), PermissionStatus.entries.map { text(it.text) })
    }

    @Test
    fun theScreenReadsTheRealStateAgainOnEveryRefresh() {
        var grants = mapOf(AppPermission.Camera to PermissionGrant.Full, AppPermission.Photos to PermissionGrant.Limited,
            AppPermission.Location to PermissionGrant.Denied, AppPermission.Notifications to PermissionGrant.Blocked)
        var reads = 0
        val vm = PermissionSettingsViewModel { reads++; grants }
        assertEquals(0, reads) // nothing is read before the screen resumes
        vm.refresh()
        assertEquals(listOf(AppPermission.Camera, AppPermission.Photos, AppPermission.Location, AppPermission.Notifications),
            vm.state.value.statuses.keys.toList())
        assertEquals(listOf(PermissionStatus.Allowed, PermissionStatus.Limited, PermissionStatus.NotAllowed,
            PermissionStatus.NotAllowed), vm.state.value.statuses.values.toList())
        // Changed in the system screen, back to Mori: the next resume shows it. A missing answer is never "allowed".
        grants = mapOf(AppPermission.Camera to PermissionGrant.Denied, AppPermission.Photos to PermissionGrant.Full)
        vm.refresh()
        assertEquals(2, reads)
        assertEquals(PermissionStatus.NotAllowed, vm.state.value.statuses[AppPermission.Camera])
        assertEquals(PermissionStatus.Allowed, vm.state.value.statuses[AppPermission.Photos])
        assertEquals(PermissionStatus.NotAllowed, vm.state.value.statuses[AppPermission.Location])
        assertEquals(PermissionStatus.NotAllowed, vm.state.value.statuses[AppPermission.Notifications])
    }

    @Test
    fun thePurposesClaimOnlyWhatThisBuildDoes() {
        assertEquals("Chụp ảnh và quay video trong Mori.",
            text(purposeOf(AppPermission.Camera, PermissionStatus.Allowed)))
        assertEquals("Chỉ đọc những ảnh bạn chọn để gợi ý ký ức.",
            text(purposeOf(AppPermission.Photos, PermissionStatus.Limited)))
        assertEquals("Chỉ những ảnh bạn chọn được dùng để tạo ký ức.",
            text(purposeOf(AppPermission.Photos, PermissionStatus.Allowed)))
        assertEquals("Thêm địa điểm khi bạn chụp hoặc lưu ký ức.",
            text(purposeOf(AppPermission.Location, PermissionStatus.NotAllowed)))
        // The permission covers enabled reminders and notifications regardless of its current grant.
        for (status in PermissionStatus.entries) {
            assertEquals("Nhận lời nhắc và thông báo bạn đã bật.", text(purposeOf(AppPermission.Notifications, status)))
        }
    }

    @Test
    fun privacyStatesOnlyTheApprovedFacts() {
        assertEquals(listOf(
            "Mori lưu ký ức trên điện thoại. Khi bạn bật đồng bộ, thông tin về ký ức được lưu thêm vào tài khoản.",
            "Khi bạn gửi ảnh hoặc chia sẻ ký ức, người nhận thấy ảnh bạn đã chọn chia sẻ.",
            "Bản đồ dùng dữ liệu của Vietmap.",
            // UI17 D: lookups only with the user's yes.
            "Nếu bạn cho phép tìm tên địa điểm, Android có thể gửi tọa độ đến dịch vụ tìm địa chỉ. Bạn có thể tắt trong Cài đặt.",
            // Journey recording (owner request and decisions 2026-12-03).
            "Khi bạn bật Hành trình, Mori ghi vị trí liên tục, kể cả khi app đóng, để vẽ đường bạn đã đi. Đường đi lưu trên điện thoại và trong tài khoản; bạn bè chỉ thấy khi bạn cho phép. Vietmap có thể nhận đường đi để khớp với bản đồ.",
            "Tài khoản (tên, email) do Firebase Authentication của Google quản lý.",
        ), PRIVACY_FACTS.map(::text))
        assertEquals("Chỉ mình tôi", strings["privacy_private"])
        assertEquals("Tắt", strings["privacy_off"])
        // Background location is declared for Journey only (owner decision 2026-12-03); the row says "Luôn luôn · Hành trình".
        assertEquals("Luôn luôn · Hành trình", strings["privacy_background_always"])
        // No policy URL from the owner yet: the row says so and the screen links nowhere.
        assertEquals("Chưa có trong bản này", strings["settings_not_in_build"])
        val screen = File(module, "src/main/kotlin/com/mori/memorymap/feature/settings/PrivacyScreen.kt").readText()
        assertFalse(screen.contains("http"))
        // Figma's Ký ức chung line describes a feature that is not built.
        assertFalse(strings.values.any { it.contains("Luôn hỏi trước khi chia sẻ") })
    }

    @Test
    fun appearanceOffersSystemLightAndDarkWithTrueLines() {
        // UI20 4a: Figma's two cards in Figma order, then Tối; every line describes this build.
        assertEquals(listOf(Appearance.System, Appearance.Light, Appearance.Dark), Appearance.entries)
        assertEquals("Luôn dùng giao diện sáng.", text(appearanceLine(Appearance.Light)))
        assertEquals("Tự đổi Sáng hoặc Tối theo cài đặt của máy.", text(appearanceLine(Appearance.System)))
        assertEquals("Luôn dùng giao diện tối.", text(appearanceLine(Appearance.Dark)))
        assertTrue(strings["appearance_system"] == "Theo thiết bị" && strings["settings_appearance_light"] == "Sáng" &&
            strings["settings_appearance_dark"] == "Tối")
        assertFalse(Appearance.entries.any { text(appearanceLine(it)) == strings["settings_not_in_build"] })
    }
}

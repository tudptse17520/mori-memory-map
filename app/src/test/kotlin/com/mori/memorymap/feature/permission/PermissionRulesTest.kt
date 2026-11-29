package com.mori.memorymap.feature.permission

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionRulesTest {
    private val images = "android.permission.READ_MEDIA_IMAGES"
    private val selected = PhotoPermission.READ_MEDIA_VISUAL_USER_SELECTED
    private val storage = "android.permission.READ_EXTERNAL_STORAGE"
    private val fine = "android.permission.ACCESS_FINE_LOCATION"
    private val coarse = "android.permission.ACCESS_COARSE_LOCATION"

    @Test
    fun onlyImageReadAccessIsRequested() {
        assertEquals(listOf(images, selected), PhotoPermission.requested(37))
        assertEquals(listOf(images, selected), PhotoPermission.requested(34))
        assertEquals(listOf(images), PhotoPermission.requested(33))
        assertEquals(listOf(storage), PhotoPermission.requested(26))
        // No video, no ACCESS_MEDIA_LOCATION (open owner decision).
        for (sdk in 26..37) assertTrue(PhotoPermission.requested(sdk).none { "VIDEO" in it || "MEDIA_LOCATION" in it })
    }

    @Test
    fun thePhotoGrantComesFromTheOsAnswers() {
        assertEquals(PermissionGrant.Full, PhotoPermission.current(37) { it == images })
        assertEquals(PermissionGrant.Limited, PhotoPermission.current(37) { it == selected })
        assertEquals(PermissionGrant.Denied, PhotoPermission.current(37) { false })
        // A legacy grant does not count on 33+, a media grant does not exist before 33.
        assertEquals(PermissionGrant.Denied, PhotoPermission.current(33) { it == storage })
        assertEquals(PermissionGrant.Full, PhotoPermission.current(30) { it == storage })
        assertEquals(PermissionGrant.Denied, PhotoPermission.current(33) { it == selected })
    }

    @Test
    fun locationAsksForegroundOnlyAndApproximateIsEnoughToContinue() {
        for (sdk in 26..37) {
            assertEquals(listOf(fine, coarse), LocationPermission.requested(sdk))
            assertTrue(LocationPermission.requested(sdk).none { "BACKGROUND" in it })
        }
        assertEquals(PermissionGrant.Full, LocationPermission.current(37) { it == fine || it == coarse })
        assertEquals(PermissionGrant.Limited, LocationPermission.current(37) { it == coarse })
        assertEquals(PermissionGrant.Denied, LocationPermission.current(37) { false })
        assertTrue(PermissionRules.allowsContinue(LocationPermission.current(31) { it == coarse }))
    }

    @Test
    fun eachKindRemembersItsOwnDenial() {
        assertNotEquals(PhotoPermission.key, LocationPermission.key)
    }

    @Test
    fun onlyAGrantTheUserChoseContinues() {
        assertTrue(PermissionRules.allowsContinue(PermissionGrant.Full))
        assertTrue(PermissionRules.allowsContinue(PermissionGrant.Limited))
        assertFalse(PermissionRules.allowsContinue(PermissionGrant.Denied))
        assertFalse(PermissionRules.allowsContinue(PermissionGrant.Blocked))
    }

    @Test
    fun permanentDenialNeedsAnEarlierExplicitDenial() {
        val denied = PermissionGrant.Denied
        // First dialog dismissed without an answer: no rationale before or after → not a denial, can ask again.
        assertFalse(PermissionRules.deniedExplicitly(denied, rationaleBefore = false, rationaleAfter = false))
        assertEquals(denied, PermissionRules.classify(denied, false, deniedBefore = false))
        // First explicit denial: the system now offers a rationale → still askable.
        assertTrue(PermissionRules.deniedExplicitly(denied, rationaleBefore = false, rationaleAfter = true))
        assertEquals(denied, PermissionRules.classify(denied, true, deniedBefore = true))
        // Second denial ("don't ask again"): rationale gone after an explicit denial → Settings only.
        assertTrue(PermissionRules.deniedExplicitly(denied, rationaleBefore = true, rationaleAfter = false))
        assertEquals(PermissionGrant.Blocked, PermissionRules.classify(denied, false, deniedBefore = true))
        // A grant (e.g. made in Settings) always wins over the remembered denial.
        assertEquals(PermissionGrant.Full, PermissionRules.classify(PermissionGrant.Full, false, deniedBefore = true))
        assertEquals(PermissionGrant.Limited,
            PermissionRules.classify(PermissionGrant.Limited, false, deniedBefore = true))
        assertFalse(PermissionRules.deniedExplicitly(PermissionGrant.Full, rationaleBefore = true, rationaleAfter = false))
        // Approximate location granted: not a denial even though precise was refused.
        assertFalse(PermissionRules.deniedExplicitly(PermissionGrant.Limited, rationaleBefore = true, rationaleAfter = true))
    }

    @Test
    fun theCameraAsksForTheCameraOnlyAndRemembersItsOwnDenial() {
        val camera = "android.permission.CAMERA"
        for (sdk in 26..37) assertEquals(listOf(camera), CameraPermission.requested(sdk))
        assertEquals(PermissionGrant.Full, CameraPermission.current(37) { it == camera })
        assertEquals(PermissionGrant.Denied, CameraPermission.current(37) { false })
        assertEquals(3, setOf(PhotoPermission.key, LocationPermission.key, CameraPermission.key).size)
        // Revoked in Settings while the app was away: denied again, and Blocked only after an explicit denial.
        assertEquals(PermissionGrant.Denied, PermissionRules.classify(CameraPermission.current(37) { false }, true, true))
        assertEquals(PermissionGrant.Blocked, PermissionRules.classify(CameraPermission.current(37) { false }, false, true))
    }

    @Test
    fun notificationsAreAskedOnlyWhereTheyAreARuntimePermission() {
        val post = "android.permission.POST_NOTIFICATIONS"
        // Below API 33 there is nothing to ask: the CTA continues without a dialog.
        for (sdk in 26..32) {
            assertEquals(emptyList<String>(), NotificationPermission.requested(sdk))
            assertEquals(PermissionGrant.Full, NotificationPermission.current(sdk) { false })
        }
        for (sdk in 33..37) assertEquals(listOf(post), NotificationPermission.requested(sdk))
        assertEquals(PermissionGrant.Full, NotificationPermission.current(37) { it == post })
        assertEquals(PermissionGrant.Denied, NotificationPermission.current(33) { false })
        // Denied → Blocked only after an explicit denial; "Để sau" records nothing, so it never blocks.
        assertEquals(PermissionGrant.Denied, PermissionRules.classify(NotificationPermission.current(37) { false }, false, false))
        assertEquals(PermissionGrant.Blocked, PermissionRules.classify(NotificationPermission.current(37) { false }, false, true))
        assertFalse(PermissionRules.allowsContinue(PermissionGrant.Blocked))
        assertEquals(4, setOf(PhotoPermission.key, LocationPermission.key, CameraPermission.key,
            NotificationPermission.key).size)
    }
}

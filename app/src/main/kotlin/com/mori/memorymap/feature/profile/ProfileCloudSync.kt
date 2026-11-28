package com.mori.memorymap.feature.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.mori.memorymap.feature.cloud.CloudServices
import com.mori.memorymap.feature.friends.AVATAR_MAX_BYTES
import com.mori.memorymap.feature.friends.FriendsRepository
import com.mori.memorymap.feature.friends.FriendsResult
import com.mori.memorymap.feature.friends.birthdayForFriends
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * What friends see of my profile (owner 2026-11-16): a small copy of my avatar and, while I allow it, my birthday's day
 * and month. [run] lasts while I am signed in and the app is open: it first brings my photo to a phone that has none
 * (a new phone, or after signing in again) and sends what this phone has; then every change I make here goes up at
 * once. Nothing is deleted on the cloud except by a change made in this session (a sign-out clears the phone, not the
 * profile).
 */
object ProfileCloudSync {
    private fun prefs(context: Context) = context.getSharedPreferences("mori-profile-cloud", Context.MODE_PRIVATE)

    suspend fun run(context: Context, uid: String) {
        val app = context.applicationContext
        val store = ProfileExtrasStore.of(app)
        val friends = runCatching { CloudServices.of(app).friends }.getOrNull() ?: return
        val p = prefs(app)
        // 1. A phone without a photo takes the one on the profile; a phone with a newer one sends it.
        val mine = (friends.myProfile() as? FriendsResult.Ok)?.value
        if (store.avatarVersion.value == 0L) {
            val cloud = mine?.avatar
            if (cloud != null && store.saveAvatar(cloud)) p.edit().putLong(avatarKey(uid), store.avatarVersion.value).apply()
        } else if (p.getLong(avatarKey(uid), -1L) != store.avatarVersion.value) {
            pushAvatar(store, friends, p, uid)
        }
        if (store.birthdayFriends.value) pushBirthday(store, friends, p, uid)
        // 2. Then what changes here, as it changes.
        combine(store.avatarVersion, store.birthday, store.birthdayFriends) { a, b, f -> Triple(a, b, f) }
            .distinctUntilChanged().collect { (version, _, _) ->
                if ((version != 0L || p.contains(avatarKey(uid))) && p.getLong(avatarKey(uid), -1L) != version) pushAvatar(store, friends, p, uid)
                pushBirthday(store, friends, p, uid)
            }
    }

    private suspend fun pushAvatar(store: ProfileExtrasStore, friends: FriendsRepository, p: android.content.SharedPreferences, uid: String) {
        val version = store.avatarVersion.value
        val jpeg = if (version == 0L) null else smallAvatar(store.avatarFile) ?: return
        if (friends.setAvatar(jpeg) is FriendsResult.Ok) p.edit().putLong(avatarKey(uid), version).apply()
    }

    private suspend fun pushBirthday(store: ProfileExtrasStore, friends: FriendsRepository, p: android.content.SharedPreferences, uid: String) {
        val b = store.birthday.value
        val want = if (store.birthdayFriends.value && b != null) birthdayForFriends(b.day, b.month) else null
        val sent = p.getString(birthdayKey(uid), null)
        if (want == sent) return
        if (friends.setSharedBirthday(want) is FriendsResult.Ok) {
            p.edit().apply { if (want == null) remove(birthdayKey(uid)) else putString(birthdayKey(uid), want) }.apply()
        }
    }

    fun avatarKey(uid: String) = "avatar:$uid"
    fun birthdayKey(uid: String) = "birthday:$uid"

    /** A square JPEG of at most [AVATAR_MAX_BYTES] for friends: 192 px, smaller and plainer until it fits. No EXIF. */
    fun smallAvatar(file: File): ByteArray? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 192) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val side = minOf(decoded.width, decoded.height)
        val square = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
        for ((size, quality) in listOf(192 to 82, 192 to 70, 160 to 70, 128 to 65)) {
            val scaled = Bitmap.createScaledBitmap(square, size, size, true)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (out.size() <= AVATAR_MAX_BYTES) return out.toByteArray()
        }
        null
    }.getOrNull()
}

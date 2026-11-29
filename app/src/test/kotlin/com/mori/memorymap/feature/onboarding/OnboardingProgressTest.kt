package com.mori.memorymap.feature.onboarding

import android.content.SharedPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingProgressTest {
    /** In-memory SharedPreferences (the platform class is unavailable in JVM tests). */
    private class MemoryPreferences(val values: MutableMap<String, Any?> = mutableMapOf()) : SharedPreferences {
        override fun getAll(): MutableMap<String, *> = values
        override fun getString(key: String?, defValue: String?) = values[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?) = defValues
        override fun getInt(key: String?, defValue: Int) = values[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long) = values[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float) = values[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            if (key in values) values[key] as Boolean else defValue // ClassCastException like the platform
        override fun contains(key: String?) = key in values
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            val pending = mutableMapOf<String, Any?>()
            override fun putString(key: String, value: String?) = apply { pending[key] = value }
            override fun putStringSet(key: String, values: MutableSet<String>?) = apply { pending[key] = values }
            override fun putInt(key: String, value: Int) = apply { pending[key] = value }
            override fun putLong(key: String, value: Long) = apply { pending[key] = value }
            override fun putFloat(key: String, value: Float) = apply { pending[key] = value }
            override fun putBoolean(key: String, value: Boolean) = apply { pending[key] = value }
            override fun remove(key: String) = apply { pending[key] = null }
            override fun clear() = apply { values.clear() }
            override fun commit(): Boolean { apply(); return true }
            override fun apply() { values.putAll(pending) }
        }
    }

    @Test
    fun aFreshInstallHasNotSeenOnboardingAndMarkingIsDurable() = runBlocking {
        val preferences = MemoryPreferences()
        val progress = SharedPreferencesOnboardingProgress(preferences)
        assertFalse(progress.hasSeenOnboarding())
        progress.markSeen()
        assertTrue(SharedPreferencesOnboardingProgress(preferences).hasSeenOnboarding())
        assertEquals(setOf(SharedPreferencesOnboardingProgress.KEY), preferences.values.keys)
    }

    @Test
    fun anOlderInstallOrAnUnexpectedValueIsTreatedAsNotSeen() = runBlocking {
        // Older builds wrote nothing; other keys (e.g. a future setting) do not count as seen.
        assertFalse(SharedPreferencesOnboardingProgress(MemoryPreferences(mutableMapOf("other" to true))).hasSeenOnboarding())
        // A value of the wrong type is not a crash and not "seen".
        assertFalse(SharedPreferencesOnboardingProgress(
            MemoryPreferences(mutableMapOf(SharedPreferencesOnboardingProgress.KEY to "yes"))).hasSeenOnboarding())
    }
}

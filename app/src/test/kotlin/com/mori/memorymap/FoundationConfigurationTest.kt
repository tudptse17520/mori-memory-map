package com.mori.memorymap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FoundationConfigurationTest {
    @Test
    fun debugArtifactUsesTheProvisionalMoriIdentity() {
        assertEquals("com.mori.memorymap", BuildConfig.APPLICATION_ID)
        assertEquals("0.19.27-debug", BuildConfig.VERSION_NAME)
        assertEquals(46, BuildConfig.VERSION_CODE)
    }

    @Test
    fun releaseIsShrunkByR8AndSignsOnlyWithAKeyFromOutsideTheRepo() {
        // UI17 K (owner decision): R8 + resource shrinking for release (profile inherits it); the signing values come
        // only from keystore.properties, which Git ignores; nothing secret is in the build file.
        val module = java.io.File(System.getProperty("user.dir")!!)
        val build = java.io.File(module, "build.gradle.kts").readText()
        val release = build.substringAfter("getByName(\"release\") {").substringBefore("}")
        assertTrue(release.contains("isMinifyEnabled = true"))
        assertTrue(release.contains("isShrinkResources = true"))
        assertTrue(release.contains("proguard-rules.pro"))
        assertTrue(build.contains("initWith(getByName(\"release\"))"))
        assertTrue(build.contains("rootProject.file(\"keystore.properties\")"))
        assertTrue(Regex("""(storePassword|keyPassword)\s*=\s*"""").find(build) == null)
        val ignored = java.io.File(module, "../.gitignore").readText()
        assertTrue(ignored.lines().any { it.trim() == "keystore.properties" })
        assertTrue(ignored.lines().any { it.trim() == "*.jks" })
    }

    @Test
    fun unitTestsRunAgainstTheDebugVariant() {
        assertTrue(BuildConfig.DEBUG)
        assertEquals("debug", BuildConfig.BUILD_TYPE)
    }
}

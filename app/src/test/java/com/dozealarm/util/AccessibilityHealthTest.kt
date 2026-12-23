package com.dozealarm.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityHealthTest {

    private val pkg = "com.dozealarm"
    private val cls = "com.dozealarm.service.DozeAccessibilityService"

    @Test
    fun listed_fullClassName() {
        assertTrue(AccessibilityHealth.isListed("$pkg/$cls", pkg, cls))
    }

    @Test
    fun listed_shortClassName() {
        assertTrue(AccessibilityHealth.isListed("$pkg/.service.DozeAccessibilityService", pkg, cls))
    }

    @Test
    fun listed_amongOtherServices() {
        val value = "com.example.other/com.example.other.Svc:$pkg/$cls:com.third/.Thing"
        assertTrue(AccessibilityHealth.isListed(value, pkg, cls))
    }

    @Test
    fun notListed_emptyOrNull() {
        assertFalse(AccessibilityHealth.isListed(null, pkg, cls))
        assertFalse(AccessibilityHealth.isListed("", pkg, cls))
    }

    @Test
    fun notListed_otherPackageWithSameClassSuffix() {
        assertFalse(AccessibilityHealth.isListed("com.other/$cls", pkg, cls))
    }

    @Test
    fun stopped_onlyWhenListedButNotConnected() {
        assertTrue(AccessibilityHealth.isStopped(listed = true, connected = false))
        assertFalse(AccessibilityHealth.isStopped(listed = true, connected = true))
        assertFalse(AccessibilityHealth.isStopped(listed = false, connected = false))
    }
}

package com.dozealarm.util

/**
 * Android keeps a service in "enabled_accessibility_services" even after the system killed its
 * process (Settings then shows "This service is malfunctioning"). Comparing that list with whether
 * the service is actually connected tells a user-disabled service apart from a killed one.
 */
object AccessibilityHealth {

    fun isListed(enabledServices: String?, packageName: String, serviceClassName: String): Boolean {
        if (enabledServices.isNullOrBlank()) return false
        val fullClass = if (serviceClassName.startsWith(".")) packageName + serviceClassName else serviceClassName
        return enabledServices.split(':').any { entry ->
            val parts = entry.trim().split('/', limit = 2)
            if (parts.size != 2 || parts[0] != packageName) return@any false
            val cls = parts[1]
            val resolved = if (cls.startsWith(".")) packageName + cls else cls
            resolved == fullClass
        }
    }

    /** Enabled in system settings but not connected: the system stopped it (killed or crashed). */
    fun isStopped(listed: Boolean, connected: Boolean): Boolean = listed && !connected
}

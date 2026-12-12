package dev.orestegabo.sequovendor

interface Platform {
    val name: String
    val notificationPlatform: String
}

expect fun getPlatform(): Platform

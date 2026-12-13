package uk.co.undergroundbunker.cookiecrumbles

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform

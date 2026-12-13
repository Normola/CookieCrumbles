package uk.co.undergroundbunker.cookiecrumbles

class Greeting {
    private val platform = getPlatform()

    fun greet(): String {
        return sayHello(platform.name)
    }
}

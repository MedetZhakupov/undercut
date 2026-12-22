package app.undercut

/** Small text files that survive restarts and app updates: preferences and saved API responses. */
interface Store {
    fun read(name: String): String?
    fun write(name: String, text: String)
}

expect fun platformStore(): Store

/** For tests and previews. */
class MemoryStore : Store {
    private val files = HashMap<String, String>()
    override fun read(name: String) = files[name]
    override fun write(name: String, text: String) { files[name] = text }
}

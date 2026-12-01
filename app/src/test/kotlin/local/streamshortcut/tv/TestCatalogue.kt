package local.streamshortcut.tv

/** Fictional test data is independent of the content supplied for a personal build. */
internal object TestCatalogue {
    fun json(): String {
        val input = checkNotNull(javaClass.getResourceAsStream("/catalogue.json"))
        return input.bufferedReader().use { reader -> reader.readText() }
    }
}

/** Only this text-loading boundary is replaced; screen and playback code stay real. */
class FixtureMainActivity : MainActivity() {
    override fun readAsset(name: String): String {
        return if (name == "channels.json") TestCatalogue.json() else super.readAsset(name)
    }
}

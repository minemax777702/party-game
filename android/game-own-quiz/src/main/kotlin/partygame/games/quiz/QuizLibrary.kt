package partygame.games.quiz

import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable
import java.util.Properties

internal fun QuizPack.summary(): Map<String, Any> = mapOf(
    "id" to id, "name" to name, "rounds" to rounds.size,
    "themes" to rounds.sumOf { it.themes.size }, "questions" to rounds.sumOf { it.cells.size },
    "finals" to finals.size, "skipped" to skipped
)

internal class QuizLibrary(private val directory: File) {
    private val validId = Regex("[a-f0-9]{32}")
    private val entries = linkedMapOf<String, Map<String, Any>>()

    init {
        directory.listFiles().orEmpty().filter { it.isDirectory && validId.matches(it.name) }
            .sortedByDescending { it.lastModified() }.forEach { folder ->
                runCatching {
                    val properties = Properties()
                    folder.resolve("library.properties").inputStream().use(properties::load)
                    require(folder.resolve("pack.bin").isFile)
                    val summary = linkedMapOf<String, Any>("id" to folder.name, "name" to properties.getProperty("name"))
                    for (key in listOf("rounds", "themes", "questions", "finals", "skipped"))
                        summary[key] = properties.getProperty(key).toInt()
                    entries[folder.name] = summary
                }
            }
    }

    fun summaries(): List<Map<String, Any>> = entries.values.toList()
    fun checkCapacity() = require(entries.size < 100) { "В библиотеке 100 пакетов. Удалите ненужные." }
    private fun folder(id: String): File {
        require(validId.matches(id)) { "Некорректный идентификатор пакета" }
        return directory.resolve(id)
    }

    fun save(pack: QuizPack) {
        if (pack.id in entries) return
        val target = folder(pack.id)
        check(target.isDirectory)
        val data = target.resolve("pack.bin")
        val metadata = target.resolve("library.properties")
        val temporary = target.resolve("pack.tmp")
        val metaTemp = target.resolve("library.tmp")
        try {
            // Only our parsed objects are serialized here; ZIP entries are never written to these paths.
            ObjectOutputStream(temporary.outputStream().buffered()).use { it.writeObject(pack) }
            check(temporary.renameTo(data)) { "Не удалось сохранить пакет" }
            val summary = pack.summary()
            val properties = Properties()
            summary.forEach { (key, value) -> properties.setProperty(key, value.toString()) }
            metaTemp.outputStream().use { properties.store(it, null) }
            check(metaTemp.renameTo(metadata)) { "Не удалось сохранить описание пакета" }
            entries[pack.id] = summary
        } finally {
            temporary.delete()
            metaTemp.delete()
        }
    }

    fun load(id: String): QuizPack {
        require(id in entries) { "Пакет не найден" }
        return ObjectInputStream(folder(id).resolve("pack.bin").inputStream().buffered()).use {
            val pack = it.readObject() as QuizPack
            require(pack.id == id)
            pack
        }
    }

    fun delete(id: String) {
        require(id in entries) { "Пакет не найден" }
        discard(id)
    }

    fun discard(id: String) {
        check(folder(id).deleteRecursively()) { "Не удалось удалить пакет" }
        entries.remove(id)
    }
}

package partygame.games.quiz

import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.Serializable
import partygame.game.GamePackageLimits
import java.io.StringReader
import java.net.URLDecoder
import java.util.UUID
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

internal data class QuizMediaRef(val id: String, val mime: String) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}
internal data class QuizRound(val themes: List<String>, val cells: List<QuizCell>) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}
internal data class QuizFinal(val theme: String, val question: QuizQuestion) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}
internal data class QuizPack(
    val id: String, val name: String, val rounds: List<QuizRound>,
    val finals: List<QuizFinal>, val skipped: Int
) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}

internal object QuizPackage {
    private const val XML_LIMIT = 2 * 1024 * 1024
    private const val ENTRY_LIMIT = GamePackageLimits.MAX_ENTRY_BYTES
    private const val TOTAL_LIMIT = GamePackageLimits.MAX_EXPANDED_BYTES
    private val mimeTypes = mapOf(
        "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png",
        "gif" to "image/gif", "webp" to "image/webp", "mp3" to "audio/mpeg",
        "ogg" to "audio/ogg", "wav" to "audio/wav", "m4a" to "audio/mp4",
        "mp4" to "video/mp4", "webm" to "video/webm"
    )

    private fun id() = UUID.randomUUID().toString().replace("-", "")
    private fun decodeName(name: String): String = URLDecoder.decode(name.replace("+", "%2B"), "UTF-8")
    private fun validPath(name: String) = name.length in 1..512 && !name.startsWith("/") &&
        '\\' !in name && name.none(Char::isISOControl) && name.split('/').none { it == ".." || it == "." }

    fun read(input: InputStream, directory: File): QuizPack {
        val packId = id()
        val target = File(directory, packId)
        check(target.mkdirs()) { "Не удалось создать каталог пакета" }
        var xml: ByteArray? = null
        var total = 0L
        var count = 0
        val media = linkedMapOf<String, QuizMediaRef>()
        val seen = hashSetOf<String>()
        try {
            ZipInputStream(input).use { zip ->
                val buffer = ByteArray(64 * 1024)
                var nextSpaceCheck = 0L
                while (true) {
                    val entry = zip.nextEntry ?: break
                    require(++count <= 2048) { "В пакете слишком много файлов" }
                    val name = decodeName(entry.name)
                    require(validPath(name) && seen.add(name)) { "Некорректное имя файла в пакете" }
                    val isXml = name == "content.xml" && !entry.isDirectory
                    val mime = if (!entry.isDirectory) mimeTypes[name.substringAfterLast('.', "").lowercase()] else null
                    val ref = if (mime != null && name.substringBefore('/') in setOf("Images", "Audio", "Video")) QuizMediaRef(id(), mime) else null
                    val xmlOutput = if (isXml) ByteArrayOutputStream() else null
                    val fileOutput = ref?.let { File(target, it.id).outputStream() }
                    var size = 0L
                    try {
                        while (true) {
                            val n = zip.read(buffer)
                            if (n < 0) break
                            size += n
                            total += n
                            require(size <= if (isXml) XML_LIMIT.toLong() else ENTRY_LIMIT) { "Файл пакета слишком большой" }
                            require(total <= TOTAL_LIMIT) { "Распакованный пакет превышает 1 ГБ" }
                            if (fileOutput != null && total >= nextSpaceCheck) {
                                require(target.usableSpace >= GamePackageLimits.DISK_RESERVE_BYTES + 4L * 1024 * 1024) { "Недостаточно места для распаковки пакета" }
                                nextSpaceCheck = total + 4L * 1024 * 1024
                            }
                            xmlOutput?.write(buffer, 0, n)
                            fileOutput?.write(buffer, 0, n)
                        }
                    } finally { fileOutput?.close() }
                    if (isXml) xml = xmlOutput!!.toByteArray()
                    if (ref != null && size > 0) media[name] = ref
                    zip.closeEntry()
                }
            }
            val pack = parse(requireNotNull(xml) { "В пакете нет content.xml" }, packId, media)
            val referenced = (pack.rounds.flatMap { it.cells.map(QuizCell::question) } + pack.finals.map(QuizFinal::question))
                .flatMap { it.media + it.answerMedia }.mapTo(hashSetOf()) { it.id }
            target.listFiles()?.filter { it.name !in referenced }?.forEach { it.delete() }
            return pack
        } catch (failure: Exception) {
            target.deleteRecursively()
            if (failure is IllegalArgumentException || failure is IllegalStateException) throw failure
            throw IllegalArgumentException("Не удалось прочитать пакет SIQ", failure)
        }
    }

    private fun Element.children(tag: String? = null): List<Element> = (0 until childNodes.length)
        .mapNotNull { childNodes.item(it) as? Element }.filter { tag == null || (it.localName ?: it.tagName) == tag }
    private fun Element.child(tag: String): Element? = children(tag).firstOrNull()
    private fun Element.name() = (localName ?: tagName)
    private fun cleanText(text: String, max: Int): String {
        val cleaned = text.trim()
        require(cleaned.length <= max && cleaned.none { it.isISOControl() && it !in "\n\r\t" })
        return cleaned
    }

    private fun parse(xml: ByteArray, packId: String, media: Map<String, QuizMediaRef>): QuizPack {
        val text = Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(xml)).toString().removePrefix("\uFEFF")
        require('\u0000' !in text && !text.contains("<!DOCTYPE", ignoreCase = true) && !text.contains("<!ENTITY", ignoreCase = true)) { "DTD и внешние сущности запрещены" }
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
        }
        val builder = factory.newDocumentBuilder()
        builder.setEntityResolver { _, _ -> throw org.xml.sax.SAXException("Внешние сущности запрещены") }
        val root = builder.parse(InputSource(StringReader(text))).documentElement
        require(root.name() == "package") { "Неизвестный формат пакета" }
        val version = root.getAttribute("version").substringBefore('.').toIntOrNull() ?: 4
        require(version in 4..5) { "Поддерживаются пакеты SIQ версий 4 и 5" }
        val name = cleanText(root.getAttribute("name").ifBlank { "Пакет SIQ" }, 120)
        var skipped = 0
        val rounds = arrayListOf<QuizRound>()
        val finals = arrayListOf<QuizFinal>()
        val roundElements = root.child("rounds")?.children("round").orEmpty()
        require(roundElements.size in 1..25) { "В пакете больше 25 раундов" }
        var questionCount = 0
        for (round in roundElements) {
            val final = round.getAttribute("type") == "final"
            val themes = arrayListOf<String>()
            val cells = arrayListOf<QuizCell>()
            val themeElements = round.child("themes")?.children("theme").orEmpty()
            require(themeElements.size <= 64) { "В раунде больше 64 тем" }
            for (theme in themeElements) {
                val themeName = cleanText(theme.getAttribute("name"), 80)
                val questions = theme.child("questions")?.children("question").orEmpty()
                require(questions.size <= 32) { "В теме больше 32 вопросов" }
                questionCount += questions.size
                require(questionCount <= 2000) { "В пакете больше 2000 вопросов" }
                val accepted = questions.mapNotNull { element ->
                    try {
                        val q = parseQuestion(element, version, media, final)
                        val cost = if (final) 0 else element.getAttribute("price").toIntOrNull() ?: error("Стоимость не указана")
                        require(final || cost in 1..10_000)
                        QuizCell(themes.size, cost, q)
                    } catch (_: IllegalArgumentException) { skipped++; null }
                    catch (_: IllegalStateException) { skipped++; null }
                }
                if (final) accepted.forEach { finals.add(QuizFinal(themeName, it.question)) }
                else if (accepted.isNotEmpty()) { themes.add(themeName); cells.addAll(accepted) }
            }
            if (!final && cells.isNotEmpty()) rounds.add(QuizRound(themes, cells))
        }
        require(rounds.size in 1..24 && finals.size <= 64) { "В пакете нет обычных вопросов либо превышен предел раундов или финальных вопросов" }
        return QuizPack(packId, name, rounds, finals, skipped)
    }

    private fun parseQuestion(element: Element, version: Int, media: Map<String, QuizMediaRef>, final: Boolean): QuizQuestion {
        val rawType = if (version == 4) element.child("type")?.getAttribute("name").orEmpty() else element.getAttribute("type")
        val kind = if (final) "normal" else when (rawType.lowercase()) {
            "", "simple", "normal" -> "normal"
            "auction", "stake" -> "auction"
            "cat", "bagcat", "secret", "secretwithprice", "secretpublicprice" -> "cat"
            "stakeall" -> "stakeall"
            "secretnoquestion" -> "gift"
            "sponsored", "norisk", "foroneself" -> "norisk"
            else -> throw IllegalArgumentException("Неподдерживаемый тип вопроса")
        }
        val options = linkedMapOf<String, String>()
        val questionText = arrayListOf<String>()
        val answerText = arrayListOf<String>()
        val questionMedia = arrayListOf<QuizMediaRef>()
        val answerMedia = arrayListOf<QuizMediaRef>()
        fun atom(item: Element, answering: Boolean) {
            val type = item.getAttribute("type").ifBlank { "text" }
            val content = cleanText(item.textContent, 2000)
            if (type == "text" || type == "say") {
                if (content.isNotBlank()) (if (answering) answerText else questionText).add(content)
                return
            }
            val folder = when (type) {
                "image" -> "Images"
                "audio", "voice" -> "Audio"
                "video" -> "Video"
                else -> throw IllegalArgumentException("Неподдерживаемый материал")
            }
            require(if (version == 4) content.startsWith("@") else item.getAttribute("isRef") == "true")
            val local = decodeName(content.removePrefix("@"))
            require(validPath(local))
            val ref = requireNotNull(media["$folder/$local"]) { "Медиафайл отсутствует" }
            require(ref.mime.startsWith(when (folder) { "Images" -> "image/"; "Audio" -> "audio/"; else -> "video/" }))
            (if (answering) answerMedia else questionMedia).add(ref)
        }
        if (version == 4) {
            var answering = false
            var grouped = false
            element.child("scenario")?.children("atom").orEmpty().forEach {
                when (it.getAttribute("type")) {
                    "marker" -> { require(!grouped); answering = true }
                    "groupStart" -> { require(!grouped && !answering); grouped = true }
                    "groupEnd" -> { require(grouped); grouped = false }
                    else -> if (grouped) {
                        require(it.getAttribute("type") in setOf("", "text"))
                        val label = cleanText(it.textContent, 200)
                        require(label.isNotBlank() && options.size < 8)
                        options[('A' + options.size).toString()] = label
                    } else atom(it, answering)
                }
            }
            require(!grouped)
        } else {
            val params = element.child("params")?.children("param").orEmpty()
            val answerType = params.firstOrNull { it.getAttribute("name") == "answerType" }?.textContent?.trim().orEmpty()
            require(answerType in setOf("", "text", "select")) { "Неподдерживаемый тип ответа" }
            val group = params.firstOrNull { it.getAttribute("name") == "answerOptions" }
            if (group != null) {
                val choices = group.children("param")
                require(choices.size in 2..8)
                for (choice in choices) {
                    val key = choice.getAttribute("name")
                    val items = choice.children("item")
                    require(key.isNotBlank() && key !in options && items.isNotEmpty() &&
                        items.all { it.getAttribute("type") in setOf("", "text") })
                    val label = cleanText(items.joinToString(" ") { it.textContent }, 200)
                    require(label.isNotBlank())
                    options[key] = label
                }
            }
            require(answerType != "select" || options.isNotEmpty())
            params.filter { it.getAttribute("name") in setOf("question", "answer") }.forEach { param ->
                param.children("item").forEach { atom(it, param.getAttribute("name") == "answer") }
            }
        }
        val prompt = cleanText(questionText.joinToString("\n"), 2000).ifBlank { "Вопрос с мультимедиа" }
        require(kind == "gift" || questionText.isNotEmpty() || questionMedia.isNotEmpty() || options.isNotEmpty())
        val rawAnswers = element.child("right")?.children("answer").orEmpty().map { cleanText(it.textContent, 200) }
            .filter { normalizeAnswer(it).isNotBlank() }.distinct()
        val answers = if (kind == "gift") listOf("Подарочные очки") else if (options.isNotEmpty()) {
            require(options.size in 2..8 && options.values.map(::normalizeAnswer).distinct().size == options.size)
            rawAnswers.map { raw ->
                options[raw] ?: options.values.firstOrNull { normalizeAnswer(it) == normalizeAnswer(raw) }
                    ?: throw IllegalArgumentException("Неизвестный вариант ответа")
            }.distinct()
        } else rawAnswers
        require(answers.size in 1..12 && questionMedia.size <= 6 && answerMedia.size <= 6)
        return QuizQuestion(prompt, answers, kind, media = questionMedia, answerMedia = answerMedia,
            explanation = cleanText(answerText.joinToString("\n"), 2000), options = options.values.toList())
    }
}

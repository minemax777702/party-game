package partygame.games.quiz

import org.junit.Assert.*
import org.junit.Test
import partygame.game.GamePackageSupport
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class QuizPackageTest {
    private fun zip(xml: String, extra: Map<String, ByteArray> = emptyMap()): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { output ->
            (mapOf("content.xml" to xml.toByteArray(Charsets.UTF_8)) + extra).forEach { (name, content) ->
                output.putNextEntry(ZipEntry(name))
                output.write(content)
                output.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    private fun xml(version: Int, question: String) = """
        <package name="Тест" version="$version"><rounds><round><themes><theme name="Тема"><questions>
        $question
        </questions></theme></themes></round></rounds></package>
    """.trimIndent()

    @Test fun importsV4AndV5WithLocalMediaAndOriginalPrice() {
        val dir = Files.createTempDirectory("quiz-package").toFile()
        try {
            val q4 = """<question price="300"><scenario><atom>Текст</atom><atom type="image">@pic.png</atom>
                <atom type="marker"/><atom>Пояснение</atom></scenario><right><answer>Ответ</answer></right></question>"""
            val image = byteArrayOf(1,2,3)
            val pack = QuizPackage.read(ByteArrayInputStream(zip(xml(4,q4), mapOf("Images/pic.png" to image))),dir)
            val cell = pack.rounds.single().cells.single()
            assertEquals(300,cell.cost)
            assertEquals("Текст",cell.question.prompt)
            assertEquals("Ответ",cell.question.answers.single())
            assertEquals("Пояснение",cell.question.explanation)
            val ref = cell.question.media.single()
            assertEquals("image/png",ref.mime)
            assertArrayEquals(image,dir.resolve(pack.id).resolve(ref.id).readBytes())
            val q5 = """<question price="700" type="stake"><params><param name="question" type="content">
                <item type="text">Вопрос 5</item></param></params><right><answer>Ответ 5</answer></right></question>"""
            val next = QuizPackage.read(ByteArrayInputStream(zip(xml(5,q5))),dir)
            assertEquals("auction",next.rounds.single().cells.single().question.kind)
            assertEquals(700,next.rounds.single().cells.single().cost)
        } finally { dir.deleteRecursively() }
    }

    @Test fun importsTextChoicesAndKnownSpecialTypes() {
        val dir = Files.createTempDirectory("quiz-choices").toFile()
        try {
            val q = """<question price="300" type="stakeAll"><params>
                <param name="question" type="content"><item>Столица Италии?</item></param>
                <param name="answerType">select</param><param name="answerOptions" type="group">
                <param name="A" type="content"><item>Париж</item></param>
                <param name="B" type="content"><item>Рим</item></param>
                </param></params><right><answer>B</answer></right></question>"""
            val gift = """<question price="100" type="secretNoQuestion"/>"""
            val pack = QuizPackage.read(ByteArrayInputStream(zip(xml(5,q+gift))),dir)
            val cells = pack.rounds.single().cells
            assertEquals(2,cells.size)
            assertEquals("stakeall",cells[0].question.kind)
            assertEquals(listOf("Париж","Рим"),cells[0].question.options)
            assertEquals(listOf("Рим"),cells[0].question.answers)
            assertEquals("gift",cells[1].question.kind)
            val legacy = """<question price="100"><scenario><atom>Выберите</atom>
                <atom type="groupStart"/><atom>Да</atom><atom>Нет</atom><atom type="groupEnd"/>
                </scenario><right><answer>A</answer></right></question>"""
            val old = QuizPackage.read(ByteArrayInputStream(zip(xml(4,legacy))),dir)
            assertEquals(listOf("Да"),old.rounds.single().cells.single().question.answers)
        } finally { dir.deleteRecursively() }
    }

    @Test fun importsArchiveLargerThan100MiBWithoutBufferingMedia() {
        val dir = Files.createTempDirectory("quiz-large-package").toFile()
        try {
            val archive = dir.resolve("large.siq")
            val storage = dir.resolve("packs").apply { mkdirs() }
            val question = """<question price="100"><scenario><atom>Видео</atom><atom type="video">@large.mp4</atom></scenario><right><answer>Ответ</answer></right></question>"""
            val size = 105L * 1024 * 1024
            val buffer = ByteArray(64 * 1024)
            ZipOutputStream(archive.outputStream().buffered()).use { output ->
                output.setLevel(0)
                output.putNextEntry(ZipEntry("content.xml"))
                output.write(xml(4, question).toByteArray(Charsets.UTF_8))
                output.closeEntry()
                output.putNextEntry(ZipEntry("Video/large.mp4"))
                var remaining = size
                while (remaining > 0) {
                    val count = minOf(remaining, buffer.size.toLong()).toInt()
                    output.write(buffer, 0, count)
                    remaining -= count
                }
                output.closeEntry()
            }
            assertTrue(archive.length() > 100L * 1024 * 1024)
            val pack = archive.inputStream().buffered().use { QuizPackage.read(it, storage) }
            val ref = pack.rounds.single().cells.single().question.media.single()
            assertEquals(size, storage.resolve(pack.id).resolve(ref.id).length())
        } finally { dir.deleteRecursively() }
    }

    @Test fun rejectsTraversalAndXmlEntities() {
        val dir = Files.createTempDirectory("quiz-reject").toFile()
        try {
            val q = """<question price="100"><scenario><atom>Q</atom></scenario><right><answer>A</answer></right></question>"""
            assertThrows(IllegalArgumentException::class.java) {
                QuizPackage.read(ByteArrayInputStream(zip(xml(4,q),mapOf("../escape" to byteArrayOf(1)))),dir)
            }
            assertThrows(IllegalArgumentException::class.java) {
                QuizPackage.read(ByteArrayInputStream(zip("<!DOCTYPE package [<!ENTITY x SYSTEM 'file:///etc/passwd'>]>"+xml(4,q))),dir)
            }
            assertTrue(dir.listFiles().orEmpty().isEmpty())
        } finally { dir.deleteRecursively() }
    }

    @Test fun importingDoesNotExposeQuestionsInLobbyAndMediaIsNotPublicBeforeSelection() {
        val dir = Files.createTempDirectory("quiz-import").toFile()
        try {
            val q = """<question price="200"><scenario><atom>Private question</atom><atom type="image">@p.png</atom></scenario>
                <right><answer>Private answer</answer></right></question>"""
            val game = OwnQuizGame.create({0L},directory=dir)
            val support = game as GamePackageSupport
            support.importPackage(ByteArrayInputStream(zip(xml(4,q),mapOf("Images/p.png" to byteArrayOf(1)))))
            assertFalse(game.lobbyFields().toString().contains("Private"))
            game.start(mapOf("a" to "A","b" to "B"))
            val fields = game.presentation().fields
            val party = fields["party"] as Map<*,*>
            assertNull(party["question"])
            assertNull(party["answer"])
            val resource = dir.resolve("packs").listFiles()!!.single().listFiles()!!.single()
            assertNull(support.media(resource.name))
        } finally { dir.deleteRecursively() }
    }
}

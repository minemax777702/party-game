package partygame.game

data class Question(val text: String, val options: List<String>, val correct: Int)
enum class QuizPhase { LOBBY, QUESTION, REVEAL, RESULTS }
data class QuizView(
    val phase: QuizPhase,
    val round: Int,
    val total: Int,
    val question: String?,
    val options: List<String>,
    val correct: Int?,
    val remainingMillis: Long,
    val scores: Map<String, Int>,
    val answered: Set<String>
)

class Quiz(
    private val questions: List<Question>,
    private val clock: () -> Long,
    private val roundMillis: Long = 20_000
) {
    private var phase = QuizPhase.LOBBY
    private var index = -1
    private var deadline = 0L
    private val scores = linkedMapOf<String, Int>()
    private val answers = linkedMapOf<String, Int>()

    init {
        require(questions.isNotEmpty() && roundMillis > 0)
        require(questions.all { it.options.size == 4 && it.correct in it.options.indices })
    }

    fun start(players: Set<String>) {
        check(phase == QuizPhase.LOBBY || phase == QuizPhase.RESULTS)
        require(players.size >= 2)
        scores.clear()
        players.forEach { scores[it] = 0 }
        index = 0
        open()
    }

    fun answer(player: String, round: Int, option: Int) {
        tick()
        check(phase == QuizPhase.QUESTION && round == index + 1) { "Раунд уже завершён" }
        require(player in scores && option in 0..3) { "Недопустимый ответ" }
        check(player !in answers) { "Ответ уже принят" }
        answers[player] = option
        if (option == questions[index].correct) scores[player] = scores.getValue(player) + 100
        if (answers.size == scores.size) phase = QuizPhase.REVEAL
    }

    fun next() {
        tick()
        check(phase == QuizPhase.REVEAL) { "Дождитесь окончания раунда" }
        if (index + 1 == questions.size) phase = QuizPhase.RESULTS
        else { index++; open() }
    }

    fun reset() {
        phase = QuizPhase.LOBBY
        index = -1
        answers.clear()
        scores.clear()
    }

    fun view(): QuizView {
        tick()
        val question = questions.getOrNull(index)
        val visible = phase == QuizPhase.QUESTION || phase == QuizPhase.REVEAL
        return QuizView(
            phase, index + 1, questions.size,
            question?.text?.takeIf { visible },
            if (visible) question?.options.orEmpty() else emptyList(),
            question?.correct?.takeIf { phase == QuizPhase.REVEAL },
            if (phase == QuizPhase.QUESTION) (deadline - clock()).coerceAtLeast(0) else 0,
            scores.toMap(), answers.keys.toSet()
        )
    }

    private fun open() {
        answers.clear()
        deadline = clock() + roundMillis
        phase = QuizPhase.QUESTION
    }

    private fun tick() {
        if (phase == QuizPhase.QUESTION && clock() >= deadline) phase = QuizPhase.REVEAL
    }
}

fun sampleQuestions() = listOf(
    Question("Какая планета самая большая в Солнечной системе?", listOf("Марс", "Юпитер", "Сатурн", "Нептун"), 1),
    Question("Сколько сторон у шестиугольника?", listOf("Пять", "Семь", "Шесть", "Восемь"), 2),
    Question("Какой океан самый большой?", listOf("Тихий", "Атлантический", "Индийский", "Северный Ледовитый"), 0),
    Question("Какой химический символ у золота?", listOf("Ag", "Fe", "Cu", "Au"), 3),
    Question("Какой прибор измеряет атмосферное давление?", listOf("Термометр", "Барометр", "Амперметр", "Спидометр"), 1),
    Question("Как называется столица Японии?", listOf("Киото", "Осака", "Токио", "Сеул"), 2),
    Question("Сколько минут в двух часах?", listOf("120", "100", "90", "180"), 0),
    Question("Какое животное является млекопитающим?", listOf("Крокодил", "Акула", "Черепаха", "Дельфин"), 3),
    Question("Какой язык используют для разметки веб-страниц?", listOf("SQL", "HTML", "Kotlin", "Python"), 1),
    Question("Какой газ растения поглощают при фотосинтезе?", listOf("Кислород", "Гелий", "Углекислый газ", "Водород"), 2)
)

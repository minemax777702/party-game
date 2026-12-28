package partygame.game

import java.util.UUID
import kotlin.random.Random

data class Question(val text: String, val options: List<String>, val correct: Int,
    val category: String = "general", val difficulty: String = "easy", val explanation: String = "") : java.io.Serializable
data class GameSettings(val rounds: Int = 10, val seconds: Int = 20, val category: String = "all",
    val difficulty: String = "mixed", val speedBonus: Boolean = true, val streakBonus: Boolean = true,
    val automatic: Boolean = true) : java.io.Serializable, PartyGameSettings
enum class QuizPhase { LOBBY, COUNTDOWN, QUESTION, REVEAL, RESULTS }
data class PlayerResult(val option: Int, val correct: Boolean, val points: Int, val millis: Long) : java.io.Serializable
data class PlayerStats(val score: Int = 0, val correct: Int = 0, val streak: Int = 0, val bestStreak: Int = 0, val fastest: Long? = null) : java.io.Serializable
data class QuizView(val phase: QuizPhase, val round: Int, val total: Int, val question: String?,
    val options: List<String>, val correct: Int?, val remainingMillis: Long, val scores: Map<String, Int>,
    val answered: Set<String>, val gameId: String, val paused: Boolean, val category: String?,
    val explanation: String?, val results: Map<String, PlayerResult>, val stats: Map<String, PlayerStats>,
    val settings: GameSettings)

data class QuizCheckpoint(
    val phase: QuizPhase, val index: Int, val remaining: Long, val selected: List<Question>,
    val stats: Map<String, PlayerStats>, val answers: Map<String, PlayerResult>,
    val gameId: String, val settings: GameSettings, val previousQuestions: Set<String>
) : java.io.Serializable

class Quiz(private val questions: List<Question>, private val clock: () -> Long,
    private val roundMillis: Long? = null, private val random: Random = Random.Default) : GameSession<QuizView, QuizCheckpoint> {
    private var phase = QuizPhase.LOBBY
    private var index = -1
    private var deadline = 0L
    private var pausedAt: Long? = null
    private var selected = emptyList<Question>()
    private val stats = linkedMapOf<String, PlayerStats>()
    private val answers = linkedMapOf<String, PlayerResult>()
    private var gameId = UUID.randomUUID().toString()
    private var settings = GameSettings(rounds = minOf(10, questions.size))
    private var previousQuestions = emptySet<String>()
    private val duration get() = roundMillis ?: settings.seconds * 1000L

    init {
        require(questions.isNotEmpty())
        require(questions.all { it.options.size == 4 && it.options.distinct().size == 4 && it.correct in it.options.indices })
    }

    override fun checkpoint(): QuizCheckpoint = QuizCheckpoint(phase, index, (deadline - (pausedAt ?: clock())).coerceAtLeast(0),
        selected.toList(), stats.toMap(), answers.toMap(), gameId, settings, previousQuestions.toSet())

    override fun restore(saved: QuizCheckpoint) {
        require(saved.index in -1 until saved.selected.size)
        require(saved.settings.seconds in 10..60 && saved.settings.rounds in 1..30)
        phase = saved.phase
        index = saved.index
        selected = saved.selected
        stats.clear()
        stats.putAll(saved.stats)
        answers.clear()
        answers.putAll(saved.answers)
        gameId = saved.gameId
        settings = saved.settings.copy(category = "all")
        previousQuestions = saved.previousQuestions
        deadline = clock() + saved.remaining.coerceAtLeast(0)
        pausedAt = if (phase in listOf(QuizPhase.COUNTDOWN, QuizPhase.QUESTION, QuizPhase.REVEAL)) clock() else null
    }

    fun available(config: GameSettings = settings): Int = pool(config).size
    private fun pool(config: GameSettings) = questions.filter {
        config.difficulty == "mixed" || it.difficulty == config.difficulty
    }
    fun configure(config: GameSettings) {
        check(phase == QuizPhase.LOBBY)
        require(config.rounds in 1..30 && config.seconds in 10..60)
        require(config.difficulty in listOf("mixed", "easy", "medium", "hard"))
        require(available(config) >= config.rounds) { "Недостаточно вопросов для выбранных настроек" }
        settings = config.copy(category = "all")
    }
    fun start(players: Set<String>) {
        check(phase == QuizPhase.LOBBY)
        require(players.size >= 2)
        val pool = pool(settings)
        require(pool.size >= settings.rounds)
        selected = balancedQuestions(pool, settings.rounds).map { q ->
            val order = q.options.indices.shuffled(random)
            q.copy(options = order.map(q.options::get), correct = order.indexOf(q.correct))
        }
        previousQuestions = previousQuestions + selected.map { it.text }
        gameId = UUID.randomUUID().toString()
        stats.clear()
        players.forEach { stats[it] = PlayerStats() }
        index = 0
        countdown()
    }
    private fun balancedQuestions(pool: List<Question>, count: Int): List<Question> {
        val groups = pool.groupBy { it.category }
        val fresh = groups.mapValues { (_, questions) -> questions.filterNot { it.text in previousQuestions }.shuffled(random).toMutableList() }
        val repeated = groups.mapValues { (_, questions) -> questions.filter { it.text in previousQuestions }.shuffled(random).toMutableList() }
        val chosen = mutableListOf<Question>()
        val topicCounts = mutableMapOf<String, Int>()
        val difficultyCounts = mutableMapOf<String, Int>()
        var previousTopic: String? = null
        repeat(count) {
            val available = groups.keys.filter { fresh.getValue(it).isNotEmpty() || repeated.getValue(it).isNotEmpty() }
            val candidates = available.filter { it != previousTopic }.ifEmpty { available }
            val minCount = candidates.minOf { topicCounts[it] ?: 0 }
            val balanced = candidates.filter { (topicCounts[it] ?: 0) == minCount }
            val unused = balanced.filter { fresh.getValue(it).isNotEmpty() }.ifEmpty { balanced }
            val topic = unused.random(random)
            val queue = fresh.getValue(topic).ifEmpty { repeated.getValue(topic) }
            val level = if (settings.difficulty == "mixed") queue.map { it.difficulty }.distinct()
                .minByOrNull { difficultyCounts[it] ?: 0 } else null
            val index = if (level != null) queue.indexOfFirst { it.difficulty == level } else 0
            val question = queue.removeAt(index)
            chosen.add(question)
            topicCounts[topic] = (topicCounts[topic] ?: 0) + 1
            difficultyCounts[question.difficulty] = (difficultyCounts[question.difficulty] ?: 0) + 1
            previousTopic = topic
        }
        // Forget a topic's used set only when its available pool is exhausted.
        for ((topic, questions) in groups) {
            if (fresh.getValue(topic).isEmpty()) previousQuestions = previousQuestions - questions.map { it.text }.toSet()
        }
        return chosen
    }

    fun answer(player: String, round: Int, option: Int, match: String) {
        tick()
        check(match == gameId && phase == QuizPhase.QUESTION && round == index + 1 && pausedAt == null) { "Раунд уже завершён или приостановлен" }
        require(player in stats && option in 0..3) { "Недопустимый ответ" }
        check(player !in answers) { "Ответ уже принят" }
        val remaining = (deadline - clock()).coerceIn(0, duration)
        val elapsed = duration - remaining
        val correct = selected[index].correct == option
        val old = stats.getValue(player)
        val streak = if (correct) old.streak + 1 else 0
        val speed = if (settings.speedBonus) (100L * remaining / duration).toInt() else 0
        val bonus = if (settings.streakBonus) (streak - 1).coerceIn(0, 5) * 20 else 0
        val points = if (correct) 100 + speed + bonus else 0
        answers[player] = PlayerResult(option, correct, points, elapsed)
        stats[player] = old.copy(score = old.score + points, correct = old.correct + if (correct) 1 else 0,
            streak = streak, bestStreak = maxOf(old.bestStreak, streak),
            fastest = if (correct) minOf(old.fastest ?: elapsed, elapsed) else old.fastest)
        if (answers.size == stats.size) reveal()
    }
    override fun pause() {
        tick()
        check(phase in listOf(QuizPhase.COUNTDOWN, QuizPhase.QUESTION, QuizPhase.REVEAL) && pausedAt == null)
        pausedAt = clock()
    }
    override fun resume() {
        val at = pausedAt ?: error("Игра не на паузе")
        deadline += (clock() - at).coerceAtLeast(0)
        pausedAt = null
    }
    override fun skip() {
        tick()
        check(phase == QuizPhase.QUESTION)
        pausedAt = null
        reveal()
    }
    override fun next() {
        tick()
        check(phase == QuizPhase.REVEAL && pausedAt == null) { "Дождитесь окончания раунда" }
        advance()
    }
    override fun reset() {
        phase = QuizPhase.LOBBY
        index = -1
        pausedAt = null
        answers.clear()
        stats.clear()
        selected = emptyList()
    }
    override fun view(): QuizView {
        tick()
        val q = selected.getOrNull(index)
        val visible = phase == QuizPhase.QUESTION || phase == QuizPhase.REVEAL
        val reveal = phase == QuizPhase.REVEAL
        return QuizView(phase, index + 1, if (phase == QuizPhase.LOBBY) settings.rounds else selected.size,
            q?.text?.takeIf { visible }, if (visible) q?.options.orEmpty() else emptyList(),
            q?.correct?.takeIf { reveal },
            if (phase in listOf(QuizPhase.COUNTDOWN, QuizPhase.QUESTION) || reveal && settings.automatic)
                (deadline - (pausedAt ?: clock())).coerceAtLeast(0) else 0,
            stats.mapValues { it.value.score }, answers.keys.toSet(), gameId, pausedAt != null,
            q?.category?.takeIf { visible }, q?.explanation?.takeIf { reveal },
            if (reveal) answers.toMap() else emptyMap(), stats.toMap(), settings)
    }
    private fun countdown() {
        answers.clear()
        deadline = clock() + 3000
        phase = QuizPhase.COUNTDOWN
    }
    private fun reveal() {
        for ((id, stat) in stats.toMap()) if (id !in answers) stats[id] = stat.copy(streak = 0)
        phase = QuizPhase.REVEAL
        deadline = clock() + 7000
    }
    private fun advance() {
        if (index + 1 == selected.size) phase = QuizPhase.RESULTS
        else { index++; countdown() }
    }
    fun tick(): Boolean {
        if (pausedAt != null || clock() < deadline) return false
        val before = phase
        when (phase) {
            QuizPhase.COUNTDOWN -> { phase = QuizPhase.QUESTION; deadline = clock() + duration }
            QuizPhase.QUESTION -> reveal()
            QuizPhase.REVEAL -> if (settings.automatic) advance()
            else -> Unit
        }
        return before != phase
    }
}

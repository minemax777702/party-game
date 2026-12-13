package partygame.game

import java.io.Serializable
import java.util.UUID
import kotlin.random.Random

enum class PartyMode(val title: String, val minimum: Int, val rounds: Int) {
    REACTION("Битва на реакцию", 2, 5),
    BLUFF("Правда или ложь", 3, 5),
    FUNNY("Самый смешной ответ", 3, 5),
    SPY("Шпион", 4, 3)
}

enum class PartyStage { WAIT, SIGNAL, WRITE, DISCUSS, VOTE, REVEAL, RESULTS }
data class PartyChoice(val id: String, val text: String, val owner: String? = null, val truth: Boolean = false) : Serializable
data class PartyRoundResult(val points: Int, val message: String) : Serializable
data class PartyCheckpoint(
    val mode: PartyMode, val gameId: String, val round: Int, val stage: PartyStage,
    val remaining: Long, val players: Map<String, String>, val scores: Map<String, Int>,
    val deck: List<Int>, val entries: Map<String, String>, val votes: Map<String, String>,
    val taps: Map<String, Long>, val choices: List<PartyChoice>, val spy: String?,
    val results: Map<String, PartyRoundResult>, val summary: String
) : Serializable
data class PartyView(
    val mode: PartyMode, val gameId: String, val round: Int, val stage: PartyStage,
    val remaining: Long, val paused: Boolean, val prompt: String, val choices: List<PartyChoice>,
    val scores: Map<String, Int>, val submitted: Set<String>, val results: Map<String, PartyRoundResult>,
    val summary: String, val voteCounts: Map<String, Int>
)
data class PartyPrivate(val role: String?, val location: String?, val ownChoice: String?, val selected: String?)

class PartyMatch(private val clock: () -> Long, private val random: Random = Random.Default) {
    private var mode: PartyMode? = null
    private var gameId = ""
    private var round = 0
    private var stage = PartyStage.RESULTS
    private var deadline = 0L
    private var pausedAt: Long? = null
    private var players = linkedMapOf<String, String>()
    private var scores = linkedMapOf<String, Int>()
    private var deck = emptyList<Int>()
    private var entries = linkedMapOf<String, String>()
    private var votes = linkedMapOf<String, String>()
    private var taps = linkedMapOf<String, Long>()
    private var choices = emptyList<PartyChoice>()
    private var spy: String? = null
    private var results = linkedMapOf<String, PartyRoundResult>()
    private var summary = ""
    val active: Boolean get() = mode != null

    fun start(selected: PartyMode, participants: Map<String, String>) {
        check(!active)
        require(participants.size in selected.minimum..8) { "Недостаточно игроков" }
        mode = selected
        gameId = UUID.randomUUID().toString()
        round = 1
        players = LinkedHashMap(participants)
        scores = LinkedHashMap(participants.keys.associateWith { 0 })
        val size = when (selected) {
            PartyMode.BLUFF -> PartyPrompts.bluffs.size
            PartyMode.FUNNY -> PartyPrompts.funny.size
            PartyMode.SPY -> PartyPrompts.locations.size
            PartyMode.REACTION -> selected.rounds
        }
        deck = (0 until size).shuffled(random).take(selected.rounds)
        open()
    }

    private fun open() {
        entries.clear(); votes.clear(); taps.clear(); results.clear()
        choices = emptyList(); spy = null; summary = ""; pausedAt = null
        when (mode) {
            PartyMode.REACTION -> transition(PartyStage.WAIT, random.nextLong(2500, 6501))
            PartyMode.BLUFF, PartyMode.FUNNY -> transition(PartyStage.WRITE, 35_000)
            PartyMode.SPY -> {
                spy = players.keys.shuffled(random)[(round - 1) % players.size]
                transition(PartyStage.DISCUSS, 120_000)
            }
            null -> error("Нет игры")
        }
    }

    private fun transition(next: PartyStage, duration: Long = 0) {
        stage = next
        deadline = clock() + duration
    }

    fun tick(): Boolean {
        if (!active || pausedAt != null || clock() < deadline) return false
        when (stage) {
            PartyStage.WAIT -> {
                transition(PartyStage.SIGNAL, 5000)
                if (taps.size == players.size) revealReaction()
            }
            PartyStage.SIGNAL -> revealReaction()
            PartyStage.WRITE, PartyStage.DISCUSS -> beginVote()
            PartyStage.VOTE -> revealVote()
            else -> return false
        }
        return true
    }

    private fun validate(player: String, match: String, currentRound: Int) {
        tick()
        require(player in players && match == gameId && currentRound == round) { "Недействительный раунд" }
        check(pausedAt == null) { "Игра на паузе" }
    }

    fun tap(player: String, match: String, currentRound: Int) {
        validate(player, match, currentRound)
        check(mode == PartyMode.REACTION && stage in listOf(PartyStage.WAIT, PartyStage.SIGNAL))
        check(player !in taps) { "Нажатие уже принято" }
        taps[player] = if (stage == PartyStage.WAIT) -1 else (5000 - (deadline - clock())).coerceIn(0, 5000)
        if (stage == PartyStage.SIGNAL && taps.size == players.size) revealReaction()
    }

    fun write(player: String, match: String, currentRound: Int, input: String) {
        validate(player, match, currentRound)
        check(stage == PartyStage.WRITE && player !in entries)
        val text = input.trim().replace(Regex("\\s+"), " ")
        require(text.length in 1..64 && text.none { it.isISOControl() }) { "Введите ответ до 64 символов" }
        if (mode == PartyMode.BLUFF) {
            val fact = PartyPrompts.bluffs[deck[round - 1]]
            require(normalize(text) != normalize(fact.answer)) { "Придумайте другой вариант" }
        }
        require(entries.values.none { normalize(it) == normalize(text) }) { "Такой вариант уже есть" }
        entries[player] = text
        if (entries.size == players.size) beginVote()
    }

    private fun normalize(text: String) = text.trim().lowercase(java.util.Locale.ROOT).replace('ё','е')
        .replace(Regex("[^\\p{L}\\p{N}]"), "")

    private fun beginVote() {
        choices = when (mode) {
            PartyMode.BLUFF -> {
                val fact = PartyPrompts.bluffs[deck[round - 1]]
                val options = entries.map { (id, text) -> PartyChoice(UUID.randomUUID().toString(), text, id) }.toMutableList()
                options.add(PartyChoice(UUID.randomUUID().toString(), fact.answer, truth = true))
                if (entries.size < 2) {
                    for (decoy in fact.decoys) if (options.none { normalize(it.text) == normalize(decoy) }) {
                        options.add(PartyChoice(UUID.randomUUID().toString(), decoy))
                    }
                }
                options.shuffled(random)
            }
            PartyMode.FUNNY -> entries.map { (id, text) -> PartyChoice(UUID.randomUUID().toString(), text, id) }.shuffled(random)
            PartyMode.SPY -> players.map { (id, name) -> PartyChoice(id, name, id) }
            else -> error("Голосование недоступно")
        }
        votes.clear()
        if (choices.size < 2) revealVote() else transition(PartyStage.VOTE, 25_000)
    }

    fun vote(player: String, match: String, currentRound: Int, choiceId: String) {
        validate(player, match, currentRound)
        check(stage == PartyStage.VOTE && player !in votes)
        val choice = choices.firstOrNull { it.id == choiceId } ?: error("Вариант недоступен")
        require(choice.owner != player) { "Нельзя голосовать за себя" }
        votes[player] = choiceId
        if (votes.size == players.size) revealVote()
    }

    private fun revealReaction() {
        val valid = taps.filterValues { it >= 0 }.entries.sortedWith(compareBy({ it.value }, { it.key }))
        val awards = listOf(100, 60, 30)
        for (id in players.keys) {
            val value = taps[id]
            val points = when {
                value == null -> 0
                value < 0 -> -50
                else -> awards.getOrElse(valid.indexOfFirst { it.key == id }.coerceAtLeast(0)) { 0 }
            }
            award(id, points, when { value == null -> "Без нажатия"; value < 0 -> "Фальстарт"; else -> "${value} мс" })
        }
        summary = valid.firstOrNull()?.let { "Первый: ${players[it.key]} · ${it.value} мс" } ?: "Нет правильных нажатий"
        transition(PartyStage.REVEAL)
    }

    private fun revealVote() {
        val gains = players.keys.associateWith { 0 }.toMutableMap()
        when (mode) {
            PartyMode.BLUFF -> {
                for ((voter, id) in votes) {
                    val choice = choices.first { it.id == id }
                    if (choice.truth) gains[voter] = gains.getValue(voter) + 100
                    else choice.owner?.let { gains[it] = gains.getValue(it) + 50 }
                }
                summary = "Правильный ответ: " + PartyPrompts.bluffs[deck[round - 1]].answer
            }
            PartyMode.FUNNY -> {
                for (id in votes.values) choices.first { it.id == id }.owner?.let { gains[it] = gains.getValue(it) + 100 }
                val top = gains.values.maxOrNull() ?: 0
                summary = if (top == 0) "Нет голосов" else "Лучший ответ: " +
                    gains.filterValues { it == top }.keys.joinToString(", ") { players.getValue(it) }
            }
            PartyMode.SPY -> {
                val spyId = requireNotNull(spy)
                val tally = votes.values.groupingBy { it }.eachCount()
                val best = tally.values.maxOrNull() ?: 0
                val leaders = tally.filterValues { it == best }.keys
                val caught = leaders.size == 1 && spyId in leaders
                if (caught) {
                    for ((voter, target) in votes) if (target == spyId && voter != spyId) gains[voter] = 100
                } else gains[spyId] = 150
                summary = (if (caught) "Шпион раскрыт: " else "Шпион остался незамеченным: ") +
                    players.getValue(spyId) + ". Локация: " + PartyPrompts.locations[deck[round - 1]]
            }
            else -> error("Нет голосования")
        }
        for (id in players.keys) award(id, gains.getValue(id), if (id in votes) "Голос учтён" else "Без голоса")
        transition(PartyStage.REVEAL)
    }

    private fun award(player: String, points: Int, message: String) {
        scores[player] = scores.getValue(player) + points
        results[player] = PartyRoundResult(points, message)
    }

    fun pause() {
        tick()
        // Reaction timing must not be manipulated once a round starts.
        check(mode != PartyMode.REACTION && stage in listOf(PartyStage.WRITE, PartyStage.DISCUSS, PartyStage.VOTE) && pausedAt == null)
        pausedAt = clock()
    }
    fun resume() {
        val at = pausedAt ?: error("Игра не на паузе")
        deadline += (clock() - at).coerceAtLeast(0)
        pausedAt = null
    }
    fun skip() {
        tick()
        check(pausedAt == null)
        when (stage) {
            PartyStage.WRITE, PartyStage.DISCUSS -> beginVote()
            PartyStage.VOTE -> revealVote()
            else -> error("Пропуск недоступен")
        }
    }
    fun next() {
        check(stage == PartyStage.REVEAL)
        if (round == requireNotNull(mode).rounds) transition(PartyStage.RESULTS)
        else { round++; open() }
    }
    fun reset() { mode = null; pausedAt = null }

    fun view(): PartyView? {
        val current = mode ?: return null
        tick()
        val submitted = when (stage) {
            PartyStage.WAIT, PartyStage.SIGNAL -> taps.keys
            PartyStage.WRITE -> entries.keys
            PartyStage.VOTE -> votes.keys
            PartyStage.REVEAL -> results.keys
            else -> emptySet()
        }
        val prompt = when (current) {
            PartyMode.REACTION -> when (stage) {
                PartyStage.WAIT -> "Ждите сигнала"; PartyStage.SIGNAL -> "ЖМИ!"; else -> "Результаты реакции"
            }
            PartyMode.BLUFF -> PartyPrompts.bluffs[deck[round - 1]].question
            PartyMode.FUNNY -> PartyPrompts.funny[deck[round - 1]]
            PartyMode.SPY -> if (stage == PartyStage.DISCUSS) "Задавайте друг другу вопросы" else "Кто шпион?"
        }
        return PartyView(current, gameId, round, stage,
            if (stage in listOf(PartyStage.WAIT, PartyStage.REVEAL, PartyStage.RESULTS)) 0 else (deadline - (pausedAt ?: clock())).coerceAtLeast(0),
            pausedAt != null, prompt, when (stage) {
                PartyStage.REVEAL -> choices
                PartyStage.VOTE -> choices.map { it.copy(owner = null, truth = false) }
                else -> emptyList()
            }, scores.toMap(), submitted.toSet(), if (stage == PartyStage.REVEAL) results.toMap() else emptyMap(), summary,
            if (stage == PartyStage.REVEAL) votes.values.groupingBy { it }.eachCount() else emptyMap())
    }

    fun privateView(player: String): PartyPrivate? {
        if (!active || player !in players) return null
        tick()
        val role = if (mode == PartyMode.SPY && stage in listOf(PartyStage.DISCUSS, PartyStage.VOTE)) {
            if (player == spy) "spy" else "civilian"
        } else null
        return PartyPrivate(role, if (role == "civilian") PartyPrompts.locations[deck[round - 1]] else null,
            choices.firstOrNull { it.owner == player }?.id, votes[player])
    }

    fun checkpoint(): PartyCheckpoint? {
        val selected = mode ?: return null
        return PartyCheckpoint(selected, gameId, round, stage, (deadline - (pausedAt ?: clock())).coerceAtLeast(0),
            players.toMap(), scores.toMap(), deck, entries.toMap(), votes.toMap(), taps.toMap(), choices, spy, results.toMap(), summary)
    }

    fun restore(saved: PartyCheckpoint) {
        require(saved.round in 1..saved.mode.rounds && saved.players.size >= saved.mode.minimum)
        mode = saved.mode; gameId = saved.gameId; round = saved.round; stage = saved.stage
        players = LinkedHashMap(saved.players); scores = LinkedHashMap(saved.scores); deck = saved.deck
        entries = LinkedHashMap(saved.entries); votes = LinkedHashMap(saved.votes); taps = LinkedHashMap(saved.taps)
        choices = saved.choices; spy = saved.spy; results = LinkedHashMap(saved.results); summary = saved.summary
        deadline = clock() + saved.remaining
        pausedAt = if (stage in listOf(PartyStage.WRITE, PartyStage.DISCUSS, PartyStage.VOTE)) clock() else null
        // A restored reaction round restarts to avoid measuring downtime.
        if (stage in listOf(PartyStage.WAIT, PartyStage.SIGNAL)) open()
    }
}

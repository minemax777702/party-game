package partygame.game

import java.util.UUID
import kotlin.random.Random

class PartyMatch(private val clock: () -> Long, private val random: Random = Random.Default,
    private val isLearnedWord: (String) -> Boolean = { false },
    private val rememberWords: (Set<String>) -> Unit = {}
) {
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
    private var results = linkedMapOf<String, PartyRoundResult>()
    private var summary = ""
    private val context = object : PartyMatchContext {
        override val clock: () -> Long
            get() = this@PartyMatch.clock
        override val random: kotlin.random.Random
            get() = this@PartyMatch.random
        override val isLearnedWord: (String) -> Boolean
            get() = this@PartyMatch.isLearnedWord
        override val rememberWords: (Set<String>) -> Unit
            get() = this@PartyMatch.rememberWords
        override var mode: PartyMode?
            get() = this@PartyMatch.mode
            set(value) { this@PartyMatch.mode = value }
        override var round: Int
            get() = this@PartyMatch.round
            set(value) { this@PartyMatch.round = value }
        override var stage: PartyStage
            get() = this@PartyMatch.stage
            set(value) { this@PartyMatch.stage = value }
        override var deadline: Long
            get() = this@PartyMatch.deadline
            set(value) { this@PartyMatch.deadline = value }
        override var players: LinkedHashMap<String, String>
            get() = this@PartyMatch.players
            set(value) { this@PartyMatch.players = value }
        override var scores: LinkedHashMap<String, Int>
            get() = this@PartyMatch.scores
            set(value) { this@PartyMatch.scores = value }
        override var deck: List<Int>
            get() = this@PartyMatch.deck
            set(value) { this@PartyMatch.deck = value }
        override var entries: LinkedHashMap<String, String>
            get() = this@PartyMatch.entries
            set(value) { this@PartyMatch.entries = value }
        override var votes: LinkedHashMap<String, String>
            get() = this@PartyMatch.votes
            set(value) { this@PartyMatch.votes = value }
        override var taps: LinkedHashMap<String, Long>
            get() = this@PartyMatch.taps
            set(value) { this@PartyMatch.taps = value }
        override var choices: List<PartyChoice>
            get() = this@PartyMatch.choices
            set(value) { this@PartyMatch.choices = value }
        override var summary: String
            get() = this@PartyMatch.summary
            set(value) { this@PartyMatch.summary = value }
        override val fleetSeconds: Int
            get() = this@PartyMatch.fleetSeconds
        override fun transition(next: PartyStage, duration: Long) = this@PartyMatch.transition(next, duration)
        override fun validate(player: String, match: String, currentRound: Int) = this@PartyMatch.validate(player, match, currentRound)
        override fun award(player: String, points: Int, message: String) = this@PartyMatch.award(player, points, message)
    }

    val active: Boolean get() = mode != null
    var wordSeconds: Int = 45
        private set

    var fleetSeconds: Int = 30
        private set
    fun configureFleet(seconds: Int) {
        check(!active)
        require(seconds in listOf(15, 20, 30, 45, 60))
        fleetSeconds = seconds
    }

    fun configureWordSeconds(seconds: Int) {
        check(!active) { "Изменить время можно только в лобби" }
        require(seconds in listOf(30, 45, 60, 90, 120, 180)) { "Недопустимое время раунда" }
        wordSeconds = seconds
    }

    fun start(selected: PartyMode, participants: Map<String, String>) {
        check(!active)
        require(selected in PartyMode.supported) { "Игра удалена" }
        require(participants.size in selected.minimum..selected.maximum) { "Недостаточно игроков" }
        mode = selected
        gameId = UUID.randomUUID().toString()
        round = 1
        players = LinkedHashMap(participants)
        scores = LinkedHashMap(participants.keys.associateWith { 0 })
        entries.clear(); taps.clear(); votes.clear()
        val size = when (selected) {
            PartyMode.WORD_DUEL -> DuelContent.wordDeck.size
            PartyMode.REACTION, PartyMode.BATTLESHIP -> selected.rounds
            else -> error("Игра удалена")
        }
        deck = (if (selected == PartyMode.WORD_DUEL) DuelContent.wordDeck else (0 until size).toList()).shuffled(random).take(selected.rounds)
        open()
    }

    private fun open() {
        entries.clear(); votes.clear(); taps.clear(); results.clear()
        choices = emptyList(); summary = ""; pausedAt = null
        when (mode) {
            PartyMode.REACTION -> transition(PartyStage.WAIT, random.nextLong(2500, 6501))
            PartyMode.WORD_DUEL -> transition(PartyStage.WORDS, wordSeconds * 1000L)
            PartyMode.BATTLESHIP -> transition(PartyStage.FLEET_SETUP, 120_000)
            else -> error("Игра недоступна")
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
                stage = PartyStage.SIGNAL
                deadline += ReactionRules.signalMillis
                if (taps.size == players.size) context.revealReaction()
            }
            PartyStage.SIGNAL -> context.revealReaction()
            PartyStage.WORDS -> context.beginWordReview()
            PartyStage.WORD_REVIEW -> context.revealWords()
            PartyStage.FLEET_SETUP -> {
                for (id in players.keys) if (id !in votes) {
                    if (FleetRules.valid(context.fleet(id))) votes[id] = "ready"
                }
                if (votes.size == players.size) context.beginFleet()
                else {
                    val winner = players.keys.singleOrNull { it in votes }
                    if (winner != null) scores[winner] = 20
                    summary = winner?.let { "Победитель: ${players.getValue(it)} · соперник не подготовил флот" } ?: "Время расстановки истекло. Ничья."
                    transition(PartyStage.RESULTS)
                }
            }
            PartyStage.FLEET_FIRE -> {
                val id = entries.getValue("turn")
                summary = "${players.getValue(id)} · время хода истекло"
                entries["turn"] = context.opponent(id)
                entries.remove("lastShot")
                entries.remove("lastTarget")
                transition(PartyStage.FLEET_FIRE,fleetSeconds * 1000L)
            }
            else -> return false
        }
        return true
    }

    private fun validate(player: String, match: String, currentRound: Int) {
        tick()
        require(player in players && match == gameId && currentRound == round) { "Недействительный раунд" }
        check(pausedAt == null) { "Игра на паузе" }
    }

    fun tap(player: String, match: String, currentRound: Int) = context.gameTap(player, match, currentRound)

    fun arrangeFleet(player: String, match: String, currentRound: Int, ships: List<List<Int>>) = context.gameArrangeFleet(player, match, currentRound, ships)
    fun randomizeFleet(player: String, match: String, currentRound: Int) = context.gameRandomizeFleet(player, match, currentRound)
    fun readyFleet(player: String, match: String, currentRound: Int) = context.gameReadyFleet(player, match, currentRound)
    fun shootFleet(player: String, match: String, currentRound: Int, cell: Int) = context.gameShootFleet(player, match, currentRound, cell)

    fun confirmWords(player: String, match: String, currentRound: Int, excluded: List<String>) = context.gameConfirmWords(player, match, currentRound, excluded)
    fun word(player: String, match: String, currentRound: Int, input: String) = context.gameWord(player, match, currentRound, input)
    fun doneWords(player: String, match: String, currentRound: Int) = context.gameDoneWords(player, match, currentRound)


    private fun award(player: String, points: Int, message: String) {
        scores[player] = scores.getValue(player) + points
        results[player] = PartyRoundResult(points, message)
    }

    fun pause() {
        tick()
        // Reaction timing must not be manipulated once a round starts.
        check(mode != PartyMode.REACTION && stage in listOf(PartyStage.WORDS, PartyStage.WORD_REVIEW, PartyStage.FLEET_SETUP, PartyStage.FLEET_FIRE) && pausedAt == null)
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
            PartyStage.WORDS -> context.beginWordReview()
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
            PartyStage.WORDS -> votes.keys
            PartyStage.WORD_REVIEW -> players.keys.filter(context::reviewComplete).toSet()
            PartyStage.FLEET_SETUP -> votes.keys
            PartyStage.REVEAL -> results.keys
            else -> emptySet()
        }
        val prompt = when (current) {
            PartyMode.REACTION -> when (stage) {
                PartyStage.WAIT -> "Ждите сигнала"; PartyStage.SIGNAL -> "ЖМИ!"; else -> "Результаты реакции"
            }
            PartyMode.WORD_DUEL -> "Составляйте слова из букв"
            PartyMode.BATTLESHIP -> if (stage == PartyStage.FLEET_SETUP) "Расставьте корабли" else "Морской бой"
            else -> error("Игра удалена")
        }
        return PartyView(current, gameId, round, stage,
            if (stage in listOf(PartyStage.WAIT, PartyStage.REVEAL, PartyStage.RESULTS)) 0 else (deadline - (pausedAt ?: clock())).coerceAtLeast(0),
            pausedAt != null, prompt, when (stage) {
                PartyStage.REVEAL -> choices
                else -> emptyList()
            }, scores.toMap(), submitted.toSet(), if (stage == PartyStage.REVEAL) results.toMap() else emptyMap(), summary,
            if (stage == PartyStage.FLEET_FIRE) entries["turn"] else null,
            if (current == PartyMode.WORD_DUEL) DuelContent.words[deck[round - 1]].first else null,
            if (current == PartyMode.REACTION) when (stage) {
                PartyStage.WAIT -> deadline
                PartyStage.SIGNAL -> deadline - ReactionRules.signalMillis
                else -> null
            } else null,
            if (current == PartyMode.BATTLESHIP) players.keys.associateWith { context.fleetMarks(it,false) } else emptyMap(),
            if (current == PartyMode.BATTLESHIP && stage != PartyStage.FLEET_SETUP) players.keys.associateWith { context.remainingShips(it) } else emptyMap(),
            if (current == PartyMode.BATTLESHIP) entries["lastShot"]?.toIntOrNull() else null,
            if (current == PartyMode.BATTLESHIP) entries["lastTarget"] else null)
    }

    fun privateView(player: String): PartyPrivate? {
        if (!active || player !in players) return null
        tick()
        return PartyPrivate(if (mode == PartyMode.WORD_DUEL) context.submittedWords(player).filter { context.reviewStatus(player, it) != "rejected" } else emptyList(),
            if (mode == PartyMode.WORD_DUEL) context.submittedWords(player).filter { context.reviewStatus(player, it) == "rejected" }.map { WordReview(it, "rejected") } else emptyList(),
            if (mode == PartyMode.WORD_DUEL && stage == PartyStage.WORD_REVIEW) players.keys.filter { it != player }
                .flatMap { owner -> context.submittedWords(owner).map { WordReview(it, context.reviewStatus(owner, it), context.knownWord(it)) } } else emptyList(),
            if (mode == PartyMode.BATTLESHIP) context.fleet(player) else emptyList())
    }

    fun checkpoint(): PartyCheckpoint? {
        val selected = mode ?: return null
        return PartyCheckpoint(selected, gameId, round, stage, (deadline - (pausedAt ?: clock())).coerceAtLeast(0),
            players.toMap(), scores.toMap(), deck, entries.toMap(), votes.toMap(), taps.toMap(), choices, results.toMap(), summary)
    }

    fun restore(saved: PartyCheckpoint) {
        require(saved.mode in PartyMode.supported)
        require(saved.round in 1..saved.mode.rounds && saved.players.size in saved.mode.minimum..saved.mode.maximum)
        mode = saved.mode; gameId = saved.gameId; round = saved.round; stage = saved.stage
        players = LinkedHashMap(saved.players); scores = LinkedHashMap(saved.scores); deck = saved.deck
        entries = LinkedHashMap(saved.entries); votes = LinkedHashMap(saved.votes); taps = LinkedHashMap(saved.taps)
        choices = saved.choices; results = LinkedHashMap(saved.results); summary = saved.summary
        deadline = clock() + saved.remaining
        pausedAt = if (stage in listOf(PartyStage.WORDS, PartyStage.WORD_REVIEW, PartyStage.FLEET_SETUP, PartyStage.FLEET_FIRE)) clock() else null
        // A restored reaction round restarts to avoid measuring downtime.
        if (stage in listOf(PartyStage.WAIT, PartyStage.SIGNAL)) open()
    }
}

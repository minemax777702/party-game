package partygame.game

import java.io.Serializable
import java.util.UUID
import kotlin.random.Random

enum class PartyMode(val title: String, val minimum: Int, val rounds: Int, val maximum: Int = 8) {
    REACTION("Битва на реакцию", 2, 5),
    BLUFF("Правда или ложь", 3, 5),
    FUNNY("Самый смешной ответ", 3, 5),
    SPY("Шпион", 4, 3),
    AUCTION("Аукцион", 2, 8, 2),
    TERRITORY("Битва территорий", 2, 34, 2),
    WORD_DUEL("Словесная дуэль", 2, 5, 2),
    COLOR_TRAP("Цветовая ловушка", 2, 10, 2),
    BATTLESHIP("Морской бой", 2, 200, 2)
}

enum class PartyStage { WAIT, SIGNAL, WRITE, DISCUSS, VOTE, BID, CLAIM, WORDS, WORD_REVIEW, COLOR, FLEET_SETUP, FLEET_FIRE, REVEAL, RESULTS }
data class PartyChoice(val id: String, val text: String, val owner: String? = null, val truth: Boolean = false) : Serializable
data class PartyRoundResult(val points: Int, val message: String) : Serializable
data class PartyCheckpoint(
    val mode: PartyMode, val gameId: String, val round: Int, val stage: PartyStage,
    val remaining: Long, val players: Map<String, String>, val scores: Map<String, Int>,
    val deck: List<Int>, val entries: Map<String, String>, val votes: Map<String, String>,
    val taps: Map<String, Long>, val choices: List<PartyChoice>, val spy: String?,
    val results: Map<String, PartyRoundResult>, val summary: String
) : Serializable
data class AuctionPurchase(val round: Int, val title: String, val price: Int, val value: Int)
data class AuctionAccount(val cash: Int, val assets: Int, val balance: Int, val purchases: List<AuctionPurchase>)
data class PartyView(
    val mode: PartyMode, val gameId: String, val round: Int, val stage: PartyStage,
    val remaining: Long, val paused: Boolean, val prompt: String, val choices: List<PartyChoice>,
    val scores: Map<String, Int>, val submitted: Set<String>, val results: Map<String, PartyRoundResult>,
    val summary: String, val voteCounts: Map<String, Int>, val board: List<String?> = emptyList(),
    val turn: String? = null, val legalCells: List<Int> = emptyList(), val budgets: Map<String, Int> = emptyMap(),
    val colorWord: String? = null, val ink: String? = null, val letters: String? = null,
    val accounts: Map<String, AuctionAccount> = emptyMap(), val estimate: String? = null,
    val signalAt: Long? = null,
    val fleets: Map<String, List<String>> = emptyMap(), val shipsLeft: Map<String, Int> = emptyMap(), val lastShot: Int? = null, val lastTarget: String? = null
)
data class WordReview(val word: String, val status: String, val known: Boolean = false)
data class PartyPrivate(val role: String?, val location: String?, val ownChoice: String?, val selected: String?, val words: List<String> = emptyList(), val pendingWords: List<WordReview> = emptyList(), val reviewWords: List<WordReview> = emptyList(), val fleet: List<List<Int>> = emptyList())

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
    private var spy: String? = null
    private var results = linkedMapOf<String, PartyRoundResult>()
    private var summary = ""
    val active: Boolean get() = mode != null
    var wordSeconds: Int = 45
        private set

    var fleetSeconds: Int = 30
        private set
    var fleetDifficulty: Int = 1
        private set
    fun configureFleet(seconds: Int, difficulty: Int) {
        check(!active)
        require(seconds in listOf(15, 20, 30, 45, 60) && difficulty in 0..2)
        fleetSeconds = seconds; fleetDifficulty = difficulty
    }

    fun configureWordSeconds(seconds: Int) {
        check(!active) { "Изменить время можно только в лобби" }
        require(seconds in listOf(30, 45, 60, 90, 120, 180)) { "Недопустимое время раунда" }
        wordSeconds = seconds
    }

    fun start(selected: PartyMode, participants: Map<String, String>) {
        check(!active)
        require(participants.size in selected.minimum..selected.maximum) { "Недостаточно игроков" }
        mode = selected
        gameId = UUID.randomUUID().toString()
        round = 1
        players = LinkedHashMap(participants)
        scores = LinkedHashMap(participants.keys.associateWith { 0 })
        entries.clear(); taps.clear(); votes.clear()
        val size = when (selected) {
            PartyMode.BLUFF -> PartyPrompts.bluffs.size
            PartyMode.FUNNY -> PartyPrompts.funny.size
            PartyMode.SPY -> PartyPrompts.locations.size
            PartyMode.AUCTION -> DuelContent.lots.size
            PartyMode.WORD_DUEL -> DuelContent.wordDeck.size
            PartyMode.COLOR_TRAP -> 12
            PartyMode.TERRITORY, PartyMode.REACTION, PartyMode.BATTLESHIP -> selected.rounds
        }
        deck = (if (selected == PartyMode.WORD_DUEL) DuelContent.wordDeck else (0 until size).toList()).shuffled(random).take(selected.rounds)
        if (selected == PartyMode.TERRITORY) {
            entries["0"] = players.keys.first()
            entries["35"] = players.keys.last()
            players.keys.forEach { scores[it] = 1 }
            transition(PartyStage.CLAIM, 20_000)
        } else open()
    }

    private fun open() {
        entries.clear(); votes.clear(); if (mode != PartyMode.AUCTION) taps.clear(); results.clear()
        choices = emptyList(); spy = null; summary = ""; pausedAt = null
        when (mode) {
            PartyMode.REACTION -> transition(PartyStage.WAIT, random.nextLong(2500, 6501))
            PartyMode.BLUFF, PartyMode.FUNNY -> transition(PartyStage.WRITE, 35_000)
            PartyMode.SPY -> {
                spy = players.keys.shuffled(random)[(round - 1) % players.size]
                transition(PartyStage.DISCUSS, 120_000)
            }
            PartyMode.AUCTION -> transition(PartyStage.BID, 20_000)
            PartyMode.WORD_DUEL -> transition(PartyStage.WORDS, wordSeconds * 1000L)
            PartyMode.COLOR_TRAP -> {
                val index = deck[round - 1]
                choices = DuelContent.colors.mapIndexed { i, color -> PartyChoice(i.toString(), color, truth = i == index % 4) }.shuffled(random)
                transition(PartyStage.COLOR, 8_000)
            }
            PartyMode.BATTLESHIP -> transition(PartyStage.FLEET_SETUP, 120_000)
            PartyMode.TERRITORY -> error("Поле уже создано")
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
                stage = PartyStage.SIGNAL
                deadline += 5000
                if (taps.size == players.size) revealReaction()
            }
            PartyStage.SIGNAL -> revealReaction()
            PartyStage.WRITE, PartyStage.DISCUSS -> beginVote()
            PartyStage.VOTE -> revealVote()
            PartyStage.BID -> revealAuction()
            PartyStage.CLAIM -> advanceTerritory()
            PartyStage.WORDS -> beginWordReview()
            PartyStage.WORD_REVIEW -> revealWords()
            PartyStage.COLOR -> revealColor()
            PartyStage.FLEET_SETUP -> {
                for (id in players.keys) if (id !in votes) { saveFleet(id,FleetRules.randomFleet(random)); votes[id] = "ready" }
                beginFleet()
            }
            PartyStage.FLEET_FIRE -> {
                val id = entries.getValue("turn")
                fire(id, FleetRules.target(fleetMarks(opponent(id),false),0,random))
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

    private fun budget(id: String): Int = 500 + scores.getValue(id)

    // The existing checkpoint stores cumulative spend and profit; ledger keys retain
    // individual purchases without changing the serialized checkpoint class.
    private fun auctionAccount(id: String): AuctionAccount {
        val spent = (taps[id] ?: 0L).toInt()
        val assets = spent + scores.getValue(id)
        val purchases = deck.mapIndexedNotNull { index, lotIndex ->
            val price = taps["lot:${index + 1}:$id"]?.toInt() ?: return@mapIndexedNotNull null
            val lot = DuelContent.lots[lotIndex]
            AuctionPurchase(index + 1, lot.first, price, lot.second)
        }
        return AuctionAccount(budget(id), assets, budget(id), purchases)
    }

    fun bid(player: String, match: String, currentRound: Int, amount: Int) {
        validate(player, match, currentRound)
        check(stage == PartyStage.BID && player !in entries)
        require(amount in 0..budget(player)) { "Ставка превышает бюджет" }
        entries[player] = amount.toString()
        if (entries.size == players.size) revealAuction()
    }

    private fun revealAuction() {
        val lot = DuelContent.lots[deck[round - 1]]
        val bids = players.keys.associateWith { entries[it]?.toInt() ?: 0 }
        val highest = bids.values.maxOrNull() ?: 0
        val winners = bids.filterValues { it == highest && highest > 0 }.keys
        val winner = winners.singleOrNull()
        for (id in players.keys) {
            val won = id == winner
            if (won) {
                taps[id] = (taps[id] ?: 0L) + highest
                taps["lot:$round:$id"] = highest.toLong()
            }
            award(id, if (won) lot.second - highest else 0,
                "Ставка: ${bids.getValue(id)} · " + if (won) "Начислено ${lot.second}" else "Лот не получен")
        }
        summary = "Оценка: ${lot.second}. " + (winner?.let { "${players.getValue(it)} купил за $highest" } ?: "Лот не продан")
        transition(PartyStage.REVEAL)
    }

    private fun turnPlayer(): String = players.keys.elementAt((round - 1) % players.size)

    private fun legal(player: String): List<Int> {
        val owned = entries.filterValues { it == player }.keys.map(String::toInt)
        return owned.flatMap { index ->
            val x = index % 6; val y = index / 6
            listOfNotNull(if (x > 0) index - 1 else null, if (x < 5) index + 1 else null,
                if (y > 0) index - 6 else null, if (y < 5) index + 6 else null)
        }.distinct().filter { it.toString() !in entries }.sorted()
    }

    fun claim(player: String, match: String, currentRound: Int, cell: Int) {
        validate(player, match, currentRound)
        check(stage == PartyStage.CLAIM && player == turnPlayer()) { "Сейчас ход другого игрока" }
        require(cell in legal(player)) { "Эту клетку нельзя захватить" }
        entries[cell.toString()] = player
        scores[player] = scores.getValue(player) + 1
        advanceTerritory()
    }

    private fun advanceTerritory() {
        if (entries.size == 36 || players.keys.all { legal(it).isEmpty() } || round >= 34) {
            summary = "Захвачено клеток: " + players.keys.joinToString(" · ") { "${players.getValue(it)} — ${scores.getValue(it)}" }
            transition(PartyStage.RESULTS)
            return
        }
        round++
        if (legal(turnPlayer()).isEmpty()) {
            if (round >= 34) { transition(PartyStage.RESULTS); return }
            round++
        }
        transition(PartyStage.CLAIM, 20_000)
    }

    private fun opponent(id: String): String = players.keys.single { it != id }
    private fun fleet(id: String): List<List<Int>> = entries["fleet:$id"]?.split(";")?.filter { it.isNotEmpty() }?.map { ship -> ship.split(",").map(String::toInt) }.orEmpty()
    private fun saveFleet(id: String, ships: List<List<Int>>) { entries["fleet:$id"] = ships.joinToString(";") { it.joinToString(",") } }
    private fun shots(id: String): Set<Int> = entries["shots:$id"]?.split(",")?.filter { it.isNotEmpty() }?.map(String::toInt)?.toSet().orEmpty()
    private fun fleetMarks(id: String, own: Boolean): List<String> = FleetRules.marks(fleet(id),shots(id),own)
    private fun remainingShips(id: String): Int = fleet(id).count { ship -> !ship.all(shots(id)::contains) }
    fun arrangeFleet(player: String, match: String, currentRound: Int, ships: List<List<Int>>) {
        validate(player,match,currentRound)
        check(stage == PartyStage.FLEET_SETUP && player !in votes)
        require(FleetRules.valid(ships,false)) { "Корабли пересекаются, соприкасаются или выходят за поле" }
        saveFleet(player,ships)
    }
    fun randomizeFleet(player: String, match: String, currentRound: Int) {
        arrangeFleet(player,match,currentRound,FleetRules.randomFleet(random))
    }
    fun readyFleet(player: String, match: String, currentRound: Int) {
        validate(player,match,currentRound)
        check(stage == PartyStage.FLEET_SETUP && player !in votes)
        require(FleetRules.valid(fleet(player))) { "Расставьте все 10 кораблей" }
        votes[player] = "ready"
        if (votes.size == players.size) beginFleet()
    }
    private fun beginFleet() {
        entries["turn"] = players.keys.random(random)
        transition(PartyStage.FLEET_FIRE,fleetSeconds * 1000L)
    }
    fun shootFleet(player: String, match: String, currentRound: Int, cell: Int) {
        validate(player,match,currentRound)
        check(stage == PartyStage.FLEET_FIRE && entries["turn"] == player) { "Сейчас ход другого игрока" }
        fire(player,cell)
    }
    private fun fire(player: String, cell: Int) {
        val target = opponent(player)
        require(cell in 0..99 && fleetMarks(target,false)[cell] == "unknown") { "Выберите свободную клетку" }
        val ships = fleet(target)
        val hits = shots(target) + cell
        entries["shots:$target"] = hits.joinToString(",")
        entries["lastShot"] = cell.toString()
        entries["lastTarget"] = target
        val hit = ships.any { cell in it }
        val sunk = ships.any { cell in it && it.all(hits::contains) }
        summary = "${players.getValue(player)} · ${"АБВГДЕЖЗИК"[cell%10]}${cell/10+1}: " + when { sunk -> "Потоплен"; hit -> "Попадание"; else -> "Мимо" }
        if (hit) scores[player] = scores.getValue(player) + 1
        if (remainingShips(target) == 0) {
            summary = "Победитель: ${players.getValue(player)}"
            transition(PartyStage.RESULTS)
        } else {
            if (!hit) entries["turn"] = target
            round++
            transition(PartyStage.FLEET_FIRE,fleetSeconds * 1000L)
        }
    }

    private fun wordList(player: String): List<String> = entries[player]?.split("|")?.filter { it.isNotEmpty() }.orEmpty()

    private fun submittedWords(player: String): List<String> =
        (wordList(player) + entries["pending:$player"]?.split("|").orEmpty().filter { it.isNotEmpty() }).distinct()

    private fun reviewKey(owner: String, word: String) = "review:$owner:$word"

    private fun reviewStatus(owner: String, word: String): String =
        votes[reviewKey(owner, word)] ?: if (stage in listOf(PartyStage.REVEAL, PartyStage.RESULTS)) "accepted" else "pending"

    private fun knownWord(word: String): Boolean =
        word in DuelContent.words[deck[round - 1]].second || isLearnedWord(word)

    private fun beginWordReview() {
        votes.clear()
        if (players.keys.any { submittedWords(it).isNotEmpty() }) transition(PartyStage.WORD_REVIEW, 60_000)
        else revealWords()
    }

    private fun reviewComplete(player: String): Boolean = votes[player] == "confirmed"

    fun confirmWords(player: String, match: String, currentRound: Int, excluded: List<String>) {
        validate(player, match, currentRound)
        check(stage == PartyStage.WORD_REVIEW && mode == PartyMode.WORD_DUEL)
        check(!reviewComplete(player)) { "Список уже подтверждён" }
        val owner = players.keys.single { it != player }
        val words = submittedWords(owner)
        require(excluded.size == excluded.distinct().size && excluded.all { it in words }) {
            "В списке есть недоступные слова"
        }
        val rejected = excluded.toSet()
        for (word in words) votes[reviewKey(owner, word)] = if (word in rejected) "rejected" else "accepted"
        votes[player] = "confirmed"
        if (players.keys.all(::reviewComplete)) {
            val accepted = players.keys.flatMap { id ->
                submittedWords(id).filter { reviewStatus(id, it) == "accepted" }
            }.toSet()
            val disputed = players.keys.flatMap { id ->
                submittedWords(id).filter { reviewStatus(id, it) == "rejected" }
            }.toSet()
            rememberWords(accepted - disputed)
            revealWords()
        }
    }

    fun word(player: String, match: String, currentRound: Int, input: String) {
        validate(player, match, currentRound)
        check(stage == PartyStage.WORDS && player !in votes)
        val text = input.trim().lowercase(java.util.Locale.ROOT).replace('ё','е')
        val puzzle = DuelContent.words[deck[round - 1]]
        require(text.length in 3..puzzle.first.length && text.all { it in 'а'..'я' }) { "Введите слово из русских букв, не короче трёх символов" }
        require(text !in submittedWords(player)) { "Вы уже ввели это слово" }
        val available = puzzle.first.lowercase(java.util.Locale.ROOT).replace('ё', 'е').groupingBy { it }.eachCount()
        require(text.groupingBy { it }.eachCount().all { (letter, count) -> count <= (available[letter] ?: 0) }) { "В исходном слове недостаточно таких букв" }
        require(submittedWords(player).size < 100) { "Лимит слов за раунд — 100" }
        entries[player] = (submittedWords(player) + text).joinToString("|")
        entries.remove("pending:$player")
    }

    fun doneWords(player: String, match: String, currentRound: Int) {
        validate(player, match, currentRound)
        check(stage == PartyStage.WORDS && player !in votes)
        votes[player] = "done"
        if (votes.size == players.size) beginWordReview()
    }

    private fun revealWords() {
        for (id in players.keys) {
            val words = submittedWords(id).filter { reviewStatus(id, it) != "rejected" }
            award(id, words.sumOf { it.length * 10 }, "Слов: ${words.size}")
        }
        choices = players.keys.map { id -> PartyChoice(id, "Слов: ${submittedWords(id).count { reviewStatus(id, it) != "rejected" }}", id) }
        summary = "10 очков за каждую букву принятого слова"
        transition(PartyStage.REVEAL)
    }

    fun color(player: String, match: String, currentRound: Int, choice: String) {
        validate(player, match, currentRound)
        check(stage == PartyStage.COLOR && player !in votes)
        require(choices.any { it.id == choice })
        votes[player] = choice
        taps[player] = (8000 - (deadline - clock())).coerceIn(0, 8000)
        if (votes.size == players.size) revealColor()
    }

    private fun revealColor() {
        val correct = choices.single { it.truth }.id
        for (id in players.keys) {
            val elapsed = taps[id]
            val points = if (votes[id] == correct && elapsed != null) 100 + ((8000 - elapsed) * 50 / 8000).toInt() else 0
            award(id, points, when { elapsed == null -> "Без ответа"; points > 0 -> "Верно · ${elapsed} мс"; else -> "Неверно" })
        }
        summary = "Цвет надписи: " + DuelContent.colors[correct.toInt()]
        transition(PartyStage.REVEAL)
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
        check(mode != PartyMode.REACTION && stage in listOf(PartyStage.WRITE, PartyStage.DISCUSS, PartyStage.VOTE, PartyStage.BID, PartyStage.WORDS, PartyStage.WORD_REVIEW, PartyStage.CLAIM, PartyStage.COLOR, PartyStage.FLEET_SETUP, PartyStage.FLEET_FIRE) && pausedAt == null)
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
            PartyStage.BID -> revealAuction()
            PartyStage.WORDS -> beginWordReview()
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
            PartyStage.WRITE, PartyStage.BID -> entries.keys
            PartyStage.WORDS, PartyStage.COLOR -> votes.keys
            PartyStage.WORD_REVIEW -> players.keys.filter(::reviewComplete).toSet()
            PartyStage.FLEET_SETUP -> votes.keys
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
            PartyMode.AUCTION -> DuelContent.lots[deck[round - 1]].first
            PartyMode.TERRITORY -> "Захватывайте соседние клетки"
            PartyMode.WORD_DUEL -> "Составляйте слова из букв"
            PartyMode.COLOR_TRAP -> "Выберите цвет надписи, а не слово"
            PartyMode.BATTLESHIP -> if (stage == PartyStage.FLEET_SETUP) "Расставьте корабли" else "Морской бой"
        }
        return PartyView(current, gameId, round, stage,
            if (stage in listOf(PartyStage.WAIT, PartyStage.REVEAL, PartyStage.RESULTS)) 0 else (deadline - (pausedAt ?: clock())).coerceAtLeast(0),
            pausedAt != null, prompt, when (stage) {
                PartyStage.REVEAL -> choices
                PartyStage.VOTE, PartyStage.COLOR -> choices.map { it.copy(owner = null, truth = false) }
                else -> emptyList()
            }, if (current == PartyMode.AUCTION) players.keys.associateWith { auctionAccount(it).balance } else scores.toMap(), submitted.toSet(), if (stage == PartyStage.REVEAL) results.toMap() else emptyMap(), summary,
            if (stage == PartyStage.REVEAL && current in listOf(PartyMode.BLUFF, PartyMode.FUNNY, PartyMode.SPY)) votes.values.groupingBy { it }.eachCount() else emptyMap(),
            if (current == PartyMode.TERRITORY) (0..35).map { entries[it.toString()] } else emptyList(),
            if (stage == PartyStage.CLAIM) turnPlayer() else if (stage == PartyStage.FLEET_FIRE) entries["turn"] else null,
            if (stage == PartyStage.CLAIM) legal(turnPlayer()) else emptyList(),
            if (current == PartyMode.AUCTION) players.keys.associateWith { budget(it) } else emptyMap(),
            if (current == PartyMode.COLOR_TRAP) DuelContent.colors[(deck[round - 1] / 4 + deck[round - 1] % 4 + 1) % 4] else null,
            if (current == PartyMode.COLOR_TRAP) DuelContent.inks[deck[round - 1] % 4] else null,
            if (current == PartyMode.WORD_DUEL) DuelContent.words[deck[round - 1]].first else null,
            if (current == PartyMode.AUCTION) players.keys.associateWith { auctionAccount(it) } else emptyMap(),
            if (current == PartyMode.AUCTION && stage == PartyStage.BID) {
                val lower = DuelContent.lots[deck[round - 1]].second / 50 * 50
                "$lower–${lower + 49}"
            } else null,
            if (current == PartyMode.REACTION) when (stage) {
                PartyStage.WAIT -> deadline
                PartyStage.SIGNAL -> deadline - 5000
                else -> null
            } else null,
            if (current == PartyMode.BATTLESHIP) players.keys.associateWith { fleetMarks(it,false) } else emptyMap(),
            if (current == PartyMode.BATTLESHIP && stage != PartyStage.FLEET_SETUP) players.keys.associateWith { remainingShips(it) } else emptyMap(),
            if (current == PartyMode.BATTLESHIP) entries["lastShot"]?.toIntOrNull() else null,
            if (current == PartyMode.BATTLESHIP) entries["lastTarget"] else null)
    }

    fun privateView(player: String): PartyPrivate? {
        if (!active || player !in players) return null
        tick()
        val role = if (mode == PartyMode.SPY && stage in listOf(PartyStage.DISCUSS, PartyStage.VOTE)) {
            if (player == spy) "spy" else "civilian"
        } else null
        return PartyPrivate(role, if (role == "civilian") PartyPrompts.locations[deck[round - 1]] else null,
            choices.firstOrNull { it.owner == player }?.id, votes[player], if (mode == PartyMode.WORD_DUEL) submittedWords(player).filter { reviewStatus(player, it) != "rejected" } else emptyList(),
            if (mode == PartyMode.WORD_DUEL) submittedWords(player).filter { reviewStatus(player, it) == "rejected" }.map { WordReview(it, "rejected") } else emptyList(),
            if (mode == PartyMode.WORD_DUEL && stage == PartyStage.WORD_REVIEW) players.keys.filter { it != player }
                .flatMap { owner -> submittedWords(owner).map { WordReview(it, reviewStatus(owner, it), knownWord(it)) } } else emptyList(),
            if (mode == PartyMode.BATTLESHIP) fleet(player) else emptyList())
    }

    fun checkpoint(): PartyCheckpoint? {
        val selected = mode ?: return null
        return PartyCheckpoint(selected, gameId, round, stage, (deadline - (pausedAt ?: clock())).coerceAtLeast(0),
            players.toMap(), scores.toMap(), deck, entries.toMap(), votes.toMap(), taps.toMap(), choices, spy, results.toMap(), summary)
    }

    fun restore(saved: PartyCheckpoint) {
        require(saved.round in 1..saved.mode.rounds && saved.players.size in saved.mode.minimum..saved.mode.maximum)
        mode = saved.mode; gameId = saved.gameId; round = saved.round; stage = saved.stage
        players = LinkedHashMap(saved.players); scores = LinkedHashMap(saved.scores); deck = saved.deck
        entries = LinkedHashMap(saved.entries); votes = LinkedHashMap(saved.votes); taps = LinkedHashMap(saved.taps)
        choices = saved.choices; spy = saved.spy; results = LinkedHashMap(saved.results); summary = saved.summary
        deadline = clock() + saved.remaining
        pausedAt = if (stage in listOf(PartyStage.WRITE, PartyStage.DISCUSS, PartyStage.VOTE, PartyStage.BID, PartyStage.WORDS, PartyStage.WORD_REVIEW, PartyStage.CLAIM, PartyStage.COLOR, PartyStage.FLEET_SETUP, PartyStage.FLEET_FIRE)) clock() else null
        // A restored reaction round restarts to avoid measuring downtime.
        if (stage in listOf(PartyStage.WAIT, PartyStage.SIGNAL)) open()
    }
}

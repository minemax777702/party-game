package partygame.game

fun PartyMatchContext.wordList(player: String): List<String> = entries[player]?.split("|")?.filter { it.isNotEmpty() }.orEmpty()

fun PartyMatchContext.submittedWords(player: String): List<String> =
    (wordList(player) + entries["pending:$player"]?.split("|").orEmpty().filter { it.isNotEmpty() }).distinct()

fun PartyMatchContext.reviewKey(owner: String, word: String) = "review:$owner:$word"

fun PartyMatchContext.reviewStatus(owner: String, word: String): String =
    votes[reviewKey(owner, word)] ?: if (stage in listOf(PartyStage.REVEAL, PartyStage.RESULTS)) "accepted" else "pending"

fun PartyMatchContext.knownWord(word: String): Boolean =
    word in DuelContent.words[deck[round - 1]].second || isLearnedWord(word)

fun PartyMatchContext.beginWordReview() {
    votes.clear()
    if (players.keys.any { submittedWords(it).isNotEmpty() }) transition(PartyStage.WORD_REVIEW, 60_000)
    else revealWords()
}

fun PartyMatchContext.reviewComplete(player: String): Boolean = votes[player] == "confirmed"

fun PartyMatchContext.gameConfirmWords(player: String, match: String, currentRound: Int, excluded: List<String>) {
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

fun PartyMatchContext.gameWord(player: String, match: String, currentRound: Int, input: String) {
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

fun PartyMatchContext.gameDoneWords(player: String, match: String, currentRound: Int) {
    validate(player, match, currentRound)
    check(stage == PartyStage.WORDS && player !in votes)
    votes[player] = "done"
    if (votes.size == players.size) beginWordReview()
}

fun PartyMatchContext.revealWords() {
    for (id in players.keys) {
        val words = submittedWords(id).filter { reviewStatus(id, it) != "rejected" }
        award(id, words.sumOf { it.length * 10 }, "Слов: ${words.size}")
    }
    choices = players.keys.map { id -> PartyChoice(id, "Слов: ${submittedWords(id).count { reviewStatus(id, it) != "rejected" }}", id) }
    summary = "10 очков за каждую букву принятого слова"
    transition(PartyStage.REVEAL)
}


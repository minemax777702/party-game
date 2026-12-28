package partygame.game

internal typealias WordContext = PartyMatchContext<WordDuelState, WordDuelSettings>
internal fun WordContext.submittedWords(player: String): List<String> = state.words[player].orEmpty()

internal fun WordContext.reviewStatus(owner: String, word: String): ReviewStatus =
    state.reviews[owner]?.get(word) ?: if (phase != MatchPhase.PLAYING) ReviewStatus.ACCEPTED else ReviewStatus.PENDING

internal fun WordContext.beginWordReview() {
    state.done.clear()
    if (players.keys.any { submittedWords(it).isNotEmpty() }) {
        state.stage = WordStage.WORD_REVIEW
        transition(MatchPhase.PLAYING, 60_000)
    } else revealWords()
}

internal fun WordContext.gameConfirmWords(player: String, match: String, currentRound: Int, excluded: List<String>, rememberWords: (Set<String>) -> Unit) {
    validate(player, match, currentRound)
    check(phase == MatchPhase.PLAYING && state.stage == WordStage.WORD_REVIEW)
    check(player !in state.confirmed) { "Список уже подтверждён" }
    val owner = players.keys.single { it != player }
    val words = submittedWords(owner)
    require(excluded.size == excluded.distinct().size && excluded.all { it in words }) { "В списке есть недоступные слова" }
    val rejected = excluded.toSet()
    state.reviews[owner] = words.associateWith { if (it in rejected) ReviewStatus.REJECTED else ReviewStatus.ACCEPTED }
    state.confirmed.add(player)
    if (state.confirmed.containsAll(players.keys)) {
        val accepted = players.keys.flatMap { id ->
            submittedWords(id).filter { reviewStatus(id, it) == ReviewStatus.ACCEPTED }
        }.toSet()
        val disputed = players.keys.flatMap { id ->
            submittedWords(id).filter { reviewStatus(id, it) == ReviewStatus.REJECTED }
        }.toSet()
        rememberWords(accepted - disputed)
        revealWords()
    }
}

internal fun WordContext.gameWord(player: String, match: String, currentRound: Int, input: String) {
    validate(player, match, currentRound)
    check(phase == MatchPhase.PLAYING && state.stage == WordStage.WORDS && player !in state.done)
    val text = input.trim().lowercase(java.util.Locale.ROOT).replace('ё','е')
    val puzzle = DuelContent.words[state.deck[round - 1]]
    require(text.length in 3..puzzle.first.length && text.all { it in 'а'..'я' }) { "Введите слово из русских букв, не короче трёх символов" }
    require(text !in submittedWords(player)) { "Вы уже ввели это слово" }
    val available = puzzle.first.lowercase(java.util.Locale.ROOT).replace('ё','е').groupingBy { it }.eachCount()
    require(text.groupingBy { it }.eachCount().all { (letter, count) -> count <= (available[letter] ?: 0) }) { "В исходном слове недостаточно таких букв" }
    require(submittedWords(player).size < 100) { "Лимит слов за раунд — 100" }
    state.words[player] = submittedWords(player) + text
}

internal fun WordContext.gameDoneWords(player: String, match: String, currentRound: Int) {
    validate(player, match, currentRound)
    check(phase == MatchPhase.PLAYING && state.stage == WordStage.WORDS && player !in state.done)
    state.done.add(player)
    if (state.done.containsAll(players.keys)) beginWordReview()
}

internal fun WordContext.revealWords() {
    for (id in players.keys) {
        val words = submittedWords(id).filter { reviewStatus(id, it) != ReviewStatus.REJECTED }
        award(id, words.sumOf { it.length * 10 }, "Слов: ${words.size}")
    }
    summary = "10 очков за каждую букву принятого слова"
    transition(MatchPhase.REVEAL)
}

package partygame.game
import java.io.Serializable
import kotlin.random.Random

enum class WordStage { WORDS, WORD_REVIEW }
enum class ReviewStatus { ACCEPTED, REJECTED, PENDING }
data class WordDuelState(
    val deck: List<Int>,
    var stage: WordStage = WordStage.WORDS,
    val words: MutableMap<String, List<String>> = linkedMapOf(),
    val done: MutableSet<String> = linkedSetOf(),
    val confirmed: MutableSet<String> = linkedSetOf(),
    val reviews: MutableMap<String, Map<String, ReviewStatus>> = linkedMapOf()
) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}

class WordDuelLifecycle(
    private val isLearnedWord: (String) -> Boolean = { false },
    private val rememberWords: (Set<String>) -> Unit = {}
) : PartyLifecycle<WordDuelState, WordDuelSettings> {
    override val descriptor = GameDescriptor("WORD_DUEL", "Словесная дуэль", 2, 2, 5)
    override fun defaultSettings() = WordDuelSettings()
    override fun decodeSettings(settings: PartyGameSettings) = settings as WordDuelSettings
    override fun createState(random: Random) = WordDuelState(DuelContent.wordDeck.shuffled(random).take(requireNotNull(descriptor.rounds)))
    override fun copyState(state: WordDuelState) = state.copy(
        deck = state.deck.toList(), words = state.words.mapValuesTo(linkedMapOf()) { it.value.toList() },
        done = state.done.toMutableSet(), confirmed = state.confirmed.toMutableSet(),
        reviews = state.reviews.mapValuesTo(linkedMapOf()) { it.value.toMap() })
    override fun restoreState(state: Serializable) = state as WordDuelState
    override fun lobbyFields(settings: WordDuelSettings) = mapOf("wordSeconds" to settings.seconds)

    override val privateUpdateActions = setOf("word", "doneWords", "confirmWords")
    override val settingsActions: Map<String, (CommandPayload) -> PartyGameSettings> = mapOf(
        "configureWordDuel" to { WordDuelSettings(it.requiredInt("seconds")) }
    )
    override val commands: Map<String, CommandDecoder> = mapOf(
        "word" to { SubmitWord(it.requiredString("text")) },
        "doneWords" to { FinishWords },
        "confirmWords" to { payload ->
            ConfirmWords(payload.requiredList("excluded").map { it as? String ?: error("Недопустимое слово") })
        }
    )
    override fun recoveryPolicy(context: PartyMatchContext<WordDuelState, WordDuelSettings>) =
        if (canPause(context)) PartyRecoveryPolicy.PAUSE else PartyRecoveryPolicy.KEEP_STATE
    override fun canPause(context: PartyMatchContext<WordDuelState, WordDuelSettings>) =
        context.phase == MatchPhase.PLAYING

    override fun skip(context: PartyMatchContext<WordDuelState, WordDuelSettings>) {
        check(context.phase == MatchPhase.PLAYING && context.state.stage == WordStage.WORDS) { "Пропуск недоступен" }
        context.beginWordReview()
    }

    override fun execute(context: PartyMatchContext<WordDuelState, WordDuelSettings>, request: PartyCommandRequest) {
        with(context) {
            when (val command = request.command) {
                is SubmitWord -> gameWord(request.player, request.match, request.round, command.input)
                is ConfirmWords -> gameConfirmWords(request.player, request.match, request.round, command.excluded, rememberWords)
                FinishWords -> gameDoneWords(request.player, request.match, request.round)
                else -> error("Команда недоступна для текущей игры")
            }
        }
    }

    override fun open(context: PartyMatchContext<WordDuelState, WordDuelSettings>) = with(context) {
        state.stage = WordStage.WORDS
        state.words.clear()
        state.done.clear()
        state.confirmed.clear()
        state.reviews.clear()
        transition(MatchPhase.PLAYING, settings.seconds * 1000L)
    }

    override fun tick(context: PartyMatchContext<WordDuelState, WordDuelSettings>): Boolean = with(context) {
        when (state.stage) {
            WordStage.WORDS -> beginWordReview()
            WordStage.WORD_REVIEW -> revealWords()
        }
        true
    }

    override fun publicState(context: PartyMatchContext<WordDuelState, WordDuelSettings>) = with(context) {
        val stage = if (phase == MatchPhase.PLAYING) state.stage.name else phase.name
        val choices = if (phase == MatchPhase.REVEAL) players.keys.map { id ->
            mapOf("id" to id, "text" to "Слов: ${submittedWords(id).count { reviewStatus(id, it) != ReviewStatus.REJECTED }}",
                "truth" to false, "author" to players[id])
        } else emptyList()
        MatchPublicState(stage, "Составляйте слова из букв", when (stage) {
            "WORDS" -> state.done.toSet()
            "WORD_REVIEW" -> state.confirmed.toSet()
            else -> emptySet()
        }, phase == MatchPhase.PLAYING, mapOf("letters" to DuelContent.words[state.deck[round - 1]].first, "choices" to choices))
    }

    override fun privateState(context: PartyMatchContext<WordDuelState, WordDuelSettings>, player: String) = with(context) {
        val words = submittedWords(player)
        fun review(owner: String, word: String, known: Boolean = false) =
            mapOf("word" to word, "status" to reviewStatus(owner, word).name.lowercase(java.util.Locale.ROOT), "known" to known)
        mapOf("words" to words.filter { reviewStatus(player, it) != ReviewStatus.REJECTED },
            "pendingWords" to words.filter { reviewStatus(player, it) == ReviewStatus.REJECTED }.map { review(player, it) },
            "reviewWords" to if (phase == MatchPhase.PLAYING && state.stage == WordStage.WORD_REVIEW)
                players.keys.filter { it != player }.flatMap { owner ->
                    submittedWords(owner).map { review(owner, it, it in DuelContent.words[state.deck[round - 1]].second || isLearnedWord(it)) }
                } else emptyList())
    }
}

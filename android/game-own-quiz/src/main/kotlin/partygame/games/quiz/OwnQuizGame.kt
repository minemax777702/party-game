package partygame.games.quiz

import partygame.game.*
import java.io.Serializable
import java.io.File
import java.io.InputStream
import kotlin.random.Random

internal data class QuizSettings(
    val rounds: Int = 2,
    val categories: Int = 5,
    val questions: Int = 4,
    val answerSeconds: Int = 45,
    val negative: Boolean = true,
    val specials: Boolean = true,
    val final: Boolean = true,
    val pack: QuizPack? = null,
    val review: Boolean = false
) : PartyGameSettings, Serializable {
    init {
        if (pack == null) require(rounds in 1..3 && categories in 3..6 && questions in 3..5)
        else require(rounds == pack.rounds.size && rounds in 1..24 && categories in 1..64 && questions in 1..32)
        require(answerSeconds in setOf(10, 20, 30, 45, 60, 90, 120))
    }
    private companion object { const val serialVersionUID = 1L }
}

private data class QuizCommand(val action: String, val revision: Int, val index: Int = -1,
    val text: String = "") : PartyCommand

internal data class QuizCell(val theme: Int, val cost: Int, val question: QuizQuestion) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}

internal data class QuizState(
    var order: List<String> = emptyList(),
    var themeNames: List<String> = emptyList(),
    var cells: List<QuizCell> = emptyList(),
    var used: Set<Int> = emptySet(),
    var chooser: String = "",
    var selected: Int = -1,
    var revision: Int = 0,
    var step: String = "board",
    var respondent: String? = null,
    var excluded: Set<String> = emptySet(),
    var stakes: Map<String, Int> = emptyMap(),
    var submissions: Map<String, String> = emptyMap(),
    var finalResults: Map<String, Int> = emptyMap(),
    var value: Int = 0,
    var part: Int = 0,
    var last: String = "",
    var revealed: String = "",
    var finalQuestion: QuizQuestion? = null,
    var isFinal: Boolean = false,
    var finalTheme: String = "",
    var finalOptions: List<QuizFinal> = emptyList(),
    var finalChooser: String = "",
    var reviewText: String = "",
    var reviewVotes: Map<String, Boolean> = emptyMap(),
    var soundEvent: String? = null,
    var soundSequence: Int = 0,
    var boardPage: Int = 0,
    var mediaNext: String? = null,
    var answerBadges: Map<String, String>? = null
) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}

private class QuizRules(private val library: QuizLibrary?) : PartyLifecycle<QuizState, QuizSettings> {
    override val descriptor = GameDescriptor("own-quiz", "Своя игра", 2, 8)
    private var configured = QuizSettings()
    override fun defaultSettings() = QuizSettings()
    override fun decodeSettings(settings: PartyGameSettings): QuizSettings {
        val value = settings as? QuizSettings ?: error("Недопустимые настройки")
        configured = value
        return value
    }

    fun importedSettings(pack: QuizPack): QuizSettings = configured.copy(
        rounds = pack.rounds.size, categories = pack.rounds.maxOf { it.themes.size },
        questions = pack.rounds.maxOf { round -> round.cells.groupingBy { it.theme }.eachCount().values.maxOrNull() ?: 1 },
        final = pack.finals.isNotEmpty(), pack = pack
    )
    fun currentPack() = configured.pack
    private fun builtinSettings() = QuizSettings(answerSeconds = configured.answerSeconds,
        negative = configured.negative, specials = configured.specials, review = configured.review, final = configured.final)

    override fun createState(random: Random) = QuizState()
    override fun copyState(state: QuizState) = state.copy(
        order = state.order.toList(), themeNames = state.themeNames.toList(), cells = state.cells.toList(),
        used = LinkedHashSet(state.used), excluded = LinkedHashSet(state.excluded),
        stakes = LinkedHashMap(state.stakes), submissions = LinkedHashMap(state.submissions),
        finalResults = LinkedHashMap(state.finalResults), reviewVotes = LinkedHashMap(state.reviewVotes), answerBadges = LinkedHashMap(state.answerBadges.orEmpty())
    )
    override fun restoreState(state: Serializable) = copyState(state as QuizState)
    override val settingsActions: Map<String, (CommandPayload) -> PartyGameSettings> = mapOf(
        "quizSettings" to { p ->
            val pack = configured.pack
            QuizSettings(if (pack == null) p.requiredInt("rounds") else configured.rounds,
                if (pack == null) p.requiredInt("categories") else configured.categories,
                if (pack == null) p.requiredInt("questions") else configured.questions,
                p.requiredInt("answerSeconds"), p.requiredBoolean("negative"),
                p.requiredBoolean("specials"), p.requiredBoolean("final") && (pack == null || pack.finals.isNotEmpty()),
                pack, p["review"] as? Boolean ?: false)
        },
        "quizBuiltin" to { builtinSettings() },
        "quizChoosePack" to { p -> importedSettings(requireNotNull(library).load(p.requiredString("packageId"))) },
        "quizDeletePack" to { p ->
            val id = p.requiredString("packageId")
            requireNotNull(library).delete(id)
            if (configured.pack?.id == id) builtinSettings() else configured
        }
    )
    override fun lobbyFields(settings: QuizSettings) = mapOf("quizSettings" to mapOf(
        "rounds" to settings.rounds, "categories" to settings.categories, "questions" to settings.questions,
        "answerSeconds" to settings.answerSeconds, "negative" to settings.negative,
        "specials" to settings.specials, "final" to settings.final, "review" to settings.review,
        "package" to settings.pack?.summary(),
        "library" to library?.summaries().orEmpty()
    ))
    override val commands: Map<String, CommandDecoder> = listOf("quizSelect", "quizBuzz", "quizAnswer",
        "quizTarget", "quizStake", "quizFinalAnswer", "quizContinue", "quizPass", "quizRemoveTheme", "quizReview", "quizPage", "quizMediaContinue").associateWith { action ->
        { p: CommandPayload ->
            QuizCommand(action, p.requiredInt("revision"),
                if (action in setOf("quizSelect", "quizStake", "quizRemoveTheme", "quizPage")) p.requiredInt("value") else -1,
                if (action in setOf("quizAnswer", "quizTarget", "quizFinalAnswer", "quizReview"))
                    p.requiredString("text").also { require(it.length in 1..200 && it.none(Char::isISOControl)) } else "")
        }
    }

    private fun sound(s: QuizState, event: String) {
        s.soundEvent = event
        s.soundSequence++
    }

    private fun stage(c: PartyMatchContext<QuizState, QuizSettings>, step: String, seconds: Int) {
        c.state.step = step
        c.state.revision++
        c.transition(MatchPhase.PLAYING, seconds * 1000L)
    }

    override fun open(c: PartyMatchContext<QuizState, QuizSettings>) {
        val s = c.state
        if (s.order.isEmpty()) s.order = c.players.keys.shuffled(c.random)
        if (s.chooser !in c.players) s.chooser = s.order.first()
        s.isFinal = false
        val imported = c.settings.pack?.rounds?.get(c.round - 1)
        val themes = QuizQuestions.themes.take(c.settings.categories)
        s.themeNames = imported?.themes ?: themes.map { it.name }
        val cells = (imported?.cells ?: themes.flatMapIndexed { theme, data ->
            data.questions.drop((c.round - 1) * 5).take(c.settings.questions).mapIndexed { index, question ->
                QuizCell(theme, (index + 1) * c.round * 100, question)
            }
        }).map { cell -> if (!c.settings.specials && cell.question.kind != "gift") cell.copy(question = cell.question.copy(kind = "normal")) else cell }.toMutableList()
        if (c.settings.specials && imported == null) {
            val indexes = cells.indices.shuffled(c.random)
            val types = listOf("auction", "cat", "allin", "blitz", "norisk")
            types.forEachIndexed { index, kind ->
                val position = indexes[index]
                val cell = cells[position]
                val question = if (kind == "blitz") QuizQuestion("Блиц: три ответа подряд", emptyList(), kind,
                    listOf(
                        QuizQuestion("Сколько минут в одном часе?", listOf("60", "шестьдесят")),
                        QuizQuestion("Какой день недели следует за пятницей?", listOf("Суббота")),
                        QuizQuestion("Сколько сторон у шестиугольника?", listOf("6", "шесть"))
                    )) else cell.question.copy(kind = kind)
                cells[position] = cell.copy(question = question)
            }
        }
        s.cells = cells
        s.boardPage = 0
        s.answerBadges = emptyMap()
        s.used = emptySet()
        s.selected = -1
        s.respondent = null
        s.excluded = emptySet()
        s.stakes = emptyMap()
        s.submissions = emptyMap()
        s.finalResults = emptyMap()
        s.last = ""
        s.revealed = ""
        sound(s, "round")
        stage(c, "board", 90)
    }

    private fun question(s: QuizState): QuizQuestion = if (s.isFinal) checkNotNull(s.finalQuestion)
        else s.cells[s.selected].question
    private fun activeQuestion(s: QuizState): QuizQuestion {
        val q = question(s)
        return if (q.kind == "blitz") q.parts[s.part] else q
    }
    private fun correct(question: QuizQuestion, answer: String): Boolean {
        val normalized = normalizeAnswer(answer)
        return normalized.isNotEmpty() && question.answers.any { normalizeAnswer(it) == normalized }
    }
    private fun award(c: PartyMatchContext<QuizState, QuizSettings>, id: String, amount: Int) {
        val points = if (c.settings.negative) amount else amount.coerceAtLeast(-c.scores.getValue(id).coerceAtLeast(0))
        val bounded = (c.scores.getValue(id).toLong() + points).coerceIn(-1_000_000L, 1_000_000L).toInt() - c.scores.getValue(id)
        c.award(id, bounded, if (bounded >= 0) "+$bounded" else "$bounded")
    }
    private fun maxStake(c: PartyMatchContext<QuizState, QuizSettings>, player: String): Int =
        if (c.state.isFinal) c.scores.getValue(player).coerceAtLeast(0)
        else maxOf(c.state.value, c.scores.getValue(player))
    private fun eligibleFinal(c: PartyMatchContext<QuizState, QuizSettings>) =
        c.state.order.filter { c.scores.getValue(it) > 0 }

    private fun boardPages(s: QuizState): List<List<Int>> {
        val byTheme = s.cells.indices.groupBy { s.cells[it].theme }
        return byTheme.keys.sorted().chunked(6).flatMap { themes ->
            val chunks = themes.map { byTheme.getValue(it).chunked(6) }
            (0 until chunks.maxOf { it.size }).map { column ->
                chunks.flatMap { it.getOrNull(column).orEmpty() }
            }
        }
    }

    private fun availablePage(s: QuizState) {
        val pages = boardPages(s)
        if (pages.getOrNull(s.boardPage)?.any { it !in s.used } != true)
            s.boardPage = pages.indexOfFirst { page -> page.any { it !in s.used } }.coerceAtLeast(0)
    }

    private fun select(c: PartyMatchContext<QuizState, QuizSettings>, index: Int) {
        val s = c.state
        require(index in s.cells.indices && index !in s.used && index in boardPages(s)[s.boardPage]) { "Вопрос недоступен" }
        s.selected = index
        s.used = s.used + index
        s.value = s.cells[index].cost
        s.excluded = emptySet()
        s.respondent = null
        s.part = 0
        s.stakes = emptyMap()
        s.submissions = emptyMap()
        s.finalResults = emptyMap()
        s.last = ""
        s.revealed = ""
        s.reviewText = ""
        s.reviewVotes = emptyMap()
        s.answerBadges = emptyMap()
        s.mediaNext = null
        sound(s, if (question(s).kind == "normal") "select" else "special")
        when (question(s).kind) {
            "auction" -> stage(c, "auction", 45)
            "cat" -> stage(c, "cat", 45)
            "norisk" -> startAnswer(c, s.chooser)
            "stakeall" -> stage(c, "allStake", 45)
            "gift" -> stage(c, "cat", 45)
            "allin" -> {
                s.respondent = s.chooser
                s.value = c.scores.getValue(s.chooser).takeIf { it > 0 } ?: s.value
                showQuestion(c, "answer")
            }
            else -> showQuestion(c, "reading")
        }
    }

    private fun hasPlayback(question: QuizQuestion) = question.media.any {
        it.mime.startsWith("audio/") || it.mime.startsWith("video/")
    }

    private fun showQuestion(c: PartyMatchContext<QuizState, QuizSettings>, next: String) {
        val s = c.state
        if (hasPlayback(activeQuestion(s))) {
            s.mediaNext = next
            stage(c, "media", 600)
        } else startTimedQuestion(c, next)
    }

    private fun startTimedQuestion(c: PartyMatchContext<QuizState, QuizSettings>, next: String) {
        c.state.mediaNext = null
        val duration = when (next) {
            "reading" -> (activeQuestion(c.state).prompt.length / 15 + 5).coerceIn(8, 30)
            "buzz" -> 30
            else -> c.settings.answerSeconds
        }
        stage(c, next, duration)
    }

    private fun finishMedia(c: PartyMatchContext<QuizState, QuizSettings>) {
        val next = c.state.mediaNext ?: "buzz"
        startTimedQuestion(c, if (next == "reading") "buzz" else next)
    }

    private fun startAnswer(c: PartyMatchContext<QuizState, QuizSettings>, player: String) {
        c.state.respondent = player
        if (c.state.step == "buzz") stage(c, "answer", c.settings.answerSeconds)
        else showQuestion(c, "answer")
    }

    private fun finishAuction(c: PartyMatchContext<QuizState, QuizSettings>) {
        val s = c.state
        val ranked = s.order.sortedWith(compareByDescending<String> { s.stakes[it] ?: 0 }
            .thenBy { if (it == s.chooser) 0 else 1 }.thenBy { s.order.indexOf(it) })
        val winner = ranked.firstOrNull { (s.stakes[it] ?: 0) > 0 } ?: s.chooser
        s.value = maxOf(s.value, s.stakes[winner] ?: 0)
        s.stakes = emptyMap()
        startAnswer(c, winner)
    }

    private fun reveal(c: PartyMatchContext<QuizState, QuizSettings>, text: String) {
        val s = c.state
        s.last = text
        s.revealed = if (question(s).kind == "gift") "Подарочные очки" else if (question(s).kind == "blitz")
            question(s).parts.joinToString(" · ") { it.answers.first() } else question(s).answers.first()
        stage(c, "reveal", if (activeQuestion(s).answerMedia.any { it.mime.startsWith("audio/") || it.mime.startsWith("video/") }) 600 else 15)
    }

    private fun answer(c: PartyMatchContext<QuizState, QuizSettings>, text: String) {
        val s = c.state
        val right = correct(activeQuestion(s), text)
        if (!right && c.settings.review && activeQuestion(s).options.orEmpty().isEmpty() && normalizeAnswer(text).isNotBlank()) {
            s.reviewText = text
            s.reviewVotes = emptyMap()
            stage(c, "review", 30)
            return
        }
        resolveAnswer(c, right)
    }

    private fun resolveAnswer(c: PartyMatchContext<QuizState, QuizSettings>, right: Boolean) {
        val s = c.state
        val player = checkNotNull(s.respondent)
        val q = question(s)
        s.reviewText = ""
        s.reviewVotes = emptyMap()
        sound(s, if (right) "correct" else "wrong")
        if (right && q.kind == "blitz" && s.part + 1 < q.parts.size) {
            s.part++
            showQuestion(c, "answer")
            return
        }
        if (right) {
            award(c, player, if (q.kind == "norisk") 2 * s.value else s.value)
            s.answerBadges = s.answerBadges.orEmpty() + (player to "correct")
            s.chooser = player
            reveal(c, "Правильный ответ")
        } else {
            if (q.kind != "norisk") award(c, player, -s.value)
            s.excluded = s.excluded + player
            s.answerBadges = s.answerBadges.orEmpty() + (player to "wrong")
            s.last = ""
            s.respondent = null
            s.part = 0
            if (q.kind in setOf("auction", "cat", "allin", "norisk") || s.excluded.size == s.order.size)
                reveal(c, "Правильного ответа нет")
            else stage(c, "buzz", 30)
        }
    }

    private fun advance(c: PartyMatchContext<QuizState, QuizSettings>) {
        val s = c.state
        if (s.isFinal) {
            s.step = "finished"
            s.revision++
            sound(s, "finish")
            c.transition(MatchPhase.RESULTS)
        } else if (s.used.size < s.cells.size) {
            s.selected = -1
            s.respondent = null
            s.last = ""
            s.revealed = ""
            s.answerBadges = emptyMap()
            availablePage(s)
            stage(c, "board", 90)
        } else if (c.round < c.settings.rounds) {
            c.round++
            open(c)
        } else if (c.settings.final && eligibleFinal(c).isNotEmpty()) {
            c.round++
            s.isFinal = true
            s.selected = -1
            s.respondent = null
            s.finalQuestion = null
            s.answerBadges = emptyMap()
            s.finalTheme = ""
            s.finalOptions = c.settings.pack?.finals ?: listOf("Наука", "География", "История науки").zip(QuizQuestions.finalQuestions).map { (theme, question) -> QuizFinal(theme, question) }
            s.finalChooser = eligibleFinal(c).minByOrNull { c.scores.getValue(it) }.orEmpty()
            s.stakes = emptyMap()
            s.submissions = emptyMap()
            s.finalResults = emptyMap()
            s.last = ""
            s.revealed = ""
            sound(s, "special")
            if (s.finalOptions.size == 1) selectFinal(c) else stage(c, "finalThemes", 45)
        } else {
            s.step = "finished"
            s.revision++
            sound(s, "finish")
            c.transition(MatchPhase.RESULTS)
        }
    }

    private fun selectFinal(c: PartyMatchContext<QuizState, QuizSettings>) {
        val s = c.state
        val selected = s.finalOptions.single()
        s.finalQuestion = selected.question
        s.finalTheme = selected.theme
        stage(c, "finalStake", 60)
    }

    private fun removeTheme(c: PartyMatchContext<QuizState, QuizSettings>, index: Int) {
        val s = c.state
        require(index in s.finalOptions.indices && s.finalOptions.size > 1)
        s.finalOptions = s.finalOptions.filterIndexed { position, _ -> position != index }
        if (s.finalOptions.size == 1) selectFinal(c)
        else {
            val eligible = eligibleFinal(c)
            s.finalChooser = eligible[(eligible.indexOf(s.finalChooser) + 1) % eligible.size]
            stage(c, "finalThemes", 45)
        }
    }

    private fun target(c: PartyMatchContext<QuizState, QuizSettings>, player: String) {
        val s = c.state
        if (question(s).kind == "gift") {
            val before = c.scores.getValue(player)
            award(c, player, s.value)
            s.chooser = player
            sound(s, "correct")
            reveal(c, "Подарок: +${c.scores.getValue(player) - before}")
        } else startAnswer(c, player)
    }

    private fun allAnswers(c: PartyMatchContext<QuizState, QuizSettings>) {
        val s = c.state
        s.order.forEach { if (it !in s.stakes) s.stakes = s.stakes + (it to 0) }
        showQuestion(c, "allAnswer")
    }

    private fun finishAll(c: PartyMatchContext<QuizState, QuizSettings>) {
        val s = c.state
        s.finalResults = s.stakes.mapValues { (player, stake) ->
            val before = c.scores.getValue(player)
            award(c, player, if (correct(question(s), s.submissions[player].orEmpty())) stake else -stake)
            c.scores.getValue(player) - before
        }
        sound(s, "correct")
        reveal(c, "Общий вопрос завершён")
    }

    private fun finalAnswers(c: PartyMatchContext<QuizState, QuizSettings>) {
        val s = c.state
        eligibleFinal(c).forEach { player -> if (player !in s.stakes) s.stakes = s.stakes + (player to 0) }
        showQuestion(c, "finalAnswer")
    }

    private fun finishFinal(c: PartyMatchContext<QuizState, QuizSettings>) {
        val s = c.state
        s.finalResults = s.stakes.mapValues { (player, stake) ->
            val before = c.scores.getValue(player)
            award(c, player, if (correct(question(s), s.submissions[player].orEmpty())) stake else -stake)
            c.scores.getValue(player) - before
        }
        sound(s, "correct")
        reveal(c, "Финальный раунд завершён")
    }

    override fun execute(c: PartyMatchContext<QuizState, QuizSettings>, request: PartyCommandRequest) {
        c.validate(request.player, request.match, request.round)
        val s = c.state
        val command = request.command as QuizCommand
        val player = request.player
        check(c.phase == MatchPhase.PLAYING && command.revision == s.revision) { "Состояние игры изменилось" }
        when (command.action) {
            "quizPage" -> {
                check(s.step == "board" && player == s.chooser)
                require(command.index in boardPages(s).indices)
                s.boardPage = command.index
                s.revision++
            }
            "quizSelect" -> {
                check(s.step == "board" && player == s.chooser)
                select(c, command.index)
            }
            "quizBuzz" -> {
                check(s.step == "buzz" && player !in s.excluded) { "Право ответа уже получено" }
                sound(s, "buzz")
                startAnswer(c, player)
            }
            "quizAnswer", "quizPass" -> {
                check(s.step == "answer" && player == s.respondent)
                answer(c, if (command.action == "quizPass") "" else command.text)
            }
            "quizReview" -> {
                check(s.step == "review" && player != s.respondent && player !in s.reviewVotes)
                require(command.text in setOf("yes", "no"))
                s.reviewVotes = s.reviewVotes + (player to (command.text == "yes"))
                val voters = s.order.size - 1
                val yes = s.reviewVotes.values.count { it }
                val no = s.reviewVotes.values.count { !it }
                if (yes * 2 > voters) resolveAnswer(c, true)
                else if (no * 2 >= voters || s.reviewVotes.size == voters) resolveAnswer(c, false)
            }
            "quizTarget" -> {
                check(s.step == "cat" && player == s.chooser && command.text in s.order && command.text != player)
                target(c, command.text)
            }
            "quizRemoveTheme" -> {
                check(s.step == "finalThemes" && player == s.finalChooser)
                removeTheme(c, command.index)
            }
            "quizStake" -> {
                check(s.step in setOf("auction", "finalStake", "allStake") && player !in s.stakes)
                check(!s.isFinal || player in eligibleFinal(c))
                val minimum = if (s.isFinal || s.step == "allStake") 0 else s.value
                require(command.index == 0 || command.index in minimum..maxStake(c, player)) { "Недопустимая ставка" }
                s.stakes = s.stakes + (player to command.index)
                if (s.step == "auction" && s.stakes.size == s.order.size) finishAuction(c)
                else if (s.step == "finalStake" && s.stakes.size == eligibleFinal(c).size) finalAnswers(c)
                else if (s.step == "allStake" && s.stakes.size == s.order.size) allAnswers(c)
            }
            "quizFinalAnswer" -> {
                check(s.step in setOf("finalAnswer", "allAnswer") && player in s.stakes && player !in s.submissions)
                s.submissions = s.submissions + (player to command.text)
                if (s.submissions.size == s.stakes.size) { if (s.isFinal) finishFinal(c) else finishAll(c) }
            }
            "quizMediaContinue" -> {
                check(s.step == "media" && player == s.chooser)
                finishMedia(c)
            }
            "quizContinue" -> {
                check(s.step == "reveal" && player == s.chooser)
                advance(c)
            }
        }
    }

    override fun canPause(c: PartyMatchContext<QuizState, QuizSettings>) = c.phase == MatchPhase.PLAYING
    override fun skip(c: PartyMatchContext<QuizState, QuizSettings>) {
        check(c.phase == MatchPhase.PLAYING)
        tick(c)
    }
    override fun tick(c: PartyMatchContext<QuizState, QuizSettings>): Boolean {
        val s = c.state
        when (s.step) {
            "board" -> { availablePage(s); select(c, boardPages(s)[s.boardPage].first { it !in s.used }) }
            "media" -> finishMedia(c)
            "reading" -> { sound(s, "ready"); stage(c, "buzz", 30) }
            "buzz" -> { sound(s, "timeout"); reveal(c, "Время истекло") }
            "answer" -> answer(c, "")
            "review" -> resolveAnswer(c, s.reviewVotes.values.count { it } * 2 > s.order.size - 1)
            "auction" -> finishAuction(c)
            "cat" -> target(c, s.order.first { it != s.chooser })
            "allStake" -> allAnswers(c)
            "allAnswer" -> finishAll(c)
            "finalThemes" -> removeTheme(c, s.finalOptions.indices.random(c.random))
            "finalStake" -> finalAnswers(c)
            "finalAnswer" -> finishFinal(c)
            "reveal" -> advance(c)
            else -> return false
        }
        return true
    }

    override fun publicState(c: PartyMatchContext<QuizState, QuizSettings>): MatchPublicState {
        val s = c.state
        val reveal = s.step in setOf("reveal", "finished")
        val showQuestion = s.step in setOf("media", "reading", "buzz", "answer", "review", "finalAnswer", "allAnswer", "reveal")
        val submitted = when (s.step) {
            "auction", "finalStake", "allStake" -> s.stakes.keys
            "finalAnswer", "allAnswer" -> s.submissions.keys
            "review" -> s.reviewVotes.keys
            else -> emptySet()
        }
        val pages = boardPages(s)
        val visibleCells = pages.getOrNull(s.boardPage).orEmpty()
        val data = linkedMapOf<String, Any?>(
            "step" to s.step, "revision" to s.revision, "chooser" to s.chooser,
            "soundEvent" to s.soundEvent, "soundSequence" to s.soundSequence,
            "themes" to s.themeNames, "cells" to visibleCells.map { index ->
                val cell = s.cells[index]
                mapOf("index" to index, "theme" to cell.theme, "cost" to cell.cost, "used" to (index in s.used))
            },
            "boardPage" to s.boardPage, "boardPages" to pages.size, "usedCount" to s.used.size, "totalCount" to s.cells.size, "selected" to s.selected, "respondent" to s.respondent, "excluded" to s.excluded.toList(),
            "kind" to if (s.selected >= 0 || s.finalQuestion != null && s.isFinal) question(s).kind else null,
            "value" to s.value, "part" to s.part + 1, "final" to s.isFinal,
            "rounds" to c.settings.rounds + if (c.settings.final) 1 else 0,
            "question" to if (showQuestion) activeQuestion(s).prompt else null,
            "media" to if (showQuestion) activeQuestion(s).media.map { mapOf("id" to it.id, "mime" to it.mime) } else emptyList<Map<String, String>>(),
            "answerMedia" to if (reveal && (s.selected >= 0 || s.isFinal && s.finalQuestion != null)) activeQuestion(s).answerMedia.map { mapOf("id" to it.id, "mime" to it.mime) } else emptyList<Map<String, String>>(),
            "explanation" to if (reveal && (s.selected >= 0 || s.isFinal && s.finalQuestion != null)) activeQuestion(s).explanation else null,
            "finalThemes" to if (s.step == "finalThemes") s.finalOptions.map { it.theme } else emptyList<String>(),
            "finalChooser" to s.finalChooser, "finalTheme" to s.finalTheme,
            "reviewText" to if (s.step == "review") s.reviewText else null,
            "answer" to if (reveal) s.revealed else null, "last" to s.last,
            "answerBadges" to s.answerBadges.orEmpty(),
            "options" to if (showQuestion) activeQuestion(s).options.orEmpty() else emptyList<String>(),
            "submitted" to submitted.toList(),
            "eligible" to if (s.isFinal) (if (s.step == "finalStake") eligibleFinal(c) else s.stakes.keys.toList()) else s.order,
            "maxStakes" to if (s.step in setOf("auction", "finalStake", "allStake")) s.order.associateWith { maxStake(c, it) } else emptyMap<String, Int>(),
            "finalResults" to if (reveal && (s.isFinal || s.selected >= 0 && question(s).kind == "stakeall")) s.finalResults else emptyMap<String, Int>(),
            "finalAnswers" to if (reveal && (s.isFinal || s.selected >= 0 && question(s).kind == "stakeall")) s.submissions else emptyMap<String, String>()
        )
        return MatchPublicState("QUIZ_PLAY", "Своя игра", submitted,
            c.phase == MatchPhase.PLAYING, data)
    }
}

object OwnQuizGame {
    fun create(clock: () -> Long, random: Random = Random.Default, directory: File? = null): RegisteredGame {
        val root = directory?.let { File(it, "packs").apply { check(isDirectory || mkdirs()) } }
        val library = root?.let(::QuizLibrary)
        val rules = QuizRules(library)
        val match = PartyMatch(rules, clock, random)
        return object : RegisteredGame by match, GamePackageSupport {
            override fun importPackage(input: InputStream) {
                check(!match.active) { "Импорт доступен только в лобби" }
                val storage = requireNotNull(root) { "Хранилище пакетов недоступно" }
                val collection = requireNotNull(library)
                collection.checkCapacity()
                val pack = QuizPackage.read(input, storage)
                try {
                    collection.save(pack)
                    match.configure(rules.importedSettings(pack))
                } catch (failure: Exception) {
                    collection.discard(pack.id)
                    throw failure
                }
            }

            override fun restoreState(saved: Serializable) {
                match.restoreState(saved)
                rules.currentPack()?.let { pack ->
                    if (root?.resolve(pack.id)?.isDirectory == true) runCatching { library?.save(pack) }
                }
            }

            override fun media(id: String): GameMedia? {
                if (!id.matches(Regex("[a-f0-9]{32}")) || !match.active) return null
                val party = match.presentation().fields["party"] as? Map<*, *> ?: return null
                val refs = (party["media"] as? List<*>).orEmpty() + (party["answerMedia"] as? List<*>).orEmpty()
                val ref = refs.filterIsInstance<Map<*, *>>().firstOrNull { it["id"] == id } ?: return null
                val storage = root ?: return null
                val mime = ref["mime"] as? String ?: return null
                val file = storage.listFiles()?.asSequence()?.filter { it.isDirectory && it.name.matches(Regex("[a-f0-9]{32}")) }
                    ?.map { File(it, id) }?.firstOrNull { it.isFile } ?: return null
                return GameMedia(file, mime)
            }

            override fun presentation(): GamePresentation {
                val view = match.presentation()
                val settings = match.lobbyFields().getValue("quizSettings") as Map<*, *>
                val rounds = (settings["rounds"] as Int) + if (settings["final"] == true) 1 else 0
                return view.copy(fields = view.fields + ("total" to rounds))
            }
        }
    }
}

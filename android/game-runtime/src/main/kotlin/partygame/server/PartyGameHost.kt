package partygame.server

import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import partygame.game.*
import partygame.lobby.Player
import java.io.File
import java.io.Serializable

data class PartyGameCheckpoint(
    val quiz: QuizCheckpoint,
    val party: PartyCheckpoint?,
    val wordSeconds: Int,
    val fleetSeconds: Int
) : Serializable

object PartyGameHostFactory : GameHostFactory {
    override fun create(directory: File, saved: Serializable?): GameHost =
        PartyGameHost(directory, saved?.let { it as? PartyGameCheckpoint ?: error("Неизвестный формат состояния игры") })

    override fun migrate(saved: Any): RoomRecord? {
        val legacy = saved as? StoredRoom ?: return null
        return RoomRecord(legacy.base.roomCode, legacy.base.lobby, legacy.mode,
            legacy.base.musicEnabled, legacy.base.musicVolume, legacy.base.recordedGame,
            PartyGameCheckpoint(legacy.base.quiz, legacy.party, legacy.wordSeconds, legacy.fleetSeconds))
    }
}

internal class PartyGameHost(directory: File, saved: PartyGameCheckpoint?, private val clock: () -> Long = SystemClock::elapsedRealtime) : GameHost {
    private val quiz = Quiz(QuestionBank.all(), clock).apply { saved?.quiz?.let(::restore) }
    private val reviewedWords = ReviewedWordStore(File(directory, "reviewed-words.db"))
    private val party = PartyMatch(
        clock,
        isLearnedWord = { word ->
            runCatching { reviewedWords.contains(word) }.getOrElse { error ->
                android.util.Log.e("PartyGame", "Could not read reviewed vocabulary", error)
                false
            }
        },
        rememberWords = { words ->
            runCatching { reviewedWords.remember(words) }.onFailure { error ->
                android.util.Log.e("PartyGame", "Could not save reviewed vocabulary", error)
            }
        }
    ).apply {
        configure(PartyMode.WORD_DUEL, WordDuelSettings(saved?.wordSeconds ?: 45))
        configure(PartyMode.BATTLESHIP, BattleshipSettings(saved?.fleetSeconds ?: 30))
        saved?.party?.let(::restore)
    }
    override val defaultMode = "QUIZ"
    override val games = (listOf(QuizRegistration(quiz)) + PartyMode.supported.map { PartyRegistration(party, it) })
        .associateBy { it.descriptor.id }

    override fun checkpoint(): Serializable = PartyGameCheckpoint(quiz.checkpoint(), party.checkpoint(),
        (party.settings(PartyMode.WORD_DUEL) as WordDuelSettings).seconds,
        (party.settings(PartyMode.BATTLESHIP) as BattleshipSettings).seconds)

    override fun close() = reviewedWords.close()

    override fun privateState(playerId: String): JSONObject? {
        val view = party.view() ?: return null
        val personal = party.privateView(playerId) ?: return null
        return JSONObject().put("gameId", view.gameId).put("round", view.round)
            .put("stage", view.stage.name)
            .put("words", JSONArray(personal.words))
            .put("pendingWords", JSONArray(personal.pendingWords.map { JSONObject().put("word", it.word).put("status", it.status).put("known", it.known) }))
            .put("reviewWords", JSONArray(personal.reviewWords.map { JSONObject().put("word", it.word).put("status", it.status).put("known",it.known) }))
            .put("fleet", JSONArray(personal.fleet.map { JSONArray(it) }))
    }

    override fun state(members: List<Player>): JSONObject {
        val game = quiz.view()
        val extra = party.view()
        val phase = when (extra?.stage) {
            null -> game.phase.name
            PartyStage.REVEAL -> "REVEAL"
            PartyStage.RESULTS -> "RESULTS"
            else -> "QUESTION"
        }
        val activeGameId = extra?.gameId ?: game.gameId
        val total = extra?.mode?.rounds ?: game.total
        val players = JSONArray()
        val config = game.settings
        for (player in members) {
            players.put(JSONObject().put("id", player.id).put("name", player.name)
                .put("host", player.isHost).put("connected", player.connected).put("avatar", player.avatar)
                .put("participating", if (extra != null) player.id in extra.scores else player.id in game.stats)
                .put("score", if (extra != null) extra.scores[player.id] ?: 0 else if (game.phase == QuizPhase.QUESTION) JSONObject.NULL else game.scores[player.id] ?: 0)
                .put("answered", if (extra != null) player.id in extra.submitted else player.id in game.answered).apply {
                    if (extra != null && extra.stage == PartyStage.REVEAL) {
                        val result = extra.results[player.id]
                        put("partyResult", result?.let { JSONObject().put("points", it.points).put("message", it.message) } ?: JSONObject.NULL)
                    }
                    if (extra == null && game.phase in listOf(QuizPhase.REVEAL, QuizPhase.RESULTS)) {
                        val stat = game.stats[player.id]
                        val result = game.results[player.id]
                        put("correctCount", stat?.correct ?: 0).put("bestStreak", stat?.bestStreak ?: 0)
                        put("fastest", stat?.fastest ?: JSONObject.NULL)
                        put("result", result?.let { JSONObject().put("option", it.option).put("correct", it.correct).put("points", it.points).put("millis", it.millis) } ?: JSONObject.NULL)
                    }
                })
        }
        val counts = JSONObject().apply {
            for (difficulty in listOf("mixed", "easy", "medium", "hard")) {
                put(difficulty, quiz.available(config.copy(difficulty = difficulty)))
            }
        }
        val choices = JSONArray()
        extra?.choices?.forEach { choice ->
            val item = JSONObject().put("id", choice.id).put("text", choice.text)
            if (extra?.stage == PartyStage.REVEAL) {
                item.put("truth", choice.truth)
                item.put("author", members.firstOrNull { it.id == choice.owner }?.name ?: JSONObject.NULL)
            }
            choices.put(item)
        }
        val partyData = extra?.let {
            JSONObject().put("stage", it.stage.name).put("prompt", it.prompt).put("choices", choices)
                .put("summary", it.summary).put("timed", it.stage in listOf(PartyStage.SIGNAL, PartyStage.WORDS, PartyStage.WORD_REVIEW, PartyStage.FLEET_SETUP, PartyStage.FLEET_FIRE))
                .put("turn", it.turn ?: JSONObject.NULL)
                .put("letters", it.letters ?: JSONObject.NULL)
                .put("signalAt", it.signalAt ?: JSONObject.NULL)
                .put("fleets", JSONObject(it.fleets.mapValues { entry -> JSONArray(entry.value) }))
                .put("shipsLeft",JSONObject(it.shipsLeft)).put("lastShot",it.lastShot ?: JSONObject.NULL).put("lastTarget",it.lastTarget ?: JSONObject.NULL)
        }
        return JSONObject().put("wordSeconds", (party.settings(PartyMode.WORD_DUEL) as WordDuelSettings).seconds)
            .put("fleetSeconds", (party.settings(PartyMode.BATTLESHIP) as BattleshipSettings).seconds).put("party", partyData ?: JSONObject.NULL)
            .put("gameId", activeGameId).put("paused", extra?.paused ?: game.paused)
            .put("category", game.category ?: JSONObject.NULL).put("explanation", game.explanation ?: JSONObject.NULL)
            .put("settings", JSONObject().put("rounds", config.rounds).put("seconds", config.seconds)
                .put("difficulty", config.difficulty).put("speedBonus", config.speedBonus)
                .put("streakBonus", config.streakBonus).put("automatic", config.automatic))
            .put("categories", JSONObject(QuestionBank.categories)).put("counts", counts)
            .put("phase", phase).put("round", extra?.round ?: game.round).put("total", total)
            .put("question", game.question ?: JSONObject.NULL).put("options", JSONArray(game.options))
            .put("correct", game.correct ?: JSONObject.NULL).put("remaining", extra?.remaining ?: game.remainingMillis)
            .put("players", players)
    }
}

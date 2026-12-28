package partygame.server

import partygame.game.*
import java.io.Serializable

// The original names, fields and types must remain intact for Java serialization.
data class PartyGameCheckpoint(
    val quiz: QuizCheckpoint,
    val party: PartyCheckpoint?,
    val wordSeconds: Int,
    val fleetSeconds: Int
) : Serializable

internal object LegacyRoomMigration {
    fun migrateRoom(saved: Any): RoomRecord? {
        val legacy = saved as? StoredRoom ?: return null
        return RoomRecord(legacy.base.roomCode, legacy.base.lobby, legacy.mode,
            legacy.base.musicEnabled, legacy.base.musicVolume, legacy.base.recordedGame,
            migrateLegacy(PartyGameCheckpoint(legacy.base.quiz, legacy.party, legacy.wordSeconds, legacy.fleetSeconds)))
    }

    fun migrateState(saved: Serializable?): RuntimeCheckpoint? = when (saved) {
        null -> null
        is RuntimeCheckpoint -> saved
        is PartyGameCheckpoint -> migrateLegacy(saved)
        else -> error("Неизвестный формат состояния игры")
    }

    private fun migrateLegacy(saved: PartyGameCheckpoint): RuntimeCheckpoint {
        val part = saved.party
        val reaction = part?.takeIf { it.mode == PartyMode.REACTION }?.let {
            checkpoint(it, ReactionState(
                if (it.stage == PartyStage.SIGNAL) ReactionStage.SIGNAL else ReactionStage.WAIT,
                it.taps.toMutableMap()))
        }
        val word = part?.takeIf { it.mode == PartyMode.WORD_DUEL }?.let { old ->
            val words = old.players.keys.associateWithTo(linkedMapOf()) { id ->
                (old.entries[id].orEmpty().split("|") + old.entries["pending:$id"].orEmpty().split("|"))
                    .filter(String::isNotEmpty).distinct()
            }
            val reviews = words.mapValuesTo(linkedMapOf()) { (id, entries) ->
                entries.mapNotNull { word ->
                    old.votes["review:$id:$word"]?.let { word to ReviewStatus.valueOf(it.uppercase(java.util.Locale.ROOT)) }
                }.toMap()
            }
            checkpoint(old, WordDuelState(old.deck,
                if (old.stage == PartyStage.WORDS) WordStage.WORDS else WordStage.WORD_REVIEW,
                words, old.votes.filterValues { it == "done" }.keys.toMutableSet(),
                old.votes.filterValues { it == "confirmed" }.keys.toMutableSet(), reviews))
        }
        val fleet = part?.takeIf { it.mode == PartyMode.BATTLESHIP }?.let { old ->
            val fleets = old.players.keys.associateWithTo(linkedMapOf()) { id ->
                old.entries["fleet:$id"].orEmpty().split(";").filter(String::isNotEmpty)
                    .map { ship -> ship.split(",").map(String::toInt) }
            }
            val shots = old.players.keys.associateWithTo(linkedMapOf()) { id ->
                old.entries["shots:$id"].orEmpty().split(",").filter(String::isNotEmpty).map(String::toInt).toSet()
            }
            checkpoint(old, FleetState(
                if (old.stage == PartyStage.FLEET_SETUP) FleetStage.FLEET_SETUP else FleetStage.FLEET_FIRE,
                fleets, shots, old.votes.filterValues { it == "ready" }.keys.toMutableSet(),
                old.entries["turn"], old.entries["lastShot"]?.toIntOrNull(), old.entries["lastTarget"]))
        }
        return RuntimeCheckpoint(games = mapOf(
            "QUIZ" to saved.quiz,
            "REACTION" to MatchSave(null, reaction),
            "WORD_DUEL" to MatchSave(WordDuelSettings(saved.wordSeconds), word),
            "BATTLESHIP" to MatchSave(BattleshipSettings(saved.fleetSeconds), fleet)
        ))
    }

    private fun <S : Serializable> checkpoint(old: PartyCheckpoint, state: S) = MatchCheckpoint(
        old.gameId, old.round, when (old.stage) {
            PartyStage.REVEAL -> MatchPhase.REVEAL
            PartyStage.RESULTS -> MatchPhase.RESULTS
            else -> MatchPhase.PLAYING
        }, old.remaining, old.players, old.scores, old.results, old.summary, state)
}

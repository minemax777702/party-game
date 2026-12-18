package partygame.server

import partygame.game.QuizCheckpoint
import partygame.game.PartyCheckpoint
import partygame.lobby.LobbyCheckpoint
import java.io.Serializable

internal data class RoomCheckpoint(val roomCode: String, val lobby: LobbyCheckpoint, val quiz: QuizCheckpoint,
    val musicEnabled: Boolean, val musicVolume: Int, val recordedGame: String) : Serializable

internal data class StoredRoom(val base: RoomCheckpoint, val mode: String, val party: PartyCheckpoint?, val wordSeconds: Int, val fleetSeconds: Int) : Serializable


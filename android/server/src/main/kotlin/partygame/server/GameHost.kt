package partygame.server

import org.json.JSONObject
import partygame.game.RegisteredGame
import partygame.lobby.LobbyCheckpoint
import partygame.lobby.Player
import java.io.File
import java.io.Serializable

data class RoomRecord(
    val roomCode: String,
    val lobby: LobbyCheckpoint,
    val mode: String,
    val musicEnabled: Boolean,
    val musicVolume: Int,
    val recordedGame: String,
    val gameState: Serializable
) : Serializable

interface GameHost : AutoCloseable {
    val defaultMode: String
    val games: Map<String, RegisteredGame>
    fun checkpoint(): Serializable
    fun state(players: List<Player>): JSONObject
    fun privateState(playerId: String): JSONObject?
}

interface GameHostFactory {
    fun create(directory: File, saved: Serializable?): GameHost
    fun migrate(saved: Any): RoomRecord?
}

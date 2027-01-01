package partygame.server

import org.json.JSONObject
import org.json.JSONArray
import partygame.game.RegisteredGame
import partygame.lobby.Player
import java.io.Serializable

data class RuntimeCheckpoint(val version: Int = 1, val games: Map<String, Serializable>) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}

internal class RegisteredGameHost(
    registrations: List<RegisteredGame>,
    override val defaultMode: String,
    saved: RuntimeCheckpoint?,
    private val releaseResources: () -> Unit = {}
) : GameHost {
    override val games = registrations.associateBy { it.descriptor.id }

    init {
        require(registrations.all { it.contractVersion == partygame.game.GAME_CONTRACT_VERSION }) { "Несовместимая версия игрового контракта" }
        require(games.size == registrations.size && (defaultMode in games || games.isEmpty() && defaultMode.isEmpty()))
        if (saved != null) {
            require(saved.version == 1 && games.keys.containsAll(saved.games.keys)) { "Сохранённая комната содержит отключённую игру" }
            for ((id, state) in saved.games) games.getValue(id).restoreState(state)
        }
        require(games.values.count { it.active } <= 1) { "В комнате несколько активных игр" }
    }

    private fun activeGame() = games.values.singleOrNull { it.active }
    override fun checkpoint(): Serializable = RuntimeCheckpoint(games = games.mapValues { it.value.saveState() })

    override fun privateState(playerId: String): JSONObject? =
        activeGame()?.privatePresentation(playerId)?.let(::jsonObject)

    override fun state(players: List<Player>): JSONObject {
        val active = activeGame()
        val presentation = (active ?: games[defaultMode])?.presentation()
            ?: partygame.game.GamePresentation(mapOf(
                "phase" to "LOBBY", "gameId" to "", "round" to 0, "total" to 0,
                "paused" to false, "remaining" to 0, "party" to null
            ))
        val fields = linkedMapOf<String, Any?>("party" to null)
        games.values.forEach { fields.putAll(it.lobbyFields()) }
        fields.putAll(presentation.fields)
        fields["players"] = players.map { player ->
            linkedMapOf<String, Any?>("id" to player.id, "name" to player.name,
                "host" to player.isHost, "connected" to player.connected, "avatar" to player.avatar,
                "participating" to false, "score" to presentation.defaultScore, "answered" to false).apply {
                putAll(presentation.players[player.id].orEmpty())
            }
        }
        return jsonObject(fields)
    }

    private fun jsonObject(fields: Map<*, *>): JSONObject = JSONObject().apply {
        fields.forEach { (key, value) -> put(requireNotNull(key).toString(), jsonValue(value)) }
    }

    private fun jsonValue(value: Any?): Any = when (value) {
        null -> JSONObject.NULL
        is Map<*, *> -> jsonObject(value)
        is Iterable<*> -> JSONArray().apply { value.forEach { put(jsonValue(it)) } }
        else -> value
    }

    private val closed = java.util.concurrent.atomic.AtomicBoolean(false)

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        var failure: Throwable? = null
        for (game in games.values) {
            try { game.close() } catch (error: Throwable) {
                if (failure == null) failure = error else failure.addSuppressed(error)
            }
        }
        try { releaseResources() } catch (error: Throwable) {
            if (failure == null) failure = error else failure.addSuppressed(error)
        }
        failure?.let { throw it }
    }
}

package partygame.lobby

fun main() {
    val lobby = Lobby("Host", capacity = 2)
    val host = lobby.hostSession

    check(lobby.snapshot().players.single().isHost)
    check(runCatching { lobby.start(host) }.isFailure)
    check(runCatching { lobby.join("host") }.isFailure)

    val player = lobby.join("Player")
    check(lobby.snapshot().players.size == 2)
    check(runCatching { lobby.join("Other") }.isFailure)
    check(runCatching { lobby.start(player) }.isFailure)
    check(runCatching { lobby.reconnect(player.copy(token = "invalid")) }.isFailure)

    val disconnected = lobby.disconnect(player)
    check(!disconnected.players.last().connected)
    check(runCatching { lobby.start(host) }.isFailure)
    val reconnected = lobby.reconnect(player)
    check(reconnected.players.last().connected)
    check(reconnected.revision > disconnected.revision)

    check(lobby.start(host).phase == LobbyPhase.PLAYING)
    check(runCatching { lobby.join("Other") }.isFailure)
    check(lobby.finish(host).phase == LobbyPhase.WAITING)
    check(lobby.leave(player).players.size == 1)
    check(runCatching { lobby.leave(host) }.isFailure)
    println("Lobby smoke test passed")
}

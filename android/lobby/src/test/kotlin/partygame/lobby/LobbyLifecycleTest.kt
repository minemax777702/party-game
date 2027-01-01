package partygame.lobby

import org.junit.Test

class LobbyLifecycleTest {
    @Test fun lifecycle() { main() }

    @Test fun avatarsAreUniqueAndRemainReservedUntilDeparture() {
        val lobby = Lobby("Host")
        val first = lobby.join("First", 0)
        val second = lobby.join("Second", 1)
        val third = lobby.join("Third", 6)
        fun avatar(session: PlayerSession) = lobby.snapshot().players.single { it.id == session.playerId }.avatar
        check(avatar(first) == 1)
        check(avatar(second) == 2)
        check(avatar(third) == 6)
        lobby.disconnect(first)
        val fourth = lobby.join("Fourth", 1)
        check(avatar(fourth) == 3)
        lobby.reconnect(first)
        check(avatar(first) == 1)
        lobby.kick(lobby.hostSession, first.playerId)
        val replacement = lobby.join("Replacement", 1)
        check(avatar(replacement) == 1)
        lobby.leave(second)
        check(avatar(lobby.join("New", 2)) == 2)
    }

    @Test fun restoringOldRoomRepairsDuplicatesWithoutChangingUniqueAvatars() {
        val lobby = Lobby("Host")
        val first = lobby.join("First", 1)
        val second = lobby.join("Second", 2)
        val third = lobby.join("Third", 3)
        val checkpoint = lobby.checkpoint()
        val legacy = checkpoint.copy(members = checkpoint.members.map {
            if (it.player.id == first.playerId) it.copy(player = it.player.copy(avatar = 0)) else it
        })
        val restored = Lobby("Host", saved = legacy)
        val players = restored.snapshot().players.associateBy { it.id }
        check(players.values.map { it.avatar }.toSet().size == 4)
        check(players.getValue(first.playerId).avatar == 1)
        check(players.getValue(second.playerId).avatar == 2)
        check(players.getValue(third.playerId).avatar == 3)
        check(restored.reconnect(first).players.single { it.id == first.playerId }.avatar == 1)
    }
}

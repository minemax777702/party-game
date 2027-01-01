package partygame.lobby

import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class LobbyConcurrencyTest {
    private fun <T> concurrent(count: Int, action: (Int) -> T): List<T> {
        val executor = Executors.newFixedThreadPool(count)
        val ready = CountDownLatch(count)
        val start = CountDownLatch(1)
        try {
            val futures = (0 until count).map { index ->
                executor.submit<T> {
                    ready.countDown()
                    check(start.await(10, TimeUnit.SECONDS))
                    action(index)
                }
            }
            check(ready.await(10, TimeUnit.SECONDS))
            start.countDown()
            return futures.map { it.get(10, TimeUnit.SECONDS) }
        } finally {
            start.countDown()
            executor.shutdownNow()
        }
    }

    @Test fun concurrentJoinsRespectCapacity() {
        val lobby = Lobby("Host", capacity = 8)
        val sessions = concurrent(32) { index ->
            runCatching { lobby.join("Player $index") }.getOrNull()
        }.filterNotNull()
        check(sessions.size == 7)
        check(sessions.map { it.playerId }.toSet().size == 7)
        check(sessions.map { it.token }.toSet().size == 7)
        check(lobby.snapshot().players.size == 8)
        check(lobby.snapshot().players.map { it.avatar }.toSet().size == 8)
        check(lobby.checkpoint().members.size == 8)
    }

    @Test fun concurrentDuplicateNamesAllowOneJoin() {
        val lobby = Lobby("Host", capacity = 32)
        val results = concurrent(16) {
            runCatching { lobby.join("Player") }.isSuccess
        }
        check(results.count { it } == 1)
        check(lobby.snapshot().players.size == 2)
    }

    @Test fun concurrentReconnectsAreIdempotent() {
        val lobby = Lobby("Host")
        val player = lobby.join("Player")
        val before = lobby.disconnect(player).revision
        val results = concurrent(16) { lobby.reconnect(player) }
        check(results.all { it.revision == before + 1 })
        check(lobby.snapshot().players.single { it.id == player.playerId }.connected)
    }

    @Test fun concurrentStartsAllowOneTransition() {
        val lobby = Lobby("Host")
        lobby.join("Player")
        val results = concurrent(16) {
            runCatching { lobby.start(lobby.hostSession) }.isSuccess
        }
        check(results.count { it } == 1)
        check(lobby.snapshot().phase == LobbyPhase.PLAYING)
    }

    @Test fun concurrentLeavesAllowOneRemoval() {
        val lobby = Lobby("Host")
        val player = lobby.join("Player")
        val results = concurrent(16) {
            runCatching { lobby.leave(player) }.isSuccess
        }
        check(results.count { it } == 1)
        check(lobby.snapshot().players.single().isHost)
    }
}

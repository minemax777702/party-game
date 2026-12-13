package partygame.host

import org.junit.Test

class CoreTest {
    @Test fun lobbyLifecycle() { partygame.lobby.main() }
    @Test fun quizLifecycle() { partygame.game.main() }
}

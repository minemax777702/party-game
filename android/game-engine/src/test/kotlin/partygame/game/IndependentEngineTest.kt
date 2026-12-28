package partygame.game

import java.io.Serializable
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class IndependentEngineTest {
    data class SampleState(var counter: Int = 0) : Serializable
    object SampleCommand : PartyCommand
    object SampleRules : PartyLifecycle<SampleState, EmptyPartyGameSettings> {
        override val descriptor = GameDescriptor("SAMPLE", "Sample", 2, 2, 2)
        override fun defaultSettings() = EmptyPartyGameSettings
        override fun decodeSettings(settings: PartyGameSettings) = settings as EmptyPartyGameSettings
        override fun createState(random: Random) = SampleState()
        override fun copyState(state: SampleState) = state.copy()
        override fun restoreState(state: Serializable) = state as SampleState
        override fun open(context: PartyMatchContext<SampleState, EmptyPartyGameSettings>) {
            context.state.counter = 0
            context.transition(MatchPhase.PLAYING, 1000)
        }
        override fun tick(context: PartyMatchContext<SampleState, EmptyPartyGameSettings>): Boolean {
            context.transition(MatchPhase.REVEAL)
            return true
        }
        override fun execute(context: PartyMatchContext<SampleState, EmptyPartyGameSettings>, request: PartyCommandRequest) {
            context.validate(request.player, request.match, request.round)
            context.state.counter++
        }
        override fun publicState(context: PartyMatchContext<SampleState, EmptyPartyGameSettings>) =
            MatchPublicState("SAMPLE", "Counter", timed = true, data = mapOf("counter" to context.state.counter))
    }
    @Test fun independentGameDoesNotNeedCatalogOrOtherGames() {
        var now = 0L
        val game = PartyMatch(SampleRules, { now })
        game.start(mapOf("a" to "A", "b" to "B"))
        val id = game.view()!!.gameId
        game.execute("a", id, 1, SampleCommand)
        val saved = game.saveState()
        game.execute("b", id, 1, SampleCommand)
        val restored = PartyMatch(SampleRules, { now })
        restored.restoreState(saved)
        assertEquals(1, restored.view()!!.publicState.data["counter"])
        assertEquals(2, game.view()!!.publicState.data["counter"])
        now = 1001
        assertTrue(restored.tick())
        restored.next()
        assertEquals(0, restored.view()!!.publicState.data["counter"])
    }
}

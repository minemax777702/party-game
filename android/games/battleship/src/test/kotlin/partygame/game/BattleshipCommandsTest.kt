package partygame.game

import org.junit.Assert.*
import org.junit.Test

class BattleshipCommandsTest {
    @Test fun decodesAndValidatesFleetCommands() {
        assertEquals(ArrangeFleet(listOf(listOf(0, 1))), BattleshipLifecycle.commands.getValue("arrangeFleet")(mapOf("ships" to listOf(listOf(0, 1)))))
        assertEquals(ShootFleet(12), BattleshipLifecycle.commands.getValue("shootFleet")(mapOf("cell" to 12)))
        assertTrue(runCatching { BattleshipLifecycle.commands.getValue("arrangeFleet")(mapOf("ships" to listOf(listOf(0, 1, 2, 3, 4)))) }.isFailure)
    }
}

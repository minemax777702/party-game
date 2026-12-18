package partygame.host

import org.junit.Assert.assertEquals
import org.junit.Test
import partygame.game.PartyMode

class GameCatalogTest {
    @Test fun supportedModesMatchCatalog() {
        assertEquals(listOf(PartyMode.REACTION, PartyMode.WORD_DUEL, PartyMode.BATTLESHIP), PartyMode.entries.toList())
    }
}

package partygame.game

import org.junit.Assert.*
import org.junit.Test

class ReactionCommandsTest {
    @Test fun tapCommandIsDecodedByReaction() {
        assertSame(ReactionTap, ReactionLifecycle.commands.getValue("tap")(emptyMap()))
    }
}

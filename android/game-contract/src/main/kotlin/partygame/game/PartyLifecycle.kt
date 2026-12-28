package partygame.game
import java.io.Serializable
import kotlin.random.Random

interface PartyLifecycle<S : Serializable, C : PartyGameSettings> {
    val descriptor: GameDescriptor
    val privateUpdateActions: Set<String> get() = emptySet()
    val settingsActions: Map<String, (CommandPayload) -> PartyGameSettings> get() = emptyMap()
    val commands: Map<String, CommandDecoder> get() = emptyMap()
    fun defaultSettings(): C
    fun decodeSettings(settings: PartyGameSettings): C
    fun createState(random: Random): S
    fun copyState(state: S): S
    fun restoreState(state: Serializable): S
    fun recoveryPolicy(context: PartyMatchContext<S, C>): PartyRecoveryPolicy = PartyRecoveryPolicy.KEEP_STATE
    fun canPause(context: PartyMatchContext<S, C>): Boolean = false
    fun skip(context: PartyMatchContext<S, C>) { error("Пропуск недоступен") }
    fun execute(context: PartyMatchContext<S, C>, request: PartyCommandRequest)
    fun open(context: PartyMatchContext<S, C>)
    fun tick(context: PartyMatchContext<S, C>): Boolean
    fun publicState(context: PartyMatchContext<S, C>): MatchPublicState
    fun privateState(context: PartyMatchContext<S, C>, player: String): Map<String, Any?> = emptyMap()
    fun lobbyFields(settings: C): Map<String, Any?> = emptyMap()
}

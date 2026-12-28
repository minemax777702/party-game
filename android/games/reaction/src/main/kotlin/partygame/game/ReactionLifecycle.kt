package partygame.game
import java.io.Serializable
import kotlin.random.Random

enum class ReactionStage { WAIT, SIGNAL }
data class ReactionState(
    var stage: ReactionStage = ReactionStage.WAIT,
    val taps: MutableMap<String, Long> = linkedMapOf()
) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}

object ReactionLifecycle : PartyLifecycle<ReactionState, EmptyPartyGameSettings> {
    override val descriptor = GameDescriptor("REACTION", "Битва на реакцию", 2, 8, 5)
    override fun defaultSettings() = EmptyPartyGameSettings
    override fun decodeSettings(settings: PartyGameSettings) = settings as EmptyPartyGameSettings
    override fun createState(random: Random) = ReactionState()
    override fun copyState(state: ReactionState) = state.copy(taps = LinkedHashMap(state.taps))
    override fun restoreState(state: Serializable) = state as ReactionState

    override val commands: Map<String, CommandDecoder> = mapOf("tap" to { ReactionTap })

    override fun recoveryPolicy(context: PartyMatchContext<ReactionState, EmptyPartyGameSettings>) =
        if (context.phase == MatchPhase.PLAYING) PartyRecoveryPolicy.RESTART_ROUND else PartyRecoveryPolicy.KEEP_STATE

    override fun execute(context: PartyMatchContext<ReactionState, EmptyPartyGameSettings>, request: PartyCommandRequest) {
        with(context) {
            when (request.command) {
                ReactionTap -> gameTap(request.player, request.match, request.round)
                else -> error("Команда недоступна для текущей игры")
            }
        }
    }

    override fun open(context: PartyMatchContext<ReactionState, EmptyPartyGameSettings>) = with(context) {
        state.taps.clear()
        state.stage = ReactionStage.WAIT
        transition(MatchPhase.PLAYING, random.nextLong(2500, 6501))
    }

    override fun tick(context: PartyMatchContext<ReactionState, EmptyPartyGameSettings>): Boolean = with(context) {
        when (state.stage) {
            ReactionStage.WAIT -> {
                state.stage = ReactionStage.SIGNAL
                deadline += ReactionRules.signalMillis
                if (state.taps.size == players.size) revealReaction()
            }
            ReactionStage.SIGNAL -> revealReaction()
        }
        true
    }

    override fun publicState(context: PartyMatchContext<ReactionState, EmptyPartyGameSettings>) = with(context) {
        val stage = if (phase == MatchPhase.PLAYING) state.stage.name else phase.name
        MatchPublicState(stage, when (stage) {
            "WAIT" -> "Ждите сигнала"
            "SIGNAL" -> "ЖМИ!"
            else -> "Результаты реакции"
        }, if (phase == MatchPhase.PLAYING) state.taps.keys.toSet() else emptySet(),
            stage == "SIGNAL", mapOf("signalAt" to when (stage) {
                "WAIT" -> deadline
                "SIGNAL" -> deadline - ReactionRules.signalMillis
                else -> null
            }, "choices" to emptyList<Any>()))
    }
}

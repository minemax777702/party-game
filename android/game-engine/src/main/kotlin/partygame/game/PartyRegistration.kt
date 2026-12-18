package partygame.game

class PartyRegistration(private val party: PartyMatch, private val mode: PartyMode) : RegisteredGame {
    override val active: Boolean get() = party.active
    override fun tick(): Boolean = party.tick()
    override val descriptor = GameDescriptor(mode.name, mode.title, mode.minimum, mode.maximum, mode.rounds)
    override val privateUpdateActions: Set<String> get() = PartyLifecycleRegistry.get(mode).privateUpdateActions
    override val settingsActions: Map<String, (CommandPayload) -> PartyGameSettings> get() = PartyLifecycleRegistry.get(mode).settingsActions
    override val commands: Map<String, CommandDecoder> get() = PartyLifecycleRegistry.get(mode).commands
    override val session: GameSession<*, *> get() = party
    override fun start(players: Map<String, String>) = party.start(mode, players)
    override fun configure(settings: PartyGameSettings) = party.configure(mode, settings)
    override fun execute(request: PartyCommandRequest) =
        party.execute(request.player, request.match, request.round, request.command)
}

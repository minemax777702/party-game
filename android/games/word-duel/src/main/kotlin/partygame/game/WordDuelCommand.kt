package partygame.game

data class SubmitWord(val input: String) : PartyCommand
data class ConfirmWords(val excluded: List<String>) : PartyCommand
object FinishWords : PartyCommand

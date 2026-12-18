package partygame.game

interface PartyCommand

data class PartyCommandRequest(
    val player: String,
    val match: String,
    val round: Int,
    val command: PartyCommand
)


typealias CommandPayload = Map<String, Any?>
typealias CommandDecoder = (CommandPayload) -> PartyCommand

fun CommandPayload.requiredInt(name: String): Int =
    (this[name] as? Number)?.toInt() ?: error("Недопустимый параметр: $name")

fun CommandPayload.requiredString(name: String): String =
    this[name] as? String ?: error("Недопустимый параметр: $name")

fun CommandPayload.requiredList(name: String): List<*> =
    this[name] as? List<*> ?: error("Недопустимый параметр: $name")

fun CommandPayload.requiredBoolean(name: String): Boolean =
    this[name] as? Boolean ?: error("Недопустимый параметр: $name")

package world.gregs.voidps.engine.data

/**
 * A punishment given to a player for breaking a rule
 * @param account Account name of the punished player
 * @param moderator Account name of the moderator who gave it
 * @param type [BAN], [MUTE] or [BLACK_MARK]
 * @param rule Identifier of the rule broken, or -1 at a moderator's discretion
 * @param ruleName Readable name of the rule broken
 * @param issued Epoch second timestamp it was given
 * @param expires Epoch second timestamp the punishment ends, or [Int.MAX_VALUE] if it's permanent
 * @param blackMark Entry added to the player's black marks, if any, which outlasts the punishment
 * @param evidence Recent chat messages sent by the player
 * @param lifted Epoch second timestamp it was taken off their record, if it was
 */
data class Offence(
    val account: String,
    val moderator: String,
    val type: String,
    val rule: Int,
    val ruleName: String,
    val issued: Int,
    val expires: Int,
    val blackMark: String?,
    val evidence: List<String>,
    val lifted: Int? = null,
    val id: Int = 0,
) {
    companion object {
        const val BAN = "ban"
        const val MUTE = "mute"
        const val BLACK_MARK = "black_mark"
    }
}

package content.bot

import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Up to [size] bots which travel and fight together
 */
class BotTeam(val size: Int) {
    val members = mutableListOf<Bot>()

    /**
     * The first member in the Wilderness, everyone else follows them
     */
    val leader: Bot?
        get() = members.firstOrNull { !it.player.dead && it.player["in_wilderness", false] } ?: members.firstOrNull()

    companion object {
        /**
         * Whether [this] and [other] are bots of the same team
         */
        fun Player.teamedWith(other: Player): Boolean = get<Bot>("bot")?.team?.members?.any { it.player == other } == true
    }
}

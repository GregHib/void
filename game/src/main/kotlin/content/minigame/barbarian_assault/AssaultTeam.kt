package content.minigame.barbarian_assault

import content.bot.isBot
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * A team recruited with a scroll or put together by the quick start room, stored on its members as "barbarian_assault_team"
 */
class AssaultTeam(var leader: Player, var room: Int, val quickStart: Boolean = false) {
    /**
     * In the order they were recruited, which is the order they stand in when a wave starts
     */
    val members: MutableList<Player> = mutableListOf(leader)
    val roles: MutableMap<Player, String> = mutableMapOf()
    var wave: PenanceWave? = null

    /**
     * The player being asked to join, the role they've picked and whether they have agreed to it
     */
    var recruit: Player? = null
    var recruitRole: String? = null
    var recruitAccepted: Boolean = false

    /**
     * Whether bots can fill the empty places, null until the leader has been asked
     */
    var bots: Boolean? = null

    val full: Boolean
        get() = members.size >= size

    val missing: List<String>
        get() = ROLES.filter { it !in roles.values }

    /**
     * Every role has to be covered, so only as many can double up as there are spaces left over
     */
    fun available(role: String, player: Player): Boolean {
        if (size < ROLES.size) {
            return true
        }
        val taken = roles.filterKeys { it != player }.values + role
        val spaces = size - members.count { it != player } - 1
        return ROLES.count { it !in taken } <= spaces
    }

    fun message(text: String) {
        for (member in members) {
            member.message(text)
        }
    }

    companion object {
        val ROLES = listOf("attacker", "defender", "collector", "healer")

        /**
         * Bots don't decide when to go down, so they only lead when there's nobody else
         */
        fun leader(members: List<Player>): Player = members.firstOrNull { !it.isBot } ?: members.first()

        /**
         * Always five, except for testing
         */
        val size: Int
            get() = Settings["barbarianAssault.teamSize", 5].coerceIn(1, 5)
    }
}

val Player.assaultTeam: AssaultTeam?
    get() = get("barbarian_assault_team")

val Player.assaultRole: String?
    get() = assaultTeam?.roles?.get(this)

fun Player.assaultLevel(role: String): Int = get("barbarian_assault_${role}_level", 1).coerceIn(1, 5)

package content.bot.allocation

import content.bot.weightedRandom

/**
 * A fixed job a bot is given by a [BotWeightedSpawn], doing [activity] for its whole life.
 * [weight], [min] and [max] decide what share of an allocation's bots get this role.
 * Bots with the same role form teams of [teamSize] and have [disabledWarnings] turned off.
 */
data class BotRole(
    val id: String,
    val activity: String,
    val weight: Int = 1,
    val min: Int = 0,
    val max: Int? = null,
    val group: String? = null,
    val groupMax: Int? = null,
    val builds: List<Pair<Build, Int>> = emptyList(),
    val combatStyle: String? = null,
    val teamSize: Int = 1,
    val disabledWarnings: List<String> = emptyList(),
) {
    fun pickBuild(): Build? = builds.weightedRandom()
}

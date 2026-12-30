package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BotWorld
import content.entity.effect.frozen
import content.skill.melee.weapon.fightStyle
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.instruction.InteractPlayer
import world.gregs.voidps.network.client.instruction.Walk

/**
 * Standing on a frozen player between attacks, neither can hit the other there and they have to click again each time.
 */
object BotStepUnder {
    /**
     * Lower than when bots eat, or they'd stand there without doing either
     */
    private const val EAT_PERCENT = 45

    /**
     * Steps underneath [target], or back out in time to attack
     * @return false when there's nothing to gain from it
     */
    fun update(bot: Bot, world: BotWorld, target: Player): Boolean {
        val player = bot.player
        // Leaves a tick to step out again before they can move
        if (player.frozen || player.delayed || target.dead || target.remaining("frozen") <= 2 || player.tile.distanceTo(target.tile) !in 0..1) {
            player.clear(UNDER)
            return false
        }
        val recovering = recovering(player)
        // Those who fight with melee can be kept at a distance instead
        if (player.fightStyle != "melee" && (!recovering || target.fightStyle == "melee")) {
            player.clear(UNDER)
            return false
        }
        if (recovering || player.remaining("action_delay") > 0) {
            player[UNDER] = target
            if (player.tile != target.tile) {
                world.execute(player, Walk(target.tile.x, target.tile.y))
            }
            return true
        }
        player.clear(UNDER)
        return world.execute(player, InteractPlayer(target.index, player.options.indexOf("Attack")))
    }

    /**
     * The player [bot] is standing on, who it isn't attacking for the moment
     */
    fun target(bot: Bot): Player? = bot.player[UNDER]

    /**
     * Whether [player] is standing on top of [bot] to keep it from fighting back
     */
    fun coveredBy(bot: Bot, player: Player): Boolean = bot.player.frozen && player.tile == bot.player.tile

    private fun recovering(player: Player): Boolean = player.levels.get(Skill.Constitution) * 100 / player.levels.getMax(Skill.Constitution).coerceAtLeast(1) < EAT_PERCENT &&
        player.inventory.items.any { it.isNotEmpty() && it.def.options.contains("Eat") }

    private const val UNDER = "bot_standing_under"
}

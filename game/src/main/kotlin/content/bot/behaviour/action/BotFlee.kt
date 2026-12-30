package content.bot.behaviour.action

import content.area.wilderness.inWilderness
import content.area.wilderness.wildernessLevel
import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.Reason
import content.bot.behaviour.condition.BotTarget.Companion.combatTarget
import content.bot.behaviour.condition.Condition
import content.bot.isBot
import content.entity.combat.attackers
import content.entity.combat.underAttack
import content.entity.effect.frozen
import content.entity.effect.frozenImmune
import content.minigame.bounty_hunter.fleeing
import content.minigame.bounty_hunter.hunts
import content.skill.magic.book.modern.teleBlocked
import content.skill.magic.jewellery.jewelleryTeleport
import content.skill.magic.spell.spell
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.move.running
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.Spiral
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.network.client.instruction.InteractInterface
import world.gregs.voidps.network.client.instruction.InteractPlayer
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * Gets away from a fight and all the way back to [area] if [condition] holds, teleporting if it's possible or running if not.
 * [fallback] is where to go instead when that's where teleports lead, or if [area] is behind a lever which can't be used.
 * As that leaves them a long way to run while teleblocked, they log out for a while once they've shaken off other bots.
 * Unlike [BotRetreat] being attacked doesn't stop it, only being frozen makes a bot turn around and fight.
 */
data class BotFlee(val area: String, val condition: Condition, val fallback: String = area) : BotAction {
    override fun start(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        if (!condition.check(bot.player)) {
            return BehaviourState.Success
        }
        bot.travel = null
        bot.player.running = true
        // Lets others know, e.g. for something to say
        bot.player["bot_fled"] = GameLoop.tick
        return BehaviourState.Running
    }

    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        val player = bot.player
        // The way back is a different one from wherever a teleport lands them, so it isn't planned until then
        if (player.dead || player.delayed || player.queue.contains("teleport")) {
            return BehaviourState.Running
        }
        val id = destination(player)
        val area = Areas.getOrNull(id)?.area ?: return BehaviourState.Failed(Reason.Invalid("No areas found with id '$id'."))
        if (player.tile in area) {
            bot.travel = null
            return if (player.fleeing) BehaviourState.Running else BehaviourState.Success
        }
        if (bot.travel?.destination?.let { it !in area } == true) {
            bot.travel = null
        }
        if (player.inWilderness) {
            if (teleport(player, world)) {
                bot.travel = null
                return BehaviourState.Running
            }
            if (canLogOut(player)) {
                player["bot_logging_out"] = true
                return BehaviourState.Running
            }
            val pursuer = pursuer(bot, world)
            if (player.frozen || (pursuer != null && canFreeze(player, pursuer))) {
                return fightBack(bot, world, pursuer)
            }
        }
        if (bot.travel == null) {
            bot.travel = area.random(player)?.let { BotTravel.to(bot, world, it) }
        }
        val state = bot.travel?.update(bot, world, frame)
        if (state != BehaviourState.Running) {
            bot.travel = null
        }
        return BehaviourState.Running
    }

    private fun destination(player: Player): String = when {
        area == fallback -> area
        player.inWilderness -> if (player.teleBlocked || player.wildernessLevel <= JEWELLERY_LEVEL) fallback else area
        else -> listOf(area, fallback).minBy { Areas[it].first().distanceTo(player.tile) }
    }

    private fun teleport(player: Player, world: BotWorld): Boolean {
        val level = player.wildernessLevel
        if (player.teleBlocked || player.delayed || level > JEWELLERY_LEVEL) {
            return false
        }
        val amulet = player.equipped(EquipSlot.Amulet).id
        if (amulet.startsWith("amulet_of_glory_") && amulet.last().isDigit()) {
            player.mode = EmptyMode
            return jewelleryTeleport(player, "worn_equipment", EquipSlot.Amulet.index, Areas["edgeville_teleport"])
        }
        if (level > TABLET_LEVEL) {
            return false
        }
        val index = player.inventory.items.indexOfFirst { it.id == TABLET }
        if (index == -1) {
            return false
        }
        player.mode = EmptyMode
        val item = player.inventory[index].def
        return world.execute(player, InteractInterface(149, 0, item.id, index, item.options.indexOf("Break")))
    }

    /**
     * Whether to get rid of the bots chasing [player] by logging out, which would be unfair on anyone else
     */
    private fun canLogOut(player: Player): Boolean {
        if (area == fallback || !player.teleBlocked || player.underAttack || player.hasClock("bot_logged_out")) {
            return false
        }
        val chasing = Players.filter { it != player && (it.combatTarget() == player || it.hunts(player)) }
        return chasing.all { it.isBot } && chasing.any { it.tile.within(player.tile, CHASE_RANGE) }
    }

    /**
     * The closest player chasing [bot] who can be attacked back
     */
    private fun pursuer(bot: Bot, world: BotWorld): Player? {
        for (tile in Spiral.spiral(bot.player.tile, SPELL_RANGE)) {
            for (enemy in BotFightPlayer.enemiesAt(bot, tile)) {
                // Those casting spells by hand stop between them
                if ((enemy.combatTarget() == bot.player || enemy in bot.player.attackers) && !BotFightPlayer.unreachable(world, bot.player, enemy)) {
                    return enemy
                }
            }
        }
        return null
    }

    /**
     * Whether a spell can stop [pursuer] without losing any ground
     */
    private fun canFreeze(player: Player, pursuer: Player) = player.spell.startsWith("ice_") && !player.hasClock("action_delay") && !pursuer.frozen && !pursuer.frozenImmune

    private fun fightBack(bot: Bot, world: BotWorld, pursuer: Player?): BehaviourState {
        bot.travel = null
        if (pursuer != null && bot.player.combatTarget() != pursuer) {
            world.execute(bot.player, InteractPlayer(pursuer.index, bot.player.options.indexOf("Attack")))
        }
        return BehaviourState.Running
    }

    private companion object {
        private const val JEWELLERY_LEVEL = 30
        private const val TABLET_LEVEL = 20
        private const val TABLET = "varrock_teleport"
        private const val SPELL_RANGE = 10
        private const val CHASE_RANGE = 30
    }
}

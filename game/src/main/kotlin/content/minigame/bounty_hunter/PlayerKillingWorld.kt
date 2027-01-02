package content.minigame.bounty_hunter

import content.area.wilderness.inWilderness
import content.bot.isBot
import content.entity.combat.attacking
import content.entity.combat.target
import content.entity.player.combat.CombatLevel
import content.entity.player.effect.skull
import content.entity.player.effect.skulled
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.isAdmin
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.network.LoginRefusal

/**
 * Whether this server is a bounty or PvP world, which share the risks and rewards of killing other players
 */
val playerKillingWorld: Boolean
    get() = bountyWorld || pvpWorld

/**
 * Whether [this] is somewhere other players can attack and take what they drop, all but the safe zones in a PvP world
 */
val Character.inDanger: Boolean
    get() = inWilderness || contains("pvp_zone")

/**
 * What bounty and PvP worlds have in common
 * https://runescape.wiki/w/PvP_world?oldid=3809701
 */
class PlayerKillingWorld : Script {

    init {
        require(!bountyWorld || !pvpWorld) { "A world can't have both world.bounty and world.pvp." }

        playerLogin {
            if (!playerKillingWorld || isBot || isAdmin()) {
                return@playerLogin null
            }
            if (CombatLevel.calculateCombatLevel(levels) < 20) {
                return@playerLogin LoginRefusal.COMBAT_LEVEL
            }
            if (carryingLoan()) {
                return@playerLogin LoginRefusal.LENT_ITEMS
            }
            null
        }

        playerSpawn {
            // Mandrith and Nastroth appear in both
            set("bounty_world", playerKillingWorld)
            markSkull()
        }

        moved {
            // Dying clears it
            markSkull()
        }

        variableSet("in_wilderness") { _, _, to ->
            if (bountyWorld) {
                time(to == true)
            }
        }

        variableSet("pvp_zone") { _, _, to ->
            time(to != null)
        }

        // Runs while in danger so only full minutes there count
        timerStart("bounty_minute") { 100 }

        // Stops players from risking less once a fight goes badly
        droppable { item ->
            val fighting = attackedByPlayer || (attacking && target is Player)
            if (!playerKillingWorld || !fighting || item.def.cost.toLong() * item.amount <= 1000) {
                return@droppable true
            }
            message("You can't drop anything that valuable while fighting another player.") // TODO proper message
            false
        }
    }

    private fun Player.time(danger: Boolean) {
        if (isBot) {
            return
        }
        if (danger) {
            softTimers.startIfAbsent("bounty_minute")
        } else {
            softTimers.stop("bounty_minute")
        }
    }

    /**
     * Borrowed items have to be banked first, those which have expired are returned after logging in
     */
    private fun Player.carryingLoan(): Boolean {
        val item: String = get("borrowed_item") ?: return false
        return remaining("borrow_timeout", epochSeconds()) > 0 && (inventory.contains(item) || equipment.contains(item))
    }

    private fun Player.markSkull() {
        if (playerKillingWorld && !isBot && !skulled) {
            skull()
        }
    }
}

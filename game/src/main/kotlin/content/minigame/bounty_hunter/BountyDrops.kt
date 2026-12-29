package content.minigame.bounty_hunter

import content.area.wilderness.inFullPvp
import content.bot.isBot
import content.entity.combat.killer
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.type.random

/**
 * Extra drops for the killer in a bounty world, better the more earning potential they've built up
 * The chances and the potential used up aren't known, only that targets were worth an extra hour of potential
 */
class BountyDrops(private val dropTables: DropTables) : Script {

    init {
        playerDeath {
            val killer = killer
            if (!bountyWorld || !inFullPvp || isBot || killer !is Player || killer == this || killer.isBot) {
                return@playerDeath
            }
            val target = killer.hunts(this)
            if (target) {
                killer.inc("bounty_target_kills")
                for (player in listOf(this, killer)) {
                    player.clear("bounty_target")
                    player.clear("bounty_bullseye")
                }
            } else {
                killer.inc("bounty_rogue_kills")
            }
            val risked = killer.risksEnough() && risksEnough()
            val potential = if (target) killer.earningPotential + 50 else killer.earningPotential
            if (risked) {
                killer.earningPotential /= 2
            }
            // Kills which cost nobody anything would be free supplies
            if (target || risked) {
                it.loot.addAll(loot(killer, potential, target))
            }
        }
    }

    private fun loot(killer: Player, potential: Int, target: Boolean): List<Item> {
        val loot = mutableListOf<Item>()
        roll(loot, "bounty_supplies", killer)
        val artefacts = when {
            target -> random.nextInt(1, 6)
            random.nextInt(100) < potential -> 1
            else -> 0
        }
        repeat(artefacts) {
            roll(loot, "bounty_artefacts", killer)
        }
        if (random.nextInt(100) < potential) {
            roll(loot, "bounty_equipment", killer)
        }
        return loot
    }

    private fun roll(loot: MutableList<Item>, table: String, killer: Player) {
        dropTables.getValue(table).roll(player = killer).map { it.toItem() }.filterTo(loot) { it.isNotEmpty() }
    }
}

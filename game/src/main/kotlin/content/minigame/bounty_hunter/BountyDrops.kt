package content.minigame.bounty_hunter

import content.area.wilderness.inFullPvp
import content.bot.isBot
import content.entity.combat.killer
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.type.random
import kotlin.math.ceil

/**
 * Extra drops for the killer in a bounty or PvP world, better the more earning potential they've built up
 * Targets are worth an extra hour of potential, the chances aren't known
 * https://web.archive.org/web/20090819003739/http://www.runescape.com/kbase/guid/pvp_worlds
 */
class BountyDrops(private val dropTables: DropTables) : Script {

    init {
        playerDeath {
            if (!playerKillingWorld || isBot) {
                return@playerDeath
            }
            // Damage dealt before logging out and back in belongs to a player who is no longer in the world
            val killer = (killer as? Player)?.let { dealer -> Players.findByAccount(dealer.accountName) } ?: return@playerDeath
            if (killer == this || killer.isBot || killer.contains("logged_out") || (!inFullPvp && !finishingFight(killer))) {
                return@playerDeath
            }
            val target = killer.hunts(this)
            if (target) {
                killer.inc("bounty_target_kills")
                for (player in listOf(this, killer)) {
                    player.clear("bounty_target")
                    player.clear("bounty_bullseye")
                }
            } else if (bountyWorld) {
                killer.inc("bounty_rogue_kills")
            }
            val risk = risk()
            val risked = killer.risksEnough() && risk >= 1.0
            val potential = if (target) killer.earningPotential + 50 else killer.earningPotential
            if (risked) {
                // Depends among other things on how much the victim lost, footage shows between 5% and 80% being used up
                val percent = (25 * risk).coerceAtMost(80.0).toInt()
                killer.earningPotential -= ceil(killer.earningPotential * percent / 100.0).toInt()
            }
            // Kills which cost nobody anything would be free supplies
            if (target || risked) {
                it.loot.addAll(loot(killer, potential, target))
            }
        }
    }

    private fun loot(killer: Player, potential: Int, target: Boolean): List<Item> {
        val loot = mutableListOf<Item>()
        // Limited by potential as the coins risked can be handed back to kill the same player over and over
        if (random.nextInt(100) < potential) {
            roll(loot, "bounty_supplies", killer)
        }
        val artefacts = when {
            target -> random.nextInt(1, 6)
            // Kills in footage from 2010 gave 3 at 100%, 3 at 64% and 2 at 23%, others 1 at 100% and none at 25%
            else -> (0 until 3).count { random.nextInt(100) < potential }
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

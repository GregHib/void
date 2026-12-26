package content.achievement

import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random

/**
 * Changes to what monsters drop for players who have finished tasks
 */
object TaskDrops {

    private val sceptre = mapOf("minotaur" to "right_skull_half", "flesh_crawler" to "bottom_of_sceptre", "catablepon" to "top_of_sceptre", "ankou" to "left_skull_half")

    private val kings = setOf("dagannoth_rex", "dagannoth_prime", "dagannoth_supreme")

    private val creations = setOf("newtroost", "unicow", "spidine", "swordchick", "jubster", "frogeel")

    fun modify(player: Player, npc: NPC, drops: MutableList<Item>) {
        when {
            // Source: "Bork" page of the RuneScape Wiki, January 2011
            npc.id == "bork" && player.hasTaskReward("varrock_elite") -> drops.replaceAll { if (it.id == "coins" || it.id.startsWith("uncut_") || it.id.endsWith("_charm")) it.copy(amount = it.amount * 2) else it }
            npc.id in kings && player.taskRewardWorn("fremennik_sea_boots", EquipSlot.Feet) == 4 -> {
                // TODO which other drops are noted
                drops.replaceAll { if (it.id == "dagannoth_bones") it.copy(id = "dagannoth_bones_noted") else it }
            }
            npc.id in creations -> {
                // TODO which drops each level of cloak notes is unknown
                val cloak = player.taskRewardWorn("ardougne_cloak", EquipSlot.Cape)
                drops.replaceAll { if (random.nextInt(4) < cloak && ItemDefinitions.getOrNull("${it.id}_noted") != null) it.copy(id = "${it.id}_noted") else it }
            }
            // TODO chance is unknown
            npc.id == "giant_mole" && player.taskRewardWorn("falador_shield", EquipSlot.Shield) == 4 && random.nextInt(10) == 0 -> drops.add(Item("mole_nose"))
            player.taskRewardWorn("varrock_armour", EquipSlot.Chest) > 0 && npc.tile in Areas["stronghold_of_security"] -> {
                val piece = sceptre.entries.firstOrNull { npc.id.startsWith(it.key) } ?: return
                // TODO chance is unknown
                if (random.nextInt(50) == 0) {
                    drops.add(Item(piece.value))
                }
            }
        }
    }
}

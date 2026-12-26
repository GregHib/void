package content.area.kandarin.baxtorian_falls.ancient_cavern

import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

/**
 * The forge above Kuradal's dungeon is the only place hot enough to repair the dragon platebody.
 * https://runescape.wiki/w/Dragon_platebody?oldid=3875807
 *
 * TODO the forge has to be lit from behind the mithril door, which needs the key from While Guthix Sleeps
 */
class DragonForge : Script {

    private val pieces = listOf("ruined_dragon_armour_lump", "ruined_dragon_armour_slice", "ruined_dragon_armour_shard")
    private val smithingLevel = 92

    init {
        itemOnObjectOperate("ruined_dragon_armour_lump,ruined_dragon_armour_slice,ruined_dragon_armour_shard,blast_fusion_hammer", "dragon_forge_anvil") {
            forge()
        }

        // https://runescape.wiki/w/Ancient_Cavern?oldid=3882268
        itemOnObjectOperate("*_bar", "dragon_forge_anvil") {
            message("The anvil resists the metal pushing it away.")
        }
    }

    private suspend fun Player.forge() {
        if (!pieces.all { inventory.contains(it) }) {
            statement("You need all three pieces of the ruined dragon armour to repair it.") // TODO proper message
            return
        }
        if (!inventory.contains("blast_fusion_hammer")) {
            statement("You need a blast fusion hammer to work the dragon metal.") // TODO proper message
            return
        }
        if (!has(Skill.Smithing, smithingLevel)) {
            statement("You need a Smithing level of $smithingLevel to repair the dragon armour.") // TODO proper message
            return
        }
        message("You set to work repairing the ruined armour.")
        anim("dragon_forge_hammer")
        delay(4)
        val success = inventory.transaction {
            for (piece in pieces) {
                remove(piece)
            }
            remove("blast_fusion_hammer")
            add("dragon_platebody")
        }
        if (!success) {
            return
        }
        exp(Skill.Smithing, 2000.0)
        item("dragon_platebody", "You finish your efforts and forge the dragon platebody!") // TODO proper message
    }
}

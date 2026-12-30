package content.skill.magic.book.lunar

import content.skill.magic.spell.removeSpellItems
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.queue.ActionPriority

class TeleGroup : Script {

    init {
        interfaceOption("Cast", "lunar_spellbook:tele_group_*") {
            val spell = it.component
            // Checked up front so nobody is taken along by a cast which then fails
            if (queue.contains(ActionPriority.Strong) || !Teleport.takeOff(this, "lunar", spell) || !removeSpellItems(spell)) {
                return@interfaceOption
            }
            val area = "${spell.removePrefix("tele_group_")}_teleport"
            val group = Players.filter { other -> other != this && other.tile.within(tile, 1) && other["accept_aid", true] }
            Teleport.teleport(this, area, "lunar", xp = Tables.int("spells.$spell.xp") / 10.0)
            for (player in group) {
                Teleport.teleport(player, area, "lunar")
            }
        }
    }
}

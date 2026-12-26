package content.achievement

import content.entity.player.dialogue.type.skillLamp
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasMax
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

class AntiqueLamp : Script {

    init {
        itemOption("Rub", "antique_lamp_*_tasks*,antique_lamp_varrock_museum") { (item, slot) ->
            val lamp = Rows.getOrNull("task_lamps.${item.id}") ?: return@itemOption
            val skill = skillLamp()
            val level = lamp.int("level")
            // Boosts don't count: "Varrock achievements" page of the RuneScape Wiki, January 2011
            if (!hasMax(skill, if (skill == Skill.Constitution) level * 10 else level)) {
                statement("You need at least level $level ${skill.name} to use this lamp on it.") // TODO proper message
                return@itemOption
            }
            if (inventory.remove(slot, item.id)) {
                val experience = lamp.int("experience")
                exp(skill, experience.toDouble())
                statement("<blue>Your wish has been granted!<br><black>You have been awarded ${experience.toDigitGroupString()} ${skill.name} experience!")
            }
        }
    }
}

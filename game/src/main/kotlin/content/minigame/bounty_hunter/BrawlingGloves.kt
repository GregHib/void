package content.minigame.bounty_hunter

import content.area.wilderness.inWilderness
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.discharge
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * Half as much experience again in bounty worlds and four times as much in their Wilderness
 * https://web.archive.org/web/20110119192359/http://www.runescape.com/kbase/guid/pvp_worlds
 */
class BrawlingGloves : Script {

    private val skills = mapOf(
        "brawling_gloves_melee" to setOf(Skill.Attack, Skill.Strength, Skill.Defence),
        "brawling_gloves_ranged" to setOf(Skill.Ranged),
        "brawling_gloves_magic" to setOf(Skill.Magic),
        "brawling_gloves_prayer" to setOf(Skill.Prayer),
        "brawling_gloves_agility" to setOf(Skill.Agility),
        "brawling_gloves_wc" to setOf(Skill.Woodcutting),
        "brawling_gloves_fm" to setOf(Skill.Firemaking),
        "brawling_gloves_mining" to setOf(Skill.Mining),
        "brawling_gloves_hunter" to setOf(Skill.Hunter),
        "brawling_gloves_thieving" to setOf(Skill.Thieving),
        "brawling_gloves_smithing" to setOf(Skill.Smithing),
        "brawling_gloves_fishing" to setOf(Skill.Fishing),
        "brawling_gloves_cooking" to setOf(Skill.Cooking),
    )

    init {
        experienceBonus { skill ->
            if (!bountyWorld || skills[equipped(EquipSlot.Hands).id]?.contains(skill) != true) {
                return@experienceBonus 1.0
            }
            // A hit can train several skills but only uses one charge
            if (!hasClock("brawling_gloves")) {
                start("brawling_gloves", 1)
                equipment.discharge(this, EquipSlot.Hands.index)
                if (equipped(EquipSlot.Hands).isEmpty()) {
                    message("Your brawling gloves have fallen apart.") // TODO proper message
                }
            }
            if (inWilderness) 4.0 else 1.5
        }
    }
}

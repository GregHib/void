package content.minigame.herblore_habitat

import content.skill.constitution.drink.jujuActive
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * The potions made from god jadinko vines give 10% more experience in the habitat and, for half an hour after
 * Papa Mambo's extra special gift, so do his clothes.
 * https://runescape.wiki/w/Herblore_Habitat?oldid=3875073#Potions
 * https://runescape.wiki/w/Witchdoctor_robes?oldid=3939819
 */
class HabitatExperience : Script {

    init {
        experience { skill, from, to ->
            val potion = when (skill) {
                Skill.Farming -> "saradomins_blessing"
                Skill.Hunter -> "zamoraks_favour"
                else -> return@experience
            }
            // Bonus experience doesn't earn a bonus of its own
            if (to <= from || get("habitat_bonus", false) || tile !in Areas["herblore_habitat"]) {
                return@experience
            }
            val bonus = (to - from) * percent(potion) / 100
            if (bonus > 0) {
                set("habitat_bonus", true)
                experience.set(skill, to + bonus)
                clear("habitat_bonus")
            }
        }

        crafted(Skill.Herblore) { recipe ->
            val made = recipe.add.firstOrNull()?.id ?: return@crafted
            if (made in jujuPotions) {
                exp(Skill.Herblore, recipe.xp * percent("guthixs_gift") / 100)
            }
        }
    }

    private fun Player.percent(potion: String): Int {
        var percent = if (jujuActive(potion)) 10 else 0
        if (hasClock("witchdoctor_boost")) {
            if (equipped(EquipSlot.Hat).id == "witchdoctor_mask") {
                percent += 2
            }
            if (equipped(EquipSlot.Chest).id == "witchdoctor_robes") {
                percent += 2
            }
            if (equipped(EquipSlot.Legs).id == "witchdoctor_legs") {
                percent += 1
            }
        }
        return percent
    }

    private val jujuPotions = setOf(
        "juju_hunter_potion_3",
        "scentless_potion_3",
        "juju_farming_potion_3",
        "juju_cooking_potion_3",
        "juju_fishing_potion_3",
        "juju_woodcutting_potion_3",
        "juju_mining_potion_3",
        "saradomins_blessing_3",
        "guthixs_gift_3",
        "zamoraks_favour_3",
    )
}

package content.minigame.herblore_habitat

import content.entity.gfx.areaGfx
import net.pearx.kasechange.toLowerSpaceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.chat.an
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.Tile

/**
 * Building is free, needs no tools and gives no experience
 * https://runescape.wiki/w/Herblore_Habitat/Construction?oldid=3687633
 */
class HabitatFeature : Script {

    init {
        objectOperate("Build", "habitat_feature_*") {
            open("habitat_feature_build")
        }

        interfaceOpened("habitat_feature_build") {
            // Opens on what's built already https://youtu.be/QYKl41457hU?t=126
            val feature = get("habitat_feature", "none")
            val index = VariableDefinitions.get("habitat_feature")!!.values.toInt(feature)
            sendScript("habitat_feature_select", index, Tables.intOrNull("habitat_features.$feature.level") ?: 1)
        }

        interfaceOption("Confirm", "habitat_feature_build:*") {
            val feature = it.component
            if (get("habitat_feature", "none") == feature) {
                // https://runescape.wiki/w/Transcript:Papa_Mambo
                message("You already have that feature in place. No need to build it again.")
                return@interfaceOption
            }
            val level = Tables.intOrNull("habitat_features.$feature.level") ?: 1
            if (levels.get(Skill.Construction) < level) {
                val name = feature.toLowerSpaceCase()
                message("You need a Construction level of $level to build${if (feature == "tall_grass" || feature == "standing_stones") "" else name.an()} $name.")
                return@interfaceOption
            }
            closeMenu()
            // https://youtu.be/QYKl41457hU?t=128
            anim("construction_build")
            delay(1)
            areaGfx("smokepuff_large", Tile(2951, 2908))
            message(Tables.stringOrNull("habitat_features.$feature.message") ?: "You remove the environmental feature, leaving the patch clear.")
            set("habitat_feature", feature)
        }
    }
}

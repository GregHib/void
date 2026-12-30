package content.minigame.barbarian_assault

import content.entity.player.dialogue.type.statement
import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.name

/**
 * Things to read around the outpost and the recruitment rooms
 */
class PenanceStatues : Script {
    init {
        objectOperate("Inspect", "penance_fighter_statue,penance_healer_statue,penance_runner_statue,penance_ranger_statue,queen_spawn_statue") { (target) ->
            for (page in Tables.stringList("penance_statues.${target.id.removeSuffix("_statue")}.plaque")) {
                statement(page)
            }
        }

        objectOperate("Read", "barbarian_assault_blackboard") {
            open("barbarian_assault_status")
        }

        interfaceOpened("barbarian_assault_status") { id ->
            interfaces.sendText(id, "name", name)
            interfaces.sendText(id, "wave", get("barbarian_assault_wave", 1).toString())
            for (role in AssaultTeam.ROLES) {
                val level = assaultLevel(role)
                interfaces.sendText(id, "${role}_points", AssaultScore.points(this, role).toString())
                interfaces.sendText(id, "${role}_level", level.toString())
                interfaces.sendText(id, "${role}_next", AssaultRewards.cost(this, role)?.toString() ?: "---") // https://youtu.be/sUtUvVA_Ugw?t=507
                interfaces.sendText(id, "${role}_reward", Tables.stringList("barbarian_assault_roles.$role.upgrades").getOrNull(level - 1) ?: "- Mastered -")
            }
        }

        objectOperate("Read", "barbarian_assault_information_scroll") {
            // https://runescape.wiki/w/Barbarian_Assault/Basics?oldid=4802958#Quickstart_Room shows a picture, the text is a summary
            statement("Quick start room. Once there is at least one ${AssaultTeam.ROLES.joinToString(", ") { it.toTitleCase() }} and five people in the room, a game will start from the lowest wave that any of them are on.") // TODO proper message
        }
    }
}

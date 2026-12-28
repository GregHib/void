package content.activity.sawmill_training

import content.entity.obj.door.enterDoor
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.statement
import content.skill.summoning.follower
import content.skill.summoning.pet.pet
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory

/**
 * The way in to the sawmill training area; no wood comes in, and none of it goes out.
 * https://runescape.wiki/w/Sawmill_training?oldid=3678029
 */
class SawmillEntrance : Script {

    private val wood = setOf("logs", "plank_2", "short_plank", "long_plank", "diagonal_cut_plank", "tooth_plank", "groove_plank", "curved_plank")

    init {
        objectOperate("Open", "door_737_closed") { (target) ->
            val inside = tile.x > target.tile.x
            if (if (inside) canLeave() else canEnter()) {
                enterDoor(target)
            }
        }

        entered("sawmill_training") {
            if (get("sawmill_job", false)) {
                open("sawmill_job_overlay")
            }
        }

        exited("sawmill_training") {
            close("sawmill_job_overlay")
            if (!get("logged_out", false)) {
                confiscate()
            }
        }
    }

    private suspend fun Player.canEnter(): Boolean {
        if (!World.members) {
            statement("You need to be on a members' world to use the sawmill.") // TODO proper message
            return false
        }
        // Lines for the level and wood are from another server and couldn't be found in a recording
        if (!has(Skill.Woodcutting, 80)) {
            npc<Neutral>("overseer", "Sorry, we don't need inexperienced woodcutters. Come back when you're at least 80 Woodcutting.")
            return false
        }
        if (follower != null || pet != null || inventory.items.any(::summoning) || equipment.items.any(::summoning)) {
            npc<Neutral>("overseer", "Sorry, you can't bring any pets, familiars or summoning items in with you.") // TODO proper message
            return false
        }
        if (inventory.items.any(::timber)) {
            npc<Neutral>("overseer", "Sorry, you can't bring any planks or logs in with you. You might get them muddled with ours.")
            return false
        }
        return true
    }

    private suspend fun Player.canLeave(): Boolean {
        if (inventory.items.none { it.id in wood }) {
            return true
        }
        npc<Angry>("overseer", "Oi! That's our wood you've got there! Give it back!")
        var leave = false
        choice("Hand over the wood and leave?") {
            // TODO proper message
            option("Yes.") {
                leave = true
            }
            option("No.")
        }
        if (leave) {
            confiscate()
        }
        return leave
    }

    private fun Player.confiscate() {
        inventory.transaction {
            for (index in inventory.indices) {
                if (inventory[index].id in wood) {
                    set(index, null)
                }
            }
        }
    }

    private fun timber(item: Item): Boolean {
        val id = item.id.removeSuffix("_noted")
        return id == "logs" || id.endsWith("_logs") || id == "plank" || id.endsWith("_plank")
    }

    private fun summoning(item: Item): Boolean = item.id == "ice_amulet" || item.def["special_points", 0] > 0 || item.def.contains("summon_experience")
}

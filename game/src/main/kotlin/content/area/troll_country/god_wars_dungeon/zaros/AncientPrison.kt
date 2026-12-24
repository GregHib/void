package content.area.troll_country.god_wars_dungeon.zaros

import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.players
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.midi
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.discharge
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

class AncientPrison : Script {

    private val threats = listOf("nex_oppose_us", "nex_revenge", "nex_imprison", "nex_power_of_shadow", "nex_mortals", "nex_know_despair")

    init {
        objectOperate("Open", "godwars_frozen_door") { (target) ->
            if (tile.y < target.tile.y) {
                tele(target.tile.add(1, 3))
                return@objectOperate
            }
            val slot = inventory.indexOf("frozen_key")
            if (slot == -1) {
                midi(threats.random(random))
                message("The door doesn't seem to budge.")
                return@objectOperate
            }
            // The fifth use destroys the key
            // https://runescape.wiki/w/Update:God_Wars_Dungeon_-_The_Ancient_Prison
            if (!inventory.discharge(this, slot)) {
                return@objectOperate
            }
            // https://youtu.be/gtPDvQBBVRg?t=8
            message("Your key loses a use as you go through the door.")
            tele(target.tile.add(1, -1))
        }

        objectOperate("Investigate", "godwars_prison_skeleton") {
            // https://web.archive.org/web/20110110214012/http://www.runescape.com/kbase/guid/ancient_prison
            // https://youtu.be/ub-YP6YW1RE?t=19
            if (inventory.contains("rope")) {
                message("There's nothing of interest here.")
                return@objectOperate
            }
            // https://youtu.be/gtPDvQBBVRg?t=16
            choice("There is a rope here...") {
                option("Take the rope.") {
                    if (inventory.add("rope")) {
                        item("rope", "You take the rope. Who said robbing the dead was a bad thing?")
                    } else {
                        inventoryFull()
                    }
                }
                option("Leave the rope.")
            }
        }

        objectOperate("Tie-rope", "godwars_prison_hole") {
            tieRope(this)
        }

        itemOnObjectOperate("rope", "godwars_prison_hole") {
            tieRope(this)
        }

        objTeleportLand("Climb-down", "godwars_prison_hole_base") { _, _ ->
            // https://youtu.be/gtPDvQBBVRg?t=31
            message("You climb down the tunnel...")
        }

        objectOperate("Squeeze-through", "godwars_prison_pipe") { (target) ->
            val east = tile.x < target.tile.x
            if (east && !enterPrison(this)) {
                return@objectOperate
            }
            val direction = if (east) Direction.EAST else Direction.WEST
            walkToDelay(target.tile.addX(if (east) -1 else 2))
            face(direction)
            anim("climb_through_pipe")
            exactMoveDelay(target.tile.addX(if (east) 2 else -1), startDelay = 30, delay = 96, direction = direction)
        }

        objectOperate("Climb-over", "godwars_prison_landslide") {
            if (tile in Areas["nex_chamber"]) {
                // https://youtu.be/gLSEH65zWXw?t=190
                message("It's too slippery to climb up from this side; you can't get out this way.")
                return@objectOperate
            }
            // https://youtu.be/jBprMq4d7vc?t=209
            statement(
                """
                <maroon>The room beyond this point is a prison!
                <maroon>There is no way out other than death or teleport.
                <maroon>Only those who can endure dangerous encounters should proceed.
                """,
            )
            // https://youtu.be/z3Xhwkjxc9A?t=13 and https://youtu.be/FfSLlmtWO3s?t=191
            // One person is from November 2012: https://youtu.be/h_nakB9cedg?t=5
            val title = when (val count = players().size) {
                0 -> "There is no one currently fighting.<br>Do you wish to climb down?"
                1 -> "There is currently one person fighting.<br>Do you wish to join them?"
                else -> "There are currently $count people fighting.<br>Do you wish to join them?"
            }
            choice(title) {
                option("Climb down.") {
                    tele(Tile(2911, 5204))
                }
                option("Stay here.") {
                    // https://youtu.be/IQdDzn_nUEo?t=4
                    message("Valuing your life, you stay where you are.")
                }
            }
        }

        objectOperate("Read", "godwars_prison_frozen_wall") {
            // https://runescape.wiki/w/Nex?oldid=3832207#Trivia
            statement(
                """
                Vita brevis breviter in brevi finietur,
                Mors venit velociter quae neminem veretur,
                Omnia mors perimit et nulli miseretur.
                """,
            )
        }
    }

    private fun tieRope(player: Player) {
        if (!player.inventory.remove("rope")) {
            player.message("You aren't carrying a rope with you.")
            return
        }
        player.anim("climb_up")
        player["godwars_prison_hole_rope"] = true
        // https://youtu.be/gtPDvQBBVRg?t=27
        player.message("You attach a rope to the broken pillar and it coils down the tunnel out of sight.")
    }

    /**
     * https://youtu.be/gtPDvQBBVRg?t=43
     */
    private suspend fun enterPrison(player: Player): Boolean {
        var enter = false
        player.choice("The following area is very dangerous.<br>Are you sure you wish to enter?") {
            option("Yes.") {
                enter = true
            }
            option("No.")
        }
        return enter
    }
}

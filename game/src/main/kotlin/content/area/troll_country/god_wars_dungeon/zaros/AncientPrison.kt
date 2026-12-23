package content.area.troll_country.god_wars_dungeon.zaros

import content.entity.player.dialogue.type.choice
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
            message("Your key loses a charge as you go through the door.")
            tele(target.tile.add(1, -1))
        }

        objectOperate("Investigate", "godwars_prison_skeleton") {
            // https://web.archive.org/web/20110110214012/http://www.runescape.com/kbase/guid/ancient_prison
            if (inventory.add("rope")) {
                message("You find a rope.") // TODO proper message
            } else {
                inventoryFull()
            }
        }

        objectOperate("Tie-rope", "godwars_prison_hole") {
            tieRope(this)
        }

        itemOnObjectOperate("rope", "godwars_prison_hole") {
            tieRope(this)
        }

        objectOperate("Squeeze-through", "godwars_prison_pipe") { (target) ->
            val east = tile.x < target.tile.x
            val direction = if (east) Direction.EAST else Direction.WEST
            walkToDelay(target.tile.addX(if (east) -1 else 2))
            face(direction)
            anim("climb_through_pipe")
            exactMoveDelay(target.tile.addX(if (east) 2 else -1), startDelay = 30, delay = 96, direction = direction)
        }

        objectOperate("Climb-over", "godwars_prison_landslide") {
            if (tile in Areas["nex_chamber"]) {
                message("There is no way back.") // TODO proper message
                return@objectOperate
            }
            // TODO proper message
            statement("The only way out of the chamber beyond is to teleport, or to die. Are you sure you want to enter?")
            choice {
                option("Yes.") {
                    tele(Tile(2911, 5204))
                }
                option("No.")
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
    }
}

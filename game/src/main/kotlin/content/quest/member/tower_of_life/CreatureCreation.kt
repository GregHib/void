package content.quest.member.tower_of_life

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.items
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.statement
import content.quest.questCompleted
import net.pearx.kasechange.toLowerSpaceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.type.Tile
import java.util.concurrent.TimeUnit

/**
 * Source: "Creature Creation" page of the RuneScape Wiki, January 2011
 */
class CreatureCreation : Script {

    init {
        objectOperate("Open", "trapdoor_76_closed") {
            if (!questCompleted("tower_of_life")) {
                statement("The trapdoor won't open.")
                return@objectOperate
            }
            set("tower_of_life_trapdoor", true)
            message("You open the trapdoor.")
        }

        objectOperate("Close", "trapdoor_76_opened") { (target) ->
            if (target.tile == TRAPDOOR) {
                set("tower_of_life_trapdoor", false)
                message("You close the trapdoor.")
            }
        }

        objectOperate("Climb-down", "trapdoor_76_opened") { (target) ->
            if (target.tile == TRAPDOOR) {
                anim("climb_down")
                delay(1)
                tele(3038, 4374)
            }
        }

        objectOperate("Climb-up", "creature_creation_ladder") { (target) ->
            if (target.tile == Tile(3038, 4375)) {
                anim("climb_up")
                delay(1)
                tele(TRAPDOOR.addY(1))
            }
        }

        objectOperate("Inspect", "symbol_of_life") { (target) ->
            val creature = creature(target) ?: return@objectOperate
            statement("You see some text scrolled above the altar on a symbol...")
            items(creature.item("first"), creature.item("second"), "${creature.string("scroll")}...")
        }

        itemOnObjectOperate("*", "symbol_of_life") { (target, item) ->
            place(target, item.id)
        }

        objectOperate("Activate", "symbol_of_life") { (target) ->
            activate(target)
        }
    }

    private fun creature(altar: GameObject): RowDefinition? = Tables.get("creature_creation").rows().firstOrNull { it.int("x") == altar.tile.x && it.int("y") == altar.tile.y }

    private suspend fun Player.place(altar: GameObject, item: String) {
        val creature = creature(altar) ?: return
        val name = item.toLowerSpaceCase()
        if (item != creature.item("first") && item != creature.item("second")) {
            message("Nothing interesting happens.")
            return
        }
        if (containsVarbit("creature_creation_placed", item)) {
            message("You already placed the $name on the altar!")
            return
        }
        if (!inventory.remove(item)) {
            return
        }
        anim("take")
        addVarbit("creature_creation_placed", item)
        statement("You place the $name on the altar.")
    }

    private suspend fun Player.activate(altar: GameObject) {
        val creature = creature(altar) ?: return
        val materials = listOf(creature.item("first"), creature.item("second"))
        if (materials.any { !containsVarbit("creature_creation_placed", it) }) {
            npc<Sad>("homunculus_3", "You no haveee the two materials need.")
            return
        }
        npc<Happy>("homunculus_3", "You have the materials needed. Here goes!")
        for (material in materials) {
            removeVarbit("creature_creation_placed", material)
        }
        altar.anim("symbol_of_life_activate")
        sound("tower_of_life_creature_appear")
        delay(2)
        val spawn = altar.tile.toCuboid(4).random(this) ?: tile
        val npc = NPCs.add(creature.rowId, spawn, ticks = TimeUnit.MINUTES.toTicks(10), owner = this)
        npc.interactPlayer(this, "Attack")
    }

    private companion object {
        val TRAPDOOR = Tile(2647, 3213)
    }
}

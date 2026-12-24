package content.skill.dungeoneering.puzzle

import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.queue.queue

/**
 * Repair a tomb in order to put its owner to rest
 */
class UnhappyGhost : Script {

    init {
        npcOperate("Talk", "ghost_dungeoneering") {
            player<Neutral>("What's wrong, spirit?")
            npc<Neutral>("...")
            statement("A feeling of anguish washes over you, and intensifies as you survey the<br>spirit's ransacked tomb.")
            npc<Neutral>("...")
            statement("The spirit looks at you hopefully.")
        }

        objectOperate("Unlock", "ransacked_tomb_coffin_*") { (target) ->
            anim("pick_padlocked_door")
            delay(2)
            message("You pick the lock and open the coffin.")
            target.replace(target.id.replace("coffin", "coffin_open"))
        }

        objectOperate("Bless-remains", "ransacked_tomb_coffin_open_*") { (target) ->
            anim("disarm_locked_door")
            message("You bless the spirit's worldly remains.")
            target.replace(target.id.replace("coffin_open", "coffin_blessed"))
            check()
        }

        objectOperate("Repair", "ransacked_tomb_pillar_damaged_*") { (target) ->
            anim("repair_collapsing_doorframe")
            delay(2)
            message("You repair the pillar.")
            target.replace(target.id.replace("damaged", "fixed"))
            check()
        }

        objectOperate("Repair", "ransacked_tomb_large_pot_broken_*") { (target) ->
            anim("take")
            message("You fix the broken vase pieces together.")
            target.replace(target.id.replace("broken", "fixed"))
            check()
        }

        objectOperate("Fill", "ransacked_tomb_chest_*") { (target) ->
            if (!inventory.remove("antique_ring")) {
                message("You have nothing to put in there.")
                return@objectOperate
            }
            anim("take")
            message("You replace the items that had been disturbed.")
            target.replace(target.id.replace("chest", "chest_complete"))
            check()
        }
    }

    private fun Player.check() {
        val dungeon = dungeonMap ?: return
        val room = dungeon.room(tile) ?: return
        val remaining = room.objects(
            dungeon,
            "ransacked_tomb_coffin_${dungeon.theme}",
            "ransacked_tomb_coffin_open",
            "ransacked_tomb_pillar_damaged",
            "ransacked_tomb_large_pot_broken",
            "ransacked_tomb_chest_${dungeon.theme}",
        )
        if (remaining.isNotEmpty()) {
            return
        }
        room.solve(dungeon, "The ghost rests in peace once more, with its tomb fully restored. The doors are now passable.")
        val ghost = room.npcs(dungeon, "ghost_dungeoneering").firstOrNull() ?: return
        ghost.anim("emote_dance")
        ghost.queue("rest", 2) {
            ghost.gfx("random_event_puff")
            NPCs.remove(ghost)
        }
    }

    companion object {
        fun spawn(dungeon: DungeonMap, room: DungeonRoom) {
            // TODO ghost cries every 16 ticks with an anim which doesn't exist in 634
            NPCs.add("ghost_dungeoneering", dungeon.tile(room, 6, 9))
            FloorItems.add(dungeon.tile(room, 5, 9), "antique_ring")
        }
    }
}

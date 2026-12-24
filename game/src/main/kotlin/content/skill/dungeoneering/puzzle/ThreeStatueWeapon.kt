package content.skill.dungeoneering.puzzle

import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.player.dialogue.type.choice
import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import content.skill.dungeoneering.puzzleDamage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.random

/**
 * Work out which weapon is missing from three statues each using a different combat style
 */
class ThreeStatueWeapon : Script {

    init {
        objectOperate("Mine", "somethings_missing_mining_wall_*") {
            if (!inventory.add("stone_block")) {
                message("You don't have enough inventory space.") // TODO proper message
                return@objectOperate
            }
            sound("mine_crumbling_wall")
            message("You mine a block out of the wall.")
        }

        itemOption("Carve", "stone_block") { (_, slot) ->
            val index = choice(listOf("Sword", "Bow", "Staff"), "What would you like to carve?") // TODO proper message
            val weapon = weapons.getOrNull(index - 1) ?: return@itemOption
            if (!inventory.replace(slot, "stone_block", "stone_$weapon")) {
                return@itemOption
            }
            anim("puzzle_carve")
            message("You carve the block into a stone weapon.")
        }

        npcOperate("Arm", "rand_somethings_missing_statue_*") { (target) ->
            val held = weapons.filter { inventory.contains("stone_$it") }
            val weapon = when (held.size) {
                0 -> {
                    message("You don't have a weapon to give to the statue.") // TODO proper message
                    return@npcOperate
                }
                1 -> held.first()
                else -> held.getOrNull(choice(held.map { "Stone $it" }) - 1) ?: return@npcOperate
            }
            arm(target, weapon)
        }

        itemOnNPCOperate("stone_sword,stone_bow,stone_staff", "rand_somethings_missing_statue_*") { (target, item) ->
            arm(target, item.id.removePrefix("stone_"))
        }
    }

    private suspend fun Player.arm(statue: NPC, weapon: String) {
        val dungeon = dungeonMap ?: return
        val room = dungeon.room(statue.tile) ?: return
        if (!statue.id.contains("_empty_") || statue.transform.isNotBlank() || room.solved) {
            return
        }
        if (!inventory.remove("stone_$weapon")) {
            return
        }
        anim("take")
        val style = statue.id.removePrefix("rand_somethings_missing_statue_").substringBefore("_")
        if (style == styles[weapon]) {
            message("You place the weapon into the statue's hands.")
            statue.transform(statue.id.replace("_empty_", "_armed_"))
            room.solve(dungeon, "You hear a clicking sound. All the doors in the room are now unlocked.")
            return
        }
        message("You place the weapon in the statue's hands...")
        delay(1)
        message("...But it doesn't fit!")
        anim("puzzle_shock_front")
        puzzleDamage(20..30)
        statue.transform("rand_somethings_missing_statue_${if (style == "range") "ranger" else style}_${weapon}_${dungeon.theme}")
        statue.anim("stone_statue_break")
        statue.queue("statue_reset", 3) {
            statue.clearTransform()
        }
    }

    private val weapons = listOf("sword", "bow", "staff")

    private val styles = mapOf("sword" to "melee", "bow" to "range", "staff" to "magic")

    companion object {
        fun spawn(dungeon: DungeonMap, room: DungeonRoom) {
            val styles = listOf("melee", "range", "magic").shuffled(random)
            val empty = styles.random(random)
            for ((index, spawner) in room.objects(dungeon, "somethings_missing_statue_spawner").withIndex()) {
                val style = styles.getOrNull(index) ?: continue
                spawner.remove()
                NPCs.add("rand_somethings_missing_statue_${style}_${if (style == empty) "empty" else "armed"}_${dungeon.theme}", spawner.tile)
            }
        }
    }
}

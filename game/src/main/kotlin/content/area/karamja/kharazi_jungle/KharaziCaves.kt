package content.area.karamja.kharazi_jungle

import content.entity.combat.killer
import content.quest.questCompleted
import content.skill.mining.Pickaxe
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile

/**
 * Way to the death wings
 * Source: "Legends' Quest" page of the RuneScape Wiki, January 2011
 */
class KharaziCaves : Script {

    init {
        objectOperate("Search", "kharazi_caves_mossy_rocks") {
            if (!questCompleted("legends_quest")) {
                message("You search the rocks but find nothing of interest.") // TODO Legends' Quest
                return@objectOperate
            }
            message("You find a crevice behind the rocks and squeeze through.") // TODO proper message
            tele(2773, 9340)
        }

        objectOperate("Exit", "kharazi_caves_exit") {
            tele(2782, 2934)
        }

        objectOperate("Search", "kharazi_caves_bookcase") {
            message("You find a crevice hidden behind the bookcase and squeeze through.") // TODO proper message
            tele(2800, 9340)
        }

        objectOperate("Search", "kharazi_caves_crevice") {
            message("You squeeze back through the crevice.") // TODO proper message
            tele(2793, 9339)
        }

        objectOperate("Open", "ancient_gate_closed,ancient_gate_2_closed") {
            if (tile.y <= 9331) {
                walkOverDelay(Tile(tile.x, 9333)) // It can be opened from the inside
                return@objectOperate
            }
            message("The gate is locked.") // TODO proper message
        }

        objectOperate("Search", "ancient_gate_closed,ancient_gate_2_closed") {
            pickLock()
        }

        objectOperate("Smash-to-bits", "kharazi_caves_boulder*") { (target) ->
            smash(target)
        }

        objectOperate("Open", "ancient_gate_3_closed,ancient_gate_4_closed") { (target) ->
            if (tile.y >= target.tile.y && !has(Skill.Strength, 50, true)) {
                return@objectOperate
            }
            message("You force the gate open and walk through.") // TODO proper message
            walkOverDelay(Tile(target.tile.x, if (tile.y >= target.tile.y) 9313 else 9315))
        }

        npcDeath("death_wing_kharazi_caves") {
            val killer = killer
            if (killer is Player) {
                killer["deadwing_task"] = true
            }
        }
    }

    private suspend fun Player.pickLock() {
        if (tile.y <= 9331) {
            message("There's nothing to pick on this side.") // TODO proper message
            return
        }
        if (!has(Skill.Thieving, 50, true)) {
            return
        }
        val pick = listOf("lockpick", "hair_clip").firstOrNull { inventory.contains(it) }
        if (pick == null) {
            message("You need a lockpick for this lock.")
            return
        }
        delay(2)
        // TODO chances are unknown
        if (!Level.success(levels.get(Skill.Thieving), 60..255)) {
            inventory.remove(pick)
            message("Your lockpick snaps.") // TODO proper message
            return
        }
        message("You manage to pick the lock.")
        walkOverDelay(Tile(tile.x.coerceIn(2809, 2810), 9330))
    }

    private suspend fun Player.smash(boulder: GameObject) {
        if (!has(Skill.Mining, 52, true)) {
            return
        }
        val pickaxe = Pickaxe.best(this)
        if (pickaxe == null) {
            message("You need a pickaxe to smash the boulder.") // TODO proper message
            return
        }
        anim("${pickaxe.id}_swing_low")
        delay(4)
        clearAnim()
        // TODO chances are unknown
        if (!Level.success(levels.get(Skill.Mining), 60..255)) {
            levels.drain(Skill.Mining, 1)
            message("You fail to smash the boulder and strain yourself.") // TODO proper message
            return
        }
        message("You smash the boulder to bits.") // TODO proper message
        boulder.remove(ticks = 20)
        // The ground under the boulder can't be walked on
        walkOverDelay(Tile(tile.x.coerceIn(boulder.tile.x, boulder.tile.x + 1), if (tile.y > boulder.tile.y) boulder.tile.y - 1 else boulder.tile.y + 2))
    }
}

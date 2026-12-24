package content.area.misthalin.zanaris.puro_puro

import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.Minimap
import world.gregs.voidps.engine.client.clearMinimap
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.minimap
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.random

/**
 * Imps which free jarred implings from hunters who get too close
 * https://runescape.wiki/w/Imp_defender
 */
class ImpDefender : Script {
    init {
        entered("puro_puro") {
            enter()
        }

        playerSpawn {
            if (tile in Areas["puro_puro"]) {
                enter()
            }
        }

        exited("puro_puro") {
            softTimers.stop("imp_defenders")
            clearMinimap()
        }

        timerStart("imp_defenders") { 2 }

        timerTick("imp_defenders") {
            if (tile !in Areas["puro_puro"]) {
                return@timerTick Timer.CANCEL
            }
            val imp = NPCs.at(tile.regionLevel).firstOrNull { it.id == "imp_defender_puro_puro" && it.tile.distanceTo(tile) <= 1 }
            if (imp != null && !hasClock("imp_defender_immunity")) {
                steal(imp)
            }
            Timer.CONTINUE
        }
    }

    private fun Player.enter() {
        minimap(Minimap.HideMap)
        softTimers.start("imp_defenders")
    }

    private fun Player.steal(imp: NPC) {
        val jar = lowestJar() ?: return
        // No further attempts for 2 minutes, or 1 minute when repellent is carried and works
        // TODO success rates aren't documented
        val repellent = inventory.contains("imp_repellent")
        val repelled = if (repellent) 80 else 0
        val failed = Level.success(levels.get(Skill.Thieving), 40 + repelled..220 + repelled)
        start("imp_defender_immunity", if (failed && repellent) 100 else 200)
        if (failed) {
            // https://youtu.be/O5_IjnlYXrU?&t=165
            message("The imp tried to steal one of your implings, but you stopped him!")
            return
        }
        if (!inventory.remove(jar)) {
            return
        }
        imp.face(this)
        imp.say("Be free!")
        // The jar is knocked a few steps away and the impling escapes
        var drop = tile
        val direction = Direction.all.random(random)
        for (i in 1..3) {
            val next = drop.add(direction)
            if (Collisions.check(next, CollisionFlag.FLOOR or CollisionFlag.FLOOR_DECORATION or CollisionFlag.OBJECT)) {
                break
            }
            drop = next
        }
        FloorItems.add(drop, "impling_jar", disappearTicks = 200, owner = this)
        val impling = NPCs.add("${jar.removeSuffix("_jar").removeSuffix("_impling")}_puro_puro_impling", drop, ticks = 100)
        impling["released"] = true
    }

    private fun Player.lowestJar(): String? = Tables.get("implings").rows()
        .sortedBy { it.int("level") }
        .map { it.item("jar") }
        .firstOrNull { inventory.contains(it) }
}

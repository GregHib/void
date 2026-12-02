package content.minigame.castle_wars

import content.entity.combat.hit.directHit
import content.entity.gfx.areaGfx
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

class CastleWarsRocks : Script {
    init {
        objectOperate("Mine", "castle_wars_blocked_tunnel_*") { (target) ->
            if (!inventory.contains("bronze_pickaxe")) {
                statement("You need a pickaxe to mine this rock. You do not have a pickaxe which you have the Mining level to use.")
                return@objectOperate
            }
            // https://youtu.be/izRAfNAXS9s?t=286
            message("You swing your pick at the rock.", ChatType.Filter)
            for (i in 0 until 10) {
                anim("bronze_pickaxe_swing_low")
                delay(8)
                if (random.nextInt(1) == 0) { // TODO success rate
                    val target = GameObjects.getShape(target.tile, target.shape) ?: break
                    if (decrease(target)) {
                        break
                    }
                }
            }
        }

        itemOnObjectOperate("explosive_potion", "castle_wars_blocked_tunnel_*") { (target) ->
            if (inventory.remove("explosive_potion")) {
                decrease(target)
                areaGfx("fire_wave_impact", target.tile.add(1, 1), height = 60)
            }
        }

        objectOperate("Collapse", "castle_wars_cave_wall_rockslide") { (target) ->
            if (!inventory.contains("bronze_pickaxe")) {
                statement("You need a pickaxe to mine this rock. You do not have a pickaxe which you have the Mining level to use.")
                return@objectOperate
            }
            // https://youtu.be/izRAfNAXS9s?t=286
            message("You swing your pick at the rock.", ChatType.Filter)
            delay(2)
            collapse(target)
        }

        itemOnObjectOperate("explosive_potion", "castle_wars_cave_wall_rockslide") { (target) ->
            if (inventory.remove("explosive_potion")) {
                collapse(target)
                areaGfx("fire_wave_impact", target.tile, height = 90)
            }
        }
    }

    private fun Player.collapse(target: GameObject) {
        val tile = when {
            target.x < 2394 -> Tile(2391, 9501)
            target.y > 9510 -> Tile(2400, 9512)
            target.x > 2406 -> Tile(2409, 9503)
            target.y < 9497 -> Tile(2401, 9494)
            else -> return
        }
        val obj = GameObjects.getLayer(tile, ObjectLayer.GROUND) ?: return
        if (obj.id == "castle_wars_blocked_tunnel_3") {
            obj.replace("castle_wars_blocked_tunnel_1")
            updateDebris(obj.tile, cleared = false)
            // https://youtu.be/izRAfNAXS9s?t=286
            message("You've collapsed the tunnel!")
            for (x in 0 until 2) {
                for (y in 0 until 2) {
                    for (player in Players.at(obj.tile.add(x, y))) {
                        player.directHit(player.levels.get(Skill.Constitution))
                    }
                }
            }
        }
    }

    private fun Player.decrease(target: GameObject): Boolean {
        // TODO success rate
        val id = target.id.substringAfterLast("_").toInt()
        // https://youtu.be/fMI0QS8HX24?t=823
        when (id) {
            1 -> message("You manage to remove some of the rocks.")
            2 -> message("You manage to clear the rest of the rocks.")
            3 -> {
                message("The tunnel has already collapsed.")
                return true
            }
            else -> return false
        }
        target.replace(target.id.replace("_$id", "_${id + 1}"))
        if (id == 2) {
            updateDebris(target.tile, cleared = true)
        }
        return id == 2
    }

    private fun updateDebris(tunnel: Tile, cleared: Boolean) {
        // Each team has the two tunnels on their side, which of them is 1 or 2 is a guess
        val key = when {
            tunnel.y < 9497 -> "saradomin_debris_cleared_1"
            tunnel.x > 2406 -> "saradomin_debris_cleared_2"
            tunnel.y > 9510 -> "zamorak_debris_cleared_1"
            tunnel.x < 2394 -> "zamorak_debris_cleared_2"
            else -> return
        }
        CastleWars.updateStatus("castle_wars_$key", cleared)
    }
}

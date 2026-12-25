package content.minigame.castle_wars

import content.entity.combat.hit.directHit
import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.gfx.areaGfx
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.shakeCamera
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

class CastleWarsBarricade : Script {
    init {
        // Attacks can't pass over a barricade, line of sight ignores this flag when the barricade itself is the target
        npcSpawn("castle_wars_barricade_*,soul_wars_barricade_*") {
            Collisions.add(tile.x, tile.y, tile.level, CollisionFlag.OBJECT_PROJECTILE_BLOCKER)
        }

        npcDeath("castle_wars_barricade_*,soul_wars_barricade_*") {
            Collisions.remove(tile.x, tile.y, tile.level, CollisionFlag.OBJECT_PROJECTILE_BLOCKER)
        }

        npcDespawn("castle_wars_barricade_*,soul_wars_barricade_*") {
            Collisions.remove(tile.x, tile.y, tile.level, CollisionFlag.OBJECT_PROJECTILE_BLOCKER)
        }

        itemOption("Set-up", "barricade_castle_wars") {
            if (GameObjects.getLayer(tile, ObjectLayer.GROUND) != null) {
                // https://youtu.be/UUiSohxhRuw?t=178
                message("You can't set up a barricade here.")
                return@itemOption
            }
            if (NPCs.at(tile).any { it.id.startsWith("castle_wars_barricade_") }) {
                // https://youtu.be/UUiSohxhRuw?t=178
                message("You can't set up a barricade here.")
                return@itemOption
            }
            if (blocked(tile)) {
                message("You can't set up a barricade here.")
                return@itemOption
            }
            if (placed[tile]?.first == GameLoop.tick) {
                message("You can't set up a barricade here.")
                return@itemOption
            }
            val team = equipped(EquipSlot.Cape).id.removeSuffix("_cloak_castle_wars")
            placed.values.removeIf { it.first != GameLoop.tick }
            val existing = NPCs.count { it.id == "castle_wars_barricade_$team" && !it.dead }
            val pending = placed.values.count { it.second == team }
            val maxBarricades = Settings["castleWars.barricadeTeamLimit", 10]
            if (existing + pending >= maxBarricades) {
                message("Your team has already set up $maxBarricades defensive barricades.")
                return@itemOption
            }
            if (!inventory.remove("barricade_castle_wars")) {
                return@itemOption
            }
            placed[tile] = GameLoop.tick to team
            stopAction()
            anim("castle_wars_barricade_setup")
            NPCs.add("castle_wars_barricade_$team", tile)
        }

        itemOnNPCOperate("tinderbox", "castle_wars_barricade_*") { (target) ->
            if (target.transformId.endsWith("burning")) {
                noInterest()
                return@itemOnNPCOperate
            }
            target.transform("${target.id}_burning")
            target.queue("barricade_burn_down", BURN_TICKS) {
                if (target.transformId.endsWith("burning")) {
                    target.animDelay("castle_wars_barricade_collapse")
                    NPCs.remove(target)
                }
            }
        }

        itemOnNPCOperate("explosive_potion", "castle_wars_barricade_*") { (target, _, slot) ->
            if (target.transformId.endsWith("burning")) {
                noInterest()
                return@itemOnNPCOperate
            }
            if (NPCs.remove(target)) {
                inventory.remove(slot, "explosive_potion")
                areaGfx("fire_wave_impact", target.tile, height = 90)
            }
        }

        itemOption("Drop", "explosive_potion") { (_, slot) ->
            if (!inventory.remove(slot, "explosive_potion")) {
                return@itemOption
            }
            shakeCamera(5, 0, 0, 0, 0)
            delay(3)
            say("Ow!")
            directHit(150)
            sound("human_hit")
            // https://youtu.be/jpxVDaLInOQ?t=724
            message("You were injured by the exploding potion.")
            clearCamera()
        }

        itemOnNPCOperate("bucket_of_water", "castle_wars_barricade_*_burning") { (target) ->
            if (inventory.replace("bucket_of_water", "bucket")) {
                target.clearTransform()
                message("You put out the fire!")
            }
        }
    }

    /**
     * Cancels whatever the player was doing, the same as walking away would
     */
    private fun Player.stopAction() {
        mode = EmptyMode
        steps.clear()
        clearWatch()
        queue.clearWeak()
        suspension = null
    }

    private fun blocked(tile: Tile) = BLOCKED_AREAS.any { tile in Areas[it] }

    /**
     * Barricades placed this tick by tile, which aren't spawned yet, with their team
     */
    private val placed = mutableMapOf<Tile, Pair<Int, String>>()

    companion object {
        private const val BURN_TICKS = 10
        private val BLOCKED_AREAS = listOf(
            "castle_wars_saradomin_start_room",
            "castle_wars_zamorak_start_room",
            "castle_wars_stones_south_west",
            "castle_wars_stones_north_east",
            "castle_wars_rocks_north",
            "castle_wars_rocks_west",
            "castle_wars_rocks_east",
            "castle_wars_rocks_south",
        )
    }
}

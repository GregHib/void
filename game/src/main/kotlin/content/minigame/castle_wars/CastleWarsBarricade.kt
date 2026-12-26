package content.minigame.castle_wars

import content.entity.combat.Combat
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
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnFloorItemInteract
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnPlayerInteract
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
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

class CastleWarsBarricade : Script {
    init {
        // Attacks can't pass over a barricade, line of sight ignores this flag when the barricade itself is the target
        npcSpawn("castle_wars_barricade_*") {
            Collisions.add(tile.x, tile.y, tile.level, CollisionFlag.OBJECT_PROJECTILE_BLOCKER)
            // Engine also adds OBJECT via the NPC collisionFlag.
            // OBJECT stops steps but is not a route blocker (PathFinder uses route-blocker flags),
            // so players walk straight up to the barricade and stop. Do not swap it for FLOOR.
            // Damage soak defaults to 10% of anything over 200 (500 -> 470). Barricades take full hits.
            set("absorb_melee", 0)
            set("absorb_stab", 0)
            set("absorb_slash", 0)
            set("absorb_crush", 0)
            set("absorb_range", 0)
            set("absorb_magic", 0)
            set("absorb_typeless", 0)
        }

        npcDeath("castle_wars_barricade_*") {
            Collisions.remove(tile.x, tile.y, tile.level, CollisionFlag.OBJECT_PROJECTILE_BLOCKER)
        }

        npcDespawn("castle_wars_barricade_*") {
            Collisions.remove(tile.x, tile.y, tile.level, CollisionFlag.OBJECT_PROJECTILE_BLOCKER)
        }

        // Standing on a barricade puts OBJECT on the start tile. Reach and line-of-sight both fail
        // from that tile, so an Attack never lands and Interact clears the mode.
        // Soft timers run before mode.tick. While on a barricade and attacking we drop OBJECT only
        // for the Combat.combat call (it checks range and swings immediately), then put it straight
        // back before mode.tick processes movement. No other player ever sees the gap, so the
        // barricade keeps blocking, and the swing is repeated every attack cycle.
        timerStart("barricade_attack") { 0 }

        timerTick("barricade_attack") {
            if (NPCs.at(tile).none { it.id.startsWith("castle_wars_barricade_") }) {
                return@timerTick Timer.CANCEL
            }
            val target = when (val current = mode) {
                is PlayerOnPlayerInteract -> if (current.option == "Attack") current.target else null
                is CombatMovement -> current.target
                else -> null
            }
            if (target != null) {
                Collisions.remove(tile.x, tile.y, tile.level, CollisionFlag.OBJECT)
                Combat.combat(this, target)
                Collisions.add(tile.x, tile.y, tile.level, CollisionFlag.OBJECT)
            }
            Timer.CONTINUE
        }

        moved {
            if (NPCs.at(tile).any { it.id.startsWith("castle_wars_barricade_") }) {
                softTimers.start("barricade_attack")
            } else {
                softTimers.stop("barricade_attack")
            }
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
            // Inventory.kt leaves a floor-item walk running. Turn it into a plain walk to the
            // item tile so the player still gets there, the new barricade doesn't stop them,
            // and the item is not picked up. Table pickups are cancelled before this runs.
            val itemTile = (mode as? PlayerOnFloorItemInteract)?.target?.tile
            placed[tile] = GameLoop.tick to team
            anim("castle_wars_barricade_setup")
            NPCs.addNow("castle_wars_barricade_$team", tile)
            softTimers.start("barricade_attack")
            if (itemTile != null && itemTile != tile) {
                walkTo(itemTile, noCollision = true)
            }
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

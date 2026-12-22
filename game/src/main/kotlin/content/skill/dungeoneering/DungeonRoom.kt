package content.skill.dungeoneering

import com.github.michaelbull.logging.InlineLogger
import content.quest.instance
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.map.zone.DynamicZones
import world.gregs.voidps.type.*
import world.gregs.voidps.type.area.Rectangle
import kotlin.collections.contains

data class DungeonRoom(val tile: Tile, val isCritical: Boolean) {
    var type: DungeonRoomType = DungeonRoomType.Normal
    val keys = mutableListOf<String>()
    val doors = arrayOfNulls<DungeonDoor>(4)
    val adjacentRooms = arrayOfNulls<DungeonRoom>(4)
    var parent: DungeonRoom? = null

    var name: String? = null
    var open: Boolean = false
    var zone: Zone? = null
    var rotation: Int = 0
    var monsters: Int = 0

    fun open(player: Player, dungeon: DungeonMap) {
        val zone = zone ?: return
        val origin = player.instance()?.tile?.zone ?: return
        if (open) {
            return
        }
        open = true
        val target = origin.add(tile.x * 2, tile.y * 2)
        val zones = get<DynamicZones>()
        val clientRotation = (4 - rotation) % 4
        val entries = mutableListOf<Triple<Zone, Zone, Int>>()
        for (sx in 0..1) {
            for (sy in 0..1) {
                // Calculate the target zone offset (tx, ty) based on CW rotation
                val tx = DungeonMap.rotateX(sx, sy, rotation, 1)
                val ty = DungeonMap.rotateY(sx, sy, rotation, 1)
                entries.add(Triple(zone.add(sx, sy), target.add(tx, ty), clientRotation))
            }
        }
        zones.copy(entries)
        // Spawn keys
        spawnKeys(player, dungeon)
        val complexity = player["dungeoneering_party_complexity", 1]
        val floor = player["dungeoneering_party_floor", 1]
        if (type == DungeonRoomType.Base) {
            DungeonTableItems.spawn(complexity, dungeon, dungeon.skills, dungeon.playerCount)
        }
        DungeonNPCs.spawn(dungeon, this, floor, complexity)
        spawnDoors(target, dungeon.theme)
    }

    private fun spawnKeys(player: Player, dungeon: DungeonMap) {
        val keySpots = findObjects(dungeon, setOf("rand_invis_key_location"))
        if (keySpots.isEmpty()) {
            if (type == DungeonRoomType.Base) {
                val tile = dungeon.startTile()
                for (key in keys) {
                    FloorItems.add(tile, key)
                }
                return
            } else {
                logger.warn { "Unable to find key tile for $zone $name" }
                for (key in keys) {
                    FloorItems.add(player.tile, key)
                }
                return
            }
        }
        for (key in keySpots) {
            key.remove()
        }
        for (key in keys) {
            FloorItems.add(keySpots.random(random).tile, key)
        }
    }

    fun findObjects(dungeon: DungeonMap, ids: Set<String>): List<GameObject> {
        val objects = mutableListOf<GameObject>()
        for (x in 0 until 16) {
            for (y in 0 until 16) {
                val tile = dungeon.tile(this, x, y)
                val obj = GameObjects.getLayer(tile, ObjectLayer.GROUND) ?: continue
                if (ids.contains(obj.id)) {
                    objects.add(obj)
                }
            }
        }
        return objects
    }

    private fun spawnDoors(target: Zone, theme: String) {
        for ((i, door) in doors.withIndex()) {
            if (door == null) {
                continue
            }
            val dir = Direction.westClockwise[i]
            val delta = when (dir) {
                Direction.WEST -> Delta(0, 7)
                Direction.NORTH -> Delta(7, 15)
                Direction.EAST -> Delta(15, 7)
                else -> Delta(7, 0)
            }
            val tile = target.tile.add(delta)
            val id = when (door) {
                is DungeonDoor.Blocked -> {
                    val skill = door.skill.name.lowercase()
                    val skillDoor = Tables.obj("skill_doors.$skill.id").replace("_frozen", "_$theme")
                    if (Tables.bool("skill_doors.$skill.in_front")) {
                        GameObjects.add(skillDoor, tile.add(dir.inverse()), rotation = i)
                        "door_$theme"
                    } else {
                        skillDoor
                    }
                }
                DungeonDoor.Guardian -> "guardian_door_$theme"
                is DungeonDoor.Locked -> {
                    GameObjects.add(door.key.replace("_key", "_door"), tile.add(dir.inverse()), rotation = i)
                    "${door.key.replace("_key", "_door")}_$theme"
                }
                DungeonDoor.Normal -> "door_$theme"
            }
            GameObjects.add(id, tile, rotation = i)
        }
    }

    companion object {
        private val logger = InlineLogger()

        fun hasGuardian(tile: Tile): Boolean {
            for (zone in dungeonRoomBounds(tile).toZones(0)) {
                if (NPCs.at(zone).any { it.def.options.contains("Attack") }) {
                    return true
                }
            }
            return false
        }

        fun dungeonRoomBounds(tile: Tile): Rectangle {
            val start = Tile(tile.x / 16 * 16 + 1, tile.y / 16 * 16 + 1)
            return Rectangle(start, 14, 14)
        }
    }
}

internal val Direction.roomIndex: Int
    get() = when (this) {
        Direction.WEST -> 0
        Direction.NORTH -> 1
        Direction.EAST -> 2
        Direction.SOUTH -> 3
        else -> -1
    }

internal fun Character.dungeonRoomBounds(): Rectangle = DungeonRoom.dungeonRoomBounds(tile)

/**
 * All living players in the same room, 16x16 rooms always line up with 2x2 zones
 */
internal fun Character.dungeonRoomPlayers(): List<Player> {
    val room = dungeonRoomBounds()
    return room.toZones(tile.level).flatMap { zone -> Players.at(zone) }.filter { it.tile in room && !it.dead }
}

/**
 * The current tile of a position in the original map of a boss room
 * @param x Horizontal offset from the unrotated room's south-west corner, 0..15
 * @param y Vertical offset from the unrotated room's south-west corner, 0..15
 * @param size The size of the entity which will be on the tile
 */
internal fun NPC.dungeonRoomTile(x: Int, y: Int, size: Int = 1): Tile {
    val room = dungeonRoomBounds()
    val rotation: Int = get("room_rotation", 0)
    return Tile(room.minX - 1 + DungeonMap.rotateX(x, y, rotation, 16 - size), room.minY - 1 + DungeonMap.rotateY(x, y, rotation, 16 - size), tile.level)
}

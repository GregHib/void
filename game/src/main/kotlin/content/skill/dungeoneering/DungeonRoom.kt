package content.skill.dungeoneering

import com.github.michaelbull.logging.InlineLogger
import content.quest.instance
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.entity.obj.replace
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
        spawnFishingSpots(dungeon, complexity)
        spawnDoors(target, dungeon.theme)
    }

    /**
     * Rates from recordings of 171 rooms with 685 placeholders, 73 of which were fishing spots.
     */
    private fun spawnFishingSpots(dungeon: DungeonMap, complexity: Int) {
        if (complexity < 2) {
            return
        }
        // TODO floor 1 had lower tier spots than the party could fish, how much does the floor limit them?
        val highest = (dungeon.skills.getValue(Skill.Fishing) / 10 + 1).coerceIn(1, if (World.members) 10 else 5)
        for (placeholder in findObjects(dungeon, setOf("rand_fishing_resource"))) {
            // TODO does the chance depend on the floor, complexity or party size?
            if (random.nextInt(1000) >= FISHING_SPOT_CHANCE) {
                continue
            }
            // Mostly one of the two best tiers the party can fish, otherwise any of those below
            val tier = if (highest <= 2 || random.nextInt(100) < BEST_FISHING_TIER_CHANCE) {
                (highest - random.nextInt(2)).coerceAtLeast(1)
            } else {
                1 + random.nextInt(highest - 2)
            }
            placeholder.replace("rand_fishing_resource_$tier")
        }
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

        /**
         * Chance out of 1000 of a placeholder being replaced with a fishing spot
         */
        private const val FISHING_SPOT_CHANCE = 107
        private const val BEST_FISHING_TIER_CHANCE = 80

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

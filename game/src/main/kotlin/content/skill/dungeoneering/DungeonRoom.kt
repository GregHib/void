package content.skill.dungeoneering

import com.github.michaelbull.logging.InlineLogger
import content.entity.combat.hit.damage
import content.quest.instance
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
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
import kotlin.random.nextInt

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

    /**
     * The type of puzzle to be solved, null if not a [DungeonRoomType.Puzzle] room
     */
    var puzzle: String? = null
    var solved: Boolean = false

    /**
     * Progress or layout specific to the [puzzle]
     */
    var state: Int = 0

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
        spawnTrees(dungeon, complexity)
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

    /**
     * Rates from recordings of 851 placeholders, 196 of which were trees.
     */
    private fun spawnTrees(dungeon: DungeonMap, complexity: Int) {
        if (complexity < 2) {
            return
        }
        val (placeholderId, suffix) = TREE_THEMES[dungeon.theme] ?: return
        // TODO floor 1 had lower tier trees than the party could chop, how much does the floor limit them?
        val highest = (dungeon.skills.getValue(Skill.Woodcutting) / 10 + 1).coerceIn(1, if (World.members) 10 else 5)
        for (placeholder in findObjects(dungeon, setOf(placeholderId))) {
            // TODO does the chance depend on the floor, complexity or party size?
            if (random.nextInt(1000) >= TREE_CHANCE) {
                continue
            }
            // Mostly two tiers below the best the party can chop
            val roll = random.nextInt(100)
            val below = when {
                roll < 5 -> 0
                roll < 26 -> 1
                roll < 71 -> 2
                roll < 90 -> 3
                else -> 4 + random.nextInt(5)
            }
            val tree = TREES[(highest - below).coerceAtLeast(1) - 1]
            placeholder.replace("${tree}_tree$suffix")
        }
    }

    /**
     * Party members which are currently inside the room
     */
    fun players(dungeon: DungeonMap): List<Player> {
        val bounds = dungeonRoomBounds(dungeon.tile(this))
        return dungeon.members.filter { it.tile in bounds }
    }

    fun message(dungeon: DungeonMap, message: String) {
        for (player in players(dungeon)) {
            player.message(message)
        }
    }

    /**
     * Unlocks the puzzle doors
     */
    fun solve(dungeon: DungeonMap, message: String? = null) {
        if (solved) {
            return
        }
        solved = true
        if (message != null) {
            message(dungeon, message)
        }
        areaSound("dungeon_puzzle_unlock", dungeon.tile(this, 7, 7), radius = 15)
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

    /**
     * Objects in the room on any layer which ids start with one of [prefixes]
     */
    fun objects(dungeon: DungeonMap, vararg prefixes: String): List<GameObject> {
        val origin = dungeon.tile(this)
        val objects = mutableListOf<GameObject>()
        for (x in 0 until 16) {
            for (y in 0 until 16) {
                for (obj in GameObjects.at(origin.add(x, y))) {
                    if (prefixes.any { obj.id.startsWith(it) }) {
                        objects.add(obj)
                    }
                }
            }
        }
        return objects
    }

    /**
     * Npcs in the room which ids start with [prefix]
     */
    fun npcs(dungeon: DungeonMap, prefix: String): List<NPC> {
        val origin = dungeon.tile(this)
        return Rectangle(origin, 16, 16).toZones(origin.level).flatMap { NPCs.at(it) }.filter { it.id.startsWith(prefix) }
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
                    // TODO unknown if puzzles also have to be solved when locked by a key
                    puzzleDoor(i, theme) ?: "${door.key.replace("_key", "_door")}_$theme"
                }
                DungeonDoor.Normal -> puzzleDoor(i, theme) ?: "door_$theme"
            }
            GameObjects.add(id, tile, rotation = i)
        }
    }

    private fun puzzleDoor(index: Int, theme: String): String? {
        val entrance = adjacentRooms[index] ?: return null
        if (entrance == parent) {
            return null
        }
        val door = Tables.stringOrNull("dungeon_puzzles.$puzzle.door") ?: return null
        return "${door}_$theme"
    }

    companion object {
        private val logger = InlineLogger()

        /**
         * Chance out of 1000 of a placeholder being replaced with a fishing spot
         */
        private const val FISHING_SPOT_CHANCE = 107
        private const val BEST_FISHING_TIER_CHANCE = 80

        /**
         * Chance out of 1000 of a placeholder being replaced with a tree
         */
        private const val TREE_CHANCE = 230

        /**
         * Tree names from the lowest tier to the highest
         */
        private val TREES = listOf("tangle_gum", "seeping_elm", "blood_spindle", "utuku", "spinebeam", "bovistrangler", "thigat", "corpsethorn", "entgallow", "grave_creeper")

        /**
         * Tree placeholder and tree id suffix for each theme, the stump of a tree
         * has the same wall model as the placeholder of its theme
         */
        private val TREE_THEMES = mapOf(
            "frozen" to ("rand_woodcutting_resource_frzn" to "_3"),
            "abandoned" to ("rand_woodcutting_resource_abnd" to "_2"),
            "furnished" to ("rand_woodcutting_resource_furn" to ""),
            "occult" to ("rand_woodcutting_resource_oclt" to "_4"),
            "warped" to ("rand_woodcutting_resource_wrpd" to "_5"),
        )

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

internal val Character.dungeonRoom: DungeonRoom?
    get() = dungeonMap?.room(tile)

/**
 * Hurts the player for failing a puzzle by [percent] of their maximum life points
 */
internal fun Player.puzzleDamage(percent: IntRange, delay: Int = 0) {
    damage((levels.getMax(Skill.Constitution) * random.nextInt(percent) / 100).coerceAtLeast(1), delay)
}

/**
 * Removes this object along with any original object it was placed over
 */
internal fun GameObject.clear() {
    val layer = ObjectLayer.layer(shape)
    remove()
    GameObjects.getLayer(tile, layer)?.remove()
}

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

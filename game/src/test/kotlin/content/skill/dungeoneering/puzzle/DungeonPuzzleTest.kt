package content.skill.dungeoneering.puzzle

import WorldTest
import content.quest.joinInstance
import content.quest.smallInstance
import content.skill.dungeoneering.DungeonDoor
import content.skill.dungeoneering.DungeonGenerator
import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.DungeonRoomType
import content.skill.dungeoneering.DungeonSize
import messages
import objectOption
import org.junit.jupiter.api.Assertions.assertTrue
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.map.collision.blocked
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

/**
 * Opens a single puzzle room without the rest of the dungeon
 */
abstract class DungeonPuzzleTest : WorldTest() {

    lateinit var player: Player
    lateinit var dungeon: DungeonMap
    lateinit var room: DungeonRoom

    /**
     * @param exits the sides of the unrotated room with doors, south is always the entrance
     */
    fun openRoom(type: String, exits: String, theme: String = "frozen", rotation: Int = 0, seed: Int = 0, monsters: Boolean = false) {
        val row = Tables.get("${theme}_c5_puzzle").rows().first { it.string("type") == type && it.rowId.endsWith("_$exits") }
        openRooms(theme, listOf(row), rotation, seed)
        room = dungeon.room(1, 1)!!
        if (!monsters) {
            // Stop monsters interrupting
            for (npc in room.npcs(dungeon, "").filter { it["in_multi_combat", false] }) {
                NPCs.remove(npc)
            }
            tick()
        }
    }

    fun openRooms(theme: String, rows: List<RowDefinition>, rotation: Int = 0, seed: Int = 0) {
        setRandom(Random(seed))
        player = createPlayer()
        for (skill in Skill.all) {
            player.experience.set(skill, Level.experience(skill, if (skill == Skill.Constitution) 990 else 99))
            player.levels.restore(skill, 1000)
        }
        val grid = arrayOfNulls<DungeonRoom>(16)
        val rooms = rows.mapIndexed { index, row -> room(row, if (rows.size == 1) Tile(1, 1) else Tile(index % 4, index / 4), theme, rotation) }
        for (room in rooms) {
            grid[room.tile.y * 4 + room.tile.x] = room
        }
        dungeon = DungeonMap(4, 4, Tile(0, 0), grid, theme, 1)
        val instance = player.smallInstance(logout = false)
        dungeon.region = instance
        dungeon.players.add(player.index)
        player["dungeon"] = dungeon
        player["in_dungeoneering"] = true
        player["dungeoneering_party_complexity"] = 5
        player["dungeoneering_party_floor"] = 30
        player.joinInstance(instance)
        for (room in rooms) {
            room.open(player, dungeon)
        }
        player.tele(dungeon.tile(rooms.first(), 8, 8))
        tick(2)
    }

    private fun room(row: RowDefinition, tile: Tile, theme: String, rotation: Int): DungeonRoom {
        val room = DungeonRoom(tile, true)
        room.type = DungeonRoomType.Puzzle
        room.name = row.rowId
        room.zone = Zone(row.int("x"), row.int("y"))
        room.rotation = rotation
        for ((side, door) in row.boolList("doors").withIndex()) {
            if (!door) {
                continue
            }
            val index = (side - rotation + 4) % 4
            val adjacent = DungeonRoom(tile.add(Direction.westClockwise[index]), true)
            room.doors[index] = DungeonDoor.Normal
            room.adjacentRooms[index] = adjacent
            if (side == 3) {
                room.parent = adjacent
            }
        }
        DungeonGenerator(DungeonSize.Small, 1, 5).assignPuzzle(room, "${theme}_c5_puzzle")
        return room
    }

    fun tile(x: Int, y: Int) = dungeon.tile(room, x, y)

    fun obj(prefix: String): GameObject = room.objects(dungeon, prefix).first()

    fun npc(prefix: String): NPC = room.npcs(dungeon, prefix).first()

    /**
     * Interacts from a tile next to [obj]
     */
    fun use(obj: GameObject, option: String, ticks: Int = 6) {
        if (player.tile.distanceTo(obj.nearestTo(player.tile)) > 1) {
            player.tele(nextTo(obj))
        }
        player.objectOption(obj, option)
        tick(ticks)
    }

    /**
     * If [obj] can be interacted with from [tile]
     */
    fun reachable(obj: GameObject, tile: Tile): Boolean {
        val direction = obj.nearestTo(tile).delta(tile).toDirection()
        return !player.blocked(tile.add(direction), direction.inverse())
    }

    /**
     * Tile bordering [obj] which it can be interacted with from, preferably without having to cross anything
     */
    fun nextTo(obj: GameObject): Tile {
        if (ObjectLayer.layer(obj.shape) == ObjectLayer.WALL) {
            val opposite = obj.tile.add(Direction.westClockwise[obj.rotation])
            return if (opposite in area(player.tile)) opposite else obj.tile
        }
        val rows = (0 until obj.height).flatMap { listOf(obj.tile.add(-1, it), obj.tile.add(obj.width, it)) }
        val columns = (0 until obj.width).flatMap { listOf(obj.tile.add(it, -1), obj.tile.add(it, obj.height)) }
        val area = area(player.tile)
        val tiles = (rows + columns).filter { reachable(obj, it) }
        return tiles.firstOrNull { it in area } ?: tiles.first()
    }

    /**
     * Every tile which can be walked to from [start]
     */
    fun area(start: Tile): Set<Tile> {
        val tiles = mutableSetOf(start)
        val queue = ArrayDeque(tiles)
        while (queue.isNotEmpty()) {
            val tile = queue.removeFirst()
            for (direction in Direction.cardinal) {
                val next = tile.add(direction)
                if (dungeon.room(next) == room && !player.blocked(tile, direction) && tiles.add(next)) {
                    queue.add(next)
                }
            }
        }
        return tiles
    }

    fun assertMessage(message: String) = assertTrue(player.messages.any { it.contains(message) }) { "Expected '$message' in ${player.messages}" }
}

package content.skill.dungeoneering

import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile
import java.util.ArrayDeque

/**
 * @param playerCount The number of players the dungeon was designed for (not necessarily the number that are currently playing)
 */
class DungeonMap(
    val width: Int,
    val height: Int,
    val start: Tile,
    val grid: Array<DungeonRoom?>,
    val theme: String,
    val playerCount: Int,
) {
    var region = Region.EMPTY
        set(value) {
            field = value
            key = Instances.key(value)
        }
    private var key: Long? = null
    val players = mutableListOf<Int>()

    /**
     * The party has moved on to another floor, logged out players can't return
     */
    var ended = false

    /**
     * Attempts left at each fishing spot which has been fished from
     */
    val fishingAttempts = mutableMapOf<Tile, Int>()

    /**
     * If the instance is still being used by this dungeon
     */
    val active: Boolean
        get() = !ended && Instances.valid(region, key)

    val members: List<Player>
        get() = players.mapNotNull { i -> Players.indexed(i) }

    val skills: Map<Skill, Int>
        get() = maxSkills(this@DungeonMap.members)

    private val Direction.index: Int
        get() = when (this) {
            Direction.WEST -> 0
            Direction.NORTH -> 1
            Direction.EAST -> 2
            Direction.SOUTH -> 3
            else -> -1
        }

    /**
     * Prints the map dynamically.
     * @param innerRoomWidth The inside width of each room in characters.
     */
    fun prettyPrint(innerRoomWidth: Int = 9, print: (Array<CharArray>) -> Unit = ::printOut) {
        val halfWidth = innerRoomWidth / 2
        val wallOffset = halfWidth + 1
        val stepX = 2 * halfWidth + 2
        val stepY = 4 // Inside height remains 3, so step Y is 4

        val charWidth = stepX * width + 1
        val charHeight = stepY * height + 1
        val renderGrid = Array(charHeight) { CharArray(charWidth) { ' ' } }

        // PASS 1: Draw all walls and corners first so boundaries are established globally
        for (y in 0 until height) {
            for (x in 0 until width) {
                grid[y * width + x] ?: continue

                val cx = stepX * x + (stepX / 2)
                val cy = stepY * (height - 1 - y) + (stepY / 2)

                // Draw corners
                renderGrid[cy - 2][cx - wallOffset] = '+'
                renderGrid[cy - 2][cx + wallOffset] = '+'
                renderGrid[cy + 2][cx - wallOffset] = '+'
                renderGrid[cy + 2][cx + wallOffset] = '+'

                // Draw horizontal walls (North & South)
                for (dx in -halfWidth..halfWidth) {
                    renderGrid[cy - 2][cx + dx] = '-'
                    renderGrid[cy + 2][cx + dx] = '-'
                }

                // Draw vertical walls (West & East)
                for (dy in -1..1) {
                    renderGrid[cy + dy][cx - wallOffset] = '|'
                    renderGrid[cy + dy][cx + wallOffset] = '|'
                }
            }
        }

        // PASS 2: Overwrite the structure with labels, keys, and doors
        for (y in 0 until height) {
            for (x in 0 until width) {
                val room = grid[y * width + x] ?: continue

                val cx = stepX * x + (stepX / 2)
                val cy = stepY * (height - 1 - y) + (stepY / 2)

                // Draw room label (centered on the line above the middle line)
                writeCentered(renderGrid, cy - 1, cx, (if (room.type == DungeonRoomType.Normal && room.isCritical) "Critical" else room.type.name).take(innerRoomWidth - 2))

                // Draw room contents / dropped keys
                if (room.keys.isNotEmpty()) {
                    // Place the centre dot on the middle row
                    renderGrid[cy][cx] = '.'
                    // Write the key abbreviation on the lower row
                    val firstKeyStr = getKeyAbbrev(room.keys.first()).lowercase()
                    writeCentered(renderGrid, cy + 1, cx, firstKeyStr)
                } else {
                    renderGrid[cy][cx] = '.'
                }

                // Draw doors
                for (dir in Direction.westClockwise) {
                    val door = room.doors[dir.index]

                    // Midpoint offsets for doors
                    val wx = cx + when (dir) {
                        Direction.WEST -> -wallOffset
                        Direction.EAST -> wallOffset
                        else -> 0
                    }
                    val wy = cy + when (dir) {
                        Direction.NORTH -> -2
                        Direction.SOUTH -> 2
                        else -> 0
                    }

                    if (door == null) {
                        continue
                    }

                    // Check if traversing outwards (from parent to child)
                    val adjacentRoom = room.adjacentRooms[dir.index]
                    val isOutward = adjacentRoom != null && adjacentRoom.parent == room

                    // Determine door label based on door type and outward traversal status
                    val doorLabel = when {
                        door is DungeonDoor.Locked -> {
                            getKeyAbbrev(door.key).uppercase()
                        }
                        isOutward && door is DungeonDoor.Guardian -> {
                            "guardian".take(innerRoomWidth - 2).uppercase()
                        }
                        isOutward && door is DungeonDoor.Blocked -> {
                            "${door.level}${door.skill.name}".take(innerRoomWidth - 2).uppercase()
                        }
                        else -> {
                            "   " // 3-space gap for empty doors / open passages
                        }
                    }

                    writeCentered(renderGrid, wy, wx, doorLabel)
                }
            }
        }
        print.invoke(renderGrid)
    }

    private fun printOut(renderGrid: Array<CharArray>) {
        // Print ASCII Map
        for (row in renderGrid) {
            println(row.joinToString(""))
        }

        // Print Key inventory
        println("\nRoom Inventory:")
        var keysFound = false
        for (y in height - 1 downTo 0) {
            for (x in 0 until width) {
                val room = grid[y * width + x] ?: continue
                if (room.keys.isNotEmpty()) {
                    keysFound = true
                    val keysStr = room.keys.joinToString(", ") { getKeyAbbrev(it).lowercase() }
                    val typeStr = when (room.type) {
                        DungeonRoomType.Base -> "Start Room"
                        DungeonRoomType.Boss -> "Boss Room"
                        DungeonRoomType.Puzzle -> "Puzzle Room"
                        DungeonRoomType.Normal -> if (room.isCritical) "Critical Normal" else "Bonus Normal"
                    }
                    val zoneStr = room.zone?.let { " [Template at: (${it.x}, ${it.y}), Rot: ${room.rotation * 90}]" } ?: ""
                    println("  Room at ($x, $y) [$typeStr]$zoneStr contains key(s): [ $keysStr ]")
                }
            }
        }
        if (!keysFound) {
            println("  No keys placed.")
        }
    }

    /**
     * Helper to write a string centered horizontally at a specific coordinate on the grid.
     * Prevents empty spaces in door labels from overwriting existing alphanumeric characters.
     */
    private fun writeCentered(grid: Array<CharArray>, y: Int, x: Int, text: String) {
        val startX = x - (text.length / 2)
        for (i in text.indices) {
            val targetX = startX + i
            if (targetX in grid[y].indices) {
                val existingChar = grid[y][targetX]
                val incomingChar = text[i]

                // Guard against overwriting an established door/key name with path whitespace
                if (incomingChar == ' ' && (existingChar.isLetterOrDigit() || existingChar == '_')) {
                    continue
                }
                grid[y][targetX] = incomingChar
            }
        }
    }

    fun start() = room(start.x, start.y)!!

    fun startTile() = tile(start()).add(8, 8)

    fun room(x: Int, y: Int): DungeonRoom? = grid[y * width + x]

    fun room(tile: Tile): DungeonRoom? {
        val offset = tile.minus(region.tile)
        return room(offset.x / 16, offset.y / 16)
    }

    fun tile(room: DungeonRoom): Tile = region.tile.add(room.tile.x * 16, room.tile.y * 16)

    fun tile(room: DungeonRoom, x: Int, y: Int): Tile {
        val rotX = rotateX(x, y, room.rotation, 15)
        val rotY = rotateY(x, y, room.rotation, 15)
        return tile(room).add(rotX, rotY)
    }

    /**
     * South-west tile of a [size] by [size] entity placed at [x], [y] in the unrotated [room]
     */
    fun tile(room: DungeonRoom, x: Int, y: Int, size: Int): Tile {
        val rotX = rotateX(x, y, room.rotation, 16 - size)
        val rotY = rotateY(x, y, room.rotation, 16 - size)
        return tile(room).add(rotX, rotY)
    }

    fun direction(room: DungeonRoom, direction: Direction): Direction = direction.rotate(((4 - room.rotation) % 4) * 2)

    /**
     * Runs [block] in [ticks] time, replacing any in [room] with the same [name], unless the dungeon has since been left
     */
    fun queue(room: DungeonRoom, name: String, ticks: Int, block: () -> Unit) {
        World.queue("${name}_${tile(room).id}", ticks - 1) {
            if (active) {
                block()
            }
        }
    }

    fun clearQueue(room: DungeonRoom, name: String) {
        World.clearQueue("${name}_${tile(room).id}")
    }

    fun traverse(filter: (from: DungeonRoom, door: DungeonDoor, neighbour: DungeonRoom) -> Boolean = { _, _, _ -> true }): List<DungeonRoom> = traverse(start(), width, height, grid, filter)

    companion object {
        fun maxSkills(members: List<Player>): Map<Skill, Int> = Skill.all.associateWith { skill -> members.maxOf { it.levels.getMax(skill) } }

        fun rotateX(x: Int, y: Int, rotation: Int, size: Int) = when (rotation) {
            0 -> x
            1 -> size - y
            2 -> size - x
            3 -> y
            else -> x
        }

        fun rotateY(x: Int, y: Int, rotation: Int, size: Int) = when (rotation) {
            0 -> y
            1 -> x
            2 -> size - y
            3 -> size - x
            else -> y
        }

        /**
         * Converts a key string ID (e.g. "blue_rectangle_key") into a 5-letter abbreviation.
         * Takes the first letter of the colour and the first letter of the shape.
         * Special handling maps "black" to 'k' to avoid conflicts with "blue".
         */
        internal fun getKeyAbbrev(keyId: String): String {
            val parts = keyId.lowercase().split("_")
            val abbrev = "${parts[0].take(3)}_${parts[1].take(3)}"
            return abbrev
        }

        /**
         * Breadth-first search
         */
        internal fun traverse(
            start: DungeonRoom,
            width: Int,
            height: Int,
            grid: Array<DungeonRoom?>,
            canTraverse: (from: DungeonRoom, door: DungeonDoor, neighbour: DungeonRoom) -> Boolean = { _, _, _ -> true },
        ): List<DungeonRoom> {
            val visitedList = mutableListOf<DungeonRoom>()
            val visitedSet = mutableSetOf<DungeonRoom>()
            val queue = ArrayDeque<DungeonRoom>()

            queue.add(start)
            visitedSet.add(start)

            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                visitedList.add(curr)
                for ((i, door) in curr.doors.withIndex()) {
                    if (door == null) {
                        continue
                    }
                    val dir = Direction.westClockwise[i]
                    val nx = curr.tile.x + dir.delta.x
                    val ny = curr.tile.y + dir.delta.y
                    if (nx in 0 until width && ny in 0 until height) {
                        val neighbour = grid[ny * width + nx]
                        if (neighbour != null && neighbour !in visitedSet) {
                            if (canTraverse(curr, door, neighbour)) {
                                visitedSet.add(neighbour)
                                queue.add(neighbour)
                            }
                        }
                    }
                }
            }
            return visitedList
        }
    }
}

internal val Character.dungeonMap: DungeonMap?
    get() = get("dungeon")

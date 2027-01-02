package content.skill.dungeoneering

import com.github.michaelbull.logging.InlineLogger
import org.rsmod.game.pathfinder.PathFinder
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.cache.definition.data.NPCDefinition
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.skill.level.Interpolation
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.map.collision.CollisionStrategyProvider
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.area.Rectangle
import world.gregs.voidps.type.random
import kotlin.random.nextInt

object DungeonNPCs {

    private val logger = InlineLogger()

    private fun spawnBoss(dungeon: DungeonMap, room: DungeonRoom) {
        val members = dungeon.members.sortedBy { it.combatLevel }.take(dungeon.playerCount)
        val average = members.sumOf { it.combatLevel } / members.size

        val row = Rows.getOrNull("boss_spawns.${room.name}") ?: return

        val ids = row.npcList("ids")
        // Take lowest level
        val id = ids
            .filter { NPCDefinitions.get(it).combat <= average }
            .maxByOrNull { NPCDefinitions.get(it).combat }
            ?: ids.first()

        val tile = row.tile("tile")
        val direction = Direction.SOUTH
        val actual = Tile(tile.x.rem(16), tile.y.rem(16))
        val clientRotation = (4 - room.rotation) % 4
        val boss = NPCs.add(id, dungeon.tile(room, actual.x, actual.y), direction.rotate(clientRotation * 2))
        boss["in_multi_combat"] = true
        room.monsters++
    }

    fun spawn(dungeon: DungeonMap, room: DungeonRoom, floor: Int, complexity: Int) {
        when (room.type) {
            DungeonRoomType.Base -> NPCs.add("smuggler_dungeoneering", dungeon.startTile().addX(-1))
            DungeonRoomType.Boss -> spawnBoss(dungeon, room)
            DungeonRoomType.Puzzle -> {
                // TODO
            }
            DungeonRoomType.Normal -> spawnMonsters(room, dungeon, floor, complexity)
        }
    }

    private fun spawnMonsters(room: DungeonRoom, dungeon: DungeonMap, floor: Int, complexity: Int) {
        val npcSpawns = room.findObjects(dungeon, setOf("rand_npc_spawn_1x1", "rand_npc_spawn_2x2", "rand_npc_spawn_3x3", "rand_npc_spawn_4x4", "rand_npc_spawn_5x5"))
        if (npcSpawns.isEmpty()) {
            logger.warn { "No spawn points found in room ${room.name} ${room.type} ${room.zone}" }
            return
        }
        for (spawn in npcSpawns) {
            spawn.remove()
        }
        // https://runescape.wiki/w/Dungeoneering/Monsters#Overview
        if (random.nextInt(10) == 0) {
            return
        }
        val spawnCount = random.nextInt(1..dungeon.playerCount + 3)
        val members = dungeon.members.sortedBy { it.combatLevel }.take(dungeon.playerCount)
        val average = members.sumOf { it.combatLevel } / members.size

        // TODO replace with accurate algorithm
        val combatLevel = dungeon.members.maxOf { it.combatLevel }
        var total = (average * (Interpolation.lerp(floor, 1..60, 50..100) / 100.0)).toInt()
        total += complexityBonus(combatLevel, complexity)

        val npcs = mutableListOf<String>()
        npcs.addAll(Tables.npcList("dungeon_monsters.base.npcs"))
        val list = Tables.npcListOrNull("dungeon_monsters.${dungeon.theme}.npcs")
        if (list != null) {
            npcs.addAll(list)
        }
        for (i in 0 until spawnCount) {
            total = total.coerceAtLeast(1)
            val id = npcs.filter { NPCDefinitions.get(it).combat <= total }.randomOrNull(random)
            if (id == null) {
                logger.warn { "Failed to find dungeoneering monster with combat=$total" }
                break
            }
            val def = NPCDefinitions.get(id)
            val spawn = npcSpawns.random(random)
            val rect = when (spawn.id) {
                "rand_npc_spawn_1x1" -> Rectangle(spawn.tile, 1, 1)
                "rand_npc_spawn_2x2" -> Rectangle(spawn.tile, 2, 2)
                "rand_npc_spawn_3x3" -> Rectangle(spawn.tile, 3, 3)
                "rand_npc_spawn_4x4" -> Rectangle(spawn.tile, 4, 4)
                "rand_npc_spawn_5x5" -> Rectangle(spawn.tile, 5, 5)
                else -> continue
            }
            val tile = spawnTile(DungeonRoom.dungeonRoomBounds(dungeon.tile(room)), rect, def)
            if (tile == null) {
                logger.warn { "Failed to find dungeoneering spawn combat=$total, zone=${room.zone} spawns=$npcSpawns" }
                continue
            }
            val npc = NPCs.add(id, tile)
            npc["in_multi_combat"] = true
            total -= def.combat
            room.monsters++
        }
    }

    /**
     * Rooms only have one [placeholder] but monsters are spread over the whole of it, https://youtu.be/C5G4sXKrVSI?t=375
     * has two monsters nine tiles apart as the door opens. Estimated that any tile which can be reached is equally likely.
     */
    private fun spawnTile(room: Rectangle, placeholder: Rectangle, def: NPCDefinition): Tile? {
        val collision = CollisionStrategyProvider.get(def)
        val pathFinder = get<PathFinder>()
        repeat(20) {
            val tile = room.random(collision, def.size, CollisionFlag.BLOCK_NPCS) ?: return null
            if (pathFinder.findPath(level = tile.level, srcX = placeholder.minX, srcZ = placeholder.minY, destX = tile.x, destZ = tile.y, moveNear = false).success) {
                return tile
            }
        }
        return placeholder.random(collision, def.size, CollisionFlag.BLOCK_NPCS)
    }

    /**
     * Complexity bonus based off a sample of rs3 low (c1) and high (c6) dungeons
     * Max combat level of monsters increases by approx: +40 @ 125 combat, +8 @ 32 combat, +0 @ 3 combat
     */
    private fun complexityBonus(combatLevel: Int, complexity: Int): Int = Interpolation.lerp(
        value = combatLevel,
        inRange = 3..138,
        result = 0..when (complexity) {
            2 -> 5
            3 -> 15
            4 -> 25
            5 -> 35
            6 -> 45
            else -> 0
        },
    )
}

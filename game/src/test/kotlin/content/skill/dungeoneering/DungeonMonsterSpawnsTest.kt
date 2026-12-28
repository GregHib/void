package content.skill.dungeoneering

import WorldTest
import content.quest.smallInstance
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.rsmod.game.pathfinder.PathFinder
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.get
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class DungeonMonsterSpawnsTest : WorldTest() {

    @ParameterizedTest
    @ValueSource(strings = ["normal_0_nesw", "normal_13_ns", "normal_19_sw"])
    fun `Monsters spread out over reachable parts of a room`(name: String) {
        setRandom(Random(name.hashCode()))
        val player = createPlayer {
            for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence)) {
                it.experience.set(skill, Level.experience(70))
            }
        }
        val room = DungeonRoom(Tile(0, 0), isCritical = true)
        room.zone = Zone(Tables.int("frozen_c1_normal.$name.x"), Tables.int("frozen_c1_normal.$name.y"))
        room.doors[3] = DungeonDoor.Normal
        val dungeon = DungeonMap(1, 1, Tile(0, 0), arrayOf(room), "frozen", 1)
        dungeon.region = player.smallInstance(logout = false)
        dungeon.players.add(player.index)
        val entrance = dungeon.tile(room, 7, 1)
        val pathFinder = get<PathFinder>()

        val distances = mutableListOf<Int>()
        repeat(30) {
            NPCs.clear()
            room.open = false
            room.open(player, dungeon)
            val tiles = NPCs.map { it.tile }
            for (tile in tiles) {
                assertTrue(tile in DungeonRoom.dungeonRoomBounds(entrance))
                assertTrue(pathFinder.findPath(level = 0, srcX = entrance.x, srcZ = entrance.y, destX = tile.x, destZ = tile.y, moveNear = false).success) { "Unreachable $tile" }
                distances.addAll(tiles.filter { it != tile }.map { it.distanceTo(tile) })
            }
        }

        assertTrue(distances.average() > 4.0) { "Average distance ${distances.average()}" }
    }
}

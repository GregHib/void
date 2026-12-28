package content.skill.dungeoneering.boss

import WorldTest
import content.entity.combat.hit.directHit
import content.skill.dungeoneering.dungeonMap
import content.skill.dungeoneering.dungeonRoomBounds
import content.skill.slayer.categories
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.client.command.Commands
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.PlayerRights
import world.gregs.voidps.engine.entity.character.player.rights
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.area.Rectangle

/**
 * Fights take place in a real dungeon where boss rooms can be rotated
 */
class DungeonBossCommandTest : WorldTest() {

    @TestFactory
    fun `Killing every boss unlocks the exit in rotated rooms`() = listOf("frozen", "abandoned", "occult", "warped").flatMap { theme ->
        Tables.get("${theme}_c1_boss").rows().filter { it.intOrNull("start_floor") != null && it.rowId != "divine_skinweaver" }.flatMap { room ->
            (0..3).map { rotation ->
                DynamicTest.dynamicTest("$theme ${room.rowId} $rotation") {
                    kill(theme, room.rowId, rotation)
                    afterEach()
                    beforeEach()
                }
            }
        }
    }

    private fun kill(theme: String, name: String, rotation: Int) {
        val player = createPlayer(Tile(3449, 3725), "${name}_$rotation")
        player.rights = PlayerRights.Admin
        runTest { Commands.call(player, "dungeon_boss $name") }
        tick(5)
        val dungeon = player.dungeonMap!!
        val room = dungeon.room(0, 1)!!
        room.rotation = rotation
        room.doors.fill(null) // Entrance is always on the other side of the room to the exit

        room.open(player, dungeon)
        tick()
        val centre = dungeon.tile(room, 8, 4)
        val zones = player.dungeonRoomBounds().toZones(centre.level) + centre.toCuboid(8).toZones(centre.level)
        val bosses = zones.toSet().flatMap { NPCs.at(it) }.filter { it.categories.contains("dungeoneering_boss") }
        assertTrue(bosses.isNotEmpty())
        val bounds = bosses.first().dungeonRoomBounds()
        val area = Rectangle(bounds.minX - 1, bounds.minY - 1, bounds.maxX + 1, bounds.maxY + 1)
        for (boss in bosses) {
            assertTrue(boss.tile in area && boss.tile.add(boss.size - 1, boss.size - 1) in area)
            boss["gravecreeper_stage"] = 3 // Skip burying
            boss.directHit(player, 100_000)
            tick(2)
        }
        // The flesh-spoiler leaves its core behind
        if (name == "flesh_spoiler_haasghenahk") {
            tick(8)
            val core = zones.toSet().flatMap { NPCs.at(it) }.first { it.id.startsWith("rand_oclt_eyesplosion_static_") }
            core.directHit(player, 100_000)
            tick(2)
        }

        assertTrue(area.any { GameObjects.getLayer(it, ObjectLayer.GROUND)?.id == "rand_dungeon_end_trapdoor_unlocked_$theme" })
        tick(30)
    }
}

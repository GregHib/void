package content.skill.dungeoneering.boss

import WorldTest
import content.entity.combat.hit.directHit
import content.skill.dungeoneering.dungeonRoomBounds
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.CombatDefinitions
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.get
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.area.Rectangle
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

/**
 * Fights take place in the original boss rooms which dungeons are copied from
 */
class DungeonBossTest : WorldTest() {

    // Yk'Lagor is bound until his mages are killed
    private val peaceful = setOf("divine_skinweaver", "yklagor_the_thunderous")

    private val themes = listOf("frozen", "abandoned", "furnished", "occult", "warped")

    @TestFactory
    fun `Every boss room has a boss`() = rooms().map { (theme, room) ->
        DynamicTest.dynamicTest("$theme ${room.rowId}") {
            val bosses = bosses(room)
            assertTrue(bosses.isNotEmpty()) { "No boss_spawns for room ${room.rowId}" }
            for (boss in bosses) {
                val tile = boss.tile("tile")
                assertEquals(room.int("x") / 2, tile.x / 16)
                assertEquals(room.int("y") / 2, tile.y / 16)
                for (id in boss.npcList("ids")) {
                    val def = NPCDefinitions.get(id)
                    if (id == "divine_skinweaver_dungeoneering") {
                        continue // Can't be killed
                    }
                    assertTrue(def["categories", emptySet<String>()].contains("dungeoneering_boss")) { "Missing category $id" }
                    val combat = get<CombatDefinitions>().getOrNull(def["combat_def", id])
                    assertTrue(combat != null) { "Missing combat definition $id" }
                }
            }
        }
    }

    @TestFactory
    fun `Killing every boss unlocks the exit`() = rooms().map { (theme, room) ->
        DynamicTest.dynamicTest("$theme ${room.rowId}") {
            val (player, npcs) = start(room, 0)
            if (npcs.any { it.id == "divine_skinweaver_dungeoneering" }) {
                return@dynamicTest // Can't be killed
            }
            for (npc in npcs) {
                assertNotNull(exit(npc, "rand_dungeon_end_trapdoor_locked_$theme"))
                npc["gravecreeper_stage"] = 3 // Skip burying
                npc.directHit(player, 100_000)
                tick(2)
            }
            // The flesh-spoiler leaves its core behind
            if (room.rowId == "flesh_spoiler_haasghenahk") {
                assertNotNull(exit(npcs.first(), "rand_dungeon_end_trapdoor_locked_$theme"))
                tick(8)
                val core = NPCs.at(npcs.first().tile.add(1, 1)).first { it.id.startsWith("rand_oclt_eyesplosion_static_") }
                core.directHit(player, 100_000)
                tick(2)
            }
            assertNotNull(exit(npcs.first(), "rand_dungeon_end_trapdoor_unlocked_$theme"))
            tick(30)
            clear()
        }
    }

    @TestFactory
    fun `Fight every tier of boss`() = rooms().filter { it.second.rowId !in peaceful }.flatMap { (theme, room) ->
        val tiers = bosses(room).first().npcList("ids").size
        listOf(0, tiers - 1).distinct().map { tier ->
            DynamicTest.dynamicTest("$theme ${room.rowId} $tier") {
                setRandom(Random(tier))
                val (player, npcs) = start(room, tier, if (tier == 0) 20 else 99, invincible = true)
                player.npcOption(npcs.first(), "Attack")
                var damaged = false
                repeat(150) {
                    tick()
                    damaged = damaged || player.levels.get(Skill.Constitution) < 9900
                    if (player.levels.get(Skill.Constitution) < 5000) {
                        player.levels.set(Skill.Constitution, 9900)
                    }
                }
                assertTrue(damaged) { "Player was never damaged" }
                clear()
            }
        }
    }

    private fun start(room: RowDefinition, tier: Int, level: Int = 99, invincible: Boolean = false): Pair<Player, List<NPC>> {
        val npcs = bosses(room).map { boss ->
            val ids = boss.npcList("ids")
            createNPC(ids[tier.coerceAtMost(ids.lastIndex)], boss.tile("tile")) {
                it["in_multi_combat"] = true
            }
        }
        if (invincible) {
            for (npc in npcs) {
                npc.levels.set(Skill.Constitution, 1_000_000)
            }
        }
        val player = createPlayer(Tile(room.int("x") * 8 + 8, room.int("y") * 8 + 2), "${room.rowId}_$tier") {
            it["in_multi_combat"] = true
            for (skill in Skill.all) {
                it.experience.set(skill, Level.experience(skill, level))
                it.levels.set(skill, level)
            }
            it.levels.set(Skill.Constitution, 9900)
        }
        player.levels.set(Skill.Constitution, 9900)
        return player to npcs
    }

    private fun clear() {
        afterEach()
        beforeEach()
    }

    private fun exit(npc: NPC, id: String): GameObject? {
        val room = npc.dungeonRoomBounds()
        return Rectangle(room.minX - 1, room.minY - 1, room.maxX + 1, room.maxY + 1)
            .firstNotNullOfOrNull { tile -> GameObjects.getLayer(tile, ObjectLayer.GROUND)?.takeIf { it.id == id } }
    }

    private fun rooms(): List<Pair<String, RowDefinition>> = themes.flatMap { theme ->
        val rows = Tables.getOrNull("${theme}_c1_boss")?.rows() ?: emptyList()
        rows.filter { it.intOrNull("start_floor") != null }.map { theme to it }
    }

    private fun bosses(room: RowDefinition) = Tables.get("boss_spawns").rows().filter { it.rowId == room.rowId || it.rowId.startsWith("${room.rowId}_") }
}

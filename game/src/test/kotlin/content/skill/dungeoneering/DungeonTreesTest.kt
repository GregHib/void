package content.skill.dungeoneering

import FakeRandom
import WorldTest
import content.quest.smallInstance
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.blocked
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone
import world.gregs.voidps.type.setRandom

internal class DungeonTreesTest : WorldTest() {

    @ParameterizedTest
    @CsvSource(
        "frozen, ''",
        "abandoned, _2",
        "furnished, _3",
        "occult, _4",
        "warped, _5",
    )
    fun `Trees replace placeholders and can be felled`(theme: String, suffix: String) {
        // Always spawn, two tiers below the best and succeed
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = if (until == 100) 50 else 0

            override fun nextDouble() = 0.0
        })
        val player = createPlayer()
        player.levels.set(Skill.Woodcutting, 20)

        val trees = Tables.get("${theme}_c5_normal").rows().firstNotNullOf { row ->
            val dungeon = dungeon(player, theme, Zone(row.int("x"), row.int("y")))
            val room = dungeon.room(0, 0)!!
            room.findObjects(dungeon, setOf("blood_spindle_tree$suffix", "tangle_gum_tree$suffix")).ifEmpty { null }
        }

        assertTrue(trees.all { it.id == "tangle_gum_tree$suffix" })
        val tree = trees.first()
        player.inventory.add("novite_hatchet")
        // Trees grow out of walls, so stand on whichever side is open
        player.tele(Direction.cardinal.map { tree.tile.add(it) }.first { !player.blocked(tree.tile, it.delta(tree.tile).toDirection()) })
        player.objectOption(tree, "Chop")
        tickIf { GameObjects.contains(tree) }

        assertEquals(1, player.inventory.count("tangle_gum_branches"))
        tick(100)
        assertEquals("tangle_gum_tree${suffix}_stump", GameObjects.findOrNull(tree.tile, "tangle_gum_tree${suffix}_stump")?.id)
    }

    private fun dungeon(player: Player, theme: String, zone: Zone): DungeonMap {
        val room = DungeonRoom(Tile(0, 0), true)
        room.type = DungeonRoomType.Normal
        room.zone = zone
        val dungeon = DungeonMap(1, 1, Tile(0, 0), arrayOf(room), theme, 1)
        dungeon.region = player.smallInstance(logout = false)
        dungeon.players.add(player.index)
        player["dungeon"] = dungeon
        player["dungeoneering_party_complexity"] = 2
        room.open(player, dungeon)
        return dungeon
    }
}

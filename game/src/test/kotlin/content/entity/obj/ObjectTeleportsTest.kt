package content.entity.obj

import WorldTest
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.ObjectDefinitions
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

class ObjectTeleportsTest : WorldTest() {

    @Test
    fun `Every teleport id can match an object`() {
        // Parsed one file at a time as teleports sharing an option and tile overwrite each other
        val stale = configFiles.list(Settings["map.teleports"]).flatMap { path ->
            ObjectTeleports().parse(listOf(path)).values.flatMap { it.values }
                .filterNot { it.id in awaitingFix || matchable(it.id) }
                .map { "${it.id} at ${it.tile} in $path" }
        }

        assertEquals(emptyList<String>(), stale)
    }

    /**
     * Teleports match on an object's string id, or on its number while it has no other string id
     */
    private fun matchable(id: String): Boolean {
        val number = id.toIntOrNull() ?: return ObjectDefinitions.contains(id)
        return ObjectDefinitions.get(number).stringId.ifEmpty { id } == id
    }

    @Test
    fun `Climb up and down a ship's ladder in Port Sarim`() {
        assertTeleport("wilderness_ship_ladder_up", Tile(3034, 3214), "Climb-up", from = Tile(3035, 3214), to = Tile(3035, 3214, 1))
        assertTeleport("wilderness_ship_ladder_down", Tile(3034, 3214, 1), "Climb-down", from = Tile(3035, 3214, 1), to = Tile(3035, 3214))
    }

    @Test
    fun `Climb up and down the ship's ladder on Crandor`() {
        assertTeleport("wilderness_ship_ladder_up", Tile(2847, 3235), "Climb-up", from = Tile(2848, 3235), to = Tile(2848, 3235, 1))
        assertTeleport("wilderness_ship_ladder_down", Tile(2847, 3235, 1), "Climb-down", from = Tile(2848, 3235, 1), to = Tile(2848, 3235))
    }

    @Test
    fun `Climb out of Draynor sewers`() {
        assertTeleport("poison_waste_sewer_ladder_up", Tile(3118, 9643), "Climb-up", from = Tile(3118, 9644), to = Tile(3118, 3243))
    }

    @Test
    fun `Exit the abyss through the chaos rift`() {
        assertTeleport("chaos_rift", Tile(3044, 4842), "Exit-through", from = Tile(3044, 4843), to = Tile(2269, 4840))
    }

    @Test
    fun `Climb between the web ladders`() {
        assertTeleport("web_ladder_2_halloween_2009", Tile(3744, 5288), "Climb-down", from = Tile(3744, 5287), to = Tile(3936, 5372, 2))
        assertTeleport("web_ladder_halloween_2009", Tile(3936, 5373, 2), "Climb", from = Tile(3936, 5372, 2), to = Tile(3744, 5287))
    }

    private fun assertTeleport(id: String, tile: Tile, option: String, from: Tile, to: Tile) {
        val player = createPlayer(from)

        player.objectOption(GameObjects.find(tile, id), option)
        tick(5)

        assertEquals(to, player.tile)
    }

    private companion object {
        // TODO remove once GregHib/void#1577 replaces the Heroes' Guild basement ladder
        private val awaitingFix = setOf("tithe_roof_g")
    }
}

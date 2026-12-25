package content.area.wilderness

import WorldTest
import content.skill.magic.book.modern.teleBlock
import objectOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals

class WildernessObeliskTest : WorldTest() {

    @Test
    fun `Teleport destinations only include wilderness obelisks`() {
        assertEquals(
            setOf(
                "wilderness_obelisk_bandit_camp",
                "wilderness_obelisk_frozen_waste_plateau",
                "wilderness_obelisk_graveyard_of_shadows",
                "wilderness_obelisk_lava_maze",
                "wilderness_obelisk_rogues_castle",
                "wilderness_obelisk_stealing_creation",
            ),
            Areas.tagged("wilderness_obelisk").map { it.name }.toSet(),
        )
    }

    @Test
    fun `Teleport using wilderness obelisk`() {
        val player = createPlayer(Tile(3154, 3619))
        val obj = GameObjects.find(Tile(3154, 3618)) { it.id.startsWith("wilderness_obelisk") }
        player.objectOption(obj, "Activate")
        tick(1)
        player.walkTo(player.tile.addX(1))
        tick(11)
        assertEquals(Tile(3306, 3915), player.tile)
    }

    @Test
    fun `Can't use obelisk to teleport if tele blocked`() {
        val player = createPlayer(Tile(3154, 3619))
        val obj = GameObjects.find(Tile(3154, 3618)) { it.id.startsWith("wilderness_obelisk") }
        player.objectOption(obj, "Activate")
        tick(1)
        player.teleBlock(player, 20)
        player.walkTo(player.tile.addX(1))
        tick(11)
        assertEquals(Tile(3155, 3619), player.tile)
    }
}

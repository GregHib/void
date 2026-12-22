package content.area.kandarin.feldip_hills

import WorldTest
import dialogueContinue
import dialogueOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

class GuTanothTest : WorldTest() {

    @Test
    fun `Pay to jump the gap and return for free`() {
        val player = createPlayer(Tile(2531, 3025))
        player.levels.set(Skill.Agility, 25)
        player.inventory.add("coins", 30)

        player.objectOption(GameObjects.find(Tile(2530, 3026), "gu_tanoth_gap_south"), "Jump-over")
        tick(3)
        offer(player)
        tick(10)
        assertEquals(Tile(2530, 3029), player.tile)
        assertEquals(10, player.inventory.count("coins"))
        player.skipDialogues()

        player.objectOption(GameObjects.find(Tile(2531, 3029), "gu_tanoth_gap_north"), "Jump-over")
        tick(10)
        assertEquals(Tile(2531, 3026), player.tile)
        assertEquals(10, player.inventory.count("coins"))
    }

    @Test
    fun `Can't jump the gap without coins or agility`() {
        val player = createPlayer(Tile(2531, 3025))
        val gap = GameObjects.find(Tile(2530, 3026), "gu_tanoth_gap_south")
        player.inventory.add("coins", 19)
        player.levels.set(Skill.Agility, 25)

        player.objectOption(gap, "Jump-over")
        tick(3)
        offer(player)
        tick(10)
        assertEquals(19, player.inventory.count("coins"))
        assertEquals(true, player.tile.y < 3029)
        player.skipDialogues()

        player.inventory.add("coins", 1)
        player.levels.set(Skill.Agility, 24)
        player.objectOption(gap, "Jump-over")
        tick(10)
        assertEquals(20, player.inventory.count("coins"))
        assertEquals(true, player.tile.y < 3029)
    }

    private fun offer(player: Player) {
        player.dialogueContinue(3)
        player.dialogueOption(1)
        player.dialogueContinue(2)
    }

    @Test
    fun `Climb the battlement once friends with the ogres`() {
        val player = createPlayer(Tile(2506, 3012))
        val battlement = GameObjects.find(Tile(2507, 3012), "gu_tanoth_battlement")

        player.objectOption(battlement, "Climb-over")
        tick(5)
        assertEquals(Tile(2506, 3012), player.tile)

        player["watchtower"] = "completed"
        player.objectOption(battlement, "Climb-over")
        tick(5)
        assertEquals(Tile(2508, 3012), player.tile)

        player.objectOption(battlement, "Climb-over")
        tick(5)
        assertEquals(Tile(2506, 3012), player.tile)
    }
}

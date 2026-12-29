package content.area.misthalin.edgeville

import WorldTest
import content.area.wilderness.inMultiCombat
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.type.Tile
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MultiCombatTest : WorldTest() {

    private val edgeville = Tile(3083, 3530)
    private val banditCamp = Tile(3040, 3650)

    @Test
    fun `Only inside of an area is multi combat and not the box around it`() {
        val player = createPlayer(edgeville)
        assertFalse(player.inMultiCombat)
        player.tele(banditCamp)
        tick()
        assertTrue(player.inMultiCombat)
        player.tele(edgeville)
        tick()
        assertFalse(player.inMultiCombat)
    }

    @Test
    fun `Npcs only spawn in multi combat inside of an area`() {
        assertFalse(createNPC("skeleton", edgeville).inMultiCombat)
        assertTrue(createNPC("skeleton", banditCamp).inMultiCombat)
    }
}

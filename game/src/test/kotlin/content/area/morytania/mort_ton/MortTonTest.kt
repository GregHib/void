package content.area.morytania.mort_ton

import WorldTest
import content.entity.combat.hit.directHit
import dialogueOption
import itemOnItem
import itemOnNpc
import npcOption
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import skipDialogues
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.menu
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MortTonTest : WorldTest() {

    private val tile = emptyTile

    @Test
    fun `Make serum 207`() {
        val player = createPlayer(tile)
        player.levels.set(Skill.Herblore, 15)
        player.inventory.add("tarromin_potion_unf")
        player.inventory.add("ashes")

        player.itemOnItem("ashes", "tarromin_potion_unf")
        tick(5)

        assertTrue(player.inventory.contains("serum_207_3"))
        assertEquals(50.0, player.experience.get(Skill.Herblore))
    }

    @Test
    fun `Serum 207 cures Razmire for a while`() {
        val player = createPlayer(tile)
        val razmire = createNPC("razmire_keelgan", tile.addY(1))
        player.inventory.add("serum_207_1")

        player.itemOnNpc(razmire, 0)
        tick(2)
        assertTrue(player["razmire_keelgan_cured", false])
        assertEquals("vial", player.inventory[0].id)

        player.npcOption(razmire, "Trade-General-Store")
        tick(2)
        assertEquals("shop", player.menu)
        player.closeMenu()

        tick(200)
        assertFalse(player["razmire_keelgan_cured", false])
    }

    @Test
    fun `Another dose of serum 207 lasts the full time`() {
        val player = createPlayer(tile)
        val razmire = createNPC("razmire_keelgan", tile.addY(1))
        player.inventory.add("serum_207_2")

        player.itemOnNpc(razmire, 0)
        tick(150)
        player.itemOnNpc(razmire, 0)
        tick(100)
        assertEquals("vial", player.inventory[0].id)
        assertTrue(player["razmire_keelgan_cured", false])

        tick(110)
        assertFalse(player["razmire_keelgan_cured", false])
    }

    @ParameterizedTest
    @CsvSource("razmire_keelgan", "ulsquire_shauncy")
    fun `Serum 208 cures for good`(id: String) {
        val player = createPlayer(tile)
        val npc = createNPC(id, tile.addY(1))
        player.inventory.add("serum_208_2")

        player.itemOnNpc(npc, 0)
        tick(2)
        player.skipDialogues()
        val coins = player.inventory.count("coins")
        assertTrue(coins in 180..220)
        assertTrue(player.inventory.contains("serum_208_1"))

        tick(210)
        assertTrue(player["${id}_cured", false])
        player.itemOnNpc(npc, 0)
        tick(2)
        assertTrue(player.inventory.contains("serum_208_1"))
        assertEquals(coins, player.inventory.count("coins"))
    }

    @Test
    fun `Ask Razmire for the building store`() {
        val player = createPlayer(tile)
        player["razmire_keelgan_cured"] = true
        val razmire = createNPC("razmire_keelgan", tile.addY(1))

        player.npcOption(razmire, "Talk-to")
        tick(1)
        player.skipDialogues()
        player.dialogueOption(2)
        tick(1)

        assertEquals("shop", player.menu)
        assertEquals("razmire_builders_merchants", player["shop", ""])
    }

    @ParameterizedTest
    @CsvSource("serum_207_2, serum_207_1, afflicted, mort_ton_local", "serum_208_1, vial, afflicted_2, mort_ton_local_2")
    fun `Curing the afflicted gives a reward`(serum: String, left: String, id: String, local: String) {
        val player = createPlayer(tile)
        val npc = createNPC(id, tile.addY(1))
        player.inventory.add(serum)

        player.itemOnNpc(npc, 0)
        tick(1)

        assertEquals(left, player.inventory[0].id)
        assertEquals(local, npc.transformId)
        assertTrue(player.inventory.items.count { it.isNotEmpty() } >= 2)
        tick(205)
        assertEquals(id, npc.transformId)
        assertEquals(null, npc.huntMode)
    }

    @Test
    fun `Dying whilst cured doesn't stop the afflicted hunting`() {
        val player = createPlayer(tile)
        val npc = createNPC("afflicted", tile.addY(1))
        player.inventory.add("serum_207_1")
        player.itemOnNpc(npc, 0)
        tick(1)
        assertEquals("", npc.huntMode)

        npc.levels.drain(Skill.Constitution, 300)
        tickIf(20) { !npc.hide }
        tickIf(60) { npc.hide }

        assertEquals("afflicted", npc.transformId)
        assertEquals(null, npc.huntMode)
    }

    @Test
    fun `Shadows hit first by a familiar aren't left paused`() {
        val player = createPlayer(tile)
        val shade = createNPC("fiyr_shadow_shade_catacombs", tile.addY(1))
        val familiar = createNPC("spirit_wolf_familiar", tile.add(1, 1))
        familiar.ownerIndex = player.index

        shade.directHit(familiar, 10, "melee")
        tick(3)

        assertEquals("fiyr_shade", shade.transformId)
        assertTrue(shade.mode !is PauseMode)
    }

    @ParameterizedTest
    @CsvSource(
        "loar_shadow, loar_shade, loar_remains",
        "phrin_shadow_shade_catacombs, phrin_shade, phrin_remains",
        "riyl_shadow_shade_catacombs, riyl_shade, riyl_remains",
        "asyn_shadow_shade_catacombs, asyn_shade, asyn_remains",
        "fiyr_shadow_shade_catacombs, fiyr_shade, fiyr_remains",
    )
    fun `Shadows rise to fight and leave their remains`(id: String, risen: String, remains: String) {
        val player = createPlayer(emptyTile)
        val shade = createNPC(id, emptyTile.addY(1))

        player.npcOption(shade, "Attack")
        tickIf(100) { shade.transformId == id }
        assertEquals(risen, shade.transformId)

        shade["damage_dealers"] = mutableMapOf(player to 1100)
        shade.levels.drain(Skill.Constitution, 1100)
        tickIf(20) { FloorItems.at(shade.tile).none { it.id == remains } }
    }
}

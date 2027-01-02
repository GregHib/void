package content.area.asgarnia.white_wolf_mountain

import WorldTest
import containsMessage
import dialogueOption
import npcOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.SettingsReload
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import java.util.Properties

class RohakTest : WorldTest() {

    private val table = Tile(2867, 9875)

    private fun skipMissing(skip: Boolean) {
        val properties = Properties()
        properties.putAll(settings)
        properties["quests.requirements.skipMissing"] = skip.toString()
        Settings.load(properties)
        SettingsReload.now()
    }

    @AfterEach
    fun reset() {
        skipMissing(false)
    }

    private fun talk(coins: Int): Pair<Player, NPC> {
        val rohak = createNPC("rohak", Tile(2865, 9876))
        val player = createPlayer(Tile(2865, 9877))
        player.inventory.add("coins", coins)
        player.npcOption(rohak, "Talk-to")
        tick(2)
        return player to rohak
    }

    @Test
    fun `Buy a rock cake which is baked and left on the table`() {
        skipMissing(true)
        val (player, rohak) = talk(coins = 150)
        assertEquals("rohak_3", rohak.def(player).stringId)
        player.skipDialogues()
        player.dialogueOption(2)
        player.skipDialogues()
        player.dialogueOption(1)
        tick(2)

        assertEquals(50, player.inventory.count("coins"))
        assertNull(FloorItems.firstOrNull(table, "dwarven_rock_cake"))
        tickIf(30) { FloorItems.firstOrNull(table, "dwarven_rock_cake") == null }
        assertEquals(Tile(2866, 9875), rohak.tile)
        assertEquals(player.name, FloorItems.first(table, "dwarven_rock_cake").owner)
    }

    @Test
    fun `Can't buy a rock cake without enough coins`() {
        skipMissing(true)
        val (player, _) = talk(coins = 99)
        player.skipDialogues()
        player.dialogueOption(2)
        player.skipDialogues()
        player.dialogueOption(1)
        tick(30)

        assertTrue(player.containsMessage("You can not afford that."))
        assertEquals(99, player.inventory.count("coins"))
        assertNull(FloorItems.firstOrNull(table, "dwarven_rock_cake"))
    }

    @Test
    fun `Only greets players who haven't helped his son`() {
        val (player, rohak) = talk(coins = 150)
        assertEquals("rohak_2", rohak.def(player).stringId)
        assertNotNull(player.dialogue)
        player.skipDialogues()
        assertNull(player.dialogue)
    }
}

package content.skill.cooking.brewing

import WorldTest
import dialogueOption
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

internal class BrewersTest : WorldTest() {

    override var loadNpcs = true

    @TestFactory
    fun `Buy ale yeast`() = listOf(
        Triple("blandebir_keldagrim", "coins", 25),
        Triple("metarialus", "ecto_token", 5),
    ).map { (id, currency, cost) ->
        dynamicTest("Buy ale yeast from $id") {
            val player = talk(id)
            player.inventory.add(currency, cost + 1)
            player.inventory.add("empty_pot")
            player.dialogueOption("line4")
            player.skipDialogues()
            player.dialogueOption("line1")
            player.skipDialogues()
            assertEquals(1, player.inventory.count("ale_yeast"))
            assertEquals(1, player.inventory.count(currency))
            assertEquals(0, player.inventory.count("empty_pot"))
        }
    }

    @Test
    fun `Can't buy yeast without enough money`() {
        val player = talk("blandebir_keldagrim")
        player.inventory.add("coins", 24)
        player.inventory.add("empty_pot")
        player.dialogueOption("line4")
        player.skipDialogues()
        assertEquals(24, player.inventory.count("coins"))
        assertEquals(0, player.inventory.count("ale_yeast"))
    }

    @Test
    fun `Enter and leave the breweries`() {
        val player = createPlayer(Tile(2917, 10196))
        player.objectOption(GameObjects.find(Tile(2915, 10196), "dwarf_keldagrim_stairs_lower"), "Climb-up")
        tick(5)
        assertEquals(Tile(2914, 10196, 1), player.tile)
        player.objectOption(GameObjects.find(Tile(2915, 10196, 1), "dwarf_keldagrim_stairs_upper"), "Climb-down")
        tick(5)
        assertEquals(Tile(2917, 10196), player.tile)

        player.tele(3681, 3497)
        tick()
        player.objectOption(GameObjects.find(Tile(3681, 3498), "trapdoor_38_closed"), "Open")
        tick(3)
        player.objectOption(GameObjects.find(Tile(3681, 3498), "trapdoor_38_opened"), "Climb-down")
        tick(6)
        assertEquals(Tile(3682, 9961), player.tile)
        player.objectOption(GameObjects.find(Tile(3682, 9962), "port_phasmatys_brewery_ladder"), "Climb-up")
        tick(6)
        assertEquals(Tile(3681, 3497), player.tile)
    }

    private fun talk(id: String): Player {
        val spawn = if (id == "metarialus") Tile(3680, 9957) else Tile(2914, 10194, 1)
        val npc = NPCs.find(spawn.regionLevel, id)
        val player = createPlayer(spawn)
        player.equipment.set(EquipSlot.Amulet.index, "ghostspeak_amulet")
        player.npcOption(npc, "Talk-to")
        tickIf { player.dialogue == null }
        player.skipDialogues()
        return player
    }
}

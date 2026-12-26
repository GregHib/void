package content.area.misthalin.lumbridge

import WorldTest
import dialogueContinue
import dialogueOption
import itemOnNpc
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import kotlin.test.assertEquals

class BobTest : WorldTest() {

    private fun repair(item: Item, coins: Int): Player {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Smithing, 99)
        player.inventory.transaction { set(0, item) }
        player.inventory.add("coins", coins)
        val bob = createNPC("bob", emptyTile.addY(1))
        tick()

        player.talkWith(bob)
        player.itemOnNpc(bob, 0)
        tickIf { player.dialogue == null }
        player.dialogueContinue()
        player.dialogueOption("line1")
        tick()
        return player
    }

    @ParameterizedTest
    @CsvSource(
        "ahrims_hood,broken,1,60000",
        "dharoks_platebody,broken,1,90000",
        "veracs_plateskirt,broken,1,80000",
        "karils_crossbow,broken,1,100000",
        "karils_crossbow,25,22500,75000",
        "karils_crossbow,50,11250,62500",
        "karils_crossbow,100,22500,1",
        "torva_full_helm,broken,1,500000",
        "zaryte_bow,broken,1,2000000",
    )
    fun `Repairs cost the same at any Smithing level`(item: String, state: String, charges: Int, cost: Int) {
        val player = repair(Item("${item}_$state", charges), cost)

        assertEquals(1, player.inventory.count(item))
        assertEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Can't repair without enough coins`() {
        val player = repair(Item("ahrims_hood_broken"), 59999)

        assertEquals(1, player.inventory.count("ahrims_hood_broken"))
        assertEquals(59999, player.inventory.count("coins"))
    }
}

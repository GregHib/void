package content.skill.cooking

import FakeRandom
import WorldTest
import dialogueOption
import interfaceOption
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verifyOrder
import itemOnItem
import itemOnObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.variable.PlayerVariables
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.login.protocol.encode.openInterface
import world.gregs.voidps.network.login.protocol.encode.sendVarc
import world.gregs.voidps.type.setRandom
import kotlin.test.assertFalse

internal class CookingTest : WorldTest() {

    @Test
    fun `Cooking a raw item gives a cooked item and experience`() {
        val start = emptyTile
        val player = createPlayer(start)
        player.levels.set(Skill.Cooking, 100)
        player.inventory.add("raw_shrimps", 3)
        val fire = createObject("fire_orange", emptyTile.addY(1))

        player.itemOnObject(fire, 0)
        tick()
        player.interfaceOption("skill_creation_amount", "increment", "+1")
        player.dialogueOption(id = "dialogue_skill_creation", component = "choice1")
        tick(8)

        assertEquals(1, player.inventory.count("raw_shrimps"))
        assertEquals(2, player.inventory.count("shrimps"))
        assertTrue(player.experience.get(Skill.Cooking) > 0)
    }

    @Test
    fun `Cooking has a chance at burning`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until
        })
        val start = emptyTile
        val player = createPlayer(start)
        player.levels.set(Skill.Cooking, 1)
        player.inventory.add("raw_shrimps", 2)
        val fire = createObject("fire_orange", emptyTile.addY(1))

        player.itemOnObject(fire, 0)
        tick()
        player.dialogueOption(id = "dialogue_skill_creation", component = "choice1")
        tick(4)

        assertEquals(1, player.inventory.count("raw_shrimps"))
        assertEquals(0, player.inventory.count("shrimps"))
        assertEquals(1, player.inventory.count("burnt_shrimp"))
        assertEquals(0.0, player.experience.get(Skill.Cooking))
    }

    @Test
    fun `Cook a karambwanji at level one`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        val player = createPlayer(emptyTile)
        player.inventory.add("raw_karambwanji")
        val fire = createObject("fire_orange", emptyTile.addY(1))

        player.itemOnObject(fire, 0)
        tick(8)

        assertEquals(1, player.inventory.count("karambwanji"))
        assertEquals(10.0, player.experience.get(Skill.Cooking))
    }

    @Test
    fun `Burn a karambwanji`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until
        })
        val player = createPlayer(emptyTile)
        player.inventory.add("raw_karambwanji")
        val fire = createObject("fire_orange", emptyTile.addY(1))

        player.itemOnObject(fire, 0)
        tick(8)

        assertEquals(1, player.inventory.count("ashes"))
        assertEquals(0, player.inventory.count("raw_karambwanji"))
        assertEquals(0.0, player.experience.get(Skill.Cooking))
    }

    @Test
    fun `Mix flour and water to make bread dough`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("pot_of_flour")
        player.inventory.add("bowl_of_water")

        player.itemOnItem(0, 1)
        tick()
        player.dialogueOption(id = "dialogue_skill_creation", component = "choice1")
        tick(2)

        assertFalse(player.inventory.contains("pot_of_flour"))
        assertFalse(player.inventory.contains("bowl_of_water"))
        assertTrue(player.inventory.contains("bread_dough"))
    }

    @Test
    fun `Item choices are sent before the make amount dialogue opens`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("pot_of_flour")
        player.inventory.add("bucket_of_water")
        val client: Client = mockk(relaxed = true)
        player.client = client
        (player.variables as PlayerVariables).client = client

        mockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.VarcEncoderKt")
        try {
            player.itemOnItem(0, 1)
            tick()

            val item = VariableDefinitions.get("skill_creation_item_0")!!.id
            val dialogue = InterfaceDefinitions.get("dialogue_skill_creation").id
            verifyOrder {
                client.sendVarc(item, ItemDefinitions.get("bread_dough").id)
                client.openInterface(any(), any(), dialogue)
            }
        } finally {
            unmockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
            unmockkStatic("world.gregs.voidps.network.login.protocol.encode.VarcEncoderKt")
        }
    }
}

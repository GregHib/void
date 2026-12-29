package content.area.kandarin.catherby

import FakeRandom
import WorldTest
import containsMessage
import dialogueOption
import itemOnItem
import itemOnObject
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PetFishTest : WorldTest() {

    private val fish = listOf("fishbowl_blue", "fishbowl_green", "fishbowl_red")

    @TestFactory
    fun `Which fish is caught depends on level and luck`() = listOf(
        Triple(10, listOf(0), "fishbowl_green"),
        Triple(10, listOf(255), "fishbowl_blue"),
        Triple(69, listOf(0), "fishbowl_green"),
        Triple(70, listOf(51), "fishbowl_red"),
        Triple(70, listOf(52, 128), "fishbowl_green"),
        Triple(70, listOf(52, 129), "fishbowl_blue"),
    ).map { (level, rolls, expected) ->
        dynamicTest("level $level rolling $rolls") {
            val player = createPlayer(Tile(2831, 3444))
            player.levels.set(Skill.Fishing, level)
            player.inventory.add("tiny_net", "fishbowl_seaweed")
            val experience = player.experience.get(Skill.Fishing)
            val remaining = ArrayDeque(rolls)
            setRandom(object : FakeRandom() {
                override fun nextInt(until: Int) = if (until == 256) remaining.removeFirstOrNull() ?: 0 else 0
            })

            player.objectOption(GameObjects.find(Tile(2831, 3443), "aquarium_catherby"), "Fish-in")
            tick(6)

            assertEquals(1, player.inventory.count(expected))
            assertFalse(player.inventory.contains("fishbowl_seaweed"))
            assertTrue(player.inventory.contains("tiny_net"))
            assertEquals(experience + 1.0, player.experience.get(Skill.Fishing))
        }
    }

    @TestFactory
    fun `A net and a bowl with seaweed are needed`() = listOf(
        listOf("fishbowl_seaweed") to "but how to catch them?",
        listOf("tiny_net", "fishbowl_water") to "something to put your catch in",
    ).map { (items, message) ->
        dynamicTest(items.toString()) {
            val player = createPlayer(emptyTile)
            player.levels.set(Skill.Fishing, 99)
            items.forEach { player.inventory.add(it) }
            val aquarium = createObject("aquarium_catherby", emptyTile.addY(1))

            player.objectOption(aquarium, "Fish-in")
            tick(6)

            assertTrue(player.containsMessage(message))
            assertTrue(items.all { player.inventory.contains(it) })
        }
    }

    @Test
    fun `Use the net on the aquarium`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Fishing, 10)
        player.inventory.add("tiny_net", "fishbowl_seaweed")
        val aquarium = createObject("aquarium_catherby", emptyTile.addY(1))

        player.itemOnObject(aquarium, 0)
        tick(6)

        assertTrue(fish.any { player.inventory.contains(it) })
    }

    @TestFactory
    fun `Make fish food in either order`() = listOf(
        listOf("ground_guam", "ground_seaweed"),
        listOf("ground_seaweed", "ground_guam"),
    ).map { (first, second) ->
        dynamicTest("$first first") {
            val player = createPlayer(emptyTile)
            player.inventory.add("empty_box_fish", first, second)

            player.itemOnItem(first, "empty_box_fish")
            tick(3)
            player.itemOnItem(second, "${first.removePrefix("ground_")}_in_a_box")
            tick(3)

            assertTrue(player.inventory.contains("fish_food"))
            assertEquals(27, player.inventory.spaces)
        }
    }

    @Test
    fun `Grind a guam leaf`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("pestle_and_mortar", "clean_guam")

        player.itemOnItem("pestle_and_mortar", "clean_guam")
        tick()
        // The pestle also makes guam tar
        val choice = if (player["skill_creation_item_0", -1] == ItemDefinitions.get("ground_guam").id) "choice1" else "choice2"
        player.dialogueOption(id = "dialogue_skill_creation", component = choice)
        tick(3)

        assertEquals(1, player.inventory.count("ground_guam"))
        assertFalse(player.inventory.contains("clean_guam"))
        assertTrue(player.inventory.contains("pestle_and_mortar"))
    }

    @Test
    fun `Feeding a fish empties the box`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("fishbowl_blue", "fish_food")

        player.itemOption("Feed", "fishbowl_blue")
        tick()

        assertTrue(player.inventory.contains("empty_box_fish"))
        assertFalse(player.inventory.contains("fish_food"))

        player.itemOption("Feed", "fishbowl_blue")
        tick()

        assertTrue(player.containsMessage("You don't have any fish food."))
    }

    @Test
    fun `Fish can't be fed poison or anything else`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("fishbowl_red", "poisoned_fish_food", "bronze_dagger")

        player.itemOnItem("poisoned_fish_food", "fishbowl_red")
        tick()
        player.itemOnItem("bronze_dagger", "fishbowl_red")
        tick()

        assertTrue(player.containsMessage("You can't poison your own pet!"))
        assertTrue(player.containsMessage("Your fish looks at you strangely."))
        assertEquals(25, player.inventory.spaces)
    }

    @TestFactory
    fun `Dropping a fish breaks the bowl`() = listOf(1 to false, 2 to true).map { (option, kept) ->
        dynamicTest("option $option") {
            val player = createPlayer(emptyTile)
            player.inventory.add("fishbowl_green")

            player.itemOption("Drop", "fishbowl_green")
            tick()
            player.skipDialogues()
            player.dialogueOption(option)
            player.skipDialogues()

            assertEquals(kept, player.inventory.contains("fishbowl_green"))
            assertTrue(FloorItems.at(emptyTile).isEmpty())
        }
    }

    @Test
    fun `Talk to and play with a fish`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("fishbowl_green")

        for (option in listOf("Talk-At", "Play-With")) {
            player.itemOption(option, "fishbowl_green")
            tick()
            player.skipDialogues()
            assertNull(player.dialogue)
        }
    }

    @Test
    fun `Fishbowls can't be filled from wells`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("fishbowl")

        player.itemOnObject(createObject("well", emptyTile.addY(1)), 0)
        tick(4)
        assertTrue(player.inventory.contains("fishbowl"))

        player.itemOnObject(createObject("sink", emptyTile.addY(1)), 0)
        tick(4)
        assertTrue(player.inventory.contains("fishbowl_water"))
    }

    @TestFactory
    fun `Buy a net from Harry`() = listOf(
        Triple(15, 0, true),
        Triple(10, 26, true),
        Triple(15, 26, false),
        Triple(9, 0, false),
    ).map { (coins, junk, sold) ->
        dynamicTest("$coins coins and $junk other items") {
            val player = createPlayer(emptyTile)
            player.inventory.add("fishbowl_seaweed")
            player.inventory.add("coins", coins)
            if (junk > 0) {
                player.inventory.add("bronze_dagger", junk)
            }

            player.talk()
            player.dialogueOption(2)
            player.skipDialogues()
            player.dialogueOption(1)
            player.skipDialogues()

            assertEquals(sold, player.inventory.contains("tiny_net"))
            assertEquals(if (sold) coins - 10 else coins, player.inventory.count("coins"))
        }
    }

    @Test
    fun `Harry gives an empty box to fish owners`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("fishbowl_red")

        player.talk()
        player.dialogueOption(2)
        player.skipDialogues()

        assertEquals(1, player.inventory.count("empty_box_fish"))
    }

    private fun Player.talk() {
        val harry = createNPC("harry", emptyTile.addY(1))
        npcOption(harry, "Talk-to")
        tick(2)
        skipDialogues()
    }
}

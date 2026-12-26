package content.achievement

import FakeRandom
import WorldTest
import continueDialogue
import dialogueOption
import itemOnItem
import itemOnObject
import npcOption
import objectOption
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.ClearItem.clear
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LumbridgeTasksTest : WorldTest() {

    private fun Player.level(skill: Skill, level: Int) {
        experience.set(skill, Level.experience(skill, level))
        levels.set(skill, level)
    }

    @Test
    fun `Making and selling a clay ring`() {
        val player = createPlayer(Tile(3086, 3410))
        player.level(Skill.Crafting, 4)
        player.inventory.add("soft_clay")
        val wheel = GameObjects.find(Tile(3087, 3410), "potters_wheel")
        val oven = GameObjects.find(Tile(3084, 3407), "pottery_oven")

        player.itemOnObject(wheel, 0)
        tickIf { player.dialogue == null }
        player.continueDialogue("dialogue_skill_creation", "choice6")
        tick(4)
        assertEquals(1, player.inventory.count("clay_ring_unfired"))
        assertFalse(player["artisan_crafting_task", false])
        player.itemOnObject(oven, 0)
        tickIf { player.dialogue == null }
        player.continueDialogue("dialogue_skill_creation", "choice1")
        tick(5)

        assertTrue(player["artisan_crafting_task", false])

        val morgan = createNPC("morgan", emptyTile)
        player.tele(emptyTile.addX(1))
        player.npcOption(morgan, "Sell-rings")
        tick(2)

        assertEquals(0, player.inventory.count("clay_ring"))
        assertEquals(10, player.inventory.count("coins"))
        assertTrue(player["morgan_the_merrier_task", false])
    }

    @Test
    fun `Blessed rings can't be sold`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("ring_of_devotion")
        val morgan = createNPC("morgan", emptyTile.addX(1))

        player.npcOption(morgan, "Sell-rings")
        tick(2)

        assertEquals(1, player.inventory.count("ring_of_devotion"))
        assertFalse(player["morgan_the_merrier_task", false])
    }

    @Test
    fun `Chocolate cake only counts from scratch`() {
        val player = createPlayer(Tile(3208, 3214))
        player.level(Skill.Cooking, 50)
        player.inventory.add("cake", "chocolate_bar")

        player.itemOnItem(0, 1)
        tick(3)
        assertEquals(1, player.inventory.count("chocolate_cake"))
        assertFalse(player["have_your_cake_and_eat_it_task", false])

        player.inventory.transaction { clear() }
        player.inventory.add("cake_tin", "egg", "bucket_of_milk", "pot_of_flour")
        player.itemOnItem(0, 1)
        tick(3)
        assertTrue(player.containsVarbit("have_your_cake_and_eat_it_steps", "uncooked_cake"))
        Tasks.step(player, "have_your_cake_and_eat_it_task", "cake")
        player.inventory.transaction { clear() }
        player.inventory.add("cake", "chocolate_bar")
        player.itemOnItem(0, 1)
        tick(3)

        assertTrue(player["have_your_cake_and_eat_it_task", false])
        assertFalse(player.contains("have_your_cake_and_eat_it_steps"))
    }

    @Test
    fun `Dead trees only count in the swamp`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 1
            override fun nextInt(from: Int, until: Int) = from
        })
        val player = createPlayer(Tile(3214, 3186))
        player.inventory.add("bronze_hatchet")
        val tree = GameObjects.find(Tile(3214, 3184), "dead_tree_10")

        player.objectOption(tree, "Chop down")
        tick(12)

        assertTrue(player["it_was_dead_already_task", false])
    }

    @Test
    fun `Crafting enough water runes at once`() {
        val altar = "water_altar"
        for ((essence, expected) in listOf(24 to false, 25 to true)) {
            val player = createPlayer(emptyTile)
            player.level(Skill.Runecrafting, 57)
            player.inventory.add("pure_essence", essence)
            val target = createObject(altar, emptyTile.addY(1))

            player.objectOption(target, "Craft-rune")
            tick(3)

            assertEquals(essence * 4, player.inventory.count("water_rune"))
            assertTrue(player["slippery_when_wet_task", false])
            assertEquals(expected, player["not_waving_but_drowning_task", false])
        }
    }

    @Test
    fun `Taunt the lesser demon`() {
        val player = createPlayer(Tile(3110, 3158, 2))
        createNPC("lesser_demon", Tile(3110, 3163, 2))
        val railing = GameObjects.find(Tile(3110, 3159, 2), "railing_wizards_tower")

        player.objectOption(railing, "Taunt-through")
        tick(2)

        assertTrue(player["come_in_here_and_say_that_task", false])
    }

    @Test
    fun `Asking the duke for a shield counts even when one is owned`() {
        val player = createPlayer(emptyTile)
        player["rune_mysteries"] = "completed"
        player["dragon_slayer"] = "started"
        player.inventory.add("anti_dragon_shield")
        val duke = createNPC("duke_horacio", emptyTile.addX(1))

        player.npcOption(duke, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(3)
        player.skipDialogues()

        assertTrue(player["always_be_prepared_task", false])
        assertEquals(1, player.inventory.count("anti_dragon_shield"))
    }

    @Test
    fun `Strength amulet steps have to be finished before enchanting`() {
        val player = createPlayer(Tile(3225, 3255))

        Tasks.step(player, "building_up_strength_task", "amulet_of_strength")
        assertFalse(player["building_up_strength_task", false])
        for (step in listOf("ruby", "gold_bar", "ruby_amulet_unstrung", "wool", "ball_of_wool", "ruby_amulet")) {
            assertTrue(ItemDefinitions.contains(step))
            Tasks.step(player, "building_up_strength_task", step)
        }
        assertFalse(player["building_up_strength_task", false])
        Tasks.step(player, "building_up_strength_task", "amulet_of_strength")

        assertTrue(player["building_up_strength_task", false])
    }
}

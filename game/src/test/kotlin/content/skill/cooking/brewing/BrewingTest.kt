package content.skill.cooking.brewing

import FakeRandom
import WorldTest
import dialogueOption
import itemOnObject
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.epochMinutes
import world.gregs.voidps.engine.timer.setCurrentTime
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import java.util.concurrent.TimeUnit

internal class BrewingTest : WorldTest() {

    private val ales = listOf(
        "dwarven_stout",
        "asgarnian_ale",
        "greenmans_ale",
        "wizards_mind_bomb",
        "dragon_bitter",
        "moonlight_mead",
        "axemans_folly",
        "chefs_delight",
        "slayers_respite",
    )

    private val keldagrim = Tile(2917, 10192, 1)
    private val phasmatys = Tile(3679, 9959)

    @TestFactory
    fun `Brew into glasses`() = (ales + "cider").map { brew ->
        dynamicTest("Brew $brew into glasses") {
            random(roll = 127)
            val player = brewer(keldagrim)
            start(player, brew, 1)
            assertEquals("${brew}_brewing_1", player["brewing_vat_1", "empty"])
            assertTrue(player.inventory.contains("empty_pot"))

            turns(player, 1)
            assertEquals("${brew}_brewing_2", player["brewing_vat_1", "empty"])
            turns(player, 1)
            assertEquals("${brew}_normal", player["brewing_vat_1", "empty"])

            val xp = player.experience.get(Skill.Cooking)
            turnValve(player, 1)
            assertEquals("empty", player["brewing_vat_1", "empty"])
            assertEquals("${brew}_8", player["brewing_barrel_1", "empty"])
            val row = Rows.get("brewing.$brew")
            assertEquals(row.int("xp") / 10.0, player.experience.get(Skill.Cooking) - xp)

            player.inventory.clear()
            player.inventory.add("beer_glass", 8)
            level(player, 1)
            assertEquals(8, player.inventory.count(row.item("glass")))
            assertEquals("empty", player["brewing_barrel_1", "empty"])
        }
    }

    @TestFactory
    fun `Brew mature into kegs`() = (ales + "cider").map { brew ->
        dynamicTest("Brew mature $brew into kegs") {
            random(roll = 16)
            val player = brewer(phasmatys)
            start(player, brew, 2)
            turns(player, 2)
            assertEquals("${brew}_mature", player["brewing_vat_2", "empty"])
            turnValve(player, 2)
            assertEquals("${brew}_mature_8", player["brewing_barrel_2", "empty"])

            player.inventory.clear()
            player.inventory.add("calquat_keg", 3)
            level(player, 2)
            assertEquals(2, player.inventory.count("${Rows.get("brewing.$brew").string("mature_keg")}_4"))
            assertEquals(1, player.inventory.count("calquat_keg"))
            assertEquals("empty", player["brewing_barrel_2", "empty"])
        }
    }

    @Test
    fun `Keg takes the pints left in a barrel`() {
        val player = brewer(keldagrim)
        player["brewing_barrel_1"] = "dwarven_stout_mature_3"
        player.inventory.add("calquat_keg")
        level(player, 1)
        assertTrue(player.inventory.contains("dwarven_stout_m_keg_3"))
        assertEquals("empty", player["brewing_barrel_1", "empty"])
    }

    @Test
    fun `Barrel keeps the pints which weren't taken`() {
        val player = brewer(keldagrim)
        player["brewing_barrel_1"] = "cider_8"
        player.inventory.add("beer_glass", 3)
        level(player, 1)
        assertEquals(3, player.inventory.count("cider"))
        assertEquals("cider_5", player["brewing_barrel_1", "empty"])
    }

    @Test
    fun `The stuff makes brews more likely to mature`() {
        random(roll = 97)
        val player = brewer(keldagrim)
        start(player, "chefs_delight", 1, stuff = true)
        turns(player, 2)
        assertEquals("chefs_delight_mature", player["brewing_vat_1", "empty"])
        turnValve(player, 1)
        assertFalse(player["brewing_vat_1_stuff", false])

        player.clear("brewing_barrel_1")
        player.inventory.clear()
        start(player, "chefs_delight", 1)
        turns(player, 2)
        assertEquals("chefs_delight_normal", player["brewing_vat_1", "empty"])
    }

    @Test
    fun `The stuff can't be added to cider`() {
        val player = brewer(keldagrim)
        player["brewing_vat_1"] = "cider_hops"
        use(player, "the_stuff", 1)
        assertFalse(player["brewing_vat_1_stuff", false])
        assertTrue(player.inventory.contains("the_stuff"))
    }

    @Test
    fun `Bad ale can only be drained`() {
        random(roll = 15)
        val player = brewer(keldagrim)
        start(player, "dragon_bitter", 1)
        turns(player, 2)
        assertEquals("bad_ale", player["brewing_vat_1", "empty"])
        val xp = player.experience.get(Skill.Cooking)
        turnValve(player, 1)
        assertEquals("bad_ale", player["brewing_barrel_1", "empty"])
        assertEquals(xp, player.experience.get(Skill.Cooking))
        player.inventory.add("beer_glass")
        player.itemOnObject(barrel(1), player.inventory.indexOf("beer_glass"))
        tick(6)
        assertTrue(player.inventory.contains("beer_glass"))
        player.objectOption(barrel(1), "Drain")
        tick(6)
        assertEquals("empty", player["brewing_barrel_1", "empty"])
    }

    @Test
    fun `Bad cider`() {
        random(roll = 0)
        val player = brewer(keldagrim)
        start(player, "cider", 1)
        turns(player, 2)
        assertEquals("bad_cider", player["brewing_vat_1", "empty"])
    }

    @Test
    fun `Turns without luck don't ferment`() {
        random(roll = 127, ferment = 1)
        val player = brewer(keldagrim)
        start(player, "dwarven_stout", 1)
        turns(player, 5)
        assertEquals("dwarven_stout_brewing_1", player["brewing_vat_1", "empty"])
    }

    @Test
    fun `Brews don't ferment early`() {
        random(roll = 127)
        val player = brewer(keldagrim)
        start(player, "dwarven_stout", 1)
        val time = TimeUnit.MINUTES.toMillis(player["brewing_vat_1_turn", 0] - 1L)
        setCurrentTime { time }
        tick(101)
        assertEquals("dwarven_stout_brewing_1", player["brewing_vat_1", "empty"])
    }

    @Test
    fun `Ferment while logged out`() {
        random(roll = 127)
        setCurrentTime { TimeUnit.DAYS.toMillis(10) }
        val player = createPlayer(keldagrim) {
            it["brewing_vat_1"] = "axemans_folly_brewing_1"
            it["brewing_vat_1_turn"] = epochMinutes() - 720
            it["brewing_vat_2"] = "cider_brewing_1"
            it["brewing_vat_2_turn"] = epochMinutes() - 1
        }
        tick(2)
        assertEquals("axemans_folly_normal", player["brewing_vat_1", "empty"])
        assertEquals("cider_brewing_2", player["brewing_vat_2", "empty"])
    }

    @Test
    fun `Keep fermenting after death`() {
        random(roll = 127)
        val player = brewer(keldagrim)
        start(player, "dwarven_stout", 1)
        player.levels.set(Skill.Constitution, 0)
        tick(10)
        assertFalse(player.dead)
        turns(player, 2)
        assertEquals("dwarven_stout_normal", player["brewing_vat_1", "empty"])
        assertFalse(player.timers.contains("brewing"))
    }

    @Test
    fun `Ingredients are only accepted in order`() {
        val player = brewer(keldagrim)
        for (item in listOf("barley_malt", "the_stuff", "hammerstone_hops", "ale_yeast")) {
            use(player, item, 1, 4)
            assertEquals("empty", player["brewing_vat_1", "empty"])
            assertEquals(4, player.inventory.count(item))
            player.inventory.clear()
        }
        player["brewing_vat_1"] = "water"
        for (item in listOf("bucket_of_water", "apple_mush", "hammerstone_hops")) {
            use(player, item, 1, 4)
            assertEquals("water", player["brewing_vat_1", "empty"])
            assertEquals(4, player.inventory.count(item))
            player.inventory.clear()
        }
        player["brewing_vat_1"] = "dwarven_stout_brewing_1"
        for (item in listOf("the_stuff", "hammerstone_hops", "ale_yeast")) {
            use(player, item, 1, 4)
            assertEquals("dwarven_stout_brewing_1", player["brewing_vat_1", "empty"])
            assertEquals(4, player.inventory.count(item))
            player.inventory.clear()
        }
    }

    @Test
    fun `Need enough of each ingredient`() {
        val player = brewer(keldagrim)
        use(player, "bucket_of_water", 1, 1)
        assertEquals("empty", player["brewing_vat_1", "empty"])
        player["brewing_vat_1"] = "water"
        use(player, "barley_malt", 1, 1)
        assertEquals("water", player["brewing_vat_1", "empty"])
        player["brewing_vat_1"] = "barley"
        use(player, "hammerstone_hops", 1, 3)
        assertEquals("barley", player["brewing_vat_1", "empty"])
        assertEquals(3, player.inventory.count("hammerstone_hops"))
    }

    @Test
    fun `Need the level to add an ingredient`() {
        val player = brewer(keldagrim)
        player.levels.set(Skill.Cooking, 58)
        player["brewing_vat_1"] = "barley"
        use(player, "wildblood_hops", 1, 4)
        assertEquals("barley", player["brewing_vat_1", "empty"])
        assertEquals(4, player.inventory.count("wildblood_hops"))
    }

    @Test
    fun `Draining an unfinished brew asks first`() {
        val player = brewer(keldagrim)
        player["brewing_vat_1"] = "dwarven_stout_brewing_2"
        turnValve(player, 1)
        assertNotNull(player.dialogue)
        player.dialogueOption("line2")
        tick(2)
        assertEquals("dwarven_stout_brewing_2", player["brewing_vat_1", "empty"])

        turnValve(player, 1)
        player.dialogueOption("line1")
        tick(2)
        assertEquals("empty", player["brewing_vat_1", "empty"])
        assertEquals("unfinished_ale", player["brewing_barrel_1", "empty"])
        assertEquals(0.0, player.experience.get(Skill.Cooking) - Level.experience(99))
    }

    @Test
    fun `Can't drain into a used barrel`() {
        val player = brewer(keldagrim)
        player["brewing_vat_1"] = "cider_normal"
        player["brewing_barrel_1"] = "dwarven_stout_1"
        turnValve(player, 1)
        assertEquals("cider_normal", player["brewing_vat_1", "empty"])
        assertEquals("dwarven_stout_1", player["brewing_barrel_1", "empty"])
    }

    private fun brewer(tile: Tile): Player {
        val player = createPlayer(tile)
        player.experience.set(Skill.Cooking, Level.experience(99))
        player.levels.set(Skill.Cooking, 99)
        return player
    }

    private fun random(roll: Int, ferment: Int = 0) = setRandom(object : FakeRandom() {
        override fun nextInt(until: Int) = when (until) {
            200 -> 1
            5 -> ferment
            128 -> roll
            else -> 0
        }
    })

    private fun start(player: Player, brew: String, vat: Int, stuff: Boolean = false) {
        val row = Rows.get("brewing.$brew")
        if (brew != "cider") {
            use(player, "bucket_of_water", vat, 2)
            assertEquals(2, player.inventory.count("bucket"))
            use(player, "barley_malt", vat, 2)
            if (stuff) {
                use(player, "the_stuff", vat)
            }
        }
        use(player, row.item("ingredient"), vat, row.int("amount"))
        assertEquals("${brew}_hops", player["brewing_vat_$vat", "empty"])
        use(player, "ale_yeast", vat)
    }

    private fun use(player: Player, item: String, vat: Int, amount: Int = 1) {
        player.inventory.add(item, amount)
        player.itemOnObject(vat(vat), player.inventory.indexOf(item))
        tick(8)
    }

    private fun turns(player: Player, amount: Int) {
        repeat(amount) {
            val time = TimeUnit.MINUTES.toMillis(maxOf(player["brewing_vat_1_turn", 0], player["brewing_vat_2_turn", 0]).toLong())
            setCurrentTime { time }
            tick(101)
        }
    }

    private fun turnValve(player: Player, number: Int) {
        player.objectOption(GameObjects.find(if (number == 1) Tile(2918, 10193, 1) else Tile(3680, 9960), "brewing_valve_$number"), "Turn")
        tick(8)
    }

    private fun level(player: Player, number: Int) {
        player.objectOption(barrel(number), "Level")
        tick(60)
    }

    private fun vat(number: Int) = GameObjects.find(if (number == 1) Tile(2917, 10194, 1) else Tile(3679, 9961), "brewing_vat_$number")

    private fun barrel(number: Int) = GameObjects.find(if (number == 1) Tile(2917, 10193, 1) else Tile(3679, 9960), "brewing_barrel_$number")
}

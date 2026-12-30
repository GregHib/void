package content.skill.construction

import FakeRandom
import WorldTest
import containsMessage
import dialogueOption
import itemOnItem
import itemOnObject
import itemOption
import objectOption
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class HouseKitchenTest : WorldTest() {

    @Test
    fun `Make a pot of tea`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Cooking, 20)
        val larder = createObject("wooden_larder", emptyTile.addY(1))
        val sink = createObject("pump_and_drain", emptyTile.addX(-1))
        val oven = createObject("small_oven", emptyTile.addX(1))
        player.inventory.add("kettle")
        player.inventory.add("teapot_white")

        player.itemOnObject(sink, 0)
        tick(3)
        assertEquals(1, player.inventory.count("full_kettle"))
        player.itemOnObject(oven, 0)
        tick(3)
        assertEquals(0, player.inventory.count("full_kettle"))
        player.objectOption(GameObjects.find(oven.tile, "small_oven_kettle"), "Take-kettle")
        tick(2)
        assertTrue(player.containsMessage("The kettle has not boiled yet."))
        tick(15)
        player.objectOption(GameObjects.find(oven.tile, "small_oven_kettle"), "Take-kettle")
        tick(2)
        assertEquals(1, player.inventory.count("hot_kettle"))
        assertNotNull(GameObjects.findOrNull(oven.tile, "small_oven"))
        player.objectOption(larder, "Search")
        tick(2)
        player.dialogueOption("line1")
        assertEquals(1, player.inventory.count("tea_leaves"))
        player.itemOnItem("tea_leaves", "teapot_white")
        tick(3)
        player.itemOnItem("hot_kettle", "teapot_with_leaves_white")
        tick(3)

        assertEquals(1, player.inventory.count("kettle"))
        assertEquals(1, player.inventory.count("pot_of_tea_white_4"))
        assertEquals(52.0, player.experience.get(Skill.Cooking))
    }

    @Test
    fun `Guests can't take a kettle before it has boiled`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(from: Int, until: Int) = until - 1
        })
        val owner = createPlayer(emptyTile, "owner")
        owner["house_owner"] = owner.accountName
        val oven = createObject("small_oven", emptyTile.addX(1))
        val second = createObject("small_oven", emptyTile.addX(-1))
        val guest = createPlayer(oven.tile.addY(-1), "guest")
        guest["house_owner"] = owner.accountName
        owner.inventory.add("full_kettle", 2)

        owner.itemOnObject(oven, 0)
        tick(3)
        guest.objectOption(GameObjects.find(oven.tile, "small_oven_kettle"), "Take-kettle")
        tick(3)
        assertTrue(guest.containsMessage("The kettle has not boiled yet."))
        assertEquals(0, guest.inventory.count("hot_kettle"))

        tick(8)
        owner.itemOnObject(second, 1)
        tick(6)
        guest.objectOption(GameObjects.find(oven.tile, "small_oven_kettle"), "Take-kettle")
        owner.objectOption(GameObjects.find(second.tile, "small_oven_kettle"), "Take-kettle")
        tick(3)

        assertEquals(1, guest.inventory.count("hot_kettle"))
        assertEquals(0, owner.inventory.count("hot_kettle"))
    }

    @Test
    fun `Can't make tea without the cooking level`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Cooking, 19)
        player.inventory.add("hot_kettle")
        player.inventory.add("teapot_with_leaves_clay")

        player.itemOnItem("hot_kettle", "teapot_with_leaves_clay")
        tick(3)

        assertEquals(1, player.inventory.count("hot_kettle"))
    }

    @Test
    fun `Can't boil a kettle on a firepit without a hook`() {
        val player = createPlayer(emptyTile)
        val firepit = createObject("firepit", emptyTile.addX(1))
        player.inventory.add("full_kettle")

        player.itemOnObject(firepit, 0)
        tick(7)

        assertEquals(1, player.inventory.count("full_kettle"))
    }

    @Test
    fun `Pour four cups from a pot of tea`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("pot_of_tea_clay_4")
        player.inventory.add("empty_cup_player_owned_house", 4)

        for (servings in 4 downTo 1) {
            player.itemOnItem("pot_of_tea_clay_$servings", "empty_cup_player_owned_house")
            tick()
        }

        assertEquals(4, player.inventory.count("cup_of_tea_clay"))
        assertEquals(1, player.inventory.count("teapot_clay"))
    }

    @ParameterizedTest
    @CsvSource(
        "cup_of_tea_clay,empty_cup_player_owned_house,1",
        "cup_of_tea_white,porcelain_cup_white,2",
        "cup_of_tea_gold,porcelain_cup_gold,3",
        "cup_of_tea_gold_milky,porcelain_cup_gold,3",
    )
    fun `Better cups boost construction more`(tea: String, cup: String, boost: Int) {
        val player = createPlayer(emptyTile)
        player.inventory.add(tea)

        player.itemOption("Drink", tea)

        assertEquals(1 + boost, player.levels.get(Skill.Construction))
        assertEquals(1, player.inventory.count(cup))
    }

    @Test
    fun `Add milk to a cup of tea`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("cup_of_tea_white")
        player.inventory.add("bucket_of_milk")

        player.itemOnItem("bucket_of_milk", "cup_of_tea_white")
        tick(3)

        assertEquals(1, player.inventory.count("cup_of_tea_white_milky"))
        assertEquals(1, player.inventory.count("bucket"))
    }
}

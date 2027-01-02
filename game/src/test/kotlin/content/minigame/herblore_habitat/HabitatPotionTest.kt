package content.minigame.herblore_habitat

import FakeRandom
import WorldTest
import containsMessage
import content.skill.constitution.drink.startJuju
import itemOnItem
import itemOnObject
import itemOption
import objectOption
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import set
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HabitatPotionTest : WorldTest() {

    private val flower = "farming_vine_flower_patch_herblore_habitat"

    @Test
    fun `Juju hunter potion lasts ten minutes on the flowers`() {
        val player = createPlayer(Tile(2959, 2912))
        player.inventory.add("juju_hunter_potion_3")
        player[flower] = "red_blossom_1"
        player["farming_vine_bush_patch_herblore_habitat"] = "lergberry_1"
        player["habitat_feature"] = "dark_pit"

        player.itemOnObject(GameObjects.find(Tile(2957, 2911), flower), 0)
        tick(4)

        assertEquals(1, player.inventory.count("juju_hunter_potion_2"))
        assertTrue(player.containsVarbit("jadinkos_attracted", "draconic"))
        tick(940)
        assertFalse(player.containsMessage("wear off"))
        tick(30)
        assertTrue(player.containsMessage("Your juju hunter potion is about to wear off."))
        assertTrue(player.containsVarbit("jadinkos_attracted", "draconic"))
        tick(40)
        assertTrue(player.containsMessage("Your juju hunter potion wears off."))
        assertFalse(player.containsVarbit("jadinkos_attracted", "draconic"))
    }

    @Test
    fun `Last dose of juju hunter potion leaves the vial`() {
        val player = createPlayer(Tile(2959, 2912))
        player.inventory.add("juju_hunter_potion_1")
        player[flower] = "red_blossom_4"
        player.itemOnObject(GameObjects.find(Tile(2957, 2911), flower), 0)
        tick(4)
        assertEquals(1, player.inventory.count("juju_vial"))
    }

    @Test
    fun `Scentless potion smokes new traps`() {
        val player = createPlayer(Tile(2961, 2922))
        player.levels.set(Skill.Hunter, 99)
        player.inventory.add("marasamaw_plant")
        player.startJuju("scentless")

        player.itemOption("Lay", "marasamaw_plant")
        tick(6)

        assertTrue(NPCs.first { it.id == "marasamaw_trap_npc" }["smoked", false])
    }

    @Test
    fun `Scentless potion smokes magic boxes`() {
        val player = createPlayer()
        player.levels.set(Skill.Hunter, 99)
        player.inventory.add("magic_box")
        player.startJuju("scentless")

        player.itemOption("Activate", "magic_box")
        tick(6)

        assertTrue(NPCs.first { it.id == "hunting_imptrap_npc" }["smoked", false])
    }

    @Test
    fun `Traps aren't smoked otherwise`() {
        val player = createPlayer()
        player.levels.set(Skill.Hunter, 99)
        player.inventory.add("box_trap")
        player.itemOption("Lay", "box_trap")
        tick(6)
        assertFalse(NPCs.first { it.id == "hunting_box_trap_npc" }["smoked", false])
    }

    @TestFactory
    fun `God potions give more experience in the habitat`() = listOf(
        "saradomins_blessing" to Skill.Farming,
        "zamoraks_favour" to Skill.Hunter,
    ).map { (potion, skill) ->
        dynamicTest("$potion boosts $skill") {
            val player = createPlayer(Tile(2959, 2912))
            player.exp(skill, 100.0)
            assertEquals(100.0, player.experience.get(skill))
            player.startJuju(potion)
            player.exp(skill, 100.0)
            assertEquals(210.0, player.experience.get(skill))
            player.exp(Skill.Woodcutting, 100.0)
            assertEquals(100.0, player.experience.get(Skill.Woodcutting))

            player.tile = Tile(3221, 3218)
            player.exp(skill, 100.0)
            assertEquals(310.0, player.experience.get(skill))
        }
    }

    @Test
    fun `Witchdoctor clothes boost experience after Papa Mambo's gift`() {
        val player = createPlayer(Tile(2959, 2912))
        player.equipment.set(EquipSlot.Hat.index, "witchdoctor_mask")
        player.equipment.set(EquipSlot.Chest.index, "witchdoctor_robes")
        player.equipment.set(EquipSlot.Legs.index, "witchdoctor_legs")
        player.exp(Skill.Hunter, 100.0)
        assertEquals(100.0, player.experience.get(Skill.Hunter))

        player.start("witchdoctor_boost", 3000)
        player.exp(Skill.Hunter, 100.0)
        assertEquals(205.0, player.experience.get(Skill.Hunter))
    }

    @Test
    fun `Guthix's gift boosts brewing juju potions`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Herblore, 99)
        player.inventory.add("samaden_potion_unf")
        player.inventory.add("zamorak_vine")
        player.startJuju("guthixs_gift")

        player.itemOnItem("samaden_potion_unf", "zamorak_vine")
        tick(5)

        assertEquals(1, player.inventory.count("zamoraks_favour_3"))
        assertEquals(187.0, player.experience.get(Skill.Herblore))
    }

    @Test
    fun `Make and eat juju gumbo`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("juju_cooking_potion_1")
        player.inventory.add("baked_potato")
        player.inventory.add("tuna_and_corn")
        player.itemOnItem("juju_cooking_potion_1", "baked_potato")
        tick(4)
        assertEquals(1, player.inventory.count("juju_vial"))
        player.itemOnItem("strange_potato", "tuna_and_corn")
        tick(4)
        assertEquals(1, player.inventory.count("juju_gumbo"))
        assertEquals(50.0, player.experience.get(Skill.Cooking))

        player.experience.set(Skill.Constitution, 14_000_000.0)
        player.levels.set(Skill.Constitution, 100)
        player.itemOption("Eat", "juju_gumbo")
        tick(1)
        val healed = player.levels.get(Skill.Constitution)
        assertTrue(healed in 320..330)
        tick(18)
        assertTrue(player.levels.get(Skill.Constitution) in 420..425)
        tick(20)
        assertTrue(player.levels.get(Skill.Constitution) <= 430)
    }

    @Test
    fun `Juju cooking potion isn't for drinking`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("juju_cooking_potion_4")
        player.itemOption("Drink", "juju_cooking_potion_4")
        assertEquals(1, player.inventory.count("juju_cooking_potion_4"))
        assertTrue(player.containsMessage("It's more of a marinade."))
    }

    @Test
    fun `Juju farming potion works on vine herbs`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        val herb = "farming_vine_herb_patch_herblore_habitat"
        val player = createPlayer(Tile(2958, 2906))
        player.inventory.add("spade")
        player.levels.set(Skill.Farming, 1)
        player.startJuju("juju_farming")
        player[herb] = "erzille_life3"

        player.objectOption(GameObjects.find(Tile(2956, 2906), herb), "Pick")
        tickIf { player[herb, "empty"] == "erzille_life3" && player.inventory.count("grimy_erzille") < 2 }

        assertTrue(player.inventory.count("grimy_erzille") >= 2)
    }

    @Test
    fun `Cooking a baron shark`() {
        assertEquals("baron_shark", Tables.item("cooking.raw_baron_shark.cooked"))
    }
}

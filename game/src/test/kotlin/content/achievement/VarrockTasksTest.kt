package content.achievement

import WorldTest
import content.entity.player.bank.bank
import dialogueOption
import interfaceOption
import itemOnItem
import itemOnNpc
import itemOnObject
import npcOption
import objectOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.SettingsReload
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import java.util.Properties
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VarrockTasksTest : WorldTest() {

    @AfterEach
    fun resetSkipping() {
        skipMissing(false)
    }

    private fun skipMissing(skip: Boolean) {
        val properties = Properties()
        properties.putAll(settings)
        properties["quests.requirements.skipMissing"] = skip.toString()
        Settings.load(properties)
        SettingsReload.now()
    }

    private fun Player.level(skill: Skill, level: Int) {
        experience.set(skill, Level.experience(skill, level))
        levels.set(skill, level)
    }

    @Test
    fun `Jump the fence south of Varrock`() {
        val player = createPlayer(Tile(3230, 3333))
        val fence = GameObjects.find(Tile(3230, 3331), "lumbridge_sc_fencejump")

        player.objectOption(fence, "Jump-over")
        tick(5)
        assertFalse(player["jumping_off_point_task", false])

        player.level(Skill.Agility, 13)
        player.objectOption(fence, "Jump-over")
        tick(8)

        assertTrue(player["jumping_off_point_task", false])
        assertTrue(player.tile.y < 3332, "Expected to cross, was at ${player.tile}")
        player.objectOption(fence, "Jump-over")
        tick(8)
        assertTrue(player.tile.y >= 3331, "Expected to cross back, was at ${player.tile}")
    }

    @Test
    fun `Tunnel of Chaos shortcut`() {
        skipMissing(true)
        val player = createPlayer(Tile(3282, 3468))
        player.level(Skill.Mining, 42)
        player.inventory.add("bronze_pickaxe")
        val statue = GameObjects.find(Tile(3283, 3468), "varrock_statue_saradomin")

        player.objectOption(statue, "Excavate")
        tick(10)
        assertTrue(player["tunnel_of_chaos_open", false])
        player.objectOption(statue, "Enter")
        tick(6)
        assertEquals(Tile(3179, 5191), player.tile)

        player.tele(3152, 5232)
        tick()
        val portal = GameObjects.find(Tile(3152, 5233), "tunnel_of_chaos_portal")
        player.objectOption(portal, "Enter")
        tick(3)
        assertFalse(player["what_lies_below_task", false])
        player.inventory.add("chaos_talisman")
        player.objectOption(portal, "Enter")
        tick(4)

        assertTrue(player["what_lies_below_task", false])
        assertEquals(Tile(2270, 4836, 1), player.tile)
    }

    @Test
    fun `Tolna's rift needs a rope`() {
        val player = createPlayer(Tile(3309, 3452))
        val rift = GameObjects.find(Tile(3310, 3452), "tolna_rift")

        player.objectOption(rift, "Enter")
        tick(2)
        assertEquals(Tile(3309, 3452), player.tile)
        player.inventory.add("rope")
        player.itemOnObject(rift, 0)
        tick(2)
        assertEquals(0, player.inventory.count("rope"))
        player.objectOption(rift, "Enter")
        tick(4)

        assertEquals(Tile(3297, 9824), player.tile)
        assertTrue(player["you_wouldnt_like_me_when_im_angry_task", false])
        player.objectOption(GameObjects.find(Tile(3297, 9823), "tolna_rope"), "Climb-up")
        tick(4)
        assertEquals(Tile(3309, 3452), player.tile)
    }

    @Test
    fun `White tree gives four fruit`() {
        val player = createPlayer(Tile(3228, 3475))
        val tree = GameObjects.find(Tile(3229, 3474), "white_tree_patch")

        repeat(4) {
            player.objectOption(tree, "Pick-fruit")
            tick(3)
        }

        assertEquals(4, player.inventory.count("white_tree_fruit"))
        assertEquals(8, player["white_tree_fruit_stage", 12])
        assertTrue(player["master_scrumper_task", false])
    }

    @Test
    fun `Elsie swaps a story for a cup of tea`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("cup_of_tea")
        val elsie = createNPC("elsie", emptyTile.addX(1))

        player.npcOption(elsie, "Talk-to")
        tick(2)
        player.dialogueOption(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(0, player.inventory.count("cup_of_tea"))
        assertTrue(player["jackanory_task", false])
    }

    @Test
    fun `Apothecary makes as many strength potions as can be paid for`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("limpwurt_root", 3)
        player.inventory.add("red_spiders_eggs", 3)
        player.inventory.add("coins", 12)
        val apothecary = createNPC("apothecary", emptyTile.addX(1))

        player.npcOption(apothecary, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(2, player.inventory.count("strength_potion_4"))
        assertEquals(2, player.inventory.count("coins"))
        assertTrue(player["double_strength_weaksauce_task", false])
    }

    @Test
    fun `Swap kebbit furs for a cape`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("dashing_kebbit_fur", 2)
        player.inventory.add("coins", 800)
        val owner = createNPC("fancy_dress_shop_owner", emptyTile.addX(1))

        player.itemOnNpc(owner, 0)
        tick(2)
        player.skipDialogues()

        assertEquals(1, player.inventory.count("spottier_cape"))
        assertEquals(0, player.inventory.count("coins"))
        assertTrue(player["lighten_up_task", false])
    }

    @Test
    fun `Romily wants a wild pie`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("wild_pie")
        val romily = createNPC("romily_weaklax", emptyTile.addX(1))

        player.itemOnNpc(romily, 0)
        tick(2)

        assertEquals(0, player.inventory.count("wild_pie"))
        assertTrue(player["who_ate_all_the_pie_task", false])
    }

    @Test
    fun `Lost gauntlets are returned once`() {
        skipMissing(true)
        val player = createPlayer(emptyTile)
        player["family_gauntlets_enchantment"] = "cooking_gauntlets"
        val dimintheis = createNPC("dimintheis_normal", emptyTile.addX(1))

        repeat(2) {
            player.npcOption(dimintheis, "Talk-to")
            tick(2)
            player.skipDialogues()
        }

        assertEquals(1, player.inventory.count("cooking_gauntlets"))
        assertTrue(player["hand_me_downs_task", false])
    }

    @Test
    fun `Charm Gertrude into choosing a kitten`() {
        val player = createPlayer(emptyTile)
        player["gertrudes_cat"] = "completed"
        player.equipment.set(EquipSlot.Ring.index, "ring_of_charos_a")
        player.inventory.add("coins", 100)
        val gertrude = createNPC("gertrude", emptyTile.addX(1))

        player.npcOption(gertrude, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        player.dialogueOption(3)
        player.skipDialogues()

        assertEquals(1, player.inventory.count("pet_kitten_3"))
        assertEquals(0, player.inventory.count("coins"))
        assertTrue(player["a_lick_of_paint_task", false])
    }

    @Test
    fun `Gertrude only gives one kitten at a time whatever its colour`() {
        for (setup in listOf("inventory", "bank", "following")) {
            val player = createPlayer(emptyTile)
            player["gertrudes_cat"] = "completed"
            player.equipment.set(EquipSlot.Ring.index, "ring_of_charos_a")
            player.inventory.add("coins", 100)
            when (setup) {
                "inventory" -> player.inventory.add("pet_kitten_2")
                "bank" -> player.bank.add("pet_kitten_2")
                else -> player["pet_active_item"] = "pet_kitten_2"
            }
            val gertrude = createNPC("gertrude", emptyTile.addX(1))

            player.npcOption(gertrude, "Talk-to")
            tick(2)
            player.skipDialogues()
            player.dialogueOption(1)
            player.skipDialogues()

            assertEquals(100, player.inventory.count("coins"), setup)
            assertEquals(null, player.dialogue, setup)
        }
    }

    @Test
    fun `Sil'as' spell backfires on powerful mages`() {
        for ((level, expected) in listOf(79 to false, 80 to true)) {
            val player = createPlayer(emptyTile)
            player.level(Skill.Magic, level)
            val silas = createNPC("silas_dahcsnu_tunnel_of_chaos", emptyTile.addX(1))

            player.npcOption(silas, "Talk-To")
            tick(2)
            player.skipDialogues()
            player.dialogueOption(1)
            player.skipDialogues()
            tick(6)

            assertEquals(expected, player["mind_your_back_task", false])
        }
    }

    @Test
    fun `Leaving the spider lair needs eggs`() {
        val player = createPlayer(Tile(3177, 9882))
        player.tele(3195, 9900)
        tick()
        assertFalse(player["cant_make_an_omelette_task", false])

        player.tele(3177, 9882)
        tick()
        player.inventory.add("red_spiders_eggs")
        player.tele(3195, 9900)
        tick()

        assertTrue(player["cant_make_an_omelette_task", false])
    }

    @Test
    fun `Fletching rune bolts gives runite bolts`() {
        val player = createPlayer(Tile(3212, 3424))
        player.level(Skill.Fletching, 69)
        player.inventory.add("rune_bolts_unf", 10)
        player.inventory.add("feather", 10)
        Tasks.step(player, "a_bolt_from_the_blue_task", "rune_bolts_unf")

        player.itemOnItem(1, 0)
        tick(2)

        assertEquals(10, player.inventory.count("runite_bolts"))
        assertTrue(player["a_bolt_from_the_blue_task", false])
    }

    @Test
    fun `Ancient home teleport goes to Edgeville`() {
        val player = createPlayer(emptyTile)
        player.open("ancient_spellbook")

        player.interfaceOption("ancient_spellbook", "edgeville_home_teleport", "Cast")
        tickIf(60) { !player["living_on_the_edge_task", false] }

        assertTrue(player.tile.within(Tile(3087, 3502), 3), "Was at ${player.tile}")
    }
}

package content.achievement

import WorldTest
import content.entity.combat.hit.directHit
import content.entity.npc.shop.shop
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
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.SettingsReload
import world.gregs.voidps.engine.data.definition.Rows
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
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FaladorTasksTest : WorldTest() {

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
    fun `Beer costs three coins`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("coins", 3)
        val emily = createNPC("barmaid_tina", emptyTile.addX(1))

        player.npcOption(emily, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(0, player.inventory.count("coins"))
        assertTrue(player["the_good_stuff_task", false])
    }

    @Test
    fun `Fill a bucket at the waterpump`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("bucket")
        val pump = createObject("waterpump_falador", emptyTile.addY(1))

        player.itemOnObject(pump, 0)
        tick(4)

        assertEquals(1, player.inventory.count("bucket_of_water"))
        assertTrue(player["fill_yer_bucket_task", false])
    }

    @Test
    fun `Feed Ridgeley`() {
        val player = createPlayer(Tile(2948, 3379))
        player.inventory.add("cheese")
        val treadmill = GameObjects.find(Tile(2948, 3380), "treadmill_falador")

        player.itemOnObject(treadmill, 0)
        tick(4)

        assertEquals(0, player.inventory.count("cheese"))
        assertTrue(player["chinchompa_powered_task", false])
    }

    @Test
    fun `Black chainbody has to be worn in the shop it was bought from`() {
        val player = createPlayer(Tile(2972, 3312))
        player.equipment.set(EquipSlot.Chest.index, "black_chainbody")
        assertFalse(player["chain_store_task", false])

        player.equipment.set(EquipSlot.Chest.index, "")
        Tasks.step(player, "chain_store_task", "buy")
        player.equipment.set(EquipSlot.Chest.index, "black_chainbody")

        assertTrue(player["chain_store_task", false])
    }

    @Test
    fun `Mining guild needs level 60 Mining`() {
        val player = createPlayer(Tile(3018, 3340))
        val ladder = GameObjects.find(Tile(3018, 3339), "falador_ladder_down")

        player.objectOption(ladder, "Climb-down")
        tick(4)
        assertTrue(player.tile.y < 6400)
        assertFalse(player["the_stonemasons_task", false])

        player.level(Skill.Mining, 60)
        player.objectOption(ladder, "Climb-down")
        tick(4)

        assertTrue(player.tile.y > 6400)
        assertTrue(player["the_stonemasons_task", false])
    }

    @Test
    fun `Mining guild door`() {
        val player = createPlayer(Tile(3046, 9757))
        val door = GameObjects.find(Tile(3046, 9756), "door_38_closed")

        player.objectOption(door, "Open")
        tick(4)
        assertEquals(Tile(3046, 9757), player.tile)

        player.level(Skill.Mining, 60)
        player.objectOption(door, "Open")
        tick(5)

        assertTrue(player.tile.y <= 9756, "Was at ${player.tile}")
        assertTrue(player["the_stonemasons_task", false])
    }

    @Test
    fun `Salute Sir Tiffy in full initiate`() {
        val player = createPlayer(Tile(2997, 3375))
        player.open("emotes")
        player.interfaceOption("emotes", "salute", "Salute")
        tick(6)
        assertFalse(player["look_spiffy_for_tiffy_task", false])

        player.equipment.set(EquipSlot.Hat.index, "initiate_sallet")
        player.equipment.set(EquipSlot.Chest.index, "initiate_hauberk")
        player.equipment.set(EquipSlot.Legs.index, "initiate_cuisse")
        player.interfaceOption("emotes", "salute", "Salute")
        tick(6)

        assertTrue(player["look_spiffy_for_tiffy_task", false])
    }

    @Test
    fun `Making a scarecrow`() {
        val player = createPlayer(emptyTile)
        player.level(Skill.Farming, 23)
        player.inventory.add("empty_sack", "bronze_spear", "watermelon")
        val hay = createObject("hay_bale", emptyTile.addY(1))

        player.itemOnObject(hay, 0)
        tick(2)
        assertEquals(1, player.inventory.count("hay_sack"))
        player.itemOnItem("bronze_spear", "hay_sack")
        tick(2)
        player.itemOnItem("watermelon", "hay_sack_spear")
        tick(2)

        assertEquals(1, player.inventory.count("scarecrow"))
    }

    @Test
    fun `Dyeing a cape pink`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("cape_black", "pink_dye")

        player.itemOnItem(1, 0)
        tick(2)

        assertEquals(1, player.inventory.count("cape_pink"))
        assertTrue(player["it_matches_my_eyes_task", false])
    }

    @Test
    fun `Blurite limbs can be smithed`() {
        assertNotNull(Rows.getOrNull("smithing.blurite_limbs"))
    }

    @Test
    fun `Switch off curses at the castle altar`() {
        for ((prayer, expected) in listOf("wrath" to false, "turmoil" to true)) {
            val player = createPlayer(Tile(2982, 3344, 2))
            player.level(Skill.Prayer, 99)
            player["prayers"] = "curses"
            player.addVarbit("activated_curses", prayer)
            val altar = GameObjects.find(Tile(2982, 3345, 2), "prayer_altar_falador_castle")

            player.objectOption(altar, "Pray-at")
            tick(2)
            player.dialogueOption(1)
            tick(2)

            assertEquals("normal", player["prayers", "normal"])
            assertEquals(expected, player["altar_ed_state_task", false])
        }
    }

    @Test
    fun `Black knights raise White Knight reputation`() {
        val player = createPlayer(emptyTile)
        val knight = createNPC("black_knight", emptyTile.addX(1))
        knight.directHit(player, 5000)
        tickIf { !player["its_nothing_personal_task", false] }

        assertEquals(1, player["black_knight_kills", 0])
    }

    @Test
    fun `The Wise Old Man activates the ring of charos`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("ring_of_charos")
        val man = createNPC("wise_old_man_draynor", emptyTile.addX(1))
        player.itemOnNpc(man, 0)
        tick(2)
        assertEquals(1, player.inventory.count("ring_of_charos"))

        skipMissing(true)
        player.itemOnNpc(man, 0)
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(1, player.inventory.count("ring_of_charos_a"))
    }

    @Test
    fun `Proselyte armour in the Dark Wizards' Tower`() {
        val player = createPlayer(Tile(2908, 3335))
        player.equipment.set(EquipSlot.Hat.index, "proselyte_sallet")
        player.equipment.set(EquipSlot.Chest.index, "proselyte_hauberk")
        player.equipment.set(EquipSlot.Legs.index, "proselyte_tasset")
        val stairs = GameObjects.find(Tile(2907, 3334), "dark_wizards_tower_staircase_up")

        player.objectOption(stairs, "Climb-up")
        tick(4)

        assertTrue(player["a_knight_in_the_darkness_task", false])
        player.tele(emptyTile)
    }

    @Test
    fun `Only Port Sarim's manhole counts for the rat pits task`() {
        skipMissing(true)
        for ((tile, expected) in listOf(Tile(3267, 3400) to false, Tile(3018, 3232) to true)) {
            val player = createPlayer(tile.addX(1))
            val manhole = GameObjects.find(tile, "rat_pits_manhole_port_sarim")

            player.objectOption(manhole, "Climb-down")
            tickIf { player.tile.y < 5000 }

            assertTrue(player.tile.y > 5000, "Was at ${player.tile}")
            assertEquals(expected, player["fun_for_the_whole_family_task", false])
        }
    }

    @Test
    fun `Sir Tiffy sells proselyte armour after The Slug Menace`() {
        for ((stage, shop) in listOf("unstarted" to "initiate_temple_knight_armoury", "completed" to "proselyte_temple_knight_armoury")) {
            val player = createPlayer(emptyTile)
            player["slug_menace"] = stage
            val tiffy = createNPC("sir_tiffy_cashien", emptyTile.addX(1))

            player.npcOption(tiffy, "Talk-to")
            tick(2)
            player.skipDialogues()
            player.dialogueOption(1)
            player.skipDialogues()

            assertEquals(shop, player.shop())
        }
    }
}

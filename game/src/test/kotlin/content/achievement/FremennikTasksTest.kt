package content.achievement

import WorldTest
import content.area.fremennik_province.rellekka.FremennikName
import content.entity.combat.hit.directHit
import dialogueOption
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import set
import skipDialogues
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.SettingsReload
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import java.util.Properties
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FremennikTasksTest : WorldTest() {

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
    fun `Kill five rock crabs around Rellekka`() {
        val tile = Tile(2707, 3715)
        val player = createPlayer(tile)
        repeat(5) {
            assertFalse(player["why_wont_you_die_task", false])
            val crab = createNPC("rock_crab", tile.addX(1))
            crab.directHit(player, 5000)
            tick(8)
        }

        assertTrue(player["why_wont_you_die_task", false])
    }

    @Test
    fun `Fremennik names and honorifics`() {
        val player = createPlayer(emptyTile)
        val name = FremennikName.of(player)
        assertTrue(name.isNotBlank())
        assertEquals(name, FremennikName.of(player))
        assertNull(FremennikName.honorific(player))

        player.equipment.set(EquipSlot.Hat.index, "rock_shell_helm")
        player.equipment.set(EquipSlot.Chest.index, "rock_shell_plate")
        assertNull(FremennikName.honorific(player))
        player.equipment.set(EquipSlot.Legs.index, "rock_shell_legs")

        assertEquals("$name Rockcrusher", FremennikName.of(player))
    }

    @Test
    fun `Brundt tells Fremennik their history`() {
        val player = createPlayer(emptyTile)
        val brundt = createNPC("brundt_the_chieftain_rellekka", emptyTile.addX(1))
        skipMissing(true)

        player.npcOption(brundt, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()

        assertTrue(player["fremennik_history_101_task", false])
        assertFalse(player["dress_to_impress_task", false])
    }

    @Test
    fun `Watch the guards shout from the tower`() {
        val player = createPlayer(Tile(2372, 3800))
        val ladder = GameObjects.find(Tile(2373, 3800), "jatizso_tower_ladder_up")
        player.objectOption(ladder, "Climb-up")
        tick(6)
        assertEquals(2, player.tile.level)

        val guard = createNPC("guard_jatizso", Tile(2372, 3801, 2))
        player.npcOption(guard, "Watch-shouting")
        tickIf { !player["cool_story_bro_task", false] }

        assertTrue(player["cool_story_bro_task", false])
    }

    @Test
    fun `Mine essence under Lunar Isle`() {
        val player = createPlayer(Tile(2141, 3944))
        player.level(Skill.Mining, 99)
        player.inventory.add("rune_pickaxe")
        player.objectOption(GameObjects.find(Tile(2142, 3944), "lunar_isle_mine_ladder"), "Climb-down")
        tick(4)
        assertEquals(Tile(2330, 10352, 2), player.tile)

        player.objectOption(GameObjects.find(Tile(2336, 10338, 2), "rune_essence_rocks_lunar_isle"), "Mine")
        tickIf { !player.inventory.contains("pure_essence") }

        assertTrue(player["runes_on_the_moon_task", false])
    }

    @Test
    fun `Captain Cain doesn't allow runes`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("air_rune")
        val cain = createNPC("captain_cain_barbarian_outpost", emptyTile.addX(1))

        player.npcOption(cain, "Tutorial")
        tick(2)
        player.skipDialogues()
        assertFalse(player["assaulted_goodies_task", false])

        player.inventory.remove("air_rune")
        player.npcOption(cain, "Tutorial")
        tick(2)
        player.skipDialogues()

        assertTrue(player["assaulted_goodies_task", false])
    }

    @Test
    fun `Play with a pet rock`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("pet_rock")

        player.itemOption("Interact", "pet_rock")
        tick(2)

        assertTrue(player["whos_a_good_boy_task", false])
    }

    @Test
    fun `Balmung costs 225,000 coins the second time`() {
        val player = createPlayer(emptyTile)
        val brundt = createNPC("brundt_the_chieftain_rellekka", emptyTile.addX(1))
        skipMissing(true)
        fun ask() {
            player.npcOption(brundt, "Talk-to")
            tick(2)
            player.skipDialogues()
            player.dialogueOption(2)
            player.skipDialogues()
        }

        ask()
        assertEquals(1, player.inventory.count("balmung"))
        player.inventory.remove("balmung")
        ask()
        assertEquals(0, player.inventory.count("balmung"))
        player.inventory.add("coins", 225_000)
        ask()

        assertEquals(1, player.inventory.count("balmung"))
        assertEquals(0, player.inventory.count("coins"))
    }
}

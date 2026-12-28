package content.achievement

import WorldTest
import content.entity.combat.hit.directHit
import itemOnItem
import objectOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.SettingsReload
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.floor.FloorItems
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

class KaramjaTasksTest : WorldTest() {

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
    fun `Reaching Cairn Isle`() {
        val player = createPlayer(Tile(2778, 2978))
        assertFalse(player["show_that_you_cairn_task", false])

        player.tele(2765, 2977)
        tick(2)

        assertTrue(player["show_that_you_cairn_task", false])
    }

    @Test
    fun `Jogres only count in the Pothole Dungeon`() {
        for ((tile, expected) in listOf(emptyTile to false, Tile(2844, 9520) to true)) {
            val player = createPlayer(tile)
            val jogre = createNPC("jogre_pothole_dungeon", tile.addX(1))
            jogre.directHit(player, 5000)
            tick(8)

            assertEquals(expected, player["its_a_jungle_ogre_task", false])
        }
    }

    @Test
    fun `The hidden wall only opens after Dragon Slayer`() {
        val player = createPlayer(Tile(2836, 9599))
        val wall = GameObjects.find(Tile(2836, 9600), "crandor_hidden_wall")

        player.objectOption(wall, "Open")
        tick(4)
        assertEquals(Tile(2836, 9599), player.tile)

        player["dragon_slayer"] = "completed"
        player.objectOption(wall, "Open")
        tick(4)

        assertTrue(player.tile.y >= 9600, "Was at ${player.tile}")
        assertTrue(player["back_cran_door_task", false])
    }

    @Test
    fun `Grapple across the river south of the volcano`() {
        val player = createPlayer(Tile(2874, 3143))
        player.level(Skill.Agility, 53)
        player.level(Skill.Ranged, 42)
        player.level(Skill.Strength, 21)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")

        player.objectOption(GameObjects.find(Tile(2873, 3134), "karamja_strong_tree"), "Grapple")
        tickIf { player.tile.y != 3136 }
        assertFalse(player["quick_as_a_shot_task", false])
        tick(34)

        assertEquals(Tile(2874, 3127), player.tile)
        assertTrue(player["quick_as_a_shot_task", false])
    }

    @Test
    fun `Shake a palm leaf down`() {
        val player = createPlayer(emptyTile)
        val tree = createObject("leafy_palm_tree", emptyTile.addY(1))

        player.objectOption(tree, "Shake")
        tick(5)

        assertEquals(1, FloorItems.at(player.tile).count { it.id == "palm_leaf" })
    }

    @Test
    fun `Wrap an oomlie`() {
        val player = createPlayer(emptyTile)
        player.level(Skill.Cooking, 99)
        player.inventory.add("raw_oomlie", "palm_leaf")

        player.itemOnItem("palm_leaf", "raw_oomlie")
        tick(3)

        assertEquals(1, player.inventory.count("wrapped_oomlie"))
    }

    @Test
    fun `The hidden wall can be passed from both sides`() {
        val player = createPlayer(Tile(2836, 9600))
        player["dragon_slayer"] = "completed"
        val wall = GameObjects.find(Tile(2836, 9600), "crandor_hidden_wall")

        player.objectOption(wall, "Open")
        tick(4)
        assertEquals(Tile(2836, 9599), player.tile)

        player.objectOption(wall, "Open")
        tick(4)
        assertEquals(Tile(2836, 9600), player.tile)
    }
}

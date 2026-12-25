package content.achievement

import WorldTest
import dialogueOption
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
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import java.util.Properties
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Content which was only added because tasks need it
 */
class MissingFeaturesTest : WorldTest() {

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
    fun `Ten shots in the archery competition earn a ticket for every ten points`() {
        val target = GameObjects.find(Tile(2679, 3426), "ranging_guild_target")
        val player = createPlayer(Tile(2673, 3421))
        player.level(Skill.Ranged, 60)
        player.inventory.add("coins", 200)
        val judge = createNPC("competition_judge", Tile(2674, 3421))

        player.npcOption(judge, "Compete")
        tick(2)
        player.skipDialogues()
        assertEquals(10, player.inventory.count("bronze_arrow"))
        assertEquals(0, player.inventory.count("coins"))

        player.equipment.set(EquipSlot.Weapon.index, "shortbow")
        player.equipment.set(EquipSlot.Ammo.index, "bronze_arrow", 10)
        repeat(10) {
            player.objectOption(target, "Fire-at")
            tick(8)
        }
        assertEquals(11, player["archery_competition_shot", 0])
        assertEquals(0, player.equipment.count("bronze_arrow"))
        val score = player["archery_competition_score", 0]
        assertTrue(score > 0)

        player.objectOption(target, "Fire-at")
        tick(3)
        player.skipDialogues()

        assertEquals(score / 10, player.inventory.count("archery_ticket"))
        assertEquals(0, player["archery_competition_shot", 0])
    }

    @Test
    fun `Mine and sell rubium`() {
        skipMissing(true)
        val player = createPlayer(Tile(2636, 4888, 1))
        player.level(Skill.Mining, 99)
        player.inventory.add("rune_pickaxe")
        player.objectOption(GameObjects.find(Tile(2637, 4888, 1), "witchaven_mine_metal_door"), "Open")
        tickIf { player.tile != Tile(2629, 4923, 1) }
        tick(3)

        player.objectOption(GameObjects.find(Tile(2628, 4918, 1), "rubium_vein"), "Mine")
        tickIf { !player.inventory.contains("rubium") }

        val seller = createPlayer(emptyTile)
        seller.inventory.add("rubium", 3)
        val ezekial = createNPC("ezekial_lovecraft", emptyTile.addX(1))
        seller.npcOption(ezekial, "Talk-to")
        tick(2)
        seller.skipDialogues()
        seller.dialogueOption(2)
        seller.skipDialogues()

        assertEquals(30, seller.inventory.count("coins"))
        assertTrue(seller["volatile_valuables_task", false])
    }
}

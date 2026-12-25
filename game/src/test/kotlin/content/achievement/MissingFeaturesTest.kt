package content.achievement

import WorldTest
import content.area.misthalin.varrock.museum.kudos
import content.entity.combat.hit.directHit
import dialogueOption
import interfaceOption
import itemOnObject
import npcOption
import objectOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import set
import skipDialogues
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.SettingsReload
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.npc.NPCs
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

    @Test
    fun `Create a unicow`() {
        val altar = GameObjects.find(Tile(3018, 4410), "symbol_of_life")
        val player = createPlayer(Tile(3019, 4409))
        player.inventory.add("cowhide", "raw_chicken")

        player.itemOnObject(altar, player.inventory.indexOf("raw_chicken"))
        tick(3)
        assertEquals(1, player.inventory.count("raw_chicken"))
        player.itemOnObject(altar, player.inventory.indexOf("cowhide"))
        tick(3)
        player.skipDialogues()
        player.objectOption(altar, "Activate")
        tick(3)
        player.skipDialogues()
        assertTrue(NPCs.at(player.tile.regionLevel).none { it.id == "unicow" })

        player.inventory.add("unicorn_horn")
        player.itemOnObject(altar, player.inventory.indexOf("unicorn_horn"))
        tick(3)
        player.skipDialogues()
        player.objectOption(altar, "Activate")
        tick(3)
        player.skipDialogues()
        tick(4)
        val unicow = NPCs.at(player.tile.regionLevel).first { it.id == "unicow" }
        unicow.directHit(player, 5000)
        tickIf { !player["creator_and_destroyer_task", false] }
    }

    @Test
    fun `First balloon trip starts at Entrana and takes more logs`() {
        skipMissing(true)
        val player = createPlayer(Tile(2809, 3356))
        player.level(Skill.Firemaking, 40)
        player["balloon_entrana"] = 2
        player["balloon_taverley"] = 2
        player.inventory.add("willow_logs", 11)
        val auguste = createNPC("auguste_entrana", Tile(2810, 3356))

        player.npcOption(auguste, "Fly")
        tick(2)
        player.interfaceOption("balloon_map", "varrock", "Varrock")
        tick(12)

        assertEquals(Tile(3298, 3481), player.tile)
        assertEquals(1, player.inventory.count("willow_logs"))
        assertTrue(player["engage_task", false])
        assertEquals(1, player["balloon_varrock", 0])
        assertEquals(Level.experience(Skill.Firemaking, 40) + 2000.0, player.experience.get(Skill.Firemaking), 1.0)
    }

    @Test
    fun `Museum quiz gives two kudos for three right answers`() {
        val player = createPlayer(Tile(1743, 4977))
        val plaque = GameObjects.find(Tile(1743, 4978), "vm_plaque_lizard")
        player.objectOption(plaque, "Study")
        tick(2)
        assertFalse(player.hasOpen("museum_quiz"))

        player["museum_quiz_started"] = true
        fun answer(right: Boolean) {
            player.objectOption(plaque, "Study")
            tick(2)
            val question = Rows.get("museum_quiz.${player["museum_quiz_question", ""]}")
            val correct = question.int("correct")
            player.interfaceOption("museum_quiz", "answer_${if (right) correct else correct % 3 + 1}", "Ok")
            tick()
            player.skipDialogues()
        }
        answer(right = false)
        assertEquals(0, player["museum_quiz_lizard", 0])
        repeat(3) { answer(right = true) }

        assertEquals(3, player["museum_quiz_lizard", 0])
        assertEquals(2, player.kudos)
    }

    @Test
    fun `Clean finds and put them on display`() {
        val player = createPlayer(Tile(3263, 3448))
        player.inventory.add("ancient_symbol")
        val case = GameObjects.find(Tile(3262, 3450), "vm_digsite_finds_saradomin_symbol_ancient")
        player.itemOnObject(case, 0)
        tickIf { player.kudos == 0 }

        assertEquals(10, player.kudos)
        assertTrue(player["vm_digsite_symbol_anc", false])
        assertEquals(0, player.inventory.count("ancient_symbol"))
    }

    @Test
    fun `Speak to the curator with 50 kudos`() {
        val player = createPlayer(emptyTile)
        val curator = createNPC("curator_haig_halen", emptyTile.addX(1))
        for ((kudos, expected) in listOf(49 to false, 50 to true)) {
            player["museum_kudos"] = kudos
            player.npcOption(curator, "Talk-to")
            tick(2)
            player.skipDialogues()
            assertEquals(expected, player["it_belongs_in_a_museum_task", false])
        }
    }
}

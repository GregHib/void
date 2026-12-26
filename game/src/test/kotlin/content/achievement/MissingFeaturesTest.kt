package content.achievement

import WorldTest
import content.area.misthalin.varrock.museum.kudos
import content.entity.combat.hit.directHit
import content.entity.combat.target
import content.entity.player.bank.bank
import content.skill.farming.Farming
import dialogueOption
import interfaceOption
import itemOnObject
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import set
import skipDialogues
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.SettingsReload
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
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
    fun `Villagers in the shrine open the rubium mine`() {
        skipMissing(true)
        val player = createPlayer(Tile(2350, 5099))
        val guard = createNPC("witchaven_villager_witchaven_4", Tile(2350, 5100))
        player.npcOption(guard, "Talk-to")
        tick(4)
        player.skipDialogues()
        tick(2)

        assertEquals(Tile(2629, 4888), player.tile)
    }

    @Test
    fun `Break the rocks to reach the last rubium room`() {
        val player = createPlayer(Tile(2636, 4917, 2))
        player.level(Skill.Mining, 99)
        player.inventory.add("rune_pickaxe")
        player.objectOption(GameObjects.find(Tile(2637, 4917, 2), "witchaven_mine_rocks"), "Break")
        tick(8)
        player.walkTo(Tile(2638, 4917, 2))
        tick(5)

        assertEquals(Tile(2638, 4917, 2), player.tile)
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
    fun `Created creatures can always reach their owner`() {
        val altar = GameObjects.find(Tile(3058, 4410), "symbol_of_life")
        repeat(10) {
            val player = createPlayer(Tile(3058, 4409))
            player.inventory.add("feather", "eye_of_newt")
            for (item in listOf("feather", "eye_of_newt")) {
                player.itemOnObject(altar, player.inventory.indexOf(item))
                tick(3)
                player.skipDialogues()
            }
            player.objectOption(altar, "Activate")
            tick(3)
            player.skipDialogues()
            tick(3)
            val newtroost = NPCs.at(player.tile.regionLevel).first { it.id == "newtroost" }
            assertTrue(newtroost.tile.y < 4411, "Spawned behind the altar at ${newtroost.tile}")
            tickIf { !player.hasClock("under_attack") }
            NPCs.remove(newtroost)
            tick(2)
        }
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

    @Test
    fun `Only the enchanted key can be taken to the past`() {
        skipMissing(true)
        val player = createPlayer(Tile(2590, 3365))
        player.inventory.add("enchanted_key_meeting_history", "bronze_dagger")
        player.itemOption("Rub", "enchanted_key_meeting_history")
        tick(2)
        assertEquals(Tile(2590, 3365), player.tile)

        player.inventory.remove("bronze_dagger")
        player.itemOption("Rub", "enchanted_key_meeting_history")
        tick(2)
        player.dialogueOption(2)
        tick(2)
        assertTrue(player.tile in Areas["meeting_history_past_b"], "Was at ${player.tile}")

        val sarah = createNPC("sarah_meeting_history", player.tile.addX(1))
        player.npcOption(sarah, "Talk-to")
        tick(3)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        assertTrue(player["meeting_history_again_task", false])

        player.itemOption("Rub", "enchanted_key_meeting_history")
        tick(2)
        player.dialogueOption(3)
        tick(2)
        assertEquals(Tile(2590, 3365), player.tile)
    }

    @Test
    fun `Plant, prune and fight a jade vine`() {
        val player = createPlayer(Tile(2628, 3315))
        val patch = GameObjects.find(Tile(2629, 3314), "farming_jade_vine_patch_ardougne")
        player.level(Skill.Farming, 53)
        player.inventory.add("jade_vine_seed", "seed_dibber", "secateurs")
        player["farming_jade_vine_patch_ardougne"] = "weeds_0"
        player.itemOnObject(patch, 0)
        tick(12)
        assertEquals("jade_vine_0", player["farming_jade_vine_patch_ardougne", ""])

        val farming = scripts.filterIsInstance<Farming>().first()
        player["farming_jade_vine_patch_ardougne"] = "jade_vine_life1"
        farming.grow(player, 160)
        assertEquals("jade_vine_life2", player["farming_jade_vine_patch_ardougne", ""])
        player.objectOption(patch, "Prune")
        tick(5)
        assertEquals("jade_vine_life1", player["farming_jade_vine_patch_ardougne", ""])

        player["farming_jade_vine_patch_ardougne"] = "jade_vine_life7"
        farming.grow(player, 160)
        assertEquals("jade_vine_life7", player["farming_jade_vine_patch_ardougne", ""])
        player.objectOption(patch, "Attack")
        tick(3)
        assertEquals("jade_vine_life7", player["farming_jade_vine_patch_ardougne", ""])

        player.level(Skill.Slayer, 59)
        player.equipment.set(EquipSlot.Weapon.index, "rune_hatchet")
        player.objectOption(patch, "Attack")
        tick(3)
        val vine = NPCs.at(player.tile.regionLevel).first { it.id == "wild_jade_vine" }
        player.npcOption(vine, "Attack")
        tick(2)
        assertEquals(vine, player.target)
        vine.directHit(player, 50000)
        tickIf { !player["vine_detta_task", false] }
        assertEquals("weeds_0", player["farming_jade_vine_patch_ardougne", ""])
    }

    @Test
    fun `Way through the Kharazi caves`() {
        skipMissing(true)
        val player = createPlayer(Tile(2782, 2934))
        for (skill in listOf(Skill.Thieving, Skill.Mining, Skill.Strength)) {
            player.level(skill, 99)
        }
        player.inventory.add("lockpick", 10)
        player.inventory.add("rune_pickaxe")
        fun use(tile: Tile, id: String, option: String, done: () -> Boolean) {
            repeat(20) {
                if (done()) {
                    return
                }
                player.objectOption(GameObjects.find(tile, id), option)
                repeat(12) { if (!done()) tick() }
            }
            assertTrue(done(), "$id at ${player.tile}")
            tick(3)
        }
        use(Tile(2782, 2935), "kharazi_caves_mossy_rocks", "Search") { player.tile.y > 9000 }
        use(Tile(2795, 9339), "kharazi_caves_bookcase", "Search") { player.tile.x >= 2800 }
        tick(2)
        use(Tile(2809, 9332), "ancient_gate_2_closed", "Search") { player.tile.y <= 9331 }
        tick(2)
        for ((y, id) in listOf(9327 to "", 9323 to "_2", 9319 to "_3")) {
            use(Tile(2809, y), "kharazi_caves_boulder$id", "Smash-to-bits") { player.tile.y < y }
        }
        use(Tile(2810, 9314), "ancient_gate_3_closed", "Open") { player.tile.y <= 9313 }
        use(Tile(2810, 9314), "ancient_gate_3_closed", "Open") { player.tile.y >= 9315 }
        use(Tile(2809, 9319), "kharazi_caves_boulder_3", "Smash-to-bits") { player.tile.y > 9320 }
    }

    @Test
    fun `Archery tickets aren't lost without room for them`() {
        val player = createPlayer(emptyTile)
        player["archery_competition_shot"] = 11
        player["archery_competition_score"] = 300
        player.inventory.add("bronze_dagger", 28)
        ItemDefinitions.definitions.asSequence()
            .filter { it.stringId.isNotEmpty() && it.stringId != "archery_ticket" && it.stringId != "bronze_dagger" }
            .forEach { if (player.bank.spaces > 0) player.bank.add(it.stringId) }
        assertEquals(0, player.bank.spaces)
        val judge = createNPC("competition_judge", emptyTile.addX(1))

        player.npcOption(judge, "Talk-to")
        tick(2)
        player.skipDialogues()
        assertEquals(300, player["archery_competition_score", 0])

        player.inventory.remove("bronze_dagger")
        player.npcOption(judge, "Talk-to")
        tick(2)
        player.skipDialogues()
        assertEquals(30, player.inventory.count("archery_ticket"))
        assertEquals(0, player["archery_competition_shot", 0])
    }

    @Test
    fun `A jade vine which wasn't killed can be fought again`() {
        val player = createPlayer(Tile(2628, 3315))
        player.level(Skill.Slayer, 59)
        player.inventory.add("secateurs")
        player.equipment.set(EquipSlot.Weapon.index, "rune_hatchet")
        player["farming_jade_vine_patch_ardougne"] = "jade_vine_life7"
        val patch = GameObjects.find(Tile(2629, 3314), "farming_jade_vine_patch_ardougne")
        player.objectOption(patch, "Attack")
        tickIf { player["farming_jade_vine_patch_ardougne", ""] != "jade_vine_fight" }
        tick()

        NPCs.remove(NPCs.at(player.tile.regionLevel).first { it.id == "wild_jade_vine" })
        tick(2)

        assertEquals("jade_vine_life7", player["farming_jade_vine_patch_ardougne", ""])
    }

    @Test
    fun `Caleb enchants gauntlets, for free the first time`() {
        skipMissing(true)
        val player = createPlayer(emptyTile)
        val caleb = createNPC("caleb", emptyTile.addX(1))
        fun enchant() {
            player.npcOption(caleb, "Talk-to")
            tick(2)
            player.skipDialogues()
            player.dialogueOption(3)
            player.skipDialogues()
        }
        player.inventory.add("family_gauntlets")
        enchant()
        assertEquals(1, player.inventory.count("cooking_gauntlets"))
        assertEquals("cooking_gauntlets", player["family_gauntlets_enchantment", ""])

        player.inventory.remove("cooking_gauntlets")
        player.inventory.add("chaos_gauntlets")
        enchant()
        player.dialogueOption(1)
        player.skipDialogues()
        assertEquals(1, player.inventory.count("chaos_gauntlets"))

        player.inventory.add("coins", 25_000)
        enchant()
        player.dialogueOption(1)
        player.skipDialogues()
        assertEquals(1, player.inventory.count("cooking_gauntlets"))
        assertEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Museum finds need The Dig Site`() {
        val player = createPlayer(emptyTile)
        val rocks = createObject("vm_dig_site_specimen_rocks", emptyTile.addY(1))
        player.objectOption(rocks, "Take")
        tick(2)
        assertEquals(0, player.inventory.count("uncleaned_find"))

        player["the_dig_site"] = "completed"
        player.objectOption(rocks, "Take")
        tick(2)
        assertEquals(1, player.inventory.count("uncleaned_find"))
    }

    @Test
    fun `Tower of Life's ladders lead to the top floor and in and out of the basement`() {
        val player = createPlayer(Tile(2646, 3221, 2))
        player.objectOption(GameObjects.find(Tile(2647, 3221, 2), "creature_creation_ladder"), "Climb-up")
        tickIf { player.tile.level == 2 }
        assertEquals(3, player.tile.level)

        player.tele(2647, 3214, 0)
        tick(2)
        player["tower_of_life_trapdoor"] = true
        player.objectOption(GameObjects.find(Tile(2647, 3213)) { it.def(player).stringId == "trapdoor_76_opened" }, "Climb-down")
        tickIf { player.tile.y < 4000 }

        player.objectOption(GameObjects.find(Tile(3038, 4375), "creature_creation_ladder"), "Climb-up")
        tickIf { player.tile.y > 4000 }
        assertEquals(Tile(2647, 3214), player.tile)
    }

    @Test
    fun `The wild jade vine can't be fought without the slayer level`() {
        val player = createPlayer(Tile(2628, 3315))
        player.level(Skill.Slayer, 58)
        player.inventory.add("secateurs")
        player.equipment.set(EquipSlot.Weapon.index, "rune_hatchet")
        player["farming_jade_vine_patch_ardougne"] = "jade_vine_life7"
        val patch = GameObjects.find(Tile(2629, 3314), "farming_jade_vine_patch_ardougne")
        player.objectOption(patch, "Attack")
        tick(3)

        assertEquals("jade_vine_life7", player["farming_jade_vine_patch_ardougne", ""])
        assertTrue(NPCs.at(player.tile.regionLevel).none { it.id == "wild_jade_vine" })
    }
}

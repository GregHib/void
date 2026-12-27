package content.activity.court_cases

import WorldTest
import content.quest.instanceOffset
import dialogueOption
import interfaceOption
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import walk
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.drop.ItemDrop
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import kotlin.random.Random

internal class CourtCasesTest : WorldTest() {

    private lateinit var clerk: NPC

    @Test
    fun `Clerk gives the mugger case without a summons`() {
        val player = lawyer("court-first")

        pickSide(player, 1)

        assertEquals(1, player["court_case", 0])
        assertEquals("defend", player["court_side", "none"])
    }

    @Test
    fun `Prosecuting needs 65 attack`() {
        val player = lawyer("court-attack")
        player.experience.set(Skill.Attack, Level.experience(Skill.Attack, 64))
        player.levels.set(Skill.Attack, 64)

        pickSide(player, 2)

        assertEquals("none", player["court_side", "none"])
    }

    @Test
    fun `Filing cabinet gives the case reports`() {
        val player = lawyer("court-cabinet")
        pickSide(player, 1)
        val cabinet = GameObjects.find(Tile(2732, 3471), "court_filing_cabinet")

        player.objectOption(cabinet, "Open")
        advance(player)
        player.objectOption(GameObjects.find(Tile(2732, 3471), "court_filing_cabinet_open"), "Search")
        advance(player)

        assertTrue(player.inventory.contains("case_report_2"))
        assertTrue(player.inventory.contains("case_report_3"))
        assertTrue(player.inventory.contains("case_report_1"))
    }

    @Test
    fun `Winning the defence pays out at the clerk`() {
        val player = lawyer("court-defend")
        pickSide(player, 1)
        enterCourt(player)

        // Fingerprint, nightstick (found on my client), face mask (not a crime)
        present(player, 1)
        present(player, 2, 1)
        present(player, 3, 3)
        // The judge moves on to witnesses: victim on the attack, officer on the victim
        examine(player, 1, 1)
        examine(player, 2, 3)
        advance(player)
        assertTrue(player.hasOpen("court_jury"))
        player.interfaceOption("court_jury", "juror_10", "Select")
        player.interfaceOption("court_jury", "confirm", "Confirm Selection")
        advance(player, 12)

        assertEquals(1, player["court_reward", 0])
        val offset = player.instanceOffset()
        assertTrue((1813..1825).any { x -> (4239..4246).any { y -> GameObjects.at(Tile(x, y).add(offset)).any { it.id.startsWith("party_balloon") } } })
        val gate = GameObjects.find(Tile(1820, 4239).add(player.instanceOffset()), "court_gate")
        player.objectOption(gate, "Exit")
        tick(12)
        assertEquals(Tile(2736, 3469), player.tile)

        player.npcOption(clerk, "Talk-to")
        advance(player)

        assertTrue(player["court_case_complete_1", false])
        assertEquals(0, player["court_case", 0])
        assertEquals(Level.experience(Skill.Defence, 99) + 2000.0, player.experience.get(Skill.Defence))
    }

    @Test
    fun `The clerk hands over a case's items`() {
        val player = lawyer("court-items")
        player["court_side"] = "defend"
        player["court_reward"] = 14

        player.npcOption(clerk, "Talk-to")
        advance(player)

        assertEquals(100, player.inventory.count("feather"))
        assertEquals(20, player.inventory.count("raw_bird_meat_noted"))
        assertTrue(player["court_case_complete_14", false])
    }

    @Test
    fun `Pockets and caskets hold a summons only when one is wanted`() {
        val player = lawyer("court-sources")
        val tables: DropTables = get()
        // The roll that lands on the summons in each table
        for ((name, roll) in listOf("casket_court_summons" to 0, "knight_pickpocket" to 0, "warrior_pickpocket" to 0, "gnome_pickpocket" to 128)) {
            val table = tables.getValue(name)
            player["court_summons_wanted"] = false
            assertFalse(mutableListOf<ItemDrop>().also { table.collect(it, player, roll) }.any { it.id == "court_summons" }, name)
            player["court_summons_wanted"] = true
            assertTrue(mutableListOf<ItemDrop>().also { table.collect(it, player, roll) }.any { it.id == "court_summons" }, name)
        }
    }

    @Test
    fun `The prosecutor can step along the desk and no further`() {
        val player = lawyer("court-step")
        pickSide(player, 2)
        enterCourt(player)
        val desk = player.tile

        player.walk(desk.addX(1))
        tick(3)
        assertEquals(desk.addX(1), player.tile)
        player.walk(desk.addX(2))
        tick(3)
        assertEquals(desk.addX(1), player.tile)
        player.walk(desk)
        tick(3)
        assertEquals(desk, player.tile)
    }

    @Test
    fun `The defender can't leave the desk`() {
        val player = lawyer("court-stay")
        pickSide(player, 1)
        enterCourt(player)
        val desk = player.tile

        player.walk(desk.addX(1))
        tick(3)
        assertEquals(desk, player.tile)
    }

    @Test
    fun `Arguing badly loses the case and keeps the files`() {
        val player = lawyer("court-lose")
        pickSide(player, 1)
        player.inventory.add("case_report_2")
        enterCourt(player)

        present(player, 2, 3)
        present(player, 3, 2)
        // Straight to the summary from the judge
        val judge = GameObjects.find(Tile(1819, 4246).add(player.instanceOffset()), "court_judge_bench")
        player.objectOption(judge, "Talk-to")
        advance(player, 15)
        player.dialogueOption(4)
        advance(player)
        player.interfaceOption("court_jury", "juror_1", "Select")
        player.interfaceOption("court_jury", "confirm", "Confirm Selection")
        advance(player, 12)
        tick(4)

        assertEquals(0, player["court_reward", 0])
        assertEquals(1, player["court_case", 0])
        assertEquals(Tile(2736, 3469), player.tile)
        assertTrue(player.inventory.contains("case_report_2"))
    }

    @Test
    fun `A second summons names a case not yet done`() {
        val player = lawyer("court-summons")
        player["court_case_complete_1"] = true
        player.inventory.add("court_summons")

        val case = CourtDocuments.summoned(player)

        assertTrue(case in 2..CourtCases.CASES)
        assertEquals(case, player["court_case", 0])
    }

    @Test
    fun `Barrister wig is given after five cases`() {
        val player = lawyer("court-wig")
        for (case in 1..5) {
            player["court_case_complete_$case"] = true
        }

        player.npcOption(clerk, "Talk-to")
        advance(player)

        assertTrue(player.inventory.contains("barrister_wig"))
        assertTrue(player["court_wig_given", false])
    }

    @Test
    fun `A wrong crime scene fingerprint is reported as failed`() {
        val player = lawyer("court-print")
        player["court_case"] = 11
        player["court_side"] = "defend"
        player["court_scene_print"] = "amplifier"
        player.open("court_fingerprints")
        tick()

        player.interfaceOption("court_fingerprints", "print_1", "Magnify")
        player.interfaceOption("court_fingerprints", "confirm", "Confirm")
        tick()

        assertEquals(2, player["court_scene_result", 0])
        assertFalse(player["court_found_1", false])
    }

    @Test
    fun `Opposing counsel offers a summary in the later cases`() {
        val player = lawyer("court-summary")
        player["court_case"] = 8
        player["court_side"] = "defend"
        enterCourt(player)
        advance(player, 30)
        val prosecutor = NPCs.at(Tile(1817, 4242).add(player.instanceOffset())).first { it.id == "court_prosecutor" }

        player.npcOption(prosecutor, "Talk-to")
        advance(player)

        assertEquals("dialogue_multi2", player.dialogue)
        player.dialogueOption(1)
        advance(player, 2)
        assertEquals(null, player.dialogue)
    }

    @Test
    fun `The gravedigger case has no witnesses to call`() {
        val player = lawyer("court-no-witness")
        player["court_case"] = 8
        player["court_side"] = "defend"
        enterCourt(player)
        advance(player, 30)
        val judge = GameObjects.find(Tile(1819, 4246).add(player.instanceOffset()), "court_judge_bench")

        player.objectOption(judge, "Talk-to")
        advance(player)
        assertEquals("dialogue_multi4", player.dialogue)
        player.dialogueOption(3)
        advance(player)

        assertEquals(null, player.dialogue)
    }

    @TestFactory
    fun `Every case can be argued to a verdict on both sides`() = (1..CourtCases.CASES).flatMap { case ->
        listOf("defend", "prosecute").map { side ->
            dynamicTest("Case $case $side") {
                val player = lawyer("court-$case-$side")
                player["court_case"] = case
                player["court_side"] = side
                for (i in 1..5) {
                    player["court_interviewed_$i"] = true
                    player["court_found_$i"] = true
                }
                assertNotNull(CourtTrial.cases[case])
                assertTrue(Tables.string("court_cases.$case.title").isNotBlank())
                enterCourt(player)
                val random = Random(case * 31L + side.length)
                var steps = 0
                while (player["court_in_trial", false] && player["court_reward", 0] == 0 && steps++ < 1500) {
                    tick()
                    val dialogue = player.dialogue
                    when {
                        player.hasOpen("court_jury") -> {
                            player.interfaceOption("court_jury", "juror_${random.nextInt(1, 13)}", "Select")
                            player.interfaceOption("court_jury", "confirm", "Confirm Selection")
                        }
                        dialogue == null -> {
                            val judge = GameObjects.find(Tile(1819, 4246).add(player.instanceOffset()), "court_judge_bench")
                            player.objectOption(judge, "Talk-to")
                            tick(2)
                        }
                        dialogue.startsWith("dialogue_multi") -> player.dialogueOption(random.nextInt(1, dialogue.removePrefix("dialogue_multi").removePrefix("_var").take(1).toInt() + 1))
                        else -> player.skipDialogues()
                    }
                }
                assertTrue(steps < 1500, "trial never reached a verdict, stuck on ${player.dialogue}")
            }
        }
    }

    private fun lawyer(name: String): Player {
        val player = createPlayer(Tile(2733, 3469), name)
        player["kings_ransom"] = "completed"
        player.experience.set(Skill.Attack, Level.experience(Skill.Attack, 99))
        player.experience.set(Skill.Defence, Level.experience(Skill.Defence, 99))
        clerk = createNPC("court_clerk", Tile(2732, 3469))
        tick()
        return player
    }

    private fun pickSide(player: Player, option: Int) {
        player.npcOption(clerk, "Talk-to")
        advance(player)
        player.dialogueOption(option)
        advance(player)
    }

    private fun enterCourt(player: Player) {
        val stairs = createObject("courthouse_stairs", Tile(2737, 3470))
        player.objectOption(stairs, "Climb-down")
        advance(player)
        player.dialogueOption(1)
        advance(player, 30)
        assertTrue(player["court_in_trial", false])
    }

    /**
     * Presents evidence [index] from the judge's evidence menu, arguing it with [argument] if it offers a choice.
     */
    private fun present(player: Player, index: Int, argument: Int = 0) {
        if (player.dialogue == null) {
            val judge = GameObjects.find(Tile(1819, 4246).add(player.instanceOffset()), "court_judge_bench")
            player.objectOption(judge, "Talk-to")
            advance(player, 15)
            assertEquals("dialogue_multi4", player.dialogue, "judge's menu at ${player.tile.minus(player.instanceOffset())}")
            player.dialogueOption(2)
            advance(player)
        }
        player.dialogueOption(index)
        advance(player)
        if (argument != 0) {
            player.dialogueOption(argument)
            advance(player)
        }
    }

    private fun examine(player: Player, witness: Int, question: Int) {
        player.dialogueOption(witness)
        advance(player)
        player.dialogueOption(question)
        advance(player)
        if (player.dialogue != null && !player.hasOpen("court_jury")) {
            player.dialogueOption(4)
            advance(player)
        }
    }

    private fun advance(player: Player, times: Int = 6) {
        repeat(times) {
            tick()
            if (player.dialogue != null) {
                player.skipDialogues()
            }
        }
    }
}

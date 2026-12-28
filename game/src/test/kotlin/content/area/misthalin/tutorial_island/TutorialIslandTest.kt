package content.area.misthalin.tutorial_island

import WorldTest
import content.entity.player.modal.GameFrame
import content.entity.player.modal.Tab
import dialogueOption
import interfaceOption
import itemOnItem
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

class TutorialIslandTest : WorldTest() {

    private val guideRoom = Tile(3096, 3107)

    /** Skips the character design step so tests start on the island itself. */
    private fun Player.startTutorial(stage: Int) {
        set("tutorial_stage", stage)
        set("tutorial_designed", true)
    }

    @Test
    fun `Players outside the tutorial are unaffected`() {
        val player = createPlayer(guideRoom)

        assertFalse(player.inTutorial)
        assertEquals(-1, player.tutorialStage)
        for (component in GameFrame.components) {
            assertTrue(TutorialIsland.unlockedTab(player, component), "$component should be unlocked")
        }
    }

    @Test
    fun `Stage only advances from the stage before it`() {
        val player = createPlayer(guideRoom) { it.startTutorial(5) }

        player.advanceTutorial(3)
        assertEquals(5, player.tutorialStage)

        player.advanceTutorial(5)
        assertEquals(6, player.tutorialStage)
    }

    @Test
    fun `Tabs unlock as the stage advances`() {
        val player = createPlayer(guideRoom) { it.startTutorial(0) }

        assertFalse(TutorialIsland.unlockedTab(player, "options"))
        assertFalse(TutorialIsland.unlockedTab(player, "inventory"))
        assertTrue(TutorialIsland.unlockedTab(player, "chat_box"))

        player["tutorial_stage"] = 5
        assertTrue(TutorialIsland.unlockedTab(player, "options"))
        assertTrue(TutorialIsland.unlockedTab(player, "inventory"))
        assertFalse(TutorialIsland.unlockedTab(player, "prayer_list"))
    }

    @Test
    fun `Every orb is present from the first stage`() {
        val player = createPlayer(guideRoom) { it.startTutorial(0) }

        for (orb in listOf("health_orb", "prayer_orb", "energy_orb", "summoning_orb")) {
            assertTrue(TutorialIsland.unlockedTab(player, orb), "$orb should be open from the start")
        }
        assertFalse(TutorialIsland.unlockedTab(player, "prayer_list"), "sidebar tabs are still revealed in order")
    }

    @Test
    fun `Tasks cannot be completed on the island`() {
        val player = createPlayer(guideRoom) { it.startTutorial(0) }

        player["king_conifer_task"] = true
        tick()

        assertFalse(player["king_conifer_task", false], "the task should have been rolled back")
    }

    @Test
    fun `Talking to the guide advances the first stage`() {
        val previous = settings.getProperty("world.start.tutorial.skippable", "false")
        settings.setProperty("world.start.tutorial.skippable", "false")
        try {
            val player = createPlayer(Tile(3095, 3107)) { it.startTutorial(0) }
            val guide = createNPC("runescape_guide", Tile(3094, 3107))

            player.npcOption(guide, "Talk-to")
            tick(3)
            player.skipDialogues()

            assertEquals(1, player.tutorialStage)
        } finally {
            settings.setProperty("world.start.tutorial.skippable", previous)
        }
    }

    @Test
    fun `Guide room door stays shut until the guide says so`() {
        val player = createPlayer(Tile(3097, 3107)) { it.startTutorial(0) }
        val door = createObject("door_87_closed", Tile(3098, 3107))

        player.objectOption(door, "Open")
        tick()
        assertEquals(0, player.tutorialStage)

        player["tutorial_stage"] = 3
        player.objectOption(door, "Open")
        tick()
        assertEquals(4, player.tutorialStage)
    }

    @Test
    fun `Survival expert hands over the woodcutting kit once`() {
        val player = createPlayer(Tile(3104, 3095)) { it.startTutorial(4) }
        val expert = createNPC("survival_expert", Tile(3103, 3095))

        player.npcOption(expert, "Talk-to")
        tick(3)
        player.skipDialogues()

        assertEquals(5, player.tutorialStage)
        assertTrue(player.inventory.contains("bronze_hatchet"))
        assertTrue(player.inventory.contains("tinderbox"))
    }

    @Test
    fun `Lighting a fire completes the firemaking section`() {
        val player = createPlayer(Tile(3101, 3095)) { it.startTutorial(6) }
        player.inventory.add("tinderbox")

        player.inventory.add("logs")
        tick()
        assertEquals(7, player.tutorialStage)

        player.itemOnItem("tinderbox", "logs")
        tickIf { player.experience.get(Skill.Firemaking) == 0.0 }
        assertEquals(8, player.tutorialStage)

        player.interfaceOption("toplevel", "stats", "Stats")
        tick()
        assertEquals(9, player.tutorialStage)
    }

    @Test
    fun `Unchanged experience doesn't complete the firemaking stage`() {
        val player = createPlayer(guideRoom) { it.startTutorial(7) }

        player.experience.update(Skill.Firemaking)

        assertEquals(7, player.tutorialStage)
    }

    @Test
    fun `Leaving the island grants the starter kit and clears tutorial state`() {
        settings.setProperty("world.start.tutorial.skippable", "true")
        val player = createPlayer(Tile(3094, 3106)) { it.startTutorial(0) }
        val guide = createNPC("runescape_guide", Tile(3094, 3107))

        player.npcOption(guide, "Talk-to")
        tick(1)
        player.skipDialogues()
        player.dialogueOption(2) // Skip
        player.skipDialogues()
        tick(1)

        assertFalse(player.inTutorial)
        assertTrue(player["tutorial_complete", false])
        // `Introduction` keys off `creation`, so leaving must stamp it or the starter kit
        // would be handed out a second time on the next login.
        assertTrue(player["creation", 0L] > 0L)
        for (component in GameFrame.components) {
            assertTrue(TutorialIsland.unlockedTab(player, component), "$component should be unlocked")
        }
    }

    @Test
    fun `Progress keeps updating after the overlay is already open`() {
        val player = createPlayer(guideRoom) { it.startTutorial(0) }

        TutorialIsland.refresh(player)
        assertTrue(player.hasOpen("tutorial_overlay"))
        assertTrue(player.hasOpen("tutorial_text"))

        // `open` returns false for an already-open interface, so a render that guards on it
        // would silently stop updating here.
        player["tutorial_stage"] = 40
        TutorialIsland.refresh(player)

        // round(40 / 68 * 20) = 12 segments, and the varp is one more than the segment count.
        assertEquals(13, player["tutorial_progress", -1])
    }

    @Test
    fun `Burning the bread still finishes the cooking stage`() {
        val player = createPlayer(Tile(3076, 3081)) { it.startTutorial(17) }

        player.inventory.add("burnt_bread")
        tick()

        assertEquals(18, player.tutorialStage)
    }

    @Test
    fun `The chef replaces ingredients lost to a burnt loaf`() {
        val player = createPlayer(Tile(3075, 3086)) { it.startTutorial(17) }
        val chef = createNPC("master_chef", Tile(3075, 3085))

        player.npcOption(chef, "Talk-to")
        tick(3)
        player.skipDialogues()

        assertTrue(player.inventory.contains("pot_of_flour"))
        assertTrue(player.inventory.contains("bucket_of_water"))
        assertEquals(17, player.tutorialStage)
    }

    @TestFactory
    fun `Every stage row is renderable`(): List<DynamicTest> = (0 until TutorialIsland.stages).map { stage ->
        DynamicTest.dynamicTest("stage $stage") {
            val row = TutorialIsland.row(stage)
            assertTrue(row != null, "missing row for stage $stage")
            val lines = row!!.stringListOrNull("lines") ?: emptyList()
            assertTrue(lines.size <= 6, "stage $stage has ${lines.size} lines, the box fits 6")
            val flash = row.stringOrNull("flash")
            if (flash != null) {
                assertTrue(flash == "RunOrb" || Tab.entries.any { it.name == flash }, "unknown flash target $flash")
            }
            val unlock = row.stringOrNull("unlock")
            if (unlock != null) {
                assertTrue(GameFrame.components.contains(unlock), "unknown unlock target $unlock")
            }
            val npc = row.stringOrNull("hint_npc")
            if (npc != null) {
                assertTrue(NPCDefinitions.ids.containsKey(npc), "unknown hint npc $npc")
            }
        }
    }

    @Test
    fun `Stage table covers every stage index`() {
        val rows = Tables.get("tutorial_island").rows()
        assertEquals(rows.size, TutorialIsland.stages)
        for (stage in 0 until TutorialIsland.stages) {
            assertTrue(TutorialIsland.row(stage) != null, "missing stage $stage")
        }
    }
}

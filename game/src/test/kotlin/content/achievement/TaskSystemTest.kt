package content.achievement

import WorldTest
import content.entity.world.music.MusicTracks
import interfaceOption
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import itemOption
import objectOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.variable.PlayerVariables
import world.gregs.voidps.engine.data.definition.StructDefinitions
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.login.protocol.encode.sendVarc
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TaskSystemTest : WorldTest() {

    @Test
    fun `Boolean task value is migrated on spawn without re-completing`() {
        val player = createPlayer(Tile(3221, 3218))
        player.variables.data["introducing_explorer_jack_task"] = true

        Spawn.player(player)
        tick(1)

        assertEquals("completed", player["introducing_explorer_jack_task", ""])
        assertEquals(0, player["task_progress_overall", 0])
    }

    @Test
    fun `Explorer jack task doesn't count towards the overall total`() {
        val player = createPlayer(Tile(3221, 3218))

        player["introducing_explorer_jack_task"] = "completed"
        assertEquals(0, player["task_progress_overall", 0])

        player["master_of_all_i_survey_task"] = true
        assertEquals(1, player["task_progress_overall", 0])

        Spawn.player(player)
        assertEquals(1, player["task_progress_overall", 0])
    }

    @Test
    fun `Logging in outside lumbridge and draynor shows the activities task area`() {
        val player = createPlayer(Tile(2643, 2677))

        assertEquals("dnd_activities", player["task_area", ""])
        assertEquals(true, player["task_progress_total", -1] > 0)
    }

    @Test
    fun `Logging in inside lumbridge shows the lumbridge task area`() {
        val player = createPlayer(Tile(3221, 3218))

        assertEquals("lumbridge_draynor", player["task_area", ""])
    }

    @Test
    fun `Unfinished tutorial quest is completed on spawn`() {
        for (value in listOf("started", "incomplete")) {
            val player = createPlayer(Tile(3221, 3218)) { it.variables.data["unstable_foundations"] = value }

            assertEquals("completed", player["unstable_foundations", ""])
        }
    }

    @Test
    fun `Players on tutorial island haven't finished the tutorial quest`() {
        val player = createPlayer(Tile(3095, 3107)) {
            it["tutorial_stage"] = 0
            it["tutorial_designed"] = true
        }

        assertEquals("unstarted", player["unstable_foundations", "unstarted"])
    }

    @Test
    fun `Explorer jack is pinned until spoken to`() {
        val player = createPlayer(Tile(3221, 3218))
        assertEquals(3520, player["task_pinned", -1])

        val introduced = createPlayer(Tile(3221, 3218)) { it["introducing_explorer_jack_task"] = "completed" }
        assertNotEquals(3520, introduced["task_pinned", -1])
    }

    @Test
    fun `Zero completed tasks is sent on login`() {
        val client: Client = mockk(relaxed = true)
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.VarcEncoderKt")
        try {
            createPlayer { (it.variables as PlayerVariables).client = client }

            verify(atLeast = 1) { client.sendVarc(1424, 0) }
        } finally {
            unmockkStatic("world.gregs.voidps.network.login.protocol.encode.VarcEncoderKt")
        }
    }

    @Test
    fun `Finished explorer jack task can be dismissed after logging back in`() {
        val player = createPlayer(Tile(3221, 3218)) {
            it["introducing_explorer_jack_task"] = "completed"
            it["task_pinned"] = 3520
            it["task_pin_slot"] = 1
        }
        assertEquals(3520, player["task_slot_1", -1])

        player.interfaceOption("task_system", "ok", "OK")

        assertEquals(-1, player["task_pinned", -1])
        assertEquals(0, player["task_pin_slot", 0])
        assertNotEquals(3520, player["task_slot_1", -1])
    }

    @Test
    fun `Finished pinned task can be dismissed after logging back in`() {
        val player = createPlayer(Tile(3221, 3218)) {
            it["introducing_explorer_jack_task"] = "completed"
            it["master_of_all_i_survey_task"] = true
            it["task_pinned"] = 64
            it["task_pin_slot"] = 5
        }
        assertEquals(64, player["task_slot_5", -1])

        player.interfaceOption("task_system", "ok", "OK")

        assertEquals(-1, player["task_pinned", -1])
        assertEquals(0, player["task_pin_slot", 0])
        assertNotEquals(64, player["task_slot_5", -1])
    }

    @Test
    fun `Dismissing unrelated completed task details doesn't remove pinned task`() {
        val player = createPlayer(Tile(3207, 3224, 2))
        player["unstable_foundations"] = "completed"

        player.interfaceOption("task_system", "task_6", "Pin/Unpin Task")

        assertEquals(65, player["task_pinned", -1])
        assertEquals(6, player["task_pin_slot", 0])

        // Complete an unrelated task
        val ladder = GameObjects.find(Tile(3207, 3223, 2), "lumbridge_castle_ladder")
        player.objectOption(ladder, "Climb-up")
        tick(4)
        player.interfaceOption("task_popup", "details", "Details")
        player.interfaceOption("task_system", "ok", "OK")

        assertEquals(65, player["task_pinned", -1])
        assertEquals(6, player["task_pin_slot", 0])
    }

    @Test
    fun `Dismissing the completed task details removes the pinned task`() {
        val player = createPlayer(Tile(3207, 3224, 2))
        player["unstable_foundations"] = "completed"

        player.interfaceOption("task_system", "task_5", "Pin/Unpin Task")

        assertEquals(64, player["task_pinned", -1])
        assertEquals(5, player["task_pin_slot", 0])

        val ladder = GameObjects.find(Tile(3207, 3223, 2), "lumbridge_castle_ladder")
        player.objectOption(ladder, "Climb-up")
        tick(4)
        player.interfaceOption("task_popup", "details", "Details")
        player.interfaceOption("task_system", "ok", "OK")

        assertEquals(-1, player["task_pinned", -1])
        assertEquals(0, player["task_pin_slot", 0])
    }

    @Test
    fun `Dismissing the task summary removes the pinned task`() {
        val player = createPlayer(Tile(3207, 3224, 2))
        player["unstable_foundations"] = "completed"

        player.interfaceOption("task_system", "task_5", "Pin/Unpin Task")

        assertEquals(64, player["task_pinned", -1])
        assertEquals(5, player["task_pin_slot", 0])

        val ladder = GameObjects.find(Tile(3207, 3223, 2), "lumbridge_castle_ladder")
        player.objectOption(ladder, "Climb-up")
        tick(4)
        player.interfaceOption("task_system", "task_5", "Select Task")
        player.interfaceOption("task_system", "ok", "OK")

        assertEquals(-1, player["task_pinned", -1])
        assertEquals(0, player["task_pin_slot", 0])
    }

    @Test
    fun `Dismissing different task details after pinned doesn't remove pinned task`() {
        val player = createPlayer(Tile(3207, 3224, 2))
        player["unstable_foundations"] = "completed"

        player.interfaceOption("task_system", "task_5", "Pin/Unpin Task")

        assertEquals(64, player["task_pinned", -1])
        assertEquals(5, player["task_pin_slot", 0])

        // Complete the task
        val ladder = GameObjects.find(Tile(3207, 3223, 2), "lumbridge_castle_ladder")
        player.objectOption(ladder, "Climb-up")
        tick(4)
        player.tele(3205, 3228, 0)
        tick()
        // Complete a different task
        player.inventory.add("bronze_dagger")
        player.itemOption("Wield", "bronze_dagger")
        // Dismiss
        player.interfaceOption("task_popup", "details", "Details")
        player.interfaceOption("task_system", "ok", "OK")

        assertEquals(64, player["task_pinned", -1])
        assertEquals(5, player["task_pin_slot", 0])
    }

    @Test
    fun `Each area shows its own tasks`() {
        val areas = mapOf(
            Tile(3212, 3424) to "varrock",
            Tile(2965, 3380) to "falador",
            Tile(3029, 3217) to "falador",
            Tile(2725, 3485) to "seers_village",
            Tile(2662, 3305) to "ardougne",
            Tile(2918, 3176) to "karamja",
            Tile(2760, 3178) to "karamja",
            Tile(2660, 3660) to "fremennik",
            Tile(2340, 3805) to "fremennik",
        )
        val player = createPlayer(Tile(3221, 3218))
        for ((tile, area) in areas) {
            player.tele(tile)
            tick()
            assertEquals(area, player["task_area", ""], "Expected $area at $tile")
        }
    }

    @Test
    fun `Tasks with an unfinished quest requirement aren't suggested`() {
        val player = createPlayer(Tile(3221, 3218))
        val definition = StructDefinitions.get("a_grave_consideration_task")

        assertFalse(Tasks.hasRequirements(player, definition, 61))
        player["the_restless_ghost"] = "completed"
        assertTrue(Tasks.hasRequirements(player, definition, 61))
    }

    @Test
    fun `Tasks with an unmet special requirement aren't suggested`() {
        val player = createPlayer(Tile(3221, 3218))
        val definition = StructDefinitions.get("dial_v_for_varrock_task")

        assertFalse(Tasks.hasRequirements(player, definition, 294))
        player["fairy_rings_unlocked"] = true
        assertTrue(Tasks.hasRequirements(player, definition, 294))
    }

    @Test
    fun `Reaching enough tasks unlocks the music track`() {
        val player = createPlayer(Tile(3221, 3218))
        player["task_progress_overall"] = 349

        player["window_shopping_task"] = true

        assertTrue(player.containsVarbit("unlocked_music_${get<MusicTracks>().get("the_task_at_hand")!!.index!! / 32}", "the_task_at_hand"))
    }

    @Test
    fun `Every skipped task exists`() {
        for (task in Tasks.missing) {
            assertNotNull(VariableDefinitions.get(task), task)
        }
    }
}

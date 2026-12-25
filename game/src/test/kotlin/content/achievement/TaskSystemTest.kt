package content.achievement

import WorldTest
import interfaceOption
import itemOption
import objectOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals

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
    fun `Legacy incomplete quest value is migrated on spawn`() {
        val player = createPlayer(Tile(3221, 3218))
        player.variables.data["unstable_foundations"] = "incomplete"

        Spawn.player(player)
        tick(1)

        assertEquals("started", player["unstable_foundations", ""])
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
}

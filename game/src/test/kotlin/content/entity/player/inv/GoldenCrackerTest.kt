package content.entity.player.inv

import WorldTest
import containsMessage
import io.mockk.*
import itemOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.definition.AnimationDefinitions
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.entity.character.mode.interact.ItemOnPlayerInteract
import world.gregs.voidps.engine.entity.character.player.PlayerRights
import world.gregs.voidps.engine.entity.character.player.rights
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.restrict.ItemRestrictionRule
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GoldenCrackerTest : WorldTest() {

    @Test
    fun `Info opens the Golden Joystick award interface`() {
        val player = createPlayer()
        player.inventory.add("golden_cracker")
        val interfaces = spyk(player.interfaces)
        player.interfaces = interfaces
        val text = mutableListOf<String>()
        every { interfaces.sendText(any(), any(), capture(text)) } answers { callOriginal() }

        player.itemOption("Info", "golden_cracker")
        tick()

        assertTrue(player.interfaces.contains("golden_joystick"))
        assertEquals(17, InterfaceDefinitions.getComponentId("golden_joystick", "description"))
        assertTrue(text.any { it.contains("use this cracker on another player and see what you get!") })
    }

    @Test
    fun `Golden hammer Info opens the Golden Joystick award interface`() {
        val player = createPlayer()
        player.inventory.add("golden_hammer")
        val interfaces = spyk(player.interfaces)
        player.interfaces = interfaces
        val text = mutableListOf<String>()
        every { interfaces.sendText(any(), any(), capture(text)) } answers { callOriginal() }

        player.itemOption("Info", "golden_hammer")
        tick()

        assertTrue(player.interfaces.contains("golden_joystick"))
        assertEquals(17, InterfaceDefinitions.getComponentId("golden_joystick", "description"))
        assertTrue(text.any { it.contains("equip this golden hammer and see what it can do!") })
    }

    @Test
    fun `Using the cracker awards the hammer to the user`() {
        val user = createPlayer(Tile(3221, 3218), "cracker_user")
        val target = createPlayer(Tile(3221, 3218), "cracker_target")
        user.inventory.add("golden_cracker")
        val slot = user.inventory.indexOf("golden_cracker")

        user.mode = ItemOnPlayerInteract(target, "golden_cracker", Item("golden_cracker"), slot, user)
        tick()

        assertFalse(user.inventory.contains("golden_cracker"))
        assertEquals(1, user.inventory.count("golden_hammer"))
        assertFalse(target.inventory.contains("golden_hammer"))
        assertEquals(AnimationDefinitions.get("golden_cracker_pull").id, user.visuals.animation.force)
        assertEquals(AnimationDefinitions.get("golden_cracker_pull_target").id, target.visuals.animation.force)
        assertTrue(target.containsMessage("You pull a golden cracker...and cracker_user receives the prize!"))
    }

    @Test
    fun `Using the cracker makes both players face each other`() {
        val user = createPlayer(Tile(3221, 3218), "facing_cracker_user")
        val target = createPlayer(Tile(3222, 3218), "facing_cracker_target")
        user.face(Direction.WEST)
        target.face(Direction.EAST)
        user.inventory.add("golden_cracker")
        val slot = user.inventory.indexOf("golden_cracker")

        user.mode = ItemOnPlayerInteract(target, "golden_cracker", Item("golden_cracker"), slot, user)
        tick()

        assertEquals(target.tile.x, user.visuals.face.targetX)
        assertEquals(target.tile.y, user.visuals.face.targetY)
        assertEquals(user.tile.x, target.visuals.face.targetX)
        assertEquals(user.tile.y, target.visuals.face.targetY)
    }

    @Test
    fun `Golden cracker flash is applied to the target`() {
        val user = createPlayer(Tile(3222, 3218), "flash_cracker_user")
        val target = createPlayer(Tile(3221, 3218), "flash_cracker_target")
        user.inventory.add("golden_cracker")
        val slot = user.inventory.indexOf("golden_cracker")

        user.mode = ItemOnPlayerInteract(target, "golden_cracker", Item("golden_cracker"), slot, user)
        tick()

        assertEquals(2952, target.visuals.secondaryGraphic.id)
        assertEquals(1, target.visuals.secondaryGraphic.delay)
        assertEquals(30, target.visuals.secondaryGraphic.height)
    }

    @Test
    fun `A missing cracker does not award a hammer`() {
        val user = createPlayer(Tile(3221, 3218), "missing_cracker_user")
        val target = createPlayer(Tile(3221, 3218), "missing_cracker_target")

        user.mode = ItemOnPlayerInteract(target, "golden_cracker", Item("golden_cracker"), 0, user)
        tick()

        assertFalse(user.inventory.contains("golden_hammer"))
        assertFalse(target.inventory.contains("golden_hammer"))
        assertTrue(user.containsMessage("Nothing interesting happens."))
    }

    @Test
    fun `A failed reward transaction does not consume the cracker`() {
        val user = createPlayer(Tile(3221, 3218), "failed_reward_user")
        val target = createPlayer(Tile(3221, 3218), "failed_reward_target")
        user.inventory.add("golden_cracker")
        val slot = user.inventory.indexOf("golden_cracker")
        user.inventory.itemRule = object : ItemRestrictionRule {
            override fun restricted(id: String) = id == "golden_hammer"
        }

        user.mode = ItemOnPlayerInteract(target, "golden_cracker", Item("golden_cracker"), slot, user)
        tick()

        assertTrue(user.inventory.contains("golden_cracker"))
        assertFalse(user.inventory.contains("golden_hammer"))
        assertTrue(user.containsMessage("Nothing interesting happens."))
    }

    @Test
    fun `Using the cracker on staff does not consume it`() {
        listOf(PlayerRights.Mod, PlayerRights.Admin).forEach { staffRights ->
            val user = createPlayer(Tile(3221, 3218), "staff_guard_user_$staffRights")
            val target = createPlayer(Tile(3221, 3218), "staff_guard_target_$staffRights")
            target.rights = staffRights
            user.inventory.add("golden_cracker")
            val slot = user.inventory.indexOf("golden_cracker")

            user.mode = ItemOnPlayerInteract(target, "golden_cracker", Item("golden_cracker"), slot, user)
            tick()

            assertTrue(user.inventory.contains("golden_cracker"))
            assertFalse(user.inventory.contains("golden_hammer"))
            assertTrue(user.containsMessage("Sorry, but you can't do that to Staff Mods."))
        }
    }
}

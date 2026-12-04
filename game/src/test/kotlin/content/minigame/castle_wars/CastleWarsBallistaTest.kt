package content.minigame.castle_wars

import WorldTest
import containsMessage
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

internal class CastleWarsBallistaTest : WorldTest() {

    private val platform = Tile(2409, 3087)

    private fun operator(team: String = "saradomin"): Player {
        // Spawning inside the arena without a team sends players back to the lobby, so walk in once equipped
        val player = createPlayer(Areas["castle_wars_teleport"].random())
        player.equipment.set(EquipSlot.Cape.index, "${team}_team_cape")
        player.tele(platform.add(-1, 0))
        return player
    }

    private fun Player.addParts() {
        for (part in listOf("ballista_base", "ballista_bolt_stack", "ballista_bow", "ballista_chamber")) {
            inventory.add(part)
        }
    }

    @Test
    fun `Setting up on a platform consumes the parts and spawns the team's ballista`() {
        val player = operator()
        player.addParts()
        val platformObject = createObject("castle_wars_ballista_dummy", platform)

        player.objectOption(platformObject, "Setup")
        tick(2)

        assertNotNull(NPCs.at(platform).firstOrNull { it.id == "castle_wars_ballista_saradomin" })
        assertEquals(0, player.inventory.count("ballista_base"))
        assertEquals(0, player.inventory.count("ballista_chamber"))
    }

    @Test
    fun `Can't set up without all of the parts`() {
        val player = operator()
        player.inventory.add("ballista_base")

        player.objectOption(createObject("castle_wars_ballista_dummy", platform), "Setup")
        tick(2)

        assertNull(NPCs.at(platform).firstOrNull { it.id.startsWith("castle_wars_ballista_") })
        assertEquals(1, player.inventory.count("ballista_base"))
    }

    @Test
    fun `Can't set up a ballista without a team`() {
        val player = createPlayer(platform.add(-1, 0))
        player.addParts()

        player.objectOption(createObject("castle_wars_ballista_dummy", platform), "Setup")
        tick(2)

        assertNull(NPCs.at(platform).firstOrNull { it.id.startsWith("castle_wars_ballista_") })
    }

    @Test
    fun `Loading ammo and checking it`() {
        val player = operator()
        val ballista = createNPC("castle_wars_ballista_saradomin", platform)
        player.inventory.add("ballista_ammo", 10)

        player.npcOption(ballista, "Load")
        tick(2)
        player.npcOption(ballista, "Check-ammo")
        tick(2)

        assertEquals(0, player.inventory.count("ballista_ammo"))
        assertEquals(10, ballista["ballista_ammo", 0])
        assertTrue(player.containsMessage("10 ammo"))
    }

    @Test
    fun `Rotating turns the ballista`() {
        val player = operator()
        val ballista = createNPC("castle_wars_ballista_saradomin", platform)

        player.npcOption(ballista, "Rotate")
        tick(2)

        assertEquals(1, ballista["ballista_direction", 0])
    }

    @Test
    fun `Firing destroys the first enemy barricade in line and uses ammo`() {
        val player = operator()
        val ballista = createNPC("castle_wars_ballista_saradomin", platform)
        ballista["ballista_owner"] = player.accountName
        ballista["ballista_ammo"] = 5
        // Facing north from the platform's north edge
        val barricade = createNPC("castle_wars_barricade_zamorak", platform.add(0, 5))
        val friendly = createNPC("castle_wars_barricade_saradomin", platform.add(0, 3))

        player.npcOption(ballista, "Attack")
        tick(5)

        assertFalse(NPCs.indexed(barricade.index) != null)
        assertTrue(NPCs.indexed(friendly.index) != null)
        assertEquals(4, ballista["ballista_ammo", 0])
    }

    @Test
    fun `Can't fire a ballista you don't own`() {
        val player = operator()
        val ballista = createNPC("castle_wars_ballista_saradomin", platform)
        ballista["ballista_owner"] = "someone_else"
        ballista["ballista_ammo"] = 5
        val barricade = createNPC("castle_wars_barricade_zamorak", platform.add(0, 5))

        player.npcOption(ballista, "Attack")
        tick(5)

        assertTrue(NPCs.indexed(barricade.index) != null)
        assertEquals(5, ballista["ballista_ammo", 0])
        assertTrue(player.containsMessage("Only the player who set up"))
    }

    @Test
    fun `Can't fire without ammo`() {
        val player = operator()
        val ballista = createNPC("castle_wars_ballista_saradomin", platform)
        ballista["ballista_owner"] = player.accountName
        val barricade = createNPC("castle_wars_barricade_zamorak", platform.add(0, 5))

        player.npcOption(ballista, "Attack")
        tick(5)

        assertTrue(NPCs.indexed(barricade.index) != null)
        assertTrue(player.containsMessage("no ammo"))
    }

    @Test
    fun `Removing returns the parts and ammo`() {
        val player = operator()
        val ballista = createNPC("castle_wars_ballista_saradomin", platform)
        ballista["ballista_ammo"] = 7

        player.npcOption(ballista, "Remove")
        tick(2)

        assertEquals(1, player.inventory.count("ballista_bow"))
        assertEquals(7, player.inventory.count("ballista_ammo"))
        assertNull(NPCs.at(platform).firstOrNull { it.id.startsWith("castle_wars_ballista_") })
    }

    @Test
    fun `Returning all gives set up ballistas and their ammo back to their owner`() {
        val player = operator()
        val ballista = createNPC("castle_wars_ballista_saradomin", platform)
        ballista["ballista_owner"] = player.accountName
        ballista["ballista_ammo"] = 7

        CastleWarsBallista.returnAll()
        tick()

        assertEquals(1, player.inventory.count("ballista_base"))
        assertEquals(1, player.inventory.count("ballista_bolt_stack"))
        assertEquals(1, player.inventory.count("ballista_bow"))
        assertEquals(1, player.inventory.count("ballista_chamber"))
        assertEquals(7, player.inventory.count("ballista_ammo"))
        assertNull(NPCs.at(platform).firstOrNull { it.id.startsWith("castle_wars_ballista_") })
    }

    @Test
    fun `Can't operate the other team's ballista`() {
        val player = operator("zamorak")
        val ballista = createNPC("castle_wars_ballista_saradomin", platform)

        player.npcOption(ballista, "Rotate")
        tick(2)

        assertEquals(0, ballista["ballista_direction", 0])
    }
}

package content.minigame.great_orb_project

import WorldTest
import containsMessage
import dialogueContinue
import dialogueOption
import interfaceOption
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.rsmod.game.pathfinder.StepValidator
import org.rsmod.game.pathfinder.collision.CollisionStrategies
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.data.definition.AnimationDefinitions
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.canFit
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.login.protocol.encode.animateInterface
import world.gregs.voidps.network.login.protocol.encode.interfaceText
import world.gregs.voidps.network.login.protocol.encode.interfaceVisibility
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class GreatOrbProjectTest : WorldTest() {

    private val altar = Tile(2843, 4833)
    private val arrival = Tile(2841, 4829)
    private lateinit var yellow: List<Player>
    private lateinit var green: List<Player>

    @BeforeEach
    fun setup() {
        setRandom(Random(1))
        createNPC("wizard_elriss", Tile(1692, 5465, 2))
        val teams = List(2) { joined("yellow", it) to joined("green", it) }
        yellow = teams.map { it.first }
        green = teams.map { it.second }
    }

    @Test
    fun `Joining gives a hat, wands and overlay`() {
        val player = yellow.first()
        assertEquals("runecrafter_hat_the_great_orb_project_yellow", player.equipped(EquipSlot.Hat).id)
        assertEquals("yellow_attractor", player.equipped(EquipSlot.Weapon).id)
        assertTrue(player.inventory.contains("yellow_repeller"))
        assertTrue(player.inventory.contains("yellow_barrier_generator"))
        assertEquals("attractor", player["gop_wand", ""])
        assertEquals("yellow", player["gop_team", ""])
        assertEquals(1000, player["gop_activity", 0])
        assertTrue(player.interfaces.contains("rc_guild_overlay"))
        assertFalse(player["gop_playing", false])
    }

    @Test
    fun `Portal opens once teams are ready and pulls through anyone left behind`() {
        tick(99)
        assertNull(portal())
        tickIf { portal() == null }
        val player = yellow.first()
        assertTrue(player["gop_playing", false])
        tick(2)
        assertTrue(player.dialogue!!.startsWith("dialogue_npc_chat"))
        player.npcOption(portal()!!, "Enter")
        tickIf { player.tile.region != altar.region }
        assertEquals(arrival, player.tile)
        assertTrue(player.containsMessage("You enter the portal."))
        assertNotNull(portal())
        assertEquals("yellow", player["gop_team", ""])
        tick(80)
        assertNull(portal())
        assertTrue(green.first().containsMessage("You are pulled through the portal."))
        assertEquals(altar.region, green.first().tile.region)
        assertFalse(player.containsMessage("You are pulled through the portal."))
    }

    @Test
    fun `Leaving the lobby stops the countdown without a penalty`() {
        tick(10)
        green.first().clear("gop_team")
        tick(120)
        assertNull(portal())
        assertFalse(green.first().hasClock("gop_penalty", epochSeconds()))
        assertEquals("", green.first()["gop_team", ""])
        assertFalse(green.first().interfaces.contains("rc_guild_overlay"))
        assertFalse(green.first().inventory.contains("green_repeller"))
        assertTrue(green.first().equipped(EquipSlot.Hat).isEmpty())
    }

    @Test
    fun `Three orbs of each colour appear away from the altar`() {
        startRound()
        val orbs = orbs("yellow_orb") + orbs("green_orb")
        assertEquals(3, orbs("yellow_orb").size)
        assertEquals(3, orbs("green_orb").size)
        assertTrue(orbs.all { it.tile.distanceTo(altar, 3, 3) >= 3 })
        val tiles = orbs.map { it.tile }
        tick(10)
        assertEquals(tiles, orbs.map { it.tile })
    }

    @Test
    fun `Attracting keeps pulling an orb of the same colour until beside the player`() {
        startRound()
        val player = yellow.first()
        val orb = place("yellow_orb", Tile(2838, 4830))
        player.tele(Tile(2838, 4836))
        tick()
        player["gop_activity"] = 500
        player.npcOption(orb, "Attract")
        tick(8)
        assertEquals(Tile(2838, 4836), player.tile)
        assertEquals(Tile(2838, 4835), orb.tile)
        assertTrue(player["gop_activity", 0] > 500)
        assertTrue(player["gop_contributed_air", false])
    }

    @Test
    fun `Repelling pushes an opposing orb once per click`() {
        startRound()
        val player = yellow.first()
        val orb = place("green_orb", Tile(2838, 4832))
        player.tele(Tile(2838, 4830))
        tick()
        player["gop_activity"] = 500
        player["gop_wand"] = "repeller"
        player.npcOption(orb, "Repel")
        tick(8)
        assertEquals(Tile(2838, 4834), orb.tile)
    }

    @TestFactory
    fun `Orbs move faster with a higher Runecrafting level`(): List<DynamicTest> {
        startRound()
        return listOf(50 to 2, 65 to 2, 66 to 3, 82 to 3, 83 to 4, 99 to 4).map { (level, tiles) ->
            DynamicTest.dynamicTest("Level $level") {
                keepActive()
                val player = yellow.first()
                player.levels.set(Skill.Runecrafting, level)
                player["gop_wand"] = "repeller"
                val opposing = place("green_orb", Tile(2838, 4831))
                player.tele(Tile(2838, 4830))
                tick()
                player.npcOption(opposing, "Repel")
                tick(6)
                assertEquals(Tile(2838, 4831 + tiles), opposing.tile)
                player["gop_wand"] = "attractor"
                val own = place("yellow_orb", Tile(2839, 4830))
                player.tele(Tile(2839, 4838))
                tick()
                player.npcOption(own, "Attract")
                tickIf(10) { own.tile.y == 4830 }
                val start = own.tile.y
                tick(2)
                assertEquals(tiles, own.tile.y - start)
            }
        }
    }

    @Test
    fun `Orbs beside the altar are absorbed and replaced`() {
        startRound()
        val player = yellow.first()
        val orb = place("yellow_orb", Tile(2844, 4829))
        player.tele(Tile(2844, 4828))
        tick()
        player["gop_wand"] = "repeller"
        player.npcOption(orb, "Repel")
        tickIf(20) { NPCs.contains(orb) }
        val game = game(player)!!
        assertEquals(1, game.yellowScore)
        assertEquals(0, game.greenScore)
        assertEquals(3, orbs("yellow_orb").size)
    }

    @Test
    fun `Overlay shows the stage, clock and scores`() {
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        try {
            val player = yellow.first()
            val client: Client = mockk(relaxed = true)
            player.client = client
            tick(2)
            verify(exactly = 1) { client.interfaceText(component("text"), "Waiting for portal to open.") }
            verify { client.animateInterface(component("yellow_clock"), AnimationDefinitions.get("rcguild_timer_31").id) }
            startRound()
            verify(exactly = 1) { client.interfaceText(component("text"), "Waiting for orbs to appear.") }
            verify { client.interfaceVisibility(component("text_layer"), true) }
            verify(exactly = 1) { client.animateInterface(component("yellow_clock"), AnimationDefinitions.get("rcguild_timer_30sec_1").id) }
            val orb = place("green_orb", Tile(2844, 4830))
            player.tele(Tile(2844, 4828))
            tick()
            player["gop_wand"] = "repeller"
            player.npcOption(orb, "Repel")
            tickIf(20) { NPCs.contains(orb) }
            verify(exactly = 1) { client.interfaceText(component("green_team_score"), "1") }
        } finally {
            unmockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        }
    }

    @Test
    fun `Changing wand swaps it and carries on with the orb`() {
        startRound()
        val player = yellow.first()
        val orb = place("yellow_orb", Tile(2838, 4832))
        player.tele(Tile(2838, 4830))
        tick()
        player.npcOption(orb, "Change-wand")
        tick(5)
        assertEquals("yellow_repeller", player.equipped(EquipSlot.Weapon).id)
        assertTrue(player.inventory.contains("yellow_attractor"))
        assertEquals("repeller", player["gop_wand", ""])
        assertTrue(player.containsMessage("Swapping wands."))
        assertTrue(orb.tile.y > 4832)
    }

    @Test
    fun `Opposing orbs stop responding near the end of a round`() {
        startRound()
        tick(150)
        val player = yellow.first()
        val orb = place("green_orb", Tile(2838, 4832))
        player.tele(Tile(2838, 4830))
        tick()
        player["gop_wand"] = "repeller"
        player.npcOption(orb, "Repel")
        tick(3)
        assertTrue(player.containsMessage("The green orbs have stopped responding to yellow wands."))
        assertEquals(Tile(2838, 4832), orb.tile)
    }

    @Test
    fun `Barriers stop orbs and each player has one`() {
        startRound()
        val player = yellow.first()
        player.tele(Tile(2838, 4832))
        tick()
        player["gop_activity"] = 500
        player.itemOption("Make-barrier", "yellow_barrier_generator")
        tick(3)
        assertNotNull(GameObjects.findOrNull(Tile(2838, 4832), "gop_barrier_yellow"))
        assertTrue(player["gop_activity", 0] in 570..600)
        player.tele(Tile(2838, 4829))
        val orb = place("yellow_orb", Tile(2838, 4833))
        tick()
        player.npcOption(orb, "Attract")
        tick(5)
        assertEquals(Tile(2838, 4833), orb.tile)
        player.itemOption("Make-barrier", "yellow_barrier_generator")
        tick(3)
        assertNotNull(GameObjects.findOrNull(Tile(2838, 4829), "gop_barrier_yellow"))
        assertNull(GameObjects.findOrNull(Tile(2838, 4832), "gop_barrier_yellow"))
    }

    @Test
    fun `Barriers can't be made in the guild or beside the altar`() {
        val player = yellow.first()
        player.itemOption("Make-barrier", "yellow_barrier_generator")
        tick()
        assertTrue(player.containsMessage("You cannot create a barrier here."))
        startRound()
        player.tele(Tile(2842, 4832))
        tick()
        player.itemOption("Make-barrier", "yellow_barrier_generator")
        tick(4)
        assertTrue(player.containsMessage("You cannot create a barrier this close to the altar."))
        assertNull(GameObjects.getShape(Tile(2842, 4832), ObjectShape.CENTRE_PIECE_STRAIGHT))
    }

    @Test
    fun `A removed barrier doesn't make its owner remove a teammate's`() {
        startRound()
        val (first, second) = yellow
        val tile = Tile(2838, 4832)
        first.tele(tile)
        tick()
        first.itemOption("Make-barrier", "yellow_barrier_generator")
        tick(3)
        second.tele(tile.add(0, -1))
        tick()
        second.objectOption(GameObjects.find(tile, "gop_barrier_yellow"), "Destroy")
        tick(3)
        second.tele(tile)
        tick(5)
        second.itemOption("Make-barrier", "yellow_barrier_generator")
        tick(3)
        first.tele(Tile(2838, 4829))
        tick(5)
        first.itemOption("Make-barrier", "yellow_barrier_generator")
        tick(3)
        assertNotNull(GameObjects.findOrNull(tile, "gop_barrier_yellow"))
    }

    @Test
    fun `Barriers can't be made next to where the portal opens`() {
        startRound()
        val player = yellow.first()
        val tile = arrival.add(1, -1)
        player.tele(tile)
        tick()
        player.itemOption("Make-barrier", "yellow_barrier_generator")
        tick(3)
        assertTrue(player.containsMessage("You cannot create a barrier this close to the portal."))
        assertNull(GameObjects.getShape(tile, ObjectShape.CENTRE_PIECE_STRAIGHT))
    }

    @Test
    fun `Barriers can be passed through and removed`() {
        startRound()
        val player = yellow.first()
        player.tele(Tile(2838, 4832))
        tick()
        player.itemOption("Make-barrier", "yellow_barrier_generator")
        tick(3)
        val barrier = GameObjects.find(Tile(2838, 4832), "gop_barrier_yellow")
        val opponent = green.first()
        opponent.tele(Tile(2838, 4831))
        tick()
        opponent.objectOption(barrier, "Pass-through")
        tick(4)
        assertEquals(Tile(2838, 4833), opponent.tile)
        player.tele(Tile(2838, 4831))
        tick()
        player.objectOption(barrier, "Destroy")
        tick(3)
        assertTrue(player.containsMessage("You remove the barrier."))
        assertNull(GameObjects.findOrNull(Tile(2838, 4832), "gop_barrier_yellow"))
    }

    @Test
    fun `Inactive players are removed without a reward`() {
        startRound()
        val player = yellow.first()
        for (other in yellow.drop(1) + green) {
            other["gop_activity"] = 100_000
        }
        tick(130)
        assertTrue(player.containsMessage("Your activity bar is getting low!"))
        tick(50)
        assertTrue(player.tile in Areas["runecrafting_guild"])
        assertEquals("", player["gop_team", ""])
        assertEquals(0, player.inventory.count("runecrafting_guild_token"))
        assertFalse(player.hasClock("gop_penalty", epochSeconds()))
        assertTrue(green.first().containsMessage("You did not have enough players to continue the game."))
    }

    @Test
    fun `Winning a round gives essence and moves on to the next altar`() {
        startRound()
        val game = game(yellow.first())!!
        game.yellowScore = 5
        game.greenScore = 2
        tickIf(220) {
            keepActive()
            game.winners.isEmpty()
        }
        assertEquals(listOf("yellow"), game.winners)
        assertEquals(5, yellow.first().inventory.count("pure_essence"))
        assertEquals(1, green.first().inventory.count("pure_essence"))
        assertTrue(orbs("yellow_orb").isEmpty())
        tickIf(20) { game.portal == null }
        assertEquals("mind", game.current.rowId)
        yellow.first().npcOption(game.portal!!, "Enter")
        tick(15)
        assertEquals(Tile(2793, 4828), yellow.first().tile)
        tick(15)
        assertEquals(0, game.yellowScore)
        assertEquals(6, game.orbs.size)
        assertEquals("yellow", yellow.first()["gop_team", ""])
    }

    @Test
    fun `Ending early rewards tokens and penalises the player who left`() {
        startRound()
        val game = game(yellow.first())!!
        game.winners.add("yellow")
        for (player in yellow + green) {
            player["gop_contributed_air"] = true
        }
        val portal = GameObjects.find(Tile(2841, 4828), "air_altar_portal")
        green.first().objectOption(portal, "Enter")
        tickIf(20) { green.first().dialogue == null }
        green.first().dialogueContinue()
        tick()
        green.first().dialogueOption("line1")
        tick(2)
        assertTrue(green.first().hasClock("gop_penalty", epochSeconds()))
        assertEquals(0, green.first().inventory.count("runecrafting_guild_token"))
        // Altars which weren't reached are worth 10 each
        assertEquals(170, yellow.first().inventory.count("runecrafting_guild_token"))
        assertEquals(80, green.last().inventory.count("runecrafting_guild_token"))
        for (player in yellow + green) {
            assertTrue(player.tile in Areas["runecrafting_guild"])
            assertEquals("", player["gop_team", ""])
            assertEquals("none", player["gop_wand", "none"])
            assertFalse(player.inventory.contains("yellow_repeller"))
        }
        assertTrue(orbs("yellow_orb").isEmpty())
        tick(4)
        assertEquals("dialogue_npc_chat3", yellow.first().dialogue?.replace("_large", ""))
    }

    @Test
    fun `A full game visits every altar then rewards tokens`() {
        startRound()
        val game = game(yellow.first())!!
        tickIf(8 * 235 + 10) {
            if (game.inRound) {
                game.yellowScore = 3
                keepActive()
                yellow.first()["gop_contributed_${game.current.rowId}"] = true
            }
            game(yellow.first()) != null
        }
        assertEquals(8, game.winners.size)
        assertEquals(8 * 100 + 200, yellow.first().inventory.count("runecrafting_guild_token"))
        assertEquals(8 * 10 + 200, yellow.last().inventory.count("runecrafting_guild_token"))
        assertEquals(8 * 10, green.first().inventory.count("runecrafting_guild_token"))
        assertFalse(green.first().containsMessage("You did not have enough players"))
        assertTrue(yellow.first().tile in Areas["runecrafting_guild"])
    }

    @Test
    fun `Logging out leaves the game`() {
        startRound()
        val player = yellow.first()
        Despawn.player(player)
        assertNull(game(player))
        assertTrue(player.tile in Areas["runecrafting_guild"])
        assertTrue(player.hasClock("gop_penalty", epochSeconds()))
        assertNull(game(green.first()))
    }

    @Test
    fun `Emotes are blocked and runecrafting experience doubled during a game`() {
        startRound()
        val player = yellow.first()
        player.interfaceOption("emotes", "yes", "Yes")
        tick()
        assertTrue(player.containsMessage("You might miss out on the game if you start messing around."))
        player.inventory.add("pure_essence", 10)
        player.tele(Tile(2842, 4832))
        tick()
        val before = player.experience.get(Skill.Runecrafting)
        player.objectOption(GameObjects.find(altar, "air_altar"), "Craft-rune")
        tick(3)
        assertEquals(before + 100.0, player.experience.get(Skill.Runecrafting))
    }

    @TestFactory
    fun `Orbs only appear in reach of where players arrive`() = Tables.get("great_orb_project_altars").rows().map { row ->
        DynamicTest.dynamicTest(row.rowId) {
            val start = row.tile("arrival")
            val steps: StepValidator = get()
            assertTrue(steps.canFit(start, CollisionStrategies.Normal, 1, 0), "Arrival blocked")
            val visited = mutableSetOf(start)
            val queue = ArrayDeque(visited)
            while (queue.isNotEmpty()) {
                val tile = queue.removeFirst()
                for ((x, y) in listOf(0 to 1, 1 to 0, 0 to -1, -1 to 0)) {
                    val next = tile.add(x, y)
                    if (next !in visited && steps.canTravel(tile.level, tile.x, tile.y, x, y, 1, 0) && visited.add(next)) {
                        queue.add(next)
                    }
                }
            }
            val area = Areas["great_orb_project_${row.rowId}"]
            val open = area.toList().filter { steps.canFit(it, CollisionStrategies.Normal, 1, 0) }
            val away = open.filter { it.distanceTo(row.tile("altar"), 3, 3) >= 3 }
            assertTrue(away.size >= 20, "Only ${away.size} tiles for orbs")
            assertEquals(emptyList(), open.filter { it !in visited }, "Unreachable tiles")
            assertNotNull(GameObjects.findOrNull(row.tile("altar"), "${row.rowId}_altar"))
        }
    }

    private fun joined(team: String, index: Int): Player {
        val player = createPlayer(Tile(1696, 5466 + index, 2), "$team$index")
        player.levels.set(Skill.Runecrafting, 50)
        assertTrue(GreatOrbProject.join(player, team))
        return player
    }

    private fun component(id: String) = InterfaceDefinitions.getComponent("rc_guild_overlay", id)!!.id

    private fun game(player: Player): GreatOrbProjectGame? = player["gop_game"]

    private fun portal() = NPCs.firstOrNull { it.id == "rcguild_portal_teleporter" }

    private fun orbs(id: String) = NPCs.filter { it.id == id }

    private fun startRound() {
        tickIf(110) { portal() == null }
        for (player in yellow + green) {
            player.interfaces.close(player.dialogue)
            player.tele(arrival)
        }
        tick(25)
        assertTrue(game(yellow.first())!!.inRound)
    }

    private fun keepActive() {
        for (player in yellow + green) {
            player["gop_activity"] = 1000
        }
    }

    private fun place(id: String, tile: Tile): NPC {
        val orb = orbs(id).first()
        orb.mode = EmptyMode
        orb.tele(tile)
        return orb
    }
}

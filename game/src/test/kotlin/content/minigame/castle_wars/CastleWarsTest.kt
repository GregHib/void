package content.minigame.castle_wars

import WorldTest
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

internal class CastleWarsTest : WorldTest() {

    private lateinit var lanthus: NPC
    private val lobby = Tile(2442, 3090)

    @BeforeEach
    fun spawnLanthus() {
        lanthus = createNPC("lanthus", Tile(2442, 3089))
    }

    @Test
    fun `Entering a portal joins the waiting list`() {
        val player = join("saradomin")

        assertTrue(player.tile in Areas["castle_wars_saradomin_waiting_room"])
        assertTeam(player, "saradomin")
        assertEquals(listOf(player), list("saradomin_waiting"))
        assertEquals(emptyList<Player>(), list("saradomin_playing"))
    }

    @Test
    fun `Starting a game moves everyone into the playing lists and start rooms`() {
        val players = startGame()

        for ((team, members) in players) {
            assertEquals(emptyList<Player>(), list("${team}_waiting"))
            assertEquals(members, list("${team}_playing"))
            for (player in members) {
                assertTrue(player.tile in Areas["castle_wars_${team}_start_room_teleport"])
                assertTeam(player, team)
                assertEquals("Attack", player.options.get(1))
            }
        }
    }

    @Test
    fun `Exit portal returns the player to their team's side of the lobby`() {
        for ((team, tile) in listOf("saradomin" to Tile(2440, 3096), "zamorak" to Tile(2440, 3083))) {
            val player = join(team)
            val portal = createObject("castle_wars_${team}_exit", player.tile.addX(1))

            player.objectOption(portal, "Exit")
            tick(3)

            assertEquals(tile, player.tile)
            assertRemoved(player)
        }
    }

    @Test
    fun `Teleporting out of the waiting room removes the player`() {
        val player = join("saradomin")

        player.tele(lobby)
        tick()

        assertEquals(lobby, player.tile)
        assertRemoved(player)
    }

    @Test
    fun `Teleporting out of the arena or basement removes the player`() {
        val players = startGame()
        val arena = players.getValue("saradomin").first()
        val basement = players.getValue("zamorak").first()
        basement.tele(Tile(2400, 9507))
        arena.inventory.add("bandages_castle_wars")
        tick()
        assertTeam(basement, "zamorak")

        arena.tele(lobby)
        basement.tele(lobby)
        tick()

        assertRemoved(arena)
        assertRemoved(basement)
        assertFalse(arena.inventory.contains("bandages_castle_wars"))
    }

    @Test
    fun `Moving between the arena and basement keeps the player in the game`() {
        val player = startGame().getValue("saradomin").first()

        player.tele(Tile(2430, 9483))
        tick()
        player.tele(Tile(2430, 3081))
        tick()

        assertTeam(player, "saradomin")
        assertTrue(player in list("saradomin_playing"))
        assertEquals("Attack", player.options.get(1))
    }

    @Test
    fun `Dying respawns in the start room without losing anything`() {
        val player = startGame().getValue("zamorak").first()
        player.tele(Tile(2400, 3100))
        player.inventory.add("coins", 100)
        tick()

        player.levels.drain(Skill.Constitution, 1000)
        tick(10)

        assertTrue(player.tile in Areas["castle_wars_zamorak_start_room_teleport"])
        assertEquals(100, player.inventory.count("coins"))
        assertTeam(player, "zamorak")
        assertTrue(player in list("zamorak_playing"))
    }

    @Test
    fun `Logging out during a game moves the player to the lobby`() {
        val player = startGame().getValue("saradomin").first()

        Despawn.player(player)

        assertEquals(Tile(2440, 3096), player.tile)
        assertRemoved(player)
    }

    @Test
    fun `Logging out of the waiting room moves the player to the lobby`() {
        val player = join("zamorak")

        Despawn.player(player)

        assertEquals(Tile(2440, 3083), player.tile)
        assertRemoved(player)
    }

    private fun join(team: String): Player {
        val player = createPlayer(lobby)
        val portal = createObject("${team}_portal_castle_wars", lobby.addX(1))
        player.objectOption(portal, "Enter")
        tick(3)
        return player
    }

    private fun startGame(): Map<String, List<Player>> {
        val saradomin = mutableListOf<Player>()
        val zamorak = mutableListOf<Player>()
        repeat(2) {
            saradomin.add(join("saradomin"))
            zamorak.add(join("zamorak"))
        }
        tick(501)
        return mapOf("saradomin" to saradomin, "zamorak" to zamorak)
    }

    private fun list(name: String): List<Player> = lanthus.get<MutableList<Player>>(name) ?: emptyList()

    private fun assertTeam(player: Player, team: String) {
        assertEquals(team, player.get<String>("castle_wars_team"))
        assertEquals("${team}_team_cape", player.equipped(EquipSlot.Cape).id)
        assertEquals("${team}_team_hood", player.equipped(EquipSlot.Hat).id)
    }

    private fun assertRemoved(player: Player) {
        assertNull(player.get<String>("castle_wars_team"))
        assertTrue(player.equipped(EquipSlot.Cape).isEmpty())
        assertTrue(player.equipped(EquipSlot.Hat).isEmpty())
        assertEquals(-1, player.options.indexOf("Attack"))
        for (name in listOf("saradomin_waiting", "saradomin_playing", "zamorak_waiting", "zamorak_playing")) {
            assertFalse(player in list(name), "Still in $name")
        }
    }
}

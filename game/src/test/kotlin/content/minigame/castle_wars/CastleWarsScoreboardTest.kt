package content.minigame.castle_wars

import WorldTest
import interfaceOption
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import world.gregs.voidps.cache.definition.data.InterfaceDefinition
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.login.protocol.encode.interfaceText
import world.gregs.voidps.type.Tile

internal class CastleWarsScoreboardTest : WorldTest() {

    @Test
    fun `Scoreboard shows the games won by each team`() {
        createNPC("lanthus", Tile(2442, 3089))
        assertBoard(saradomin = 0, zamorak = 0)

        playGame("saradomin")
        playGame("saradomin")
        playGame("zamorak")
        playGame(null)

        assertBoard(saradomin = 2, zamorak = 1)
    }

    @Test
    fun `Scoreboard can be closed`() {
        createNPC("lanthus", Tile(2442, 3089))
        val player = view()
        assertEquals("dialogue_castlewars_score", player.dialogue)

        player.interfaceOption("dialogue_castlewars_score", "close", "Close")

        assertNull(player.dialogue)
    }

    @Test
    fun `Both lobby scoreboards can be viewed`() {
        createNPC("lanthus", Tile(2442, 3089))
        for (y in listOf(3093, 3086)) {
            val player = createPlayer(Tile(2440, y))

            player.objectOption(GameObjects.find(Tile(2439, y), "scoreboard_castle_wars"), "View")
            tick(3)

            assertEquals("dialogue_castlewars_score", player.dialogue)
        }
    }

    private fun playGame(winner: String?) {
        CastleWars.lanthus()["castle_wars_game_active"] = true
        if (winner != null) {
            CastleWars.updateStatus("castle_wars_${winner}_score", 1)
        }
        CastleWars.end()
    }

    private fun assertBoard(saradomin: Int, zamorak: Int) {
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        try {
            val client: Client = mockk(relaxed = true)
            view(client)
            verify {
                client.interfaceText(InterfaceDefinition.pack(55, 1), "Saradomin: $saradomin")
                client.interfaceText(InterfaceDefinition.pack(55, 2), "Zamorak: $zamorak")
            }
        } finally {
            unmockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        }
    }

    private fun view(client: Client? = null): Player {
        val player = createPlayer(Tile(2440, 3093))
        player.client = client
        player.objectOption(GameObjects.find(Tile(2439, 3093), "scoreboard_castle_wars"), "View")
        tick(3)
        return player
    }
}

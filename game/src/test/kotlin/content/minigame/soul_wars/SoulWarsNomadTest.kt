package content.minigame.soul_wars

import WorldTest
import dialogueOption
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import npcOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.network.login.protocol.encode.npcDialogueHead
import world.gregs.voidps.type.Tile

internal class SoulWarsNomadTest : WorldTest() {

    private val speakers = mutableListOf<String>()

    @BeforeEach
    fun setup() {
        speakers.clear()
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
    }

    @AfterEach
    fun teardown() {
        unmockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
    }

    @Test
    fun `Zimberfizz sends players to Nomad`() {
        talk("zimberfizz")

        assertEquals(listOf("zimberfizz_2", "nomad_soul_wars_2", "zimberfizz_2"), speakers)
    }

    @Test
    fun `Nomad speaks for himself`() {
        talk("nomad_soul_wars")

        assertEquals(listOf("nomad_soul_wars_2"), speakers)
    }

    @Test
    fun `Zimberfizz runs the camp once Nomad is defeated`() {
        talk("zimberfizz", defeated = true)

        assertEquals(listOf("zimberfizz_3", "zimberfizz_3"), speakers)
    }

    /**
     * Talks to [id], picking the first option once and clicking through the rest
     */
    private fun talk(id: String, defeated: Boolean = false) {
        val npc = createNPC(id, Tile(1888, 3178))
        val (player, client) = createClient("talker", Tile(1887, 3178))
        every { client.npcDialogueHead(any(), any()) } answers {
            speakers.add(NPCDefinitions.get(arg<Int>(2)).stringId)
        }
        player.open(player.interfaces.gameFrame)
        player["soul_wars_met_nomad"] = true
        if (defeated) {
            player["nomads_requiem"] = "completed"
        }
        player.npcOption(npc, "Talk-to")
        tick(3)
        repeat(4) {
            val dialogue = player.dialogue ?: return
            if (dialogue.startsWith("dialogue_multi")) {
                if (speakers.size > 1 || !defeated) {
                    return
                }
                player.dialogueOption("line1")
            } else {
                player.dialogueOption("continue")
            }
            tick()
        }
    }
}

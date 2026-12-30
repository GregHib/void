package content.minigame.castle_wars

import WorldTest
import content.entity.player.modal.book.Books
import continueDialogue
import io.mockk.clearMocks
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import itemOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.cache.definition.data.InterfaceDefinition
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.FontDefinitions
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.login.protocol.encode.interfaceItem
import world.gregs.voidps.network.login.protocol.encode.interfaceText
import world.gregs.voidps.network.login.protocol.encode.interfaceVisibility

internal class CastleWarsManualTest : WorldTest() {

    private val left = InterfaceDefinition.pack(937, 45)
    private val right = InterfaceDefinition.pack(937, 56)

    @Test
    fun `Reading the manual shows a picture above each subject`() {
        val player = createPlayer()
        val client: Client = mockk(relaxed = true)
        player.inventory.add("castle_wars_manual")
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        try {
            player.client = client
            player.itemOption("Read", "castle_wars_manual")
            tick(2)

            assertTrue(player.hasOpen("book_pictured"))
            verify {
                client.interfaceText(InterfaceDefinition.pack(937, 43), "Castle Wars Manual")
                client.interfaceVisibility(InterfaceDefinition.pack(937, 41), true)
                client.interfaceVisibility(left, true)
                client.interfaceVisibility(right, false)
                client.interfaceItem(right, 4051, 1)
            }

            clearMocks(client)
            player.continueDialogue("book_pictured", "turn_page_right")
            verify {
                client.interfaceVisibility(left, true)
                client.interfaceItem(right, 4049, 1)
            }

            clearMocks(client)
            player.continueDialogue("book_pictured", "turn_page_right")
            verify {
                client.interfaceVisibility(left, false)
                client.interfaceItem(left, 4045, 1)
                client.interfaceVisibility(right, true)
            }

            clearMocks(client)
            player.continueDialogue("book_pictured", "turn_page_left")
            verify {
                client.interfaceVisibility(left, true)
                client.interfaceItem(right, 4049, 1)
            }
        } finally {
            unmockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        }
    }

    @Test
    fun `Every line of the manual fits on its page`() {
        val font = get<FontDefinitions>().get(497)
        val pages = get<Books>().get("castle_wars_manual")

        assertEquals(9, pages.size)
        for (page in pages) {
            assertEquals(22, page.size)
            for (line in page) {
                assertTrue(font.textWidth(line) <= 177, line)
            }
        }
    }
}

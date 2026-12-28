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

    private val left = InterfaceDefinition.pack(960, 44)
    private val right = InterfaceDefinition.pack(960, 62)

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

            assertTrue(player.hasOpen("book_long"))
            verify {
                client.interfaceText(InterfaceDefinition.pack(960, 39), "Castle Wars Manual")
                client.interfaceVisibility(left, true)
                client.interfaceVisibility(right, false)
                client.interfaceItem(right, 4051, 1)
            }

            clearMocks(client)
            player.continueDialogue("book_long", "turn_page_right")
            verify {
                client.interfaceVisibility(left, false)
                client.interfaceItem(left, 4049, 1)
                client.interfaceItem(right, 4045, 1)
            }
        } finally {
            unmockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        }
    }

    @Test
    fun `Every line of the manual fits on its page`() {
        val font = get<FontDefinitions>().get(497)
        val pages = get<Books>().get("castle_wars_manual")

        assertEquals(6, pages.size)
        for (page in pages) {
            assertEquals(30, page.size)
            for (line in page) {
                assertTrue(font.textWidth(line) <= 202, line)
            }
        }
    }
}

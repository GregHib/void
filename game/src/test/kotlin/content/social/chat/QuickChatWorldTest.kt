package content.social.chat

import WorldTest
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.PlayerRights
import world.gregs.voidps.engine.entity.character.player.rights
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.client.instruction.ChatPrivate
import world.gregs.voidps.network.client.instruction.ChatPublic
import world.gregs.voidps.network.client.instruction.QuickChatPrivate
import world.gregs.voidps.network.client.instruction.QuickChatPublic
import world.gregs.voidps.network.login.protocol.encode.privateChatFrom
import world.gregs.voidps.network.login.protocol.encode.privateQuickChatFrom
import world.gregs.voidps.network.login.protocol.encode.publicChat
import world.gregs.voidps.network.login.protocol.encode.publicQuickChat

internal class QuickChatWorldTest : WorldTest() {

    @BeforeEach
    fun start() {
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.ChatEncoderKt")
    }

    @AfterEach
    fun stop() {
        unmockkAll()
    }

    /**
     * @return what the other player sees of [rights] typing and using quick chat
     */
    private fun chat(rights: PlayerRights): Client {
        val (player, _) = createClient("player", emptyTile)
        val (_, client) = createClient("other", emptyTile.addY(1))
        player.rights = rights
        tick()
        player.instructions.trySend(ChatPublic("hello", 0))
        player.instructions.trySend(ChatPrivate("other", "hello"))
        player.instructions.trySend(QuickChatPublic(0, 1, byteArrayOf()))
        player.instructions.trySend(QuickChatPrivate("other", 1, byteArrayOf()))
        tick()
        return client
    }

    @Test
    fun `Only quick chat can be used in quick chat worlds`() {
        settings["world.quickChat"] = "true"
        val client = chat(PlayerRights.None)

        verify(exactly = 0) {
            client.publicChat(any(), any(), any(), any())
            client.privateChatFrom(any(), any(), any())
        }
        verify {
            client.publicQuickChat(any(), any(), any(), any(), any())
            client.privateQuickChatFrom("player", any(), 1, any())
        }
    }

    @Test
    fun `Staff can type in quick chat worlds`() {
        settings["world.quickChat"] = "true"
        val client = chat(PlayerRights.Mod)

        verify {
            client.publicChat(any(), any(), any(), any())
            client.privateChatFrom("player", any(), any())
        }
    }

    @Test
    fun `Everyone can type in other worlds`() {
        val client = chat(PlayerRights.None)

        verify {
            client.publicChat(any(), any(), any(), any())
            client.privateChatFrom("player", any(), any())
        }
    }
}

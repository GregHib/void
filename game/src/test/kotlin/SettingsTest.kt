import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.Settings
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal class SettingsTest {
    @Test
    fun `Assert important properties are active`() {
        Settings.load()
        assertTrue(Settings["development.accountCreation", false])
        assertTrue(Settings["accounts.registration", false])
        assertEquals(3, Settings["accounts.registration.maxPerIP", 0])
        assertEquals(60, Settings["accounts.registration.windowMinutes", 0])
        assertTrue(Settings["world.npcs.randomWalk", false])
        assertTrue(Settings["world.npcs.aggression", false])
        assertTrue(Settings["world.npcs.collision", false])
        assertTrue(Settings["web.server.enabled", false])
        assertTrue(Settings["web.client.open", false])
        assertTrue(Settings["grandExchange.enabled", false])
        assertTrue(Settings["bots.chat.enabled", false])
        assertEquals(30, Settings["bots.count", 0])
        assertTrue(Settings["storage.cache.download.url", ""].startsWith("https://"))
    }
}

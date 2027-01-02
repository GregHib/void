package world.gregs.voidps.web.hiscores

import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.PlayerSave
import world.gregs.voidps.engine.data.Storage
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals

internal class HiscoresServiceTest {

    @BeforeEach
    fun setup() {
        NPCDefinitions.init(emptyArray())
    }

    @Test
    fun `Bots of shared worlds aren't ranked`() {
        val storage: Storage = mockk()
        every { storage.accounts() } returns listOf(save("shared_bot_1:Bob", "Bob", 5000), save("bob@example.com", "Bob", 10))
        val hiscores = HiscoresService(storage, mockk(relaxed = true))

        val rows = hiscores.overall(query = null, mode = null, page = 0, pageSize = 10).items

        assertEquals(listOf("Bob"), rows.map { it.name })
        assertEquals("bob@example.com", hiscores.accountName("Bob"))
    }

    private fun save(name: String, displayName: String, experience: Int) = PlayerSave(name, "", Tile.EMPTY, IntArray(Skill.count) { experience }, emptyList(), IntArray(Skill.count) { 1 }, true, IntArray(7), IntArray(5), mapOf("display_name" to displayName), emptyMap(), emptyMap(), emptyList(), emptyArray(), emptyList(), emptyMap(), emptyMap(), emptyList())
}

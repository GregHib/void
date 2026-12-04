package content.bot.behaviour.condition

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.cache.definition.data.ObjectDefinition
import world.gregs.voidps.engine.data.definition.ObjectDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

class BotObjectExistsTest {

    private lateinit var player: Player

    @BeforeEach
    fun setup() {
        GameObjects.reset()
        ObjectDefinitions.set(
            arrayOf(ObjectDefinition(id = 0, options = arrayOf("Open"), stringId = "door")),
            mapOf("door" to 0),
        )
        player = Player()
        player.tile = Tile(1234, 1234, 0)
    }

    @Test
    fun `Parse without level`() {
        val condition = Condition.parse(listOf("object" to listOf(mapOf("id" to "door", "x" to 1, "y" to 2))), "test").single()

        assertEquals(BotObjectExists("door", 1, 2), condition)
    }

    @Test
    fun `Parse with level`() {
        val condition = Condition.parse(listOf("object" to listOf(mapOf("id" to "door", "x" to 1, "y" to 2, "level" to 1))), "test").single()

        assertEquals(BotObjectExists("door", 1, 2, 1), condition)
    }

    @Test
    fun `Uses player level when level not set`() {
        GameObjects.add("door", Tile(1240, 1240, 0))

        assertTrue(BotObjectExists("door", 1240, 1240).check(player))
        player.tile = Tile(1234, 1234, 1)
        assertFalse(BotObjectExists("door", 1240, 1240).check(player))
    }

    @Test
    fun `Checks explicit level instead of player level`() {
        GameObjects.add("door", Tile(1240, 1240, 1))

        assertTrue(BotObjectExists("door", 1240, 1240, 1).check(player))
        assertFalse(BotObjectExists("door", 1240, 1240, 0).check(player))
        assertFalse(BotObjectExists("door", 1240, 1240).check(player))
    }
}

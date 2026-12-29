package content.entity.player.modal.tab

import WorldTest
import content.entity.effect.freeze
import interfaceOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.AnimationDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

class EmotesTest : WorldTest() {

    private val start = Tile(3222, 3219)
    private val target = Tile(3234, 3219)

    @Test
    fun `Walking waits for an emote to end`() {
        assertWalkWaits(createPlayer(start), "cheer", "Cheer", "emote_cheer")
    }

    @Test
    fun `Walking waits for a skillcape emote to end`() {
        val player = createPlayer(start)
        player.equipment.set(EquipSlot.Cape.index, "attack_cape")

        assertWalkWaits(player, "skillcape", "Skillcape", "emote_attack")
    }

    @Test
    fun `Emote doesn't shorten a freeze`() {
        val player = createPlayer(start)
        player.freeze(20)
        val remaining = player.remaining("movement_delay")

        player.interfaceOption("emotes", "cheer", "Cheer")

        assertEquals(remaining, player.remaining("movement_delay"))
    }

    @Test
    fun `Emote doesn't lift a permanent movement block`() {
        val player = createPlayer(start)
        player.start("movement_delay", -1)

        player.interfaceOption("emotes", "cheer", "Cheer")
        tick(30)

        assertTrue(player.hasClock("movement_delay"))
    }

    private fun assertWalkWaits(player: Player, component: String, option: String, animation: String) {
        player.walkTo(target)
        tick(2)
        val stopped = player.tile
        assertNotEquals(start, stopped)

        player.interfaceOption("emotes", component, option)
        tick(AnimationDefinitions.get(animation)["ticks", 0] - 1)

        assertEquals(stopped, player.tile)
        tick(15)
        assertEquals(target, player.tile)
    }
}

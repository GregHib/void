package content.skill.dungeoneering.puzzle

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.entity.character.move.tele

class CrystalPuzzleTest : DungeonPuzzleTest() {

    @ParameterizedTest
    @ValueSource(ints = [0, 1])
    fun `Lights reaching the centre together unlock the doors`(rotation: Int) {
        openRoom("crystal_puzzle", "ns", rotation = rotation)
        val pads = mapOf("blue" to tile(2, 8), "green" to tile(12, 8), "red" to tile(7, 13), "white" to tile(7, 3))
        // Hold every light with a party member while they're being powered
        for (tile in pads.values) {
            val member = createPlayer(tile)
            dungeon.players.add(member.index)
        }
        for (colour in pads.keys) {
            val lodestone = obj("convergence_power_$colour")
            player.tele(nextTo(lodestone))
            use(lodestone, "Power-up", 4)
        }
        tick(10)
        assertFalse(room.solved)

        for (member in dungeon.members) {
            member.tele(tile(8, 2))
        }
        tick(10)

        assertTrue(room.solved)
        assertTrue(room.objects(dungeon, "conv_centrelight_bright").isNotEmpty())
        assertMessage("You hear a click.")
    }
}

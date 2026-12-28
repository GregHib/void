package content.skill.dungeoneering.boss

import WorldTest
import content.entity.combat.hit.hit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class SkeletalTrioTest : WorldTest() {

    @Test
    fun `Protection prayers block their style`() {
        val player = createPlayer(Tile(200, 5380))
        val melee = createNPC("rand_trio_melee_melee_01", Tile(200, 5383))
        val range = createNPC("rand_trio_melee_range_01", Tile(202, 5383))
        val magic = createNPC("rand_trio_melee_magic_01", Tile(204, 5383))

        for ((npc, blocked) in listOf(melee to "slash", range to "range", magic to "magic")) {
            for (style in listOf("slash", "range", "magic")) {
                assertEquals(if (style == blocked) 0 else 10, player.hit(npc, offensiveType = style, damage = 10))
            }
        }
    }

    @Test
    fun `Prayers change every fifteen ticks`() {
        setRandom(Random(1))
        val skeleton = createNPC("rand_trio_range_melee_15", Tile(200, 5383))
        val prayers = mutableSetOf<String>()
        repeat(10) {
            tick(15)
            assertTrue(skeleton.transformId.startsWith("rand_trio_range_") && skeleton.transformId.endsWith("_15"))
            prayers.add(skeleton.transformId)
        }
        assertEquals(3, prayers.size)
    }
}

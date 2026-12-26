package content.skill.summoning

import WorldTest
import containsMessage
import itemOption
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.type.Tile

class SummoningSpaceTest : WorldTest() {

    @Test
    fun `Large familiars can't be summoned in a cramped space`() {
        val tile = Tile(2523, 3056)
        val player = createPlayer(tile)
        player.experience.set(Skill.Summoning, 14_000_000.0)
        player.levels.set(Skill.Summoning, 99)
        player.inventory.add("iron_titan_pouch")
        for (x in -3..3) {
            for (y in -3..3) {
                if (x != 0 || y != 0) {
                    Collisions.add(tile.x + x, tile.y + y, tile.level, CollisionFlag.FLOOR)
                }
            }
        }

        player.itemOption("Summon", "iron_titan_pouch")
        tick(3)

        assertTrue(player.containsMessage("too big to summon here"))
        assertNull(player.follower)
        assertTrue(player.inventory.contains("iron_titan_pouch"))
    }

    @Test
    fun `Summoning a beast of burden warns its items drop when it disappears`() {
        val player = createPlayer(Tile(2523, 3056))
        player.experience.set(Skill.Summoning, 14_000_000.0)
        player.levels.set(Skill.Summoning, 99)
        player.inventory.add("spirit_terrorbird_pouch")

        player.itemOption("Summon", "spirit_terrorbird_pouch")
        tick(3)

        assertNotNull(player.follower)
        assertTrue(player.containsMessage("will be placed on the floor"))
    }

    @Test
    fun `Summoning a familiar that carries nothing gives no warning`() {
        val player = createPlayer(Tile(2523, 3056))
        player.experience.set(Skill.Summoning, 14_000_000.0)
        player.levels.set(Skill.Summoning, 99)
        player.inventory.add("spirit_wolf_pouch")

        player.itemOption("Summon", "spirit_wolf_pouch")
        tick(3)

        assertNotNull(player.follower)
        assertFalse(player.containsMessage("will be placed on the floor"))
    }
}

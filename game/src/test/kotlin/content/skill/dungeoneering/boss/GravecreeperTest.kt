package content.skill.dungeoneering.boss

import WorldTest
import containsMessage
import content.entity.combat.hit.hit
import content.skill.dungeoneering.dungeonRoomBounds
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.type.Tile

class GravecreeperTest : WorldTest() {

    private val spawn = Tile(234, 5386)

    @Test
    fun `Buries itself three times before it can be killed`() {
        val player = player(Tile(234, 5384))
        val gravecreeper = createNPC("rand_oclt_zombie_10", spawn)
        val max = gravecreeper.levels.getMax(Skill.Constitution)

        for (health in listOf(max * 66 / 100, max * 33 / 100, 1)) {
            player.levels.set(Skill.Constitution, 9900)
            tickIf(20) {
                player.hit(gravecreeper, offensiveType = "magic", damage = max * 2, delay = 0)
                !gravecreeper.hide
            }
            assertTrue(gravecreeper.levels.get(Skill.Constitution) in 1..health)
            // Can't be hurt underground
            assertEquals(0, player.hit(gravecreeper, offensiveType = "magic", damage = 100, delay = 0))
            tickIf(30) { gravecreeper.hide || gravecreeper.hasClock("gravecreeper_digging") }
            assertTrue(gravecreeper.tile in gravecreeper.dungeonRoomBounds())
        }

        player.hit(gravecreeper, offensiveType = "magic", damage = 100, delay = 0)
        tick(3)
        assertTrue(gravecreeper.levels.get(Skill.Constitution) <= 0)
    }

    @Test
    fun `Cleansing a tomb stops it from exploding`() {
        val player = player(Tile(234, 5384))
        val gravecreeper = createNPC("rand_oclt_zombie_1", spawn)
        val max = gravecreeper.levels.getMax(Skill.Constitution)
        tickIf(20) {
            player.hit(gravecreeper, offensiveType = "magic", damage = max, delay = 0)
            burnt(gravecreeper).isEmpty()
        }
        assertEquals(2, burnt(gravecreeper).size)
        val tomb = burnt(gravecreeper).first()
        player.tele(player.dungeonRoomBounds().first { it.distanceTo(tomb.tile) == 1 && (it.x == tomb.tile.x || it.y == tomb.tile.y) && !Collisions.check(it, CollisionFlag.FLOOR or CollisionFlag.OBJECT) })

        player.objectOption(tomb, "Cleanse")
        tickIf(6) { !player.containsMessage("Blessing the grave costs you prayer points") }

        assertEquals(1, burnt(gravecreeper).size)
        tick(20)
        assertEquals(0, burnt(gravecreeper).size)
    }

    private fun burnt(gravecreeper: NPC) = gravecreeper.dungeonRoomBounds().flatMap { tile ->
        (11..23 step 2).mapNotNull { GameObjects.findOrNull(tile, "tomb_$it") }
    }

    private fun player(tile: Tile) = createPlayer(tile) {
        it["in_multi_combat"] = true
        it.levels.set(Skill.Constitution, 9900)
    }.also { it.levels.set(Skill.Constitution, 9900) }
}

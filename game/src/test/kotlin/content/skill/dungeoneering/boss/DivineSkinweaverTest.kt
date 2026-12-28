package content.skill.dungeoneering.boss

import WorldTest
import content.entity.combat.hit.directHit
import content.skill.dungeoneering.dungeonRoomBounds
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

class DivineSkinweaverTest : WorldTest() {

    private lateinit var player: Player
    private lateinit var skinweaver: NPC

    private val exit = Tile(247, 5135)

    @BeforeEach
    fun setUp() {
        player = createPlayer(Tile(245, 5124), "brah")
        player.experience.set(Skill.Constitution, 14000000.0)
        player.levels.set(Skill.Constitution, 990)
        skinweaver = createNPC("divine_skinweaver_dungeoneering", Tile(245, 5122))
    }

    @Test
    fun `Block every tunnel to unlock the exit`() {
        val tunnels = mapOf(
            Tile(240, 5130) to "skinweaver_tunnel_1",
            Tile(255, 5129) to "skinweaver_tunnel_1",
            Tile(245, 5135) to "skinweaver_tunnel_2",
            Tile(255, 5125) to "skinweaver_tunnel_2",
            Tile(251, 5135) to "skinweaver_tunnel_3",
        )
        for ((tile, id) in tunnels) {
            tickIf {
                killSkeletons()
                !skinweaver["skinweaver_weakened", false]
            }
            player.objectOption(GameObjects.find(tile, id), "Block")
            tickIf(30) { GameObjects.findOrNull(tile, "${id}_blocked") == null }
        }
        assertNotNull(GameObjects.findOrNull(exit, "rand_dungeon_end_trapdoor_locked_abandoned"))
        killSkeletons()
        tick(10)
        assertTrue(skeletons().isEmpty())

        player.npcOption(skinweaver, "Talk-To")
        tick(20)

        assertNotNull(GameObjects.findOrNull(exit, "rand_dungeon_end_trapdoor_unlocked_abandoned"))
    }

    @Test
    fun `Can't leave until the tunnels are blocked`() {
        player.npcOption(skinweaver, "Talk-To")
        tick(5)

        assertNotNull(GameObjects.findOrNull(exit, "rand_dungeon_end_trapdoor_locked_abandoned"))
    }

    @Test
    fun `Heals nearby players`() {
        player.levels.set(Skill.Constitution, 500)
        tickIf(10) { player.levels.get(Skill.Constitution) == 500 }

        assertEquals(500 + 990 / 15, player.levels.get(Skill.Constitution))
    }

    private fun killSkeletons() {
        player.levels.set(Skill.Constitution, 990)
        for (skeleton in skeletons()) {
            skeleton.directHit(player, 10_000)
        }
    }

    private fun skeletons() = skinweaver.dungeonRoomBounds().toZones(0).flatMap { NPCs.at(it) }.filter { it.id.startsWith("rand_skeleton_") && !it.dead }
}

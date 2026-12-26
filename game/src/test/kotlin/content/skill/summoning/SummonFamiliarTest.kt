package content.skill.summoning

import WorldTest
import containsMessage
import itemOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SummonFamiliarTest : WorldTest() {

    @Test
    fun `Only one familiar can be summoned while the player is delayed`() {
        val player = createPlayer(Tile(2523, 3056))
        player.experience.set(Skill.Summoning, 14_000_000.0)
        player.levels.set(Skill.Summoning, 99)
        player.inventory.add("iron_titan_pouch", 2)
        player.delay = 3 // Holds up the summon queue

        player.itemOption("Summon", "iron_titan_pouch")
        val familiar = assertNotNull(player.follower)
        assertEquals(player.index, familiar.ownerIndex)
        tick()
        player.itemOption("Summon", "iron_titan_pouch")
        tick(5)

        assertTrue(player.containsMessage("You already have a follower."))
        assertEquals(1, player.inventory.count("iron_titan_pouch"))
        assertEquals(1, NPCs.count { it.id == "iron_titan_familiar" })
        assertEquals(familiar, player.follower)
        assertTrue(player.timers.contains("familiar_timer"))
    }

    @Test
    fun `Dismissing a familiar before the summon finishes leaves nothing behind`() {
        val player = createPlayer(Tile(2523, 3056))
        player.delay = 3
        player.summonFamiliar(NPCDefinitions.get("iron_titan_familiar"), restart = false)

        player.dismissFamiliar()
        tick(5)

        assertNull(player.follower)
        assertEquals(0, NPCs.count { it.id == "iron_titan_familiar" })
        assertTrue(!player.timers.contains("familiar_timer"))
    }
}

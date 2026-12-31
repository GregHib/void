package content.skill.thieving

import FakeRandom
import WorldTest
import containsMessage
import content.entity.effect.stunned
import npcOption
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.mode.interact.Interact
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.setRandom
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse

internal class PickpocketingTest : WorldTest() {

    @Test
    fun `Successfully pickpocket`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        val player = createPlayer(emptyTile)
        val man = createNPC("man", emptyTile.addY(1))

        player.npcOption(man, "Pickpocket")
        tick(4)

        assertEquals(3, player.inventory.count("coins"))
        assertEquals(8.0, player.experience.get(Skill.Thieving))
        assertFalse(player.stunned)
    }

    @Test
    fun `Successfully pickpocket multiple loot`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Thieving, 11)
        player.levels.set(Skill.Agility, 1)
        val man = createNPC("man", emptyTile.addY(1))

        player.npcOption(man, "Pickpocket")
        tick(4)

        assertEquals(6, player.inventory.count("coins"))
        assertEquals(8.0, player.experience.get(Skill.Thieving))
        assertFalse(player.stunned)
    }

    @Test
    fun `Fail to pickpocket`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until
        })
        val player = createPlayer(emptyTile)
        val man = createNPC("man", emptyTile.addY(1))

        player.npcOption(man, "Pickpocket")
        tick(4)

        assertEquals(0, player.inventory.count("coins"))
        assertEquals(0.0, player.experience.get(Skill.Thieving))
        assertTrue(player.stunned)
    }

    @Test
    fun `Can't pickpocket with full inventory`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("cheese", 28)
        val man = createNPC("man", emptyTile.addY(1))

        player.npcOption(man, "Pickpocket")
        tick(4)

        assertEquals(0, player.inventory.count("coins"))
        assertEquals(0.0, player.experience.get(Skill.Thieving))
        assertFalse(player.stunned)
    }

    @Test
    fun `Someone with their own pickpocket reply gives it when reached from further away`() {
        val player = createPlayer(emptyTile)
        val sigmund = createNPC("sigmund", emptyTile.add(2, 2))

        player.npcOption(sigmund, "Pickpocket")
        tick(5)

        assertTrue(player.containsMessage("Sigmund doesn't seem to have anything of value."))
    }

    @Test
    fun `Someone with no pockets and no reply isn't walked up to forever`() {
        val handled = listOf("grindxplox", "fenkenstrain", "haig_halen", "sigmund", "urhney", "sandy")
        val id = NPCDefinitions.definitions.first { def ->
            def.stringId.isNotBlank() && def.options.contains("Pickpocket") && Tables.stringOrNull("pickpocket.${def.stringId}.type") == null && handled.none { def.stringId.contains(it) }
        }.stringId
        val player = createPlayer(emptyTile)
        val npc = createNPC(id, emptyTile.add(2, 0))
        npc.mode = PauseMode

        player.npcOption(npc, "Pickpocket")
        tick(6)

        assertFalse(player.mode is Interact, id)
    }

    @Test
    fun `Multiple loot only has one clue scroll`() {
        val player = createPlayer(emptyTile)
        val member = createNPC("ham_member", emptyTile.addY(1))
        setRandom(object : Random() {
            override fun nextBits(bitCount: Int) = 0
        })
        val loot = scripts.filterIsInstance<Pickpocketing>().single().getLoot(player, member, "ham_member", 4)!!
        assertEquals(1, loot.count { it.id.startsWith("clue_scroll_") })
    }
}

package content.skill.thieving

import FakeRandom
import WorldTest
import content.entity.combat.attacking
import dialogueContinue
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.setRandom

internal class BlackjackingTest : WorldTest() {

    private fun thief(weapon: String = "maple_blackjack"): Player {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Thieving, 65)
        player["the_feud_blackjacking"] = "completed"
        if (weapon.isNotEmpty()) {
            player.equipment.set(EquipSlot.Weapon.index, weapon)
        }
        return player
    }

    private fun thug(y: Int = 1): NPC = createNPC("menaphite_thug_pollnivneach", emptyTile.addY(y))

    private fun roll(value: (Int) -> Int) = setRandom(object : FakeRandom() {
        override fun nextInt(until: Int) = value(until)
    })

    @Test
    fun `Lure makes the victim follow`() {
        val player = thief()
        val thug = thug()

        player.npcOption(thug, "Lure")
        tick()
        player.dialogueContinue(2)
        tick()

        assertTrue(thug.mode is Follow)
        tick(18)
        assertFalse(thug.mode is Follow)
    }

    @Test
    fun `Knock out then pickpocket twice`() {
        roll { 0 }
        val player = thief()
        val thug = thug()

        player.npcOption(thug, "Knock-Out")
        tick(3)
        assertEquals(10.0, player.experience.get(Skill.Thieving))
        assertTrue(thug.softTimers.contains("blackjack_knocked_out"))

        // Pickpockets can't fail while the victim is out
        roll { it }
        player.npcOption(thug, "Pickpocket")
        tick(3)
        player.npcOption(thug, "Pickpocket")
        tick(3)

        assertEquals(120, player.inventory.count("coins"))
        assertEquals(285.0, player.experience.get(Skill.Thieving))
        assertFalse(thug.softTimers.contains("blackjack_knocked_out"))
    }

    @Test
    fun `Victim comes round on their own`() {
        roll { 0 }
        val player = thief()
        val thug = thug()

        player.npcOption(thug, "Knock-Out")
        tick(10)

        assertFalse(thug.softTimers.contains("blackjack_knocked_out"))
    }

    @Test
    fun `Can't knock out without a blackjack`() {
        roll { 0 }
        val player = thief(weapon = "")
        val thug = thug()

        player.npcOption(thug, "Knock-Out")
        tick(3)

        assertEquals(0.0, player.experience.get(Skill.Thieving))
        assertFalse(thug.softTimers.contains("blackjack_knocked_out"))
    }

    @Test
    fun `Failed knock out hurts and the victim attacks`() {
        roll { it }
        val player = thief()
        val thug = thug()
        val before = player.levels.get(Skill.Constitution)

        player.npcOption(thug, "Knock-Out")
        tick(2)
        assertEquals(before - 40, player.levels.get(Skill.Constitution))
        assertFalse(thug.softTimers.contains("blackjack_knocked_out"))
        tick(3)

        assertTrue(thug.attacking)
    }

    @Test
    fun `Can't knock out in sight of another of the same kind`() {
        roll { 0 }
        val player = thief()
        val thug = thug()
        thug(y = 3)

        player.npcOption(thug, "Knock-Out")
        tick(3)

        assertEquals(0.0, player.experience.get(Skill.Thieving))
        assertFalse(thug.softTimers.contains("blackjack_knocked_out"))
    }

    @Test
    fun `Villagers can only be pickpocketed when knocked out`() {
        roll { 0 }
        val player = thief()
        val villager = createNPC("villager_pollnivneach", emptyTile.addY(1))

        player.npcOption(villager, "Pickpocket")
        tick(4)
        assertEquals(0, player.inventory.count("coins"))

        player.npcOption(villager, "Knock-Out")
        tick(3)
        player.npcOption(villager, "Pickpocket")
        tick(3)
        assertEquals(5, player.inventory.count("coins"))
    }
}

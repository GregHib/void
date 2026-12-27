package content.minigame.mobilising_armies

import FakeRandom
import WorldTest
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.game
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.instruction.InteractObject
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class MobilisingArmiesRescueTest : WorldTest() {

    @Test
    fun `Squads carry TzHaar from a fissure to their stock and 28 wins`() {
        val (player, _) = rescue()
        val game = player.game()!!
        val colour: String = player["mobilising_armies_team", "none"]
        player["mobilising_armies_stake"] = 1000
        val fissure = fissures(game).first()
        val squad = squad(game, colour, 1)
        val home = stock(game, colour)
        player.npcOption(squad, "Select")
        tick()

        squad.tele(fissure.tile.add(-3, 0))
        player.objectOption(fissure, "Rescue")
        tick(4)
        assertEquals("rescue", squad["mobilising_armies_order", ""])
        assertEquals(1, player["mobilising_armies_orders", 0])
        assertTrue(squad["mobilising_armies_tzhaar", false])
        assertEquals(7, player["mobilising_armies_command_mode", 0])
        // The TzHaar is gone from its fissure for a while
        assertEquals("mobilising_armies_fiery_fissure", fissures(game).first().id)
        assertEquals(0, game["mobilising_armies_tzhaar_$colour", 0])

        squad.tele(home)
        tick(2)
        assertEquals(1, game["mobilising_armies_tzhaar_$colour", 0])
        assertFalse(squad["mobilising_armies_tzhaar", false])
        assertEquals(listOf("mobilising_armies_rescued_tzhaar"), huddles(game, colour).map { it.id })
        // And it goes back for another
        assertEquals("rescue", squad["mobilising_armies_order", ""])
        assertEquals(5, squad["mobilising_armies_mode", 0])

        game["mobilising_armies_fissure_due_0"] = game["mobilising_armies_ticks", 0] + 1
        tick(2)
        assertEquals("mobilising_armies_tzhaar", fissures(game).first().id)

        // Huddles of nine
        game["mobilising_armies_tzhaar_$colour"] = 20
        squad.tele(fissure.tile.add(-3, 0))
        tick(4)
        squad.tele(home)
        tick(2)
        assertEquals(listOf("mobilising_armies_rescued_tzhaar_9", "mobilising_armies_rescued_tzhaar_9", "mobilising_armies_rescued_tzhaar_3"), huddles(game, colour).map { it.id })

        game["mobilising_armies_fissure_due_0"] = game["mobilising_armies_ticks", 0] + 1
        game["mobilising_armies_tzhaar_$colour"] = 27
        squad.tele(fissure.tile.add(-3, 0))
        tick(4)
        squad.tele(home)
        tick(6)
        assertEquals(28, game["mobilising_armies_tzhaar_$colour", 0])
        assertTrue(game["mobilising_armies_over", false])
        assertEquals("YOU WON", player["mobilising_armies_result_title", ""])
        assertTrue(player["mobilising_armies_result_breakdown", ""].contains("End condition modifier: 150%"))
    }

    @Test
    fun `Stealing moves a TzHaar from an enemy's stock to one's own`() {
        val (player, enemy) = rescue()
        val game = player.game()!!
        val colour: String = player["mobilising_armies_team", "none"]
        val other: String = enemy["mobilising_armies_team", "none"]
        val victim = squad(game, other, 1)
        Rescue.rescue(game, victim, fissures(game).first())
        victim.tele(fissures(game).first().tile)
        tick(2)
        victim.tele(stock(game, other))
        tick(2)
        assertEquals(1, game["mobilising_armies_tzhaar_$other", 0])
        Squads.stop(victim)
        val pile = huddles(game, other).single()

        val squad = squad(game, colour, 1)
        player.npcOption(squad, "Select")
        tick()
        squad.tele(pile.tile.add(3, 0))
        player.objectOption(pile, "Steal")
        tick(4)
        assertTrue(squad["mobilising_armies_tzhaar", false])
        assertEquals(12, squad["mobilising_armies_mode", 0])
        assertEquals(0, game["mobilising_armies_tzhaar_$other", 0])
        assertTrue(huddles(game, other).isEmpty())

        squad.tele(stock(game, colour))
        tick(2)
        assertEquals(1, game["mobilising_armies_tzhaar_$colour", 0])
        assertEquals(1, huddles(game, colour).size)
        // Nothing left to steal
        tick(2)
        assertEquals("idle", squad["mobilising_armies_order", ""])

        // Not from one's own stock
        player.objectOption(huddles(game, colour).single(), "Steal")
        tick()
        assertEquals("idle", squad["mobilising_armies_order", ""])
    }

    @Test
    fun `TzHaar carried by a defeated squad goes back to a fissure`() {
        val (player, enemy) = rescue()
        val game = player.game()!!
        val colour: String = player["mobilising_armies_team", "none"]
        val squad = squad(game, colour, 1)
        val fissure = fissures(game).first()
        Rescue.rescue(game, squad, fissure)
        squad.tele(fissure.tile)
        tick(2)
        assertTrue(squad["mobilising_armies_tzhaar", false])
        assertEquals("mobilising_armies_fiery_fissure", fissures(game).first().id)

        SquadCombat.hit(game, squad, 99_999, enemy["mobilising_armies_team", "none"])
        assertEquals("mobilising_armies_tzhaar", fissures(game).first().id)
        assertEquals(0, game["mobilising_armies_tzhaar_$colour", 0])
    }

    @Test
    fun `TzHaar a squad loses goes back to any of the empty fissures`() {
        val (player, enemy) = rescue()
        val game = player.game()!!
        val colour: String = player["mobilising_armies_team", "none"]
        val squad = squad(game, colour, 1)
        val other = squad(game, colour, 2)
        Rescue.rescue(game, squad, fissures(game).first())
        squad.tele(fissures(game).first().tile)
        Rescue.rescue(game, other, fissures(game).last())
        other.tele(fissures(game).last().tile)
        tick(2)
        assertTrue(squad["mobilising_armies_tzhaar", false])
        assertTrue(other["mobilising_armies_tzhaar", false])
        // The last of the empty fissures is picked
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int): Int = until - 1
        })

        SquadCombat.hit(game, squad, 99_999, enemy["mobilising_armies_team", "none"])

        assertEquals("mobilising_armies_fiery_fissure", fissures(game).first().id)
        assertEquals("mobilising_armies_tzhaar", fissures(game).last().id)
    }

    @Test
    fun `Squads of two armies waiting at a fissure have an even chance of its TzHaar`() {
        val (player, enemy) = rescue()
        val game = player.game()!!
        setRandom(Random(1))
        val squads = listOf(player, enemy).map { squad(game, it["mobilising_armies_team", "none"], 1) }
        val winners = mutableSetOf<String>()
        repeat(12) {
            for (squad in squads) {
                squad.clear("mobilising_armies_tzhaar")
                Squads.stop(squad)
            }
            if (fissures(game).first().id != "mobilising_armies_tzhaar") {
                game["mobilising_armies_fissure_due_0"] = game["mobilising_armies_ticks", 0] + 1
                tick(2)
            }
            for (squad in squads) {
                Rescue.rescue(game, squad, fissures(game).first())
                squad.tele(fissures(game).first().tile)
            }
            tick(2)
            val carrying = squads.filter { it["mobilising_armies_tzhaar", false] }
            assertEquals(1, carrying.size)
            winners.add(carrying.single()["mobilising_armies_team", ""])
        }
        assertEquals(2, winners.size)
    }

    @Test
    fun `Each scenario played unlocks the next`() {
        val player = commander("solo")
        player["mobilising_armies_scenario_unlocked"] = 1
        for ((index, scenario) in listOf("conflict", "siege", "hoard", "rescue").withIndex()) {
            assertEquals(index + 1, player["mobilising_armies_scenario_unlocked", 0])
            val second = commander("second$index")
            val game = MobilisingArmiesGame.start(scenario, listOf(player, second))
            tick(8)
            // Lost with every squad defeated
            val colour: String = player["mobilising_armies_team", "none"]
            for (squad in Squads.squads(game, colour)) {
                SquadCombat.hit(game, squad, 99_999, second["mobilising_armies_team", "none"])
            }
            tick(20)
            assertNull(player.game())
            player.inventory.clear()
            player.inventory.add("dwarf_squad_light", 10)
        }
        assertEquals(4, player["mobilising_armies_scenario_unlocked", 0])
    }

    @Test
    fun `A Rescue order on a TzHaar that has just been taken sends the squad to wait at its fissure`() {
        val (player, _) = rescue()
        val game = player.game()!!
        val colour: String = player["mobilising_armies_team", "none"]
        val fissure = fissures(game).first()
        val tzhaar = fissure.intId
        val squad = squad(game, colour, 1)
        val other = squad(game, colour, 2)
        other.tele(fissure.tile.add(-3, 0))
        Rescue.rescue(game, other, fissure)
        tick(2)
        assertEquals("mobilising_armies_fiery_fissure", fissures(game).first().id)
        player.npcOption(squad, "Select")
        tick()

        // The client hasn't heard yet and still offers "Rescue" on the TzHaar
        squad.tele(fissure.tile.add(-3, 2))
        player.instructions.trySend(InteractObject(tzhaar, fissure.tile.x, fissure.tile.y, 1))
        tick(3)

        assertEquals("rescue", squad["mobilising_armies_order", ""])
        assertEquals(0, squad["mobilising_armies_fissure", -1])
        assertEquals(6, squad["mobilising_armies_mode", 0])
        assertEquals(1, player["mobilising_armies_orders", 0])
    }

    private fun huddles(game: NPC, colour: String): List<GameObject> = game["mobilising_armies_stock_$colour", emptyList()]

    private fun fissures(game: NPC): List<GameObject> = game["mobilising_armies_fissures", emptyList()]

    /**
     * Where the red, green, blue and yellow armies keep their rescued TzHaar
     */
    private fun stock(game: NPC, colour: String): Tile = game.tile.add(
        when (colour) {
            "red" -> Tile(3746, 5828)
            "green" -> Tile(3716, 5855)
            "blue" -> Tile(3744, 5882)
            else -> Tile(3770, 5855)
        }.delta(Tile(3712, 5824)),
    )

    private fun squad(game: NPC, colour: String, slot: Int): NPC = Squads.squads(game, colour).first { it["mobilising_armies_slot", 0] == slot }

    private fun commander(name: String): Player {
        val player = createPlayer(Tile(3744, 5921), name)
        player.inventory.add("dwarf_squad_light")
        for (type in listOf("dwarf_heavy", "dwarf_heavy", "dwarf_heavy", "dwarf_heavy", "goblin_heavy", "goblin_heavy", "goblin_heavy", "elf_heavy", "elf_heavy", "elf_heavy").drop(1)) {
            player.inventory.add(type.replace("_", "_squad_"))
        }
        return player
    }

    /**
     * A Rescue between two players on their own
     */
    private fun rescue(): Pair<Player, Player> {
        val first = commander("first")
        val second = commander("second")
        MobilisingArmiesGame.start("rescue", listOf(first, second))
        tick(8)
        return first to second
    }
}

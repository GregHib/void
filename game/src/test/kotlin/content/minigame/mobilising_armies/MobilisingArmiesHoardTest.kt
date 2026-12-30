package content.minigame.mobilising_armies

import FakeRandom
import WorldTest
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.game
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom

class MobilisingArmiesHoardTest : WorldTest() {

    @Test
    fun `Squads collecting at a cave earn gold and 100,000 wins`() {
        val (player, _) = hoard()
        val game = player.game()!!
        val colour: String = player["mobilising_armies_team", "none"]
        player["mobilising_armies_stake"] = 1000
        val cave = caves(game).first()
        val first = squad(game, colour, 1)
        val second = squad(game, colour, 2)
        player.npcOption(first, "Select")
        tick()

        player.objectOption(cave, "Collect")
        tick()
        assertEquals("gold", first["mobilising_armies_order", ""])
        assertEquals(8, player["mobilising_armies_command_mode", 0])
        assertEquals(1, player["mobilising_armies_orders", 0])

        // One squad on its own moves no gold
        first.tele(cave.tile.add(-2, -2))
        tick(11)
        assertEquals(0, game["mobilising_armies_gold_$colour", 0])

        Hoard.collect(game, second, cave)
        second.tele(cave.tile.add(-2, -2))
        tick(15)
        val gold = game["mobilising_armies_gold_$colour", 0]
        assertTrue(gold >= 400, "gold $gold")
        assertEquals(0, gold % 100)
        assertTrue(game["mobilising_armies_cave_gold_0", 0] < 37_500)
        assertFalse(game["mobilising_armies_over", false])

        game["mobilising_armies_gold_$colour"] = 99_900
        tick(10)
        assertTrue(game["mobilising_armies_over", false])
        assertEquals("YOU WON", player["mobilising_armies_result_title", ""])
        assertTrue(player["mobilising_armies_result_breakdown", ""].contains("End condition modifier: 150%"))
        assertEquals(4, player["mobilising_armies_scenario_unlocked", 0])
    }

    @Test
    fun `Losing a collecting squad costs gold and pays the squad that defeated it`() {
        val (player, enemy) = hoard()
        val game = player.game()!!
        val colour: String = player["mobilising_armies_team", "none"]
        val other: String = enemy["mobilising_armies_team", "none"]
        val cave = caves(game).first()
        game["mobilising_armies_gold_$colour"] = 12_000
        game["mobilising_armies_gold_$other"] = 1000
        for (slot in 1..3) {
            Hoard.collect(game, squad(game, colour, slot), cave)
        }

        SquadCombat.hit(game, squad(game, colour, 1), 99_999, other)
        assertEquals(7000, game["mobilising_armies_gold_$colour", 0])
        assertEquals(3500, game["mobilising_armies_gold_$other", 0])
        tick()
        assertEquals("You lost 5,000 gold, because a collecting squad was defeated.", player["mobilising_armies_chat_line", ""])

        // Special units earn nothing
        SquadCombat.hit(game, squad(game, colour, 2), 99_999, other, "cannon")
        assertEquals(2000, game["mobilising_armies_gold_$colour", 0])
        assertEquals(3500, game["mobilising_armies_gold_$other", 0])

        // An army can't owe gold
        SquadCombat.hit(game, squad(game, colour, 3), 99_999, other, "glider")
        assertEquals(0, game["mobilising_armies_gold_$colour", 0])

        // A squad doing anything else costs nothing
        game["mobilising_armies_gold_$colour"] = 6000
        SquadCombat.hit(game, squad(game, colour, 4), 99_999, other)
        assertEquals(6000, game["mobilising_armies_gold_$colour", 0])
        assertEquals(3500, game["mobilising_armies_gold_$other", 0])
    }

    @Test
    fun `Caves run dry and fill up again`() {
        val (player, _) = hoard()
        val game = player.game()!!
        val colour: String = player["mobilising_armies_team", "none"]
        val cave = caves(game).first()
        game["mobilising_armies_cave_gold_0"] = 200
        for (slot in 1..2) {
            val squad = squad(game, colour, slot)
            Hoard.collect(game, squad, cave)
            squad.tele(cave.tile.add(-2, -2))
        }

        tick(11)
        assertEquals(0, game["mobilising_armies_cave_gold_0", -1])
        assertEquals("mobilising_armies_cave_entrance_2", caves(game).first().id)
        assertEquals("A cave you're collecting from is now empty. It'll be replenished in a while.", player["mobilising_armies_chat_line", ""])
        tick(10)
        assertEquals(200, game["mobilising_armies_gold_$colour", 0])
        assertEquals("gold", squad(game, colour, 1)["mobilising_armies_order", ""])

        // About three minutes later
        game["mobilising_armies_cave_refill_0"] = game["mobilising_armies_ticks", 0] + 2
        tick(3)
        assertEquals("mobilising_armies_cave_entrance", caves(game).first().id)
        assertEquals(37_500, game["mobilising_armies_cave_gold_0", 0])
        tick(10)
        assertTrue(game["mobilising_armies_gold_$colour", 0] > 200)
    }

    @Test
    fun `Armies level on gold past the target have an even chance of winning`() {
        val (player, _) = hoard()
        val game = player.game()!!
        val teams: List<String> = game["mobilising_armies_teams", emptyList()]
        for (colour in teams) {
            game["mobilising_armies_gold_$colour"] = 100_200
        }
        // The last of those level is picked
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int): Int = until - 1
        })

        tick(5)

        assertTrue(game["mobilising_armies_over", false])
        assertEquals("won", game["mobilising_armies_status_${teams.last()}", ""])
        assertEquals("lost", game["mobilising_armies_status_${teams.first()}", ""])
    }

    @Test
    fun `The army with the most gold past the target wins`() {
        val (player, _) = hoard()
        val game = player.game()!!
        val teams: List<String> = game["mobilising_armies_teams", emptyList()]
        game["mobilising_armies_gold_${teams.first()}"] = 100_000
        game["mobilising_armies_gold_${teams.last()}"] = 100_300

        tick(5)

        assertEquals("won", game["mobilising_armies_status_${teams.last()}", ""])
        // Scenario Scores says how the battle was won
        val scores: List<String> = player["mobilising_armies_scores", emptyList()]
        assertEquals(1, scores.count { it == "End status: Won - objective completed" })
        assertEquals(1, scores.count { it == "End status: Lost - objective completed by another team" })
        assertFalse(scores.contains("End status: Won - last team on the field"))
    }

    @Test
    fun `Squads of a wide formation by a corner tent can all march off`() {
        // Wall, Lefty and Righty reach ten tiles to the side of a tent that stands seven from the island's edge
        for (formation in listOf(2, 6, 7)) {
            val commanders = (1..4).map { commander("f$formation n$it") }
            for (commander in commanders) {
                commander["mobilising_armies_formation"] = formation
            }
            val game = MobilisingArmiesGame.start("hoard", commanders)
            val squads = Squads.squads(game)
            val start = squads.associateWith { it.tile }
            assertEquals(40, squads.size)
            // The formation moves along from the shore rather than piling its end squads up
            assertEquals(40, squads.map { it.tile }.toSet().size, "formation $formation")
            for (squad in squads) {
                assertEquals(game.tile.region, squad.tile.add(1, 1).region)
                Squads.move(squad, game.tile.add(32, 16))
            }

            tick(10)

            for (squad in squads) {
                assertTrue(squad.tile.distanceTo(start.getValue(squad)) >= 4, "formation $formation ${Squads.name(squad)} slot ${squad["mobilising_armies_slot", 0]} is still at ${squad.tile}")
            }
        }
    }

    private fun caves(game: NPC): List<GameObject> = game["mobilising_armies_caves", emptyList()]

    private fun squad(game: NPC, colour: String, slot: Int): NPC = Squads.squads(game, colour).first { it["mobilising_armies_slot", 0] == slot }

    private fun commander(name: String): Player {
        val player = createPlayer(Tile(3872, 5921), name)
        player.inventory.add("dwarf_squad_light")
        for (type in listOf("dwarf_heavy", "dwarf_heavy", "dwarf_heavy", "dwarf_heavy", "goblin_heavy", "goblin_heavy", "goblin_heavy", "elf_heavy", "elf_heavy", "elf_heavy").drop(1)) {
            player.inventory.add(type.replace("_", "_squad_"))
        }
        return player
    }

    /**
     * A Hoard between two players on their own
     */
    private fun hoard(): Pair<Player, Player> {
        val first = commander("first")
        val second = commander("second")
        MobilisingArmiesGame.start("hoard", listOf(first, second))
        tick(8)
        return first to second
    }
}

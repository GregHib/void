package content.minigame.mobilising_armies

import WorldTest
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.game
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

class MobilisingArmiesSiegeTest : WorldTest() {

    @Test
    fun `Breaking through a castle wall wins the siege`() {
        val (player, _) = siege()
        val game = player.game()!!
        val colour: String = player["mobilising_armies_team", "none"]
        player["mobilising_armies_stake"] = 1000
        // The south wall, west of the gate
        val wall = wall(game, 4126, 5853)
        assertEquals("mobilising_armies_castle_wall_2", wall.id)
        val squad = squad(game, colour, 2)
        squad.tele(wall.tile.add(0, -2))
        game["mobilising_armies_wall_south"] = 300
        player.npcOption(squad, "Select")
        tick()

        player.objectOption(wall, "Attack")
        tick(2)
        assertEquals("wall", squad["mobilising_armies_order", ""])
        assertEquals(4, player["mobilising_armies_command_mode", 0])
        assertEquals(1, player["mobilising_armies_orders", 0])
        assertFalse(game["mobilising_armies_over", false])

        tick(20)
        assertTrue(game["mobilising_armies_over", false])
        assertEquals(colour, game["mobilising_armies_breach", ""])
        assertEquals("mobilising_armies_castle_wall_2_stage_4", GameObjects.getLayer(wall.tile, ObjectLayer.GROUND)?.id)
        assertEquals("YOU WON", player["mobilising_armies_result_title", ""])
        assertEquals("One of your units broke into the castle.", player["mobilising_armies_result_reason", ""])
        assertTrue(player["mobilising_armies_result_breakdown", ""].contains("End condition modifier: 150%"))
        assertEquals(3, player["mobilising_armies_scenario_unlocked", 0])
    }

    @Test
    fun `Castle walls crumble as they are battered`() {
        val (player, _) = siege()
        val game = player.game()!!
        val wall = wall(game, 4125, 5854)
        val squad = squad(game, player["mobilising_armies_team", "none"], 2)
        squad.tele(wall.tile.add(-2, 0))
        // Just above three quarters, where the first cracks show
        game["mobilising_armies_wall_west"] = 288_600 * 3 / 4 + 1

        Siege.attackWall(squad, wall)
        tick(6)
        assertEquals("mobilising_armies_castle_wall_stage_1", GameObjects.getLayer(wall.tile, ObjectLayer.GROUND)?.id)
        assertEquals(288_600, game["mobilising_armies_wall_south", 0])
        assertFalse(game["mobilising_armies_over", false])
        // The other sides of the castle stand untouched
        assertEquals("mobilising_armies_castle_wall_2", wall(game, 4126, 5853).id)
        assertEquals("mobilising_armies_castle_wall", wall(game, 4131, 5854).id)
        assertEquals("mobilising_armies_castle_wall", wall(game, 4126, 5858).id)

        // A wall that has crumbled further than its neighbours keeps its own look when they are struck
        game["mobilising_armies_wall_west"] = 288_600 / 4 + 1
        tick(5)
        assertEquals("mobilising_armies_castle_wall_stage_3", wall(game, 4125, 5854).id)
        assertEquals("mobilising_armies_castle_wall_stage_3", wall(game, 4125, 5856).id)
        assertEquals("mobilising_armies_castle_wall_2", wall(game, 4126, 5853).id)
        assertEquals("mobilising_armies_castle_wall", wall(game, 4131, 5854).id)
    }

    @Test
    fun `Four parts brought to where the army hands over build the catapult`() {
        val (player, _) = siege()
        val game = player.game()!!
        val colour: String = player["mobilising_armies_team", "none"]
        val squad = squad(game, colour, 1)
        player.npcOption(squad, "Select")
        tick()

        for ((index, kind) in listOf("wheels", "metal", "wood", "ropes").withIndex()) {
            val pile = pile(game, kind)
            squad.tele(pile.tile.add(2, 0))
            player.objectOption(pile, "Collect")
            tick(2)
            assertEquals(kind, squad["mobilising_armies_carrying", ""])
            assertEquals(15, squad["mobilising_armies_mode", 0])
            // One part a trip
            assertFalse(game["mobilising_armies_part_${kind}_$colour", false])
            squad.tele(spot(game, colour, "deliver"))
            tick(2)
            assertTrue(game["mobilising_armies_part_${kind}_$colour", false])
            assertEquals(index + 1, player["mobilising_armies_orders", 0])
            // The squad waits where it handed over
            assertEquals("idle", squad["mobilising_armies_order", ""])
            assertEquals(0, player["mobilising_armies_command_mode", 0])
            assertEquals(spot(game, colour, "deliver"), squad.tile)
        }
        assertTrue(player["mobilising_armies_siege_wheels", false])
        assertTrue(player["mobilising_armies_siege_rope", false])
        assertEquals("The last catapult piece was delivered. Load the catapult with 4 rocks for it to fire.", player["mobilising_armies_chat_line", ""])
        assertNull(game.get<GameObject>("mobilising_armies_catapult_$colour"))

        // A part the army already has is left where it is
        player.objectOption(pile(game, "wood"), "Collect")
        tick()
        assertEquals("idle", squad["mobilising_armies_order", ""])

        tick(10)
        val catapult: GameObject? = game["mobilising_armies_catapult_$colour"]
        assertNotNull(catapult)
        assertEquals("mobilising_armies_catapult", GameObjects.getLayer(catapult!!.tile, ObjectLayer.GROUND)?.id)
        assertEquals(spot(game, colour, "catapult"), catapult.tile)
        // The squad that brought the last part still stands against it, on open ground
        assertEquals(0, Squads.gap(squad, catapult))
        assertEquals("idle", squad["mobilising_armies_order", ""])
    }

    @Test
    fun `A part the army has by the time it arrives isn't needed`() {
        val (player, _) = siege()
        val game = player.game()!!
        val colour: String = player["mobilising_armies_team", "none"]
        val pile = pile(game, "wheels")
        val first = squad(game, colour, 1)
        val second = squad(game, colour, 2)
        for (squad in listOf(first, second)) {
            squad.tele(pile.tile.add(2, 0))
            Siege.collect(game, squad, pile)
        }
        tick(2)
        first.tele(spot(game, colour, "deliver"))
        tick(2)
        assertEquals("The catapult wheels were collected.", player["mobilising_armies_chat_line", ""])

        second.tele(spot(game, colour, "deliver"))
        tick(2)
        assertEquals("More catapult wheels have been delivered, but no more are required.", player["mobilising_armies_chat_line", ""])
        assertEquals("idle", second["mobilising_armies_order", ""])
        assertFalse(second.contains("mobilising_armies_carrying"))
    }

    @Test
    fun `Every army lines up and hands over where footage shows it`() {
        val players = listOf("first", "second", "third", "fourth").map { commander(it) }
        MobilisingArmiesGame.start("siege", players)
        tick(8)
        val game = players.first().game()!!
        // The front squad of a wedge stands six tiles before the middle of the back row
        val front = mapOf("red" to Tile(4128, 5838), "green" to Tile(4112, 5856), "blue" to Tile(4127, 5869), "yellow" to Tile(4143, 5855))
        val deliver = mapOf("red" to Tile(4128, 5833), "green" to Tile(4107, 5856), "blue" to Tile(4129, 5874), "yellow" to Tile(4150, 5855))
        val pile = pile(game, "wood")
        for (player in players) {
            val colour: String = player["mobilising_armies_team", "none"]
            val squad = squad(game, colour, 1)
            assertEquals(front.getValue(colour), squad.tile.minus(game.tile).add(4096, 5824), colour)
            val spot = game.tile.add(deliver.getValue(colour).x - 4096, deliver.getValue(colour).y - 5824)
            squad.tele(pile.tile.add(2, 0))
            Siege.collect(game, squad, pile)
            tick(2)
            // A tile short doesn't count, the squad walks the rest
            squad.tele(spot.add(1, 1))
            tick()
            assertFalse(game["mobilising_armies_part_wood_$colour", false], colour)
            tick(3)
            assertEquals(spot, squad.tile, colour)
            assertTrue(game["mobilising_armies_part_wood_$colour", false], colour)
        }
    }

    @Test
    fun `Catapult fires at the castle with every fourth rock`() {
        val (player, _) = siege()
        val game = player.game()!!
        val colour: String = player["mobilising_armies_team", "none"]
        val squad = squad(game, colour, 1)
        val pile = pile(game, "rocks")

        // Rocks are no use without a catapult
        squad.tele(pile.tile.add(1, 0))
        Siege.collect(game, squad, pile)
        tick(2)
        assertEquals(18, squad["mobilising_armies_mode", 0])
        squad.tele(spot(game, colour, "deliver"))
        tick(2)
        assertEquals("Dwarf squad (light) ($colour) delivered rocks but the catapult is not complete.", player["mobilising_armies_chat_line", ""])
        assertEquals("idle", squad["mobilising_armies_order", ""])

        catapult(game, squad)
        val walls = listOf("north", "east", "south", "west").sumOf { game["mobilising_armies_wall_$it", 0] }
        for (rock in 1..4) {
            // Squads walk onto a pile of rocks
            squad.tele(pile.tile)
            Siege.collect(game, squad, pile)
            tick(2)
            assertEquals("rocks", squad["mobilising_armies_carrying", ""])
            squad.tele(spot(game, colour, "deliver"))
            tick(2)
            if (rock < 4) {
                assertEquals(rock, game["mobilising_armies_rocks_$colour", 0])
            }
            // The squad waits for its commander to send it again
            assertEquals("idle", squad["mobilising_armies_order", ""])
            assertEquals(0, squad["mobilising_armies_mode", -1])
            tick(2)
            assertEquals(spot(game, colour, "deliver"), squad.tile)
            assertFalse(squad.contains("mobilising_armies_carrying"))
            if (rock < 4) {
                assertEquals("You need to load ${4 - rock} more rocks before the catapult will fire.", player["mobilising_armies_chat_line", ""])
                assertEquals(rock, player["mobilising_armies_siege_rocks", 0])
            }
        }
        // It fires on the round after the fourth rock, not as the rock arrives
        tickIf(5) { game["mobilising_armies_rocks_$colour", 0] == 4 }
        assertEquals(0, game["mobilising_armies_rocks_$colour", 0])
        assertEquals(walls - 7800, listOf("north", "east", "south", "west").sumOf { game["mobilising_armies_wall_$it", 0] })
        assertEquals(0, player["mobilising_armies_siege_rocks", 0])
    }

    @Test
    fun `Turret mages strike squads by the castle walls`() {
        val (player, _) = siege()
        val game = player.game()!!
        val colour: String = player["mobilising_armies_team", "none"]
        val near = squad(game, colour, 2)
        val stacked = squad(game, colour, 3)
        val far = squad(game, colour, 4)
        val spot = wall(game, 4126, 5853).tile.add(0, -3)
        near.tele(spot)
        stacked.tele(spot)

        tick(5)
        // Footage, 2010: one hit of 275 to 539 a round on each stack
        val lost = 20200 - near["mobilising_armies_life_points", 0] - stacked["mobilising_armies_life_points", 0]
        assertTrue(lost in 275..539, "lost $lost")
        assertEquals(10100, far["mobilising_armies_life_points", 0])
    }

    @Test
    fun `Enemy catapults can be destroyed`() {
        val (player, enemy) = siege()
        val game = player.game()!!
        val colour: String = player["mobilising_armies_team", "none"]
        val other: String = enemy["mobilising_armies_team", "none"]
        val hauler = squad(game, colour, 1)
        catapult(game, hauler)
        val catapult: GameObject = game["mobilising_armies_catapult_$colour"]!!
        game["mobilising_armies_catapult_life_$colour"] = 100
        val own = squad(game, colour, 2)
        player.npcOption(own, "Select")
        tick()
        player.objectOption(catapult, "Attack")
        tick(2)
        assertEquals("Game: You can't attack your own catapult.", player["mobilising_armies_chat_line", ""])
        assertEquals("idle", own["mobilising_armies_order", ""])

        val attacker = squad(game, other, 2)
        attacker.tele(catapult.tile.add(-2, 0))
        enemy.npcOption(attacker, "Select")
        tick()
        enemy.objectOption(catapult, "Attack")
        tick(2)
        assertEquals("catapult", attacker["mobilising_armies_order", ""])
        assertEquals(20, enemy["mobilising_armies_command_mode", 0])
        tick(10)

        assertNull(game.get<GameObject>("mobilising_armies_catapult_$colour"))
        assertNull(GameObjects.getLayer(catapult.tile, ObjectLayer.GROUND))
        // It has to be built again from all four parts
        assertFalse(game["mobilising_armies_part_wheels_$colour", false])
        assertFalse(player["mobilising_armies_siege_wheels", false])
        assertEquals("idle", attacker["mobilising_armies_order", ""])
    }

    @Test
    fun `An army that breaks in as its last squad falls wins`() {
        val (player, enemy) = siege()
        val game = player.game()!!
        val colour: String = player["mobilising_armies_team", "none"]
        game["mobilising_armies_breach"] = colour
        for (squad in Squads.squads(game, colour)) {
            SquadCombat.hit(game, squad, 99_999, enemy["mobilising_armies_team", "none"])
        }
        tick(5)

        assertEquals("won", game["mobilising_armies_status_$colour", ""])
        assertEquals("YOU WON", player["mobilising_armies_result_title", ""])
        assertEquals("YOU LOST", enemy["mobilising_armies_result_title", ""])
    }

    /**
     * Brings the four parts home without the walking
     */
    private fun catapult(game: NPC, squad: NPC) {
        for (kind in listOf("wheels", "metal", "wood", "ropes")) {
            val pile = pile(game, kind)
            squad.tele(pile.tile.add(2, 0))
            Siege.collect(game, squad, pile)
            tick(2)
            squad.tele(spot(game, squad["mobilising_armies_team", ""], "deliver"))
            tick(2)
        }
        tick(10)
        assertNotNull(game.get<GameObject>("mobilising_armies_catapult_${squad["mobilising_armies_team", ""]}"))
    }

    /**
     * One of an army's tiles of the mobilising_armies_siege_armies table on the battle's copy of the island
     */
    private fun spot(game: NPC, colour: String, column: String): Tile = game.tile.add(Rows.get("mobilising_armies_siege_armies.$colour").tile(column).delta(Tile(4096, 5824)))

    private fun wall(game: NPC, x: Int, y: Int): GameObject = GameObjects.getLayer(game.tile.add(x - 4096, y - 5824), ObjectLayer.GROUND)!!

    private fun pile(game: NPC, kind: String): GameObject = game["mobilising_armies_piles", emptyList<GameObject>()].first { it.id == "mobilising_armies_pile_of_$kind" }

    private fun squad(game: NPC, colour: String, slot: Int): NPC = Squads.squads(game, colour).first { it["mobilising_armies_slot", 0] == slot }

    private fun commander(name: String): Player {
        val player = createPlayer(Tile(4128, 5921), name)
        player.inventory.add("dwarf_squad_light")
        for (type in listOf("dwarf_heavy", "dwarf_heavy", "dwarf_heavy", "dwarf_heavy", "goblin_heavy", "goblin_heavy", "goblin_heavy", "elf_heavy", "elf_heavy", "elf_heavy").drop(1)) {
            player.inventory.add(type.replace("_", "_squad_"))
        }
        return player
    }

    @Test
    fun `The controller stays in the corner of the island when npcs wander`() {
        Settings.load(mapOf("world.npcs.randomWalk" to "true"))
        try {
            val (player, _) = siege()
            val game = player.game()!!
            val corner = game.tile
            tick(200)
            assertEquals(EmptyMode, game.mode)
            assertEquals(corner, game.tile)
        } finally {
            Settings.load(mapOf("world.npcs.randomWalk" to "false"))
        }
    }

    /**
     * A Siege between two players on their own
     */
    private fun siege(): Pair<Player, Player> {
        val first = commander("first")
        val second = commander("second")
        MobilisingArmiesGame.start("siege", listOf(first, second))
        tick(8)
        return first to second
    }
}

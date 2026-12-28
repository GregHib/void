package content.minigame.mobilising_armies

import FakeRandom
import WorldTest
import content.bot.BotManager
import content.bot.isBot
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.game
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.client.instruction.InstructionHandlers
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.network.client.instruction.InteractInterfaceTile
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class MobilisingArmiesBotTest : WorldTest() {

    @Test
    fun `A bot takes the empty seat when one player waits and leaves after the battle`() {
        val mina = createNPC("junior_cadet_mina", Tile(4000, 5917))
        val player = waiting("solo")
        player["mobilising_armies_rank"] = 150

        mina["mobilising_armies_countdown"] = 2
        tick(3)

        val game = player.game()
        assertNotNull(game)
        val teams: List<String> = game!!["mobilising_armies_teams", emptyList()]
        assertEquals(2, teams.size)
        val bot = MobilisingArmiesGame.commander(game, teams.first { it != player["mobilising_armies_team", "none"] })
        assertNotNull(bot)
        assertTrue(bot!!.isBot)
        assertTrue(bot.name.isNotBlank())
        assertTrue(bot["mobilising_armies_rank", 0] in 125..175)
        assertEquals(10, Squads.squads(game, bot["mobilising_armies_team", "none"]).size)
        assertTrue(Tables.get("mobilising_armies_special_units").rows().sumOf { bot["mobilising_armies_${it.rowId}", 0] } <= 5)
        assertEquals(2, Players.size)

        // The player's army is wiped out
        for (squad in Squads.squads(game, player["mobilising_armies_team", "none"])) {
            squad["mobilising_armies_life_points"] = 0
        }
        tick(20)

        assertEquals(listOf(player), Players.toList())
        assertFalse(NPCs.contains(game))
        assertTrue(player.get<List<String>>("mobilising_armies_scores")!!.any { it.startsWith("Squads left: 10/10") })
    }

    @Test
    fun `Commanders keep clear of names of bots logging in and are never saved`() {
        val loading = get<BotManager>().loading
        Settings.load(mapOf("bots.numberedNames" to "true"))
        try {
            loading.add("Bot 1")
            val bot = MobilisingArmiesBot.fill("conflict", listOf(createPlayer(Tile(4000, 5921)))).single()
            assertEquals("Bot 2", bot.accountName)
            assertTrue(bot.contains("unsaved"))
        } finally {
            loading.clear()
            Settings.load(mapOf("bots.numberedNames" to "false"))
        }
    }

    @Test
    fun `Bots never take a seat from a waiting player`() {
        val mina = createNPC("junior_cadet_mina", Tile(4000, 5917))
        val players = listOf(waiting("first"), waiting("second"), waiting("third"))

        mina["mobilising_armies_countdown"] = 2
        tick(3)

        val seated = players.filter { it.game() != null }
        assertEquals(2, seated.size)
        assertEquals(3, Players.size)
        assertEquals(1, (players - seated.toSet()).single()["mobilising_armies_priority", 0])
        assertTrue(MobilisingArmiesBot.fill("conflict", seated).isEmpty())
    }

    @Test
    fun `Seats stay empty without bot fill`() {
        val mina = createNPC("junior_cadet_mina", Tile(4000, 5917))
        Settings.load(mapOf("mobilisingArmies.botFill" to "false"))
        try {
            val player = waiting("solo")
            mina["mobilising_armies_countdown"] = 2
            tick(3)
            // A battle takes two armies
            assertNull(player.game())
            assertEquals(1, Players.size)

            val second = waiting("second")
            mina["mobilising_armies_countdown"] = 2
            tick(3)
            assertNotNull(player.game())
            assertEquals(player.game(), second.game())
            assertEquals(2, Players.size)
        } finally {
            Settings.load(mapOf("mobilisingArmies.botFill" to "true"))
        }
    }

    @Test
    fun `A bot that isn't seated logs out`() {
        val bots = MobilisingArmiesBot.fill("conflict", emptyList())
        assertEquals(2, bots.size)
        assertEquals(2, Players.size)
        tick(4)
        assertEquals(0, Players.size)
    }

    @Test
    fun `Bots give move, attack and scenario orders as a player does`() {
        setRandom(Random(3))
        val bots = MobilisingArmiesBot.fill("siege", emptyList())
        val game = MobilisingArmiesGame.start("siege", bots)
        // Orders come and go as squads are defeated and catapults built, so each is looked for over the whole time
        val collected = mutableSetOf<String>()
        val battered = mutableSetOf<String>()
        repeat(150) {
            tick()
            for (bot in bots) {
                val squads = Squads.squads(game, bot["mobilising_armies_team", "none"])
                if (squads.any { it["mobilising_armies_order", ""] == "collect" }) {
                    collected.add(bot.name)
                }
                if (squads.any { it["mobilising_armies_order", ""] == "wall" }) {
                    battered.add(bot.name)
                }
            }
        }

        for (bot in bots) {
            val squads = Squads.squads(game, bot["mobilising_armies_team", "none"])
            // The squad a commander ordered last stays selected, until it is defeated
            assertTrue(!bot.contains("mobilising_armies_selected") || squads.any { it.index == bot["mobilising_armies_selected", -1] }, bot.name)
            assertTrue(bot.name in collected, bot.name)
            assertTrue(bot.name in battered, bot.name)
            // Only orders a commander gives are counted, moving doesn't
            assertTrue(bot["mobilising_armies_orders", 0] >= 5, bot.name)
        }
        // Squads gathered before the wall rather than each walking up to it alone
        tick(100)
        assertTrue(Squads.squads(game).filter { it["mobilising_armies_order", ""] == "wall" }.groupBy { it.tile }.values.any { it.size >= 3 })

        setRandom(Random(3))
        val pair = MobilisingArmiesBot.fill("conflict", emptyList())
        val conflict = MobilisingArmiesGame.start("conflict", pair)
        tickIf(300) { Squads.squads(conflict).none { it["mobilising_armies_order", ""] == "attack" } }
        tick(100)
        assertTrue(pair.all { it["mobilising_armies_orders", 0] > 0 })
    }

    @Test
    fun `Bots send a squad distracted while hauling for the catapult out again`() = distractHauler("siege", "mobilising_armies_carrying", "collect")

    @Test
    fun `Bots send a squad distracted while carrying TzHaar out again`() = distractHauler("rescue", "mobilising_armies_tzhaar", "rescue")

    /**
     * Stops the first squad with a [load] with a distractor and waits for its bot to give it an [order] again
     */
    private fun distractHauler(scenario: String, load: String, order: String) {
        setRandom(Random(3))
        val bots = MobilisingArmiesBot.fill(scenario, emptyList())
        val game = MobilisingArmiesGame.start(scenario, bots)
        tickIf(200) { Squads.squads(game).none { it.contains(load) } }
        val squad = Squads.squads(game).first { it.contains(load) }
        val enemy = bots.first { it["mobilising_armies_team", ""] != squad["mobilising_armies_team", ""] }
        enemy["mobilising_armies_distractor"] = 1
        val button = InterfaceDefinitions.getComponent("mobilising_armies_side_special", "distract")!!
        get<InstructionHandlers>().handle(enemy, InteractInterfaceTile(squad.tile.x, squad.tile.y, button.id shr 16, button.id and 0xffff, -1, -1))
        tick(3)
        assertTrue(SpecialUnits.distracted(squad))
        assertTrue(squad.contains(load))
        tickIf(60) { SpecialUnits.distracted(squad) }

        // An empty fissure takes 100 ticks to fill again
        tickIf(200) { squad["mobilising_armies_order", ""] == "idle" }

        assertTrue(squad["mobilising_armies_life_points", 0] > 0)
        assertTrue(squad["mobilising_armies_order", ""] == order, squad["mobilising_armies_order", ""])
    }

    @Test
    fun `Bots play a whole Conflict`() {
        setRandom(Random(11))
        val bots = MobilisingArmiesBot.fill("conflict", emptyList())
        for ((index, bot) in bots.withIndex()) {
            bot["mobilising_armies_bot_difficulty"] = if (index == 0) "hard" else "easy"
        }
        val game = MobilisingArmiesGame.start("conflict", bots)
        val ranks = bots.associateWith { it["mobilising_armies_rank", 0] }
        tickIf(3100) { !game["mobilising_armies_over", false] }

        val teams: List<String> = game["mobilising_armies_teams", emptyList()]
        assertEquals(1, teams.count { game["mobilising_armies_status_$it", ""] == "won" })
        assertEquals(1, teams.count { Squads.squads(game, it).isEmpty() })
        assertTrue(game["mobilising_armies_ticks", 0] < 3000)
        assertTrue(bots.all { it["mobilising_armies_settled", false] })
        assertTrue(bots.any { it["mobilising_armies_rank", 0] > ranks.getValue(it) })
        // Bots are kept off the scoreboard
        assertTrue(MobilisingArmiesScoreboard.entries.none { entry -> bots.any { it.name == entry.name } })
        tick(12)
        assertEquals(0, Players.size)
        assertFalse(NPCs.contains(game))
    }

    @Test
    fun `Squads find their way between the caves of Hoard`() {
        val game = MobilisingArmiesGame.start("hoard", listOf(commander("first"), commander("second")))
        for ((from, to) in listOf(Tile(32, 19) to Tile(28, 51), Tile(28, 51) to Tile(32, 19), Tile(11, 29) to Tile(46, 28))) {
            val squad = Squads.spawn(game, "yellow", 1, "dwarf_light", game.tile.add(from.x, from.y), Direction.NORTH)
            val target = game.tile.add(to.x, to.y)
            tick()
            var ticks = 0
            while (squad.tile != target && ticks++ < 150) {
                if (squad.mode == EmptyMode) {
                    squad.walkTo(target)
                }
                tick()
            }
            assertEquals(to, Tile(squad.tile.x - game.tile.x, squad.tile.y - game.tile.y), "from $from")
            NPCs.remove(squad)
        }
    }

    @Test
    fun `Wide formations keep to the land`() {
        val players = listOf("first", "second", "third", "fourth").map { name -> commander(name).also { it["mobilising_armies_formation"] = 2 } }
        val game = MobilisingArmiesGame.start("hoard", players)

        val squads = Squads.squads(game)
        assertEquals(40, squads.size)
        for (squad in squads) {
            assertEquals(game.tile.region, squad.tile.region, squad.id)
            assertFalse(Collisions.check(squad.tile, CollisionFlag.FLOOR), squad.id)
        }
    }

    @Test
    fun `Squads striking each other in the same round both land their blow`() {
        val game = MobilisingArmiesGame.start("conflict", listOf(commander("first"), commander("second")))
        tick(8)
        // No strike is blocked
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1

            override fun nextInt(from: Int, until: Int) = until - 1
        })
        for ((first, second) in listOf("red" to "blue", "blue" to "red")) {
            // Whichever army's squad is looked at first, the other strikes back before it falls
            val one = strong(game, first)
            val other = strong(game, second)
            other.tele(one.tile.addY(2))
            one["mobilising_armies_life_points"] = 1
            other["mobilising_armies_life_points"] = 1
            Squads.attack(one, other)
            Squads.attack(other, one)
            tickIf(60) { one["mobilising_armies_life_points", 0] > 0 && other["mobilising_armies_life_points", 0] > 0 }
            assertEquals(0, one["mobilising_armies_life_points", 0], "$first first")
            assertEquals(0, other["mobilising_armies_life_points", 0], "$first first")
        }
    }

    @Test
    fun `A bot robs any of the armies level in the lead`() {
        val picks = mutableListOf<Boolean>()
        for (seed in 1..6) {
            setRandom(Random(seed))
            val players = listOf("first", "second", "third").map { commander("$it$seed") }
            val bot = MobilisingArmiesBot.fill("rescue", players).single()
            // New players are given an easy bot, which doesn't rob until it is well behind
            bot["mobilising_armies_bot_difficulty"] = "normal"
            val game = MobilisingArmiesGame.start("rescue", players + bot)
            tick(8)
            // Each of the other armies has rescued one TzHaar
            for (player in players) {
                val colour: String = player["mobilising_armies_team", "none"]
                val squad = Squads.squads(game, colour).first()
                // The bot's squads may have emptied a fissure already
                val fissure = game.get<List<GameObject>>("mobilising_armies_fissures")!!.first { it.id == "mobilising_armies_tzhaar" }
                Rescue.rescue(game, squad, fissure)
                squad.tele(fissure.tile)
                tick(2)
                squad.tele(game.tile.add(Rows.get("mobilising_armies_rescue_stock.$colour").tileList("tiles").first().delta(Tile(3712, 5824))))
                tick(2)
                Squads.stop(squad)
                assertEquals(1, game["mobilising_armies_tzhaar_$colour", 0])
            }
            val own: String = bot["mobilising_armies_team", "none"]
            // A bot only robs an army that isn't behind its own, which may have rescued several by now
            tickIf(200) {
                game["mobilising_armies_tzhaar_$own"] = 0
                Squads.squads(game, own).none { it["mobilising_armies_order", ""] == "steal" }
            }
            val victim: String = Squads.squads(game, own).first { it["mobilising_armies_order", ""] == "steal" }["mobilising_armies_victim", ""]
            picks.add(victim == game["mobilising_armies_teams", emptyList<String>()].first { it != own })
        }
        // Not the first of them in the order the armies are listed every time
        assertTrue(picks.contains(false))
    }

    private fun strong(game: NPC, colour: String): NPC = Squads.squads(game, colour).first { it["mobilising_armies_type", ""] == "dwarf_heavy" }

    private fun commander(name: String): Player {
        val player = createPlayer(Tile(4000, 5921), name)
        repeat(5) {
            player.inventory.add("dwarf_squad_heavy")
            player.inventory.add("goblin_squad_light")
        }
        return player
    }

    private fun waiting(name: String): Player {
        val player = commander(name)
        player["mobilising_armies_scenario"] = "conflict"
        player["mobilising_armies_waiting"] = true
        return player
    }
}

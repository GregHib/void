package content.bot

import WorldTest
import content.bot.allocation.BotProvisioner
import content.bot.allocation.BotSpawns
import content.minigame.soul_wars.SoulWars
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.koin.test.get
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.MapDefinitions
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class SoulWarsBotsTest : WorldTest() {

    private lateinit var nomad: NPC
    private lateinit var destruction: NPC
    private lateinit var manager: BotManager
    private lateinit var provisioner: BotProvisioner
    private val configuredMinimum = Settings["soulWars.minPlayers", 10]
    private var count = 0

    @BeforeEach
    fun setup() {
        Settings.load(mapOf("soulWars.minPlayers" to "1", "soulWars.lobbyMinutes" to "1", "soulWars.gameMinutes" to "20"))
        val maps = get<MapDefinitions>()
        for (x in 1792..1983 step 8) {
            for (y in 3144..3279 step 8) {
                val zone = Zone(x shr 3, y shr 3, 0)
                maps.loadZone(zone, zone, 0)
            }
        }
        nomad = createNPC("nomad_soul_wars", Tile(1892, 3177))
        createNPC("avatar_of_creation_soul_wars", Tile(1805, 3208))
        destruction = createNPC("avatar_of_destruction_soul_wars", Tile(1965, 3249))
        for ((x, y) in listOf(1875 to 3207, 1878 to 3210, 1880 to 3206, 1882 to 3208, 1886 to 3207, 1891 to 3208)) {
            createNPC("soul_wars_jelly", Tile(x, y))
        }
        setRandom(Random(7))
        manager = scripts.filterIsInstance<BotCommands>().single().manager
        provisioner = BotProvisioner(manager::activity)
    }

    @AfterEach
    fun restore() {
        Settings.load(mapOf("soulWars.minPlayers" to configuredMinimum.toString()))
    }

    @Test
    fun `Allocation keeps the two teams the same size`() {
        val allocation = BotSpawns.get("soul_wars")
        val members = mutableListOf<Bot>()
        repeat(100) {
            val bot = Bot(createPlayer(name = "sw_allocated_${count++}"))
            bot.allocation = allocation.id
            bot.role = allocation.allocate(members)?.id
            members.add(bot)
        }
        assertEquals(50, members.count { it.role!!.contains("blue") })
        assertEquals(50, members.count { it.role!!.contains("red") })
    }

    @Test
    fun `Fighters join their team and reach the obelisk once a game starts`() {
        val bots = startGame(listOf("soul_wars_blue_fighter_obelisk", "soul_wars_red_fighter_obelisk"))
        until(400, bots) { bots.any { it.tile !in Areas["soul_wars_obelisk_control"] } }
    }

    @Test
    fun `Fighters reach both graveyards`() {
        val bots = startGame(listOf("soul_wars_blue_fighter_east_graveyard", "soul_wars_red_fighter_west_graveyard"))
        until(600, bots) { bots[0].tile !in Areas["soul_wars_east_graveyard_control"] || bots[1].tile !in Areas["soul_wars_west_graveyard_control"] }
    }

    @Test
    fun `Collectors gather soul fragments and weaken the enemy avatar at their team's obelisk`() {
        val bots = startGame(listOf("soul_wars_blue_collector_jelly", "soul_wars_blue_fighter_obelisk", "soul_wars_red_fighter_west_graveyard", "soul_wars_red_fighter_east_graveyard"))
        // With the other team kept away the fighter wins the obelisk by standing at it
        manager.remove(bots[2].bot)
        manager.remove(bots[3].bot)
        until(3000, bots) { destruction["soul_wars_level", 100] == 100 }
        assertTrue(destruction["soul_wars_level", 100] < 100)
    }

    @Test
    fun `Slayers attack the enemy avatar once its level has been brought down`() {
        val bots = startGame(listOf("soul_wars_blue_slayer", "soul_wars_red_fighter_west_graveyard"))
        manager.remove(bots[1].bot)
        destruction["soul_wars_level"] = 80
        val full = destruction.levels.get(Skill.Constitution)
        until(1500, bots) { destruction.levels.get(Skill.Constitution) == full }
    }

    @Test
    fun `Bots go back to their waiting rooms once a game ends`() {
        Settings.load(mapOf("soulWars.minPlayers" to "1", "soulWars.lobbyMinutes" to "1", "soulWars.gameMinutes" to "1"))
        val bots = startGame(listOf("soul_wars_blue_fighter_obelisk", "soul_wars_red_fighter_obelisk"))
        until(200, bots) { SoulWars.gameActive() }
        until(200, bots) { bots[0].tile !in Areas["soul_wars_blue_waiting_room"] || bots[1].tile !in Areas["soul_wars_red_waiting_room"] }
    }

    private fun startGame(roles: List<String>): List<Player> {
        val bots = roles.map { spawn(it) }
        until(100, bots) { bots.any { it["soul_wars_team", ""].isEmpty() } }
        until(200, bots) { !SoulWars.gameActive() }
        return bots
    }

    private fun until(limit: Int, bots: List<Player>, block: () -> Boolean) {
        var remaining = limit
        while (block()) {
            check(remaining-- > 0) { "Exceeded tick limit $limit\n${describe(bots)}" }
            tick()
        }
    }

    private fun describe(bots: List<Player>) = bots.joinToString("\n") { player ->
        val bot = player.bot
        "${player.accountName} ${player.tile} team=${player["soul_wars_team", ""]} inv=${player.inventory.items.filter { it.isNotEmpty() }.groupingBy { it.id }.eachCount()} frames=${bot.frames.map { "${it.behaviour.id}[${it.index}]=${it.state}" }}"
    }

    private fun spawn(roleId: String): Player {
        val allocation = BotSpawns.get("soul_wars")
        val role = allocation.role(roleId)!!
        val player = createPlayer(Areas["soul_wars_bot_spawn"].random(), name = "sw_bot_${count++}")
        val bot = Bot(player)
        player["bot"] = bot
        bot.allocation = allocation.id
        bot.role = role.id
        provisioner.provision(bot, role, allocation.config.starterItems)
        manager.add(bot)
        bot.pinned = role.activity
        bot.available.clear()
        bot.available.add(role.activity)
        manager.assign(bot, role.activity)
        return player
    }
}

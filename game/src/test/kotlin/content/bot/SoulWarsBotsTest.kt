package content.bot

import WorldTest
import content.bot.allocation.BotProvisioner
import content.bot.allocation.BotSpawns
import content.bot.behaviour.action.BotLeash
import content.entity.combat.target
import content.minigame.soul_wars.SoulWars
import content.skill.magic.spell.spell
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.koin.test.get
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.MapDefinitions
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Area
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
        // One bot on its own can go a whole game without getting through its defence
        destruction.levels.set(Skill.Defence, 1)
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

    @Test
    fun `Medics bandage wounded team-mates`() {
        val bots = startGame(listOf("soul_wars_blue_medic", "soul_wars_red_fighter_west_graveyard", "soul_wars_blue_fighter_obelisk", "soul_wars_red_fighter_east_graveyard"))
        val (medic, _, mate) = bots
        for (other in bots.drop(1)) {
            manager.remove(other.bot)
        }
        mate.inventory.clear()
        mate.tele(Tile(1883, 3228))
        until(1000, bots) { medic.inventory.count("bandages_soul_wars") < 18 }
        mate.levels.set(Skill.Constitution, mate.levels.getMax(Skill.Constitution) / 2)
        until(200, bots) { mate.levels.getPercent(Skill.Constitution) < 80 }
    }

    @Test
    fun `Bots take a full set of bandages from either side of their table`() {
        val bots = startGame(listOf("soul_wars_blue_fighter_obelisk", "soul_wars_red_fighter_obelisk"))
        until(400, bots) { bots.any { it.inventory.count("bandages_soul_wars") < 10 || it.inventory.count("explosive_potion_soul_wars") < 2 } }
    }

    @Test
    fun `Engineers set up barricades and blow up the enemy's`() {
        val bots = startGame(listOf("soul_wars_blue_engineer", "soul_wars_red_fighter_west_graveyard"))
        manager.remove(bots[1].bot)
        val enemy = createNPC("soul_wars_barricade_red", Tile(1893, 3230))
        until(2000, bots) { NPCs.none { it.id == "soul_wars_barricade_blue" && it.tile in Areas["soul_wars_blue_barricade_line"] } }
        until(1000, bots) { NPCs.indexed(enemy.index) === enemy }
    }

    @Test
    fun `Gravediggers bury bones to raise their avatar's level`() {
        val bots = startGame(listOf("soul_wars_red_gravedigger", "soul_wars_blue_fighter_west_graveyard"))
        manager.remove(bots[1].bot)
        destruction["soul_wars_level"] = 50
        repeat(5) {
            FloorItems.add(Tile(1884 + it, 3226), "bones_soul_wars", disappearTicks = 3000)
        }
        // From the far corner they're out of sight
        until(600, bots) { bots[0].tile !in Areas["soul_wars_obelisk_control"] && bots[0].inventory.count("bones_soul_wars") == 0 }
        bots[0].tele(Tile(1893, 3238))
        until(3000, bots) { bots[0].inventory.count("bones_soul_wars") < 3 }
        until(2000, bots) { bots[0].inventory.contains("bones_soul_wars") }
        assertTrue(destruction["soul_wars_level", 100] > 50)
    }

    @Test
    fun `Fighters don't chase anyone away from their post`() {
        val bots = startGame(listOf("soul_wars_blue_fighter_west_graveyard", "soul_wars_red_fighter_obelisk"))
        val (fighter, target) = bots
        manager.remove(target.bot)
        target["auto_retaliate"] = false
        until(1000, bots) { fighter.tile !in Areas["soul_wars_west_graveyard_control"] }
        tick(30)
        target.tele(Tile(1844, 3224))
        until(200, bots) { fighter.target != target }
        // Kept just out of reach, further from the graveyard each time
        for (x in 1850..1866 step 4) {
            target.tele(Tile(x, 3220))
            target.levels.set(Skill.Constitution, target.levels.getMax(Skill.Constitution))
            tick(6)
        }
        assertTrue(fighter.tile in Areas["soul_wars_west_graveyard_guard"], describe(bots))
        until(100, bots) { fighter.tile !in Areas["soul_wars_west_graveyard_control"] }
    }

    @Test
    fun `Collectors carry prayer restores for a whole game`() {
        val collector = spawn("soul_wars_blue_collector_jelly")
        assertEquals(5, collector.inventory.count("super_restore_4"))
    }

    @Test
    fun `Fighters leave the graveyard they come back to life in when it's their post`() {
        val bots = startGame(listOf("soul_wars_blue_fighter_west_graveyard", "soul_wars_red_fighter_obelisk"))
        manager.remove(bots[1].bot)
        until(1000, bots) { bots[0].tile !in Areas["soul_wars_west_graveyard_control"] }

        bots[0].tele(Tile(1842, 3218))

        until(100, bots) { bots[0].tile in Areas["soul_wars_west_graveyard"] }
        assertTrue(bots[0].tile in Areas["soul_wars_west_graveyard_control"], describe(bots))
    }

    @Test
    fun `Magic fighters cast spells`() {
        val bots = startGame(listOf("soul_wars_blue_fighter_obelisk_magic", "soul_wars_red_fighter_obelisk"))
        val (mage, target) = bots
        manager.remove(target.bot)
        until(1000, bots) { mage.tile !in Areas["soul_wars_obelisk_control"] }
        target.tele(Tile(1884, 3226))

        until(100, bots) { mage.target != target }
        until(20, bots) { mage.spell.isBlank() && !mage.contains("autocast") }
    }

    @Test
    fun `Engineers leave the barricade they set up standing`() {
        val bots = startGame(listOf("soul_wars_blue_engineer", "soul_wars_red_fighter_west_graveyard"))
        manager.remove(bots[1].bot)
        fun barricade() = NPCs.firstOrNull { it.id == "soul_wars_barricade_blue" }
        until(2000, bots) { barricade() == null }
        val barricade = barricade()

        until(600, bots) { bots[0].tile !in Areas["soul_wars_blue_supplies"] }

        assertEquals(barricade, barricade())
    }

    @Test
    fun `Slayers attack the avatar together`() {
        val bots = startGame(listOf("soul_wars_blue_slayer", "soul_wars_red_fighter_obelisk", "soul_wars_blue_slayer", "soul_wars_red_fighter_obelisk"))
        for (index in listOf(1, 3)) {
            manager.remove(bots[index].bot)
        }
        destruction["soul_wars_level"] = 80
        for (skill in listOf(Skill.Attack, Skill.Magic, Skill.Ranged, Skill.Strength)) {
            destruction.levels.set(skill, 1)
        }

        until(1500, bots) { bots[0].target != destruction || bots[2].target != destruction }
    }

    @Test
    fun `Slayers leave a fight at the obelisk once the avatar can be wounded`() {
        val bots = startGame(listOf("soul_wars_blue_slayer", "soul_wars_red_fighter_obelisk"))
        val (slayer, target) = bots
        manager.remove(target.bot)
        until(1000, bots) { slayer.tile !in Areas["soul_wars_obelisk_control"] }
        target.tele(Tile(1884, 3226))
        until(200, bots) { slayer.target != target }

        destruction["soul_wars_level"] = 80

        until(200, bots) {
            // Never beaten, so the fight wouldn't end by itself
            target.levels.set(Skill.Constitution, 5000)
            slayer.tile !in Areas["soul_wars_red_avatar"]
        }
    }

    @Test
    fun `Bots holding quiet ground aren't thrown out`() {
        val bots = startGame(listOf("soul_wars_blue_fighter_west_graveyard", "soul_wars_red_fighter_east_graveyard"))

        tick(900)

        assertTrue(bots.all { SoulWars.team(it) != null }, describe(bots))
    }

    @Test
    fun `Bots attack anyone they can reach from the ground they guard`() {
        val bots = startGame(listOf("soul_wars_blue_fighter_west_graveyard_magic", "soul_wars_red_fighter_obelisk"))
        val (mage, target) = bots
        manager.remove(target.bot)
        until(1000, bots) { mage.tile !in Areas["soul_wars_west_graveyard_control"] }
        tick(30)
        mage.tele(Tile(1846, 3218))
        target.tele(Tile(1854, 3218))
        assertFalse(target.tile in Areas["soul_wars_west_graveyard_guard"])

        until(60, bots) { mage.target != target }

        assertTrue(mage.tile in Areas["soul_wars_west_graveyard_guard"])
    }

    @Test
    fun `Fighters who have stepped off the ground they guard don't chase any further`() {
        val bots = startGame(listOf("soul_wars_blue_fighter_west_graveyard", "soul_wars_red_fighter_obelisk"))
        assertLetsGo(bots, Areas["soul_wars_west_graveyard_control"], Tile(1850, 3218), Tile(1855, 3218), Tile(1862, 3218))
    }

    @Test
    fun `Engineers don't chase anyone away from the obelisk`() {
        val bots = startGame(listOf("soul_wars_blue_engineer", "soul_wars_red_fighter_west_graveyard"))
        assertLetsGo(bots, Areas["soul_wars_obelisk_guard"], Tile(1897, 3230), Tile(1901, 3230), Tile(1908, 3230))
    }

    /**
     * Has the first of [bots] fight the second at [near], then moves them [out] of the ground it guards with its target further [away]
     */
    private fun assertLetsGo(bots: List<Player>, post: Area, near: Tile, out: Tile, away: Tile) {
        val (bot, target) = bots
        manager.remove(target.bot)
        until(2000, bots) { bot.tile !in post }
        until(300, bots) {
            target.levels.set(Skill.Constitution, 5000)
            if (target.tile != near) {
                target.tele(near)
            }
            bot.mode !is CombatMovement
        }
        bot.tele(out)
        target.tele(away)
        // Teleporting ends a fight
        bot.mode = CombatMovement(bot, target)

        tick(2)

        assertFalse(bot.mode is CombatMovement, describe(bots))
        until(60, bots) { bot.tile !in post }
    }

    @Test
    fun `Reach takes diagonals into account`() {
        val fighter = createPlayer(Tile(1886, 3172), name = "sw_reach_${count++}")
        val target = createPlayer(Tile(1887, 3173), name = "sw_reach_${count++}")
        assertFalse(BotLeash.inReach(fighter, target))
        assertTrue(BotLeash.inReach(fighter, target, magic = true))
        target.tele(Tile(1887, 3172))
        tick()
        assertTrue(BotLeash.inReach(fighter, target))
    }

    @Test
    fun `Players go into a game before bots who have waited longer`() {
        val bots = listOf("soul_wars_blue_fighter_obelisk", "soul_wars_red_fighter_obelisk").map { spawn(it) }
        until(100, bots) { bots.any { it["soul_wars_team", ""].isEmpty() } }
        bots[0]["soul_wars_priority"] = 5
        val player = waiting("blue")

        until(200, bots) { !SoulWars.gameActive() }

        assertEquals(listOf(player), SoulWars.playing("blue"))
        assertEquals(listOf(bots[1]), SoulWars.playing("red"))
    }

    @Test
    fun `A bot gives up its place to a player left waiting`() {
        val bots = startGame(listOf("soul_wars_blue_fighter_obelisk", "soul_wars_red_fighter_obelisk"))
        val player = waiting("blue")

        until(110, bots) { SoulWars.team(player) == null }

        assertEquals(listOf(player), SoulWars.playing("blue"))
        assertEquals(listOf(bots[1]), SoulWars.playing("red"))
        assertFalse(bots[0].tile in Areas["soul_wars"])
        until(100, bots) { bots[0] !in SoulWars.waiting("blue") }
    }

    private fun waiting(team: String): Player {
        val player = createPlayer(Areas["soul_wars_${team}_waiting_room"].random(), name = "sw_player_${count++}")
        with(SoulWars) { player.joinWaitingRoom(team) }
        return player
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

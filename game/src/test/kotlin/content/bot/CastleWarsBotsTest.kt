package content.bot

import WorldTest
import content.bot.allocation.BotProvisioner
import content.bot.allocation.BotSpawns
import content.entity.combat.underAttack
import content.minigame.castle_wars.CastleWars
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.koin.test.get
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.MapDefinitions
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone

class CastleWarsBotsTest : WorldTest() {

    private lateinit var lanthus: NPC
    private lateinit var manager: BotManager
    private lateinit var provisioner: BotProvisioner

    @BeforeEach
    fun setup() {
        val maps = get<MapDefinitions>()
        for (level in 0..3) {
            for (x in 2360..2447 step 8) {
                for (y in 3064..3144 step 8) {
                    val zone = Zone(x shr 3, y shr 3, level)
                    maps.loadZone(zone, zone, 0)
                }
            }
        }
        for (x in 2360..2440 step 8) {
            for (y in 9472..9536 step 8) {
                val zone = Zone(x shr 3, y shr 3, 0)
                maps.loadZone(zone, zone, 0)
            }
        }
        lanthus = createNPC("lanthus", Tile(2442, 3089))
        manager = scripts.filterIsInstance<BotCommands>().single().manager
        provisioner = BotProvisioner(manager::activity)
    }

    @Test
    fun `Allocation splits bots into attackers and defenders on both teams`() {
        val allocation = BotSpawns.get("castle_wars")
        val members = mutableListOf<Bot>()
        for (i in 0 until 10) {
            val bot = Bot(createPlayer(name = "allocated_$i"))
            bot.allocation = allocation.id
            bot.role = allocation.allocate(members)?.id
            members.add(bot)
        }
        val counts = members.groupingBy { it.role }.eachCount()
        assertEquals(3, counts["castle_wars_saradomin_attacker"])
        assertEquals(2, counts["castle_wars_saradomin_defender"])
        assertEquals(3, counts["castle_wars_zamorak_attacker"])
        assertEquals(2, counts["castle_wars_zamorak_defender"])
    }

    @Test
    fun `Bots are provisioned without a hat or cape so they can enter`() {
        val player = spawn("castle_wars_saradomin_attacker")
        assertTrue(player.equipped(EquipSlot.Hat).isEmpty())
        assertTrue(player.equipped(EquipSlot.Cape).isEmpty())
        assertTrue(player.equipped(EquipSlot.Weapon).isNotEmpty())
        assertTrue(player.inventory.contains("lobster"))
    }

    @Test
    fun `Bots join their team and head to their posts`() {
        val (saradominAttacker, saradominDefender, zamorakAttacker, zamorakDefender) = startGame(ROLES)
        assertEquals("saradomin", saradominAttacker["castle_wars_team", ""])
        assertEquals("zamorak", zamorakDefender["castle_wars_team", ""])

        val posts = mapOf(
            saradominAttacker to "castle_wars_zamorak_gate",
            saradominDefender to "castle_wars_saradomin_gate",
            zamorakAttacker to "castle_wars_saradomin_gate",
            zamorakDefender to "castle_wars_zamorak_gate",
        )
        val reached = mutableSetOf<Player>()
        until(400, posts.keys.toList()) {
            for ((bot, post) in posts) {
                if (bot.tile in Areas[post]) {
                    reached.add(bot)
                }
            }
            reached.size < posts.size
        }
        assertEquals(posts.keys, reached)
    }

    @Test
    fun `Attackers fight the defenders at the enemy gate`() {
        val bots = startGame(ROLES)
        val (saradominAttacker, _, _, zamorakDefender) = bots
        until(500, bots) { !saradominAttacker.underAttack && !zamorakDefender.underAttack }
        assertTrue(saradominAttacker.tile in Areas["castle_wars_zamorak_gate"] || zamorakDefender.tile in Areas["castle_wars_zamorak_gate"])
    }

    @Test
    fun `Bots return to their post after respawning`() {
        val bots = startGame(ROLES)
        val defender = bots[1]
        until(400, bots) { defender.tile !in Areas["castle_wars_saradomin_gate"] }
        defender.levels.drain(Skill.Constitution, 1000)
        until(20, bots) { defender.tile !in Areas["castle_wars_saradomin_start_room"] }
        assertEquals("saradomin_team_cape", defender.equipped(EquipSlot.Cape).id)
        until(200, bots) { defender.tile !in Areas["castle_wars_saradomin_gate"] }
    }

    @Test
    fun `Attackers break down the enemy door when it's undefended`() {
        val bots = startGame(listOf("castle_wars_saradomin_attacker", "castle_wars_saradomin_attacker", "castle_wars_zamorak_defender", "castle_wars_zamorak_defender"))
        // Take the defenders out of the game so the door is undefended
        for (defender in bots.drop(2)) {
            manager.remove(defender.bot)
            defender.tele(Tile(2372, 3130, 1))
        }
        until(600, bots) { lanthus["castle_wars_zamorak_door_health_percent", 100] != 0 }
    }

    @Test
    fun `Bots rejoin once a game ends`() {
        val bots = startGame(ROLES)
        tick(20)
        lanthus["castle_wars_timer"] = 19
        until(110, bots) { lanthus["castle_wars_game_active", false] }
        until(50, bots) { bots.any { it.tile !in Areas["castle_wars_lobby"] && CastleWars.playingTeam(it) != null } }
        assertTrue(bots.all { it.equipped(EquipSlot.Cape).isEmpty() })
        until(100, bots) { bots.any { it["castle_wars_team", ""].isEmpty() } }
        assertTrue(bots.all { it.tile in Areas["castle_wars_saradomin_waiting_room"] || it.tile in Areas["castle_wars_zamorak_waiting_room"] }, describe(bots))
    }

    private fun startGame(roles: List<String>): List<Player> {
        val bots = roles.map { spawn(it) }
        until(50, bots) { bots.any { it["castle_wars_team", ""].isEmpty() } }
        lanthus["castle_wars_timer"] = 4
        until(150, bots) { bots.any { CastleWars.playingTeam(it) == null } }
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
        "${player.accountName} ${player.tile} team=${player["castle_wars_team", ""]} frames=${bot.frames.map { "${it.behaviour.id}[${it.index}]=${it.state}" }}"
    }

    private var count = 0

    companion object {
        private val ROLES = listOf("castle_wars_saradomin_attacker", "castle_wars_saradomin_defender", "castle_wars_zamorak_attacker", "castle_wars_zamorak_defender")
    }

    private fun spawn(roleId: String): Player {
        val allocation = BotSpawns.get("castle_wars")
        val role = allocation.role(roleId)!!
        val player = createPlayer(Areas["castle_wars_teleport"].random(), name = "cw_bot_${count++}")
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

package content.bot

import WorldTest
import content.bot.allocation.BotProvisioner
import content.bot.allocation.BotSpawns
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotGameWorld
import content.bot.behaviour.action.BotFightPlayer
import content.bot.behaviour.activity.BotActivity
import content.bot.behaviour.condition.BotEnemiesNearby
import content.bot.behaviour.condition.BotInArea
import content.entity.combat.attacker
import content.entity.combat.attackers
import content.entity.combat.target
import content.entity.player.effect.energy.runEnergy
import content.minigame.castle_wars.CastleWars
import content.skill.prayer.praying
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.koin.test.get
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.MapDefinitions
import world.gregs.voidps.engine.entity.character.move.running
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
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
    fun `Bots fight enemy team members`() {
        val bots = startGame(ROLES)
        until(500, bots) { bots.none { it.target is Player } }
        for (bot in bots) {
            val target = bot.target as? Player ?: continue
            assertNotEquals(bot["castle_wars_team", ""], target["castle_wars_team", ""])
        }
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
    fun `Attackers capture the enemy flag once their door is down`() {
        val bots = startGame(listOf("castle_wars_saradomin_attacker", "castle_wars_saradomin_attacker", "castle_wars_zamorak_defender", "castle_wars_zamorak_defender"))
        for (defender in bots.drop(2)) {
            manager.remove(defender.bot)
            defender.tele(Tile(2372, 3130, 1))
        }
        until(1200, bots) { lanthus["castle_wars_zamorak_flag", "safe"] == "safe" }
        assertTrue(bots.take(2).any { it.equipped(EquipSlot.Weapon).id == "zamorak_flag" })
        until(1200, bots) { lanthus["castle_wars_saradomin_score", 0] == 0 }
        assertEquals("safe", lanthus["castle_wars_zamorak_flag", "safe"])
    }

    @Test
    fun `Defenders pick up their dropped flag to return it`() {
        val bots = startGame(ROLES)
        val (_, defender, carrier) = bots
        until(400, bots) { defender.tile !in Areas["castle_wars_saradomin_gate"] }
        manager.remove(carrier.bot)
        assertTrue(CastleWars.takeFlag(carrier, "saradomin"))
        carrier.tele(Tile(2424, 3093))
        tick()
        carrier.levels.drain(Skill.Constitution, 1000)
        until(20, bots) { lanthus["castle_wars_saradomin_flag", "safe"] != "dropped" }
        until(100, bots) { lanthus["castle_wars_saradomin_flag", "safe"] != "safe" }
        assertTrue(GameObjects.at(Tile(2429, 3074, 3)).any { it.id == "castle_wars_saradomin_banner_stand" })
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

    @Test
    fun `Bots take bandages and supplies before leaving their castle`() {
        val (attacker, defender) = startGame(ROLES)
        until(300, listOf(attacker, defender)) {
            !attacker.inventory.contains("explosive_potion") || !defender.inventory.contains("toolkit_castle_wars")
        }
        assertEquals(5, attacker.inventory.count("bandages_castle_wars"))
        assertEquals(5, attacker.inventory.count("explosive_potion"))
        assertEquals(5, defender.inventory.count("bandages_castle_wars"))
        assertEquals(5, defender.inventory.count("barricade_castle_wars"))
        assertEquals(1, defender.inventory.count("toolkit_castle_wars"))
    }

    @Test
    fun `Bots heal with bandages`() {
        val bots = startGame(ROLES)
        val defender = bots[1]
        until(400, bots) { defender.tile !in Areas["castle_wars_saradomin_gate"] }
        defender.inventory.remove("lobster", 12)
        defender.levels.drain(Skill.Constitution, defender.levels.getMax(Skill.Constitution) / 2)
        val bandages = defender.inventory.count("bandages_castle_wars")
        until(10, bots) { defender.inventory.count("bandages_castle_wars") == bandages }
        assertTrue(defender.levels.get(Skill.Constitution) > defender.levels.getMax(Skill.Constitution) / 2)
    }

    @Test
    fun `Defenders set up barricades in front of their gate`() {
        val bots = startGame(listOf("castle_wars_saradomin_defender", "castle_wars_saradomin_defender", "castle_wars_zamorak_defender", "castle_wars_zamorak_defender"))
        until(500, bots) { barricades("castle_wars_barricade_saradomin", "castle_wars_saradomin_barricade_line") < 5 }
        assertTrue(bots.take(2).any { it.inventory.count("barricade_castle_wars") < 5 })
    }

    @Test
    fun `Attackers blow up enemy barricades`() {
        val bots = startGame(listOf("castle_wars_saradomin_attacker", "castle_wars_saradomin_attacker", "castle_wars_zamorak_defender", "castle_wars_zamorak_defender"))
        for (defender in bots.drop(2)) {
            manager.remove(defender.bot)
            defender.tele(Tile(2372, 3130, 1))
        }
        val barricade = NPCs.add("castle_wars_barricade_zamorak", Tile(2374, 3114))
        until(400, bots) { NPCs.indexed(barricade.index) == barricade }
        assertTrue(bots.take(2).any { it.inventory.count("explosive_potion") < 5 })
    }

    @Test
    fun `Defenders repair their broken door`() {
        val bots = startGame(ROLES)
        val (_, defender, attacker) = bots
        until(400, bots) { defender.tile !in Areas["castle_wars_saradomin_gate"] || !defender.inventory.contains("toolkit_castle_wars") }
        manager.remove(attacker.bot)
        // Return the flag if it's already been taken, otherwise the defender goes after it instead
        attacker.equipment.remove(EquipSlot.Weapon.index, "saradomin_flag")
        CastleWars.returnFlag("saradomin")
        attacker.tele(Tile(2426, 3090))
        val opened = GameObjects.findOrNull(Tile(2426, 3089), "castle_wars_saradomin_main_door_l_opened")
        if (opened != null) {
            manager.remove(defender.bot)
            defender.objectOption(opened, "Close")
            until(10, bots) { GameObjects.findOrNull(Tile(2426, 3088), "castle_wars_saradomin_main_door_l_closed") == null }
            manager.add(defender.bot)
            manager.assign(defender.bot, "castle_wars_saradomin_defender")
        }
        attacker.objectOption(GameObjects.find(Tile(2426, 3088), "castle_wars_saradomin_main_door_l_closed"), "Attack")
        until(20, bots) { lanthus["castle_wars_saradomin_door_health_percent", 100] != 0 }
        attacker.tele(Tile(2372, 3130, 1))
        until(100, bots) { lanthus["castle_wars_saradomin_door_health_percent", 100] != 100 }
    }

    @Test
    fun `Bots re-equip their weapon and shield once they no longer hold a flag`() {
        val bots = startGame(ROLES)
        val (_, defender, carrier) = bots
        until(400, bots) { defender.tile !in Areas["castle_wars_saradomin_gate"] }
        manager.remove(defender.bot)
        val weapon = carrier.equipped(EquipSlot.Weapon).id
        val shield = carrier.equipped(EquipSlot.Shield).id
        assertTrue(CastleWars.takeFlag(carrier, "saradomin"))
        tick(5)
        assertEquals("saradomin_flag", carrier.equipped(EquipSlot.Weapon).id)
        assertTrue(carrier.equipped(EquipSlot.Shield).isEmpty())
        CastleWars.captureFlag(carrier, "zamorak", "saradomin")
        until(10, bots) { carrier.equipped(EquipSlot.Weapon).id != weapon || carrier.equipped(EquipSlot.Shield).id != shield }
    }

    @Test
    fun `Bots turn run back on once they have enough energy`() {
        val bots = startGame(ROLES)
        val defender = bots[1]
        defender.runEnergy = 2000
        defender.running = false
        tick(3)
        assertFalse(defender.running)
        defender.runEnergy = 5000
        until(5, bots) { !defender.running }
    }

    @Test
    fun `Bots use protection prayers against attackers`() {
        val bots = startGame(ROLES)
        val defender = bots[1]
        val attacker = bots[2]
        assertTrue(defender.levels.getMax(Skill.Prayer) >= 43)
        until(400, bots) { defender.tile !in Areas["castle_wars_saradomin_gate"] }
        manager.remove(attacker.bot)
        defender.attackers.add(attacker)
        defender.attacker = attacker
        defender.start("under_attack", 8)
        until(3, bots) { !defender.praying("protect_from_melee") }
        defender.stop("under_attack")
        until(3, bots) { defender.praying("protect_from_melee") }
    }

    @Test
    fun `Bots follow their target up and down stairs`() {
        val bots = startGame(ROLES)
        val (_, defender, target) = bots
        manager.remove(defender.bot)
        manager.remove(target.bot)
        target["auto_retaliate"] = false
        defender.tele(Tile(2421, 3077))
        target.tele(Tile(2419, 3077))
        tick(2)

        val action = BotFightPlayer(
            success = BotEnemiesNearby(radius = 10, max = 0),
            chase = BotInArea("castle_wars"),
        )
        val bot = defender.bot
        val world = BotGameWorld()
        val frame = BehaviourFrame(BotActivity("chase"))
        val states = mutableListOf<BehaviourState>()
        fun fight(ticks: Int) = repeat(ticks) {
            target.levels.restore(Skill.Constitution, 1000)
            defender.levels.restore(Skill.Constitution, 1000)
            action.update(bot, world, frame)?.let { states.add(it) }
            tick()
        }
        fight(3)
        assertEquals(target, bot.chase?.target)

        val route = listOf(
            Tile(2419, 3078) to "Climb-up",
            Tile(2428, 3081, 1) to "Climb-up",
            Tile(2430, 3081, 2) to "Climb-down",
            Tile(2419, 3080, 1) to "Climb-down",
        )
        for ((tile, option) in route) {
            val level = target.tile.level
            val stairs = GameObjects.at(tile).first { it.def(target).options?.contains(option) == true }
            target.objectOption(stairs, option)
            var remaining = 30
            while (target.tile.level == level) {
                check(remaining-- > 0) { "Target didn't climb $stairs\n${describe(listOf(target))}" }
                fight(1)
            }
            fight(20)
            assertEquals(target.tile.level, defender.tile.level, "Didn't follow $option $stairs ${defender.tile} ${bot.chase}")
            assertEquals(target, bot.chase?.target)
        }
        assertTrue(states.none { it == BehaviourState.Success })
    }

    private fun barricades(id: String, area: String): Int = Areas[area].toList().sumOf { tile -> NPCs.at(tile).count { it.id == id } }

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
        "${player.accountName} ${player.tile} team=${player["castle_wars_team", ""]} inv=${player.inventory.items.filter { it.isNotEmpty() }.groupingBy { it.id }.eachCount()} frames=${bot.frames.map { "${it.behaviour.id}[${it.index}]=${it.state}" }}"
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

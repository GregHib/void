package content.bot

import WorldTest
import content.bot.allocation.BotProvisioner
import content.bot.allocation.BotSpawns
import content.bot.behaviour.BotGameWorld
import content.entity.player.dialogue.type.statement
import content.minigame.barbarian_assault.AssaultTeam
import content.minigame.barbarian_assault.BarbarianAssault
import content.minigame.barbarian_assault.PenanceWave
import content.minigame.barbarian_assault.assaultTeam
import content.minigame.barbarian_assault.penanceWave
import interfaceOption
import itemOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.interact.ItemOnPlayerInteract
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.EquipType
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.type
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class BarbarianAssaultBotsTest : WorldTest() {
    private lateinit var manager: BotManager

    @BeforeEach
    fun setup() {
        setRandom(Random(1))
        manager = scripts.filterIsInstance<BotCommands>().single().manager
    }

    @AfterEach
    fun clear() {
        // The bot manager outlives each test's world
        for (bot in manager.bots.toList()) {
            manager.remove(bot)
        }
    }

    @Test
    fun `Bots wait outside while nobody needs them`() {
        val bots = List(4) { spawn(it) }
        tick(100)
        assertTrue(bots.all { it.tile in Areas["barbarian_assault_corridor"] })
    }

    @Test
    fun `The quick start room can be reached from everywhere bots wait`() {
        val world = BotGameWorld()
        val corridor = Areas["barbarian_assault_corridor"]
        val reached = mutableSetOf(Tile(2605, 5277))
        val queue = ArrayDeque(reached)
        while (queue.isNotEmpty()) {
            val tile = queue.removeFirst()
            for ((x, y) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
                if (tile.add(x, y) in corridor && world.canTravel(tile, x, y) && reached.add(tile.add(x, y))) {
                    queue.add(tile.add(x, y))
                }
            }
        }
        assertEquals(emptyList<Tile>(), corridor.toList() - reached)
    }

    @Test
    fun `Bots join someone who has waited a while in the quick start room and keep to their wave`() {
        val bots = List(6) { spawn(it) }
        val player = quickStarter("defender", wave = 3)
        tick(15)
        assertTrue(bots.none { it.contains("quick_start_role") })
        until(100) { player.penanceWave != null }

        val wave = player.penanceWave!!
        assertEquals(3, wave.number)
        assertEquals(4, wave.players.count { it.isBot })
        assertEquals(player, wave.team.leader)
        assertEquals(AssaultTeam.ROLES.toSet(), wave.team.roles.values.toSet())
        assertEquals(2, wave.players("defender").size)
        tick(40)
        assertEquals(2, bots.count { it.tile in Areas["barbarian_assault_corridor"] })
    }

    @Test
    fun `Bots make way for real players and leave once there are none`() {
        // Too few of them for a wave to start
        val bots = List(2) { spawn(it) }
        val players = mutableListOf(quickStarter("healer"))
        until(100) { bots.all { it.contains("quick_start_role") } }

        repeat(3) { players.add(quickStarter("healer")) }
        until(60) { bots.count { it.contains("quick_start_role") } == 1 }

        for (player in players) {
            player.tele(2605, 5278)
        }
        until(60) { bots.all { it.tile in Areas["barbarian_assault_corridor"] } }
    }

    @Test
    fun `Bots come to a leader's room to be recruited and pick what's missing`() {
        val bots = List(4) { spawn(it) }
        val leader = createPlayer(room(2), "leader")
        leader.tele(room(2))
        leader["barbarian_assault_wave"] = 2
        leader.inventory.add("scroll_barbarian_assault")
        val team = AssaultTeam(leader, 2)
        leader["barbarian_assault_team"] = team
        team.roles[leader] = "collector"
        until(100) { bots.all { it.tile in Areas["barbarian_assault_room_2"] } }
        for (bot in bots) {
            val slot = leader.inventory.indexOf("scroll_barbarian_assault")
            leader.closeInterfaces()
            leader.mode = ItemOnPlayerInteract(bot, "inventory:inventory", leader.inventory[slot], slot, leader)
            until(30) { team.recruit == bot && team.recruitAccepted }
            leader.interfaceOption("barbarian_assault_leader", "accept", "Accept")
            tick()
            assertEquals(team, bot.assaultTeam)
        }
        assertEquals(listOf("attacker", "defender", "healer", "collector"), bots.map { team.roles[it] })

        leader.itemOption("Clear", "scroll_barbarian_assault")
        until(60) { bots.all { it.tile in Areas["barbarian_assault_corridor"] || it.tile.y == 5294 } }
        assertTrue(bots.all { it.assaultTeam == null })
    }

    @Test
    fun `Bots carry a player who does nothing through a wave and wait for the next one`() {
        val players = team(1)
        val wave = players.first().penanceWave!!
        until(600) { wave.over }
        assertTrue(wave.cleared)
        assertTrue(wave.score("eggs_collected") > 0)
        assertNotNull(players.first().assaultTeam)
        until(80) { players.first().penanceWave != null }
        assertEquals(2, players.first().penanceWave!!.number)
        assertEquals(5, players.first().penanceWave!!.players.size)
    }

    @Test
    fun `Every outfit has a bow and no shield with a two-handed weapon`() {
        for (id in outfits()) {
            val bot = spawn(0, id)
            assertTrue("magic_shortbow" in bot.equipment.items.map { it.id } + bot.inventory.items.map { it.id }) { id }
            val twoHanded = bot.equipped(EquipSlot.Weapon).type == EquipType.TwoHanded
            assertFalse(twoHanded && bot.equipped(EquipSlot.Shield).isNotEmpty()) { id }
        }
        assertTrue(outfits().size > 5)
    }

    @Test
    fun `Bots change to a bow to attack and back once they're out`() {
        val bot = spawn(1, "barbarian_assault_fighter")
        assertEquals("abyssal_whip", bot.equipped(EquipSlot.Weapon).id)
        val players = team(1, listOf(bot, spawn(2), spawn(3), spawn(4)), listOf("defender", "attacker", "collector", "healer", "defender"))
        until(20) { bot.equipped(EquipSlot.Weapon).id == "magic_shortbow" }

        players.first().tele(2605, 5278)
        until(100) { bot.equipped(EquipSlot.Weapon).id == "abyssal_whip" && bot.equipped(EquipSlot.Shield).id == "dragon_defender" }
        assertNull(bot.assaultTeam)
    }

    @Test
    fun `Bots leave when the player they're standing in for does`() {
        val players = team(1)
        players.first().tele(2605, 5278)
        until(80) { players.drop(1).all { it.assaultTeam == null && it.tile !in Areas["barbarian_assault_room_1"] } }
        assertNull(players.first().assaultTeam)
    }

    @Test
    fun `Bots kill the Queen with eggs they've passed around`() {
        val players = team(PenanceWave.QUEEN_WAVE)
        val wave = players.first().penanceWave!!
        until(1500) {
            // Has nothing on to protect them
            players.first().levels.clear(Skill.Constitution)
            wave.over
        }
        assertTrue(wave.queenDead)
        assertTrue(players.first()["penance_queen_killed", false])
    }

    /**
     * A wave with one real player who shares their role with a bot, as they would from the quick start room
     */
    private fun team(
        room: Int,
        bots: List<Player> = List(4) { spawn(it) },
        roles: List<String> = listOf("attacker", "defender", "collector", "healer", "attacker"),
    ): List<Player> {
        // They settle in at the lobby first
        tick(6)
        val players = listOf(createPlayer(room(room), "real")) + bots
        for (player in players) {
            player.tele(room(room))
            player["barbarian_assault_tutorial"] = 11
            player["barbarian_assault_wave"] = room
        }
        players.first().experience.set(Skill.Constitution, 14_000_000.0)
        players.first().levels.set(Skill.Constitution, 990)
        val team = AssaultTeam(players.first(), room)
        for ((index, player) in players.withIndex()) {
            if (index > 0) {
                team.members.add(player)
            }
            team.roles[player] = roles[index]
            player["barbarian_assault_team"] = team
        }
        BarbarianAssault.start(team)
        return players
    }

    private fun quickStarter(role: String, wave: Int = 1): Player {
        val player = createPlayer(Tile(2605, 5278), "real_${count++}")
        player["barbarian_assault_wave"] = wave
        player["quick_start_role"] = role
        player.tele(Tile(2605, 5270))
        tick()
        return player
    }

    private fun room(number: Int) = Tables.tile("barbarian_assault_rooms.room_$number.inside")

    private fun until(limit: Int, done: () -> Boolean) {
        repeat(limit) {
            if (done()) {
                return
            }
            tick()
        }
        assertTrue(done()) { "Not done after $limit ticks" }
    }

    private fun outfits() = manager.activity("barbarian_assault")!!.loadout!!.options.map { (loadout, _) -> loadout.id }

    private fun spawn(index: Int, outfit: String? = null): Player {
        val allocation = BotSpawns.get("barbarian_assault")
        val role = allocation.role("barbarian_assault")!!
        val player = createPlayer(Tile(2590 + index, 5278), "ba_bot_${count++}")
        val bot = Bot(player)
        player["bot"] = bot
        bot.allocation = allocation.id
        val provisioner = BotProvisioner(manager::activity)
        provisioner.provision(bot, role)
        if (outfit != null) {
            bot.loadout = outfit
            provisioner.restore(bot, role)
        }
        manager.add(bot)
        bot.pinned = role.activity
        bot.available.clear()
        bot.available.add(role.activity)
        manager.assign(bot, role.activity)
        // As every new account is
        player.queue("welcome") {
            statement("Welcome to Lumbridge!")
        }
        return player
    }

    private var count = 0
}

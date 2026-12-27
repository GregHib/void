package content.bot

import WorldTest
import content.bot.allocation.BotProvisioner
import content.bot.allocation.BotSpawns
import content.bot.behaviour.BotGameWorld
import content.entity.player.dialogue.type.statement
import content.minigame.barbarian_assault.AssaultBots
import content.minigame.barbarian_assault.AssaultTeam
import content.minigame.barbarian_assault.BarbarianAssault
import content.minigame.barbarian_assault.PenanceWave
import content.minigame.barbarian_assault.assaultTeam
import content.minigame.barbarian_assault.penanceWave
import dialogueContinue
import dialogueOption
import interfaceOption
import itemOption
import objectOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.interact.ItemOnPlayerInteract
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.equip.EquipType
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.item.type
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.random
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
        Settings.load(mapOf("bots.minigame.barbarian_assault.max" to "0"))
        BotCommands.cancelRequests()
    }

    @Test
    fun `Bots are spawned for someone alone in the quick start room and the wave starts`() {
        Settings.load(mapOf("bots.minigame.barbarian_assault.max" to "20"))
        val player = quickStarter("defender", wave = 3)
        tick(6)
        assertEquals(0, BotCommands.requested("barbarian_assault"))
        // Logging in isn't done by the game's own thread
        until(100) {
            Thread.sleep(5)
            player.penanceWave != null
        }

        val wave = player.penanceWave!!
        assertEquals(3, wave.number)
        assertEquals(4, wave.players.count { it.isBot })
        assertEquals(player, wave.team.leader)
        assertEquals(AssaultTeam.ROLES.toSet(), wave.team.roles.values.toSet())
        assertEquals(2, wave.players("defender").size)
        assertEquals(4, Players.count { it.isBot })
    }

    @Test
    fun `Bots are only asked for up to the most allowed and never twice`() {
        Settings.load(mapOf("bots.minigame.barbarian_assault.max" to "3"))
        val player = quickStarter("defender")
        player["quick_start_entered"] = -20
        AssaultBots.fill()
        AssaultBots.fill()
        assertEquals(3, BotCommands.requested("barbarian_assault"))
    }

    @Test
    fun `Nobody is put in a team with bots unless they asked for them`() {
        val alone = quickStarter("healer", bots = false)
        assertEquals(emptyMap<String, Int>(), AssaultBots.needed())

        val player = quickStarter("defender")
        assertEquals(mapOf("quick_start" to 4), AssaultBots.needed())
        List(4) { spawn(it) }.start()
        until(20) { player.penanceWave != null }
        assertFalse(alone in player.assaultTeam!!.members)
        assertNull(alone.assaultTeam)
        assertEquals(true, player.assaultTeam!!.bots)
    }

    @Test
    fun `Real players start together whether or not they want bots`() {
        val players = listOf("attacker", "defender", "collector", "healer", "any").mapIndexed { index, role -> quickStarter(role, bots = index == 0) }
        until(10) { players.all { it.penanceWave != null } }
        assertEquals(players.toSet(), players.first().assaultTeam!!.members.toSet())
        // Whoever leads can still be asked
        assertNull(players.first().assaultTeam!!.bots)
    }

    @Test
    fun `Players are asked if they want bots at the quick start room's door`() {
        Settings.load(mapOf("bots.minigame.barbarian_assault.max" to "20"))
        for ((option, wanted) in listOf("line2" to false, "line1" to true)) {
            val player = createPlayer(Tile(2605, 5277), "real_${count++}")
            player["barbarian_assault_tutorial"] = 11
            player.objectOption(GameObjects.find(Tile(2605, 5276), "barbarian_assault_door_quick_start"), "Pass")
            tick(3)
            player.dialogueContinue()
            tick()
            player.dialogueOption("line1")
            tick()
            player.dialogueOption("line2")
            tick()
            assertFalse(player.contains("quick_start_role"))
            player.dialogueOption(option)
            until(8) { player.tile in Areas["barbarian_assault_quick_start_room"] }
            assertEquals("defender", player["quick_start_role", ""])
            assertEquals(wanted, player["quick_start_bots", !wanted])
        }
    }

    @Test
    fun `Leaders are asked once if they want bots after choosing their role`() {
        Settings.load(mapOf("bots.minigame.barbarian_assault.max" to "20"))
        val leader = createPlayer(room(2), "leader")
        leader.tele(room(2))
        leader["barbarian_assault_tutorial"] = 11
        leader["barbarian_assault_wave"] = 2
        leader.inventory.add("scroll_barbarian_assault")
        fun answer(option: String) {
            leader.itemOption("Write-Role", "scroll_barbarian_assault")
            tick()
            leader.dialogueOption("line2")
            tick()
            leader.dialogueOption(option)
            tick()
        }

        answer("line2")
        assertEquals(false, leader.assaultTeam!!.bots)
        assertEquals(emptyMap<String, Int>(), AssaultBots.needed())

        leader.itemOption("Write-Role", "scroll_barbarian_assault")
        tick()
        leader.dialogueOption("line1")
        tick()
        assertEquals("attacker", leader.assaultTeam!!.roles[leader])
        assertNull(leader.dialogue)

        leader.itemOption("Clear", "scroll_barbarian_assault")
        tick()
        answer("line1")
        assertEquals(true, leader.assaultTeam!!.bots)
        assertEquals(mapOf("2" to 4), AssaultBots.needed())
        tick(3)
        assertTrue(BotCommands.requested("barbarian_assault") + Players.count { it.isBot } > 0)
    }

    @Test
    fun `Bots leave when nobody needs them`() {
        val (bot) = listOf(spawn(0)).start()
        until(5) { bot["logged_out", false] }
    }

    @Test
    fun `Real players get a place before bots and the spare ones leave`() {
        val first = quickStarter("healer")
        // Too few of them for a wave to start
        val bots = List(2) { spawn(it) }.start()
        until(5) { bots.all { it.tile in Areas["barbarian_assault_quick_start_room"] } }

        repeat(3) { quickStarter("healer") }
        until(10) { bots.count { it["logged_out", false] } == 1 }

        first.tele(2605, 5278)
        tick(3)
        assertEquals(1, bots.count { it["logged_out", false] })
    }

    @Test
    fun `Bots appear in a leader's room to be recruited and pick what's missing`() {
        val leader = createPlayer(room(2), "leader")
        leader.tele(room(2))
        leader["barbarian_assault_wave"] = 2
        leader.inventory.add("scroll_barbarian_assault")
        val team = AssaultTeam(leader, 2)
        team.bots = true
        leader["barbarian_assault_team"] = team
        team.roles[leader] = "collector"
        val bots = List(4) { spawn(it) }.start()
        until(5) { bots.all { it.tile in Areas["barbarian_assault_room_2"] } }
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
        until(10) { bots.all { it["logged_out", false] } }
    }

    @Test
    fun `Everywhere bots can appear is within reach of the door`() {
        val world = BotGameWorld()
        val rooms = (1..10).map { "barbarian_assault_room_$it" to room(it) } + ("barbarian_assault_quick_start_room" to Tile(2605, 5276))
        val bot = spawn(0)
        for ((name, door) in rooms) {
            val area = Areas[name]
            val reached = mutableSetOf(door)
            val queue = ArrayDeque(reached)
            while (queue.isNotEmpty()) {
                val tile = queue.removeFirst()
                for ((x, y) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
                    if (tile.add(x, y) in area && world.canTravel(tile, x, y) && reached.add(tile.add(x, y))) {
                        queue.add(tile.add(x, y))
                    }
                }
            }
            repeat(200) {
                val tile = area.random(bot)
                assertTrue(tile in reached) { "$name $tile" }
            }
        }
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
    fun `Healers top up poison and then help with the egg launchers`() {
        val players = team(3)
        val wave = players.first().penanceWave!!
        val healer = wave.players("healer").single()
        val poison = mutableMapOf<NPC, Int>()
        var toppedUp = false
        until(600) {
            for (npc in wave.alive("healer")) {
                val last = poison.put(npc, npc["penance_poison", 0]) ?: 0
                toppedUp = toppedUp || last in 1 until npc["penance_poison", 0]
            }
            wave.finished("healer")
        }
        assertTrue(toppedUp)
        assertFalse(wave.over)
        until(60) { wave.over || healer.tile.within(wave.tile(Tile(23, 32)), 5) }
        assertFalse(wave.over)
    }

    @Test
    fun `Defenders take away bait which a runner can't get to past somebody`() {
        val players = team(1, roles = listOf("defender", "attacker", "defender", "collector", "healer"))
        val wave = players.first().penanceWave!!
        // Whoever started there has to have gone
        until(30) { players.none { it.tile == wave.tile(Tile(30, 17)) } }
        players.first().tele(wave.tile(Tile(30, 17)))
        tick(2)
        val runner = NPCs.add(wave.row.npc("runner"), wave.tile(Tile(30, 18)))
        runner["penance_wave"] = wave
        wave.penance.add(runner)
        val bait = PenanceWave.Bait(FloorItems.add(wave.tile(Tile(30, 14)), "tofu"), true)
        wave.bait.add(bait)
        runner["penance_bait"] = bait
        runner["penance_destination"] = bait.item.tile
        tick(5)
        assertEquals(wave.tile(Tile(30, 18)), runner.tile)
        until(100) { runner.tile != wave.tile(Tile(30, 18)) }
    }

    @Test
    fun `Bots leave when the player they're standing in for does`() {
        val players = team(1)
        players.first().tele(2605, 5278)
        until(20) { players.drop(1).all { it.assaultTeam == null && it["logged_out", false] } }
        assertNull(players.first().assaultTeam)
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
    fun `Bots dressed for melee change to a bow to attack`() {
        val bot = spawn(1, "barbarian_assault_fighter")
        assertEquals("abyssal_whip", bot.equipped(EquipSlot.Weapon).id)
        team(1, listOf(bot, spawn(2), spawn(3), spawn(4)), listOf("defender", "attacker", "collector", "healer", "defender"))
        until(20) { bot.equipped(EquipSlot.Weapon).id == "magic_shortbow" }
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
        for (bot in bots) {
            for (role in AssaultTeam.ROLES) {
                bot["barbarian_assault_${role}_level"] = 5
            }
        }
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
        bots.start()
        BarbarianAssault.start(team)
        return players
    }

    private fun quickStarter(role: String, wave: Int = 1, bots: Boolean = true): Player {
        val player = createPlayer(Tile(2605, 5278), "real_${count++}")
        player["barbarian_assault_wave"] = wave
        player["quick_start_role"] = role
        player["quick_start_bots"] = bots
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
        bot.pinned = role.activity
        // As every new account is
        player.queue("welcome") {
            statement("Welcome to Lumbridge!")
        }
        return player
    }

    /**
     * They would leave straight away if they had been before there was anywhere to go
     */
    private fun List<Player>.start(): List<Player> {
        for (player in this) {
            val bot = player.bot
            manager.add(bot)
            bot.available.clear()
            bot.available.add(bot.pinned!!)
            manager.assign(bot, bot.pinned!!)
        }
        return this
    }

    private var count = 0
}

package content.bot

import WorldTest
import content.bot.allocation.BotProvisioner
import content.bot.allocation.BotSpawns
import content.entity.combat.attackers
import content.entity.combat.target
import content.entity.effect.frozen
import content.minigame.stealing_creation.StealingCreation
import content.minigame.stealing_creation.StealingCreationLobby
import content.skill.prayer.isCurses
import content.skill.prayer.praying
import content.skill.summoning.follower
import itemOption
import objectOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.koin.test.get
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.MapDefinitions
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasMax
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone
import world.gregs.voidps.type.setRandom
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class StealingCreationBotsTest : WorldTest() {

    private lateinit var mystic: NPC
    private lateinit var manager: BotManager
    private lateinit var provisioner: BotProvisioner
    private val configured = listOf("stealingCreation.lobbyMinutes", "stealingCreation.minTeamSize", "stealingCreation.botTeamSize", "stealingCreation.botDifficulty", "stealingCreation.gameMinutes", "summoning.beastOfBurden.maxValue", "bots.minigame.stealing_creation.max").associateWith { Settings[it, ""] }

    @BeforeEach
    fun setup() {
        val maps = get<MapDefinitions>()
        for (x in 3112..3152 step 8) {
            for (y in 3608..3648 step 8) {
                val zone = Zone(x shr 3, y shr 3, 0)
                maps.loadZone(zone, zone, 0)
            }
        }
        // No bots of their own, they spawn on the game dispatcher and would get in with those a test spawns
        Settings.load(mapOf("stealingCreation.lobbyMinutes" to "1", "stealingCreation.minTeamSize" to "2", "stealingCreation.botTeamSize" to "0"))
        mystic = createNPC("head_mystic", Tile(3134, 3633))
        // Bots ask the camp's mystic for a team
        createNPC("mystic", Tile(3126, 3635))
        manager = scripts.filterIsInstance<BotCommands>().single().manager
        provisioner = BotProvisioner(manager::activity)
    }

    @AfterEach
    fun restore() {
        // The bot manager outlives each test's world
        for (bot in manager.bots.toList()) {
            manager.remove(bot)
        }
        Settings.load(configured)
    }

    @Test
    fun `Bots to fill both teams are asked for before anyone comes`() {
        Settings.load(mapOf("stealingCreation.botTeamSize" to "2"))
        val before = BotCommands.requested("stealing_creation")
        NPCs.remove(mystic)
        tick()

        mystic = createNPC("head_mystic", Tile(3134, 3633))

        assertEquals(before + 4, BotCommands.requested("stealing_creation"))
    }

    @Test
    fun `Bots wait for a player however long it takes, then a game starts`() {
        val bots = List(4) { spawn("stealing_creation_skiller") }
        until(150, bots) { StealingCreationLobby.waiting("blue").size + StealingCreationLobby.waiting("red").size < 4 }

        // Longer than any other bot's task is given, and both pens hold enough for a game all the while
        tick(3100)
        assertTrue(bots.all { StealingCreation.controller(it) == null })
        assertEquals(4, StealingCreationLobby.waiting("blue").size + StealingCreationLobby.waiting("red").size) { describe(bots) }
        assertTrue(bots.none { it["logged_out", false] })
        assertTrue(bots.all { it.praying("redemption") || it.praying("retribution") || !it.hasMax(Skill.Prayer, 46) }) { describe(bots) }

        val player = createPlayer(Tile(3133, 3627))
        StealingCreationLobby.assign(player)
        tick(TimeUnit.MINUTES.toTicks(1) + 5)
        assertNotNull(StealingCreation.controller(player))
        assertTrue(bots.all { StealingCreation.controller(it) == StealingCreation.controller(player) }) { describe(bots) }
    }

    @Test
    fun `Bots already waiting count towards the bot limit`() {
        Settings.load(mapOf("stealingCreation.lobbyMinutes" to "5", "stealingCreation.minTeamSize" to "2", "stealingCreation.botTeamSize" to "4", "bots.minigame.stealing_creation.max" to "2"))
        val bots = List(2) { spawn("stealing_creation_skiller") }
        until(150, bots) { StealingCreationLobby.waiting("blue").size + StealingCreationLobby.waiting("red").size < 2 }
        val before = BotCommands.requested("stealing_creation")
        val player = createPlayer(Tile(3133, 3627))

        // Requests are filled within a second, so the most ever asked for is what counts
        var most = before
        player.objectOption(GameObjects.find(Tile(3131, 3627), "stealing_creation_stile"), "Climb-over")
        repeat(6) {
            tick()
            most = maxOf(most, BotCommands.requested("stealing_creation"))
        }
        if (player !in StealingCreationLobby.waiting("blue")) {
            player.tele(Tile(3133, 3620))
            player.objectOption(GameObjects.find(Tile(3131, 3620), "stealing_creation_stile_2"), "Climb-over")
            repeat(6) {
                tick()
                most = maxOf(most, BotCommands.requested("stealing_creation"))
            }
        }

        assertTrue(player in StealingCreationLobby.waiting("blue") || player in StealingCreationLobby.waiting("red"))
        assertEquals(before, most)
    }

    @Test
    fun `A hard game asks for the stronger bots`() {
        Settings.load(mapOf("stealingCreation.lobbyMinutes" to "1", "stealingCreation.minTeamSize" to "2", "stealingCreation.botTeamSize" to "2", "stealingCreation.botDifficulty" to "hard"))
        val before = BotCommands.requested("stealing_creation_hard")
        val player = createPlayer(Tile(3133, 3627))
        player.objectOption(GameObjects.find(Tile(3131, 3627), "stealing_creation_stile"), "Climb-over")
        tickIf(10) { player !in StealingCreationLobby.waiting("blue") }

        assertEquals(before + 3, BotCommands.requested("stealing_creation_hard"))
    }

    @Test
    fun `Bots join both teams, spread out and pray in the waiting pens`() {
        setRandom(Random(4))
        val bots = listOf(spawn("stealing_creation_skiller"), spawn("stealing_creation_skiller"), spawn("stealing_creation_pk"), spawn("stealing_creation_pk"))
        // Builds roll their Prayer level, make sure one can use either team's prayer
        max(bots.first(), Skill.Prayer)
        until(150, bots) { StealingCreationLobby.waiting("blue").size + StealingCreationLobby.waiting("red").size < 4 }
        until(40, bots) { bots.any { !it["stealing_creation_bot_spread", false] } }
        tick(10)
        // They spread out rather than standing where they climbed in
        assertEquals(4, bots.map { it.tile }.distinct().size) { describe(bots) }
        // Those with the level pray their team's overhead, redemption for blue and retribution for red
        for (bot in bots) {
            val blue = bot in StealingCreationLobby.waiting("blue")
            assertEquals(bot.levels.getMax(Skill.Prayer) >= if (blue) 49 else 46, bot.praying(if (blue) "redemption" else "retribution")) { describe(bots) }
            assertFalse(bot.praying(if (blue) "retribution" else "redemption"))
        }
        assertTrue(bots.any { it.praying("redemption") || it.praying("retribution") }) { describe(bots) }
        StealingCreationLobby.begin()
        until(10, bots) { bots.any { StealingCreation.controller(it) == null } }
        tick(2)
        assertTrue(bots.none { it.praying("redemption") || it.praying("retribution") }) { describe(bots) }
    }

    @Test
    fun `Skillers gather, process and deposit clay`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_skiller") }
        until(150, bots) { StealingCreationLobby.waiting("blue").size + StealingCreationLobby.waiting("red").size < 4 }
        StealingCreationLobby.begin()
        until(10, bots) { bots.any { StealingCreation.controller(it) == null } }

        until(1500, bots) { bots.none { it["stealing_creation_deposited", 0] > 0 } }

        assertTrue(bots.any { it["stealing_creation_gathered", 0] > 0 })
        assertTrue(bots.any { it["stealing_creation_processed", 0] > 0 })
    }

    @Test
    fun `Bots make a tool for their source with the first clay that can`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_skiller") }
        for (bot in bots) {
            for (skill in listOf(Skill.Mining, Skill.Woodcutting, Skill.Fishing, Skill.Hunter, Skill.Smithing, Skill.Crafting)) {
                max(bot, skill)
            }
        }
        startAlone(bots)
        fun tool(bot: Player) = bot.inventory.items.any { item -> listOf("pickaxe", "hatchet", "harpoon", "butterfly_net").any { item.id.startsWith("${it}_class_") } }

        until(400, bots) { bots.none { tool(it) } }

        // Long before an inventory's worth has been collected the slow way
        val first = bots.first { tool(it) }
        assertTrue(first["stealing_creation_gathered", 0] <= 15 * 5 * 6) { describe(bots) }
    }

    @Test
    fun `Skillers build a barrier around their resource and keep gathering inside it`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_skiller") }
        until(150, bots) { StealingCreationLobby.waiting("blue").size + StealingCreationLobby.waiting("red").size < 4 }
        StealingCreationLobby.begin()
        until(10, bots) { bots.any { StealingCreation.controller(it) == null } }
        val npc = StealingCreation.controller(bots.first())!!
        fun walled() = (0 until StealingCreation.PLOTS).filter { StealingCreation.plotType(npc, it) != "base" && StealingCreation.plotOwner(npc, it) != "none" }

        until(1500, bots) { walled().isEmpty() }

        assertTrue(walled().isNotEmpty()) { describe(bots) }
        val index = walled().first()
        val builder = bots.first { StealingCreation.team(it) == StealingCreation.plotOwner(npc, index) }
        val gathered = builder["stealing_creation_gathered", 0]
        // Low class barriers crumble within a few minutes
        val hp = npc.get<IntArray>("stealing_creation_barrier_hp")!!
        hp[index] = 10_000
        until(600, bots) { builder["stealing_creation_gathered", 0] == gathered }
        assertEquals(StealingCreation.team(builder), StealingCreation.plotOwner(npc, index))

        hp[index] = 100
        max(builder, Skill.Construction)
        builder.inventory.clear()
        builder.inventory.add("barrier_class_5")
        // Bots decide what to do next between tasks
        builder.mode = EmptyMode
        until(300, bots) {
            // Kept from crumbling away in the meantime
            if (hp[index] < 100) {
                hp[index] = 100
            }
            hp[index] == 100
        }
        assertTrue(hp[index] > 100) { describe(bots) }
    }

    @Test
    fun `Ranged and magic player-killers arm themselves and fight in their style`() {
        setRandom(Random(4))
        val bots = mutableListOf<Player>()
        // Each in their own game, with somebody on the other team to shoot at once they're armed
        for ((role, weapon) in listOf("stealing_creation_pk_ranged" to "bow_class_", "stealing_creation_pk_magic" to "staff_class_")) {
            val bot = spawn(role)
            bots.add(bot)
            StealingCreation.start(listOf(bot), listOf(spawn("stealing_creation_skiller")))
            val npc = StealingCreation.controller(bot)!!
            val victim = member(npc, "red", open(npc))
            max(victim, Skill.Constitution)
            until(1900, bots) {
                if (bot.equipped(EquipSlot.Weapon).id.startsWith(weapon) && !victim.tile.within(bot.tile, 6)) {
                    // Armed, so on to the fighting half of the game
                    fight(npc)
                    victim.tele(bot.tile.add(2, 0))
                }
                victim.levels.set(Skill.Constitution, 990)
                bot["stealing_creation_damage", 0] == 0 || !bot.equipped(EquipSlot.Weapon).id.startsWith(weapon)
            }
        }
        assertTrue(bots.last().contains("autocast")) { describe(bots) }
    }

    @Test
    fun `Fighters who can't make a weapon from the best clay gather some they can`() {
        setRandom(Random(4))
        val bot = spawn("stealing_creation_pk_magic")
        for (skill in listOf(Skill.Magic, Skill.Runecrafting, Skill.Mining, Skill.Woodcutting, Skill.Fishing, Skill.Hunter)) {
            max(bot, skill)
        }
        bot.experience.set(Skill.Crafting, 0.0)
        bot.levels.set(Skill.Crafting, 1)
        StealingCreation.start(listOf(bot), listOf(spawn("stealing_creation_skiller")))

        until(1000, listOf(bot)) { !bot.equipped(EquipSlot.Weapon).id.startsWith("staff_class_") }
    }

    @Test
    fun `Bots pray against their attacker, drink potions and summon clay familiars`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk") }
        val (npc, bot) = startAlone(bots)
        for (skill in listOf(Skill.Prayer, Skill.Summoning)) {
            max(bot, skill)
        }
        val enemy = if (StealingCreation.team(bot) == "blue") "red" else "blue"
        val middle = open(npc)
        bot.inventory.clear()
        bot.inventory.add("super_attack_potion_stealing_creation_1")
        bot.inventory.add("sacred_clay_pouch_class_1")
        place(bot, middle)
        val attacker = member(npc, enemy, middle.add(1, 0))
        attacker.equipment.set(EquipSlot.Weapon.index, "scimitar_class_1")

        var prayed = false
        var boosted = false
        var summoned = false
        until(100, bots) {
            // Under attack from someone with a sword
            bot.start("under_attack", 8)
            if (attacker !in bot.attackers) {
                bot.attackers.add(attacker)
            }
            attacker.target = bot
            // With the level for them it's the curses a bot prays
            prayed = prayed || bot.praying("deflect_melee")
            boosted = boosted || bot.levels.get(Skill.Attack) > bot.levels.getMax(Skill.Attack)
            summoned = summoned || bot.follower != null
            !prayed || !boosted || !summoned
        }
        assertTrue(bot.praying("protect_item")) { describe(bots) }
    }

    @Test
    fun `Easy bots fight with melee and use no prayers, potions or familiars`() {
        Settings.load(mapOf("stealingCreation.lobbyMinutes" to "1", "stealingCreation.minTeamSize" to "2", "stealingCreation.botTeamSize" to "2", "stealingCreation.botDifficulty" to "easy"))
        setRandom(Random(4))
        val bots = List(2) { spawn("stealing_creation_pk_ranged") } + List(2) { spawn("stealing_creation_pk_magic") }
        for (bot in bots) {
            max(bot, Skill.Prayer)
            max(bot, Skill.Herblore)
            max(bot, Skill.Summoning)
            max(bot, Skill.Attack)
            max(bot, Skill.Smithing)
        }
        until(150, bots) { StealingCreationLobby.waiting("blue").size + StealingCreationLobby.waiting("red").size < 4 }
        StealingCreationLobby.begin()
        until(10, bots) { bots.any { StealingCreation.controller(it) == null } }

        until(1900, bots) {
            assertTrue(bots.none { it.praying("protect_from_melee") || it.follower != null }) { describe(bots) }
            bots.none { it["stealing_creation_damage", 0] > 0 }
        }

        assertTrue(bots.any { it.equipped(EquipSlot.Weapon).id.startsWith("scimitar_class_") }) { describe(bots) }
        assertTrue(bots.none { it.equipped(EquipSlot.Weapon).id.startsWith("bow_class_") || it.equipped(EquipSlot.Weapon).id.startsWith("staff_class_") }) { describe(bots) }
    }

    @Test
    fun `Hard player-killers attack whoever a team-mate is already fighting`() {
        Settings.load(mapOf("stealingCreation.lobbyMinutes" to "1", "stealingCreation.minTeamSize" to "2", "stealingCreation.botTeamSize" to "2", "stealingCreation.botDifficulty" to "hard"))
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk") }
        val (npc, bot) = startAlone(bots)
        fight(npc)
        val team = StealingCreation.team(bot)!!
        val enemy = if (team == "blue") "red" else "blue"
        val middle = open(npc)
        val mate = member(npc, team, middle.add(0, 2))
        val near = member(npc, enemy, middle.add(1, 0))
        val far = member(npc, enemy, middle.add(4, 4))
        bot.inventory.clear()
        bot.equipment.set(EquipSlot.Weapon.index, "scimitar_class_1")
        place(bot, middle)

        until(20, bots) {
            mate.target = far
            bot.target == null
        }

        assertEquals(far, bot.target) { "near=${near.index} far=${far.index} " + describe(listOf(bot)) }
    }

    @Test
    fun `Skillers pick the pockets of enemies carrying clay and hard ones feed their player-killers`() {
        Settings.load(mapOf("stealingCreation.lobbyMinutes" to "1", "stealingCreation.minTeamSize" to "2", "stealingCreation.botTeamSize" to "2", "stealingCreation.botDifficulty" to "hard"))
        setRandom(Random(4))
        val bots = List(2) { spawn("stealing_creation_skiller") } + List(2) { spawn("stealing_creation_pk") }
        val (npc, skiller) = startAlone(bots)
        val team = StealingCreation.team(skiller)!!
        val middle = open(npc)
        val killer = bots.drop(2).first { StealingCreation.team(it) == team }
        skiller.inventory.clear()
        skiller.inventory.add("food_class_1", 3)
        killer.inventory.clear()
        skiller.tele(middle)
        killer.tele(middle.add(1, 1))

        until(10, bots) { killer.inventory.count("food_class_1") == 0 }

        // Only clay better than they can gather themselves is worth stealing
        max(skiller, Skill.Thieving)
        for (skill in listOf(Skill.Mining, Skill.Woodcutting, Skill.Fishing, Skill.Hunter)) {
            skiller.experience.set(skill, 0.0)
            skiller.levels.set(skill, 1)
        }
        skiller.inventory.clear()
        val victim = member(npc, if (team == "blue") "red" else "blue", middle.add(1, 0))
        victim.inventory.add("sacred_clay_class_5", 5)
        skiller.tele(middle)
        until(60, bots) { skiller.inventory.count("sacred_clay_class_5") == 0 }
    }

    @Test
    fun `Threatened skillers shelter behind their barrier, or in fog when hard`() {
        Settings.load(mapOf("stealingCreation.lobbyMinutes" to "1", "stealingCreation.minTeamSize" to "2", "stealingCreation.botTeamSize" to "2", "stealingCreation.botDifficulty" to "hard"))
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_skiller") }
        val (npc, skiller) = startAlone(bots)
        val team = StealingCreation.team(skiller)!!
        val enemy = if (team == "blue") "red" else "blue"
        // A barrier of the skiller's team far from home, so the base isn't the nearer place to hide, with them under attack just outside it.
        // Owning a plot with its barrier standing is what makes it safe; the team may have walled others by now, and any of them will do
        skiller.inventory.clear()
        skiller.inventory.add("barrier_class_1", 4)
        val base = StealingCreation.baseIndex(npc, team)
        val empty = (0 until StealingCreation.PLOTS).filter { StealingCreation.plotType(npc, it) == "empty" }
        val index = empty.maxBy { StealingCreation.plotTile(npc, it).distanceTo(StealingCreation.plotTile(npc, base)) }
        StealingCreation.setPlotOwner(npc, index, team)
        val hp = npc.get<IntArray>("stealing_creation_barrier_hp")!!
        npc.get<IntArray>("stealing_creation_barrier_class")!![index] = 1
        hp[index] = 10_000
        val origin = StealingCreation.plotTile(npc, index)
        skiller.tele(origin.add(7, 0))
        member(npc, enemy, origin.add(0, 7))

        until(40, bots) {
            skiller.start("under_attack", 8)
            !StealingCreation.safe(skiller)
        }
        val hidden = StealingCreation.plot(npc, skiller.tile)
        assertNotEquals(base, hidden)
        assertEquals(team, StealingCreation.plotOwner(npc, hidden))

        // With every barrier down, fog is the next best thing
        hp.fill(0)
        val plots = npc.get<List<String>>("stealing_creation_plots")!!.toMutableList()
        val fog = empty.first { it != index }
        plots[fog] = "fog"
        npc["stealing_creation_plots"] = plots.toList()
        val patch = StealingCreation.plotTile(npc, fog)
        skiller.inventory.clear()
        skiller.tele(patch.add(7, 0))

        until(40, bots) {
            skiller.start("under_attack", 8)
            skiller.tile != patch.add(4, 4)
        }
    }

    @Test
    fun `Player-killers hand in what they made and keep what they fight with`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk_magic") }
        val (npc, mage) = startAlone(bots)
        fight(npc)
        mage["stealing_creation_bot_difficulty"] = 1
        mage.inventory.clear()
        mage.equipment.set(EquipSlot.Weapon.index, "staff_class_1")
        assertTrue(mage.inventory.add("elemental_rune", 50))
        assertTrue(mage.inventory.add("catalytic_rune", 50))
        assertTrue(mage.inventory.add("food_class_1", 3))
        // Ten things made is a load worth taking home
        assertTrue(mage.inventory.add("platebody_class_1", 10))

        until(200, bots) { mage.inventory.contains("platebody_class_1") }
        assertEquals(50, mage.inventory.count("elemental_rune")) { describe(listOf(mage)) }
        assertEquals(50, mage.inventory.count("catalytic_rune"))
        assertEquals(3, mage.inventory.count("food_class_1"))
    }

    @Test
    fun `Bots hand in what they carry before the game ends`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_skiller") }
        val (npc, skiller) = startAlone(bots)
        skiller.inventory.clear()
        skiller.inventory.add("sacred_clay_class_1", 3)
        skiller.inventory.add("food_class_1", 2)
        val deposited = skiller["stealing_creation_deposited", 0]
        npc["stealing_creation_ticks"] = TimeUnit.MINUTES.toTicks(Settings["stealingCreation.gameMinutes", 20]) - 90

        until(89, bots) { skiller["stealing_creation_deposited", 0] == deposited }
    }

    @Test
    fun `A simulation can give each team its own difficulty`() {
        setRandom(Random(4))
        val blue = List(2) { spawn("stealing_creation_pk_ranged") }
        val red = List(2) { spawn("stealing_creation_pk_ranged") }
        StealingCreation.start(blue, red)
        val npc = StealingCreation.controller(blue.first())!!
        npc["stealing_creation_bot_difficulty_blue"] = 0
        npc["stealing_creation_bot_difficulty_red"] = 2

        until(20, blue + red) { blue.any { it["stealing_creation_bot_difficulty", -1] != 0 } || red.any { it["stealing_creation_bot_difficulty", -1] != 2 } }
    }

    @Test
    fun `Every bot's reward points are recorded when a game ends`() {
        Settings.load(mapOf("stealingCreation.gameMinutes" to "4"))
        setRandom(Random(4))
        val blue = List(3) { spawn("stealing_creation_skiller") }
        val red = List(3) { spawn("stealing_creation_skiller") }
        val bots = blue + red
        StealingCreation.start(blue, red)
        val npc = StealingCreation.controller(blue.first())!!

        until(450, bots) { npc.index != -1 }

        // The scoreboard keeps each player's final score
        val scores = bots.associateWith { bot -> listOf("gathered", "processed", "deposited", "damage").sumOf { bot["stealing_creation_score_$it", 0] } }
        assertTrue(scores.values.any { it >= 1000 }) { "$scores" }
        for (bot in bots) {
            val won = bot["stealing_creation_score_team", 0] == bot["stealing_creation_score_winner", -1]
            val total = if (won) (scores.getValue(bot) * 1.1).toInt() else scores.getValue(bot)
            assertEquals(StealingCreation.rewardPoints(total), bot["stealing_creation_reward_points", 0])
        }
        // Let the bots finish logging out, or they take the next test's players with them
        tick(5)
    }

    @Test
    fun `While building up player-killers only fight over the best clay`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk") }
        val (npc, bot) = startAlone(bots)
        val enemy = if (StealingCreation.team(bot) == "blue") "red" else "blue"

        // Two tiles on the plot with nothing standing on them, nobody can be fought while inside an object
        fun source(classes: IntRange): Tile {
            // Not one another bot has walled off, nobody inside their own team's barrier can be attacked
            val origin = StealingCreation.plotTile(npc, (0 until StealingCreation.PLOTS).first { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) in classes && StealingCreation.plotOwner(npc, it) == "none" })
            return (0 until StealingCreation.PLOT_SIZE - 1).map { origin.add(0, it) }.first { GameObjects.at(it).isEmpty() && GameObjects.at(it.add(0, 1)).isEmpty() }
        }
        bot.inventory.clear()
        bot.equipment.set(EquipSlot.Weapon.index, "scimitar_class_1")

        // An enemy on ordinary clay is left alone
        val ordinary = source(1..3)
        val victim = member(npc, enemy, ordinary.add(0, 1))
        place(bot, ordinary.add(0, 0))
        tick(15)
        assertNotEquals(victim, bot.target)

        // One on class four or five clay isn't
        val best = source(4..5)
        victim.tele(best.add(0, 1))
        place(bot, best.add(0, 0))
        // Wherever it was walking to is forgotten
        bot.mode = EmptyMode
        until(60, bots) { bot.target != victim }
    }

    @Test
    fun `In the fighting phase player-killers break down the same enemy barrier together`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk") }
        val (npc, bot) = startAlone(bots)
        val team = StealingCreation.team(bot)!!
        val enemy = if (team == "blue") "red" else "blue"
        val mate = bots.first { it != bot && StealingCreation.team(it) == team }
        // An enemy walls off a source
        val index = (0 until StealingCreation.PLOTS).first { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) in 1..3 }
        val origin = StealingCreation.plotTile(npc, index)
        val builder = member(npc, enemy, origin.add(0, 0))
        max(builder, Skill.Construction)
        builder.inventory.add("barrier_class_5", 4)
        builder.objectOption(GameObjects.at(origin.add(1, 2)).first { it.id == "stealing_creation_barrier_space" }, "Build")
        tickIf(10) { StealingCreation.plotOwner(npc, index) != enemy }
        assertEquals(enemy, StealingCreation.plotOwner(npc, index))
        val hp = npc.get<IntArray>("stealing_creation_barrier_hp")!!

        // They also crumble by themselves, ten at a time
        fun struck() = hp[index] % 10 != 0
        for (fighter in listOf(bot, mate)) {
            fighter.inventory.clear()
            fighter.equipment.set(EquipSlot.Weapon.index, "scimitar_class_1")
        }
        place(bot, origin.add(0, 7))
        mate.tele(origin.add(7, 0))

        // Left alone while everyone is building up
        tick(20)
        assertFalse(struck())

        fight(npc)
        val home = StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, enemy)).add(4, 4)
        until(120, bots) {
            // Nobody else about to fight or rob instead
            for (other in bots.filter { StealingCreation.team(it) == enemy }) {
                other.tele(home)
            }
            for (fighter in listOf(bot, mate)) {
                fighter.inventory.clear()
            }
            !struck() && StealingCreation.plotOwner(npc, index) == enemy
        }
        assertEquals(index, npc["stealing_creation_raid_$team", -1])
    }

    @Test
    fun `Player-killers go for whoever carries the most and take a good haul home`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk") }
        val (npc, bot) = startAlone(bots)
        fight(npc)
        val team = StealingCreation.team(bot)!!
        val enemy = if (team == "blue") "red" else "blue"
        val middle = open(npc)
        val near = member(npc, enemy, middle.add(1, 0))
        val laden = member(npc, enemy, middle.add(4, 4))
        // Not clay, which would be worth robbing first
        laden.inventory.add("food_class_1", 12)
        bot.inventory.clear()
        bot.equipment.set(EquipSlot.Weapon.index, "scimitar_class_1")
        place(bot, middle)

        until(20, bots) { bot.target == null }
        assertEquals(laden, bot.target) { "near=${near.index} laden=${laden.index} " + describe(listOf(bot)) }

        // Ten or more things to hand in and it heads for the base
        near.tele(StealingCreation.origin(npc).add(60, 60))
        laden.tele(StealingCreation.origin(npc).add(60, 60))
        bot.inventory.add("barrier_class_1", 12)
        val deposited = bot["stealing_creation_deposited", 0]
        until(200, bots) { bot["stealing_creation_deposited", 0] == deposited }
    }

    @Test
    fun `Bots fight after picking a pocket instead of robbing again`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk") }
        val (npc, bot) = startAlone(bots)
        fight(npc)
        val enemy = if (StealingCreation.team(bot) == "blue") "red" else "blue"
        // Nobody can be fought while standing in a rift or a rock
        val centre = open(npc)
        val middle = (0..7).map { centre.add(it, it) }.first { GameObjects.at(it).isEmpty() && GameObjects.at(it.add(1, 0)).isEmpty() }
        val carrier = member(npc, enemy, middle.add(1, 0))
        carrier.inventory.add("sacred_clay_class_1", 20)
        bot.inventory.clear()
        bot.equipment.set(EquipSlot.Weapon.index, "scimitar_class_1")
        place(bot, middle)

        var robbed = false
        until(80, bots) {
            robbed = robbed || bot.hasClock("stealing_creation_bot_stole")
            bot.target != carrier
        }
        assertTrue(robbed) { describe(listOf(bot)) }
    }

    @Test
    fun `Bots send a haul home through their clay familiar with a deposit scroll`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk") }
        val (npc, bot) = startAlone(bots)
        val team = StealingCreation.team(bot)!!
        max(bot, Skill.Summoning)
        bot["stealing_creation_bot_difficulty"] = 1
        bot.inventory.clear()
        bot.equipment.set(EquipSlot.Weapon.index, "scimitar_class_1")
        place(bot, open(npc))
        bot.inventory.add("sacred_clay_pouch_class_5")
        bot.itemOption("Summon", "sacred_clay_pouch_class_5")
        tick(2)
        bot.inventory.add("clay_deposit_scroll")
        bot.inventory.add("barrier_class_1", 12)
        bot.inventory.add("food_class_2", 8)
        val deposited = bot["stealing_creation_deposited", 0]

        // Whole stacks go in at once, so this takes a handful of ticks however much is carried
        until(12, bots) { bot["stealing_creation_deposited", 0] == deposited }
        assertEquals(0, bot.inventory.count("barrier_class_1"))

        assertNotEquals(StealingCreation.baseIndex(npc, team), StealingCreation.plot(npc, bot.tile))
        assertEquals(0, bot.inventory.count("clay_deposit_scroll"))
    }

    @Test
    fun `Magic player-killers freeze with ancient ice spells and heal with blood spells when hurt`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk_magic") }
        val (npc, bot) = startAlone(bots)
        fight(npc)
        max(bot, Skill.Magic)
        // Easy bots only ever use melee
        bot["stealing_creation_bot_difficulty"] = 1
        bot.experience.set(Skill.Constitution, 14_000_000.0)
        bot.levels.set(Skill.Constitution, 990)
        val enemy = if (StealingCreation.team(bot) == "blue") "red" else "blue"
        val centre = open(npc)
        val middle = (0..7).map { centre.add(it, it) }.first { GameObjects.at(it).isEmpty() && GameObjects.at(it.add(3, 0)).isEmpty() }
        val victim = member(npc, enemy, middle.add(3, 0))
        victim.experience.set(Skill.Constitution, 14_000_000.0)
        bot.inventory.clear()
        bot.equipment.set(EquipSlot.Weapon.index, "staff_class_5")
        bot.inventory.add("elemental_rune", 500)
        bot.inventory.add("catalytic_rune", 500)
        place(bot, middle)

        until(40, bots) {
            victim.levels.set(Skill.Constitution, 990)
            !victim.frozen
        }
        assertEquals("ice_barrage", bot["autocast_spell", ""])

        // Hurt enough for a blood spell, not so badly that it goes home to be healed
        bot.levels.set(Skill.Constitution, 450)
        until(40, bots) {
            victim.levels.set(Skill.Constitution, 990)
            bot.levels.set(Skill.Constitution, bot.levels.get(Skill.Constitution).coerceAtMost(600))
            bot["autocast_spell", ""] != "blood_barrage" || bot.levels.get(Skill.Constitution) <= 450
        }
    }

    @Test
    fun `Bots walk a haul home when their familiar won't take it`() {
        // No familiar will carry anything worth more than this
        Settings.load(mapOf("stealingCreation.lobbyMinutes" to "1", "stealingCreation.minTeamSize" to "2", "stealingCreation.botTeamSize" to "2", "summoning.beastOfBurden.maxValue" to "-1"))
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk") }
        val (npc, bot) = startAlone(bots)
        val team = StealingCreation.team(bot)!!
        max(bot, Skill.Summoning)
        bot["stealing_creation_bot_difficulty"] = 1
        bot.inventory.clear()
        bot.equipment.set(EquipSlot.Weapon.index, "scimitar_class_1")
        place(bot, StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, team)).add(4, 12))
        bot.inventory.add("sacred_clay_pouch_class_5")
        bot.itemOption("Summon", "sacred_clay_pouch_class_5")
        tick(2)
        bot.inventory.add("clay_deposit_scroll")
        bot.inventory.add("barrier_class_1", 12)
        val deposited = bot["stealing_creation_deposited", 0]

        until(120, bots) { bot["stealing_creation_deposited", 0] == deposited }

        assertEquals(StealingCreation.baseIndex(npc, team), StealingCreation.plot(npc, bot.tile))
        assertTrue(bot.beastOfBurden.isEmpty())
    }

    @Test
    fun `Bots fight back whoever attacks them`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk") }
        val (npc, bot) = startAlone(bots)
        fight(npc)
        val enemy = if (StealingCreation.team(bot) == "blue") "red" else "blue"
        val middle = open(npc)
        // Somebody closer would otherwise be picked
        member(npc, enemy, middle.add(1, 0))
        val attacker = member(npc, enemy, middle.add(3, 3))
        attacker["target"] = bot
        bot.inventory.clear()
        bot.equipment.set(EquipSlot.Weapon.index, "scimitar_class_1")
        place(bot, middle)

        until(60, bots) { bot.target == null }
        assertEquals(attacker, bot.target) { describe(listOf(bot)) }
    }

    @Test
    fun `Bots with the Prayer level pray curses and turn to wrath when about to die`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk") }
        val (_, bot) = startAlone(bots)
        bot["stealing_creation_bot_difficulty"] = 1
        bot.experience.set(Skill.Prayer, 14_000_000.0)
        bot.levels.set(Skill.Prayer, 99)
        bot.inventory.clear()
        // Arriving in a game is when the prayer book is chosen
        bot.clear("stealing_creation_bot_played")

        until(8, bots) { bot["stealing_creation_bot_curses", 0] == 0 }
        assertEquals(1, bot["stealing_creation_bot_curses", 0]) { describe(listOf(bot)) }
        assertTrue(bot.isCurses())
        assertFalse(bot.praying("wrath"))

        bot.levels.set(Skill.Constitution, 10)
        until(8, bots) { !bot.praying("wrath") }
        assertTrue(bot.praying("wrath")) { describe(listOf(bot)) }

        bot.levels.set(Skill.Constitution, bot.levels.getMax(Skill.Constitution))
        until(8, bots) { bot.praying("wrath") }
        assertFalse(bot.praying("wrath"))

        // From the normal book it's retribution
        bot.experience.set(Skill.Prayer, 101_333.0)
        bot.levels.set(Skill.Prayer, 50)
        bot.clear("stealing_creation_bot_played")
        until(20, bots) { bot.isCurses() }
        bot.levels.set(Skill.Constitution, 10)
        until(20, bots) { !bot.praying("retribution") }
        assertTrue(bot.praying("retribution")) { describe(listOf(bot)) }
    }

    @Test
    fun `Hard bots change weapon when their target prays against the one in hand`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk_ranged") }
        val (npc, bot) = startAlone(bots)
        fight(npc)
        bot["stealing_creation_bot_difficulty"] = 2
        for (skill in listOf(Skill.Ranged, Skill.Attack)) {
            max(bot, skill)
        }
        val enemy = if (StealingCreation.team(bot) == "blue") "red" else "blue"
        val middle = open(npc)
        bot.inventory.clear()
        bot.equipment.set(EquipSlot.Weapon.index, "bow_class_1")
        bot.equipment.set(EquipSlot.Ammo.index, "arrows_class_1", 100)
        assertTrue(bot.inventory.add("scimitar_class_1"))
        place(bot, middle)
        val target = member(npc, enemy, middle.add(1, 0))
        // Whoever is attacking the bot is who it fights
        target["target"] = bot
        max(target, Skill.Prayer)
        target.addVarbit("activated_prayers", "protect_from_missiles")

        until(20, bots) { bot.equipped(EquipSlot.Weapon).id != "scimitar_class_1" }
        assertEquals("scimitar_class_1", bot.equipped(EquipSlot.Weapon).id) { describe(listOf(bot)) }

        // Back to its own weapon once they stop
        target.removeVarbit("activated_prayers", "protect_from_missiles")
        until(20, bots) { bot.equipped(EquipSlot.Weapon).id != "bow_class_1" }
        assertEquals("bow_class_1", bot.equipped(EquipSlot.Weapon).id) { describe(listOf(bot)) }
    }

    @Test
    fun `Bots hand in gear they haven't the level to wear`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk_magic") }
        val (npc, bot) = startAlone(bots)
        bot["stealing_creation_bot_difficulty"] = 1
        bot.experience.set(Skill.Magic, 0.0)
        bot.levels.set(Skill.Magic, 50)
        bot.inventory.clear()
        bot.equipment.set(EquipSlot.Weapon.index, "staff_class_1")
        bot.inventory.add("elemental_rune", 100)
        bot.inventory.add("catalytic_rune", 100)
        // Class four robes need level 60
        bot.inventory.add("robe_top_class_4", 12)
        val deposited = bot["stealing_creation_deposited", 0]

        until(200, bots) { bot["stealing_creation_deposited", 0] == deposited }

        assertEquals(0, bot.inventory.count("robe_top_class_4"))
    }

    @Test
    fun `A badly hurt bot with no food is healed by its mystic and goes back out`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk") }
        val (npc, bot) = startAlone(bots)
        val team = StealingCreation.team(bot)!!
        val base = StealingCreation.baseIndex(npc, team)
        bot["stealing_creation_bot_difficulty"] = 1
        bot.inventory.clear()
        bot.equipment.set(EquipSlot.Weapon.index, "scimitar_class_1")
        bot.experience.set(Skill.Constitution, 14_000_000.0)
        bot.levels.set(Skill.Constitution, 100)
        place(bot, StealingCreation.plotTile(npc, base).add(4, 12))

        until(60, bots) { bot.levels.get(Skill.Constitution) < bot.levels.getMax(Skill.Constitution) }
        // Not left standing about at home
        until(60, bots) { StealingCreation.plot(npc, bot.tile) == base }
    }

    @Test
    fun `Bots go back to the pens after a game and play the next one`() {
        Settings.load(mapOf("stealingCreation.botTeamSize" to "2"))
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk") }
        val (npc, bot) = startAlone(bots)
        bot["stealing_creation_bot_claim"] = 20
        tick(3)

        StealingCreation.endGame(npc)
        // Queued actions wait for the score screen to be closed
        bot.queue("test") {}
        until(150, bots) { StealingCreationLobby.waiting("blue").size + StealingCreationLobby.waiting("red").size < 4 }

        assertEquals(2, StealingCreationLobby.waiting("blue").size)
        assertTrue(bots.none { it["logged_out", false] || it.contains("stealing_creation_bot_played") || it.contains("stealing_creation_bot_claim") || it.isCurses() }) { describe(bots) }

        StealingCreationLobby.begin()
        until(400, bots) { bots.none { it["stealing_creation_gathered", 0] > 0 } }
    }

    @Test
    fun `Only as many bots as are wanted stay after a game`() {
        Settings.load(mapOf("stealingCreation.botTeamSize" to "1"))
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk") }
        val (npc, _) = startAlone(bots)
        tick(3)

        StealingCreation.endGame(npc)
        tick(10)

        assertEquals(listOf(false, false, true, true), bots.map { it["logged_out", false] })
    }

    @Test
    fun `While building up team-mates each claim a source of their own`() {
        setRandom(Random(4))
        val bots = List(6) { spawn("stealing_creation_pk") }
        val (npc, bot) = startAlone(bots)
        val team = bots.filter { StealingCreation.team(it) == StealingCreation.team(bot) }
        for (mate in team) {
            mate["stealing_creation_bot_difficulty"] = 1
            // The level to wield a weapon made from the best clay, as well as to gather and wall it
            for (skill in listOf(Skill.Attack, Skill.Construction, Skill.Mining, Skill.Woodcutting, Skill.Fishing, Skill.Hunter)) {
                max(mate, skill)
            }
            mate.inventory.clear()
            mate.mode = EmptyMode
        }
        assumeTrue((0 until StealingCreation.PLOTS).count { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) >= 3 } >= team.size)

        tick(60)

        val claims = team.map { it["stealing_creation_bot_claim", -1] }.filter { it != -1 }
        assertTrue(claims.size >= 2) { describe(team) }
        assertEquals(claims.size, claims.toSet().size) { describe(team) }
    }

    @Test
    fun `An unarmed bot attacked at a kiln tries it three times then takes shelter`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_pk") }
        val (npc, bot) = startAlone(bots)
        val kiln = (0 until StealingCreation.PLOTS).first { StealingCreation.plotType(npc, it) == "kiln" }
        bot.inventory.clear()
        bot.equipment.clear(EquipSlot.Weapon.index)
        bot.inventory.add("sacred_clay_class_1", 6)
        place(bot, StealingCreation.plotTile(npc, kiln).add(3, 2))
        var opened = 0

        // Every blow shuts the kiln before anything is made
        until(300, bots) {
            bot.start("under_attack", 16)
            if (bot.hasOpen("stealing_creation_kiln")) {
                opened++
                bot.close("stealing_creation_kiln")
            }
            !StealingCreation.safe(bot) && !bot["stealing_creation_fog", false]
        }

        assertEquals(3, bot["stealing_creation_bot_kiln_tries", 0])
        assertTrue(opened in 1..3)
        assertEquals(6, bot.inventory.count("sacred_clay_class_1"))
    }

    @Test
    fun `Bots break into a kiln the other team has walled off`() {
        setRandom(Random(4))
        val bots = List(4) { spawn("stealing_creation_skiller") }
        val (npc, bot) = startAlone(bots)
        bot["stealing_creation_bot_difficulty"] = 1
        val enemy = if (StealingCreation.team(bot) == "blue") "red" else "blue"
        val kilns = (0 until StealingCreation.PLOTS).filter { StealingCreation.plotType(npc, it) == "kiln" }
        for (kiln in kilns) {
            val origin = StealingCreation.plotTile(npc, kiln)
            val space = (0 until StealingCreation.PLOT_SIZE * StealingCreation.PLOT_SIZE)
                .flatMap { GameObjects.at(origin.add(it % StealingCreation.PLOT_SIZE, it / StealingCreation.PLOT_SIZE)) }
                .first { it.id == "stealing_creation_barrier_space" }
            val builder = member(npc, enemy, origin)
            builder.inventory.add("barrier_class_1", 4)
            builder.objectOption(space, "Build")
            tickIf(30) { StealingCreation.plotOwner(npc, kiln) != enemy }
            builder.tele(StealingCreation.origin(npc).add(60, 60))
            assertEquals(enemy, StealingCreation.plotOwner(npc, kiln))
        }
        val hp = npc.get<IntArray>("stealing_creation_barrier_hp")!!
        for (kiln in kilns) {
            hp[kiln] = 10_000
        }
        // Clay to process, and nowhere open to do it
        bot.inventory.clear()
        bot.inventory.add("sacred_clay_class_1", 27)
        bot.mode = EmptyMode

        // They also crumble by themselves, ten at a time
        until(300, bots) { kilns.all { hp[it] % 10 == 0 } }
        assertTrue(kilns.any { hp[it] % 10 != 0 }) { describe(bots) }
    }

    /**
     * Moves [bot] once it's free to be moved, mid-step through a door the step would put it straight back
     */
    private fun place(bot: Player, tile: Tile) {
        tickIf(30) { bot.delayed }
        bot.tele(tile)
    }

    /**
     * Open ground near the middle of the arena, nobody can be fought in fog or while standing in a rift
     */
    private fun open(npc: NPC): Tile {
        val centre = StealingCreation.origin(npc).add(20, 20)
        val plot = (0 until StealingCreation.PLOTS)
            .filter { StealingCreation.plotType(npc, it) == "empty" }
            .minByOrNull { StealingCreation.plotTile(npc, it).distanceTo(centre) } ?: return centre
        return StealingCreation.plotTile(npc, plot).add(3, 3)
    }

    /**
     * Moves a game on to its fighting phase
     */
    private fun fight(npc: NPC) {
        npc["stealing_creation_ticks"] = TimeUnit.MINUTES.toTicks(Settings["stealingCreation.gameMinutes", 20]) / 2 + 1
    }

    /**
     * Starts a game and gives back its controller and the first bot, with the rest moved out of the way into their bases
     */
    private fun startAlone(bots: List<Player>): Pair<NPC, Player> {
        // Put on teams in the same order every time, the walk to the mystic doesn't always end in the same one
        for (bot in bots) {
            StealingCreationLobby.assign(bot)
        }
        until(150, bots) { StealingCreationLobby.waiting("blue").size + StealingCreationLobby.waiting("red").size < bots.size }
        StealingCreationLobby.begin()
        until(10, bots) { bots.any { StealingCreation.controller(it) == null } }
        return StealingCreation.controller(bots.first())!! to bots.first()
    }

    /**
     * A player standing in the arena as part of [team], who does nothing by themselves
     */
    private fun member(npc: NPC, team: String, tile: Tile): Player {
        val player = createPlayer(tile, name = "sc_member_${count++}")
        player["stealing_creation_controller"] = npc
        player["stealing_creation_team"] = team
        StealingCreation.players(npc, team).add(player)
        return player
    }

    /**
     * Raises the real level, a boosted one would drain away during the game
     */
    private fun max(player: Player, skill: Skill) {
        player.experience.set(skill, 14_000_000.0)
        player.levels.set(skill, 99)
    }

    private fun spawn(roleId: String): Player {
        val allocation = BotSpawns.get("stealing_creation")
        val role = allocation.role(roleId)!!
        val player = createPlayer(Areas["stealing_creation_exit"].random(), name = "sc_bot_${count++}")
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

    private fun until(limit: Int, bots: List<Player>, block: () -> Boolean) {
        var remaining = limit
        while (block()) {
            check(remaining-- > 0) { "Exceeded tick limit $limit\n${describe(bots)}" }
            tick()
        }
    }

    private fun describe(bots: List<Player>) = bots.joinToString("\n") { player ->
        val bot = player.bot
        "${player.accountName} ${player.tile} team=${player["stealing_creation_team", "none"]} inv=${player.inventory.items.filter { it.isNotEmpty() }.groupingBy { it.id }.eachCount()} gathered=${player["stealing_creation_gathered", 0]} processed=${player["stealing_creation_processed", 0]} deposited=${player["stealing_creation_deposited", 0]} kills=${player["stealing_creation_kills", 0]} deaths=${player["stealing_creation_deaths", 0]} eq=${player.equipment.items.filter { it.isNotEmpty() }.map { it.id }} frames=${bot.frames.map { "${it.behaviour.id}[${it.index}]=${it.state}" }}"
    }

    private var count = 0
}

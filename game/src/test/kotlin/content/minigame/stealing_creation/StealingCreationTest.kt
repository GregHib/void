package content.minigame.stealing_creation

import FakeRandom
import WorldTest
import containsMessage
import content.area.wilderness.inMultiCombat
import content.entity.combat.Target
import content.entity.combat.damageDealers
import content.entity.combat.hit.damage
import content.entity.combat.hit.hit
import content.entity.combat.target
import content.entity.combat.underAttack
import content.entity.effect.freeze
import content.entity.effect.transform
import content.entity.player.effect.energy.runEnergy
import content.entity.player.modal.tab.EmoteApi
import content.skill.magic.spell.hasSpellItems
import content.skill.prayer.PrayerConfigs
import content.skill.prayer.getActivePrayerVarKey
import content.skill.prayer.praying
import content.skill.summoning.follower
import content.skill.summoning.openBeastOfBurden
import content.social.trade.offer
import dialogueContinue
import dialogueOption
import floorItemOption
import intEntry
import interfaceOnFloorItem
import interfaceOnItem
import interfaceOption
import itemOnNpc
import itemOption
import kotlinx.coroutines.test.runTest
import messages
import npcOption
import objectOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import playerOption
import skipDialogues
import walk
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.AccountManager
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.AnimationDefinitions
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.move.running
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.PlayerRights
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.rights
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.Items
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.moveAll
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.blocked
import world.gregs.voidps.engine.map.collision.clear
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.engine.suspend.Suspension
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import java.util.concurrent.TimeUnit

internal class StealingCreationTest : WorldTest() {

    private val blueStile = Tile(3131, 3627)
    private val redStile = Tile(3131, 3620)
    private val configured = listOf("stealingCreation.lobbyMinutes", "stealingCreation.gameMinutes", "stealingCreation.minTeamSize").associateWith { Settings[it, ""] }

    @BeforeEach
    fun setup() {
        // No bot top-up: bots spawn on the game dispatcher, racing players created by the test
        Settings.load(mapOf("stealingCreation.lobbyMinutes" to "1", "stealingCreation.gameMinutes" to "20", "stealingCreation.minTeamSize" to "1"))
        createNPC("head_mystic", Tile(3134, 3633))
    }

    @AfterEach
    fun restore() {
        Settings.load(configured)
    }

    @Test
    fun `Can't join carrying items`() {
        val player = createPlayer(Tile(3133, 3627))
        player.inventory.add("coins")

        player.objectOption(GameObjects.find(blueStile, "stealing_creation_stile"), "Climb-over")
        tick(4)

        assertFalse(player.tile in Areas["stealing_creation_blue_lobby"])
        assertTrue((1..4).any { player.interfaces.contains("dialogue_npc_chat$it") })
    }

    @Test
    fun `Climbing a stile joins the team's waiting list`() {
        val player = join("blue")

        assertTrue(player.tile in Areas["stealing_creation_blue_lobby"])
        assertEquals(listOf(player), StealingCreationLobby.waiting("blue"))

        // No emotes while waiting, only until they leave
        assertEquals("Doing an emote in the waiting area might make you miss the start of the game.", EmoteApi.refusal(player))
        player.tele(Tile(3133, 3627))
        tick()
        assertNull(EmoteApi.refusal(player))
    }

    @Test
    fun `Can't join the stronger team`() {
        join("blue")
        val player = createPlayer(Tile(3133, 3627))
        player.levels.set(Skill.Mining, 1)

        player.objectOption(GameObjects.find(blueStile, "stealing_creation_stile"), "Climb-over")
        tick(4)

        assertFalse(player.tile in Areas["stealing_creation_blue_lobby"])
        assertTrue(player.containsMessage("This team is too strong for you to join"))
    }

    @Test
    fun `Can't join the bigger team even when it's weaker`() {
        join("blue")
        join("red").levels.set(Skill.Mining, 99)
        join("blue")
        val player = createPlayer(Tile(3133, 3627))

        player.objectOption(GameObjects.find(blueStile, "stealing_creation_stile"), "Climb-over")
        tick(4)

        assertEquals(2, StealingCreationLobby.waiting("blue").size)
        assertTrue(player.containsMessage("This team is too strong for you to join"))
    }

    @Test
    fun `Game starts once both teams are full`() {
        val (blue, red) = start()

        val npc = StealingCreation.controller(blue)
        assertNotNull(npc)
        assertEquals(npc, StealingCreation.controller(red))
        assertEquals("blue", StealingCreation.team(blue))
        assertEquals("red", StealingCreation.team(red))
        assertEquals("cape_stealing_creation_blue", blue.equipment[EquipSlot.Cape.index].id)
        assertEquals("cape_stealing_creation_red", red.equipment[EquipSlot.Cape.index].id)
        assertEquals(0, StealingCreation.plot(npc!!, blue.tile))
        assertEquals(StealingCreation.baseIndex(npc, "red"), StealingCreation.plot(npc, red.tile))
        assertTrue(StealingCreationLobby.waiting("blue").isEmpty())
    }

    @Test
    fun `Arena has both bases and a class five resource`() {
        // Instances are emptied when freed, which tests skip, so clear what earlier tests left around the next one
        val next = Instances.small()
        Instances.reset()
        for (zone in next.tile.zone.toRectangle(16, 16).toZones()) {
            Collisions.clear(zone)
        }
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!

        val plots = (0 until StealingCreation.PLOTS).map { StealingCreation.plotType(npc, it) }
        // Two players get the smallest arena, the corner of the full grid
        assertEquals(5, StealingCreation.size(npc))
        assertEquals("base", plots.first())
        assertEquals("base", plots[4 + 4 * StealingCreation.GRID])
        assertEquals(25, plots.count { it != "outside" })
        assertEquals(-1, StealingCreation.plot(npc, StealingCreation.origin(npc).add(40, 0)))
        val origin = StealingCreation.origin(npc)
        assertTrue((0 until 40).all { blue.blocked(origin.add(39, it), Direction.EAST) && blue.blocked(origin.add(it, 39), Direction.NORTH) })
        assertEquals(8, plots.count { StealingCreation.resourceClass(it) > 0 })
        assertTrue(plots.any { StealingCreation.resourceClass(it) == 5 })
        assertTrue(plots.count { it == "kiln" } >= 2)
        assertTrue(GameObjects.at(StealingCreation.plotTile(npc, 0).add(3, 3)).any { it.id == "stealing_creation_deposit_table" })
    }

    @Test
    fun `Gather clay from a resource`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val index = (0 until StealingCreation.PLOTS).first { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) == 5 }
        val type = StealingCreation.plotType(npc, index).substringBeforeLast('_')
        val skill = mapOf("rock" to Skill.Mining, "tree" to Skill.Woodcutting, "pool" to Skill.Fishing, "swarm" to Skill.Hunter).getValue(type)
        blue.levels.set(skill, 99)
        val spot = StealingCreation.plotTile(npc, index).add(3, 3)
        blue.tele(spot.add(-1, 0))

        blue.objectOption(GameObjects.at(spot).first { it.id.startsWith("stealing_creation_$type") }, "Collect")
        tickIf(100) { !blue.inventory.contains("sacred_clay_class_5") }

        assertTrue(blue.inventory.contains("sacred_clay_class_5"))
        assertTrue(blue["stealing_creation_gathered", 0] >= 75)

        // Moved away without walking, the gathering doesn't carry on from afar
        blue.tele(spot.add(-6, 0))
        tick(4)
        val carried = blue.inventory.count("sacred_clay_class_5")
        tick(30)
        assertEquals(carried, blue.inventory.count("sacred_clay_class_5"))
    }

    @Test
    fun `Walking off from a resource ends the gathering animation`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val index = (0 until StealingCreation.PLOTS).first { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) == 5 }
        val type = StealingCreation.plotType(npc, index).substringBeforeLast('_')
        val skill = mapOf("rock" to Skill.Mining, "tree" to Skill.Woodcutting, "pool" to Skill.Fishing, "swarm" to Skill.Hunter).getValue(type)
        blue.levels.set(skill, 99)
        val spot = StealingCreation.plotTile(npc, index).add(3, 3)
        blue.tele(spot.add(-1, 0))
        blue.objectOption(GameObjects.at(spot).first { it.id.startsWith("stealing_creation_$type") }, "Collect")
        tick(3)
        assertTrue(blue.hasClock("stealing_creation_held"))

        // The client holds a player still until this animation ends, while the server walks on without them
        blue.walk(blue.tile.addX(-3))
        tick(2)

        assertFalse(blue.hasClock("stealing_creation_held"))
    }

    @Test
    fun `Can't gather with a full inventory or from an empty source`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val index = (0 until StealingCreation.PLOTS).first { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) == 5 }
        val type = StealingCreation.plotType(npc, index).substringBeforeLast('_')
        val skill = mapOf("rock" to Skill.Mining, "tree" to Skill.Woodcutting, "pool" to Skill.Fishing, "swarm" to Skill.Hunter).getValue(type)
        blue.levels.set(skill, 99)
        val spot = StealingCreation.plotTile(npc, index).add(3, 3)
        blue.tele(spot.add(-1, 0))
        blue.inventory.add("sacred_clay_class_1", 28)

        blue.objectOption(GameObjects.at(spot).first { it.id.startsWith("stealing_creation_$type") }, "Collect")
        tick(20)

        assertEquals(0, blue["stealing_creation_gathered", 0])
        assertEquals(0, blue.inventory.count("sacred_clay_class_5"))

        blue.inventory.clear()
        npc.get<IntArray>("stealing_creation_clay")!![index] = 1
        blue.objectOption(GameObjects.at(spot).first { it.id.startsWith("stealing_creation_$type") }, "Collect")
        tickIf(400) { npc.get<IntArray>("stealing_creation_clay")!![index] > 0 }
        tick(10)

        val source = GameObjects.at(spot).first { it.id.startsWith("stealing_creation_$type") }
        assertEquals("stealing_creation_${type}_class_5_empty", source.id)
        assertEquals(-1, source.def(blue).options?.indexOf("Collect") ?: -1)
        val gathered = blue.inventory.count("sacred_clay_class_5")
        tick(20)
        assertEquals(gathered, blue.inventory.count("sacred_clay_class_5"))
    }

    @Test
    fun `Clay is gathered at most once every three ticks`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val index = (0 until StealingCreation.PLOTS).first { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) == 5 }
        val type = StealingCreation.plotType(npc, index).substringBeforeLast('_')
        val skill = mapOf("rock" to Skill.Mining, "tree" to Skill.Woodcutting, "pool" to Skill.Fishing, "swarm" to Skill.Hunter).getValue(type)
        blue.levels.set(skill, 99)
        val spot = StealingCreation.plotTile(npc, index).add(3, 3)
        blue.tele(spot.add(-1, 0))
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })

        blue.objectOption(GameObjects.at(spot).first { it.id.startsWith("stealing_creation_$type") }, "Collect")
        tickIf(10) { !blue.inventory.contains("sacred_clay_class_5") }
        val first = blue.inventory.count("sacred_clay_class_5")
        val left = npc.get<IntArray>("stealing_creation_clay")!![index]
        tick(30)

        assertEquals(first + 10, blue.inventory.count("sacred_clay_class_5"))
        // Whatever its class, the source gives up one for each
        assertEquals(left - 10, npc.get<IntArray>("stealing_creation_clay")!![index])
    }

    @Test
    fun `Depositing items scores their value`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        blue.inventory.add("sacred_clay_class_1", 5)
        // One of each tool they can use is kept back, a tool beyond their level isn't
        assertTrue(blue.inventory.add("pickaxe_class_1", 2))
        assertTrue(blue.inventory.add("hatchet_class_5"))
        val table = GameObjects.at(StealingCreation.plotTile(npc, 0).add(3, 3)).first { it.id == "stealing_creation_deposit_table" }

        blue.objectOption(table, "Deposit-all")
        tick(3)

        assertFalse(blue.inventory.contains("sacred_clay_class_1"))
        assertEquals(1, blue.inventory.count("pickaxe_class_1"))
        assertFalse(blue.inventory.contains("hatchet_class_5"))
        assertEquals(5, npc.get<MutableMap<String, Int>>("stealing_creation_blue_stock")!!["sacred_clay_class_1"])
        assertTrue(blue["stealing_creation_deposited", 0] > 0)
    }

    @Test
    fun `Only the other team can be attacked outside their base`() {
        val (blue, red) = start()
        val teammate = createPlayer(Tile(3130, 3627))
        val npc = StealingCreation.controller(blue)!!
        val middle = StealingCreation.origin(npc).add(30, 30)
        blue.tele(middle)
        red.tele(middle.addX(1))
        teammate["stealing_creation_controller"] = npc
        teammate["stealing_creation_team"] = "blue"
        teammate.tele(middle.addY(1))
        tick()

        assertTrue(Target.attackable(blue, red))
        assertFalse(Target.attackable(blue, teammate))

        red.tele(StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, "red")).add(3, 2))
        tick()
        assertFalse(Target.attackable(blue, red))
    }

    @Test
    fun `Everything carried and worn lands where a player falls for their killer alone, then everyone`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val middle = StealingCreation.origin(npc).add(30, 30)
        blue.tele(middle)
        red.tele(middle.addX(3))
        red.running = true
        red.inventory.add("sacred_clay_class_1", 3)
        red.inventory.add("arrows_class_5", 60)
        red.equipment.set(EquipSlot.Weapon.index, "staff_class_3")
        red.walk(middle.addX(-8))
        tick(2)
        val hit = red.tile

        red.damage(10_000, source = blue)
        tick()
        // Still had a step to finish
        val fell = red.tile
        assertNotEquals(hit, fell)
        tickIf(10) { red.dead }

        assertTrue(FloorItems.at(hit).isEmpty())
        val dropped = FloorItems.at(fell).toList()
        assertEquals(mapOf("sacred_clay_class_1" to 3, "arrows_class_5" to 60, "staff_class_3" to 1), dropped.groupBy { it.id }.mapValues { (_, items) -> items.sumOf { it.amount } })
        assertTrue(dropped.all { it.owner == blue.accountName })
        // Only the cape stays on
        assertTrue(red.inventory.isEmpty())
        assertEquals(listOf("cape_stealing_creation_red"), red.equipment.items.filter { it.isNotEmpty() }.map { it.id })

        // A minute for the killer and another for anyone
        tick(98)
        assertTrue(dropped.all { it.owner == blue.accountName })
        tick(4)
        assertTrue(FloorItems.at(fell).containsAll(dropped))
        assertTrue(dropped.all { it.owner == null })
        tick(100)
        assertTrue(FloorItems.at(fell).isEmpty())
    }

    @Test
    fun `Protect item keeps the most valuable thing carried or worn`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val middle = StealingCreation.origin(npc).add(30, 30)
        blue.tele(middle)
        red.tele(middle.addX(1))
        red.inventory.add("sacred_clay_class_5", 2)
        red.inventory.add("arrows_class_5", 60)
        red.equipment.set(EquipSlot.Weapon.index, "staff_class_3")
        red.addVarbit(red.getActivePrayerVarKey(), "protect_item")
        tick()
        val fell = red.tile

        red.damage(10_000, source = blue)
        tick(10)

        assertEquals(listOf("staff_class_3"), red.inventory.items.filter { it.isNotEmpty() }.map { it.id })
        assertEquals(mapOf("sacred_clay_class_5" to 2, "arrows_class_5" to 60), FloorItems.at(fell).groupBy { it.id }.mapValues { (_, items) -> items.sumOf { it.amount } })
    }

    @Test
    fun `Killed players drop their items but admins drop nothing`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val middle = StealingCreation.origin(npc).add(30, 30)
        blue.tele(middle)
        red.tele(middle.addX(1))
        red.inventory.add("sacred_clay_class_1", 2)
        tick()
        val deathTile = red.tile

        blue.target = red
        red.damage(10_000, source = blue)
        tick(2)
        // Not until they've fallen
        assertTrue(FloorItems.at(deathTile).none { it.id == "sacred_clay_class_1" })
        assertFalse(blue.containsMessage("You killed"))
        tick(8)
        assertTrue(FloorItems.at(deathTile).any { it.id == "sacred_clay_class_1" })
        assertTrue(blue.containsMessage("You killed"))
        assertTrue(blue.containsMessage("Your target seems to have disappeared."))
        assertTrue(red.containsMessage("killed you!"))
        assertEquals(1, blue["stealing_creation_kills", 0])
        assertEquals(1, red["stealing_creation_deaths", 0])
        // Gone two minutes after it fell
        tick(200)
        assertTrue(FloorItems.at(deathTile).none { it.id == "sacred_clay_class_1" })

        blue.rights = PlayerRights.Admin
        blue.inventory.add("sacred_clay_class_1", 2)
        val adminTile = blue.tile
        blue.damage(10_000, source = red)
        tick(10)
        assertTrue(FloorItems.at(adminTile).none { it.id == "sacred_clay_class_1" })
        assertEquals(0, blue.inventory.count("sacred_clay_class_1"))
    }

    @Test
    fun `Give items to a team-mate`() {
        val (blue, _) = start()
        val teammate = createPlayer(blue.tile.addY(1))
        teammate["stealing_creation_controller"] = StealingCreation.controller(blue)!!
        teammate["stealing_creation_team"] = "blue"
        blue.inventory.add("sacred_clay_class_1", 3)

        blue.playerOption(teammate, "Give-to")
        tick()
        blue.interfaceOption("trade_side", "offer", "Offer-All", item = Item("sacred_clay_class_1"), slot = blue.inventory.indexOf("sacred_clay_class_1"))
        blue.interfaceOption("stealing_creation_trade", "accept", "Accept")

        assertEquals(0, blue.inventory.count("sacred_clay_class_1"))
        assertEquals(3, teammate.inventory.count("sacred_clay_class_1"))
        assertFalse(blue.interfaces.contains("stealing_creation_trade"))
    }

    @Test
    fun `Pickpocket an enemy within twenty thieving levels`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val tile = StealingCreation.plotTile(npc, 27).add(4, 4)
        blue.tele(tile)
        red.tele(tile.addY(1))
        blue.levels.set(Skill.Thieving, 30)
        red.levels.set(Skill.Thieving, 51)
        red.inventory.add("sacred_clay_class_2", 4)

        blue.playerOption(red, "Pickpocket")
        tick(4)
        assertTrue(blue.containsMessage("You need a Thieving level within 20"))
        assertEquals(4, red.inventory.count("sacred_clay_class_2"))

        red.levels.set(Skill.Thieving, 50)
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })
        blue.playerOption(red, "Pickpocket")
        tick(4)
        assertTrue(blue.containsMessage("You fail to pick"))
        assertEquals(4, red.inventory.count("sacred_clay_class_2"))

        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        blue.playerOption(red, "Pickpocket")
        tick(4)
        assertEquals(3, red.inventory.count("sacred_clay_class_2"))
        assertEquals(1, blue.inventory.count("sacred_clay_class_2"))
        assertTrue(red.containsMessage("You have been pickpocketed by"))

        red.rights = PlayerRights.Admin
        blue.playerOption(red, "Pickpocket")
        tick(4)
        assertTrue(blue.containsMessage("You can't pickpocket that player."))
        assertEquals(3, red.inventory.count("sacred_clay_class_2"))

        blue.playerOption(red, "Give-to")
        tick()
        assertTrue(blue.containsMessage("You can only give items to someone on your team."))
    }

    @Test
    fun `Rifts are jumped across their line from whichever end the player arrives`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val index = (0 until StealingCreation.PLOTS).firstOrNull { StealingCreation.plotType(npc, it) == "rift" }
        assumeTrue(index != null)
        val origin = StealingCreation.plotTile(npc, index!!)
        val rifts = (0 until StealingCreation.PLOT_SIZE).flatMap { x -> (0 until StealingCreation.PLOT_SIZE).map { y -> origin.add(x, y) } }
            .filter { tile -> GameObjects.at(tile).any { it.id == "stealing_creation_rift" } }
        val northSouth = rifts.map { it.x }.distinct().size < rifts.map { it.y }.distinct().size
        val rift = rifts.first()
        // Stand past the end of the line, as walking up to it would
        blue.tele(if (northSouth) rifts.minBy { it.y }.addY(-1) else rifts.minBy { it.x }.addX(-1))
        blue.levels.set(Skill.Agility, 40)

        blue.objectOption(GameObjects.at(rift).first { it.id == "stealing_creation_rift" }, "Jump")
        tick(12)

        assertTrue(GameObjects.at(blue.tile).none { it.id == "stealing_creation_rift" })
        if (northSouth) {
            assertEquals(rift.y, blue.tile.y)
            assertTrue(rifts.all { it.x < blue.tile.x } || rifts.all { it.x > blue.tile.x })
        } else {
            assertEquals(rift.x, blue.tile.x)
            assertTrue(rifts.all { it.y < blue.tile.y } || rifts.all { it.y > blue.tile.y })
        }
    }

    @Test
    fun `Game ends after the time limit and rewards points`() {
        val (blue, red) = start()
        blue["stealing_creation_gathered"] = 25_000
        // Carrying the only clay in the game wins it for the team
        blue.inventory.add("sacred_clay_class_1")

        tick(TimeUnit.MINUTES.toTicks(20) + 2)

        assertNull(StealingCreation.controller(blue))
        assertTrue(blue.tile in Areas["stealing_creation_portal"])
        assertTrue(red.tile in Areas["stealing_creation_portal"])
        assertEquals(StealingCreation.rewardPoints(27_500), blue["stealing_creation_reward_points", 0])
        assertEquals("", blue.equipment[EquipSlot.Cape.index].id)
    }

    @Test
    fun `Leaving through the mystic locks the player out`() {
        val (blue, _) = start()

        StealingCreation.leave(blue, deserter = true)
        tick()

        assertNull(StealingCreation.controller(blue))
        assertTrue(blue.containsMessage("You have quit this game of Stealing Creation."))
        assertTrue(blue.containsMessage("You left the game before it ended. You lose all of your points."))
        val player = blue
        player.tele(Tile(3133, 3627))
        player.objectOption(GameObjects.find(blueStile, "stealing_creation_stile"), "Climb-over")
        tick(4)
        assertTrue(player.containsMessage("You have betrayed the mystics"))
    }

    @Test
    fun `Items carried when quitting appear in the team's base`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val teammate = createPlayer(blue.tile.addY(1))
        teammate["stealing_creation_controller"] = npc
        teammate["stealing_creation_team"] = "blue"
        StealingCreation.players(npc, "blue").add(teammate)
        blue.inventory.add("sacred_clay_class_3", 2)

        StealingCreation.leave(blue, deserter = true)

        assertEquals(2, npc.get<MutableMap<String, Int>>("stealing_creation_blue_stock")!!["sacred_clay_class_3"])
        assertFalse(npc["stealing_creation_ended", false])
    }

    @Test
    fun `Logging out of a game locks the player out like leaving does`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val teammate = join(npc, "blue")
        blue.inventory.add("sacred_clay_class_3", 2)

        runTest { get<AccountManager>().logout(blue, false) }
        tick(3)

        assertEquals(listOf(teammate), StealingCreation.players(npc, "blue"))
        assertEquals(2, npc.get<MutableMap<String, Int>>("stealing_creation_blue_stock")!!["sacred_clay_class_3"])
        // Kept when they log back in
        assertTrue(VariableDefinitions.get("stealing_creation_deserter")!!.persistent)
        assertFalse(StealingCreationLobby.allowed(blue))
    }

    @Test
    fun `Logging out in a fight drops what was carried for the attacker`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        join(npc, "red")
        val middle = StealingCreation.origin(npc).add(30, 30)
        blue.tele(middle)
        red.tele(middle.addX(1))
        red.inventory.add("arrows_class_5", 600)
        red.addVarbit(red.getActivePrayerVarKey(), "protect_item")
        tick()
        val tile = red.tile

        blue.playerOption(red, "Attack")
        tickIf(30) { red.damageDealers.isEmpty() }
        assertTrue(red.underAttack)
        runTest { get<AccountManager>().logout(red, false) }
        tick(3)

        val dropped = FloorItems.at(tile)
        assertEquals(599, dropped.filter { it.id == "arrows_class_5" }.sumOf { it.amount })
        assertTrue(dropped.all { it.owner == blue.accountName })
        assertEquals(1, blue["stealing_creation_kills", 0])
        // Only what the prayer kept goes home
        assertEquals(mapOf("arrows_class_5" to 1), npc.get<MutableMap<String, Int>>("stealing_creation_red_stock"))
    }

    @Test
    fun `Logging out while dying still drops everything for the killer`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        join(npc, "red")
        val middle = StealingCreation.origin(npc).add(30, 30)
        blue.tele(middle)
        red.tele(middle.addX(1))
        red.inventory.add("sacred_clay_class_1", 2)
        tick()
        val tile = red.tile

        red.damage(10_000, source = blue)
        tick(2)
        assertTrue(red.dead)
        runTest { get<AccountManager>().logout(red, false) }
        tick(8)

        assertEquals(2, FloorItems.at(tile).filter { it.id == "sacred_clay_class_1" }.sumOf { it.amount })
        assertTrue(npc.get<MutableMap<String, Int>>("stealing_creation_red_stock").isNullOrEmpty())
        assertEquals(1, blue["stealing_creation_kills", 0])
    }

    @ParameterizedTest
    @ValueSource(ints = [1, 2, 3, 4, 5])
    fun `Clay familiar deposits its load from the actual familiar tab and minimap orb`(tier: Int) {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        blue.levels.set(Skill.Summoning, 99)
        blue.experience.set(Skill.Summoning, 14_000_000.0)
        val pouch = "sacred_clay_pouch_class_$tier"
        blue.inventory.add(pouch)
        blue.inventory.add("clay_deposit_scroll", 3)
        blue.itemOption("Summon", pouch)
        tick(3)
        assertNotNull(blue.follower)
        assertEquals("clay_familiar_class_${tier}_familiar_combat", blue.follower!!.transform)
        assertEquals(60, blue["summoning_special_points_remaining", 0])
        assertEquals(30, blue["summoning_special_points_needed", 0])
        val deposit = world.gregs.voidps.engine.data.definition.InterfaceDefinitions.getComponent("familiar_details", "cast_clay_deposit")!!
        assertEquals(201, deposit.index)
        assertTrue(deposit.options!!.contains("Cast"))
        for ((index, iface) in listOf("familiar_details", "summoning_orb").withIndex()) {
            blue.inventory.add("sacred_clay_class_2")
            blue.itemOnNpc(blue.follower!!, blue.inventory.indexOf("sacred_clay_class_2"))
            tick(3)
            assertEquals(1, blue.beastOfBurden.count("sacred_clay_class_2"))
            blue.interfaceOption(iface, "cast_clay_deposit", "Cast")
            tick(4)
            assertTrue(blue.beastOfBurden.isEmpty())
            assertEquals(2 - index, blue.inventory.count("clay_deposit_scroll"))
            assertEquals(30 - 30 * index, blue["summoning_special_points_remaining", 0])
            assertEquals(index + 1, npc.get<MutableMap<String, Int>>("stealing_creation_blue_stock")!!["sacred_clay_class_2"])
        }
        blue.inventory.add("sacred_clay_class_2")
        blue.itemOnNpc(blue.follower!!, blue.inventory.indexOf("sacred_clay_class_2"))
        tick(3)
        blue.interfaceOption("familiar_details", "cast_clay_deposit", "Cast")
        tick(2)
        assertTrue(blue.containsMessage("does not have enough special move points"))
        assertEquals(1, blue.beastOfBurden.count("sacred_clay_class_2"))
        assertEquals(1, blue.inventory.count("clay_deposit_scroll"))
    }

    @Test
    fun `Buy a reward with points`() {
        val player = createPlayer(Tile(3142, 3635))
        player["stealing_creation_reward_points"] = 25
        player.open("stealing_creation_rewards")

        player.interfaceOption("stealing_creation_rewards", "morphic_head", "Select-reward")
        player.interfaceOption("stealing_creation_rewards", "purchase", "Purchase-reward")
        player.interfaceOption("stealing_creation_rewards", "purchase", "Purchase-reward")

        assertEquals(1, player.inventory.count("sacred_clay_helm"))
        assertEquals(1, player["stealing_creation_reward_points", 0])
        // Bought fully charged
        val slot = player.inventory.indexOf("sacred_clay_helm")
        assertEquals(24450, player.inventory[slot].charges())
        player.itemOption("Count-charges", "sacred_clay_helm")
        tick()
        assertTrue(player.containsMessage("This item has 100% of its charges remaining.")) { player.messages.takeLast(3).toString() }
    }

    @Test
    fun `Reward points ladder`() {
        assertEquals(0, StealingCreation.rewardPoints(999))
        assertEquals(19, StealingCreation.rewardPoints(19_999))
        assertEquals(20, StealingCreation.rewardPoints(20_000))
        assertEquals(23, StealingCreation.rewardPoints(34_000))
        assertEquals(26, StealingCreation.rewardPoints(146_000))
    }

    @Test
    fun `Players are only hidden while standing in the fog itself`() {
        // Every obstacle placed is the third kind, fog
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 2.coerceAtMost(until - 1)
        })
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val index = (0 until StealingCreation.PLOTS).first { StealingCreation.plotType(npc, it) == "fog" }
        val origin = StealingCreation.plotTile(npc, index)
        val tiles = (0 until StealingCreation.PLOT_SIZE).flatMap { x -> (0 until StealingCreation.PLOT_SIZE).map { y -> origin.add(x, y) } }
        val fog = tiles.firstNotNullOf { tile -> GameObjects.at(tile).firstOrNull { it.id == "stealing_creation_fog" } }
        val clear = tiles.first { it.x !in fog.tile.x until fog.tile.x + fog.width || it.y !in fog.tile.y until fog.tile.y + fog.height }

        // Somebody following loses them as they hide
        red.tele(clear)
        red.mode = Follow(red, blue)
        blue.tele(fog.tile.add(1, 1))
        tick()
        assertTrue(blue["stealing_creation_fog", false])
        assertFalse(red.mode is Follow)

        // Nothing is struck back from hiding, and the familiar is left alone
        blue["vengeance"] = true
        blue.damage(100, source = red)
        tick(2)
        assertTrue(blue.contains("vengeance"))
        blue.openBeastOfBurden()
        assertTrue(blue.containsMessage("You can't do that while you are hidden."))

        // Out of sight and off other players' menus, which the client takes from the appearance
        tick(2)
        assertTrue(blue.appearance.hidden)

        blue.tele(clear)
        tick()
        assertFalse(blue["stealing_creation_fog", false])
        tick(2)
        assertFalse(blue.appearance.hidden)
    }

    @Test
    fun `Fog is walked through and leaves players walking for a moment after`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 2.coerceAtMost(until - 1)
        })
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val index = (0 until StealingCreation.PLOTS).first { StealingCreation.plotType(npc, it) == "fog" }
        val origin = StealingCreation.plotTile(npc, index)
        val tiles = (0 until StealingCreation.PLOT_SIZE).flatMap { x -> (0 until StealingCreation.PLOT_SIZE).map { y -> origin.add(x, y) } }
        val fog = tiles.firstNotNullOf { tile -> GameObjects.at(tile).firstOrNull { it.id == "stealing_creation_fog" } }
        // Towards the middle of the arena, so there's room to keep going
        val east = fog.tile.x - StealingCreation.origin(npc).x < StealingCreation.size(npc) * StealingCreation.PLOT_SIZE / 2
        val start = fog.tile.add(if (east) 0 else fog.width - 1, 1)
        blue.running = true
        blue.tele(start)
        tick()
        assertTrue(blue["stealing_creation_fog", false])

        blue.walk(start.addX(if (east) 18 else -18))
        val moved = mutableListOf<Int>()
        var left = -1
        repeat(14) { step ->
            val before = blue.tile
            tick()
            moved.add(before.distanceTo(blue.tile))
            if (left == -1 && !blue["stealing_creation_fog", false]) {
                left = step
            }
        }

        assertTrue(left > 0) { "Never left the fog: $moved" }
        // One tile a tick inside, and for five ticks after stepping out
        assertTrue(moved.take(left + 5).all { it <= 1 }) { "Ran in or straight out of the fog: $moved, left at $left" }
        assertTrue(moved.drop(left + 5).any { it == 2 }) { "Never ran again: $moved, left at $left" }
    }

    @Test
    fun `Stepping into fog stops players wherever they were going`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 2.coerceAtMost(until - 1)
        })
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val index = (0 until StealingCreation.PLOTS).first { StealingCreation.plotType(npc, it) == "fog" }
        val origin = StealingCreation.plotTile(npc, index)
        val tiles = (0 until StealingCreation.PLOT_SIZE).flatMap { x -> (0 until StealingCreation.PLOT_SIZE).map { y -> origin.add(x, y) } }
        val fog = tiles.firstNotNullOf { tile -> GameObjects.at(tile).firstOrNull { it.id == "stealing_creation_fog" } }
        val outside = fog.tile.add(-1, 1)
        val beyond = fog.tile.add(fog.width, 1)
        val target = createNPC("mystic", beyond)
        blue.running = true

        val journeys = listOf<() -> Unit>(
            { blue.walk(beyond) },
            { blue.npcOption(target, "Talk-to") },
        )
        for (journey in journeys) {
            blue.tele(outside)
            tick(8)
            assertFalse(blue["stealing_creation_fog", false])

            journey()
            tick(6)

            // On the first tile of it, not a run further in
            assertEquals(fog.tile.add(0, 1), blue.tile)
            assertTrue(blue["stealing_creation_fog", false])
            assertTrue(blue.steps.isEmpty())
            assertFalse(blue.containsMessage("I can't reach that."))
        }

        // Free to move about inside, only at a walk
        blue.walk(fog.tile.add(3, 1))
        tick(1)
        assertEquals(fog.tile.add(1, 1), blue.tile)
        tick(3)
        assertEquals(fog.tile.add(3, 1), blue.tile)
    }

    @Test
    fun `Can't rest while hidden in fog`() {
        val (blue, _) = start()
        blue["stealing_creation_fog"] = true

        blue.interfaceOption("energy_orb", "run_background", "Rest")

        assertTrue(blue.containsMessage("You cannot rest in this form"))
        assertEquals("walk", blue["movement", "walk"])
    }

    private fun join(team: String): Player {
        val player = createPlayer(Tile(3133, if (team == "blue") 3627 else 3620), name = "$team${StealingCreationLobby.waiting(team).size}")
        val stile = if (team == "blue") blueStile else redStile
        player.objectOption(GameObjects.find(stile, if (team == "blue") "stealing_creation_stile" else "stealing_creation_stile_2"), "Climb-over")
        tick(4)
        return player
    }

    @Test
    fun `The kiln protects whoever opens it in peace, not someone already under attack`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val kiln = (0 until StealingCreation.PLOTS).first { StealingCreation.plotType(npc, it) == "kiln" }
        val obj = GameObjects.at(StealingCreation.plotTile(npc, kiln).add(3, 3)).first { it.id == "stealing_creation_kiln" }
        blue.inventory.add("sacred_clay_class_1", 2)
        blue.tele(obj.tile.addY(-1))
        red.tele(obj.tile.add(1, -1))

        blue.objectOption(obj, "Process")
        tick(2)
        assertTrue(blue.interfaces.contains("stealing_creation_kiln"))
        assertTrue(blue.hasClock("stealing_creation_kiln_protection"))
        blue.close("stealing_creation_kiln")

        // With a fight already on it opens without protection, and the first blow breaks off the work
        blue.start("under_attack", 16)
        blue.objectOption(obj, "Process")
        tick(2)
        assertTrue(blue.interfaces.contains("stealing_creation_kiln"))
        assertFalse(blue.hasClock("stealing_creation_kiln_protection"))
        blue.damage(10, source = red)
        tick(2)
        assertFalse(blue.interfaces.contains("stealing_creation_kiln"))
        // It can be opened again straight away
        blue.objectOption(obj, "Process")
        tick(2)
        assertTrue(blue.interfaces.contains("stealing_creation_kiln"))
    }

    @Test
    fun `Kiln stays open after making an item`() {
        val (blue, _) = start()
        blue.levels.set(Skill.Smithing, 99)
        blue.inventory.add("sacred_clay_class_5")
        blue.inventory.add("sacred_clay_class_1")
        blue.open("stealing_creation_kiln")
        blue["stealing_creation_kiln_class"] = 5

        blue.interfaceOption("stealing_creation_kiln", "hatchet", "Make 1", optionIndex = 0)
        tick()

        assertTrue(blue.inventory.contains("hatchet_class_5"))
        assertTrue(blue.interfaces.contains("stealing_creation_kiln"))
        assertEquals(1, blue["stealing_creation_kiln_class", 0])
    }

    @Test
    fun `Items offered on the give screen don't leave the game`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val redMystic: NPC = npc["stealing_creation_red_mystic"]!!
        blue.inventory.add("sacred_clay_class_5", 3)
        blue["stealing_creation_give_target"] = red
        blue.open("stealing_creation_trade")
        blue.inventory.moveAll(blue.offer)

        StealingCreation.endGame(npc)
        tick(2)

        assertEquals(0, blue.inventory.count("sacred_clay_class_5"))
        assertEquals(0, blue.offer.count("sacred_clay_class_5"))
        assertEquals(-1, redMystic.index)
    }

    @Test
    fun `Logging out while climbing in leaves the waiting list`() {
        val player = createPlayer(Tile(3133, 3627))
        StealingCreationLobby.waiting("blue").add(player)

        Despawn.player(player)

        assertFalse(player in StealingCreationLobby.waiting("blue"))
    }

    @Test
    fun `Only Home Teleport leaves a game, and nothing made comes along`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val teammate = createPlayer(blue.tile.addY(1))
        teammate["stealing_creation_controller"] = npc
        teammate["stealing_creation_team"] = "blue"
        StealingCreation.players(npc, "blue").add(teammate)
        blue.inventory.add("sacred_clay_class_3", 2)

        // Any other teleport is refused where they stand
        val stood = blue.tile
        Teleport.teleport(blue, Tile(3222, 3218), "modern", "varrock_teleport")
        tick(6)
        assertEquals(npc, StealingCreation.controller(blue))
        assertEquals(stood, blue.tile)
        assertTrue(blue.containsMessage("You can't teleport out of Stealing Creation."))

        Teleport.teleport(blue, Tile(3222, 3218), "modern", "lumbridge_home_teleport")
        tick(6)

        assertNull(StealingCreation.controller(blue))
        assertTrue(blue.tile in Areas["stealing_creation_portal"])
        assertTrue(blue.inventory.isEmpty())
        assertEquals(2, npc.get<MutableMap<String, Int>>("stealing_creation_blue_stock")!!["sacred_clay_class_3"])
    }

    @Test
    fun `Logging in with no game to go back to leaves its items behind`() {
        val (blue, _) = start()
        blue.inventory.add("sacred_clay_class_1", 3)
        // As saved by a server that stopped mid-game: still in the arena, with nothing left of the game itself
        blue.clear("stealing_creation_controller")

        Spawn.player(blue)

        assertTrue(blue.tile in Areas["stealing_creation_portal"])
        assertTrue(blue.inventory.isEmpty())
        assertTrue(blue.equipment.isEmpty())
    }

    @Test
    fun `Dying as the game ends respawns at the exit`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val middle = StealingCreation.origin(npc).add(30, 30)
        blue.tele(middle)
        red.tele(middle.addX(1))
        tick()

        red.damage(10_000, source = blue)
        tick(2)
        StealingCreation.endGame(npc)
        tick(10)

        assertTrue(red.tile in Areas["stealing_creation_portal"])
    }

    @Test
    fun `Taking more from the base than was handed in can't cost reward points`() {
        assertEquals(0, StealingCreation.rewardPoints(-5_500))
    }

    @Test
    fun `A familiar doesn't come back to somebody who logged out of a game`() {
        val (blue, _) = start()
        join(StealingCreation.controller(blue)!!, "blue")
        blue.levels.set(Skill.Summoning, 99)
        blue.experience.set(Skill.Summoning, 14_000_000.0)
        blue.inventory.add("sacred_clay_pouch_class_1")
        blue.itemOption("Summon", "sacred_clay_pouch_class_1")
        tick(2)
        val familiar = blue.follower!!
        assertTrue(blue["familiar_details_minutes_remaining", 0] > 0)

        runTest { get<AccountManager>().logout(blue, false) }
        tick(3)

        // What's saved is what brings a familiar back at login
        assertEquals(0, blue["familiar_details_minutes_remaining", 0])
        assertEquals(0, blue["familiar_details_seconds_remaining", 0])
        assertEquals(-1, familiar.index)
    }

    @Test
    fun `A familiar summoned as the game ends doesn't leave with its owner`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        blue.levels.set(Skill.Summoning, 99)
        blue.experience.set(Skill.Summoning, 14_000_000.0)
        blue.inventory.add("sacred_clay_pouch_class_1")

        blue.itemOption("Summon", "sacred_clay_pouch_class_1")
        tick()
        StealingCreation.endGame(npc)
        tick(6)

        assertNull(blue.follower)
    }

    @Test
    fun `Base tables offer every kind in stock a page at a time`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val origin = StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, "blue"))
        val table = (0 until StealingCreation.PLOT_SIZE * StealingCreation.PLOT_SIZE)
            .flatMap { GameObjects.at(origin.add(it % StealingCreation.PLOT_SIZE, it / StealingCreation.PLOT_SIZE)) }
            .first { it.id == "stealing_creation_tool_table" }
        for (id in listOf("pickaxe_class_5") + (1..5).map { "butterfly_net_class_$it" }) {
            BaseTables.store(blue, id, 1)
        }

        // The kind first, then its class
        blue.objectOption(table, "Take-tool")
        tickIf(20) { blue.dialogue == null }
        blue.dialogueOption(1)
        tick()
        // A class with none in stock is listed but can't be taken
        blue.dialogueOption(1)
        tick()
        assertTrue(blue.inventory.isEmpty())
        assertTrue(blue.containsMessage("There are none of that class on the table."))

        blue.objectOption(table, "Take-tool")
        tickIf(20) { blue.dialogue == null }
        blue.dialogueOption(1)
        tick()
        blue.dialogueOption(5)
        tick()

        assertEquals(1, blue.inventory.count("pickaxe_class_5"))
    }

    @Test
    fun `Base tables page through more kinds than a menu holds`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val origin = StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, "blue"))
        val table = (0 until StealingCreation.PLOT_SIZE * StealingCreation.PLOT_SIZE)
            .flatMap { GameObjects.at(origin.add(it % StealingCreation.PLOT_SIZE, it / StealingCreation.PLOT_SIZE)) }
            .first { it.id == "stealing_creation_potion_table" }
        val potions = listOf("prayer", "energy", "super_attack", "super_strength", "ranging", "defence")
        for (potion in potions) {
            BaseTables.store(blue, "${potion}_potion_stealing_creation_1", 1)
        }

        blue.objectOption(table, "Take-potion")
        tickIf(20) { blue.dialogue == null }
        // More...
        blue.dialogueOption(5)
        tick()
        blue.dialogueOption(1)
        tick()
        blue.dialogueOption(1)
        tick()

        assertEquals(1, blue.inventory.items.count { it.isNotEmpty() })
    }

    @Test
    fun `A team's score is what its base holds and its players carry`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        // Gathering and fighting count for the player, not the team
        red["stealing_creation_gathered"] = 50_000
        BaseTables.store(blue, "sacred_clay_class_1", 2)
        blue.inventory.add("sacred_clay_class_2")
        val one = BaseTables.value("sacred_clay_class_1")
        val two = BaseTables.value("sacred_clay_class_2")

        assertEquals((one * 2 + two) * 2, StealingCreation.teamScore(npc, "blue"))
        assertEquals(0, StealingCreation.teamScore(npc, "red"))

        StealingCreation.endGame(npc)

        assertTrue(blue.containsMessage("is victorious"))
    }

    @Test
    fun `The dead return to their base or their barrier, whichever is nearer`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val base = StealingCreation.plotTile(npc, 0)
        val walled = (1 until StealingCreation.PLOTS).first { StealingCreation.plotType(npc, it) != "outside" && it % StealingCreation.GRID >= 3 }
        StealingCreation.setPlotOwner(npc, walled, "blue")
        val wall = StealingCreation.plotTile(npc, walled)

        assertEquals(walled, StealingCreation.plot(npc, StealingCreation.respawnTile(npc, "blue", wall.add(9, 4))))
        assertEquals(0, StealingCreation.plot(npc, StealingCreation.respawnTile(npc, "blue", base.add(9, 4))))
        // Inside the barrier and never on the source in its middle
        assertEquals(12, StealingCreation.entrances.size)
        assertTrue(StealingCreation.entrances.all { (x, y) -> (x in 2..5 && y in 2..5) && (x !in 3..4 || y !in 3..4) })
    }

    @Test
    fun `No barrier is built with an enemy on any side of the pallet`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val walled = (1 until StealingCreation.PLOTS).first { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) in 1..3 }
        val origin = StealingCreation.plotTile(npc, walled)
        blue.tele(origin)
        blue.levels.set(Skill.Construction, 99)
        blue.inventory.add("barrier_class_5", 8)
        // A tile where a wall would go on each side, then one a step outside them
        for (tile in listOf(origin.add(1, 3), origin.add(6, 3), origin.add(3, 1), origin.add(3, 6), origin.add(7, 3))) {
            red.tele(tile)
            tick(2)
            blue.objectOption(GameObjects.at(origin.add(1, 2)).first { it.id.contains("barrier") }, "Build")
            tick(4)
            val built = StealingCreation.plotOwner(npc, walled) != "none"
            assertEquals(tile == origin.add(7, 3), built) { "Enemy at ${tile.minus(origin)}" }
        }
    }

    @Test
    fun `Walking off from a barrier being built ends the animation`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val walled = (1 until StealingCreation.PLOTS).first { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) in 1..3 }
        val origin = StealingCreation.plotTile(npc, walled)
        blue.tele(origin)
        blue.levels.set(Skill.Construction, 99)
        blue.inventory.add("barrier_class_5", 4)
        tick(2)
        blue.objectOption(GameObjects.at(origin.add(1, 2)).first { it.id == "stealing_creation_barrier_space" }, "Build")
        val build = AnimationDefinitions.get("stealing_creation_build_barrier").id
        var ticks = 0
        while (blue.visuals.animation.stand != build && ticks++ < 8) {
            tick()
        }
        assertEquals(build, blue.visuals.animation.stand)
        tick()

        // The client holds a player still until this animation ends, while the server walks on without them
        blue.walk(blue.tile.addY(-3))
        tick()

        assertFalse(blue.hasClock("stealing_creation_held"))
    }

    @Test
    fun `A barrier is attacked from the tile outside the piece clicked`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val walled = (1 until StealingCreation.PLOTS).first { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) in 1..3 }
        val origin = StealingCreation.plotTile(npc, walled)
        red.tele(origin.add(7, 1))
        blue.tele(origin)
        blue.levels.set(Skill.Construction, 99)
        blue.inventory.add("barrier_class_5", 4)
        tick(2)
        blue.objectOption(GameObjects.at(origin.add(1, 2)).first { it.id == "stealing_creation_barrier_space" }, "Build")
        tick(10)
        val hp = npc.get<IntArray>("stealing_creation_barrier_hp")!!
        val full = hp[walled]

        // A step out from the wall, not on the wall's own tile or beside it along the wall
        red.objectOption(GameObjects.at(origin.add(6, 4)).first { it.id.contains("barrier") }, "Attack")
        tick(10)
        assertEquals(origin.add(7, 4), red.tile)
        var left = hp[walled]
        assertTrue(left < full)

        // Attacking again keeps the attacker where they stand
        red.objectOption(GameObjects.at(origin.add(6, 4)).first { it.id.contains("barrier") }, "Attack")
        repeat(8) {
            tick()
            assertEquals(origin.add(7, 4), red.tile)
        }
        assertTrue(hp[walled] < left)
        left = hp[walled]

        // Clicking again before the next swing is due doesn't walk the attacker into the wall
        repeat(3) {
            red.objectOption(GameObjects.at(origin.add(6, 4)).first { it.id.contains("barrier") }, "Attack")
            tick()
            assertEquals(origin.add(7, 4), red.tile)
        }
        tick(4)
        // Only the first of them was a swing
        assertTrue(hp[walled] < left)

        // Never diagonally at a corner, whose two faces are attacked from the side the attacker is on
        red.objectOption(GameObjects.at(origin.add(6, 6)).first { it.id.contains("barrier") }, "Attack")
        tick(8)
        assertEquals(origin.add(7, 6), red.tile)
        red.tele(origin.add(5, 7))
        red.objectOption(GameObjects.at(origin.add(6, 6)).first { it.id.contains("barrier") }, "Attack")
        tick(8)
        assertEquals(origin.add(6, 7), red.tile)
    }

    @Test
    fun `A barrier is kicked every four ticks until the attacker does something else`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val (index, origin) = barrier(npc, blue, "barrier_class_5")
        val hp = npc.get<IntArray>("stealing_creation_barrier_hp")!!
        val kick = AnimationDefinitions.get("unarmed_kick").id
        red.tele(origin.add(7, 4))
        tick(2)

        red.objectOption(GameObjects.at(origin.add(6, 4)).first { it.id.contains("barrier") }, "Attack")
        val swings = mutableListOf<Int>()
        repeat(21) { step ->
            red.clearAnim()
            tick()
            if (red.visuals.animation.force == kick) {
                swings.add(step)
            }
            // Hits on them land rather than waiting for the wall to fall
            assertFalse(red.delayed)
            // Nor does the team repairing it stop them
            if (step == 10) {
                hp[index] = 5 * StealingCreationBarriers.HP_PER_CLASS
            }
        }
        assertTrue(swings.size >= 5) { "Only swung on $swings" }
        assertTrue(swings.zipWithNext().all { (last, next) -> next - last == 4 }) { "Swung on $swings" }
        assertEquals(origin.add(7, 4), red.tile)

        // Walking away stops them
        red.walk(origin.add(7, 1))
        tick(5)
        assertEquals(origin.add(7, 1), red.tile)
        red.clearAnim()
        repeat(6) {
            tick()
            assertNotEquals(kick, red.visuals.animation.force)
        }

        // As does the wall falling
        red.objectOption(GameObjects.at(origin.add(6, 4)).first { it.id.contains("barrier") }, "Attack")
        tick(6)
        hp[index] = 1
        tick(5)
        assertEquals("none", StealingCreation.plotOwner(npc, index))
        red.clearAnim()
        repeat(6) {
            tick()
            assertNotEquals(kick, red.visuals.animation.force)
        }
    }

    @Test
    fun `A barrier that changes hands before an attacker reaches it isn't hit`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val walled = (1 until StealingCreation.PLOTS).first { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) in 1..3 }
        val origin = StealingCreation.plotTile(npc, walled)
        red.tele(origin.add(7, -6))
        blue.tele(origin)
        blue.levels.set(Skill.Construction, 99)
        blue.inventory.add("barrier_class_5", 4)
        tick(2)
        blue.objectOption(GameObjects.at(origin.add(1, 2)).first { it.id == "stealing_creation_barrier_space" }, "Build")
        tick(10)
        val hp = npc.get<IntArray>("stealing_creation_barrier_hp")!!

        red.objectOption(GameObjects.at(origin.add(6, 4)).first { it.id.contains("barrier") }, "Attack")
        tick(2)
        StealingCreation.setPlotOwner(npc, walled, "red")
        tick(15)

        // It only crumbles by itself, ten at a time
        assertEquals(0, hp[walled] % 10)
    }

    @Test
    fun `A frozen attacker out of reach of a barrier isn't held waiting to walk to it`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val walled = (1 until StealingCreation.PLOTS).first { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) in 1..3 }
        val origin = StealingCreation.plotTile(npc, walled)
        red.tele(origin.add(7, 1))
        blue.tele(origin)
        blue.levels.set(Skill.Construction, 99)
        blue.inventory.add("barrier_class_5", 4)
        tick(2)
        blue.objectOption(GameObjects.at(origin.add(1, 2)).first { it.id == "stealing_creation_barrier_space" }, "Build")
        tick(10)

        red.freeze(30)
        tick()
        red.objectOption(GameObjects.at(origin.add(6, 4)).first { it.id.contains("barrier") }, "Attack")
        tick(3)
        // Hits on someone delayed wait for them, and would all land together
        assertFalse(red.delayed)
        assertEquals(origin.add(7, 1), red.tile)
        assertTrue(red.containsMessage("A magical force stops you from moving."))

        // Nor when the freeze lands part way there
        red.stop("frozen")
        red.stop("movement_delay")
        red.tele(origin.add(7, -6))
        tick()
        red.objectOption(GameObjects.at(origin.add(6, 4)).first { it.id.contains("barrier") }, "Attack")
        tick(2)
        red.freeze(30)
        tick(3)
        assertFalse(red.delayed)
        assertNotEquals(origin.add(7, 4), red.tile)
    }

    @Test
    fun `Someone saved inside a waiting pen logs in outside it`() {
        val player = createPlayer(Areas["stealing_creation_blue_lobby"].random())
        Spawn.player(player)
        assertTrue(player.tile in Areas["stealing_creation_exit"])
    }

    @Test
    fun `Death prayers strike in a game and everyone starts it level`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })
        val blue = join("blue")
        blue.levels.set(Skill.Attack, 1)
        blue.addVarbit(blue.getActivePrayerVarKey(), "thick_skin", refresh = false)
        val red = join("red")
        tick(TimeUnit.MINUTES.toTicks(1) + 2)
        val npc = StealingCreation.controller(blue)!!

        assertFalse(blue.praying("thick_skin"))
        assertEquals(blue.levels.getMax(Skill.Attack), blue.levels.get(Skill.Attack))
        // The arena is multi-combat, which leaving the pen must not take away
        assertTrue(blue.inMultiCombat)

        val tile = StealingCreation.plotTile(npc, 9)
        blue.tele(tile)
        red.tele(tile.addX(1))
        blue[PrayerConfigs.PRAYERS] = "normal"
        blue.addVarbit(blue.getActivePrayerVarKey(), "retribution", refresh = false)
        tick(1)
        val before = red.levels.get(Skill.Constitution)
        // Not fighting back, so there's no target: whoever stands next to them is hit
        blue.damage(blue.levels.get(Skill.Constitution), source = red)
        tick(4)

        assertTrue(red.levels.get(Skill.Constitution) < before)
    }

    @Test
    fun `A fighter steps off the tile of an enemy stood under them to attack`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val tile = StealingCreation.plotTile(npc, 9)
        blue.tele(tile)
        red.tele(tile)
        blue.levels.set(Skill.Attack, 99)
        blue.levels.set(Skill.Strength, 99)
        tick(1)

        blue.playerOption(red, "Attack")
        tick(12)

        assertEquals(tile, red.tile)
        assertEquals(1, blue.tile.distanceTo(tile))
        assertTrue(red.hasClock("under_attack"))
    }

    @Test
    fun `The mystic assigns the smaller team and not onto the fence`() {
        join("blue")
        join("red").levels.set(Skill.Mining, 99)
        join("blue")
        val player = createPlayer(Tile(3133, 3627))

        StealingCreationLobby.assign(player)

        assertTrue(player in StealingCreationLobby.waiting("red"))
        assertTrue(player.tile.x < 3131)
    }

    @Test
    fun `Each of the camp's mystics puts a player on a team when asked`() {
        for ((index, id) in listOf("mystic", "mystic_2", "mystic_3").withIndex()) {
            val mystic = createNPC(id, Tile(3126, 3635 + index))
            val player = createPlayer(mystic.tile.addX(1))

            player.npcOption(mystic, "Talk-to")
            tick()
            // The greeting, then "Just put me on a team" and the two lines that follow it
            player.dialogueContinue()
            player.dialogueOption("line1")
            player.dialogueContinue(2)
            tick()

            assertTrue(player in StealingCreationLobby.waiting("blue") || player in StealingCreationLobby.waiting("red")) { "$id left the player out" }
        }
    }

    @Test
    fun `Someone waiting during a game is invited onto the smaller team whichever pen they're in`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        join(npc, "red")
        npc["stealing_creation_ticks"] = 100
        val player = arrive("red")

        player.dialogueOption(1)

        // What's left of the game, not all of it
        assertEquals(TimeUnit.MINUTES.toTicks(20) - npc["stealing_creation_ticks", 0], player["stealing_creation_ticks_left", 0])
        tick()
        assertEquals(npc, StealingCreation.controller(player))
        assertEquals("blue", StealingCreation.team(player))
        assertTrue(player in StealingCreation.players(npc, "blue"))
        assertEquals(StealingCreation.baseIndex(npc, "blue"), StealingCreation.plot(npc, player.tile))
        assertEquals("cape_stealing_creation_blue", player.equipped(EquipSlot.Cape).id)
        assertTrue(player.interfaces.contains("stealing_creation_overlay"))
        assertFalse(player.interfaces.contains("stealing_creation"))
        assertTrue(StealingCreationLobby.waiting("red").isEmpty())

        // They're paid for what they score like everyone else
        player["stealing_creation_gathered"] = 1000
        StealingCreation.endGame(npc)
        assertEquals(StealingCreation.rewardPoints(1100), player["stealing_creation_reward_points", 0])
    }

    @Test
    fun `Teams of the same size get late players on the weaker one, then stay level`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        blue.levels.set(Skill.Mining, 99)
        val first = arrive("blue")
        val second = arrive("red")

        first.dialogueOption(1)
        second.dialogueOption(1)
        tick()

        assertEquals("red", StealingCreation.team(first))
        assertEquals("blue", StealingCreation.team(second))
        assertEquals(2, StealingCreation.players(npc, "blue").size)
    }

    @Test
    fun `Turning an invitation down keeps the player waiting without asking again`() {
        start()
        val player = arrive("blue")

        player.dialogueOption(2)
        tick(10)

        assertNull(StealingCreation.controller(player))
        assertNull(player.dialogue)
        assertEquals(listOf(player), StealingCreationLobby.waiting("blue"))
    }

    @Test
    fun `Nobody is invited to a game that's nearly over`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val early = arrive("blue")
        npc["stealing_creation_ticks"] = TimeUnit.MINUTES.toTicks(15)

        val late = arrive("red")
        assertNull(late.dialogue)

        // Too late by the time they answer
        early.dialogueOption(1)
        tick()
        assertNull(StealingCreation.controller(early))
        assertTrue(early in StealingCreationLobby.waiting("blue"))
    }

    @Test
    fun `A finished game can't be joined`() {
        val (blue, _) = start()
        val player = arrive("blue")
        StealingCreation.endGame(StealingCreation.controller(blue)!!)

        player.dialogueOption(1)
        tick()

        assertNull(StealingCreation.controller(player))
        assertTrue(player.tile in Areas["stealing_creation_blue_lobby"])
        assertNull(arrive("red").dialogue)
    }

    @Test
    fun `The camp's mystic invites players as well`() {
        val (blue, _) = start()
        val player = createPlayer(Tile(3133, 3627))

        StealingCreationLobby.assign(player)
        tick()
        player.dialogueOption(1)
        tick()

        assertEquals(StealingCreation.controller(blue), StealingCreation.controller(player))
    }

    /**
     * Climbs into a pen while a game is being played
     */
    private fun arrive(team: String): Player {
        val player = createPlayer(Tile(3133, if (team == "blue") 3627 else 3620), name = "late_$team")
        player.objectOption(GameObjects.find(if (team == "blue") blueStile else redStile, if (team == "blue") "stealing_creation_stile" else "stealing_creation_stile_2"), "Climb-over")
        tick(6)
        return player
    }

    @Test
    fun `Offering an amount on the give screen asks once`() {
        val (blue, _) = start()
        val teammate = createPlayer(blue.tile.addY(1))
        teammate["stealing_creation_controller"] = StealingCreation.controller(blue)!!
        teammate["stealing_creation_team"] = "blue"
        blue.inventory.add("sacred_clay_class_1", 3)

        blue.playerOption(teammate, "Give-to")
        tick()
        blue.interfaceOption("trade_side", "offer", "Offer-X", item = Item("sacred_clay_class_1"), slot = blue.inventory.indexOf("sacred_clay_class_1"))
        blue.intEntry(2)

        assertEquals(1, blue.inventory.count("sacred_clay_class_1"))
        assertNull(blue.suspension)
    }

    @Test
    fun `Clay familiars can't hit a protected player`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        red.tele(StealingCreation.origin(npc).add(30, 30))
        val familiar = createNPC("clay_familiar_class_1_familiar", red.tile.addX(1))

        red.start("stealing_creation_kiln_protection", 20)

        assertFalse(Target.attackable(familiar, red))
    }

    @Test
    fun `Protect Item keeps one of the most valuable item`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val middle = StealingCreation.origin(npc).add(30, 30)
        blue.tele(middle)
        red.tele(middle.addX(1))
        red.inventory.add("arrows_class_5", 600)
        red.addVarbit(red.getActivePrayerVarKey(), "protect_item")
        tick()
        val deathTile = red.tile

        red.damage(10_000, source = blue)
        tick(10)

        assertEquals(1, red.inventory.count("arrows_class_5"))
        assertEquals(599, FloorItems.at(deathTile).filter { it.id == "arrows_class_5" }.sumOf { it.amount })
    }

    @Test
    fun `A pocket is picked as the thief reaches for it unless the kiln protects the target`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val tile = StealingCreation.plotTile(npc, 27).add(4, 4)
        blue.tele(tile)
        red.tele(tile.addY(1))
        red.inventory.add("sacred_clay_class_2", 4)
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })

        red.start("stealing_creation_kiln_protection", 20)
        blue.playerOption(red, "Pickpocket")
        tick(4)
        assertEquals(4, red.inventory.count("sacred_clay_class_2"))
        assertFalse(red.containsMessage("You have been pickpocketed by"))

        red.stop("stealing_creation_kiln_protection")
        blue.playerOption(red, "Pickpocket")
        tickIf(4) { !blue.containsMessage("You attempt to pick") }
        assertEquals(3, red.inventory.count("sacred_clay_class_2"))
    }

    @Test
    fun `Only those with the level can gather or process higher classes`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val index = (0 until StealingCreation.PLOTS).first { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) == 5 }
        val type = StealingCreation.plotType(npc, index).substringBeforeLast('_')
        val skill = mapOf("rock" to Skill.Mining, "tree" to Skill.Woodcutting, "pool" to Skill.Fishing, "swarm" to Skill.Hunter).getValue(type)
        blue.levels.set(skill, 79)
        val spot = StealingCreation.plotTile(npc, index).add(3, 3)
        blue.tele(spot.add(-1, 0))
        blue.objectOption(GameObjects.at(spot).first { it.id.startsWith("stealing_creation_$type") }, "Collect")
        tick(4)
        assertTrue(blue.containsMessage("You need at least level 80 ${skill.name} to collect that clay."))

        blue.levels.set(Skill.Smithing, 1)
        blue.inventory.add("sacred_clay_class_5")
        blue.open("stealing_creation_kiln")
        blue["stealing_creation_kiln_class"] = 5
        blue.interfaceOption("stealing_creation_kiln", "hatchet", "Make 1", optionIndex = 0)
        tick()
        assertTrue(blue.containsMessage("You do not have the required level to work with that quality of clay."))
    }

    @Test
    fun `A class one barrier crumbles a stage at a time over a minute`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val (index, origin) = barrier(npc, blue, "barrier_class_1")
        val hp = npc.get<IntArray>("stealing_creation_barrier_hp")!!
        fun stage() = GameObjects.at(origin.add(1, 2)).first { it.id.startsWith("stealing_creation_barrier") }.id.substringAfterLast('_')
        assertEquals("0", stage())
        blue.inventory.add("barrier_class_1")

        // Health when each stage was first seen in a recorded game
        for ((stage, health) in listOf("1" to 180, "2" to 120, "3" to 60)) {
            tickIf(100) { stage() != stage }
            assertEquals(health, hp[index])
            assertEquals(stage, stage())
        }
        tickIf(100) { hp[index] > 0 }
        assertEquals("none", StealingCreation.plotOwner(npc, index))
        assertEquals("space", stage())
    }

    @Test
    fun `A barrier is only repaired once it looks damaged`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val (index, origin) = barrier(npc, blue, "barrier_class_1")
        val hp = npc.get<IntArray>("stealing_creation_barrier_hp")!!
        blue.inventory.add("barrier_class_1")

        blue.objectOption(GameObjects.at(origin.add(1, 2)).first { it.id.contains("barrier") }, "Repair")
        tick(3)
        assertTrue(blue.containsMessage("That barrier does not need repairing."))
        assertEquals(1, blue.inventory.count("barrier_class_1"))

        tickIf(100) { hp[index] > 100 }
        blue.objectOption(GameObjects.at(origin.add(1, 2)).first { it.id.contains("barrier") }, "Repair")
        tickIf(6) { blue.inventory.contains("barrier_class_1") }
        assertTrue(hp[index] >= 240)
    }

    @Test
    fun `The mystic in a team's base answers questions and lets them quit`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        BaseTables.store(blue, "sacred_clay_class_1", 5)

        blue.npcOption(npc, "Talk-to")
        tickIf(20) { blue.dialogue == null }
        blue.skipDialogues()
        // I have some questions...
        blue.dialogueOption(2)
        blue.skipDialogues()
        // What skill level do I need?
        blue.dialogueOption(4)
        blue.skipDialogues()
        assertEquals(npc, StealingCreation.controller(blue))
        blue.dialogueOption(2)
        blue.skipDialogues()

        blue.npcOption(npc, "Talk-to")
        tickIf(20) { blue.dialogue == null }
        blue.skipDialogues()
        // I want to quit! No, I want to stay.
        blue.dialogueOption(3)
        blue.skipDialogues()
        blue.dialogueOption(2)
        tick()
        assertEquals(npc, StealingCreation.controller(blue))

        blue.npcOption(npc, "Talk-to")
        tickIf(20) { blue.dialogue == null }
        blue.skipDialogues()
        blue.dialogueOption(3)
        blue.skipDialogues()
        blue.dialogueOption(1)
        tick()
        assertNull(StealingCreation.controller(blue))
    }

    @Test
    fun `Alchemy has no effect on what's made in a game`() {
        val (blue, _) = start()
        blue.levels.set(Skill.Magic, 99)
        blue.inventory.add("coif_class_5")
        blue.inventory.add("catalytic_rune", 100)
        blue.inventory.add("elemental_rune", 100)

        blue.interfaceOnItem("modern_spellbook", "high_level_alchemy", Item("coif_class_5"), blue.inventory.indexOf("coif_class_5"))
        tick(2)

        assertTrue(blue.containsMessage("The atmosphere of this place seems to prevent you from casting the spell."))
        assertEquals(1, blue.inventory.count("coif_class_5"))
    }

    @Test
    fun `The whole of the north pen counts as waiting`() {
        val player = join("blue")

        player.tele(Tile(3128, 3624))
        tick(2)

        assertEquals(listOf(player), StealingCreationLobby.waiting("blue"))
        assertTrue(player.interfaces.contains("stealing_creation"))
    }

    @Test
    fun `Stiles are climbed from in front of them to beside them`() {
        val player = join("blue")
        assertEquals(blueStile.addX(-1), player.tile)

        tickIf(5) { player.delayed }
        player.walk(Tile(3128, 3627))
        tick(5)

        assertEquals(Tile(3128, 3627), player.tile)
    }

    @Test
    fun `Doors are stepped through straight`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val origin = StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, "blue"))
        val door = (0 until StealingCreation.PLOT_SIZE * StealingCreation.PLOT_SIZE)
            .flatMap { GameObjects.at(origin.add(it % StealingCreation.PLOT_SIZE, it / StealingCreation.PLOT_SIZE)) }
            .first { it.def(blue).stringId.startsWith("stealing_creation_own_base_door") }
        val outward = listOf(Direction.WEST, Direction.NORTH, Direction.EAST, Direction.SOUTH)[door.rotation]
        // Inside the base and off to one side of the door
        blue.tele(door.tile.add(outward.inverse()).add(outward.rotate(2)))
        tick()

        blue.objectOption(door, "Pass-through")
        tick(8)

        assertEquals(door.tile.add(outward), blue.tile)
    }

    @Test
    fun `Nobody can fight or be robbed while hidden in fog`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val middle = StealingCreation.origin(npc).add(30, 30)
        blue.tele(middle)
        red.tele(middle.addX(1))
        red.inventory.add("sacred_clay_class_2", 4)
        tick()
        assumeTrue(Target.attackable(blue, red))

        red["stealing_creation_fog"] = true
        assertFalse(Target.attackable(blue, red))
        assertFalse(Target.attackable(red, blue))
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        blue.playerOption(red, "Pickpocket")
        tick(4)

        assertEquals(4, red.inventory.count("sacred_clay_class_2"))
    }

    @Test
    fun `The mystic shows how many sources of each kind have clay left`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val sources = (0 until StealingCreation.PLOTS).count { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) > 0 }

        StealingCreation.showClay(blue)

        val shown = blue["stealing_creation_fragments_left", 0] + listOf("pool", "rock", "tree", "swarm").sumOf { kind -> (2..5).sumOf { blue["stealing_creation_${kind}_class_${it}_left", 0] } }
        assertEquals(sources, shown)
        assertTrue(blue.interfaces.contains("stealing_creation_clay_status"))
    }

    @Test
    fun `Clay being collected as the game ends isn't kept`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val index = (0 until StealingCreation.PLOTS).first { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) == 5 }
        val type = StealingCreation.plotType(npc, index).substringBeforeLast('_')
        blue.levels.set(mapOf("rock" to Skill.Mining, "tree" to Skill.Woodcutting, "pool" to Skill.Fishing, "swarm" to Skill.Hunter).getValue(type), 99)
        val spot = StealingCreation.plotTile(npc, index).add(3, 3)
        blue.tele(spot.add(-1, 0))
        blue.objectOption(GameObjects.at(spot).first { it.id.startsWith("stealing_creation_$type") }, "Collect")
        tick(2)

        StealingCreation.endGame(npc)
        tick(10)

        assertTrue(blue.inventory.isEmpty())
    }

    @Test
    fun `Deposited items lie on their table to be picked up`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val origin = StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, "blue"))
        val table = (0 until StealingCreation.PLOT_SIZE * StealingCreation.PLOT_SIZE)
            .flatMap { GameObjects.at(origin.add(it % StealingCreation.PLOT_SIZE, it / StealingCreation.PLOT_SIZE)) }
            .first { it.id == "stealing_creation_tool_table" }
        BaseTables.store(blue, "pickaxe_class_3", 2)
        // Each lies there by itself
        assertEquals(2, FloorItems.at(table.tile).count { it.id == "pickaxe_class_3" })
        val item = FloorItems.at(table.tile).first { it.id == "pickaxe_class_3" }

        blue.floorItemOption(item, "Take")
        tickIf(20) { !blue.inventory.contains("pickaxe_class_3") }

        assertEquals(1, npc.get<MutableMap<String, Int>>("stealing_creation_blue_stock")!!["pickaxe_class_3"])
        assertTrue(blue["stealing_creation_withdrawn", 0] > 0)
        assertEquals(1, FloorItems.at(table.tile).count { it.id == "pickaxe_class_3" })
    }

    @Test
    fun `The other team's tables can't be telegrabbed from`() = runTest {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        BaseTables.store(blue, "pickaxe_class_3", 1)
        val origin = StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, "blue"))
        val item = (0 until StealingCreation.PLOT_SIZE * StealingCreation.PLOT_SIZE)
            .flatMap { FloorItems.at(origin.add(it % StealingCreation.PLOT_SIZE, it / StealingCreation.PLOT_SIZE)) }
            .single { it.id == "pickaxe_class_3" }

        assertNull(Items.takeable(red, item, telegrab = true))
        assertTrue(red.containsMessage("You can't take items from the other team's table."))
        assertNull(Items.takeable(red, item))
        assertEquals("pickaxe_class_3", Items.takeable(blue, item))

        red.levels.set(Skill.Magic, 99)
        red.inventory.add("law_rune")
        red.inventory.add("air_rune")
        red.tele(blue.tile)
        tick()
        red.interfaceOnFloorItem("modern_spellbook", "telekinetic_grab", item)
        tick(8)

        assertFalse(red.inventory.contains("pickaxe_class_3"))
        assertEquals(1, red.inventory.count("law_rune"))
        assertEquals(1, npc.get<MutableMap<String, Int>>("stealing_creation_blue_stock")!!["pickaxe_class_3"])
        assertTrue(item in FloorItems.at(item.tile))
    }

    @Test
    fun `Runes and scrolls picked up from their table come out of the stock`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        for (id in listOf("elemental_rune", "catalytic_rune", "clay_deposit_scroll")) {
            BaseTables.store(blue, id, 100)
            val score = StealingCreation.score(blue)
            val teamScore = StealingCreation.teamScore(npc, "blue")
            val table = (0 until StealingCreation.PLOT_SIZE * StealingCreation.PLOT_SIZE)
                .flatMap { FloorItems.at(StealingCreation.plotTile(npc, 0).add(it % StealingCreation.PLOT_SIZE, it / StealingCreation.PLOT_SIZE)) }
                .single { it.id == id }

            blue.floorItemOption(table, "Take")
            tickIf(20) { !blue.inventory.contains(id) }

            assertEquals(100, blue.inventory.count(id))
            assertEquals(0, npc.get<MutableMap<String, Int>>("stealing_creation_blue_stock")!!.getOrDefault(id, 0))

            // Handing them back in is worth no more than the first time
            blue.inventory.remove(id, 100)
            BaseTables.store(blue, id, 100)
            assertEquals(score, StealingCreation.score(blue))
            assertEquals(teamScore, StealingCreation.teamScore(npc, "blue"))
        }
    }

    @Test
    fun `Base tables ask how many to take`() {
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val origin = StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, "blue"))
        val table = (0 until StealingCreation.PLOT_SIZE * StealingCreation.PLOT_SIZE)
            .flatMap { GameObjects.at(origin.add(it % StealingCreation.PLOT_SIZE, it / StealingCreation.PLOT_SIZE)) }
            .first { it.id == "stealing_creation_tool_table" }
        BaseTables.store(blue, "pickaxe_class_3", 3)

        blue.objectOption(table, "Take-tool")
        tickIf(20) { blue.dialogue == null }
        blue.dialogueOption(1)
        tick()
        blue.dialogueOption(3)
        tick()
        // 1, 5, 10, X, All
        blue.dialogueOption(4)
        tickIf(20) { blue.suspension !is Suspension.IntEntry }
        blue.intEntry(2)
        tick()

        assertEquals(2, blue.inventory.count("pickaxe_class_3"))
        assertEquals(1, npc.get<MutableMap<String, Int>>("stealing_creation_blue_stock")!!["pickaxe_class_3"])

        // As many as fit are taken when there isn't room for the lot
        BaseTables.store(blue, "pickaxe_class_3", 2)
        blue.inventory.clear()
        blue.inventory.add("sacred_clay_class_1", 26)
        blue.objectOption(table, "Take-tool")
        tickIf(20) { blue.dialogue == null }
        blue.dialogueOption(1)
        tick()
        blue.dialogueOption(3)
        tick()
        blue.dialogueOption(5)
        tick()
        assertEquals(2, blue.inventory.count("pickaxe_class_3"))
        assertTrue(blue.containsMessage("You don't have enough inventory space to take that many."))
    }

    @Test
    fun `The arena plays and unlocks the Stealing Creation track`() {
        val (blue, _) = start()

        assertTrue(blue.containsVarbit("unlocked_music_19", "stealing_creation"))
    }

    @Test
    fun `Nothing is summoned or cast while hidden in fog`() {
        val (blue, _) = start()
        blue.levels.set(Skill.Summoning, 99)
        blue.experience.set(Skill.Summoning, 14_000_000.0)
        blue.levels.set(Skill.Magic, 99)
        blue.inventory.add("sacred_clay_pouch_class_1")
        blue.inventory.add("elemental_rune", 100)
        blue.inventory.add("catalytic_rune", 100)
        assumeTrue(blue.hasSpellItems("wind_strike", message = false))

        blue["stealing_creation_fog"] = true
        blue["no_summoning_message"] = "hidden"
        blue.itemOption("Summon", "sacred_clay_pouch_class_1")
        tick(3)

        assertNull(blue.follower)
        assertFalse(blue.hasSpellItems("wind_strike", message = false))
    }

    @Test
    fun `Picking a pocket is easier the lower the target's Thieving`() {
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val tile = StealingCreation.plotTile(npc, 27).add(4, 4)
        blue.tele(tile)
        red.tele(tile.addY(1))
        blue.levels.set(Skill.Thieving, 50)
        red.inventory.add("sacred_clay_class_2", 4)
        // A roll that only the best chance beats, and the first item whenever one is picked
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = if (until > 100) 200 else 0
        })

        red.levels.set(Skill.Thieving, 50)
        blue.playerOption(red, "Pickpocket")
        tick(4)
        assertEquals(4, red.inventory.count("sacred_clay_class_2"))

        red.levels.set(Skill.Thieving, 30)
        blue.playerOption(red, "Pickpocket")
        tick(4)
        assertEquals(3, red.inventory.count("sacred_clay_class_2"))
    }

    /**
     * Has [builder] wall off a source with barriers of [id], returning its plot and south-west corner
     */
    private fun barrier(npc: NPC, builder: Player, id: String): Pair<Int, Tile> {
        val index = (1 until StealingCreation.PLOTS).first { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) in 1..3 }
        val origin = StealingCreation.plotTile(npc, index)
        builder.tele(origin)
        builder.levels.set(Skill.Construction, 99)
        builder.inventory.add(id, 4)
        tick(2)
        builder.objectOption(GameObjects.at(origin.add(1, 2)).first { it.id == "stealing_creation_barrier_space" }, "Build")
        tickIf(20) { StealingCreation.plotOwner(npc, index) == "none" }
        return index to origin
    }

    /**
     * Someone else on [team], so it isn't left empty when a player quits
     */
    private fun join(npc: NPC, team: String): Player {
        val player = createPlayer(StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, team)).add(4, 4))
        player["stealing_creation_controller"] = npc
        player["stealing_creation_team"] = team
        StealingCreation.players(npc, team).add(player)
        return player
    }

    private fun start(): Pair<Player, Player> {
        val blue = join("blue")
        val red = join("red")
        tick(TimeUnit.MINUTES.toTicks(1) + 2)
        return blue to red
    }

    @Test
    fun `The altar has nothing for someone already restored`() {
        // Every obstacle placed is the fifth kind, an altar
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 4.coerceAtMost(until - 1)
        })
        val (blue, _) = start()
        val npc = StealingCreation.controller(blue)!!
        val index = (0 until StealingCreation.PLOTS).first { StealingCreation.plotType(npc, it) == "altar" }
        val origin = StealingCreation.plotTile(npc, index)
        val altar = (0 until StealingCreation.PLOT_SIZE).flatMap { x -> (0 until StealingCreation.PLOT_SIZE).flatMap { y -> GameObjects.at(origin.add(x, y)) } }
            .first { it.id == "stealing_creation_altar" }
        blue.tele(altar.tile.addY(-1))
        blue.runEnergy = 0

        blue.objectOption(altar, "Pray")
        tick(3)
        assertTrue(blue.runEnergy > 0)
        assertFalse(blue.containsMessage("You already have full Prayer points."))

        blue.objectOption(altar, "Pray")
        tick(3)
        assertTrue(blue.containsMessage("You already have full Prayer points."))
    }

    @Test
    fun `A hit doesn't replace the animation of a wall being climbed`() {
        // Every obstacle placed is the second kind, a wall
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 1.coerceAtMost(until - 1)
        })
        val (blue, red) = start()
        val npc = StealingCreation.controller(blue)!!
        val index = (0 until StealingCreation.PLOTS).first { StealingCreation.plotType(npc, it) == "wall" }
        val origin = StealingCreation.plotTile(npc, index)
        val walls = (0 until StealingCreation.PLOT_SIZE).flatMap { x -> (0 until StealingCreation.PLOT_SIZE).flatMap { y -> GameObjects.at(origin.add(x, y)) } }
            .filter { it.id.startsWith("stealing_creation_wall") }
        val northSouth = walls.map { it.tile.x }.distinct().size < walls.map { it.tile.y }.distinct().size
        val wall = walls[walls.size / 2]
        val side = if (northSouth) wall.tile.addX(-1) else wall.tile.addY(-1)
        blue.levels.set(Skill.Agility, 99)
        blue.tele(side)
        red.tele(if (northSouth) side.addX(-1) else side.addY(-1))
        tick(2)

        blue.objectOption(wall, "Climb")
        tick()
        assertTrue(blue.delayed)
        val climb = blue.visuals.animation.stand
        red.hit(blue, damage = 10)
        assertEquals(climb, blue.visuals.animation.stand)
        tick(3)
        red.hit(blue, damage = 10)
        val block = blue.visuals.animation.stand
        assertNotEquals(-1, block)

        // A flinch already showing is cleared first, as the client keeps it over the climb otherwise
        blue.start("under_attack", 16)
        blue.objectOption(wall, "Climb")
        tick()
        assertEquals(-1, blue.visuals.animation.stand)
        tick()
        assertEquals(climb, blue.visuals.animation.stand)
    }
}

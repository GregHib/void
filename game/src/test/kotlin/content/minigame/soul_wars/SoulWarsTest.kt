package content.minigame.soul_wars

import FakeRandom
import WorldTest
import containsMessage
import content.entity.combat.Target
import content.entity.combat.damageDealers
import content.entity.combat.hit.damage
import content.entity.combat.hit.directHit
import content.entity.effect.toxin.poison
import content.entity.effect.toxin.poisoned
import content.entity.player.effect.energy.runEnergy
import dialogueOption
import itemOnNpc
import itemOnObject
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.StepValidator
import world.gregs.voidps.cache.definition.data.InterfaceDefinition
import world.gregs.voidps.engine.client.instruction.InstructionHandlers
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.map.collision.canFit
import world.gregs.voidps.network.client.instruction.InteractInterfacePlayer
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

internal class SoulWarsTest : WorldTest() {

    private lateinit var nomad: NPC
    private lateinit var creation: NPC
    private lateinit var destruction: NPC
    private val configuredMinimum = Settings["soulWars.minPlayers", 10]

    @BeforeEach
    fun setup() {
        Settings.load(mapOf("soulWars.minPlayers" to "1", "soulWars.lobbyMinutes" to "3", "soulWars.gameMinutes" to "20"))
        nomad = createNPC("nomad_soul_wars", Tile(1892, 3177))
        creation = createNPC("avatar_of_creation_soul_wars", Tile(1805, 3208))
        destruction = createNPC("avatar_of_destruction_soul_wars", Tile(1965, 3249))
    }

    @AfterEach
    fun restore() {
        Settings.load(mapOf("soulWars.minPlayers" to configuredMinimum.toString()))
    }

    @Test
    fun `Passing a barrier joins the waiting room in the team's cape`() {
        val player = join("blue")

        assertTrue(player.tile in Areas["soul_wars_blue_waiting_room"])
        assertEquals("blue_cape_2", player.equipped(EquipSlot.Cape).id)
        assertEquals(listOf(player), SoulWars.waiting("blue"))
    }

    @Test
    fun `Players are never put on top of a fence or gravestone`() {
        val player = createPlayer(SoulWars.LOBBY)
        setRandom(Random(1))

        for (area in listOf("blue_waiting_room", "red_waiting_room", "blue_lobby_graveyard", "red_lobby_graveyard", "blue_base_graveyard", "red_base_graveyard")) {
            repeat(200) {
                player.tele(Areas["soul_wars_$area"])
                assertTrue(standable(player), "$area ${player.tile}")
            }
        }
    }

    @Test
    fun `A ghost never comes back on top of a gravestone`() {
        val (_, red) = startGame(1)
        val player = red.first()
        player.tele(1943, 3239)
        tick()
        // The last tile of red's graveyard is a gravestone
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })

        player.directHit(player.levels.get(Skill.Constitution))
        tickIf { player.tile !in Areas["soul_wars_red_base_graveyard"] }

        assertTrue(standable(player), "${player.tile}")
    }

    @Test
    fun `The whole red waiting room can be walked around in`() {
        val player = join("red")

        player.walkTo(Tile(1905, 3157))
        tickIf { player.tile != Tile(1905, 3157) }

        assertEquals(listOf(player), SoulWars.waiting("red"))
    }

    @Test
    fun `Capes and food can't be taken in`() {
        val caped = join("blue") { it.equipment.set(EquipSlot.Cape.index, "cape_red") }
        val fed = join("red") { it.inventory.add("shark") }

        assertFalse(caped.tile in Areas["soul_wars_blue_waiting_room"])
        assertFalse(fed.tile in Areas["soul_wars_red_waiting_room"])
        assertTrue(SoulWars.waiting("blue").isEmpty())
        assertTrue(SoulWars.waiting("red").isEmpty())
    }

    @Test
    fun `Passing the barrier again leaves the waiting room`() {
        val player = join("red")

        player.objectOption(barrier("red"), "Pass")
        tick(3)

        assertFalse(player.tile in Areas["soul_wars_red_waiting_room"])
        assertTrue(player.equipped(EquipSlot.Cape).isEmpty())
        assertTrue(SoulWars.waiting("red").isEmpty())
    }

    @Test
    fun `A game starts after three minutes with equal teams from those who waited longest`() {
        val first = join("blue")
        tick(110)
        val second = join("blue")
        val red = join("red")

        tick(200)

        assertTrue(SoulWars.gameActive())
        assertEquals(listOf(first), SoulWars.playing("blue"))
        assertEquals(listOf(red), SoulWars.playing("red"))
        assertEquals(listOf(second), SoulWars.waiting("blue"))
        assertTrue(first.tile in Areas["soul_wars_blue_base_graveyard"])
        assertTrue(red.tile in Areas["soul_wars_red_base_graveyard"])
    }

    @Test
    fun `Only the other team can be attacked and not inside a graveyard`() {
        val (blue, red) = startGame(2)

        assertFalse(Target.attackable(blue[0], blue[1], message = false))
        assertFalse(Target.attackable(blue[0], red[0], message = false))
        blue[0].tele(1886, 3228)
        red[0].tele(1887, 3228)
        assertTrue(Target.attackable(blue[0], red[0], message = false))
    }

    @Test
    fun `Outnumbering the other team at the obelisk captures it`() {
        val (blue, red) = startGame(1)
        val obelisk = createObject("soul_obelisk", Tile(1886, 3231), ObjectShape.CENTRE_PIECE_STRAIGHT, 1)
        red[0].tele(1884, 3228)

        tick(60)

        assertEquals("red", SoulWars.owner("obelisk"))
        assertEquals("soul_obelisk_red", GameObjects.at(obelisk.tile).first().id)
        assertEquals(nomad["soul_wars_obelisk_control", 0], blue[0]["soul_wars_obelisk_control", 0])
    }

    @Test
    fun `Soul fragments offered at a held obelisk lower the enemy avatar's level`() {
        val (blue, _) = startGame(1)
        val obelisk = createObject("soul_obelisk_blue", Tile(1886, 3231), ObjectShape.CENTRE_PIECE_STRAIGHT, 1)
        val player = blue[0]
        player.tele(1885, 3230)
        player.inventory.add("soul_fragment", 30)

        player.itemOnObject(obelisk, 0)
        tick(3)

        assertEquals(70, destruction["soul_wars_level", 100])
        assertEquals(0, player.inventory.count("soul_fragment"))
    }

    @Test
    fun `The guide book turns the arrow to the obelisk off and on`() {
        val (blue, _) = startGame(1)
        val player = blue[0]
        player.inventory.add("soul_wars_guide")
        player.inventory.add("soul_fragment", 5)
        assertTrue(player["soul_wars_help_arrow", false])

        player.itemOption("Game-help", "soul_wars_guide")
        assertFalse(player["soul_wars_help_arrow", false])

        player.itemOption("Game-help", "soul_wars_guide")
        assertTrue(player["soul_wars_help_arrow", false])
        player.inventory.remove("soul_fragment", 5)
        assertFalse(player["soul_wars_help_arrow", false])
    }

    @Test
    fun `An avatar can only be fought with a high enough Slayer level`() {
        val (blue, red) = startGame(1)
        destruction["soul_wars_level"] = 50
        blue[0].tele(1963, 3246)
        red[0].tele(1963, 3247)

        assertFalse(Target.attackable(blue[0], destruction, message = false))
        blue[0].experience.set(Skill.Slayer, 14_000_000.0)
        assertTrue(Target.attackable(blue[0], destruction, message = false))
        assertFalse(Target.attackable(red[0], destruction, message = false))
    }

    @Test
    fun `Dying drops bones and fragments and brings the player back as a ghost`() {
        val (blue, _) = startGame(1)
        val player = blue[0]
        val tile = Tile(1886, 3228)
        player.tele(tile)
        player.inventory.add("soul_fragment", 5)
        player.inventory.add("bandages_soul_wars")

        player.damage(player.levels.get(Skill.Constitution))
        tick(8)

        assertTrue(player.tile in Areas["soul_wars_blue_base_graveyard"])
        assertTrue(player.contains("soul_wars_ghost"))
        assertTrue(player.inventory.isEmpty())
        val items = FloorItems.at(tile).map { it.id to it.amount }
        assertTrue(items.contains("bones_soul_wars" to 1))
        assertTrue(items.contains("soul_fragment" to 5))
        tick(26)
        assertFalse(player.contains("soul_wars_ghost"))
    }

    @Test
    fun `The team whose avatar died less wins three zeal and the losers one`() {
        val (blue, red) = startGame(1)
        keepActive(blue + red)
        nomad["soul_wars_red_avatar_deaths"] = 1

        tick(2000)

        assertFalse(SoulWars.gameActive())
        assertEquals(3, blue[0]["zeal", 0])
        assertEquals(1, red[0]["zeal", 0])
        assertTrue(blue[0].tile in Areas["soul_wars_blue_lobby_graveyard"])
        assertTrue(blue[0].equipped(EquipSlot.Cape).isEmpty())
    }

    @Test
    fun `A draw gives both teams two zeal`() {
        val (blue, red) = startGame(1)
        keepActive(blue + red)

        tick(2000)

        assertEquals(2, blue[0]["zeal", 0])
        assertEquals(2, red[0]["zeal", 0])
    }

    @Test
    fun `Doing nothing empties the activity bar and the player can't come back until the game ends`() {
        val (blue, red) = startGame(1)
        val player = blue[0]
        keepActive(red)

        tick(720)

        assertEquals(null, SoulWars.team(player))
        assertFalse(player.tile in Areas["soul_wars"])
        player.tele(1881, 3162)
        player.objectOption(barrier("blue"), "Pass")
        tick(3)
        assertTrue(SoulWars.waiting("blue").isEmpty())
        assertTrue(player.containsMessage("You left a game of Soul Wars early, and must wait 10 minutes"))
    }

    @Test
    fun `Bones buried in a team's base can raise its avatar's level`() {
        val (blue, _) = startGame(1)
        val player = blue[0]
        creation["soul_wars_level"] = 50
        player.inventory.add("bones_soul_wars", 20)
        setRandom(object : FakeRandom() {
            override fun nextBits(bitCount: Int) = 1
        })

        repeat(20) {
            player.itemOption("Bury", "bones_soul_wars")
            tick(2)
        }

        assertEquals(0, player.inventory.count("bones_soul_wars"))
        assertEquals(70, creation["soul_wars_level", 0])
    }

    @Test
    fun `A bandage heals a tenth of life points and half the run energy`() {
        val (blue, _) = startGame(1)
        val player = blue[0]
        player.experience.set(Skill.Constitution, 13_034_431.0)
        player.levels.set(Skill.Constitution, 500)
        player.runEnergy = 0
        player.inventory.add("bandages_soul_wars")

        player.itemOption("Heal", "bandages_soul_wars")
        tick(2)

        assertEquals(599, player.levels.get(Skill.Constitution))
        assertTrue(player.runEnergy in 5000..5200)
        assertEquals(0, player.inventory.count("bandages_soul_wars"))
    }

    @Test
    fun `A team can only have ten barricades up, and an explosive potion destroys one`() {
        val (blue, _) = startGame(1)
        val player = blue[0]
        repeat(11) { index ->
            player.tele(1884 + index, 3210)
            player.inventory.add("barricade_soul_wars")
            player.itemOption("Set-up", "barricade_soul_wars")
            tick(2)
        }
        val barricades = NPCs.filter { it.id == "soul_wars_barricade_blue" }
        assertEquals(10, barricades.size)
        assertEquals(1, player.inventory.count("barricade_soul_wars"))

        player.tele(1884, 3211)
        player.inventory.add("explosive_potion_soul_wars")
        player.itemOnNpc(barricades.first { it.tile == Tile(1884, 3210) }, player.inventory.indexOf("explosive_potion_soul_wars"))
        tick(3)

        assertEquals(9, NPCs.count { it.id == "soul_wars_barricade_blue" })
        assertEquals(0, player.inventory.count("explosive_potion_soul_wars"))
    }

    @Test
    fun `Supply tables hand out bandages and one barricade at a time`() {
        val (blue, _) = startGame(1)
        val player = blue[0]
        player.tele(1809, 3254)
        val bandages = createObject("soul_wars_bandage_table_blue", Tile(1810, 3254), ObjectShape.CENTRE_PIECE_STRAIGHT, 1)
        val barricades = createObject("soul_wars_barricade_table_blue", Tile(1807, 3257), ObjectShape.CENTRE_PIECE_STRAIGHT, 0)

        player.objectOption(bandages, "Take-from")
        tick(2)
        player.tele(1807, 3256)
        player.objectOption(barricades, "Take-from")
        tick(2)
        player.objectOption(barricades, "Take-from")
        tick(2)

        assertEquals(1, player.inventory.count("bandages_soul_wars"))
        assertEquals(1, player.inventory.count("barricade_soul_wars"))
    }

    @Test
    fun `Players waiting are added each minute while the teams stay equal`() {
        val (blue, red) = startGame(1)
        val lateBlue = join("blue")
        val spare = join("blue")
        val lateRed = join("red")

        tick(105)

        assertEquals(listOf(blue[0], lateBlue), SoulWars.playing("blue"))
        assertEquals(listOf(red[0], lateRed), SoulWars.playing("red"))
        assertEquals(listOf(spare), SoulWars.waiting("blue"))
    }

    @Test
    fun `A player who dies as the game ends comes back to life in the camp`() {
        val (blue, _) = startGame(1)
        val player = blue[0]
        player.tele(1886, 3228)
        nomad["soul_wars_minutes"] = 19
        nomad["soul_wars_rotations"] = 19

        player.damage(player.levels.get(Skill.Constitution))
        tick(3)
        assertTrue(player.dead)
        tick(12)

        assertFalse(SoulWars.gameActive())
        assertFalse(player.dead)
        assertFalse(player.tile in Areas["soul_wars"])
        assertTrue(player.equipped(EquipSlot.Cape).isEmpty())
        assertFalse(player.contains("soul_wars_team"))
    }

    @Test
    fun `The activity bar keeps running after a death`() {
        val (blue, _) = startGame(1)
        val player = blue[0]
        player.tele(1886, 3228)

        player.damage(player.levels.get(Skill.Constitution))
        tick(10)

        assertTrue(player.softTimers.contains("soul_wars_activity"))
    }

    @Test
    fun `Logging out of a game takes the player off their team and out of the arena`() {
        val (blue, _) = startGame(1)
        val player = blue[0]

        Despawn.player(player)

        assertTrue(SoulWars.playing("blue").isEmpty())
        assertEquals(SoulWars.LOBBY, player.tile)
        assertTrue(player.equipped(EquipSlot.Cape).isEmpty())
    }

    @Test
    fun `A base barrier lets players out but not back in`() {
        val (blue, _) = startGame(1)
        val player = blue[0]
        val barrier = createObject("soul_wars_base_barrier_blue", Tile(1815, 3225), ObjectShape.WALL_STRAIGHT, 2)
        player.tele(1816, 3225)

        player.objectOption(barrier, "Pass")
        tick(4)
        assertEquals(Tile(1815, 3225), player.tile)

        player.objectOption(barrier, "Pass")
        tick(4)
        assertEquals(Tile(1815, 3225), player.tile)
        assertTrue(player.containsMessage("You can only exit this sanctuary, not enter it."))
    }

    @Test
    fun `A bandage used on a hurt team-mate heals them`() {
        val (blue, _) = startGame(2)
        val (healer, hurt) = blue
        hurt.experience.set(Skill.Constitution, 13_034_431.0)
        hurt.levels.set(Skill.Constitution, 500)
        healer.inventory.add("bandages_soul_wars")

        val definition = InterfaceDefinitions.getComponent("inventory", "inventory")!!
        get<InstructionHandlers>().interactInterfacePlayer.validate(
            healer,
            InteractInterfacePlayer(
                playerIndex = hurt.index,
                interfaceId = InterfaceDefinition.id(definition.id),
                componentId = InterfaceDefinition.componentId(definition.id),
                itemId = Item("bandages_soul_wars").def.id,
                itemSlot = 0,
            ),
        )
        tick(6)

        assertEquals(599, hurt.levels.get(Skill.Constitution))
        assertEquals(0, healer.inventory.count("bandages_soul_wars"))
    }

    @Test
    fun `A game with nobody left in it ends`() {
        val (blue, red) = startGame(1)

        Despawn.player(blue[0])
        Despawn.player(red[0])
        tick(6)

        assertFalse(SoulWars.gameActive())
    }

    @Test
    fun `A player with the Slayer level can wound the enemy avatar, which fights back`() {
        val (blue, _) = startGame(1)
        val player = blue[0]
        keepActive(blue)
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Constitution, Skill.Slayer)) {
            player.experience.set(skill, 14_000_000.0)
        }
        player.levels.clear()
        player.equipment.set(EquipSlot.Weapon.index, "abyssal_whip")
        destruction["soul_wars_level"] = 90
        player.tele(1967, 3247)
        setRandom(Random(5))
        // So that the few swings a player gets in before the avatar kills them land
        destruction.levels.set(Skill.Defence, 1)

        player.npcOption(destruction, "Attack")
        tick(60)

        assertTrue(destruction.levels.get(Skill.Constitution) < 10_000)
        assertTrue(player.levels.get(Skill.Constitution) < 990 || player.dead || player.tile in Areas["soul_wars_blue_base_graveyard"])
    }

    @Test
    fun `Another npc spawning where Nomad or an avatar does isn't mistaken for them`() {
        createNPC("cow", Tile(1892, 3177))
        createNPC("cow", Tile(1805, 3208))
        createNPC("cow", Tile(1965, 3249))

        assertEquals(nomad, SoulWars.nomad())
        assertEquals(creation, SoulWars.avatar("blue"))
        assertEquals(destruction, SoulWars.avatar("red"))
    }

    @Test
    fun `Poison doesn't follow a player out of a game`() {
        val (blue, red) = startGame(1)
        red[0].poison(blue[0], 60)
        assertTrue(blue[0].poisoned)

        finishGame()

        assertFalse(blue[0].poisoned)
        assertFalse(blue[0].timers.contains("poison"))
    }

    @Test
    fun `A player who dies in a graveyard is only a ghost for fifteen seconds`() {
        val (blue, _) = startGame(1)
        val player = blue[0]
        assertTrue(player.tile in Areas["soul_wars_blue_base_graveyard"])

        // Nobody can be attacked in there, but poison still hurts
        player.directHit(player.levels.get(Skill.Constitution), "poison")
        tick(9)

        assertTrue(player.contains("soul_wars_ghost"))
        assertTrue(player.softTimers.contains("soul_wars_activity"))
        tick(26)
        assertFalse(player.contains("soul_wars_ghost"))
        assertTrue(player.softTimers.contains("soul_wars_activity"))
    }

    @Test
    fun `Barricades set up at the same moment can't share a tile or go over the limit`() {
        val (blue, _) = startGame(2)
        for (player in blue) {
            player.tele(1884, 3210)
            player.inventory.add("barricade_soul_wars")
        }
        for (player in blue) {
            player.itemOption("Set-up", "barricade_soul_wars")
        }
        tick(2)
        assertEquals(1, NPCs.at(Tile(1884, 3210)).count { it.id == "soul_wars_barricade_blue" })

        for (x in 1885..1892) {
            createNPC("soul_wars_barricade_blue", Tile(x, 3210))
        }
        for ((index, player) in blue.withIndex()) {
            player.tele(1884 + index, 3207)
            player.inventory.add("barricade_soul_wars")
        }
        for (player in blue) {
            player.itemOption("Set-up", "barricade_soul_wars")
        }
        tick(2)
        assertEquals(10, NPCs.count { it.id == "soul_wars_barricade_blue" })
    }

    @Test
    fun `A barricade set up as a game ends isn't there for the next one`() {
        startGame(1)
        finishGame()

        // Npcs appear a tick after they're added, by when the arena has already been cleared
        NPCs.add("soul_wars_barricade_blue", Tile(1884, 3210))
        tick(2)

        assertEquals(0, NPCs.count { it.id == "soul_wars_barricade_blue" })
    }

    @Test
    fun `The guide book can be taken into a game`() {
        val player = join("blue") { it.inventory.add("soul_wars_guide") }

        assertEquals(listOf(player), SoulWars.waiting("blue"))
    }

    @Test
    fun `Damage done to an avatar isn't remembered in the next game`() {
        val (blue, _) = startGame(1)
        destruction.damageDealers[blue[0]] = 9000

        finishGame()

        assertTrue(destruction.damageDealers.isEmpty())
    }

    private fun finishGame() {
        nomad["soul_wars_minutes"] = 19
        nomad["soul_wars_rotations"] = 19
        tick(6)
        assertFalse(SoulWars.gameActive())
    }

    private fun keepActive(players: List<Player>) {
        for (player in players) {
            player.start("soul_wars_activity_grace", 3000)
        }
    }

    private fun barrier(team: String) = if (team == "blue") {
        GameObjects.findOrNull(Tile(1879, 3162), "soul_wars_blue_barrier") ?: createObject("soul_wars_blue_barrier", Tile(1879, 3162), ObjectShape.WALL_STRAIGHT, 2)
    } else {
        GameObjects.findOrNull(Tile(1900, 3162), "soul_wars_red_barrier") ?: createObject("soul_wars_red_barrier", Tile(1900, 3162), ObjectShape.WALL_STRAIGHT, 0)
    }

    private fun standable(player: Player) = get<StepValidator>().canFit(player.tile, player.collision, player.size, player.blockMove)

    private fun join(team: String, setup: (Player) -> Unit = {}): Player {
        val player = createPlayer(if (team == "blue") Tile(1881, 3162) else Tile(1898, 3162), setup = setup)
        player.open(player.interfaces.gameFrame)
        player.objectOption(barrier(team), "Pass")
        tick(4)
        if (player.dialogue != null) {
            // Warned that a game is being played
            player.dialogueOption("continue")
            tick()
            player.dialogueOption("line1")
            tick()
        }
        tick(4)
        return player
    }

    /**
     * Starts a game with [size] players on each team, blue first
     */
    private fun startGame(size: Int): Pair<List<Player>, List<Player>> {
        val blue = List(size) { join("blue") }
        val red = List(size) { join("red") }
        tick(301)
        assertTrue(SoulWars.gameActive())
        return blue to red
    }
}

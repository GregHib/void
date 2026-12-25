package content.minigame.castle_wars

import FakeRandom
import WorldTest
import containsMessage
import content.area.wilderness.inMultiCombat
import content.entity.combat.Target
import content.entity.combat.hit.damage
import content.entity.combat.target
import content.entity.effect.transform
import content.skill.prayer.PrayerConfigs
import content.skill.summoning.commandFamiliarAttack
import content.skill.summoning.follower
import content.skill.summoning.summonFamiliar
import dialogueOption
import interfaceOption
import itemOnObject
import itemOption
import kotlinx.coroutines.runBlocking
import npcOption
import objectOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.flag.CollisionFlag
import playerOption
import walk
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.client.instruction.Walk
import world.gregs.voidps.network.login.protocol.encode.HintType
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.area.Polygon
import world.gregs.voidps.type.setRandom
import java.util.concurrent.TimeUnit

internal class CastleWarsTest : WorldTest() {

    private lateinit var lanthus: NPC
    private val lobby = Tile(2442, 3090)

    private val configuredLobbyMinutes = Settings["castleWars.lobbyMinutes", 5]

    @BeforeEach
    fun pinLobbyMinutes() {
        // The tests are written for the default length, whatever the server is configured to
        Settings.load(mapOf("castleWars.lobbyMinutes" to "5"))
    }

    @AfterEach
    fun restoreLobbyMinutes() {
        Settings.load(mapOf("castleWars.lobbyMinutes" to configuredLobbyMinutes.toString()))
    }

    @BeforeEach
    fun spawnLanthus() {
        lanthus = createNPC("lanthus", Tile(2442, 3089))
    }

    @Test
    fun `Entering a portal joins the waiting list`() {
        val player = join("saradomin")

        assertTrue(player.tile in Areas["castle_wars_saradomin_waiting_room"])
        assertTeam(player, "saradomin")
        assertEquals(listOf(player), list("saradomin_waiting"))
        assertEquals(emptyList<Player>(), list("saradomin_playing"))
    }

    @Test
    fun `Starting a game moves everyone into the playing lists and start rooms`() {
        val players = startGame()

        for ((team, members) in players) {
            assertEquals(emptyList<Player>(), list("${team}_waiting"))
            assertEquals(members, list("${team}_playing"))
            for (player in members) {
                assertTrue(player.tile in Areas["castle_wars_${team}_start_room_teleport"])
                assertTeam(player, team)
                assertEquals("Attack", player.options.get(1))
            }
        }
    }

    @Test
    fun `Team capes are the cloaks which the client knows the team of`() {
        for ((team, id) in listOf("saradomin" to 4041, "zamorak" to 4042)) {
            val player = join(team)

            assertEquals(id, player.equipped(EquipSlot.Cape).def.id, team)
        }
    }

    @Test
    fun `Team colours can't be removed while in the minigame`() {
        val waiting = join("saradomin")
        val playing = startGame().getValue("zamorak").first()

        for (player in listOf(waiting, playing)) {
            for (slot in listOf(EquipSlot.Cape, EquipSlot.Hat)) {
                val item = player.equipped(slot).id

                player.itemOption("Remove", item, id = "worn_equipment", component = "${slot.name.lowercase()}_slot", inventory = "worn_equipment", slot = slot.index)
                tick()

                assertEquals(item, player.equipped(slot).id)
                assertFalse(player.inventory.contains(item), item)
            }
        }
    }

    @Test
    fun `Bought team capes and hoods are kept when removed outside the minigame`() {
        for (team in listOf("saradomin", "zamorak")) {
            val player = createPlayer(lobby)
            for ((slot, item) in listOf(EquipSlot.Cape to "${team}_team_cape", EquipSlot.Hat to "${team}_team_hood")) {
                player.equipment.set(slot.index, item)

                player.itemOption("Remove", item, id = "worn_equipment", component = "${slot.name.lowercase()}_slot", inventory = "worn_equipment", slot = slot.index)
                tick()

                assertTrue(player.equipped(slot).isEmpty(), item)
                assertTrue(player.inventory.contains(item), item)
            }
        }
    }

    @Test
    fun `Exit portal returns the player to their team's side of the lobby`() {
        for ((team, tile) in listOf("saradomin" to Tile(2440, 3096), "zamorak" to Tile(2440, 3083))) {
            val player = join(team)
            val portal = createObject("castle_wars_${team}_exit", player.tile.addX(1))

            player.objectOption(portal, "Exit")
            tick(3)

            assertEquals(tile, player.tile)
            assertRemoved(player)
        }
    }

    @Test
    fun `Exit portals in the arena return the player to their team's waiting room`() {
        val players = startGame()
        for (team in listOf("saradomin", "zamorak")) {
            val player = players.getValue(team).first()
            val portal = createObject("castle_wars_${team}_quit", player.tile.addX(1))

            player.objectOption(portal, "Exit")
            tick(3)

            assertTrue(player.tile in Areas["castle_wars_${team}_waiting_room"])
            assertTeam(player, team)
            assertTrue(player in list("${team}_waiting"))
            assertFalse(player in list("${team}_playing"))
            assertEquals(-1, player.options.indexOf("Attack"))
        }
    }

    @Test
    fun `Leading a game unlocks capes`() {
        val players = startGame()
        val leader = players.getValue("saradomin").first()
        leader["castle_wars_kills"] = 3
        leader["castle_wars_flags_captured"] = 1
        leader["castle_wars_games_played"] = 499
        val other = players.getValue("zamorak").first()

        endGame()

        for (type in listOf("flag", "kills", "hobbyist")) {
            assertTrue(leader["castle_wars_${type}_cape_unlocked", false], type)
            assertFalse(other["castle_wars_${type}_cape_unlocked", false], type)
        }
        assertFalse(leader["castle_wars_enthusiast_cape_unlocked", false])
        assertTrue(leader.containsMessage("You can now buy the Castle Wars kills cape"))
    }

    @Test
    fun `Moving into the arena or basement without a team after a game ended returns to the lobby`() {
        val players = startGame().getValue("saradomin")
        endGame()

        for ((player, tile) in players.zip(listOf(Tile(2400, 3100), Tile(2400, 9507)))) {
            assertRemoved(player)
            // Such as finishing a climb that started before the game ended
            player.tele(tile)
            tick()

            assertTrue(player.tile in Areas["castle_wars_teleport"], "${player.tile}")
            assertRemoved(player)
        }
    }

    @Test
    fun `Viewing orb can't be used in a game`() {
        val player = join("saradomin")
        val orb = createObject("viewing_orb_castle_wars", player.tile.addX(1))

        player.objectOption(orb, "Use")
        tick(3)

        assertTrue(player.containsMessage("You can't use the orb while you're in a game."))
    }

    @Test
    fun `Viewing orb shows a choice of views to anyone outside a game`() {
        val player = createPlayer(lobby)
        val orb = createObject("viewing_orb_castle_wars", lobby.addX(1))

        player.objectOption(orb, "Use")
        tick(3)

        assertTrue(player.interfaces.contains("dialogue_multi5"))
        player.dialogueOption("line1")
        tick(2)
        assertTrue(player["castle_wars_orb", false])
        assertTrue(player.appearance.hidden)
        assertEquals(Tile(2416, 3089), player.tile)
        assertTrue(player.interfaces.contains("dialogue_multi5"))
        player.dialogueOption("line5")
        tick(2)
        assertFalse(player["castle_wars_orb", false])
        assertFalse(player.appearance.hidden)
        assertEquals(lobby, player.tile)
        assertFalse(player.interfaces.contains("dialogue_multi5"))
    }

    @Test
    fun `Viewing orb can look at the second page of locations`() {
        val player = createPlayer(lobby)
        val orb = createObject("viewing_orb_castle_wars", lobby.addX(1))

        player.objectOption(orb, "Use")
        tick(3)
        player.dialogueOption("line4")
        tick(2)
        player.dialogueOption("line3")
        tick(2)

        assertEquals(Tile(2423, 3123), player.tile)
        assertTrue(player.tile in Areas["castle_wars"])
    }

    @Test
    fun `Walking stops looking through the viewing orb`() {
        val player = createPlayer(lobby)
        val orb = createObject("viewing_orb_castle_wars", lobby.addX(1))

        player.objectOption(orb, "Use")
        tick(3)
        player.dialogueOption("line1")
        tick(2)
        runBlocking { player.instructions.send(Walk(player.tile.x + 2, player.tile.y, minimap = true)) }
        tick(2)

        assertFalse(player["castle_wars_orb", false])
        assertFalse(player.appearance.hidden)
        assertEquals(lobby, player.tile)
    }

    @Test
    fun `Teleporting out of the waiting room removes the player`() {
        val player = join("saradomin")

        player.tele(lobby)
        tick()

        assertEquals(lobby, player.tile)
        assertRemoved(player)
    }

    @Test
    fun `Teleporting out of the arena or basement removes the player`() {
        val players = startGame()
        val arena = players.getValue("saradomin").first()
        val basement = players.getValue("zamorak").first()
        basement.tele(Tile(2400, 9507))
        arena.inventory.add("bandages_castle_wars")
        tick()
        assertTeam(basement, "zamorak")

        arena.tele(lobby)
        basement.tele(lobby)
        tick()

        assertRemoved(arena)
        assertRemoved(basement)
        assertFalse(arena.inventory.contains("bandages_castle_wars"))
    }

    @Test
    fun `Moving between the arena and basement keeps the player in the game`() {
        val player = startGame().getValue("saradomin").first()

        player.tele(Tile(2430, 9483))
        tick()
        player.tele(Tile(2430, 3081))
        tick()

        assertTeam(player, "saradomin")
        assertTrue(player in list("saradomin_playing"))
        assertEquals("Attack", player.options.get(1))
    }

    @Test
    fun `Dying respawns in the start room without losing anything`() {
        val player = startGame().getValue("zamorak").first()
        player.tele(Tile(2400, 3100))
        player.inventory.add("coins", 100)
        tick()

        player.levels.drain(Skill.Constitution, 1000)
        tick(10)

        assertTrue(player.tile in Areas["castle_wars_zamorak_start_room_teleport"])
        assertEquals(100, player.inventory.count("coins"))
        assertTeam(player, "zamorak")
        assertTrue(player in list("zamorak_playing"))
    }

    @Test
    fun `Logging out during a game moves the player to the lobby`() {
        val player = startGame().getValue("saradomin").first()

        Despawn.player(player)

        assertEquals(Tile(2440, 3096), player.tile)
        assertRemoved(player)
    }

    @Test
    fun `Logging out of the waiting room moves the player to the lobby`() {
        val player = join("zamorak")

        Despawn.player(player)

        assertEquals(Tile(2440, 3083), player.tile)
        assertRemoved(player)
    }

    @Test
    fun `Starting a game opens the team overlay`() {
        for ((team, members) in startGame()) {
            for (player in members) {
                assertTrue(player.interfaces.contains("castle_wars_status_overlay_$team"))
                assertFalse(player.interfaces.contains("castle_wars_status_overlay"))
            }
        }
    }

    @Test
    fun `Ending a game returns players to the lobby and rewards the winners`() {
        val players = startGame()
        CastleWars.updateStatus("castle_wars_saradomin_score", 1)

        playFullGame()

        for ((team, members) in players) {
            for (player in members) {
                assertTrue(player.tile in Areas["castle_wars_teleport"])
                assertEquals(if (team == "saradomin") 2 else 0, player.inventory.count("castle_wars_ticket_gold"))
                assertTrue(player.interfaces.contains("castle_wars_game_end"))
                assertRemoved(player)
            }
        }
    }

    @Test
    fun `Ending a game clears ground items and hints`() {
        val players = startGame()
        val tile = Tile(2400, 3100)
        FloorItems.add(tile, "bronze_arrow", 5)
        val carrier = players.getValue("saradomin").first()
        takeEnemyFlag(carrier)

        endGame()
        tick()

        assertTrue(FloorItems.at(tile).isEmpty())
        for (player in players.values.flatten()) {
            assertEquals(0, player.viewport!!.hints[PLAYER_HINT])
        }
    }

    @Test
    fun `A drawn game rewards everyone one ticket`() {
        val players = startGame()

        playFullGame()

        for (player in players.values.flatten()) {
            assertEquals(1, player.inventory.count("castle_wars_ticket_gold"))
        }
    }

    @Test
    fun `A second game can start after the first has ended`() {
        startGame()
        endGame()

        val players = startGame()

        for ((team, members) in players) {
            assertEquals(members, list("${team}_playing"))
        }
    }

    @Test
    fun `Players waiting during a game start the next one after it ends`() {
        val first = startGame().values.flatten()
        // Staying in the start room would remove them from the game
        for (player in first) {
            player.tele(Tile(2400, 3100))
        }
        val waiting = listOf(join("saradomin"), join("saradomin"), join("zamorak"), join("zamorak"))
        for (player in waiting) {
            assertEquals(24, player["castle_wars_count_down_minutes", 0])
        }
        tick(200)
        for (player in waiting) {
            assertEquals(25 - lanthus["castle_wars_timer", 0], player["castle_wars_count_down_minutes", 0])
        }

        endGame()
        tick(501)

        assertEquals(waiting.toSet(), (list("saradomin_playing") + list("zamorak_playing")).toSet())
        assertTrue(first.none { it in list("saradomin_playing") || it in list("zamorak_playing") })
    }

    @Test
    fun `A game ends once everyone playing has left`() {
        for (player in startGame().values.flatten()) {
            player.tele(lobby)
            tick()
        }

        assertFalse(lanthus["castle_wars_game_active", false])
        assertFalse(lanthus.softTimers.contains("castle_wars_rotation"))
    }

    @Test
    fun `Count down stops when there are no longer enough players`() {
        val players = listOf(join("saradomin"), join("zamorak"), join("saradomin"), join("zamorak"))
        assertTrue(lanthus.softTimers.contains("castle_wars_rotation"))

        players.first().tele(lobby)
        tick(501)

        assertFalse(lanthus.softTimers.contains("castle_wars_rotation"))
        assertEquals(emptyList<Player>(), list("saradomin_playing"))
        assertEquals(-1, players.last()["castle_wars_count_down_minutes", 0])
    }

    @Test
    fun `Joining part way through a count down shows the current time`() {
        repeat(2) {
            join("saradomin")
            join("zamorak")
        }
        tick(200)

        val player = join("saradomin")

        assertEquals(5 - lanthus["castle_wars_timer", 0], player["castle_wars_count_down_minutes", 0])
        assertTrue(player["castle_wars_count_down_minutes", 0] < 5)
    }

    @Test
    fun `Dying in the waiting room stays in the waiting room`() {
        val player = join("saradomin")
        player.inventory.add("coins", 100)

        player.levels.drain(Skill.Constitution, 1000)
        tick(10)

        assertTrue(player.tile in Areas["castle_wars_saradomin_waiting_room"])
        assertEquals(100, player.inventory.count("coins"))
        assertEquals(listOf(player), list("saradomin_waiting"))
        assertEquals(emptyList<Player>(), list("saradomin_playing"))
    }

    @Test
    fun `A game ending during death respawns in the lobby`() {
        val player = startGame().getValue("saradomin").first()
        player.levels.drain(Skill.Constitution, 1000)
        tick()

        lanthus["castle_wars_timer"] = 19
        tickIf { lanthus["castle_wars_game_active", false] }
        tick(10)

        assertTrue(player.tile in Areas["castle_wars_teleport"])
        assertRemoved(player)
    }

    @Test
    fun `Flags are dropped on death`() {
        val player = startGame().getValue("saradomin").first()
        player.tele(Tile(2400, 3100))
        player.equipment.set(EquipSlot.Weapon.index, "zamorak_flag")
        tick()

        player.levels.drain(Skill.Constitution, 1000)
        tick(10)

        assertTrue(player.equipped(EquipSlot.Weapon).isEmpty())
        assertTrue(FloorItems.at(Tile(2400, 3100)).isEmpty())
        assertNotNull(GameObjects.findOrNull(Tile(2400, 3100), "castle_wars_zamorak_banner"))

        endGame()

        assertNull(GameObjects.findOrNull(Tile(2400, 3100), "castle_wars_zamorak_banner"))
    }

    @Test
    fun `Only opposing players in a game can attack each other`() {
        val players = startGame()
        val (first, second) = players.getValue("saradomin")
        val enemy = players.getValue("zamorak").first()
        val waitingSaradomin = join("saradomin")
        val waitingZamorak = join("zamorak")
        for (player in listOf(first, second, enemy)) {
            player.tele(Tile(2400, 3100))
        }
        tick()

        assertTrue(Target.attackable(first, enemy))
        assertFalse(Target.attackable(first, second))
        assertFalse(Target.attackable(waitingSaradomin, waitingZamorak))
    }

    @Test
    fun `Arena and basement are multi combat`() {
        val player = startGame().getValue("saradomin").first()
        assertTrue(player.inMultiCombat)

        player.tele(Tile(2430, 9483))
        tick()

        assertTrue(player.inMultiCombat)
    }

    @Test
    fun `Logging in inside without a team returns to the lobby`() {
        val player = createPlayer(Tile(2400, 3100)) {
            it.equipment.set(EquipSlot.Cape.index, "zamorak_cloak_castle_wars")
            it.inventory.add("bandages_castle_wars")
        }

        assertEquals(lobbyTile("zamorak"), player.tile)
        assertTrue(player.equipped(EquipSlot.Cape).isEmpty())
        assertFalse(player.inventory.contains("bandages_castle_wars"))
    }

    @Test
    fun `Bandages heal ten percent`() {
        val player = startGame().getValue("saradomin").first()
        player.experience.set(Skill.Constitution, 13_034_431.0)
        player.levels.clear()
        player.levels.drain(Skill.Constitution, 500)
        val before = player.levels.get(Skill.Constitution)
        player.inventory.add("bandages_castle_wars")

        player.itemOption("Heal", "bandages_castle_wars")
        tick()

        assertEquals(before + player.levels.getMax(Skill.Constitution) / 10, player.levels.get(Skill.Constitution))
        assertFalse(player.inventory.contains("bandages_castle_wars"))
    }

    @Test
    fun `Only the player named with the most captures unlocks the flag cape`() {
        val players = startGame().getValue("saradomin")
        players[0]["castle_wars_flags_captured"] = 2
        players[1]["castle_wars_flags_captured"] = 2

        endGame()

        assertTrue(players[0]["castle_wars_flag_cape_unlocked", false])
        assertFalse(players[1]["castle_wars_flag_cape_unlocked", false])
    }

    @Test
    fun `Take-from takes a flag held for over three minutes from a teammate`() {
        val players = startGame().getValue("saradomin")
        val carrier = players[0]
        val taker = players[1]
        takeEnemyFlag(carrier)

        taker.playerOption(carrier, "Take-from")
        tick(2)
        assertEquals("zamorak_flag", carrier.equipped(EquipSlot.Weapon).id)

        // Staying in the start room would remove them from the game
        carrier.tele(Tile(2400, 3100))
        taker.tele(Tile(2400, 3101))
        tick(301)
        taker.playerOption(carrier, "Take-from")
        tick(2)

        assertTrue(carrier.equipped(EquipSlot.Weapon).isEmpty())
        assertEquals("zamorak_flag", taker.equipped(EquipSlot.Weapon).id)
        assertSame(taker, lanthus.get<Player>("castle_wars_zamorak_flag_carrier"))
    }

    @Test
    fun `Heal uses a bandage on a teammate`() {
        val players = startGame().getValue("saradomin")
        val target = players[0]
        val healer = players[1]
        target.experience.set(Skill.Constitution, 13_034_431.0)
        target.levels.clear()
        target.levels.drain(Skill.Constitution, 500)
        val before = target.levels.get(Skill.Constitution)
        healer.inventory.add("bandages_castle_wars")

        healer.playerOption(target, "Heal")
        tick(4)

        assertEquals(before + target.levels.getMax(Skill.Constitution) / 10, target.levels.get(Skill.Constitution))
        assertFalse(healer.inventory.contains("bandages_castle_wars"))
    }

    @Test
    fun `Players need fifteen minutes in a game to earn tickets`() {
        val players = startGame()

        endGame()

        for (player in players.values.flatten()) {
            assertEquals(0, player.inventory.count("castle_wars_ticket_gold"))
            assertTrue(player.interfaces.contains("castle_wars_game_end"))
        }
    }

    @Test
    fun `Only tickets, potions, runes and combat gear can be taken in`() {
        val allowed = join("saradomin") {
            it.inventory.add("castle_wars_ticket_gold")
            it.inventory.add("attack_potion_4")
            it.inventory.add("air_rune")
            it.equipment.set(EquipSlot.Weapon.index, "bronze_sword")
        }
        assertEquals("saradomin", allowed.get<String>("castle_wars_team"))

        val coins = join("zamorak") { it.inventory.add("coins", 10) }
        assertNull(coins.get<String>("castle_wars_team"))

        val food = join("zamorak") { it.inventory.add("lobster") }
        assertNull(food.get<String>("castle_wars_team"))
    }

    @Test
    fun `Castle wars potions can be taken in`() {
        val player = join("saradomin") { it.inventory.add("cw_super_attack_potion_4") }

        assertEquals("saradomin", player.get<String>("castle_wars_team"))
    }

    @Test
    fun `Bracelet is used up when the game starts`() {
        val players = listOf(
            join("saradomin") { it.equipment.set(EquipSlot.Hands.index, "castle_wars_brace_3") },
            join("zamorak"),
            join("saradomin"),
            join("zamorak"),
        )
        val wearer = players.first()
        assertFalse(wearer["castle_wars_brace", false])

        tick(501)

        assertTrue(wearer["castle_wars_brace", false])
        assertEquals("castle_wars_brace_2", wearer.equipped(EquipSlot.Hands).id)
        assertFalse(players[1]["castle_wars_brace", false])
    }

    @Test
    fun `Bracelet degrade message is shown for a three charge bracelet`() {
        assertBraceMessage("castle_wars_brace_3", "two charges")
    }

    @Test
    fun `Bracelet degrade message is shown for a two charge bracelet`() {
        assertBraceMessage("castle_wars_brace_2", "one charge")
    }

    @Test
    fun `Bracelet bonus is confirmed for every charge when the game starts`() {
        for (charges in 1..3) {
            val wearer = join("saradomin") { it.equipment.set(EquipSlot.Hands.index, "castle_wars_brace_$charges") }
            join("zamorak")
            join("saradomin")
            join("zamorak")

            tick(501)

            assertTrue(wearer["castle_wars_brace", false], "$charges")
            assertTrue(wearer.containsMessage("Your Castle Wars bracelet is active"), "$charges")
            endGame()
        }
    }

    @Test
    fun `Bandages heal without applying or being blocked by the food delay`() {
        val player = startGame().getValue("saradomin").first()
        player.experience.set(Skill.Constitution, 13_034_431.0)
        player.levels.clear()
        player.levels.drain(Skill.Constitution, 500)
        player.inventory.add("bandages_castle_wars", 3)
        val before = player.levels.get(Skill.Constitution)

        player.itemOption("Heal", "bandages_castle_wars")
        tick()

        assertTrue(player.levels.get(Skill.Constitution) > before)
        assertFalse(player.hasClock("food_delay"))
        assertFalse(player.hasClock("action_delay"))
        val healed = player.levels.get(Skill.Constitution)

        player.itemOption("Heal", "bandages_castle_wars")
        tick()

        assertTrue(player.levels.get(Skill.Constitution) > healed)
        assertEquals(1, player.inventory.count("bandages_castle_wars"))
    }

    @Test
    fun `Bandages are not blocked by an existing food delay`() {
        val player = startGame().getValue("saradomin").first()
        player.experience.set(Skill.Constitution, 13_034_431.0)
        player.levels.clear()
        player.levels.drain(Skill.Constitution, 500)
        player.inventory.add("bandages_castle_wars")
        player.start("food_delay", 10)
        val before = player.levels.get(Skill.Constitution)

        player.itemOption("Heal", "bandages_castle_wars")
        tick()

        assertTrue(player.levels.get(Skill.Constitution) > before)
        assertEquals(0, player.inventory.count("bandages_castle_wars"))
    }

    @Test
    fun `Bracelet bandages heal fifteen percent`() {
        val player = startGame().getValue("saradomin").first()
        player["castle_wars_brace"] = true
        player.experience.set(Skill.Constitution, 13_034_431.0)
        player.levels.clear()
        player.levels.drain(Skill.Constitution, 500)
        val before = player.levels.get(Skill.Constitution)
        player.inventory.add("bandages_castle_wars")

        player.itemOption("Heal", "bandages_castle_wars")
        tick()

        assertEquals(before + player.levels.getMax(Skill.Constitution) * 15 / 100, player.levels.get(Skill.Constitution))
    }

    @Test
    fun `Killstreak is announced to everyone in the game`() {
        val players = startGame()
        val killer = players.getValue("saradomin").first()
        val victim = players.getValue("zamorak").first()
        killer["castle_wars_kills"] = 9

        victim.damage(10_000, source = killer)
        tick(10)

        assertEquals(10, killer["castle_wars_kills", 0])
        for (player in players.values.flatten()) {
            assertTrue(player.containsMessage("${killer.name} is the might of Saradomin!"))
        }
    }

    @Test
    fun `Climbing ropes can be tied to battlements and climbed`() {
        val player = startGame().getValue("zamorak").first()
        val battlements = createObject("castle_wars_battlements_saradomin_climbable", Tile(2413, 3080), ObjectShape.WALL_STRAIGHT, 2)
        player.tele(Tile(2413, 3080))
        player.inventory.add("climbing_rope")

        player.itemOnObject(battlements, 0)
        tick(5)

        assertEquals(0, player.inventory.count("climbing_rope"))
        val rope = GameObjects.findLayerOrNull(Tile(2413, 3080), ObjectLayer.WALL_DECORATION, "castle_wars_battlements_rope")
        assertNotNull(rope)

        player.objectOption(rope!!, "Climb")
        tick(5)

        assertEquals(Tile(2414, 3080), player.tile)
    }

    @Test
    fun `Players in game are shown the time remaining`() {
        val player = startGame().getValue("saradomin").first()
        val before = player["castle_wars_count_down_minutes", 0]
        assertEquals(20 - lanthus["castle_wars_timer", 0], before)

        tick(100)

        assertEquals(before - 1, player["castle_wars_count_down_minutes", 0])
    }

    @Test
    fun `Starting a game while dying respawns in the start room`() {
        val players = listOf(join("saradomin"), join("zamorak"), join("saradomin"), join("zamorak"))
        lanthus["castle_wars_timer"] = 4
        tick(lanthus.softTimers.remaining("castle_wars_rotation") - 2)
        val player = players.first()

        player.levels.drain(Skill.Constitution, 1000)
        tick(10)

        assertTrue(player.tile in Areas["castle_wars_saradomin_start_room_teleport"])
        assertTrue(player in list("saradomin_playing"))
    }

    @Test
    fun `Dropped flags are shown to everyone playing`() {
        val players = startGame()
        val carrier = players.getValue("saradomin").first()
        val other = players.getValue("zamorak").first()
        assertEquals(100, other["castle_wars_saradomin_door_health_percent", 0])
        carrier.tele(Tile(2400, 3100))
        carrier.equipment.set(EquipSlot.Weapon.index, "zamorak_flag")
        tick()

        carrier.levels.drain(Skill.Constitution, 1000)
        tick(10)

        assertEquals("dropped", other["castle_wars_zamorak_flag", "safe"])
    }

    @Test
    fun `Side doors opening and closing update the game status`() {
        val player = startGame().getValue("saradomin").first()

        val door = createObject("castle_wars_zamorak_side_door_opened", Tile(2400, 3100))
        assertTrue(player["castle_wars_zamorak_side_door_open", false])

        GameObjects.remove(door)
        assertFalse(player["castle_wars_zamorak_side_door_open", false])
    }

    @Test
    fun `Enemies have to pick the lock of side doors from outside`() {
        val players = startGame()
        for ((team, enemy, outside, door) in listOf(
            listOf("saradomin", "zamorak", Tile(2414, 3073), Tile(2415, 3073)),
            listOf("zamorak", "saradomin", Tile(2385, 3134), Tile(2385, 3134)),
        )) {
            val player = players.getValue(enemy as String).first()
            player.tele(outside as Tile)
            tick()
            val closed = GameObjects.find(door as Tile, "castle_wars_${team}_side_door_closed")

            setRandom(object : FakeRandom() {
                override fun nextInt(until: Int) = until - 1
            })
            player.objectOption(closed, "Unlock")
            tick(2)

            assertTrue(player.containsMessage("You fail to pick the lock."), "$team")
            assertFalse(player["castle_wars_${team}_side_door_open", false], "$team")

            setRandom(object : FakeRandom() {
                override fun nextInt(until: Int) = 0
            })
            player.objectOption(closed, "Unlock")
            tick(2)

            assertTrue(player.containsMessage("You manage to pick the lock!"), "$team")
            assertTrue(player["castle_wars_${team}_side_door_open", false], "$team")
        }
    }

    @Test
    fun `Players in a game can't home teleport out`() {
        val player = startGame().getValue("saradomin").first()
        val tile = player.tile

        player.interfaceOption("modern_spellbook", "lumbridge_home_teleport", "Cast")
        tick(30)

        assertEquals(tile, player.tile)
        assertTrue(player.containsMessage("You can't teleport out of Castle Wars."))
    }

    @Test
    fun `Familiars can be sent at enemy players`() {
        val players = startGame()
        val player = players.getValue("saradomin").first()
        val enemy = players.getValue("zamorak").first()
        player.tele(Tile(2400, 3100))
        enemy.tele(Tile(2404, 3100))
        player.levels.set(Skill.Summoning, 99)
        player.summonFamiliar(NPCDefinitions.get("steel_titan_familiar"), restart = false)
        player.inventory.add("steel_of_legends_scroll", 2)
        player["summoning_special_points_remaining"] = 60
        tick(2)

        player.commandFamiliarAttack(enemy)
        tick(2)
        assertEquals(enemy, player.follower!!.target)

        player.interfaceOption("summoning_orb", "cast_steel_of_legends", "Cast")
        tick(2)

        assertFalse(player.containsMessage("Your familiar has no target to attack."))
        assertEquals(1, player.inventory.count("steel_of_legends_scroll"))
    }

    @Test
    fun `Enemy familiars can be attacked`() {
        val players = startGame()
        val player = players.getValue("saradomin").first()
        val enemy = players.getValue("zamorak").first()
        player.tele(Tile(2400, 3100))
        enemy.tele(Tile(2404, 3100))
        enemy.levels.set(Skill.Summoning, 99)
        enemy.summonFamiliar(NPCDefinitions.get("steel_titan_familiar"), restart = false)
        tick(2)
        val familiar = enemy.follower!!

        assertTrue(familiar.def(player).options.contains("Attack"))
        player.npcOption(familiar, "Attack")
        tick(2)

        assertEquals(familiar, player.target)
    }

    @Test
    fun `Own and team-mates' familiars can't be attacked`() {
        val players = startGame()
        val (player, teammate) = players.getValue("saradomin")
        player.tele(Tile(2400, 3100))
        teammate.tele(Tile(2404, 3100))
        for (owner in listOf(player, teammate)) {
            owner.levels.set(Skill.Summoning, 99)
            owner.summonFamiliar(NPCDefinitions.get("steel_titan_familiar"), restart = false)
        }
        tick(2)
        val own = player.follower!!
        val other = teammate.follower!!

        assertFalse(Target.attackable(player, own))
        assertFalse(Target.attackable(player, other))
        assertTrue(player.containsMessage("Saradomin wants you to kill your enemies' familiars instead!"))
        player.commandFamiliarAttack(other)
        tick(2)
        assertNull(own.target)
    }

    @Test
    fun `Familiars only have an attack option while their owner is in a game`() {
        val owner = join("saradomin")
        owner.levels.set(Skill.Summoning, 99)
        owner.summonFamiliar(NPCDefinitions.get("steel_titan_familiar"), restart = false)
        tick(2)
        val familiar = owner.follower!!
        assertFalse(familiar.def(owner).options.contains("Attack"))

        // Two players a side are needed to start a game
        join("saradomin")
        join("zamorak")
        join("zamorak")
        tick(501)
        assertTrue(familiar.def(owner).options.contains("Attack"))

        owner.tele(lobby)
        tick()
        assertFalse(familiar.def(owner).options.contains("Attack"))
    }

    @Test
    fun `Clearing a tunnel updates the game status`() {
        val player = startGame().getValue("saradomin").first()
        player.tele(Tile(2401, 9496))
        val tunnel = createObject("castle_wars_blocked_tunnel_2", Tile(2401, 9494))
        player.inventory.add("explosive_potion")
        tick()

        player.itemOnObject(tunnel, player.inventory.indexOf("explosive_potion"))
        tick(3)

        assertTrue(player["castle_wars_saradomin_debris_cleared_1", false])
    }

    @Test
    fun `Leaving clears the player's game variables`() {
        val players = startGame()
        val player = players.getValue("saradomin").first()
        CastleWars.updateStatus("castle_wars_saradomin_score", 2)
        player["castle_wars_flags_captured"] = 2
        player["castle_wars_kills"] = 3

        player.tele(lobby)
        tick()

        for (key in listOf("flags_captured", "kills", "start_tick", "saradomin_score", "saradomin_door_health_percent")) {
            assertNull(player.get<Int>("castle_wars_$key"), key)
        }
        assertEquals(0, player["castle_wars_count_down_minutes", 0])
        assertEquals(2, players.getValue("zamorak").first()["castle_wars_saradomin_score", 0])
    }

    private fun playFullGame() {
        // Staying in the start room for two minutes would remove them from the game
        for (player in list("saradomin_playing") + list("zamorak_playing")) {
            player.tele(Tile(2400, 3100))
        }
        tick()
        tickIf(2100) { lanthus["castle_wars_game_active", false] }
        tick()
    }

    @Test
    fun `Ending a game keeps the player's familiar`() {
        val player = startGame().getValue("saradomin").first()
        player.levels.set(Skill.Summoning, 99)
        player.summonFamiliar(NPCDefinitions.get("abyssal_parasite_familiar"), restart = false)
        tick(2)
        val familiar = player.follower
        assertNotNull(familiar)

        playFullGame()
        tick(2)

        assertSame(familiar, player.follower)
        assertTrue(player.tile in Areas["castle_wars_teleport"])
        assertTrue(familiar!!.tile.distanceTo(player.tile) <= 3)
    }

    @Test
    fun `Taking the enemy flag wields it and empties their stand`() {
        val player = startGame().getValue("saradomin").first()
        player.equipment.set(EquipSlot.Weapon.index, "rune_scimitar")
        player.equipment.set(EquipSlot.Shield.index, "rune_kiteshield")
        val stand = createObject("castle_wars_zamorak_banner_stand", Tile(2370, 3133, 3))
        player.tele(Tile(2371, 3133, 3))
        tick()

        player.objectOption(stand, "Capture")
        tick(2)

        assertEquals("zamorak_flag", player.equipped(EquipSlot.Weapon).id)
        assertTrue(player.equipped(EquipSlot.Shield).isEmpty())
        assertTrue(player.inventory.contains("rune_scimitar"))
        assertTrue(player.inventory.contains("rune_kiteshield"))
        assertEquals("taken", lanthus["castle_wars_zamorak_flag", "safe"])
        assertTrue(GameObjects.at(Tile(2370, 3133, 3)).any { it.id == "castle_wars_zamorak_banner_stand_empty" })
    }

    @Test
    fun `Players can't take their own flag`() {
        val player = startGame().getValue("saradomin").first()
        val stand = createObject("castle_wars_saradomin_banner_stand", Tile(2429, 3074, 3))
        player.tele(Tile(2428, 3074, 3))
        tick()

        player.objectOption(stand, "Capture")
        tick(2)

        assertTrue(player.equipped(EquipSlot.Weapon).isEmpty())
        assertEquals("safe", lanthus["castle_wars_saradomin_flag", "safe"])
    }

    @Test
    fun `Bringing the enemy flag to your stand scores a point`() {
        val player = startGame().getValue("saradomin").first()
        val enemyStand = createObject("castle_wars_zamorak_banner_stand", Tile(2370, 3133, 3))
        val stand = createObject("castle_wars_saradomin_banner_stand", Tile(2429, 3074, 3))
        player.tele(Tile(2371, 3133, 3))
        tick()
        player.objectOption(enemyStand, "Capture")
        tick(2)

        player.tele(Tile(2428, 3074, 3))
        tick()
        player.objectOption(stand, "Capture")
        tick(2)

        assertTrue(player.equipped(EquipSlot.Weapon).isEmpty())
        assertEquals(1, lanthus["castle_wars_saradomin_score", 0])
        assertEquals(1, player["castle_wars_flags_captured", 0])
        assertEquals("safe", lanthus["castle_wars_zamorak_flag", "taken"])
        assertTrue(GameObjects.at(Tile(2370, 3133, 3)).any { it.id == "castle_wars_zamorak_banner_stand" })
    }

    @Test
    fun `Picking up your own dropped flag outside your castle carries it`() {
        val (carrier, saradomin) = dropOwnFlag()

        saradomin.tele(Tile(2400, 3101))
        tick()
        saradomin.objectOption(GameObjects.find(Tile(2400, 3100), "castle_wars_saradomin_banner"), "Take")
        tick(2)

        assertEquals("saradomin_flag", saradomin.equipped(EquipSlot.Weapon).id)
        assertNull(GameObjects.findOrNull(Tile(2400, 3100), "castle_wars_saradomin_banner"))
        assertEquals("taken", lanthus["castle_wars_saradomin_flag", "safe"])
        assertSame(saradomin, lanthus.get<Player>("castle_wars_saradomin_flag_carrier"))
        assertTrue(carrier.equipped(EquipSlot.Weapon).isEmpty())
    }

    @Test
    fun `Picking up your own dropped flag inside your castle returns it to its stand`() {
        val (_, saradomin) = dropOwnFlag(Tile(2425, 3080))

        saradomin.tele(Tile(2425, 3080))
        tick()
        saradomin.objectOption(GameObjects.find(Tile(2425, 3080), "castle_wars_saradomin_banner"), "Take")
        tick(2)

        assertTrue(saradomin.equipped(EquipSlot.Weapon).isEmpty())
        assertNull(GameObjects.findOrNull(Tile(2425, 3080), "castle_wars_saradomin_banner"))
        assertEquals("safe", lanthus["castle_wars_saradomin_flag", "dropped"])
        assertTrue(GameObjects.at(Tile(2429, 3074, 3)).any { it.id == "castle_wars_saradomin_banner_stand" })
    }

    @Test
    fun `Entering your castle while carrying your own flag returns it`() {
        val (_, saradomin) = dropOwnFlag()
        saradomin.tele(Tile(2400, 3101))
        tick()
        saradomin.objectOption(GameObjects.find(Tile(2400, 3100), "castle_wars_saradomin_banner"), "Take")
        tick(2)
        assertEquals("saradomin_flag", saradomin.equipped(EquipSlot.Weapon).id)

        saradomin.tele(Tile(2425, 3081))
        tick()

        assertTrue(saradomin.equipped(EquipSlot.Weapon).isEmpty())
        assertEquals("safe", lanthus["castle_wars_saradomin_flag", "dropped"])
        assertNull(lanthus.get<Player>("castle_wars_saradomin_flag_carrier"))
        assertTrue(GameObjects.at(Tile(2429, 3074, 3)).any { it.id == "castle_wars_saradomin_banner_stand" })
    }

    @Test
    fun `Own flag isn't returned just outside the side doors`() {
        for ((team, outside, inside) in listOf(
            Triple("saradomin", Tile(2414, 3073), Tile(2415, 3073)),
            Triple("zamorak", Tile(2385, 3134), Tile(2384, 3134)),
        )) {
            val player = startGame().getValue(team).first()
            player.equipment.set(EquipSlot.Weapon.index, "${team}_flag")
            takeFlagCarrier(team, player)

            player.tele(outside)
            tick()
            assertEquals("${team}_flag", player.equipped(EquipSlot.Weapon).id, team)

            player.tele(inside)
            tick()
            assertTrue(player.equipped(EquipSlot.Weapon).isEmpty(), team)
            endGame()
        }
    }

    @Test
    fun `Castle areas only leave out the tiles in front of the doors`() {
        val old = mapOf(
            "saradomin" to Polygon(intArrayOf(2415, 2431, 2431, 2414, 2414, 2415), intArrayOf(3072, 3072, 3088, 3088, 3075, 3075), 0, 3),
            "zamorak" to Polygon(intArrayOf(2368, 2385, 2385, 2384, 2384, 2368), intArrayOf(3119, 3119, 3132, 3132, 3135, 3135), 0, 3),
        )
        val doors = mapOf(
            "saradomin" to setOf(Pair(2426, 3088), Pair(2427, 3088)),
            "zamorak" to setOf(Pair(2372, 3119), Pair(2373, 3119)),
        )
        for ((team, polygon) in old) {
            val castle = Areas["castle_wars_${team}_castle"]
            var checked = 0
            for (level in 0..3) {
                for (x in polygon.bounds.minX - 2..polygon.bounds.maxX + 2) {
                    for (y in polygon.bounds.minY - 2..polygon.bounds.maxY + 2) {
                        val expected = polygon.contains(x, y, level) && Pair(x, y) !in doors.getValue(team)
                        assertEquals(expected, castle.contains(x, y, level), "$team $x,$y,$level")
                        checked++
                    }
                }
            }
            assertTrue(checked > 0)
            assertTrue(doors.getValue(team).all { (x, y) -> polygon.contains(x, y, 0) && !castle.contains(x, y, 0) })
        }
    }

    @Test
    fun `Own flag isn't returned directly inside the main doors`() {
        for ((team, outside, doors, inside) in listOf(
            Door("saradomin", Tile(2426, 3089), listOf(Tile(2426, 3088), Tile(2427, 3088)), Tile(2426, 3087)),
            Door("zamorak", Tile(2373, 3118), listOf(Tile(2373, 3119), Tile(2372, 3119)), Tile(2373, 3120)),
        )) {
            val player = startGame().getValue(team).first()
            player.equipment.set(EquipSlot.Weapon.index, "${team}_flag")
            takeFlagCarrier(team, player)

            player.tele(outside)
            tick()
            for (door in doors) {
                player.tele(door)
                tick()
                assertEquals("${team}_flag", player.equipped(EquipSlot.Weapon).id, "$team $door")
            }

            player.tele(inside.copy(x = doors.last().x))
            tick()
            assertTrue(player.equipped(EquipSlot.Weapon).isEmpty(), team)
            endGame()
        }
    }

    @Test
    fun `Own flag is returned when stepping from outside through the main door tiles inwards`() {
        val player = startGame().getValue("saradomin").first()
        player.equipment.set(EquipSlot.Weapon.index, "saradomin_flag")
        takeFlagCarrier("saradomin", player)
        player.tele(Tile(2426, 3089))
        tick()
        player.tele(Tile(2426, 3088))
        tick()
        assertEquals("saradomin_flag", player.equipped(EquipSlot.Weapon).id)

        player.tele(Tile(2426, 3087))
        tick()

        assertTrue(player.equipped(EquipSlot.Weapon).isEmpty())
        assertEquals("safe", lanthus["castle_wars_saradomin_flag", "dropped"])
    }

    @Test
    fun `Picking up your own dropped flag directly inside the main doors carries it`() {
        for ((team, tile) in listOf("saradomin" to Tile(2427, 3088), "zamorak" to Tile(2372, 3119))) {
            val enemy = if (team == "saradomin") "zamorak" else "saradomin"
            val players = startGame()
            val carrier = players.getValue(enemy).first()
            val owner = players.getValue(team).first()
            createObject("castle_wars_${team}_banner_stand", if (team == "saradomin") Tile(2429, 3074, 3) else Tile(2370, 3133, 3))
            assertTrue(CastleWarsFlag.takeFlag(carrier, team))
            carrier.tele(tile)
            tick()
            CastleWarsFlag.dropFlag(carrier)
            assertEquals("dropped", lanthus["castle_wars_${team}_flag", "safe"], team)

            owner.tele(tile)
            tick()
            owner.objectOption(GameObjects.find(tile, "castle_wars_${team}_banner"), "Take")
            tick(2)

            assertEquals("${team}_flag", owner.equipped(EquipSlot.Weapon).id, team)
            assertEquals("taken", lanthus["castle_wars_${team}_flag", "safe"], team)
            assertSame(owner, lanthus.get<Player>("castle_wars_${team}_flag_carrier"), team)
            endGame()
        }
    }

    @Test
    fun `Entering your castle while carrying the enemy flag keeps it`() {
        val saradomin = startGame().getValue("saradomin").first()
        takeEnemyFlag(saradomin)

        saradomin.tele(Tile(2425, 3081))
        tick()

        assertEquals("zamorak_flag", saradomin.equipped(EquipSlot.Weapon).id)
        assertEquals("taken", lanthus["castle_wars_zamorak_flag", "safe"])
    }

    @Test
    fun `Picking up the enemies dropped flag wields it`() {
        val (first, second) = startGame().getValue("saradomin")
        takeEnemyFlag(first)
        first.tele(Tile(2400, 3100))
        tick()
        first.itemOption("Remove", "zamorak_flag", id = "worn_equipment", component = "weapon_slot", inventory = "worn_equipment", slot = EquipSlot.Weapon.index)
        tick()
        second.tele(Tile(2400, 3101))
        tick()

        second.objectOption(GameObjects.find(Tile(2400, 3100), "castle_wars_zamorak_banner"), "Take")
        tick(2)

        assertEquals("zamorak_flag", second.equipped(EquipSlot.Weapon).id)
        assertEquals("taken", lanthus["castle_wars_zamorak_flag", "safe"])
        assertNull(GameObjects.findOrNull(Tile(2400, 3100), "castle_wars_zamorak_banner"))
        assertTrue(GameObjects.at(Tile(2370, 3133, 3)).any { it.id == "castle_wars_zamorak_banner_stand_empty" })
    }

    @Test
    fun `Losing the flag any other way drops it and clears the carrier hint`() {
        val players = startGame()
        val (carrier, teammate) = players.getValue("saradomin")
        takeEnemyFlag(carrier)
        carrier.tele(Tile(2400, 3100))
        tick()
        assertEquals(carrier.index, teammate.viewport!!.hints[PLAYER_HINT])

        carrier.equipment.set(EquipSlot.Weapon.index, "")
        tick()

        assertNull(lanthus.get<Player>("castle_wars_zamorak_flag_carrier"))
        assertEquals("dropped", lanthus["castle_wars_zamorak_flag", "safe"])
        assertNotNull(GameObjects.findOrNull(Tile(2400, 3100), "castle_wars_zamorak_banner"))
        for (player in players.values.flatten()) {
            assertEquals(0, player.viewport!!.hints[PLAYER_HINT])
        }
    }

    @Test
    fun `Capturing a flag doesn't drop it`() {
        val carrier = startGame().getValue("saradomin").first()
        takeEnemyFlag(carrier)

        CastleWarsFlag.captureFlag(carrier, "saradomin", "zamorak")

        assertNull(GameObjects.findOrNull(carrier.tile, "castle_wars_zamorak_banner"))
        assertEquals("safe", lanthus["castle_wars_zamorak_flag", "taken"])
    }

    @Test
    fun `Unequipping a flag drops it on the floor`() {
        val player = startGame().getValue("saradomin").first()
        takeEnemyFlag(player)
        player.tele(Tile(2400, 3100))
        tick()

        player.itemOption("Remove", "zamorak_flag", id = "worn_equipment", component = "weapon_slot", inventory = "worn_equipment", slot = EquipSlot.Weapon.index)
        tick()

        assertTrue(player.equipped(EquipSlot.Weapon).isEmpty())
        assertFalse(player.inventory.contains("zamorak_flag"))
        assertNotNull(GameObjects.findOrNull(Tile(2400, 3100), "castle_wars_zamorak_banner"))
        assertEquals("dropped", lanthus["castle_wars_zamorak_flag", "safe"])
    }

    @Test
    fun `Wielding a weapon drops the flag on the floor`() {
        val player = startGame().getValue("saradomin").first()
        takeEnemyFlag(player)
        player.tele(Tile(2400, 3100))
        player.inventory.add("bronze_sword")
        tick()

        player.itemOption("Wield", "bronze_sword")
        tick()

        assertEquals("bronze_sword", player.equipped(EquipSlot.Weapon).id)
        assertFalse(player.inventory.contains("zamorak_flag"))
        assertNotNull(GameObjects.findOrNull(Tile(2400, 3100), "castle_wars_zamorak_banner"))
    }

    @Test
    fun `Dropping a flag on top of another returns the flag being dropped`() {
        val players = startGame()
        val saradomin = players.getValue("saradomin").first()
        val zamorak = players.getValue("zamorak").first()
        for ((player, enemy) in listOf(saradomin to "zamorak", zamorak to "saradomin")) {
            player.tele(Tile(2400, 3100))
            player.equipment.set(EquipSlot.Weapon.index, "${enemy}_flag")
            takeFlagCarrier(enemy, player)
            CastleWarsFlag.dropFlag(player)
        }

        assertEquals("dropped", lanthus["castle_wars_zamorak_flag", "safe"])
        assertEquals("safe", lanthus["castle_wars_saradomin_flag", "dropped"])
        assertNotNull(GameObjects.findOrNull(Tile(2400, 3100), "castle_wars_zamorak_banner"))
        assertNull(GameObjects.findOrNull(Tile(2400, 3100), "castle_wars_saradomin_banner"))
    }

    @Test
    fun `Dying beside the enemy catapult with your own flag returns it`() {
        for ((team, tiles) in listOf("saradomin" to zamorakCatapultTiles, "zamorak" to saradominCatapultTiles)) {
            for (tile in tiles) {
                val player = startGame().getValue(team).first()
                dieWithFlag(player, team, tile)

                assertEquals("safe", lanthus["castle_wars_${team}_flag", "dropped"], "$tile")
                assertNull(GameObjects.findOrNull(tile, "castle_wars_${team}_banner"), "$tile")
                endGame()
            }
        }
    }

    @Test
    fun `Dying beside a catapult with the enemy flag drops it`() {
        for ((team, enemy) in listOf("saradomin" to "zamorak", "zamorak" to "saradomin")) {
            for (tile in saradominCatapultTiles + zamorakCatapultTiles) {
                val player = startGame().getValue(team).first()
                dieWithFlag(player, enemy, tile)

                assertEquals("dropped", lanthus["castle_wars_${enemy}_flag", "safe"], "$team $tile")
                endGame()
            }
        }
    }

    @Test
    fun `Dying beside your own catapult or next to the enemy catapult tiles drops your flag`() {
        for (tile in saradominCatapultTiles + listOf(Tile(2386, 3118), Tile(2387, 3117))) {
            val player = startGame().getValue("saradomin").first()
            dieWithFlag(player, "saradomin", tile)

            assertEquals("dropped", lanthus["castle_wars_saradomin_flag", "safe"], "$tile")
            endGame()
        }
    }

    @Test
    fun `Picking up your own flag beside your own catapult returns it`() {
        val (_, saradomin) = dropOwnFlag(Tile(2414, 3091))

        saradomin.tele(Tile(2415, 3091))
        tick()
        saradomin.objectOption(GameObjects.find(Tile(2414, 3091), "castle_wars_saradomin_banner"), "Take")
        tick(2)

        assertTrue(saradomin.equipped(EquipSlot.Weapon).isEmpty())
        assertEquals("safe", lanthus["castle_wars_saradomin_flag", "dropped"])
    }

    @Test
    fun `Dying on the stepping stones returns the flag`() {
        val player = startGame().getValue("saradomin").first()
        takeEnemyFlag(player)
        player.tele(Tile(2377, 3085))
        tick()

        player.levels.drain(Skill.Constitution, 1000)
        tick(10)

        assertEquals("safe", lanthus["castle_wars_zamorak_flag", "dropped"])
        assertTrue(GameObjects.at(Tile(2370, 3133, 3)).any { it.id == "castle_wars_zamorak_banner_stand" })
    }

    @Test
    fun `Unwielding a flag on either set of stepping stones returns it`() {
        for (tile in listOf(Tile(2377, 3085), Tile(2419, 3124))) {
            for (flag in listOf("saradomin", "zamorak")) {
                val player = startGame().getValue("saradomin").first()
                player.equipment.set(EquipSlot.Weapon.index, "${flag}_flag")
                takeFlagCarrier(flag, player)
                player.tele(tile)
                tick()

                player.itemOption("Remove", "${flag}_flag", id = "worn_equipment", component = "weapon_slot", inventory = "worn_equipment", slot = EquipSlot.Weapon.index)
                tick()

                assertTrue(player.equipped(EquipSlot.Weapon).isEmpty(), "$flag $tile")
                assertEquals("safe", lanthus["castle_wars_${flag}_flag", "dropped"], "$flag $tile")
                assertNull(GameObjects.findOrNull(tile, "castle_wars_${flag}_banner"), "$flag $tile")
                endGame()
            }
        }
    }

    @Test
    fun `Flags are dropped on the ground after the player has fully died`() {
        val player = startGame().getValue("saradomin").first()
        takeEnemyFlag(player)
        player.tele(Tile(2400, 3100))
        tick()

        player.levels.drain(Skill.Constitution, 1000)
        tick(2)

        assertNull(GameObjects.findOrNull(Tile(2400, 3100), "castle_wars_zamorak_banner"))
        assertEquals("taken", lanthus["castle_wars_zamorak_flag", "safe"])

        tick(10)

        assertNotNull(GameObjects.findOrNull(Tile(2400, 3100), "castle_wars_zamorak_banner"))
        assertEquals("dropped", lanthus["castle_wars_zamorak_flag", "safe"])
    }

    @Test
    fun `Dropped flags can't be walked through`() {
        val player = startGame().getValue("saradomin").first()
        takeEnemyFlag(player)
        player.tele(Tile(2400, 3100))
        tick()

        CastleWarsFlag.dropFlag(player)

        assertNotEquals(0, Collisions[2400, 3100, 0] and CollisionFlag.OBJECT_ROUTE_BLOCKER)

        CastleWarsFlag.returnFlag("zamorak")

        assertEquals(0, Collisions[2400, 3100, 0] and CollisionFlag.OBJECT_ROUTE_BLOCKER)
    }

    @Test
    fun `Picking up a dropped flag removes its collision`() {
        val player = startGame().getValue("saradomin").first()
        takeEnemyFlag(player)
        player.tele(Tile(2400, 3100))
        tick()
        CastleWarsFlag.dropFlag(player)
        player.tele(Tile(2400, 3101))
        tick()

        player.objectOption(GameObjects.find(Tile(2400, 3100), "castle_wars_zamorak_banner"), "Take")
        tick(2)

        assertEquals("zamorak_flag", player.equipped(EquipSlot.Weapon).id)
        assertEquals(0, Collisions[2400, 3100, 0] and CollisionFlag.OBJECT_ROUTE_BLOCKER)
    }

    @Test
    fun `Flags dropped on the rocks are moved to the closest side`() {
        val player = startGame().getValue("saradomin").first()
        takeEnemyFlag(player)
        player.tele(Tile(2391, 9501))
        tick()

        CastleWarsFlag.dropFlag(player)

        val flag = (GameObjects.at(Tile(2390, 9501)).firstOrNull { it.id == "castle_wars_zamorak_banner" })
        assertNotNull(flag)
        assertEquals("dropped", lanthus["castle_wars_zamorak_flag", "safe"])
    }

    @Test
    fun `Unwielding a flag on the rocks drops it at the closest end of the tunnel`() {
        val player = startGame().getValue("saradomin").first()
        takeEnemyFlag(player)
        val expected = mapOf(
            // North tunnel
            Tile(2400, 9512) to Tile(2400, 9511),
            Tile(2401, 9512) to Tile(2401, 9511),
            Tile(2400, 9513) to Tile(2400, 9514),
            Tile(2401, 9513) to Tile(2401, 9514),
            // South tunnel
            Tile(2401, 9494) to Tile(2401, 9493),
            Tile(2402, 9494) to Tile(2402, 9493),
            Tile(2401, 9495) to Tile(2401, 9496),
            Tile(2402, 9495) to Tile(2402, 9496),
            // West tunnel
            Tile(2391, 9501) to Tile(2390, 9501),
            Tile(2391, 9502) to Tile(2390, 9502),
            Tile(2392, 9501) to Tile(2393, 9501),
            Tile(2392, 9502) to Tile(2393, 9502),
            // East tunnel
            Tile(2409, 9503) to Tile(2408, 9503),
            Tile(2409, 9504) to Tile(2408, 9504),
            Tile(2410, 9503) to Tile(2411, 9503),
            Tile(2410, 9504) to Tile(2411, 9504),
        )

        for ((rock, side) in expected) {
            assertEquals(0, Collisions[side.x, side.y, side.level] and (CollisionFlag.OBJECT or CollisionFlag.FLOOR), "$side isn't standable")
            assertNull(GameObjects.getLayer(side, ObjectLayer.GROUND), "$side has an object")
            player.tele(rock)
            tick()

            player.itemOption("Remove", "zamorak_flag", id = "worn_equipment", component = "weapon_slot", inventory = "worn_equipment", slot = EquipSlot.Weapon.index)
            tick()

            assertTrue(player.equipped(EquipSlot.Weapon).isEmpty(), "$rock")
            assertNotNull(GameObjects.findOrNull(side, "castle_wars_zamorak_banner"), "$rock should drop at $side")
            assertEquals("dropped", lanthus["castle_wars_zamorak_flag", "safe"])
            CastleWarsFlag.returnFlag("zamorak")
            assertTrue(CastleWarsFlag.takeFlag(player, "zamorak"))
        }
    }

    @Test
    fun `Dying while the rocks collapse returns the flag`() {
        val player = startGame().getValue("saradomin").first()
        takeEnemyFlag(player)
        player.tele(Tile(2391, 9501))
        GameObjects.getLayer(Tile(2391, 9501), ObjectLayer.GROUND)!!.replace("castle_wars_blocked_tunnel_1")
        tick()

        player.levels.drain(Skill.Constitution, 1000)
        tick(10)

        assertEquals("safe", lanthus["castle_wars_zamorak_flag", "dropped"])
        assertNull(GameObjects.findOrNull(Tile(2390, 9501), "castle_wars_zamorak_banner"))
    }

    @Test
    fun `Mining the rocks before the player dies drops the flag at the side`() {
        val player = startGame().getValue("saradomin").first()
        takeEnemyFlag(player)
        player.tele(Tile(2391, 9501))
        val rocks = GameObjects.getLayer(Tile(2391, 9501), ObjectLayer.GROUND)!!
        rocks.replace("castle_wars_blocked_tunnel_1")
        tick()

        player.levels.drain(Skill.Constitution, 1000)
        tick(2)
        GameObjects.getLayer(Tile(2391, 9501), ObjectLayer.GROUND)!!.replace("castle_wars_blocked_tunnel_3")
        tick(10)

        assertEquals("dropped", lanthus["castle_wars_zamorak_flag", "safe"])
        assertNotNull(GameObjects.findOrNull(Tile(2390, 9501), "castle_wars_zamorak_banner"))
    }

    @Test
    fun `Collapsing the rocks kills everyone under them whichever team they're on`() {
        val players = startGame()
        val saradomin = players.getValue("saradomin").first()
        val zamorak = players.getValue("zamorak").first()
        val collapser = players.getValue("saradomin")[1]
        GameObjects.getLayer(Tile(2391, 9501), ObjectLayer.GROUND)!!.replace("castle_wars_blocked_tunnel_3")
        val wall = createObject("castle_wars_cave_wall_rockslide", Tile(2390, 9503))
        saradomin.tele(Tile(2391, 9501))
        zamorak.tele(Tile(2392, 9502))
        zamorak.addVarbit(PrayerConfigs.ACTIVE_PRAYERS, "protect_from_melee")
        collapser.tele(Tile(2390, 9502))
        collapser.inventory.add("bronze_pickaxe")
        takeEnemyFlag(saradomin)
        tick()

        collapser.objectOption(wall, "Collapse")
        tick(12)

        assertEquals("castle_wars_blocked_tunnel_1", GameObjects.getLayer(Tile(2391, 9501), ObjectLayer.GROUND)!!.id)
        assertTrue(saradomin.tile in Areas["castle_wars_saradomin_start_room"])
        assertTrue(zamorak.tile in Areas["castle_wars_zamorak_start_room"])
        assertEquals("safe", lanthus["castle_wars_zamorak_flag", "dropped"])
    }

    @Test
    fun `Collapsing the rocks kills players with full constitution`() {
        val players = startGame()
        val victim = players.getValue("saradomin").first()
        val collapser = players.getValue("saradomin")[1]
        victim.experience.set(Skill.Constitution, 13_034_431.0)
        victim.levels.clear()
        assertEquals(990, victim.levels.get(Skill.Constitution))
        GameObjects.getLayer(Tile(2391, 9501), ObjectLayer.GROUND)!!.replace("castle_wars_blocked_tunnel_3")
        val wall = createObject("castle_wars_cave_wall_rockslide", Tile(2390, 9503))
        victim.tele(Tile(2391, 9501))
        collapser.tele(Tile(2390, 9503))
        collapser.inventory.add("explosive_potion")
        tick()

        collapser.itemOnObject(wall, collapser.inventory.indexOf("explosive_potion"))
        tick(12)

        assertEquals("castle_wars_blocked_tunnel_1", GameObjects.getLayer(Tile(2391, 9501), ObjectLayer.GROUND)!!.id)
        assertTrue(victim.tile in Areas["castle_wars_saradomin_start_room"])
    }

    @Test
    fun `Only teammates are shown who is carrying the enemy flag`() {
        val players = startGame()
        val (carrier, teammate) = players.getValue("saradomin")
        val opponents = players.getValue("zamorak")

        takeEnemyFlag(carrier)

        assertEquals(carrier.index, teammate.viewport!!.hints[PLAYER_HINT])
        assertEquals(carrier.index, carrier.viewport!!.hints[PLAYER_HINT])
        for (opponent in opponents) {
            assertEquals(0, opponent.viewport!!.hints[PLAYER_HINT])
            assertEquals(0, opponent.viewport!!.hints[TILE_HINT])
        }

        carrier.tele(Tile(2400, 3100))
        tick()
        CastleWarsFlag.dropFlag(carrier)

        assertEquals(0, teammate.viewport!!.hints[PLAYER_HINT])
        for (opponent in opponents) {
            assertEquals(HintType.TILE, opponent.viewport!!.hints[TILE_HINT])
        }

        CastleWarsFlag.returnFlag("zamorak")

        for (opponent in opponents) {
            assertEquals(0, opponent.viewport!!.hints[TILE_HINT])
        }
    }

    @Test
    fun `Each team is only shown its own carrier of the enemy flag`() {
        val players = startGame()
        val (saradominCarrier, saradomin) = players.getValue("saradomin")
        val (zamorakCarrier, zamorak) = players.getValue("zamorak")

        takeEnemyFlag(saradominCarrier)
        createObject("castle_wars_saradomin_banner_stand", Tile(2429, 3074, 3))
        assertTrue(CastleWarsFlag.takeFlag(zamorakCarrier, "saradomin"))

        assertEquals(saradominCarrier.index, saradomin.viewport!!.hints[PLAYER_HINT])
        assertEquals(zamorakCarrier.index, zamorak.viewport!!.hints[PLAYER_HINT])
    }

    @Test
    fun `Carrying your own team's flag shows no arrow`() {
        val (_, saradomin) = dropOwnFlag()
        saradomin.tele(Tile(2400, 3101))
        tick()

        saradomin.objectOption(GameObjects.find(Tile(2400, 3100), "castle_wars_saradomin_banner"), "Take")
        tick(2)

        assertEquals("saradomin_flag", saradomin.equipped(EquipSlot.Weapon).id)
        for (player in list("saradomin_playing") + list("zamorak_playing")) {
            assertEquals(0, player.viewport!!.hints[PLAYER_HINT])
        }
    }

    @Test
    fun `Mining collapsed rocks works with an equipped pickaxe`() {
        val player = startGame().getValue("saradomin").first()
        player.tele(Tile(2401, 9496))
        val tunnel = createObject("castle_wars_blocked_tunnel_1", Tile(2401, 9494))
        player.inventory.clear()
        player.equipment.set(EquipSlot.Weapon.index, "bronze_pickaxe")
        tick()

        player.objectOption(tunnel, "Mine")
        tick(30)

        assertNotNull(GameObjects.findOrNull(Tile(2401, 9494), "castle_wars_blocked_tunnel_3"))
    }

    @Test
    fun `Opposing team members can't be traded with`() {
        val players = startGame()
        val player = players.getValue("saradomin").first()
        val enemy = players.getValue("zamorak").first()
        player.tele(Tile(2400, 3100))
        enemy.tele(Tile(2401, 3100))
        tick()

        player.playerOption(enemy, "Trade with")
        tick(3)

        assertTrue(player.containsMessage("You can't trade members of the opposing team."))
    }

    @Test
    fun `Walking away stops attacking the enemy door`() {
        val player = startGame().getValue("saradomin").first()
        player.tele(Tile(2372, 3120))
        val door = createObject("castle_wars_zamorak_main_door_1_closed", Tile(2372, 3121))
        tick()

        player.objectOption(door, "Attack")
        tick(3)
        player.walk(Tile(2380, 3112))
        tick(3)

        assertNull(player.suspension)
    }

    @Test
    fun `Attacking the enemy door takes five percent off every three ticks`() {
        val player = startGame().getValue("saradomin").first()
        player.tele(Tile(2372, 3118))
        val door = GameObjects.find(Tile(2372, 3119), "castle_wars_zamorak_main_door_r_closed")
        tick()

        player.objectOption(door, "Attack")
        var ticks = 0
        while (doorHealth() == 100 && ticks++ < 10) {
            tick()
        }
        assertEquals(95, doorHealth())
        tick(2)
        assertEquals(95, doorHealth())
        tick()
        assertEquals(90, doorHealth())
        assertTrue(GameObjects.contains(door))
    }

    @Test
    fun `The enemy door breaks on the twentieth attack`() {
        val player = startGame().getValue("saradomin").first()
        player.tele(Tile(2372, 3118))
        val door = GameObjects.find(Tile(2372, 3119), "castle_wars_zamorak_main_door_r_closed")
        tick()

        player.objectOption(door, "Attack")
        var ticks = 0
        while (doorHealth() > 5 && ticks++ < 100) {
            tick()
        }
        assertEquals(5, doorHealth())
        assertTrue(GameObjects.contains(door))
        tick(2)
        assertTrue(GameObjects.contains(door))
        tick()

        assertEquals(0, doorHealth())
        assertFalse(GameObjects.contains(door))
        assertNotNull(GameObjects.findOrNull(Tile(2372, 3118), "castle_wars_zamorak_broken_door_r"))
    }

    @Test
    fun `Clicking attack repeatedly doesn't attack faster`() {
        val player = startGame().getValue("saradomin").first()
        player.tele(Tile(2372, 3118))
        val door = GameObjects.find(Tile(2372, 3119), "castle_wars_zamorak_main_door_r_closed")
        tick()

        player.objectOption(door, "Attack")
        var ticks = 0
        while (doorHealth() == 100 && ticks++ < 10) {
            tick()
        }
        repeat(6) {
            player.objectOption(door, "Attack")
            tick()
        }

        assertEquals(85, doorHealth())
    }

    @Test
    fun `Repairing a broken door restores its health`() {
        val players = startGame()
        val attacker = players.getValue("saradomin").first()
        val repairer = players.getValue("zamorak").first()
        attacker.tele(Tile(2372, 3118))
        val door = GameObjects.find(Tile(2372, 3119), "castle_wars_zamorak_main_door_r_closed")
        tick()
        attacker.objectOption(door, "Attack")
        var ticks = 0
        while (GameObjects.contains(door) && ticks++ < 100) {
            tick()
        }
        val broken = GameObjects.find(Tile(2372, 3118), "castle_wars_zamorak_broken_door_r")
        assertEquals(0, doorHealth())
        repairer.tele(Tile(2372, 3117))
        repairer.inventory.add("toolkit_castle_wars")
        tick()

        repairer.objectOption(broken, "Repair")
        tick(3)

        assertEquals(100, doorHealth())
    }

    private fun doorHealth(): Int = CastleWars.status("castle_wars_zamorak_door_health_percent") as Int

    @Test
    fun `Dropping an explosive potion destroys it and hurts the player`() {
        val player = startGame().getValue("saradomin").first()
        player.inventory.add("explosive_potion")
        val potions = player.inventory.count("explosive_potion")
        val before = player.levels.get(Skill.Constitution)

        player.itemOption("Drop", "explosive_potion")
        tick(5)

        assertEquals(potions - 1, player.inventory.count("explosive_potion"))
        assertTrue(FloorItems.at(player.tile).isEmpty())
        assertTrue(player.levels.get(Skill.Constitution) < before)
    }

    @Test
    fun `Staying in the start room for two minutes removes the player from the game`() {
        val player = startGame().getValue("saradomin").first()

        assertTrue(player.softTimers.contains("castle_wars_start_room"))
        tick(TimeUnit.MINUTES.toTicks(2) - 5)
        assertTrue(player.contains("castle_wars_team"))
        tick(10)

        assertFalse(player.contains("castle_wars_team"))
        assertFalse(player.softTimers.contains("castle_wars_start_room"))
    }

    @Test
    fun `Start rooms include their edge tiles`() {
        val saradomin = Areas["castle_wars_saradomin_start_room"]
        val zamorak = Areas["castle_wars_zamorak_start_room"]

        assertTrue(Tile(2431, 3080, 1) in saradomin)
        assertTrue(Tile(2429, 3072, 1) in saradomin)
        assertTrue(Tile(2368, 3127, 1) in zamorak)
        assertTrue(Tile(2370, 3135, 1) in zamorak)
    }

    @Test
    fun `Leaving the start room stops the timer`() {
        val player = startGame().getValue("saradomin").first()

        player.tele(Tile(2400, 3100))
        tick()

        assertFalse(player.softTimers.contains("castle_wars_start_room"))
        tick(TimeUnit.MINUTES.toTicks(2) + 5)
        assertTrue(player.contains("castle_wars_team"))
    }

    @Test
    fun `Leaving a game clears the flag carrier marker`() {
        val players = startGame()
        val carrier = players.getValue("saradomin").first()
        val opponent = players.getValue("zamorak").first()
        takeEnemyFlag(carrier)

        opponent.tele(lobby)
        tick()

        assertEquals(0, opponent.viewport!!.hints[PLAYER_HINT])
    }

    @Test
    fun `Entering with enemy equipment disguises players until they leave`() {
        val entries = listOf(
            Triple("saradomin", "guthix_robe_top", "castle_wars_rabbit"),
            Triple("zamorak", "guthix_robe_top", "castle_wars_imp"),
            Triple("guthix", "saradomin_robe_top", "castle_wars_sheep"),
            Triple("guthix", "zamorak_robe_top", "castle_wars_sheep"),
        )
        for ((portal, robe, npc) in entries) {
            val player = join(portal) { it.equipment.set(EquipSlot.Chest.index, robe) }

            assertEquals(npc, player.transform, portal)
            if (portal == "guthix") {
                assertNotNull(player.dialogue, "statement")
            }
            for (tab in listOf("inventory", "worn_equipment", "stats", "modern_spellbook")) {
                assertFalse(player.interfaces.contains(tab), tab)
            }
            for (tab in listOf("friends_list", "ignore_list", "clan_chat", "options", "music_player")) {
                assertTrue(player.interfaces.contains(tab), tab)
            }

            player.tele(lobby)
            tick()

            assertEquals("", player.transform)
            for (tab in listOf("inventory", "worn_equipment", "stats", "modern_spellbook")) {
                assertTrue(player.interfaces.contains(tab), tab)
            }
        }
    }

    @Test
    fun `Entering with the enemy god's equipment disguises players`() {
        val player = join("saradomin") { it.equipment.set(EquipSlot.Chest.index, "zamorak_robe_top") }

        assertEquals("castle_wars_rabbit", player.transform)
    }

    @Test
    fun `Entering with your own god's equipment doesn't disguise players`() {
        for (god in listOf("saradomin", "guthix")) {
            val player = join(god) { it.equipment.set(EquipSlot.Chest.index, "${god}_robe_top") }

            assertEquals("", player.transform, god)
            assertTrue(player.interfaces.contains("inventory"), god)
        }
    }

    @Test
    fun `Saradomin players can pass through their start room barriers`() {
        val player = startGame().getValue("saradomin").first()
        val west = createObject("castle_wars_saradomin_spawn_door", Tile(2423, 3076, 1), shape = ObjectShape.WALL_STRAIGHT, rotation = 0)
        player.tele(Tile(2423, 3076, 1))
        player.objectOption(west, "Pass")
        tick(3)
        assertEquals(Tile(2422, 3076, 1), player.tile)

        val north = createObject("castle_wars_saradomin_spawn_door", Tile(2426, 3080, 1), shape = ObjectShape.WALL_STRAIGHT, rotation = 1)
        player.tele(Tile(2426, 3080, 1))
        tick()
        player.objectOption(north, "Pass")
        tick(3)
        assertEquals(Tile(2426, 3081, 1), player.tile)
    }

    @Test
    fun `Decorative armour sets boost damage against players and structures`() {
        val players = startGame()
        val player = players.getValue("saradomin").first()
        val enemy = players.getValue("zamorak").first()
        val barricade = createNPC("castle_wars_barricade_zamorak", Tile(2400, 3100))
        fun wear(tier: String) {
            player.equipment.set(EquipSlot.Chest.index, "${tier}_decorative_platebody")
            player.equipment.set(EquipSlot.Legs.index, "${tier}_decorative_platelegs")
            player.equipment.set(EquipSlot.Shield.index, "${tier}_decorative_shield")
        }

        assertEquals(0, CastleWars.decorativeDamageBonus(player, enemy))
        wear("basic")
        assertEquals(10, CastleWars.decorativeDamageBonus(player, enemy))
        assertEquals(0, CastleWars.decorativeDamageBonus(player, barricade))
        wear("detailed")
        assertEquals(15, CastleWars.decorativeDamageBonus(player, enemy))
        assertEquals(10, CastleWars.decorativeDamageBonus(player, barricade))
        assertFalse(CastleWars.catapultImmune(player))
        wear("intricate")
        assertEquals(20, CastleWars.decorativeDamageBonus(player, enemy))
        assertTrue(CastleWars.catapultImmune(player))
        wear("profound")
        assertEquals(25, CastleWars.decorativeDamageBonus(player, enemy))
        assertTrue(CastleWars.catapultImmune(player))
        player.equipment.set(EquipSlot.Shield.index, "")
        assertEquals(0, CastleWars.decorativeDamageBonus(player, enemy))
    }

    private fun endGame() {
        lanthus["castle_wars_timer"] = 19
        tickIf { lanthus["castle_wars_game_active", false] }
        tick()
    }

    private data class Door(val team: String, val outside: Tile, val doors: List<Tile>, val inside: Tile)

    private companion object {
        private val saradominCatapultTiles = listOf(Tile(2414, 3091), Tile(2415, 3091), Tile(2412, 3089), Tile(2412, 3088))
        private val zamorakCatapultTiles = listOf(Tile(2387, 3118), Tile(2387, 3119), Tile(2385, 3116), Tile(2384, 3116))
        private const val PLAYER_HINT = 7
        private const val TILE_HINT = 1
    }

    private fun lobbyTile(team: String) = if (team == "saradomin") Tile(2440, 3096) else Tile(2440, 3083)

    /**
     * Zamorak takes the saradomin flag from its stand and drops it at [tile], returns the carrier and a saradomin player
     */
    private fun dropOwnFlag(tile: Tile = Tile(2400, 3100)): Pair<Player, Player> {
        val players = startGame()
        val carrier = players.getValue("zamorak").first()
        val saradomin = players.getValue("saradomin").first()
        val stand = createObject("castle_wars_saradomin_banner_stand", Tile(2429, 3074, 3))
        carrier.tele(Tile(2428, 3074, 3))
        tick()
        carrier.objectOption(stand, "Capture")
        tick(2)
        carrier.tele(tile)
        tick()
        CastleWarsFlag.dropFlag(carrier)
        assertEquals("dropped", lanthus["castle_wars_saradomin_flag", "safe"])
        return carrier to saradomin
    }

    private fun dieWithFlag(player: Player, flag: String, tile: Tile) {
        player.equipment.set(EquipSlot.Weapon.index, "${flag}_flag")
        takeFlagCarrier(flag, player)
        player.tele(tile)
        tick()
        player.levels.drain(Skill.Constitution, 1000)
        tick(10)
    }

    private fun takeFlagCarrier(enemy: String, player: Player) {
        lanthus["castle_wars_${enemy}_flag_carrier"] = player
        lanthus["castle_wars_${enemy}_flag"] = "taken"
    }

    private fun takeEnemyFlag(player: Player) {
        createObject("castle_wars_zamorak_banner_stand", Tile(2370, 3133, 3))
        assertTrue(CastleWarsFlag.takeFlag(player, "zamorak"))
    }

    private fun join(team: String, setup: (Player) -> Unit = {}): Player {
        val player = createPlayer(lobby, setup = setup)
        player.open(player.interfaces.gameFrame)
        val portal = createObject("${team}_portal_castle_wars", lobby.addX(1))
        player.objectOption(portal, "Enter")
        tick(3)
        return player
    }

    private fun assertBraceMessage(brace: String, charges: String) {
        val wearer = join("saradomin") { it.equipment.set(EquipSlot.Hands.index, brace) }
        join("zamorak")
        join("saradomin")
        join("zamorak")

        tick(501)

        assertTrue(wearer["castle_wars_brace", false])
        assertTrue(wearer["messages", emptyList<String>()].any { it.startsWith("Your Castle Wars bracelet has $charges left") })
    }

    private fun startGame(): Map<String, List<Player>> {
        val saradomin = mutableListOf<Player>()
        val zamorak = mutableListOf<Player>()
        repeat(2) {
            saradomin.add(join("saradomin"))
            zamorak.add(join("zamorak"))
        }
        tick(501)
        return mapOf("saradomin" to saradomin, "zamorak" to zamorak)
    }

    private fun list(name: String): List<Player> = lanthus.get<MutableList<Player>>(name) ?: emptyList()

    private fun assertTeam(player: Player, team: String) {
        assertEquals(team, player.get<String>("castle_wars_team"))
        assertEquals("${team}_cloak_castle_wars", player.equipped(EquipSlot.Cape).id)
        assertEquals("${team}_team_hood", player.equipped(EquipSlot.Hat).id)
    }

    private fun assertRemoved(player: Player) {
        assertNull(player.get<String>("castle_wars_team"))
        assertTrue(player.equipped(EquipSlot.Cape).isEmpty())
        assertTrue(player.equipped(EquipSlot.Hat).isEmpty())
        assertEquals(-1, player.options.indexOf("Attack"))
        for (name in listOf("saradomin_waiting", "saradomin_playing", "zamorak_waiting", "zamorak_playing")) {
            assertFalse(player in list(name), "Still in $name")
        }
    }
}

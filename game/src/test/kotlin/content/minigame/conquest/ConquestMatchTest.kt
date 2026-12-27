package content.minigame.conquest

import FakeRandom
import WorldTest
import containsMessage
import content.minigame.conquest.ConquestBoard.Companion.boardTile
import content.minigame.conquest.ConquestBoard.Companion.obstacles
import content.minigame.conquest.ConquestBoard.Companion.spawnTroop
import content.minigame.conquest.ConquestBoard.Companion.troops
import content.minigame.conquest.ConquestRecruitment.Companion.defaultSquad
import interfaceOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import playerOption
import walk
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom

class ConquestMatchTest : WorldTest() {

    @Test
    fun `Challenge a player and agree the turn time`() {
        val (challenger, target) = chamber()

        challenger.playerOption(target, "Challenge")
        tick()
        assertTrue(challenger.hasOpen("conquest_challenge_type"))
        challenger.interfaceOption("conquest_challenge_type", "challenge", "Challenge")
        assertTrue(challenger.containsMessage("Challenging target."))
        assertTrue(target.containsMessage("challenger has challenged you to a regular Conquest."))

        target.playerOption(challenger, "Challenge")
        tick()
        assertTrue(challenger.hasOpen("conquest_options"))
        assertTrue(target.hasOpen("conquest_options"))

        target.interfaceOption("conquest_options", "time_3", "2:00")
        assertEquals(3, challenger["conquest_turn_time", 0])

        challenger.interfaceOption("conquest_options", "accept", "Accept")
        assertTrue(challenger.hasOpen("conquest_options"))
        target.interfaceOption("conquest_options", "accept", "Accept")
        assertTrue(challenger.hasOpen("conquest_options_confirm"))
        assertTrue(target.hasOpen("conquest_options_confirm"))

        challenger.interfaceOption("conquest_options_confirm", "accept", "Accept")
        target.interfaceOption("conquest_options_confirm", "accept", "Accept")
        assertTrue(target.containsMessage("Loading - please wait."))
        tick(6)

        assertTrue(challenger.contains("conquest_battle"))
        assertTrue(target.contains("conquest_battle"))
        assertEquals(challenger.tile, target.tile)
        assertEquals("dark", challenger["conquest_team", "dark"])
        assertEquals("light", target["conquest_team", "dark"])
        assertEquals(200, challenger["conquest_turn_ticks", 0])
        assertTrue(target["conquest_turn_time_remaining", 0] in 190..200)
        assertEquals(10, challenger.troops("dark").size)
        assertEquals(10, challenger.troops("light").size)
        assertTrue(target.containsMessage("You will be playing as the light squad."))
        assertTrue(target.containsMessage("Your opponent will be taking the first turn."))
        // Only the player taking their turn sees highlighted squares
        assertTrue(challenger["conquest_my_turn", false])
        assertFalse(target["conquest_my_turn", false])
    }

    @Test
    fun `Declining a challenge closes both screens`() {
        val (challenger, target) = challenge(staked = false)

        target.interfaceOption("conquest_options", "decline", "Decline")

        assertNull(challenger.conquestMatch)
        assertNull(target.conquestMatch)
        assertFalse(challenger.hasOpen("conquest_options"))
        assertTrue(challenger.containsMessage("Your opponent has declined the Conquest."))
    }

    @Test
    fun `Players can't be challenged without a squad in formation`() {
        val (challenger, target) = chamber()
        challenger["conquest_position_1"] = 0

        challenger.playerOption(target, "Challenge")
        tick()

        assertFalse(challenger.hasOpen("conquest_challenge_type"))
        assertTrue(challenger.containsMessage("You need to place all of your troops in a formation"))
    }

    @Test
    fun `Command points are awarded from the second turn`() {
        val (dark, light) = battle()
        assertEquals(0, dark["conquest_command_points", 0])

        dark.interfaceOption("conquest_turn_options", "end_turn", "End Turn")
        tick()
        assertEquals("light", light["conquest_current_team", "dark"])
        assertEquals(25, light["conquest_command_points", 0])
        assertEquals(0, dark["conquest_command_points", 0])
        assertTrue(light["conquest_my_turn", false])
        assertFalse(dark["conquest_my_turn", false])

        light.interfaceOption("conquest_turn_options", "end_turn", "End Turn")
        tick()
        assertEquals(25, dark["conquest_command_points", 0])
        assertEquals(25, light["conquest_command_points", 0])
    }

    @Test
    fun `Players can only act on their own turn`() {
        val (dark, light) = battle()
        val scout = place(dark, "conq_scout_light", 2668, 9055)

        light.npcOption(scout, "Select")
        tick(2)

        assertEquals(-1, light["conquest_selected", -1])
        assertTrue(light.containsMessage("You cannot select a troop during your opponent's turn."))
    }

    @Test
    fun `Running out of time passes the turn`() {
        val (dark, light) = battle()
        dark["conquest_turn_time_remaining"] = 2

        tick(3)

        assertEquals("light", dark["conquest_current_team", "dark"])
        assertEquals("light", light["conquest_current_team", "dark"])
        assertTrue(dark.containsMessage("You have run out of time for this turn."))
        assertEquals(100, light["conquest_turn_time_remaining", 0] + 1)
    }

    @Test
    fun `Winning awards commendations and ranking`() {
        val (dark, light) = battle()
        for (player in listOf(dark, light)) {
            player["conquest_actions"] = 11
            player["conquest_turn"] = 30
        }
        val knight = place(dark, "conq_knight_dark", 2668, 9045)
        val last = place(dark, "conq_scout_light", 2668, 9046)

        dark.npcOption(knight, "Select")
        tick()
        dark.npcOption(last, "Attack")
        tick(10)

        assertTrue(dark.containsMessage("The enemy Scout has been defeated; you are awarded 25 Command points!"))
        assertTrue(light.containsMessage("Your Scout has been defeated."))
        assertTrue(light.containsMessage("The dark squad was victorious!"))
        assertTrue(dark.containsMessage("You are awarded 10 Commendations for your participation in this Conquest!"))
        assertEquals(10, dark["commendations", 0])
        assertEquals(10, light["commendations", 0])
        assertEquals(1025, dark["conquest_ranking", 1000])
        assertEquals(975, light["conquest_ranking", 1000])
        assertTrue(dark.containsMessage("Your Conquest ranking has increased by 25. It is now 1025."))
        assertTrue(light.containsMessage("Your Conquest ranking has decreased by 25. It is now 975."))
        tick(10)
        assertEquals(Tile(2630, 9051), dark.tile)
        assertEquals(Tile(2630, 9051), light.tile)
        assertNull(dark.conquestMatch)
        assertFalse(light.appearance.hidden)
    }

    @Test
    fun `Short games aren't rewarded`() {
        val (dark, light) = battle()

        dark.interfaceOption("conquest_diplomacy", "resign", "Resign")
        dark.interfaceOption("conquest_diplomacy", "confirm_yes", "Yes")

        assertTrue(light.containsMessage("The dark squad resigned from the Conquest."))
        assertEquals(0, light["commendations", 0])
        assertEquals(1000, light["conquest_ranking", 1000])
        assertEquals(1000, dark["conquest_ranking", 1000])
    }

    @Test
    fun `An accepted truce ends in a draw`() {
        val (dark, light) = battle()

        dark.interfaceOption("conquest_diplomacy", "offer_truce", "Offer Truce")
        assertTrue(dark.containsMessage("Truce offer sent."))
        assertTrue(light.hasOpen("conquest_truce_offer"))
        light.interfaceOption("conquest_truce_offer", "accept", "Accept")

        assertFalse(dark.contains("conquest_battle"))
        assertFalse(light.contains("conquest_battle"))
        assertTrue(dark.containsMessage("The Conquest has ended in a draw."))
    }

    @Test
    fun `Truce offers can be ignored`() {
        val (dark, light) = battle()
        light.interfaceOption("conquest_diplomacy", "ignore_truce", "Toggle")

        dark.interfaceOption("conquest_diplomacy", "offer_truce", "Offer Truce")

        assertFalse(light.hasOpen("conquest_truce_offer"))
    }

    @Test
    fun `Victory can be taken from an opponent who logs out`() {
        val (dark, light) = battle()
        light["conquest_command_points"] = 75
        dark["conquest_actions"] = 11

        Despawn.player(light)

        assertTrue(dark.hasOpen("conquest_opponent_logged_out"))
        assertEquals("target", dark.conquestMatch?.absent)
        assertEquals(75, dark["conquest_bot_command_points", 0])
        tick(5)
        assertEquals(5, dark["conquest_opponent_logout_ticks", 0])

        dark.interfaceOption("conquest_opponent_logged_out", "take_victory", "Take Victory")

        assertFalse(dark.contains("conquest_battle"))
        assertTrue(dark.containsMessage("The dark squad was victorious!"))
        assertEquals(0, dark["commendations", 0])
        // The absent player's loss can't be recorded, so neither is the win
        assertEquals(1000, dark["conquest_ranking", 1000])
    }

    @Test
    fun `A player who logs back in returns to the battle`() {
        val (dark, light) = battle()
        dark.interfaceOption("conquest_turn_options", "end_turn", "End Turn")
        tick()
        light["conquest_command_points"] = 75
        light["conquest_cooldown_charge"] = 3
        val turn: Int = dark["conquest_turn", 0]

        Despawn.player(light)
        Players.remove(light)
        tick()
        assertTrue(dark.hasOpen("conquest_opponent_logged_out"))

        val returned = createPlayer(Tile(2630, 9051), "target")
        tick(6)

        assertNull(dark.conquestMatch!!.absent)
        assertFalse(dark.hasOpen("conquest_opponent_logged_out"))
        assertTrue(returned.contains("conquest_battle"))
        assertEquals(dark.tile, returned.tile)
        assertTrue(returned.appearance.hidden)
        assertEquals("light", returned["conquest_team", "dark"])
        assertEquals("light", returned["conquest_current_team", "dark"])
        assertTrue(returned["conquest_my_turn", false])
        assertEquals(turn, returned["conquest_turn", 0])
        // Their turn carries on where it was, without a second helping of Command points
        assertEquals(75, returned["conquest_command_points", 0])
        assertEquals(3, returned["conquest_cooldown_charge", 0])
        assertEquals(0, dark["conquest_bot_command_points", 0])
        assertEquals(dark.obstacles(), returned.obstacles())
        // One clock between them
        assertEquals(1, listOf(dark, returned).count { it.softTimers.contains("conquest_turn") })
        assertEquals(dark["conquest_turn_time_remaining", 0], returned["conquest_turn_time_remaining", 0])

        returned.interfaceOption("conquest_turn_options", "end_turn", "End Turn")
        tick()
        assertEquals("dark", dark["conquest_current_team", "dark"])
        assertEquals(75, returned["conquest_command_points", 0])
        assertEquals(25, dark["conquest_command_points", 0])
    }

    @Test
    fun `Truce offers to a logged out opponent aren't answered`() {
        val (dark, light) = battle()
        Despawn.player(light)

        dark.interfaceOption("conquest_diplomacy", "offer_truce", "Offer Truce")

        assertTrue(dark.containsMessage("Truce offer sent."))
        assertFalse(dark.containsMessage("declined"))
    }

    @Test
    fun `Selecting a troop shows both players the movement phase`() {
        val (dark, light) = battle()
        val scout = place(dark, "conq_scout_dark", 2668, 9045)

        dark.npcOption(scout, "Select")
        tick()

        assertEquals("movement", light["conquest_phase", "selection"])
    }

    @Test
    fun `Logging out mid-move frees the other player`() {
        val (dark, light) = battle()
        val scout = place(dark, "conq_scout_dark", 2668, 9045)
        place(dark, "conq_scout_light", 2668, 9060)
        dark.npcOption(scout, "Select")
        tick()
        dark.walk(dark.boardTile(2668, 9048))
        tick()
        assertTrue(light["conquest_busy", false])

        Despawn.player(dark)

        assertFalse(light["conquest_busy", false])
    }

    @Test
    fun `An open interface doesn't hold up a move`() {
        val (dark, light) = battle()
        val scout = place(dark, "conq_scout_dark", 2668, 9045)
        place(dark, "conq_scout_light", 2668, 9060)
        dark.npcOption(scout, "Select")
        tick()
        dark.walk(dark.boardTile(2668, 9048))
        tick()
        dark.open("conquest_rewards")

        tick(6)

        assertFalse(light["conquest_busy", false])
        assertEquals("combat", light["conquest_phase", "selection"])
    }

    @Test
    fun `Obstacles block both players`() {
        val (dark, light) = battle()

        assertTrue(dark.obstacles().isNotEmpty())
        assertEquals(dark.obstacles(), light.obstacles())
    }

    @Test
    fun `The shortest turn time is thirty seconds`() {
        val (challenger, target) = challenge(staked = false)
        target.interfaceOption("conquest_options", "time_0", "0:30")
        for (screen in listOf("conquest_options", "conquest_options_confirm")) {
            challenger.interfaceOption(screen, "accept", "Accept")
            target.interfaceOption(screen, "accept", "Accept")
        }
        tick(6)

        assertEquals(50, challenger["conquest_turn_ticks", 0])
        assertEquals(50, target["conquest_turn_ticks", 0])
    }

    @Test
    fun `Logging out whilst loading calls the Conquest off`() {
        val (challenger, target) = chamber()
        target.inventory.add("coins", 1000)
        challenge(challenger, target, staked = true)
        target.interfaceOption("duel2_side", "offer", "Stake-All", item = Item("coins"), slot = 0)
        for (screen in listOf("conquest_stake_options", "conquest_stake_confirm")) {
            challenger.interfaceOption(screen, "accept", "Accept")
            target.interfaceOption(screen, "accept", "Accept")
        }

        Despawn.player(target)
        tick(8)

        assertFalse(challenger.contains("conquest_battle"))
        assertNull(challenger.conquestMatch)
        assertEquals(1000, target.inventory.count("coins"))
        assertEquals(0, challenger.inventory.count("coins"))
        assertTrue(target.conquestStake.isEmpty())
    }

    @Test
    fun `Stakes are limited and go to the winner`() {
        val (challenger, target) = chamber()
        challenger.inventory.add("coins", 300_000)
        target.inventory.add("coins", 1000)
        challenge(challenger, target, staked = true)
        assertTrue(challenger.hasOpen("conquest_stake_options"))
        assertTrue(challenger.hasOpen("duel2_side"))

        challenger.interfaceOption("duel2_side", "offer", "Stake-All", item = Item("coins"), slot = 0)
        target.interfaceOption("duel2_side", "offer", "Stake-All", item = Item("coins"), slot = 0)
        assertEquals(240_000, challenger.conquestStake.count("coins"))
        assertEquals(60_000, challenger.inventory.count("coins"))
        assertEquals(240_000, target.otherConquestStake.count("coins"))
        assertEquals(1000, target.conquestStake.count("coins"))

        challenger.interfaceOption("conquest_stake_options", "offer", "Remove X", optionIndex = 2, item = Item("coins"), slot = 0)
        assertEquals(239_990, challenger.conquestStake.count("coins"))

        for (screen in listOf("conquest_stake_options", "conquest_stake_confirm")) {
            challenger.interfaceOption(screen, "accept", "Accept")
            target.interfaceOption(screen, "accept", "Accept")
        }
        tick(6)
        assertTrue(target.contains("conquest_battle"))

        // Logging out of a staked Conquest forfeits it
        Despawn.player(target)

        assertFalse(challenger.contains("conquest_battle"))
        assertEquals(60_010 + 239_990 + 1000, challenger.inventory.count("coins"))
        assertTrue(challenger.conquestStake.isEmpty())
        assertTrue(target.conquestStake.isEmpty())
        assertEquals(0, target.inventory.count("coins"))
    }

    @Test
    fun `Declining a staked challenge returns the stake`() {
        val (challenger, target) = chamber()
        challenger.inventory.add("coins", 500)
        challenge(challenger, target, staked = true)
        challenger.interfaceOption("duel2_side", "offer", "Stake-All", item = Item("coins"), slot = 0)
        assertEquals(0, challenger.inventory.count("coins"))

        target.interfaceOption("conquest_stake_options", "decline", "Decline")

        assertEquals(500, challenger.inventory.count("coins"))
        assertFalse(challenger.hasOpen("duel2_side"))
    }

    @Test
    fun `Auto-matching pairs waiting players`() {
        val first = commander("first", Tile(2646, 2673))
        val second = commander("second", Tile(2646, 2673))
        first.tele(Tile(2645, 9060))
        second.tele(Tile(2647, 9060))
        tick(12)

        assertTrue(first.contains("conquest_battle"))
        assertTrue(second.contains("conquest_battle"))
        assertNotEquals(first["conquest_team", "dark"], second["conquest_team", "dark"])
        // Always a minute a turn
        assertEquals(100, first["conquest_turn_ticks", 0])
        assertTrue(first.conquestMatch!!.autoMatched)
    }

    @Test
    fun `Auto-matching ignores players who aren't ready`() {
        val first = commander("first", Tile(2646, 2673))
        val second = commander("second", Tile(2646, 2673))
        second["conquest_position_1"] = 0
        first.tele(Tile(2645, 9060))
        tick(4)
        second.tele(Tile(2647, 9060))
        tick(3)

        assertFalse(first.contains("conquest_battle"))
        assertNull(second.conquestMatch)
    }

    @Test
    fun `Auto-matching alone ends up against the bot`() {
        val player = commander("player", Tile(2646, 2673))
        player.tele(Tile(2645, 9060))
        tick(20)
        assertFalse(player.contains("conquest_battle"))

        tick(100)

        assertTrue(player.contains("conquest_battle"))
        assertNull(player.conquestMatch)
        assertEquals(10, player.troops("light").size)
    }

    @Test
    fun `Bot battles award commendations but not ranking`() {
        val player = commander("player", Tile(2646, 2673))
        player.tele(Tile(2645, 9060))
        tick(125)
        player["conquest_actions"] = 11
        player["conquest_turn"] = 60
        for (troop in player.troops(if (player["conquest_team", "dark"] == "dark") "light" else "dark")) {
            NPCs.remove(troop)
        }
        val own: String = player["conquest_team", "dark"]
        val attacker = player.troops(own).first()
        val last = place(player, "conq_scout_${if (own == "dark") "light" else "dark"}", attacker.tile.x - player.troops().first().tile.x + attacker.tile.x, attacker.tile.y, raw = true)
        last["conquest_health"] = 1

        player.npcOption(attacker, "Select")
        tick()
        player.npcOption(last, "Attack")
        tick(10)

        assertFalse(player.contains("conquest_battle"))
        assertEquals(20, player["commendations", 0])
        assertEquals(1000, player["conquest_ranking", 1000])
    }

    /**
     * Two players able to start a Conquest stood in the challenge chamber
     */
    private fun chamber(): Pair<Player, Player> {
        val challenger = commander("challenger", Tile(2646, 2673))
        val target = commander("target", Tile(2646, 2673))
        challenger.tele(Tile(2645, 9040))
        target.tele(Tile(2646, 9040))
        tick(2)
        return challenger to target
    }

    private fun challenge(staked: Boolean): Pair<Player, Player> {
        val (challenger, target) = chamber()
        challenge(challenger, target, staked)
        return challenger to target
    }

    private fun challenge(challenger: Player, target: Player, staked: Boolean) {
        challenger.playerOption(target, "Challenge")
        tick()
        if (staked) {
            challenger.interfaceOption("conquest_challenge_type", "staked", "Staked Conquest")
        }
        challenger.interfaceOption("conquest_challenge_type", "challenge", "Challenge")
        target.playerOption(challenger, "Challenge")
        tick()
    }

    /**
     * A battle between two players with an empty board, the challenger commands the dark squad and goes first
     */
    private fun battle(): Pair<Player, Player> {
        val (challenger, target) = challenge(staked = false)
        for (screen in listOf("conquest_options", "conquest_options_confirm")) {
            challenger.interfaceOption(screen, "accept", "Accept")
            target.interfaceOption(screen, "accept", "Accept")
        }
        tick(6)
        assertTrue(target.contains("conquest_battle"))
        for (troop in challenger.troops()) {
            NPCs.remove(troop)
        }
        return challenger to target
    }

    private fun commander(name: String, tile: Tile): Player {
        setRandom(object : FakeRandom() {
            override fun nextBoolean() = true
        })
        val player = createPlayer(tile, name)
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Constitution)) {
            player.experience.set(skill, Level.experience(skill, 50))
        }
        player.defaultSquad()
        return player
    }

    private fun place(player: Player, id: String, x: Int, y: Int, raw: Boolean = false): NPC {
        val side = if (id.endsWith("_dark")) "dark" else "light"
        if (!raw) {
            return player.spawnTroop(id, x, y, side)
        }
        val troop = NPCs.add(id, Tile(x, y, player.tile.level))
        troop["conquest_side"] = side
        troop["conquest_health"] = 100
        troop["conquest_max_health"] = 100
        troop["conquest_damage"] = 100
        troop["conquest_movement"] = 6
        return troop
    }
}

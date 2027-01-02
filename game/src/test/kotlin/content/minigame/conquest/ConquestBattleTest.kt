package content.minigame.conquest

import FakeRandom
import WorldTest
import containsMessage
import content.minigame.conquest.ConquestBoard.Companion.boardTile
import content.minigame.conquest.ConquestBoard.Companion.damageTroop
import content.minigame.conquest.ConquestBoard.Companion.spawnTroop
import content.minigame.conquest.ConquestBoard.Companion.troops
import content.minigame.conquest.ConquestRecruitment.Companion.defaultSquad
import interfaceOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import walk
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.command.Commands
import world.gregs.voidps.engine.client.instruction.handle.interactOn
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.PlayerRights
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.rights
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom

class ConquestBattleTest : WorldTest() {

    @Test
    fun `Start a battle against a bot`() {
        val player = commander("player")
        player.rights = PlayerRights.Admin

        Script.launch { Commands.call(player, "conquest") }
        tick(6)

        assertTrue(player.contains("conquest_battle"))
        assertEquals("dark", player["conquest_team", "dark"])
        assertEquals("dark", currentTeam(player))
        assertEquals("selection", phase(player))
        assertTrue(player.hasOpen("conquest_turn_options"))
        assertTrue(player.hasOpen("conquest_troop_details"))
        assertTrue(player.hasOpen("conquest_commands"))
        assertTrue(player.hasOpen("conquest_diplomacy"))
        assertTrue(player.appearance.hidden)
        assertEquals(10, player.troops("dark").size)
        assertEquals(10, player.troops("light").size)
        assertEquals(2, player.troops("dark").count { it.id == "conq_champion_dark" })
        assertEquals(2, player.troops("dark").count { it.id == "conq_archer_dark" })
        // The formation board's top row is the front row facing the opponent
        assertTrue(player.troops("dark").any { it.id == "conq_scout_dark" && it.tile == player.boardTile(2663, 9043) })
        assertTrue(player.troops("dark").any { it.id == "conq_champion_dark" && it.tile == player.boardTile(2671, 9042) })
        // The opponent's formation is mirrored from the north
        assertTrue(player.troops("light").any { it.id == "conq_scout_light" && it.tile == player.boardTile(2674, 9058) })
        assertTrue(player.troops("light").any { it.id == "conq_champion_light" && it.tile == player.boardTile(2666, 9059) })
        assertEquals("battle_cry", player["conquest_command_1", ""])
        assertEquals("battle_cry", player["conquest_bot_command_1", ""])
        // Nobody is awarded Command points on the first turn
        assertEquals(0, player["conquest_command_points", 0])
        assertEquals(0, player["conquest_bot_command_points", 0])
        assertTrue(player.containsMessage("You will be playing as the dark squad."))
        assertTrue(player.containsMessage("You will be taking the first turn."))
    }

    @Test
    fun `Select a troop and move it`() {
        val player = startBattle()
        val scout = place(player, "conq_scout_dark", 2668, 9045)
        place(player, "conq_scout_light", 2668, 9060)

        player.npcOption(scout, "Select")
        tick()
        assertEquals(scout.index, player["conquest_selected", -1])
        assertEquals("movement", phase(player))

        player.walk(player.boardTile(2670, 9047))
        tick(6)

        assertEquals(player.boardTile(2670, 9047), scout.tile)
        assertEquals("combat", phase(player))
        assertEquals(0, scout["conquest_movement", -1])
    }

    @Test
    fun `The commander stays put when ordering troops at the edges of the board`() {
        val player = startBattle()
        val origin = player.tile
        val scout = place(player, "conq_scout_dark", 2659, 9041)
        val enemy = place(player, "conq_scout_light", 2678, 9060)

        player.npcOption(scout, "Select")
        tick(3)
        assertEquals(scout.index, player["conquest_selected", -1])
        player.npcOption(enemy, "Details")
        tick(3)
        assertEquals(enemy.index, player["conquest_details", -1])

        assertEquals(origin, player.tile)
    }

    @Test
    fun `Troops can't move out of reach`() {
        val player = startBattle()
        val scout = place(player, "conq_scout_dark", 2668, 9045)
        place(player, "conq_scout_light", 2668, 9060)

        player.npcOption(scout, "Select")
        tick()
        player.walk(player.boardTile(2668, 9055))
        tick(3)

        assertEquals(player.boardTile(2668, 9045), scout.tile)
        assertEquals("movement", phase(player))
        assertTrue(player.containsMessage("That location is outside of your troop's remaining movement range."))
    }

    @Test
    fun `Attack deals damage and a surviving defender counterattacks`() {
        val player = startBattle()
        val attacker = place(player, "conq_champion_dark", 2668, 9045)
        val defender = place(player, "conq_champion_light", 2668, 9046)
        place(player, "conq_scout_light", 2668, 9060)

        player.npcOption(attacker, "Select")
        tick()
        player.npcOption(defender, "Attack")
        tick(12)

        assertEquals(100, defender["conquest_health", 0])
        assertEquals(100, attacker["conquest_health", 0])
        assertEquals("rally", phase(player))
        assertEquals(0, attacker["conquest_movement", -1])
    }

    @Test
    fun `Attacks out of range are refused`() {
        val player = startBattle()
        val attacker = place(player, "conq_champion_dark", 2668, 9045)
        val defender = place(player, "conq_champion_light", 2668, 9050)

        player.npcOption(attacker, "Select")
        tick()
        player.npcOption(defender, "Attack")
        tick(5)

        assertEquals(500, defender["conquest_health", 0])
        assertTrue(player.containsMessage("This enemy troop is outside of your troop's attack range."))
    }

    @Test
    fun `Defeating a troop awards command points equal to its cost`() {
        val player = startBattle()
        val attacker = place(player, "conq_knight_dark", 2668, 9045)
        val defender = place(player, "conq_scout_light", 2668, 9046)
        place(player, "conq_scout_light", 2668, 9060)
        val points = player["conquest_command_points", 0]

        player.npcOption(attacker, "Select")
        tick()
        player.npcOption(defender, "Attack")
        tick(10)

        assertEquals(0, defender["conquest_health", -1])
        assertEquals(points + 25, player["conquest_command_points", 0])
        assertEquals(300, attacker["conquest_health", 0])
    }

    @Test
    fun `Battle Cry boosts damage and health`() {
        val player = startBattle()
        val knight = place(player, "conq_knight_dark", 2668, 9045)
        place(player, "conq_scout_light", 2668, 9060)
        player["conquest_command_points"] = 200
        val before = player["conquest_command_points", 0]

        player.interactOn(knight, "conquest_commands", "command_1")
        tick(3)

        assertEquals(500, knight["conquest_damage", 0])
        assertEquals(500, knight["conquest_health", 0])
        assertTrue(knight["conquest_battle_cry", false])
        assertEquals(before - 75, player["conquest_command_points", 0])
        assertEquals(5, player["conquest_cooldown_battle_cry", 0])
    }

    @Test
    fun `Health bars include Battle Cry's extra health`() {
        val player = startBattle()
        val archer = place(player, "conq_archer_dark", 2668, 9045)
        place(player, "conq_scout_light", 2668, 9060)
        player["conquest_command_points"] = 200

        player.interactOn(archer, "conquest_commands", "command_1")
        tick(3)
        assertEquals(300, archer["conquest_max_health", 0])

        archer.damageTroop(100)

        assertEquals(200, archer["conquest_health", 0])
        // Two thirds of the bar out of 255 rather than none of it
        assertEquals(170, archer.visuals.hits.splats.first()!!.percentage)
    }

    @Test
    fun `Commands can't be cast without enough points or whilst cooling down`() {
        val player = startBattle()
        val knight = place(player, "conq_knight_dark", 2668, 9045)
        place(player, "conq_scout_light", 2668, 9060)
        player["conquest_command_points"] = 50

        player.interactOn(knight, "conquest_commands", "command_1")
        tick(2)

        assertFalse(knight["conquest_battle_cry", false])
        assertTrue(player.containsMessage("You don't have enough Command points to use that Command."))

        player["conquest_command_points"] = 500
        player["conquest_cooldown_battle_cry"] = 2
        player.interactOn(knight, "conquest_commands", "command_1")
        tick(2)

        assertFalse(knight["conquest_battle_cry", false])
        assertEquals(500, player["conquest_command_points", 0])
    }

    @Test
    fun `Only commands in the player's slots can be cast`() {
        val player = startBattle()
        val knight = place(player, "conq_knight_dark", 2668, 9045)
        place(player, "conq_scout_light", 2668, 9060)
        player["conquest_command_points"] = 500
        player["conquest_command_2"] = "none"

        player.interactOn(knight, "conquest_commands", "command_2")
        tick(2)

        assertFalse(knight["conquest_charge", false])
        assertEquals(500, player["conquest_command_points", 0])
    }

    @Test
    fun `Bombard damages an enemy and awards no points for a kill`() {
        val player = startBattle()
        val scout = place(player, "conq_scout_light", 2668, 9055)
        val footman = place(player, "conq_footman_light", 2668, 9056)
        place(player, "conq_scout_dark", 2668, 9045)
        player["conquest_command_1"] = "bombard"
        player["conquest_command_points"] = 500

        player.interactOn(footman, "conquest_commands", "command_1")
        tick(2)
        assertEquals(200, footman["conquest_health", 0])
        assertEquals(300, player["conquest_command_points", 0])
        assertEquals(2, player["conquest_cooldown_bombard", 0])

        player["conquest_cooldown_bombard"] = 0
        player.interactOn(scout, "conquest_commands", "command_1")
        tick(3)

        assertEquals(0, scout["conquest_health", -1])
        assertEquals(100, player["conquest_command_points", 0])
    }

    @Test
    fun `Chastised troops can't be selected`() {
        val player = startBattle()
        val scout = place(player, "conq_scout_light", 2668, 9055)
        val dark = place(player, "conq_scout_dark", 2668, 9045)
        player["conquest_command_1"] = "chastise"
        player["conquest_command_points"] = 500

        player.interactOn(scout, "conquest_commands", "command_1")
        tick(2)
        assertTrue(scout["conquest_chastised", false])

        dark["conquest_chastised"] = true
        player.npcOption(dark, "Select")
        tick(2)

        assertEquals(-1, player["conquest_selected", -1])
        assertEquals("selection", phase(player))
        assertTrue(player.containsMessage("That troop has been chastised and can't act this turn."))
    }

    @Test
    fun `Shield Wall caps damage at 100`() {
        val player = startBattle()
        val knight = place(player, "conq_knight_dark", 2668, 9045)
        place(player, "conq_scout_light", 2668, 9060)
        player["conquest_command_1"] = "shield_wall"
        player["conquest_command_points"] = 500

        player.interactOn(knight, "conquest_commands", "command_1")
        tick(2)
        assertTrue(knight["conquest_shield_wall", false])
        knight.damageTroop(400)

        assertEquals(200, knight["conquest_health", 0])
    }

    @Test
    fun `Charge doubles movement`() {
        val player = startBattle()
        val knight = place(player, "conq_knight_dark", 2668, 9045)
        place(player, "conq_scout_light", 2668, 9060)
        player["conquest_command_1"] = "charge"
        player["conquest_command_points"] = 500

        player.interactOn(knight, "conquest_commands", "command_1")
        tick(2)

        assertTrue(knight["conquest_charge", false])
        assertEquals(8, knight["conquest_movement", 0])
    }

    @Test
    fun `Charging the selected troop extends its movement squares`() {
        val player = startBattle()
        val knight = place(player, "conq_knight_dark", 2668, 9045)
        place(player, "conq_scout_light", 2668, 9060)
        player["conquest_command_1"] = "charge"
        player["conquest_command_points"] = 500
        player.npcOption(knight, "Select")
        tick()
        assertFalse(floor(player, 2668, 9053).endsWith("_blue"))

        player.interactOn(knight, "conquest_commands", "command_1")
        tick(2)

        assertTrue(floor(player, 2668, 9053).endsWith("_blue"))
    }

    @Test
    fun `Regenerate restores health`() {
        val player = startBattle()
        val knight = place(player, "conq_knight_dark", 2668, 9045)
        place(player, "conq_scout_light", 2668, 9060)
        knight["conquest_health"] = 100
        player["conquest_command_1"] = "regenerate"
        player["conquest_command_points"] = 500

        player.interactOn(knight, "conquest_commands", "command_1")
        tick(2)

        assertEquals(300, knight["conquest_health", 0])
        assertEquals(350, player["conquest_command_points", 0])
        assertEquals(4, player["conquest_cooldown_regenerate", 0])
    }

    @Test
    fun `Winds of Fate resets a cooling down command`() {
        val player = startBattle()
        val knight = place(player, "conq_knight_dark", 2668, 9045)
        place(player, "conq_scout_light", 2668, 9060)
        player["conquest_command_2"] = "winds_of_fate"
        player["conquest_command_points"] = 500

        player.interactOn(knight, "conquest_commands", "command_1")
        tick(2)
        assertEquals(5, player["conquest_cooldown_battle_cry", 0])

        player.interfaceOption("conquest_commands", "command_2", "Cast")
        tick(2)

        assertEquals(0, player["conquest_cooldown_battle_cry", 0])
        assertEquals(2, player["conquest_cooldown_winds_of_fate", 0])
        assertEquals(500 - 75 - 150, player["conquest_command_points", 0])
    }

    @Test
    fun `Winds of Fate needs a command to refresh`() {
        val player = startBattle()
        place(player, "conq_scout_light", 2668, 9060)
        place(player, "conq_scout_dark", 2668, 9045)
        player["conquest_command_2"] = "winds_of_fate"
        player["conquest_command_points"] = 500

        player.interfaceOption("conquest_commands", "command_2", "Cast")
        tick(2)

        assertEquals(500, player["conquest_command_points", 0])
        assertTrue(player.containsMessage("None of your other Commands need refreshing."))
    }

    @Test
    fun `Ending the turn passes to the bot and back with upkeep`() {
        val player = startBattle()
        val knight = place(player, "conq_knight_dark", 2668, 9042)
        place(player, "conq_scout_light", 2678, 9060)
        player["conquest_command_points"] = 200

        player.interactOn(knight, "conquest_commands", "command_1")
        tick(2)
        assertEquals(500, knight["conquest_damage", 0])
        assertEquals(5, player["conquest_cooldown_battle_cry", 0])
        val points = player["conquest_command_points", 0]

        player.interfaceOption("conquest_turn_options", "end_turn", "End Turn")
        tick()
        assertEquals("light", currentTeam(player))
        tickIf(300) { currentTeam(player) == "light" }
        tick()

        assertEquals("dark", currentTeam(player))
        assertEquals("selection", phase(player))
        assertEquals(4, player["conquest_cooldown_battle_cry", 0])
        assertEquals(points + 25, player["conquest_command_points", 0])
        assertEquals(300, knight["conquest_damage", 0])
        assertEquals(300, knight["conquest_health", 0])
        assertEquals(300, knight["conquest_max_health", 0])
        assertFalse(knight["conquest_battle_cry", false])
    }

    @Test
    fun `Ending a phase before selecting a troop is refused`() {
        val player = startBattle()
        place(player, "conq_scout_light", 2668, 9060)

        player.interfaceOption("conquest_turn_options", "end_phase", "End Phase")
        tick()

        // The player is asked to confirm giving up their turn
        assertEquals("selection", phase(player))
        assertEquals("dark", currentTeam(player))

        player.interfaceOption("conquest_turn_options", "confirm_yes", "Yes")
        tick()
        assertEquals("light", currentTeam(player))
    }

    @Test
    fun `Resign returns the player to the lobby`() {
        val player = startBattle()

        player.interfaceOption("conquest_diplomacy", "resign", "Resign")
        tick()
        player.interfaceOption("conquest_diplomacy", "confirm_yes", "Yes")
        tick(10)

        assertFalse(player.contains("conquest_battle"))
        assertNull(player["conquest_phase"])
        assertFalse(player.hasOpen("conquest_turn_options"))
        assertFalse(player.hasOpen("conquest_diplomacy"))
        assertFalse(player.appearance.hidden)
        assertEquals(Tile(2630, 9051), player.tile)
        assertTrue(player.containsMessage("Resignation accepted, please wait..."))
        assertTrue(player.containsMessage("The dark squad resigned from the Conquest."))
        assertEquals(0, NPCs.filter { it.contains("conquest_side") && it["conquest_health", 0] > 0 }.size)
    }

    @Test
    fun `Defeating all enemy troops wins the battle`() {
        val player = startBattle()
        val attacker = place(player, "conq_knight_dark", 2668, 9045)
        val last = place(player, "conq_scout_light", 2668, 9046)

        player.npcOption(attacker, "Select")
        tick()
        player.npcOption(last, "Attack")
        tick(10)

        assertEquals(0, last["conquest_health", -1])
        assertFalse(player.contains("conquest_battle"))
        assertTrue(player.containsMessage("The dark squad was victorious!"))
        tick(10)
        assertEquals(Tile(2630, 9051), player.tile)
        assertFalse(player.hasOpen("conquest_turn_options"))
    }

    private fun phase(player: Player): String = player["conquest_phase", "selection"]

    // Dark is the variable's default so it is never stored
    private fun currentTeam(player: Player): String = player.get<String>("conquest_current_team") ?: "dark"

    private fun floor(player: Player, x: Int, y: Int): String = GameObjects.getLayer(player.boardTile(x, y), ObjectLayer.GROUND_DECORATION)!!.id

    private fun startBattle(): Player {
        val player = commander("player")
        player.rights = PlayerRights.Admin
        Script.launch { Commands.call(player, "conquest") }
        tick(6)
        assertNotNull(player["conquest_battle"])
        for (troop in player.troops()) {
            NPCs.remove(troop)
        }
        return player
    }

    /**
     * A player able to start a Conquest: combat level 40 with the default squad in formation
     */
    private fun commander(name: String, tile: Tile = Tile(2630, 9051)): Player {
        // Play as the dark squad and take the first turn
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

    private fun place(player: Player, id: String, x: Int, y: Int): NPC = player.spawnTroop(id, x, y, if (id.endsWith("_dark")) "dark" else "light")
}

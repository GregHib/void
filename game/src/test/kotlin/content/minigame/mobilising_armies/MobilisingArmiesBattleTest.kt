package content.minigame.mobilising_armies

import FakeRandom
import WorldTest
import containsMessage
import content.entity.player.bank.bank
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.game
import content.quest.instanceOffset
import interfaceOption
import io.mockk.mockk
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import walk
import world.gregs.voidps.engine.client.instruction.InstructionHandlers
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.update.view.Viewport
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.data.definition.ObjectDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.network.client.instruction.ExamineObject
import world.gregs.voidps.network.client.instruction.InteractInterfaceTile
import world.gregs.voidps.network.client.instruction.MovedCamera
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class MobilisingArmiesBattleTest : WorldTest() {

    @Test
    fun `Commanders are hidden with their squads in formation`() {
        val (red, blue) = battle()
        val game = red.game()!!

        assertTrue(red.appearance.hidden)
        assertTrue(red["remote_interact", false])
        for (id in listOf("mobilising_armies_side_camera", "mobilising_armies_side_command", "mobilising_armies_side_special", "mobilising_armies_side_units", "mobilising_armies_side_forfeit", "mobilising_armies_chat", "mobilising_armies_status_overlay")) {
            assertTrue(red.hasOpen(id), id)
        }
        assertFalse(red.hasOpen("inventory"))
        assertEquals("squad_commands", red["stat_tab", "stats"])
        assertEquals(listOf("red", "blue"), game["mobilising_armies_teams", emptyList<String>()])

        // Wedge: one squad at the front, four at the back 7 tiles from the tent, 2 tiles apart, facing the island's middle
        val squads = Squads.squads(game, "red").sortedBy { it["mobilising_armies_slot", 0] }
        assertEquals(10, squads.size)
        assertEquals(red.tile(3999, 5826 + 13), squads[0].tile)
        assertEquals(red.tile(3999 - 3, 5826 + 7), squads[6].tile)
        assertEquals(red.tile(3999 + 3, 5826 + 7), squads[9].tile)
        assertEquals("dwarf_squad_light_red", squads[0].id)
        assertEquals("elf_squad_heavy_red", squads[9].id)
        // Blue lines up to the north, facing south
        val enemy = Squads.squads(game, "blue").first { it["mobilising_armies_slot", 0] == 1 }
        assertEquals(blue.tile(3999, 5882 - 13), enemy.tile)
    }

    @Test
    fun `Zoom buttons bring the view nearer and further`() {
        val (red, _) = battle()
        val start = red["mobilising_armies_camera_zoom", 0]

        // The client's view is nearest at step 0 and furthest at step 4
        red.interfaceOption("mobilising_armies_status_overlay", "plus", "Zoom in")
        assertEquals(start - 1, red["mobilising_armies_camera_zoom", 0])
        red.interfaceOption("mobilising_armies_side_camera", "minus", "Decrease Zoom")
        red.interfaceOption("mobilising_armies_side_camera", "minus", "Decrease Zoom")
        assertEquals(start + 1, red["mobilising_armies_camera_zoom", 0])
        repeat(6) {
            red.interfaceOption("mobilising_armies_side_camera", "plus", "Increase Zoom")
        }
        assertEquals(0, red["mobilising_armies_camera_zoom", 0])
    }

    @Test
    fun `The client never has to load the island again as the view crosses it`() {
        val commander = commander("commander")
        commander.viewport = Viewport()
        commander.client = mockk(relaxed = true)
        MobilisingArmiesGame.start("conflict", listOf(commander, commander("other")))
        tick(8)
        val island = commander.game()!!.tile.region.tile
        val loaded = commander.viewport!!.lastLoadZone
        assertEquals(island.add(32, 32).zone, loaded)
        for ((x, y) in listOf(0 to 0, 63 to 0, 63 to 63, 0 to 63)) {
            commander.tele(island.add(x, y))
            tick()
            assertEquals(loaded, commander.viewport!!.lastLoadZone, "$x, $y")
        }
    }

    @Test
    fun `A camera button pressed straight after turning the view slides the way the view faces`() {
        val (red, _) = battle()
        val start = red.tile
        // The arrow keys are the camera buttons' in a battle
        assertTrue(red["camera_control_mode", false])

        // The client's word of a turn to the east follows the click, in the same tick or the next
        red.interfaceOption("mobilising_armies_side_camera", "n", "View")
        red.interfaceOption("mobilising_armies_side_camera", "e", "View")
        assertEquals(start.add(5, 5), red.tile)
        tick()
        get<InstructionHandlers>().handle(red, MovedCamera(yaw = 1500, pitch = 300))
        assertEquals(start.add(5, -5), red.tile)
        assertEquals(((red.tile.x - 16) shl 14) or (red.tile.y - 16), red["mobilising_armies_camera_coord", 0])
        assertEquals(2, red["mobilising_armies_camera_moved", 0])

        // Only the first word after a slide counts: the view turned on after it
        get<InstructionHandlers>().handle(red, MovedCamera(yaw = 1000, pitch = 300))
        assertEquals(start.add(5, -5), red.tile)

        // A turn long after a slide leaves it alone
        red.interfaceOption("mobilising_armies_side_camera", "n", "View")
        assertEquals(start.add(5, -10), red.tile)
        tick(2)
        get<InstructionHandlers>().handle(red, MovedCamera(yaw = 0, pitch = 300))
        assertEquals(start.add(5, -10), red.tile)
    }

    @Test
    fun `Camera buttons take the commander across the whole island`() {
        val (red, _) = battle()
        val game = red.game()!!
        val island = game.tile.region.tile
        val start = red.tile

        red.interfaceOption("mobilising_armies_side_camera", "n", "View")
        assertEquals(start.addY(5), red.tile)
        tick(2)
        // Facing east: forward is east and left is north
        get<InstructionHandlers>().handle(red, MovedCamera(yaw = 1500, pitch = 300))
        assertEquals(start.addY(5), red.tile)
        red.interfaceOption("mobilising_armies_status_overlay", "n", "View")
        assertEquals(start.add(5, 5), red.tile)
        red.interfaceOption("mobilising_armies_side_camera", "w", "View")
        assertEquals(start.add(5, 10), red.tile)
        tick(2)
        // Facing north-east: back is south-west
        get<InstructionHandlers>().handle(red, MovedCamera(yaw = 1700, pitch = 300))
        red.interfaceOption("mobilising_armies_side_camera", "s", "View")
        assertEquals(start.add(1, 6), red.tile)

        // Reset view faces north again, and the view stops at the island's south-west corner
        red.interfaceOption("mobilising_armies_side_camera", "reset", "Reset view")
        tick(2)
        repeat(13) {
            red.interfaceOption("mobilising_armies_side_camera", "s", "View")
            red.interfaceOption("mobilising_armies_side_camera", "w", "View")
        }
        assertEquals(island, red.tile)
        assertEquals(((island.x - 16) shl 14) or (island.y - 16), red["mobilising_armies_camera_coord", 0])
        assertEquals(island.region.x - 1, red["mobilising_armies_camera_map_x", 0])
        assertEquals(island.region.y - 1, red["mobilising_armies_camera_map_y", 0])

        // A squad at the other end of the island can still be picked and ordered about
        val far = Squads.squads(game, "red").first { it["mobilising_armies_slot", 0] == 10 }
        red.interfaceOption("mobilising_armies_side_units", "unit10", "Go to and activate")
        assertEquals(far.tile, red.tile)
        assertEquals(far.index, red["mobilising_armies_selected", -1])
    }

    @Test
    fun `Own squads are selected and enemy squads attacked`() {
        val (red, _) = battle()
        val game = red.game()!!
        val own = Squads.squads(game, "red").first { it["mobilising_armies_slot", 0] == 1 }
        val enemy = Squads.squads(game, "blue").first { it["mobilising_armies_slot", 0] == 1 }
        assertEquals("dwarf_squad_light_red_own", own.def(red).stringId)
        assertEquals("${enemy.id}_enemy", enemy.def(red).stringId)

        red.npcOption(own, "Select")
        tick()
        assertEquals(own.index, red["mobilising_armies_selected", -1])
        assertEquals(1, red["mobilising_armies_command_head", 0])
        assertEquals(0, red["mobilising_armies_command_weight", 0])
        // The commander orders from where they stand, the middle of the formation
        assertEquals(red.tile(3999, 5826 + 9), red.tile)
    }

    @Test
    fun `Move order walks light squads twice as fast as heavy`() {
        val (red, _) = battle()
        val game = red.game()!!
        val light = Squads.squads(game, "red").first { it["mobilising_armies_slot", 0] == 1 }
        val heavy = Squads.squads(game, "red").first { it["mobilising_armies_slot", 0] == 2 }
        assertEquals("dwarf_squad_heavy_red", heavy.id)
        // A crawled step fills the two ticks it takes, the client would walk it in one and stand still for the other
        for (type in Tables.get("mobilising_armies_squads").rows()) {
            for (colour in listOf("red", "green", "blue", "yellow")) {
                val def = NPCDefinitions.get("${type.string("race")}_squad_${type.string("class")}_$colour")
                assertEquals(type.int("ticks_per_tile") == 2, def["crawl", false], def.stringId)
            }
        }

        red.npcOption(light, "Select")
        tick()
        red.walk(light.tile.addY(8))
        red.npcOption(heavy, "Select")
        tick()
        // The Move button used on the ground
        val component = InterfaceDefinitions.getComponent("mobilising_armies_side_command", "button2")!!
        val target = heavy.tile.addY(8)
        get<InstructionHandlers>().handle(red, InteractInterfaceTile(target.x, target.y, component.id shr 16, component.id and 0xffff, -1, -1))
        assertEquals("move", heavy["mobilising_armies_order", ""])
        assertEquals(22, red["mobilising_armies_command_mode", 0])
        val lightStart = light.tile
        val heavyStart = heavy.tile
        tick(6)
        val lightMoved = light.tile.y - lightStart.y
        val heavyMoved = heavy.tile.y - heavyStart.y
        assertTrue(lightMoved in 5..7, "light moved $lightMoved")
        assertTrue(heavyMoved in 2..4, "heavy moved $heavyMoved")

        tick(16)
        assertEquals(target, heavy.tile)
        assertEquals("idle", heavy["mobilising_armies_order", ""])
        assertEquals(0, red["mobilising_armies_command_status", 0])
        assertEquals(0, red["mobilising_armies_command_mode", 0])
    }

    @Test
    fun `Attack order defeats a weak squad`() {
        val (red, blue) = battle()
        val game = red.game()!!
        val squad = Squads.squads(game, "red").first { it["mobilising_armies_slot", 0] == 2 }
        val target = Squads.squads(game, "blue").first { it["mobilising_armies_slot", 0] == 3 }
        target["mobilising_armies_life_points"] = 1
        target.tele(squad.tile.addY(2))
        setRandom(Random(1))

        red.npcOption(target, "Attack-Squad")
        tick()
        assertNull(Squads.target(squad))
        red.npcOption(squad, "Select")
        tick()
        red.npcOption(target, "Attack-Squad")
        tick()
        assertEquals("attack", squad["mobilising_armies_order", ""])
        assertEquals(1, red["mobilising_armies_orders", 0])

        // A blocked strike does nothing, a few rounds are enough for one to land
        tick(40)
        assertFalse(NPCs.contains(target))
        assertEquals(9, Squads.squads(game, "blue").size)
        assertEquals(1, red["mobilising_armies_squads_defeated", 0])
        assertEquals(1, game["mobilising_armies_kills_red", 0])
        assertEquals(1, blue["mobilising_armies_unit_cross_3", 0])
        assertEquals("idle", squad["mobilising_armies_order", ""])
    }

    @Test
    fun `Squads struck without orders retaliate`() {
        val (red, _) = battle()
        val game = red.game()!!
        val squad = Squads.squads(game, "red").first { it["mobilising_armies_slot", 0] == 2 }
        val target = Squads.squads(game, "blue").first { it["mobilising_armies_slot", 0] == 2 }
        target.tele(squad.tile.addY(2))
        Squads.attack(squad, target)
        tick(5)
        assertEquals("retaliate", target["mobilising_armies_order", ""])
        assertEquals(squad, Squads.target(target))
    }

    @Test
    fun `Squads of every race come right up to their target`() {
        val (red, _) = battle()
        val game = red.game()!!
        val offset = red.instanceOffset()
        for ((index, race) in listOf("dwarf", "goblin", "elf").withIndex()) {
            val tile = Tile(3992 + index * 8, 5850).add(offset)
            val squad = Squads.spawn(game, "red", 11, "${race}_light", tile, Direction.NORTH)
            val target = Squads.spawn(game, "blue", 11, "dwarf_heavy", tile.addY(6), Direction.SOUTH)
            Squads.attack(squad, target)
            var ticks = 0
            while (target["mobilising_armies_order", ""] == "idle" && ticks++ < 20) {
                tick()
            }
            assertEquals(squad, Squads.target(target), race)
            assertEquals(2, squad.tile.distanceTo(target.tile), race)
            Squads.stop(squad)
            Squads.stop(target)
        }
    }

    @Test
    fun `Triangle and terrain change damage`() {
        val (red, _) = battle()
        val game = red.game()!!
        val offset = red.instanceOffset()
        val dwarf = Squads.spawn(game, "red", 11, "dwarf_heavy", Tile(4000, 5850).add(offset), Direction.NORTH)
        val defenders = listOf("goblin_heavy", "dwarf_heavy", "elf_heavy").map {
            val squad = Squads.spawn(game, "blue", 11, it, Tile(4000, 5852).add(offset), Direction.SOUTH)
            Squads.order(squad, "attack")
            squad
        }
        val (goblin, other, elf) = defenders
        assertEquals(150, SquadCombat.modifier(dwarf, goblin))
        assertEquals(100, SquadCombat.modifier(dwarf, other))
        assertEquals(75, SquadCombat.modifier(dwarf, elf))
        // Struck from behind before it has turned to fight
        Squads.order(other, "idle")
        assertEquals(125, SquadCombat.modifier(dwarf, other))
        other.face(Direction.NORTH)
        assertEquals(125 * 130 / 100, SquadCombat.modifier(dwarf, other))
        // Half of what a heavy dwarf squad on special terrain was filmed doing, or nothing
        setRandom(Random(1))
        Squads.order(other, "attack")
        other.face(Direction.SOUTH)
        val damages = (0 until 200).map { SquadCombat.damage(dwarf, other) }
        assertTrue(damages.all { it == 0 || it in 73..154 }, "damage $damages")
        assertTrue(damages.any { it == 0 } && damages.any { it in 73..90 } && damages.any { it in 138..154 })
        // Special terrain protects the squad standing on it
        other.tele(Tile(3988, 5853).add(offset))
        assertTrue(SquadCombat.onTerrain(other))
        assertFalse(SquadCombat.onTerrain(dwarf))
        assertEquals(30, SquadCombat.modifier(dwarf, other))
        repeat(200) {
            assertTrue(SquadCombat.damage(dwarf, other) <= 56)
        }
        // And has it hit twice as hard: footage shows 148-308
        Squads.order(dwarf, "attack")
        dwarf.face(Direction.WEST)
        assertEquals(200, SquadCombat.modifier(other, dwarf))
        val hits = (0 until 200).map { SquadCombat.damage(other, dwarf) }
        assertTrue(hits.all { it == 0 || it in 146..308 }, "hits $hits")
    }

    @Test
    fun `Winning pays rank and reward credits and unlocks the next scenario`() {
        MobilisingArmiesScoreboard.entries.clear()
        val (red, blue) = battle(stake = 1000, rank = 305)
        val game = red.game()!!
        assertEquals(4000, red["mobilising_armies_investment_credits", 0])
        red["mobilising_armies_orders"] = 10
        val lost = Squads.squads(game, "red").first { it["mobilising_armies_slot", 0] == 4 }
        SquadCombat.hit(game, lost, 99_999, "blue")
        for (squad in Squads.squads(game, "blue")) {
            SquadCombat.hit(game, squad, 99_999, "red")
        }
        // Seven minutes in the time taken neither adds nor costs anything
        game["mobilising_armies_ticks"] = 699
        tick()

        assertTrue(game["mobilising_armies_over", false])
        assertEquals(307, red["mobilising_armies_rank", 0])
        // 400 + 10 kills x 120 + 1,000 x 140% x 150%, as in footage of August 2010
        assertEquals(3700, red["mobilising_armies_reward_credits", 0])
        assertFalse(red.contains("mobilising_armies_result_idle"))
        assertFalse(red["mobilising_armies_result_breakdown", ""].contains("Squad level"))
        assertEquals(2, red["mobilising_armies_scenario_unlocked", 0])
        assertEquals(9, red.inventory.count("dwarf_squad_light") + red.inventory.count("dwarf_squad_heavy") + red.inventory.count("goblin_squad_heavy") + red.inventory.count("elf_squad_heavy"))
        assertEquals(1, red.inventory.count("dwarf_squad_heavy_defeated"))
        assertEquals("dwarf_squad_heavy_defeated", red.inventory[3].id)
        // The loser gave too few commands to gain rank or be paid
        assertEquals(305, blue["mobilising_armies_rank", 0])
        assertEquals(0, blue["mobilising_armies_reward_credits", 0])
        assertTrue(blue["mobilising_armies_result_idle", ""].contains("issue at least 10 commands."))
        assertEquals(2, blue["mobilising_armies_scenario_unlocked", 0])
        assertEquals(10, blue.inventory.items.count { it.id.endsWith("_defeated") })

        val scores: List<String> = red["mobilising_armies_scores", emptyList()]
        assertEquals(listOf("<col=ff0000>Red team", "Squads left: 9/10", "Squads defeated by army: 10", "End status: Won - last team on the field"), scores.take(4))
        assertTrue(scores.contains("End status: Lost - all units defeated"))

        tick(5)
        assertTrue(red.tile in Areas["mobilising_armies_conflict_briefing_room"])
        // The room's overlay stays away until the results scroll has been read
        assertFalse(red.hasOpen("mobilising_armies_waiting_room"))
        assertFalse(red.appearance.hidden)
        assertFalse(red.contains("mobilising_armies_game"))
        assertFalse(red.contains("remote_interact"))
        // Back in the briefing room, which leaves only the social, options and music tabs
        assertFalse(red.hasOpen("inventory"))
        assertTrue(red.hasOpen("friends_list"))
        assertFalse(red.hasOpen("mobilising_armies_side_command"))
        assertEquals("none", red["mobilising_armies_team", "none"])
        tick(7)
        assertTrue(red.hasOpen("mobilising_armies_results"))
        assertEquals("YOU WON", red["mobilising_armies_result_title", ""])
        assertEquals("You gained 2 Rank points.<br>You now have 307 Rank points.", red["mobilising_armies_result_rank", ""])
        assertEquals("YOU LOST", blue["mobilising_armies_result_title", ""])
        red.interfaceOption("mobilising_armies_results", "show_breakdown", "Show breakdown")
        assertFalse(red.hasOpen("mobilising_armies_waiting_room"))
        red.close("mobilising_armies_results")
        assertTrue(red.hasOpen("mobilising_armies_waiting_room"))
        // Both are on the scoreboard, highest rank first
        assertEquals(listOf(red.name to 307, blue.name to 305), MobilisingArmiesScoreboard.top().filter { it.first == red.name || it.first == blue.name })
        red.open("mobilising_armies_scoreboard")
        assertTrue(red.hasOpen("mobilising_armies_scoreboard"))
        assertFalse(red.hasOpen("mobilising_armies_waiting_room"))
        // The battle is cleared away once both commanders have left
        assertFalse(NPCs.contains(game))
        assertTrue(NPCs.at(game.tile.regionLevel).isEmpty())
    }

    @Test
    fun `Rank needs four minutes of play and is limited each hour`() {
        val (red, blue) = battle(rank = 20)
        val game = red.game()!!
        red["mobilising_armies_orders"] = 10
        blue["mobilising_armies_orders"] = 10
        blue["mobilising_armies_rank_hour"] = epochSeconds() - 600
        blue["mobilising_armies_rank_gained"] = 12
        for (squad in Squads.squads(game, "blue")) {
            SquadCombat.hit(game, squad, 99_999, "red")
        }
        game["mobilising_armies_ticks"] = 399
        tick()
        assertEquals(22, red["mobilising_armies_rank", 0])
        assertEquals(20, blue["mobilising_armies_rank", 0])
        assertTrue(blue.containsMessage("You need to wait another 50 minutes before you can gain more rank."))
        assertEquals("You have 20 Rank points.", blue["mobilising_armies_result_rank", ""])
    }

    @Test
    fun `Short battles give no rank`() {
        val (red, blue) = battle(rank = 20)
        val game = red.game()!!
        red["mobilising_armies_orders"] = 10
        for (squad in Squads.squads(game, "blue")) {
            SquadCombat.hit(game, squad, 99_999, "red")
        }
        game["mobilising_armies_ticks"] = 394
        tick()
        assertTrue(game["mobilising_armies_over", false])
        assertEquals(20, red["mobilising_armies_rank", 0])
        assertEquals(20, blue["mobilising_armies_rank", 0])
    }

    @Test
    fun `Forfeit loses the stake, squads and special units`() {
        val (red, blue) = battle(stake = 500, rank = 50)
        val game = red.game()!!
        red["mobilising_armies_cannon"] = 2
        red["mobilising_armies_orders"] = 10
        game["mobilising_armies_ticks"] = 1000
        val heavy = Squads.squads(game, "red").first { it["mobilising_armies_type", ""].endsWith("_heavy") }
        red.npcOption(heavy, "Select")
        tick()
        Squads.move(heavy, heavy.tile.addY(3))
        assertEquals(1, red["mobilising_armies_command_weight", 0])
        assertEquals(22, red["mobilising_armies_command_mode", 0])

        red.interfaceOption("mobilising_armies_side_forfeit", "forfeit_button", "Forfeit game")
        assertTrue(red.contains("mobilising_armies_game"))
        red.interfaceOption("mobilising_armies_side_forfeit", "confirm", "Confirm forfeit")

        assertEquals(MobilisingArmiesGame.CAMP, red.tile)
        assertFalse(red.contains("mobilising_armies_game"))
        assertFalse(red.appearance.hidden)
        // The next battle's Squad Commands tab starts without this battle's squad
        assertEquals(-1, red["mobilising_armies_command_weight", 0])
        assertEquals(-1, red["mobilising_armies_command_mode", 0])
        assertEquals(4500, red["mobilising_armies_investment_credits", 0])
        assertEquals(50, red["mobilising_armies_rank", 0])
        assertEquals(0, red["mobilising_armies_reward_credits", 0])
        assertEquals(0, red["mobilising_armies_scenario_unlocked", 0])
        assertEquals(0, red["mobilising_armies_cannon", 0])
        assertEquals(10, red.inventory.items.count { it.id.endsWith("_defeated") })
        assertTrue(Squads.squads(game, "red").isEmpty())

        tick(5)
        assertEquals("YOU WON", blue["mobilising_armies_result_title", ""])
        assertTrue(red.containsMessage("You decided to forfeit the game."))
        // The winner hadn't given ten commands: no reward, but their investment back
        assertTrue(blue["mobilising_armies_result_idle", ""].contains("your investment has been refunded."))
        assertEquals(0, blue["mobilising_armies_reward_credits", 0])
        assertEquals(5000, blue["mobilising_armies_investment_credits", 0])
    }

    /**
     * Results read from footage: scenario, stake, Rank before, squads defeated, minutes left, won and reward credits earned
     */
    @TestFactory
    fun `Reward credits match results in footage`() = listOf(
        Result("conflict", 2000, 350, 4, 22, true, 5080), // Breakdown page, August 2010
        Result("siege", 20_000, 411, 5, 24, true, 33_850), // Breakdown page, September 2011
        Result("conflict", 1000, 323, 10, 19, true, 4700),
        Result("conflict", 1000, 321, 9, 23, true, 1580),
        Result("conflict", 1000, 305, 10, 23, true, 1700),
        Result("conflict", 5000, 345, 10, 26, true, 6100),
        Result("conflict", 1000, 339, 9, 25, true, 400),
        Result("conflict", 17_500, 318, 10, 21, true, 38_350),
        Result("siege", 17_500, 358, 7, 24, true, 27_290),
        Result("siege", 17_500, 354, 20, 19, true, 32_200),
        Result("siege", 0, 399, 0, 26, true, 400),
        Result("siege", 17_500, 320, 10, 26, false, 19_600),
        Result("siege", 14_000, 336, 8, 26, false, 14_560),
        Result("siege", 10_000, 47, 9, 25, false, 6730),
        Result("siege", 500, 21, 8, 26, false, 100),
        Result("hoard", 20_000, 9250, 10, 28, false, 21_200),
    ).mapIndexed { index, result ->
        dynamicTest(result.toString()) {
            val player = commander("player$index", 0, result.rank)
            val other = commander("other$index")
            player["mobilising_armies_investment_credits"] = result.stake
            player["mobilising_armies_stake"] = result.stake
            MobilisingArmiesGame.start(result.scenario, listOf(player, other))
            tick(8)
            val game = player.game()!!
            player["mobilising_armies_orders"] = 10
            val beaten = if (result.won) other else player
            // The squads that decide the battle are counted as they fall
            player["mobilising_armies_squads_defeated"] = result.kills - if (result.won) 10 else 0
            for (squad in Squads.squads(game, beaten["mobilising_armies_team", ""])) {
                SquadCombat.hit(game, squad, 99_999, (if (result.won) player else other)["mobilising_armies_team", ""])
            }
            game["mobilising_armies_ticks"] = (29 - result.minutesLeft) * 100 + 49
            tick()
            assertTrue(game["mobilising_armies_over", false])
            assertEquals(result.earned, player["mobilising_armies_reward_credits", 0])
        }
    }

    private data class Result(val scenario: String, val stake: Int, val rank: Int, val kills: Int, val minutesLeft: Int, val won: Boolean, val earned: Int)

    @Test
    fun `Time running out ends the battle for everyone`() {
        val (red, blue) = battle(rank = 0)
        val game = red.game()!!
        red["mobilising_armies_orders"] = 10
        game["mobilising_armies_ticks"] = 2999
        tick()
        assertTrue(game["mobilising_armies_over", false])
        assertEquals(1, red["mobilising_armies_rank", 0])
        assertEquals(0, blue["mobilising_armies_rank", 0])
        assertEquals(0, red.inventory.items.count { it.id.endsWith("_defeated") })
    }

    @Test
    fun `Exploring squads wander and find healing potions`() {
        val (red, _) = battle()
        val game = red.game()!!
        val squad = Squads.squads(game, "red").first { it["mobilising_armies_slot", 0] == 1 }
        squad["mobilising_armies_life_points"] = 1000
        val start = squad.tile
        red.npcOption(squad, "Select")
        tick()

        red.interfaceOption("mobilising_armies_side_command", "button3", "Explore")
        assertEquals("explore", squad["mobilising_armies_order", ""])
        assertEquals(1, red["mobilising_armies_command_mode", 0])
        // Not an order that counts towards rank
        assertEquals(0, red["mobilising_armies_orders", 0])
        tick(12)

        assertTrue(squad.tile != start)
        assertEquals(1500, squad["mobilising_armies_life_points", 0])
        assertTrue(red.heard("POS: Dwarf squad (light) (red) found a healing potion. +500 life points"))
        // Until it is given another order
        tick(30)
        assertEquals("explore", squad["mobilising_armies_order", ""])
        Squads.move(squad, start)
        tick(30)
        assertEquals("idle", squad["mobilising_armies_order", ""])
    }

    @Test
    fun `Exploring can cost a squad Combat`() {
        val (red, _) = battle()
        val game = red.game()!!
        val squad = Squads.squads(game, "red").first { it["mobilising_armies_slot", 0] == 2 }
        val enemy = Squads.squads(game, "blue").first { it["mobilising_armies_slot", 0] == 2 }
        // The sixth of twelve chances is a brawl, and no strike is blocked
        var percent = 50
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int): Int = when (until) {
                12 -> 5
                100 -> percent
                else -> 0
            }
        })
        val before = SquadCombat.damage(squad, enemy)

        percent = 0
        Exploring.start(game, squad)
        tick(12)
        percent = 50

        assertEquals(-5, squad["mobilising_armies_combat_change", 0])
        assertTrue(red.heard("NEG: Dwarf squad (heavy) (red) had a brawl: -5 Combat"))
        assertTrue(SquadCombat.damage(squad, enemy) < before)
    }

    @Test
    fun `Items found exploring are handed over after the battle`() {
        val (red, _) = battle()
        val game = red.game()!!
        val squad = Squads.squads(game, "red").first { it["mobilising_armies_slot", 0] == 1 }
        // The last of twelve chances is an item
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int): Int = if (until == 12) 11 else 0
        })

        Exploring.start(game, squad)
        tick(12)
        assertTrue(red.heard("Dwarf squad (light) (red) the following while exploring: Tin ore !"))
        assertEquals(0, red.inventory.count("tin_ore"))

        for (enemy in Squads.squads(game, "blue")) {
            SquadCombat.hit(game, enemy, 99_999, "red")
        }
        tick(10)
        assertFalse(red.contains("mobilising_armies_game"))
        assertEquals(1, red.inventory.count("tin_ore"))
        assertFalse(red["camera_control_mode", false])
    }

    @Test
    fun `Finds there is no room to carry go to the bank or the floor`() {
        val (red, _) = battle()
        val game = red.game()!!
        // Ten contracts leave 18 spaces: the ore and the coins fill them, the coal takes the bank's last and the berries have nowhere to go
        red["mobilising_armies_loot"] = mutableMapOf("tin_ore" to 17, "coins" to 150, "coal" to 2, "white_berries" to 2)
        var id = 1000
        while (red.bank.spaces > 1) {
            red.bank.add(ItemDefinitions.get(id++).stringId)
        }

        for (enemy in Squads.squads(game, "blue")) {
            SquadCombat.hit(game, enemy, 99_999, "red")
        }
        tick(10)

        assertFalse(red.contains("mobilising_armies_game"))
        assertEquals(17, red.inventory.count("tin_ore"))
        assertEquals(150, red.inventory.count("coins"))
        assertEquals(0, red.inventory.count("coal"))
        assertEquals(2, red.bank.count("coal"))
        assertTrue(red.containsMessage("You can't carry the coal your squads found, it has been sent to your bank."))
        assertEquals(0, red.inventory.count("white_berries") + red.bank.count("white_berries"))
        assertEquals(2, FloorItems.at(red.tile).filter { it.id == "white_berries" }.sumOf { it.amount })
        assertTrue(red.containsMessage("You can't carry the white berries your squads found, it has been left on the floor."))
    }

    @Test
    fun `Finds are kept by a commander who logs out as the battle ends`() {
        val (red, _) = battle()
        val game = red.game()!!
        red["mobilising_armies_loot"] = mutableMapOf("tin_ore" to 3)
        for (enemy in Squads.squads(game, "blue")) {
            SquadCombat.hit(game, enemy, 99_999, "red")
        }
        while (!red["mobilising_armies_settled", false]) {
            tick()
        }
        assertTrue(red.contains("mobilising_armies_game"))

        Despawn.player(red)

        assertEquals(3, red.inventory.count("tin_ore"))
    }

    @Test
    fun `A server restart costs a commander nothing`() {
        val (red, blue) = battle(stake = 500)
        red["mobilising_armies_cannon"] = 2

        World.shutdown()

        for (player in listOf(red, blue)) {
            assertEquals(MobilisingArmiesGame.CAMP, player.tile)
            assertEquals(5000, player["mobilising_armies_investment_credits", 0])
            assertEquals(0, player.inventory.items.count { it.id.endsWith("_defeated") })
        }
        assertEquals(2, red["mobilising_armies_cannon", 0])
        assertFalse(World.shuttingDown)
    }

    @Test
    fun `Defeating squads of one's own army doesn't count`() {
        val (red, _) = battle()
        val game = red.game()!!

        SquadCombat.hit(game, Squads.squads(game, "red").first(), 99_999, "red", "chinchompa")

        assertEquals(0, red["mobilising_armies_squads_defeated", 0])
        assertEquals(0, game["mobilising_armies_kills_red", 0])
        assertFalse(red.heard("You defeated a squad."))
        assertTrue(red.heard("One of your squads has been defeated."))
    }

    /**
     * Whether a line was added to the battle chat, which shows one a tick
     */
    private fun Player.heard(line: String) = get("mobilising_armies_chat", emptyList<String>()).contains(line) || get("mobilising_armies_chat_line", "") == line

    private fun commander(name: String, stake: Int = 0, rank: Int = 0): Player {
        val player = createPlayer(Tile(4000, 5921), name)
        player.inventory.add("dwarf_squad_light")
        for (type in listOf("dwarf_heavy", "dwarf_heavy", "dwarf_heavy", "dwarf_heavy", "goblin_heavy", "goblin_heavy", "goblin_heavy", "elf_heavy", "elf_heavy", "elf_heavy").drop(1)) {
            player.inventory.add(type.replace("_", "_squad_"))
        }
        player["mobilising_armies_investment_credits"] = 5000
        player["mobilising_armies_stake"] = stake
        player["mobilising_armies_rank"] = rank
        return player
    }

    /**
     * A Conflict between two players, red is always the first
     */
    @Test
    fun `Clicks made in one tick are all carried out in order`() {
        val (red, _) = battle()
        val game = red.game()!!
        val (first, second) = Squads.squads(game, "red").sortedBy { it["mobilising_armies_slot", 0] }
        val enemy = Squads.squads(game, "blue").first()

        red.npcOption(first, "Select")
        red.npcOption(enemy, "Attack-Squad")
        red.npcOption(second, "Select")
        tick()

        assertEquals("attack", first["mobilising_armies_order", ""])
        assertEquals("idle", second["mobilising_armies_order", "idle"])
        assertEquals(second.index, red["mobilising_armies_selected", -1])
    }

    @Test
    fun `Examining in a battle opens a message box that never holds up its end`() {
        val (red, blue) = battle()
        val game = red.game()!!
        val terrain = ObjectDefinitions.get("mobilising_armies_special_terrain").id

        red.instructions.trySend(ExamineObject(terrain))
        tick(2)
        assertNotNull(red.dialogue)
        // The next order puts it away
        red.npcOption(Squads.squads(game, "red").first(), "Select")
        tick(2)
        assertNull(red.dialogue)

        red.instructions.trySend(ExamineObject(terrain))
        tick(2)
        assertNotNull(red.dialogue)
        for (squad in Squads.squads(game, "blue")) {
            SquadCombat.hit(game, squad, 99_999, "red")
        }
        tick(12)
        assertTrue(red.tile in Areas["mobilising_armies_conflict_briefing_room"])
        assertTrue(blue.tile in Areas["mobilising_armies_conflict_briefing_room"])
    }

    private fun battle(stake: Int = 0, rank: Int = 0): Pair<Player, Player> {
        val first = commander("first", stake, rank)
        val second = commander("second", stake, rank)
        MobilisingArmiesGame.start("conflict", listOf(first, second))
        tick(8)
        return if (first["mobilising_armies_team", "none"] == "red") first to second else second to first
    }

    private fun Player.tile(x: Int, y: Int) = Tile(x, y).add(instanceOffset())
}

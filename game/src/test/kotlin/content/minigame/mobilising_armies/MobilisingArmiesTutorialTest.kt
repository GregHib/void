package content.minigame.mobilising_armies

import WorldTest
import content.entity.player.bank.bank
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.game
import dialogueContinue
import dialogueOption
import interfaceOption
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import skipDialogues
import walk
import world.gregs.voidps.engine.client.instruction.InstructionHandlers
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.mode.Face
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.instruction.InteractInterfaceNPC
import world.gregs.voidps.type.Tile

class MobilisingArmiesTutorialTest : WorldTest() {

    @Test
    fun `New players start the tutorial and are kept out of the briefing rooms`() {
        val player = createPlayer(Tile(2412, 2826))
        tick()
        assertEquals(0, player["mobilising_armies_tutorial", 0])

        player.objectOption(GameObjects.find(Tile(2412, 2824), "mobilising_armies_briefing_room_entrance"), "Climb-down")
        tick(2)
        assertFalse(player.hasOpen("mobilising_armies_scenario_select"))
        assertTrue(player.dialogue!!.startsWith("dialogue_message"))
        // Only his first form shows before the battle
        assertEquals("junior_cadet_mal_intro", mal(player).def(player).stringId)
    }

    @Test
    fun `A finished tutorial is left alone`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        tick(2)
        assertEquals(38, player["mobilising_armies_tutorial", 0])
        val mal = mal(player, "junior_cadet_mal_camp")
        assertEquals("junior_cadet_mal", mal.def(player).stringId)

        player.npcOption(mal, "Talk-to")
        tick(2)
        player.skipDialogues()
        // Extra training, invest, commodities, nothing
        player.dialogueOption(1)
        player.skipDialogues()
        assertTrue(player.hasOpen("mobilising_armies_tutorial"))
    }

    @Test
    fun `The battle is taught a step at a time`() {
        val player = createPlayer(Tile(2413, 2845))
        player["mobilising_armies_glider"] = 2
        val mal = mal(player)
        player.npcOption(mal, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(2)
        player.skipDialogues()
        // What's A.R.M.S comes back to the options
        player.dialogueOption(1)
        player.skipDialogues()
        tick(10)

        val game = player.game()!!
        assertEquals(2, player["mobilising_armies_tutorial", 0])
        assertTrue(player.appearance.hidden)
        assertEquals(3, Squads.squads(game, "red").size)
        assertEquals(3, Squads.squads(game, "blue").size)
        assertTrue(Squads.squads(game).all { it.id.endsWith("_tutorial") })
        assertTrue(player.hasOpen("mobilising_armies_side_camera"))
        assertFalse(player.hasOpen("mobilising_armies_side_command"))
        assertFalse(player.hasOpen("mobilising_armies_side_special"))
        assertFalse(player.hasOpen("mobilising_armies_side_forfeit"))
        // The music box comes first, then his line stays in the chat box
        player.skipDialogues()
        assertEquals("dialogue_mobilising_armies1", player.dialogue)

        val own = Squads.squads(game, "red").first()
        val enemy = Squads.squads(game, "blue").first()
        player.npcOption(enemy, "Attack-Squad")
        tick()
        assertEquals("idle", own["mobilising_armies_order", ""])

        // Go to squad finds them before one has been selected
        val first = Squads.squads(game, "red").first { it["mobilising_armies_slot", 0] == 1 }
        assertNotEquals(first.tile, player.tile)
        player.interfaceOption("mobilising_armies_side_camera", "goto_text", "Go to Squad")
        assertEquals(first.tile, player.tile)

        // Camera: select a squad
        player.npcOption(own, "Select")
        tick()
        assertEquals(4, player["mobilising_armies_tutorial", 0])
        assertTrue(player.hasOpen("mobilising_armies_side_command"))

        // Explore isn't taught yet
        player.interfaceOption("mobilising_armies_side_command", "button3", "Explore")
        assertEquals("idle", own["mobilising_armies_order", ""])

        // Move
        player.walk(own.tile.addY(3))
        tick()
        assertEquals(6, player["mobilising_armies_tutorial", 0])

        // The mercenaries hold until the explore step has passed
        tick(10)
        assertTrue(Squads.squads(game, "blue").all { it["mobilising_armies_order", ""] == "idle" })

        // Explore, the mercenaries turn up a little later
        player.interfaceOption("mobilising_armies_side_command", "button3", "Explore")
        assertEquals("explore", own["mobilising_armies_order", ""])
        assertEquals(6, player["mobilising_armies_tutorial", 0])
        tick(17)
        assertEquals(8, player["mobilising_armies_tutorial", 0])

        // Attack
        player.npcOption(enemy, "Attack-Squad")
        tick()
        assertEquals(10, player["mobilising_armies_tutorial", 0])
        assertTrue(player.hasOpen("mobilising_armies_side_special"))
        assertEquals(1, player["mobilising_armies_glider", 0])

        // No more attack orders before the glider
        val other = Squads.squads(game, "red").last()
        player.npcOption(other, "Select")
        tick()
        player.npcOption(enemy, "Attack-Squad")
        tick()
        assertNull(Squads.target(other))

        // Glider
        val component = InterfaceDefinitions.getComponent("mobilising_armies_side_special", "glider")!!
        get<InstructionHandlers>().handle(player, InteractInterfaceNPC(enemy.index, component.id shr 16, component.id and 0xffff, -1, -1))
        tick()
        assertEquals(12, player["mobilising_armies_tutorial", 0])
        assertEquals(5, player["mobilising_armies_glider", 0])

        // Finish
        for (squad in Squads.squads(game, "blue")) {
            SquadCombat.hit(game, squad, 100_000, "red")
        }
        tick(12)
        assertNull(player.game())
        assertEquals(Tile(2413, 2845), player.tile)
        assertFalse(player.appearance.hidden)
        assertTrue(player.hasOpen("inventory"))
        assertEquals(2, player["mobilising_armies_glider", 0])
        assertEquals(0, player["mobilising_armies_reward_credits", 0])
        assertEquals(0, player["mobilising_armies_rank", 0])
        // "Victory!" starts by itself
        assertNotNull(player.dialogue)
        player.skipDialogues()
        // Through the tour of the camp to the commodities list
        assertEquals(20, player["mobilising_armies_tutorial", 0])
    }

    @Test
    fun `Logging out of the battle resumes at the same step`() {
        val player = createPlayer(Tile(2413, 2845))
        player["mobilising_armies_tutorial"] = 10
        TutorialBattle.start(player)
        tick(10)
        val game = player.game()!!
        assertTrue(player.hasOpen("mobilising_armies_side_special"))
        assertEquals(1, player["mobilising_armies_glider", 0])

        Despawn.player(player)
        tick(8)
        assertEquals(10, player["mobilising_armies_tutorial", 0])
        assertEquals(0, player["mobilising_armies_glider", 0])
        assertFalse(NPCs.contains(game))
        assertFalse(player.inventory.items.any { it.id.endsWith("_defeated") })

        // "You're back!"
        val returned = createPlayer(Tile(2413, 2845), "returned")
        returned["mobilising_armies_tutorial"] = 8
        val mal = mal(returned)
        returned.npcOption(mal, "Talk-to")
        tick(2)
        returned.skipDialogues()
        returned.dialogueOption(1)
        returned.skipDialogues()
        tick(10)
        assertNotNull(returned.game())
        assertEquals(8, returned["mobilising_armies_tutorial", 0])
        assertTrue(returned.hasOpen("mobilising_armies_side_command"))
        assertFalse(returned.hasOpen("mobilising_armies_side_special"))
    }

    @Test
    fun `Mal turns to the player he is talking to`() {
        val player = createPlayer(Tile(2413, 2845))
        val mal = mal(player)
        player.npcOption(mal, "Talk-to")
        tick(2)
        assertEquals(player, (mal.mode as Face).target)
    }

    @Test
    fun `The tour of the camp leaves only the social tabs open`() {
        val player = createPlayer(Tile(2413, 2845))
        player["mobilising_armies_tutorial"] = 14
        player.npcOption(mal(player, "junior_cadet_mal_camp"), "Talk-to")
        tick(2)
        assertTrue(player.hasOpen("inventory"))
        while (!player["mobilising_armies_tutorial_tour", false]) {
            player.dialogueContinue()
        }
        assertFalse(player.hasOpen("inventory"))
        assertTrue(player.hasOpen("friends_list"))

        // Walking off ends it
        player.walk(Tile(2413, 2847))
        tick(2)
        assertFalse(player["mobilising_armies_tutorial_tour", false])
        assertTrue(player.hasOpen("inventory"))
    }

    @Test
    fun `Officer training hands out credits once and unlocks the camp`() {
        val player = createPlayer(Tile(2413, 2845))
        player["mobilising_armies_tutorial"] = 14
        val mal = mal(player, "junior_cadet_mal_camp")
        assertEquals("junior_cadet_mal_talk", mal.def(player).stringId)

        // Victory, the tour and the commodities list
        player.npcOption(mal, "Talk-to")
        tick(2)
        player.skipDialogues()
        assertEquals(20, player["mobilising_armies_tutorial", 0])
        assertTrue(player.hasOpen("mobilising_armies_commodities"))
        assertEquals("junior_cadet_mal_commodities", mal.def(player).stringId)

        // The camp's services wait
        val recruiter = createNPC("dwarven_recruiter_camp", Tile(2413, 2847))
        player.npcOption(recruiter, "Recruit")
        tick(2)
        assertFalse(player.hasOpen("mobilising_armies_squad_buy"))
        player.skipDialogues()
        val cadet = createNPC("junior_cadet_finda_camp", Tile(2414, 2847))
        player.npcOption(cadet, "Talk-to")
        tick(2)
        player.skipDialogues()

        // Nothing to hand in
        player.npcOption(mal, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(2)
        player.skipDialogues()
        assertEquals(20, player["mobilising_armies_tutorial", 0])

        // The exchange is shown, then done
        player.inventory.add("mithril_dagger")
        player.npcOption(mal, "Talk-to")
        tick(2)
        player.skipDialogues()
        assertFalse(player.hasOpen("mobilising_armies_tutorial_invest"))
        assertTrue(player["mobilising_armies_tutorial_invest_shown", false])
        player.npcOption(mal, "Talk-to")
        tick(2)
        player.skipDialogues()
        assertTrue(player.hasOpen("mobilising_armies_invest"))
        player.interfaceOption("mobilising_armies_invest_side", "items", "Offer", item = Item("mithril_dagger"), slot = 0)
        player.interfaceOption("mobilising_armies_invest", "exchange", "Exchange")
        player.interfaceOption("mobilising_armies_invest", "confirm_exchange", "Exchange")
        tick(2)
        player.skipDialogues()
        assertEquals(22, player["mobilising_armies_tutorial", 0])
        assertEquals(81 + 1000, player["mobilising_armies_investment_credits", 0])
        assertEquals("junior_cadet_mal_invest", mal.def(player).stringId)

        // A later exchange adds nothing more
        player["mobilising_armies_investment_credits"] = 1000

        // The recruiter explains, then sells
        player.npcOption(recruiter, "Talk-to")
        tick(2)
        player.skipDialogues()
        assertEquals(23, player["mobilising_armies_tutorial", 0])
        player.npcOption(recruiter, "Talk-to")
        tick(2)
        assertTrue(player.hasOpen("mobilising_armies_squad_buy"))
        repeat(9) {
            player.interfaceOption("mobilising_armies_squad_buy", "add", "Add")
        }
        player.interfaceOption("mobilising_armies_squad_buy", "buy", "Buy Squad")
        assertEquals(10, player.inventory.count("dwarf_squad_light"))
        assertEquals(0, player["mobilising_armies_investment_credits", 0])

        // Special units come after the squads
        val table = GameObjects.find(Tile(2422, 2840), "mobilising_armies_special_units_table")
        player.tele(2422, 2839)
        player.objectOption(table, "Use")
        tick(2)
        assertFalse(player.hasOpen("mobilising_armies_special_units"))
        player.skipDialogues()

        player.tele(2413, 2845)
        player.npcOption(mal, "Talk-to")
        tick(2)
        player.skipDialogues()
        assertEquals(24, player["mobilising_armies_tutorial", 0])
        assertEquals(2000, player["mobilising_armies_investment_credits", 0])
        // Asking again doesn't add more
        player.npcOption(mal, "Talk-to")
        tick(2)
        player.skipDialogues()
        assertEquals(2000, player["mobilising_armies_investment_credits", 0])

        player.tele(2422, 2839)
        player.objectOption(table, "Use")
        tick(2)
        assertTrue(player.hasOpen("mobilising_armies_special_units"))
        repeat(5) {
            player.interfaceOption("mobilising_armies_special_units", "glider_add", "Add")
        }
        player.interfaceOption("mobilising_armies_special_units", "buy", "Buy")
        assertEquals(5, player["mobilising_armies_glider", 0])
        assertEquals(0, player["mobilising_armies_investment_credits", 0])
        player.skipDialogues()

        // The scenario screens, then he is done
        player.tele(2413, 2845)
        player.npcOption(mal, "Talk-to")
        tick(2)
        player.skipDialogues()
        tick(2)
        assertTrue(player.hasOpen("mobilising_armies_scenario_select"))
        // Nothing on the screens can be picked yet
        player.interfaceOption("mobilising_armies_scenario_select", "button1", "Select")
        tick(2)
        assertTrue(player.hasOpen("mobilising_armies_scenario_select"))
        player.skipDialogues()
        tick(2)
        assertTrue(player.hasOpen("mobilising_armies_scenario_options"))
        player.skipDialogues()
        assertEquals(28, player["mobilising_armies_tutorial", 0])
        assertEquals("junior_cadet_mal", mal.def(player).stringId)
        assertEquals("dwarven_recruiter", recruiter.def(player).stringId)
        assertEquals(0, player.bank.count("dwarf_squad_light"))
    }

    @Test
    fun `Short of credits for ten squads he tops them up`() {
        val player = createPlayer(Tile(2413, 2845))
        player["mobilising_armies_tutorial"] = 23
        player.inventory.add("goblin_squad_light", 4)
        player["mobilising_armies_investment_credits"] = 150
        val mal = mal(player, "junior_cadet_mal_camp")

        player.npcOption(mal, "Talk-to")
        tick(2)
        player.skipDialogues()
        assertEquals(600, player["mobilising_armies_investment_credits", 0])
        assertEquals(23, player["mobilising_armies_tutorial", 0])
    }

    @Test
    fun `Extra lessons are taken in order`() {
        val player = createPlayer(Tile(2413, 2845))
        player["mobilising_armies_tutorial"] = 28
        val mal = mal(player, "junior_cadet_mal_camp")
        player.npcOption(mal, "Training")
        tick(2)
        val camp = player.tile
        assertTrue(player.hasOpen("mobilising_armies_tutorial"))

        player.interfaceOption("mobilising_armies_tutorial", "siege", "Select")
        assertEquals(28, player["mobilising_armies_tutorial", 0])
        assertNull(player.dialogue)

        for ((index, lesson) in listOf("rewards", "extra_information", "siege", "hoard", "rescue").withIndex()) {
            player.interfaceOption("mobilising_armies_tutorial", lesson, "Select")
            // Its title
            assertEquals("dialogue_message1", player.dialogue)
            player.skipDialogues()
            tick(12)
            if (index >= 2) {
                // The scenarios are shown on their islands, with the Squad Commands tab
                assertTrue(player.appearance.hidden)
                assertFalse(player.tile.region == camp.region)
                assertTrue(player.hasOpen("mobilising_armies_side_command"))
                player.skipDialogues()
                tick(6)
            }
            assertEquals(30 + index * 2, player["mobilising_armies_tutorial", 0])
            assertEquals(camp, player.tile)
            assertFalse(player.appearance.hidden)
            assertFalse(player.hasOpen("mobilising_armies_side_command"))
            assertTrue(player.hasOpen("inventory"))
            assertEquals("none", player["mobilising_armies_team", "none"])
            if (lesson == "rescue") {
                // "That's all I can teach you, my friend."
                assertFalse(player.hasOpen("mobilising_armies_tutorial"))
                player.skipDialogues()
            } else {
                assertTrue(player.hasOpen("mobilising_armies_tutorial"))
            }
        }
        // Taking one again changes nothing
        player.npcOption(mal, "Training")
        tick(2)
        player.interfaceOption("mobilising_armies_tutorial", "rewards", "Select")
        player.skipDialogues()
        tick(2)
        assertEquals(38, player["mobilising_armies_tutorial", 0])
    }

    @Test
    fun `Logging out of a lesson puts the player back in the camp`() {
        val player = createPlayer(Tile(2413, 2845))
        player["mobilising_armies_tutorial"] = 32
        player.npcOption(mal(player, "junior_cadet_mal_camp"), "Training")
        tick(2)
        val camp = player.tile
        player.interfaceOption("mobilising_armies_tutorial", "siege", "Select")
        player.skipDialogues()
        tick(12)
        assertFalse(player.tile.region == camp.region)

        Despawn.player(player)
        assertEquals(camp, player.tile)
        assertEquals(32, player["mobilising_armies_tutorial", 0])
    }

    @Test
    fun `A defeated squad leaves the Squad Commands tab`() {
        val player = createPlayer(Tile(2413, 2845))
        player["mobilising_armies_tutorial"] = 12
        TutorialBattle.start(player)
        tick(10)
        val game = player.game()!!
        val own = Squads.squads(game, "red").first()
        player.npcOption(own, "Select")
        tick()
        assertEquals(own.index, player["mobilising_armies_selected", -1])

        SquadCombat.hit(game, own, 100_000, "blue")
        assertFalse(player.contains("mobilising_armies_selected"))
        assertFalse(player["mobilising_armies_scripts_next", emptyList<String>()].any { it.startsWith("mobilising_armies_command_") })
    }

    private fun mal(player: Player, id: String = "junior_cadet_mal_tutorial"): NPC = createNPC(id, if (player.tile.y > 2843) Tile(2413, 2843) else player.tile.addY(1))
}

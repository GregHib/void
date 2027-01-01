package content.activity.treasure_trails

import WorldTest
import containsMessage
import content.activity.treasure_trails.ClueDigging.Companion.unguardedClue
import content.activity.treasure_trails.ClueGuardians.Companion.spawnClueNpc
import content.entity.player.bank.bank
import content.quest.clearInstance
import content.quest.setInstanceLogout
import content.quest.smallInstance
import content.skill.summoning.FamiliarSpecialMoves
import content.skill.summoning.castFamiliarSpecial
import content.skill.summoning.follower
import content.skill.summoning.summonFamiliar
import dialogueOption
import interfaceOption
import itemOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.StepValidator
import org.rsmod.game.pathfinder.collision.CollisionStrategies
import skipDialogues
import world.gregs.voidps.engine.client.instruction.handle.interactFloorItem
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.item.slot
import world.gregs.voidps.engine.event.wildcardEquals
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.canFit
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

class HardClueTest : WorldTest() {

    private val solved = List(25) { it }

    private fun Player.tiles(): List<Int> = get("puzzle_box_tiles") ?: emptyList()

    private fun Player.slide(slot: Int) = interfaceOption("clue_puzzle_box", "tiles", "Move", slot = slot, item = Item("clue_scroll_hard"))

    @Test
    fun `Wizard has to be defeated at coordinates`() {
        val row = Tables.get("clue_steps").rows().first { it.string("tier") == "hard" && it.string("type") == "coordinate" }
        val player = createPlayer(row.tileList("tiles").first())
        for (item in listOf(row.rowId, "spade", "sextant", "watch", "chart")) {
            player.inventory.add(item)
        }
        player["hard_clue_steps_left"] = 1
        player["clue_trail_scroll"] = row.rowId
        player.levels.set(Skill.Constitution, 990)
        player.itemOption("Dig", "spade")
        tick(4)
        assertTrue(player.inventory.contains(row.rowId))
        val wizard = NPCs.single { it.owner == player && it.id.endsWith("_wizard") }
        assertEquals("Attack", wizard.def.options[1])
        wizard.levels.set(Skill.Constitution, 0)
        tick(8)
        assertEquals(row.rowId, player["clue_guardian_defeated", ""])
        player.itemOption("Dig", "spade")
        tick(4)
        assertTrue(player.inventory.contains("casket_hard"))
        assertFalse(player.contains("clue_guardian_defeated"))
    }

    @Test
    fun `Puzzle box starts unsolved and only slides next to the space`() {
        val player = createPlayer(Tile(3221, 3218))
        player.inventory.add("puzzle_box")
        player.itemOption("Open", "puzzle_box")
        tick()
        assertTrue(player.hasOpen("clue_puzzle_box"))
        assertNotEquals(solved, player.tiles())
        assertEquals(solved, player.tiles().sorted())

        // Space at the start of the second row; the end of the first isn't next to it
        val start = solved.toMutableList().apply {
            this[5] = 24
            this[24] = 5
        }
        player["puzzle_box_tiles"] = start.toList()
        player.slide(4)
        assertEquals(start, player.tiles())
        player.slide(24)
        assertEquals(start, player.tiles())
        player.slide(6)
        assertEquals(6, player.tiles()[5])
        assertEquals(24, player.tiles()[6])
    }

    @Test
    fun `Solving the last tile finishes the puzzle`() {
        val player = createPlayer(Tile(3221, 3218))
        player.inventory.add("puzzle_box")
        player["puzzle_box_tiles"] = solved.toMutableList().apply {
            this[23] = 24
            this[24] = 23
        }.toList()
        player.itemOption("Open", "puzzle_box")
        tick()
        player.slide(24)
        assertEquals(solved, player.tiles())
        assertTrue(player["puzzle_box_solved", false])
    }

    @Test
    fun `Meerkats dig without tools but still disturb the guardian`() {
        val row = coordinates()
        val player = summonMeerkats(row)
        val meerkats = player.follower!!
        player.npcOption(meerkats, "Interact")
        tick(2)
        player.dialogueOption("line3")
        tick(6)
        assertTrue(NPCs.any { it.owner == player && it.id.endsWith("_wizard") })
        assertTrue(player.inventory.contains(row.rowId))
    }

    @Test
    fun `Meerkats only dig for their owner`() {
        val row = coordinates()
        val owner = summonMeerkats(row)
        val player = createPlayer(owner.tile, "other")
        player.inventory.add(row.rowId)
        player.npcOption(owner.follower!!, "Interact")
        tick(2)
        assertNull(player.dialogue)
        assertTrue(player.containsMessage("That's not your familiar."))
    }

    @Test
    fun `Guardians only count for the clue they were sent for`() {
        val (first, second) = Tables.get("clue_steps").rows().filter { it.string("tier") == "hard" && it.string("type") == "coordinate" }.map { it.rowId }
        val player = createPlayer(Tile(3221, 3218))
        player.levels.set(Skill.Constitution, 990)
        assertFalse(player.unguardedClue(first))
        tick()
        val wizard = NPCs.single { it.owner == player }
        assertFalse(player.unguardedClue(second))
        wizard.levels.set(Skill.Constitution, 0)
        tick(3)
        assertFalse(player.unguardedClue(second))
        assertTrue(player.unguardedClue(first))
    }

    @Test
    fun `Meerkats plot coordinates`() {
        val player = summonMeerkats(coordinates())
        player.tele(Tile(3180, 3452))
        tick(3)
        player.npcOption(player.follower!!, "Interact")
        tick(2)
        player.dialogueOption("line2")
        tick()
        assertTrue(player.containsMessage("9 degrees, 5 minutes north"))
        assertTrue(player.containsMessage("23 degrees, 7 minutes east"))
    }

    @Test
    fun `Fetch casket avoids the guardian`() {
        val row = coordinates()
        val player = summonMeerkats(row)
        player.inventory.add("fetch_casket_scroll")
        player["summoning_special_points_remaining"] = 60
        player.castFamiliarSpecial { FamiliarSpecialMoves.instant.getValue("meerkats_familiar").invoke(player) }
        tick(7)
        assertFalse(NPCs.any { it.owner == player && it.id.endsWith("_wizard") })
        assertFalse(player.inventory.contains(row.rowId))
        assertFalse(player.inventory.contains("fetch_casket_scroll"))
    }

    @Test
    fun `Uri follows a double agent when still dressed`() {
        val row = Tables.get("clue_steps").rows().first { it.string("tier") == "hard" && it.string("type") == "emote" && it.stringListOrNull("equipment") != null }
        val steps = get<StepValidator>()
        val tile = Areas[row.string("area")].first { steps.canFit(it, CollisionStrategies.Normal, 1, 0) }
        for (dressed in listOf(true, false)) {
            val player = createPlayer(tile, "dressed_$dressed")
            player.inventory.add(row.rowId)
            player.levels.set(Skill.Constitution, 990)
            for (item in row.stringList("equipment")) {
                val definition = ItemDefinitions.definitions.first { wildcardEquals(item, it.stringId) && it.slot != EquipSlot.None }
                player.equipment.set(definition.slot.index, definition.stringId)
            }
            val emote = row.string("emote")
            player.interfaceOption("emotes", emote, InterfaceDefinitions.getComponent("emotes", emote)!!.options!!.first { it != null }!!)
            tick(3)
            val agent = NPCs.single { it.owner == player && it.id.startsWith("double_agent") }
            assertFalse(NPCs.any { it.owner == player && it.id == "uri" })
            if (!dressed) {
                player.equipment.clear()
            }
            agent.levels.set(Skill.Constitution, 0)
            tick(8)
            assertEquals(row.rowId, player["clue_guardian_defeated", ""])
            assertEquals(dressed, NPCs.any { it.owner == player && it.id == "uri" })
        }
    }

    @Test
    fun `A new trail doesn't carry on from a lost one`() {
        val (lost, found) = Tables.get("clue_steps").rows().filter { it.string("tier") == "hard" && it.string("type") == "map" }
        val player = createPlayer(found.tileList("tiles").first())
        player["hard_clue_steps_left"] = 1
        player["clue_trail_scroll"] = lost.rowId
        player.inventory.add("spade")
        player.inventory.add(found.rowId)
        player.itemOption("Dig", "spade")
        tick(4)
        assertTrue(player.inventory.contains("scroll_box_hard"))
        player.skipDialogues()

        // Steps are counted for whichever clue comes out of the box
        val left: Int = player["hard_clue_steps_left"]!!
        assertTrue(left in 2..7)
        player.itemOption("Open", "scroll_box_hard")
        tick()
        assertTrue(player.inventory.contains(player["clue_trail_scroll", ""]))
        assertEquals(left, player["hard_clue_steps_left", 0])
    }

    @Test
    fun `Only getting the same scroll back carries on its trail`() {
        val row = Tables.get("clue_steps").rows().first { it.string("tier") == "hard" && it.string("type") == "map" }
        val tile = row.tileList("tiles").first()
        for (way in listOf("found", "taken", "banked", "kept")) {
            val player = createPlayer(tile, way)
            player["hard_clue_steps_left"] = 1
            player["clue_trail_scroll"] = row.rowId
            player.inventory.add(row.rowId)
            when (way) {
                "banked" -> {
                    player.open("bank")
                    player.interfaceOption("bank_side", "inventory", "Deposit-1", item = Item(row.rowId), slot = 0)
                    assertTrue(player.bank.contains(row.rowId))
                    player.interfaceOption("bank", "inventory", "Withdraw-1", item = Item(row.rowId), slot = 0)
                }
                "kept" -> {
                    player.levels.set(Skill.Constitution, 0)
                    tick(8)
                    player.tele(tile)
                }
                else -> {
                    player.itemOption("Drop", row.rowId)
                    tick()
                    if (way == "found") {
                        FloorItems.clear()
                        FloorItems.add(tile.addY(1), row.rowId, owner = player)
                    }
                    val item = FloorItems.at(if (way == "found") tile.addY(1) else tile).single { it.id == row.rowId }
                    player.interactFloorItem(item, "Take")
                    tick(4)
                    if (way == "found") {
                        // Dropping the new scroll doesn't turn it into the lost one
                        player.itemOption("Drop", row.rowId)
                        tick()
                        player.interactFloorItem(FloorItems.at(player.tile).single { it.id == row.rowId }, "Take")
                        tick(4)
                    }
                    player.tele(tile)
                }
            }
            tick()
            assertTrue(player.inventory.contains(row.rowId), way)
            player.inventory.add("spade")
            player.itemOption("Dig", "spade")
            tick(4)
            assertTrue(player.inventory.contains(if (way == "found") "scroll_box_hard" else "casket_hard"), way)
        }
    }

    @Test
    fun `Dropping another clue doesn't lose the trail of the first`() {
        val player = lastStep()
        val tile = player.tile
        val scroll = player["clue_trail_scroll", ""]
        player.itemOption("Drop", scroll)
        tick()

        val other = FloorItems.add(tile, "clue_scroll_easy_4", owner = player)
        player.interactFloorItem(other, "Take")
        tick(3)
        player.itemOption("Drop", "clue_scroll_easy_4")
        tick()

        player.interactFloorItem(FloorItems.at(tile).single { it.id == scroll }, "Take")
        tick(3)
        player.itemOption("Dig", "spade")
        tick(4)
        assertTrue(player.inventory.contains("casket_hard"))
    }

    @Test
    fun `Scrolls lost by dying in an instance carry on their trail`() {
        val player = lastStep()
        val tile = player.tile
        val scroll = player["clue_trail_scroll", ""]
        // Three more valuable items are kept instead
        for (item in listOf("rune_platebody", "rune_platelegs", "rune_full_helm")) {
            player.inventory.add(item)
        }
        val instance = player.smallInstance()
        player.setInstanceLogout(tile)
        player.tele(instance.tile.add(10, 10))
        tick()

        player.levels.set(Skill.Constitution, 0)
        tick(8)
        assertFalse(player.inventory.contains(scroll))
        player.clearInstance()
        player.tele(tile)
        tick()

        player.interactFloorItem(FloorItems.at(tile).single { it.id == scroll }, "Take")
        tick(3)
        player.inventory.add("spade")
        player.itemOption("Dig", "spade")
        tick(4)
        assertTrue(player.inventory.contains("casket_hard"))
    }

    @Test
    fun `Finishing a trail is counted and logged`() {
        val player = lastStep()
        player["hard_clue_trails_completed"] = 1

        player.itemOption("Dig", "spade")
        tick(4)

        assertEquals(2, player["hard_clue_trails_completed", 0])
        assertEquals(0, player["easy_clue_trails_completed", 0])
        assertEquals("I have now completed 2 hard treasure trails.", player.recentEvents.last().description)
    }

    private fun lastStep(): Player {
        val row = Tables.get("clue_steps").rows().first { it.string("tier") == "hard" && it.string("type") == "map" }
        val player = createPlayer(row.tileList("tiles").first())
        player["hard_clue_steps_left"] = 1
        player["clue_trail_scroll"] = row.rowId
        player.inventory.add(row.rowId)
        player.inventory.add("spade")
        return player
    }

    @Test
    fun `Guardians leave everyone else alone once their owner is gone`() {
        // Outside of the safe area around Lumbridge
        val tile = Tile(2979, 3240)
        for (id in listOf("double_agent_level_65", "double_agent_level_108", "zamorak_wizard")) {
            val owner = createPlayer(tile, "owner_$id")
            val bystander = createPlayer(tile.addY(2), "bystander_$id")
            val guardian = owner.spawnClueNpc(id)
            owner.tele(Tile(3221, 3218))
            repeat(15) {
                tick()
                assertFalse(guardian.mode is CombatMovement, id)
            }
            assertEquals(100, bystander.levels.get(Skill.Constitution))
            NPCs.remove(guardian)
        }
    }

    @Test
    fun `Any of the people with the same name can be talked to`() {
        for ((clue, puzzle) in mapOf("clue_scroll_hard_56" to "puzzle_box_5", "clue_scroll_medium_23" to "challenge_scroll_3")) {
            val row = Tables.get("clue_steps").rows().first { it.rowId == clue }
            for (id in row.npcList("npc_copies") + row.npc("npc")) {
                val player = createPlayer(Tile(3221, 3218), "${clue}_$id")
                player.inventory.add(clue)
                player.npcOption(createNPC(id, Tile(3222, 3218)), "Talk-to")
                tick(2)
                player.skipDialogues()
                assertTrue(player.inventory.contains(puzzle), id)
            }
        }
    }

    private fun coordinates() = Tables.get("clue_steps").rows().first { it.string("tier") == "hard" && it.string("type") == "coordinate" }

    private fun summonMeerkats(row: RowDefinition): Player {
        val player = createPlayer(row.tileList("tiles").first())
        player.levels.set(Skill.Summoning, 99)
        player.levels.set(Skill.Constitution, 990)
        player.inventory.add(row.rowId)
        player["hard_clue_steps_left"] = 3
        player["clue_trail_scroll"] = row.rowId
        player.summonFamiliar(NPCDefinitions.get("meerkats_familiar"), restart = false)
        tick(2)
        return player
    }
}

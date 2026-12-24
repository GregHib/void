package content.activity.treasure_trails

import WorldTest
import containsMessage
import content.entity.combat.damageDealers
import content.skill.summoning.follower
import content.skill.summoning.summonFamiliar
import intEntry
import interfaceOption
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.StepValidator
import org.rsmod.game.pathfinder.collision.CollisionStrategies
import skipDialogues
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.move.target.ObjectTargetStrategy
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.canFit
import world.gregs.voidps.type.Tile

class MediumClueTest : WorldTest() {

    private fun Player.start(row: RowDefinition, left: Int = 2) {
        inventory.add(row.rowId)
        set("medium_clue_steps_left", left)
        set("clue_trail_scroll", row.rowId)
    }

    private fun row(condition: (RowDefinition) -> Boolean) = Tables.get("clue_steps").rows().first { it.string("tier") == "medium" && condition(it) }

    @Test
    fun `Coordinates need the right tools`() {
        val row = row { it.string("type") == "coordinate" && it.int("radius") == 0 }
        val player = createPlayer(row.tileList("tiles").first())
        player.start(row)
        player.inventory.add("spade")
        player.itemOption("Dig", "spade")
        tick(4)
        assertTrue(player.inventory.contains(row.rowId))
        for (tool in listOf("sextant", "watch", "chart")) {
            player.inventory.add(tool)
        }
        player.itemOption("Dig", "spade")
        tick(4)
        assertTrue(player.inventory.contains("scroll_box_medium"))
    }

    @Test
    fun `Challenge has to be answered`() {
        val row = row { it.itemOrNull("challenge") != null }
        val challenge = row.item("challenge")
        val player = createPlayer(Tile(3221, 3218))
        player.start(row)
        val npc = createNPC(row.npc("npc"), Tile(3222, 3218))
        player.npcOption(npc, "Talk-to")
        tick(2)
        player.skipDialogues()
        tick()
        assertTrue(player.inventory.contains(challenge))
        assertTrue(player.inventory.contains(row.rowId))

        val answer = Tables.int("clue_challenges.$challenge.answer")
        for (attempt in listOf(answer + 1, answer)) {
            player.npcOption(npc, "Talk-to")
            tick(2)
            player.skipDialogues()
            player.intEntry(attempt)
            tick()
            player.skipDialogues()
            tick()
            assertEquals(attempt != answer, player.inventory.contains(challenge))
        }
        assertFalse(player.inventory.contains(row.rowId))
    }

    @Test
    fun `Locked search needs the key`() {
        val row = row { it.itemOrNull("key") != null }
        val key = row.item("key")
        val tile = row.tileList("tiles").first()
        val target = GameObjects.at(tile).first { obj -> obj.def.options?.any { it == "Search" || it == "Open" } == true }
        val side = tile.toCuboid(4).first { get<StepValidator>().canFit(it, CollisionStrategies.Normal, 1, 0) && ObjectTargetStrategy(target).reached(Player(tile = it)) }
        val player = createPlayer(side)
        player.start(row)
        val option = target.def.options!!.first { it == "Search" || it == "Open" }!!
        player.objectOption(target, option)
        tick(4)
        assertTrue(player.inventory.contains(row.rowId))
        player.inventory.add(key)
        player.objectOption(target, option)
        tick(4)
        assertFalse(player.inventory.contains(row.rowId))
        assertFalse(player.inventory.contains(key))
    }

    @Test
    fun `Keys drop while on the step`() {
        val row = row { it.itemOrNull("key") != null }
        val player = createPlayer(Tile(3221, 3218))
        for (clue in listOf(true, false)) {
            player.inventory.clear()
            if (clue) {
                player.start(row)
            }
            val npc = createNPC(row.npcList("key_npcs").first(), Tile(3222, 3218))
            npc.damageDealers[player] = 100
            npc.levels.set(Skill.Constitution, 0)
            tick(8)
            assertEquals(clue, FloorItems.removeKey(row.item("key")))
        }
    }

    @Test
    fun `Keys drop when a familiar did most of the damage`() {
        val row = row { it.itemOrNull("key") != null }
        val player = createPlayer(Tile(3221, 3218))
        player.levels.set(Skill.Summoning, 99)
        player.start(row)
        player.summonFamiliar(NPCDefinitions.get("spirit_wolf_familiar"), restart = false)
        tick(2)
        val npc = createNPC(row.npcList("key_npcs").first(), Tile(3222, 3218))
        npc.damageDealers[player] = 10
        npc.damageDealers[player.follower!!] = 100
        npc.levels.set(Skill.Constitution, 0)
        tick(8)
        assertTrue(FloorItems.removeKey(row.item("key")))
    }

    private fun FloorItems.removeKey(key: String): Boolean {
        val item = Tile(3221, 3218).toCuboid(3).flatMap { at(it) }.firstOrNull { it.id == key } ?: return false
        return remove(item)
    }

    @Test
    fun `Sextant gives coordinates once lined up`() {
        val row = row { it.string("type") == "coordinate" && it.int("radius") == 0 }
        val player = createPlayer(row.tileList("tiles").first())
        for (tool in listOf("sextant", "watch", "chart")) {
            player.inventory.add(tool)
        }
        player.itemOption("Look through", "sextant")
        tick()
        assertTrue(player.hasOpen("clue_sextant"))
        player["sextant_horizon"] = 1
        player.interfaceOption("clue_sextant", "location", "Get Location")
        assertTrue(player.containsMessage("You need to get the horizon"))
        repeat(7) {
            player.interfaceOption("clue_sextant", "tilt_up", "Tilt Up")
        }
        player["sextant_sun"] = 30
        player.interfaceOption("clue_sextant", "left", "Left")
        player.interfaceOption("clue_sextant", "location", "Get Location")
        tick()
        assertTrue(player.hasOpen("dialogue_message4") || player.hasOpen("dialogue_message3"))
    }
}

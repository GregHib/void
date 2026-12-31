package content.activity.treasure_trails

import WorldTest
import net.pearx.kasechange.toSnakeCase
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.StepValidator
import org.rsmod.game.pathfinder.collision.CollisionStrategies
import skipDialogues
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.FontDefinitions
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.move.target.ObjectTargetStrategy
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.drop.ItemDrop
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.event.wildcardEquals
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.canFit
import world.gregs.voidps.type.Tile

/**
 * Checks every clue can be solved with what's in the world
 */
class ClueStepsTest : WorldTest() {

    override var loadNpcs = true

    private val rows: List<RowDefinition>
        get() = Tables.get("clue_steps").rows()

    private fun problems(block: MutableList<String>.() -> Unit) = assertEquals("", buildList(block).joinToString("\n"))

    @Test
    fun `Searches match a single object`() = problems {
        for (row in rows.filter { it.string("type") == "search" }) {
            for (tile in row.tileList("tiles")) {
                val matches = GameObjects.at(tile).filter { obj -> obj.def.options?.any { it == "Search" || it == "Open" } == true && !obj.def.name.contains("door", true) }
                if (matches.size != 1) {
                    add("${row.rowId} $tile ${matches.map { it.def.name }}")
                }
            }
        }
    }

    @Test
    fun `Searches can be reached`() = problems {
        val steps = get<StepValidator>()
        for (row in rows.filter { it.string("type") == "search" }) {
            val reached = row.tileList("tiles").any { tile ->
                val target = GameObjects.at(tile).firstOrNull { obj -> obj.def.options?.any { it == "Search" || it == "Open" } == true } ?: return@any false
                val strategy = ObjectTargetStrategy(target)
                tile.toCuboid(4).any { steps.canFit(it, CollisionStrategies.Normal, 1, 0) && strategy.reached(Player(tile = it)) }
            }
            if (!reached) {
                add("${row.rowId} ${row.tileList("tiles")}")
            }
        }
    }

    @Test
    fun `Digs are on ground that can be stood on`() = problems {
        val steps = get<StepValidator>()
        for (row in rows.filter { it.string("type") in setOf("map", "dig", "coordinate") }) {
            for (tile in row.tileList("tiles")) {
                val radius = row.int("radius")
                val fits = (-radius..radius).any { x -> (-radius..radius).any { y -> steps.canFit(tile.add(x, y), CollisionStrategies.Normal, 1, 0) } }
                if (!fits) {
                    add("${row.rowId} $tile")
                }
            }
        }
    }

    @Test
    fun `People are in the world to talk to`() = problems {
        val spawned = NPCs.mapTo(mutableSetOf()) { it.id }
        for (row in rows.filter { it.string("type") == "npc" }) {
            val npc = row.npc("npc")
            if (npc !in spawned) {
                add("${row.rowId} $npc isn't spawned")
            }
        }
    }

    @Test
    fun `Talking to anyone asked for responds to the clue`() = problems {
        for (row in rows.filter { it.string("type") == "npc" }) {
            for (id in listOf(row.npc("npc")) + (row.npcListOrNull("npc_copies") ?: emptyList())) {
                // Transformed npcs only offer to talk once a player is far enough in a quest
                val option = NPCDefinitions.get(id).options.firstOrNull { it?.startsWith("Talk") == true } ?: continue
                val player = createPlayer(Tile(3221, 3218), "${row.rowId}_$id")
                player.inventory.add(row.rowId)
                val npc = createNPC(id, Tile(3222, 3218))
                player.npcOption(npc, option)
                tick(2)
                player.skipDialogues()
                val handed = listOfNotNull(row.itemOrNull("challenge"), row.itemOrNull("puzzle"))
                if (handed.none { player.inventory.contains(it) } && player.inventory.contains(row.rowId)) {
                    add("${row.rowId} $id ignores the clue")
                }
                NPCs.remove(npc)
            }
        }
    }

    @Test
    fun `Searching anywhere asked for finds the next clue`() = problems {
        for (row in rows.filter { it.string("type") == "search" }) {
            for ((index, tile) in row.tileList("tiles").withIndex()) {
                val target = GameObjects.at(tile).first { obj -> obj.def.options?.any { it == "Search" || it == "Open" } == true && !obj.def.name.contains("door", true) }
                val start = target.tile.toCuboid(4).first { get<StepValidator>().canFit(it, CollisionStrategies.Normal, 1, 0) && ObjectTargetStrategy(target).reached(Player(tile = it)) }
                val player = createPlayer(start, "${row.rowId}_$index")
                player.inventory.add(row.rowId)
                row.itemOrNull("key")?.let { player.inventory.add(it) }
                player.objectOption(target, target.def.options!!.first { it == "Search" || it == "Open" }!!)
                tick(4)
                if (player.inventory.contains(row.rowId)) {
                    add("${row.rowId} ${target.id} $tile finds nothing")
                }
            }
        }
    }

    @Test
    fun `Emotes can be performed in the clothes asked for`() = problems {
        val emotes = InterfaceDefinitions.get("emotes").components!!.values.flatMap { it.options?.toList() ?: emptyList() }.mapNotNull { it?.toSnakeCase() }
        val items = (0 until ItemDefinitions.size).mapNotNull { ItemDefinitions.getOrNull(it)?.stringId }
        for (row in rows.filter { it.string("type") == "emote" }) {
            if (Areas.getOrNull(row.string("area")) == null) {
                add("${row.rowId} area ${row.string("area")}")
            }
            for (emote in listOfNotNull(row.string("emote"), row.stringOrNull("second_emote"))) {
                if (emote !in emotes) {
                    add("${row.rowId} emote $emote")
                }
            }
            for (id in row.stringListOrNull("equipment") ?: emptyList()) {
                val found = items.filter { wildcardEquals(id, it) }
                if (found.isEmpty() || found.none { ItemDefinitions.get(it).options.any { option -> option == "Wear" || option == "Wield" } }) {
                    add("${row.rowId} can't wear $id")
                }
            }
        }
    }

    @Test
    fun `Scrolls have something to read`() = problems {
        for (row in rows) {
            val map = row.stringOrNull("interface")
            if (map == null && row.string("type") != "compass" && row.stringOrNull("text") == null) {
                add("${row.rowId} has no text")
            }
            if (get<FontDefinitions>().get("q8_full").splitLines(row.stringOrNull("text") ?: "", 250).size > 8) {
                add("${row.rowId} doesn't fit on the scroll")
            }
            if (map != null && InterfaceDefinitions.getOrNull(map) == null) {
                add("${row.rowId} missing $map")
            }
            val challenge = row.itemOrNull("challenge") ?: continue
            if (Tables.intOrNull("clue_challenges.$challenge.answer") == null) {
                add("${row.rowId} missing answer for $challenge")
            }
        }
    }

    @Test
    fun `Locked searches have someone to drop the key`() = problems {
        for (row in rows.filter { it.itemOrNull("key") != null }) {
            for (npc in row.npcList("key_npcs")) {
                if (NPCDefinitions.getOrNull(npc)?.options?.contains("Attack") != true) {
                    add("${row.rowId} can't kill $npc")
                }
            }
        }
    }

    @Test
    fun `Every step can be handed out`() {
        val drops = get<DropTables>()
        for (tier in listOf("easy", "medium", "hard")) {
            val pool = drops.getValue("${tier}_clue_steps")
            assertEquals(rows.filter { it.string("tier") == tier }.map { it.rowId }.toSet(), pool.drops.map { (it as ItemDrop).id }.toSet())
            assertEquals(pool.roll, pool.drops.size)
        }
    }
}

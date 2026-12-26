package content.achievement

import WorldTest
import dialogueOption
import interfaceOption
import itemOption
import npcOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import world.gregs.voidps.engine.client.variable.BitwiseValues
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.SettingsReload
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import java.util.Properties
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TaskRewardsTest : WorldTest() {

    @AfterEach
    fun resetSkipping() {
        skipMissing(false)
    }

    private fun skipMissing(skip: Boolean) {
        val properties = Properties()
        properties.putAll(settings)
        properties["quests.requirements.skipMissing"] = skip.toString()
        Settings.load(properties)
        SettingsReload.now()
    }

    private fun setTasks(area: Int, difficulty: Int): List<String> {
        val tasks = mutableListOf<String>()
        Tasks.forEach(area) {
            if (definition["task_sprite_offset", -1] == area && definition["task_difficulty", 0] == difficulty) {
                tasks.add(definition.stringId)
            }
            null
        }
        return tasks
    }

    private fun complete(player: Player, area: Int, difficulty: Int, skip: (String) -> Boolean = { false }) {
        for (task in setTasks(area, difficulty)) {
            if (!skip(task)) {
                player[task] = true
            }
        }
    }

    @Test
    fun `Every set task has a variable and every set has tasks`() {
        for (row in Tables.get("task_rewards").rows()) {
            val tasks = setTasks(row.int("area"), row.int("difficulty"))
            assertTrue(tasks.isNotEmpty(), "No tasks for ${row.rowId}")
            for (task in tasks) {
                assertNotNull(VariableDefinitions.get(task), "Missing variable '$task' in ${row.rowId}")
            }
            for (lamp in row.itemList("lamps")) {
                assertNotNull(Rows.getOrNull("task_lamps.$lamp"), "Missing lamp $lamp")
            }
        }
        val claimed = VariableDefinitions.get("task_rewards_claimed")!!.values as BitwiseValues
        assertEquals(Tables.get("task_rewards").rows().map { it.rowId }, claimed.values)
    }

    @TestFactory
    fun `Set rewards are claimed from their taskmaster`() = mapOf(
        "varrock_easy" to Pair("rat_burgiss", null),
        "falador_easy" to Pair("redbeard_frank_port_sarim", 4),
        "falador_medium" to Pair("chemist_rimmington", 3),
        "seers_village_easy" to Pair("seer_seers_village", null),
        "seers_village_medium" to Pair("stankers", 3),
        "seers_village_hard" to Pair("sir_kay_camelot_castle", null),
        "ardougne_easy" to Pair("doctor_orbon", null),
        "ardougne_medium" to Pair("town_crier_ardougne", 4),
        "karamja_medium" to Pair("kaleb_paramaya_shilo_village", null),
        "karamja_hard" to Pair("jungle_forester_2", null),
        "fremennik_easy" to Pair("council_workman_rellekka", 2),
    ).map { (set, taskmaster) ->
        val (npc, menuOption) = taskmaster
        dynamicTest(set) {
            val row = Rows.get("task_rewards.$set")
            val player = createPlayer(emptyTile, set.replace("_village", "").take(12))
            val previous = row.stringOrNull("previous")
            if (previous != null) {
                player.addVarbit("task_rewards_claimed", previous)
                player.inventory.add(Rows.get("task_rewards.$previous").item("item"))
            }
            complete(player, row.int("area"), row.int("difficulty"))
            val target = createNPC(npc, emptyTile.addX(1))
            player.npcOption(target, "Talk-to")
            tick(2)
            player.claim(menuOption)

            assertTrue(player.containsVarbit("task_rewards_claimed", set))
            assertEquals(1, player.inventory.count(row.item("item")))
            assertEquals(1, player.inventory.count(row.itemList("lamps").first()))
            if (previous != null) {
                assertEquals(0, player.inventory.count(Rows.get("task_rewards.$previous").item("item")))
            }
        }
    }

    private fun Player.claim(menuOption: Int? = null) {
        skipDialogues()
        if (menuOption != null) {
            dialogueOption(menuOption) // "I'd like to talk about Tasks."
            skipDialogues()
        }
        dialogueOption(2) // "Can I claim any rewards from you?"
        skipDialogues()
        tick()
    }

    @Test
    fun `Unfinished set can't be claimed`() {
        val player = createPlayer(emptyTile, "unfinished")
        val tasks = setTasks(2, 2)
        complete(player, 2, 2) { it == tasks.first() }
        val npc = createNPC("rat_burgiss", emptyTile.addX(1))
        player.npcOption(npc, "Talk-to")
        tick(2)
        player.claim()

        assertFalse(player.containsVarbit("task_rewards_claimed", "varrock_easy"))
        assertEquals(0, player.inventory.count("varrock_armour_1"))
    }

    @Test
    fun `Tasks with missing content don't block a set when skipping is enabled`() {
        val player = createPlayer(emptyTile)
        complete(player, 2, 5) { it == "nomadness_task" }

        assertFalse(Tasks.setCompleted(player, 2, 5))
        skipMissing(true)
        assertTrue(Tasks.setCompleted(player, 2, 5))
        player["mind_your_back_task"] = false
        assertFalse(Tasks.setCompleted(player, 2, 5))
    }

    @Test
    fun `Lost reward is replaced without another lamp`() {
        val player = createPlayer(emptyTile, "replace")
        player.addVarbit("task_rewards_claimed", "varrock_easy")
        val npc = createNPC("rat_burgiss", emptyTile.addX(1))
        repeat(2) {
            player.npcOption(npc, "Talk-to")
            tick(2)
            player.claim()
        }

        assertEquals(1, player.inventory.count("varrock_armour_1"))
        assertEquals(0, player.inventory.count("antique_lamp_easy_varrock_tasks"))
    }

    @Test
    fun `Lamp needs an unboosted level`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("antique_lamp_easy_varrock_tasks")
        player.levels.set(Skill.Mining, 40)

        player.itemOption("Rub", "antique_lamp_easy_varrock_tasks")
        player.select("mining")
        assertEquals(1, player.inventory.count("antique_lamp_easy_varrock_tasks"))

        player.skipDialogues()
        player.experience.set(Skill.Mining, Level.experience(Skill.Mining, 30))
        player.itemOption("Rub", "antique_lamp_easy_varrock_tasks")
        player.select("mining")
        assertEquals(0, player.inventory.count("antique_lamp_easy_varrock_tasks"))
        assertEquals(Level.experience(Skill.Mining, 30) + 1000.0, player.experience.get(Skill.Mining), 0.1)
    }

    private fun Player.select(skill: String) {
        interfaceOption("skill_stat_advance", skill, "Select", optionIndex = 0)
        interfaceOption("skill_stat_advance", "confirm", "Confirm")
    }

    @Test
    fun `Lost rewards are replaced with the best one earned`() {
        val player = createPlayer(emptyTile, "best")
        player.addVarbit("task_rewards_claimed", "varrock_easy")
        player.addVarbit("task_rewards_claimed", "varrock_medium")
        val npc = createNPC("rat_burgiss", emptyTile.addX(1))
        player.npcOption(npc, "Talk-to")
        tick(2)
        player.claim()

        assertEquals(0, player.inventory.count("varrock_armour_1"))
        assertEquals(1, player.inventory.count("varrock_armour_2"))
    }
}

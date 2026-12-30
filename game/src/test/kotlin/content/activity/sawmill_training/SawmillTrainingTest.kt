package content.activity.sawmill_training

import WorldTest
import containsMessage
import dialogueOption
import intEntry
import interfaceOption
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import itemOnItem
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.encode.interfaceText
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

internal class SawmillTrainingTest : WorldTest() {

    private val door = Tile(3311, 3491)
    private val board = Tile(3315, 3493)
    private val stack = Tile(3316, 3495)
    private val hopper = Tile(3323, 3501)
    private val tray = Tile(3324, 3494)
    private val bench = Tile(3323, 3491)
    private val cart = Tile(3317, 3489)
    private val types = listOf("short", "long", "diagonal", "tooth", "groove", "curved")

    /**
     * Rolls [first] then [second] over and over for the two sides of a plank.
     */
    private fun rolls(first: Int, second: Int) {
        setRandom(object : FakeRandomProxy() {
            var index = 0
            override fun nextInt(until: Int): Int = (if (index++ % 2 == 0) first else second).coerceAtMost(until - 1)
        })
    }

    private abstract class FakeRandomProxy : Random() {
        override fun nextBits(bitCount: Int) = 0
    }

    private fun worker(name: String, tile: Tile = Tile(3317, 3493), job: Boolean = true): Player {
        val player = createPlayer(tile, name)
        player.levels.set(Skill.Woodcutting, 80)
        player.experience.set(Skill.Woodcutting, Level.experience(80))
        if (job) {
            for (type in types) {
                player["sawmill_target_$type"] = 1
            }
            player["sawmill_offers"] = true
            player["sawmill_job"] = true
        }
        return player
    }

    private fun Player.cut(cut: String, option: String) {
        tele(Tile(3323, 3490))
        tick(2)
        objectOption(GameObjects.find(bench, "sawmill_workbench"), "Cut-planks")
        tickIf(10) { !hasOpen("sawmill_workbench") }
        interfaceOption("sawmill_workbench", cut, option)
        tick(1)
    }

    private fun Player.openDoor() {
        objectOption(GameObjects.find(door, "door_737_closed"), "Open")
        tick(3)
    }

    @Test
    fun `The area follows the fence`() {
        val area = Areas["sawmill_training"]
        for (inside in listOf(Tile(3312, 3490), Tile(3313, 3493), Tile(3314, 3491), Tile(3315, 3492), Tile(3325, 3492), Tile(3325, 3501), Tile(3320, 3502), Tile(3316, 3498), Tile(3319, 3499), Tile(3318, 3491), Tile(3324, 3490))) {
            assertTrue(inside in area, "$inside should be inside")
        }
        for (outside in listOf(Tile(3311, 3491), Tile(3318, 3488), Tile(3326, 3492), Tile(3322, 3503), Tile(3315, 3501), Tile(3312, 3498), Tile(3302, 3492))) {
            assertFalse(outside in area, "$outside should be outside")
        }
    }

    @Test
    fun `Entering needs 80 woodcutting`() {
        val player = createPlayer(door, "sawmill-level")
        player.levels.set(Skill.Woodcutting, 79)
        player.openDoor()
        assertNotNull(player.dialogue)
        assertEquals(door, player.tile)
    }

    @Test
    fun `Nothing made of wood or for summoning comes in`() {
        for ((index, item) in listOf("logs", "oak_logs_noted", "plank", "spirit_wolf_pouch", "howl_scroll", "ice_amulet").withIndex()) {
            val player = worker("sawmill-item$index", door, job = false)
            player.inventory.add(item)
            player.openDoor()
            assertNotNull(player.dialogue, item)
            assertEquals(door, player.tile, item)
        }
    }

    @Test
    fun `Entering shows the job overlay and leaving hides it`() {
        val player = worker("sawmill-enter", door, job = false)
        for (type in types) {
            player["sawmill_target_$type"] = 1
        }
        player["sawmill_job"] = true
        player.interfaces.close("sawmill_job_overlay")
        player.inventory.add("saw")
        player.openDoor()
        tick(2)
        assertEquals(door.addX(1), player.tile)
        assertTrue(player.hasOpen("sawmill_job_overlay"))

        tick(3)
        player.openDoor()
        tick(2)
        assertEquals(door, player.tile)
        assertFalse(player.hasOpen("sawmill_job_overlay"))
        assertTrue(player.inventory.contains("saw"))
        assertTrue(player["sawmill_job", false])
    }

    @Test
    fun `Leaving with wood means handing it over`() {
        val player = worker("sawmill-leave", door.addX(1))
        player.inventory.add("logs", 3)
        player.inventory.add("groove_plank")
        player.inventory.add("saw")

        player.openDoor()
        player.skipDialogues()
        player.dialogueOption(2)
        tick(3)
        assertEquals(door.addX(1), player.tile)
        assertEquals(3, player.inventory.count("logs"))

        player.openDoor()
        player.skipDialogues()
        player.dialogueOption(1)
        tick(4)
        assertEquals(door, player.tile)
        assertEquals(1, player.inventory.count)
        assertTrue(player.inventory.contains("saw"))
    }

    @Test
    fun `Teleporting out loses the wood but not the progress`() {
        val player = worker("sawmill-teleport")
        player["sawmill_planks"] = 20
        player["sawmill_cart_tooth"] = 7
        player.inventory.add("logs", 5)
        player.inventory.add("plank_2", 5)
        tick(1)
        player.tele(3213, 3428)
        tick(2)
        assertTrue(player.inventory.isEmpty())
        assertFalse(player.hasOpen("sawmill_job_overlay"))
        assertEquals(20, player["sawmill_planks", 0])
        assertEquals(7, player["sawmill_cart_tooth", 0])
        assertTrue(player["sawmill_job", false])
    }

    @Test
    fun `Offers always fit what can be stored`() {
        setRandom(Random(1532))
        val player = worker("sawmill-offers", job = false)
        repeat(500) {
            player["sawmill_offers"] = false
            player.interfaces.open("sawmill_job_board")
            for ((prefix, cuts) in listOf("sawmill_target" to 60, "sawmill_large" to 115)) {
                val planks = types.associateWith { SawmillJobBoard.planks(player["${prefix}_$it", 0]) }
                assertEquals(planks["short"], planks["long"])
                assertTrue(planks.getValue("groove") - planks.getValue("tooth") in listOf(5, 10, 15), "$planks")
                assertTrue(planks.values.all { it in 5..80 }, "$planks")
                val total = planks.getValue("short") + planks.getValue("diagonal") / 2.0 + planks.getValue("groove") + planks.getValue("curved")
                assertTrue(total in cuts.toDouble()..cuts + 5.0, "$planks")
            }
            player.interfaces.close("sawmill_job_board")
        }
    }

    @Test
    fun `Every menu can be closed`() {
        val player = worker("sawmill-close")
        for (id in listOf("sawmill_job_board", "sawmill_workbench", "sawmill_cart")) {
            player.interfaces.open(id)
            player.interfaceOption(id, "close", "Close")
            tick(1)
            assertFalse(player.hasOpen(id), id)
        }
        assertFalse(player.hasOpen("sawmill_cart_side"))
    }

    @Test
    fun `Taking the large job uses its offer`() {
        setRandom(Random(7))
        val player = worker("sawmill-large", job = false)
        val target = GameObjects.find(board, "sawmill_job_board")
        player.objectOption(target, "Look-at")
        tick(4)
        assertTrue(player.hasOpen("sawmill_job_board"))
        val offer = types.map { player["sawmill_large_$it", 0] }

        player.interfaceOption("sawmill_job_board", "large_accept", "Take Job")
        tick(1)

        assertTrue(player["sawmill_job", false])
        assertTrue(player["sawmill_large_job", false])
        assertEquals(offer, types.map { player["sawmill_target_$it", 0] })
        assertTrue(player.hasOpen("sawmill_job_overlay"))

        player.objectOption(target, "Take-job(quick)")
        tick(4)
        assertTrue(player.containsMessage("You already have a job!"))
        assertTrue(player["sawmill_large_job", false])
    }

    @Test
    fun `The job not taken shows its offer instead of placeholder text`() {
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        try {
            val (player, client) = createClient("sawmill-other-job")
            for ((index, type) in types.withIndex()) {
                player["sawmill_large_$type"] = index + 1
            }
            player["sawmill_offers"] = true
            player["sawmill_job"] = true
            player.interfaces.open("sawmill_job_board")
            val offer = "10 x Short Plank<br>15 x Long Plank<br>20 x Diagonal Plank<br>25 x Tooth Plank<br>30 x Groove Plank<br>35 x Curved Plank"
            verify { client.interfaceText(InterfaceDefinitions.getComponent("sawmill_job_board", "large_text")!!.id, offer) }

            player.interfaces.close("sawmill_job_board")
            player["sawmill_large_job"] = true
            player.interfaces.open("sawmill_job_board")
            verify { client.interfaceText(InterfaceDefinitions.getComponent("sawmill_job_board", "quick_text")!!.id, "") }
        } finally {
            unmockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        }
    }

    @Test
    fun `Logs are taken one every two ticks until full`() {
        val player = worker("sawmill-logs", stack.addX(1))
        player.inventory.add("saw", 24)
        player.objectOption(GameObjects.find(stack, "sawmill_log_stack"), "Take-logs(many)")
        tickIf { player.inventory.count("logs") == 0 }
        tick(2)
        assertEquals(2, player.inventory.count("logs"))
        tick(10)
        assertEquals(4, player.inventory.count("logs"))
        assertTrue(player.containsMessage("You start selecting suitable logs from the pile."))
        assertTrue(player.containsMessage("Your inventory is full."))

        player.objectOption(GameObjects.find(stack, "sawmill_log_stack"), "Return-logs")
        tick(2)
        assertEquals(0, player.inventory.count("logs"))
    }

    @Test
    fun `Logs can't be taken without a job`() {
        val player = worker("sawmill-jobless", stack.addX(1), job = false)
        player.objectOption(GameObjects.find(stack, "sawmill_log_stack"), "Take-log")
        tick(4)
        assertTrue(player.inventory.isEmpty())
        assertNotNull(player.dialogue)
    }

    @Test
    fun `The hopper stops at 126 planks`() {
        val player = worker("sawmill-hopper", hopper.addY(-1))
        player["sawmill_planks"] = 121
        player.inventory.add("logs", 5)
        player.objectOption(GameObjects.find(hopper, "sawmill_hopper"), "Load-logs(many)")
        tick(12)
        assertEquals(125, player["sawmill_planks", 0])
        assertEquals(3, player.inventory.count("logs"))
        assertTrue(player.containsMessage("The conveyor belt is full."))
    }

    @Test
    fun `Each log makes two planks`() {
        val player = worker("sawmill-planks", hopper.addY(-1))
        player.inventory.add("logs", 2)
        player.objectOption(GameObjects.find(hopper, "sawmill_hopper"), "Load-logs(many)")
        tick(8)
        assertEquals(4, player["sawmill_planks", 0])
        assertTrue(player.containsMessage("You have no logs to put on the conveyor belt."))

        player.tele(tray.addX(-1))
        tick(2)
        player.objectOption(GameObjects.find(tray, "sawmill_plank_stack"), "Take-plank(many)")
        tick(8)
        assertEquals(4, player.inventory.count("plank_2"))
        assertEquals(0, player["sawmill_planks", 0])
    }

    @Test
    fun `Every cut fills the cart and gives experience`() {
        val expected = mapOf("straight" to 15.0, "diagonal" to 18.0, "tooth_and_groove" to 25.0, "curve" to 22.0)
        for ((cut, xp) in expected) {
            val player = worker("sawmill-$cut")
            player.inventory.add("saw")
            player.inventory.add("plank_2", 6)
            val before = player.experience.get(Skill.Woodcutting)
            player.cut(cut, "Make 5")
            tick(12)
            assertEquals(1, player.inventory.count("plank_2"), cut)
            assertEquals(xp * 5, player.experience.get(Skill.Woodcutting) - before, 0.01, cut)
            val planks = Tables.get("sawmill_cuts").rows().first { it.rowId == cut }.itemList("planks")
            assertEquals(5 * planks.size, types.sumOf { player["sawmill_cart_$it", 0] }, cut)
        }
    }

    @Test
    fun `A crystal saw doubles experience and lumberjack clothes add to it`() {
        val player = worker("sawmill-crystal")
        player.inventory.add("crystal_saw")
        player.inventory.add("plank_2")
        player.equipment.set(EquipSlot.Hat.index, "lumberjack_hat")
        player.equipment.set(EquipSlot.Chest.index, "lumberjack_top")
        player.equipment.set(EquipSlot.Legs.index, "lumberjack_legs")
        player.equipment.set(EquipSlot.Feet.index, "lumberjack_boots")
        val before = player.experience.get(Skill.Woodcutting)
        player.cut("tooth_and_groove", "Make 1")
        tick(4)
        assertEquals(51.2, player.experience.get(Skill.Woodcutting) - before, 0.06)
        assertTrue(player.inventory.contains("crystal_saw"))
    }

    @Test
    fun `Ruining one side keeps the other but gives no experience`() {
        val player = worker("sawmill-half")
        player.inventory.add("saw")
        player.inventory.add("plank_2")
        val before = player.experience.get(Skill.Woodcutting)
        rolls(255, 0)
        player.cut("tooth_and_groove", "Make 1")
        tick(4)
        assertEquals(1, player["sawmill_cart_tooth", 0] + player["sawmill_cart_groove", 0])
        assertEquals(0, player.inventory.count("plank_2"))
        assertEquals(before, player.experience.get(Skill.Woodcutting))
        assertTrue(player.containsMessage("You accidentally ruin one side of the plank."))
    }

    @Test
    fun `Ruining the whole plank leaves nothing`() {
        val player = worker("sawmill-ruin")
        player.inventory.add("saw")
        player.inventory.add("plank_2")
        rolls(255, 255)
        player.cut("curve", "Make All")
        tick(6)
        assertEquals(0, player["sawmill_cart_curved", 0])
        assertEquals(1, player.inventory.count)
        assertTrue(player.containsMessage("You accidentally ruin the plank."))
        assertTrue(player.containsMessage("You have run out of planks."))
    }

    @Test
    fun `Cutting needs a saw`() {
        val player = worker("sawmill-sawless")
        player.inventory.add("plank_2")
        player.cut("curve", "Make 1")
        tick(4)
        assertEquals(1, player.inventory.count("plank_2"))
        assertTrue(player.containsMessage("You need a saw to cut the planks."))
    }

    @Test
    fun `Planks the cart can't hold go in the inventory`() {
        val player = worker("sawmill-overflow")
        player.inventory.add("saw")
        player.inventory.add("plank_2", 27)
        player["sawmill_cart_diagonal"] = 126
        player.cut("diagonal", "Make 1")
        tick(4)
        assertEquals(127, player["sawmill_cart_diagonal", 0])
        assertEquals(1, player.inventory.count("diagonal_cut_plank"))

        player.cut("diagonal", "Make All")
        tick(6)
        assertEquals(26, player.inventory.count("plank_2"))
        assertTrue(player.containsMessage("Your inventory is full."))
    }

    @Test
    fun `Planks come out of the cart and go back in`() {
        val player = worker("sawmill-cart", Tile(3317, 3492))
        player["sawmill_cart_groove"] = 40
        player.objectOption(GameObjects.find(cart, "sawmill_cart"), "Inspect")
        tick(4)
        assertTrue(player.hasOpen("sawmill_cart"))
        assertTrue(player.hasOpen("sawmill_cart_side"))

        player.interfaceOption("sawmill_cart", "groove", "Withdraw 10")
        tick(1)
        assertEquals(30, player["sawmill_cart_groove", 0])
        assertEquals(10, player.inventory.count("groove_plank"))

        player.interfaceOption("sawmill_cart", "groove", "Withdraw X")
        player.intEntry(500)
        tick(1)
        assertEquals(12, player["sawmill_cart_groove", 0])
        assertEquals(28, player.inventory.count("groove_plank"))
        assertTrue(player.containsMessage("You can't carry that many."))

        player["sawmill_cart_groove"] = 60
        player.interfaceOption("sawmill_cart_side", "inventory", "Deposit-All", item = Item("groove_plank"), slot = 0)
        tick(1)
        assertEquals(63, player["sawmill_cart_groove", 0])
        assertEquals(25, player.inventory.count("groove_plank"))
    }

    @Test
    fun `An unfinished order can't be handed in`() {
        val player = worker("sawmill-unfinished")
        val overseer = createNPC("overseer", player.tile.addY(1))
        for (type in types) {
            player["sawmill_cart_$type"] = 10
        }
        player["sawmill_cart_curved"] = 9
        player.npcOption(overseer, "Finish job")
        tick(2)
        player.dialogueOption(1)
        tick(1)
        assertTrue(player["sawmill_job", false])
        assertEquals(10, player["sawmill_cart_short", 0])
        assertEquals(Level.experience(80), player.experience.get(Skill.Woodcutting))
    }

    @Test
    fun `Finished jobs pay out and clear the cart`() {
        for ((large, xp) in listOf(false to 4395.0, true to 8580.0)) {
            val player = worker("sawmill-finish-$large")
            val overseer = createNPC("overseer", player.tile.addY(1))
            player["sawmill_large_job"] = large
            for (type in types) {
                player["sawmill_cart_$type"] = 12
            }
            player.npcOption(overseer, "Finish job")
            tick(2)
            player.dialogueOption(1)
            tick(1)
            player.skipDialogues()
            assertFalse(player["sawmill_job", false])
            assertFalse(player["sawmill_offers", false])
            assertFalse(player.hasOpen("sawmill_job_overlay"))
            assertTrue(types.all { player["sawmill_cart_$it", 0] == 0 })
            assertEquals(xp, player.experience.get(Skill.Woodcutting) - Level.experience(80), 0.01)
            assertEquals(large, player["double_jointed_task", false])
        }
    }

    @Test
    fun `Planks can't be used for fires and fires can't be lit`() {
        val player = worker("sawmill-fire")
        player.levels.set(Skill.Firemaking, 50)
        player.inventory.add("tinderbox")
        player.inventory.add("logs")
        player.itemOnItem("tinderbox", "logs")
        tick(3)
        assertTrue(player.containsMessage("You can't light a fire here."))
        assertTrue(player.inventory.contains("logs"))
    }

    /**
     * What 27 planks make at levels 80 to 99: https://runescape.wiki/w/Sawmill_training?oldid=3678029
     */
    @Test
    fun `Cuts succeed as often as they should`() {
        setRandom(Random(80))
        val expected = mapOf("short_plank" to 20.0..26.0, "diagonal_cut_plank" to 48.0..54.0, "tooth_plank" to 18.0..22.0, "groove_plank" to 19.0..23.0, "curved_plank" to 17.0..24.0)
        for (row in Tables.get("sawmill_cuts").rows()) {
            val chances = listOfNotNull(row.intRange("chance"), row.intRangeOrNull("second_chance"))
            for (level in 80..99) {
                val made = mutableMapOf<String, Double>()
                for ((index, plank) in row.itemList("planks").withIndex()) {
                    val average = (0 until 27 * TRIALS).count { Level.success(level, chances[index]) } / TRIALS.toDouble()
                    made[plank] = made.getOrDefault(plank, 0.0) + average
                }
                for ((plank, average) in made) {
                    val range = expected[plank] ?: continue
                    assertTrue(average > range.start - 0.5 && average < range.endInclusive + 0.5, "$plank at $level: $average")
                }
            }
        }
    }

    private companion object {
        const val TRIALS = 2000
    }
}

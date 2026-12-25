package content.area.fremennik_province.rellekka

import WorldTest
import containsMessage
import content.entity.player.inv.item.tradeable
import dialogueContinue
import dialogueOption
import interfaceOption
import itemOnItem
import itemOnObject
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.engine.timer.setCurrentTime
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import java.util.concurrent.TimeUnit

class EnchantedLyreTest : WorldTest() {

    private val altar = Tile(2626, 3598)

    private fun fremennik(tile: Tile = emptyTile, vararg items: String): Player {
        val player = createPlayer(tile, "lyre_player")
        player["fremennik_trials"] = "completed"
        for (item in items) {
            player.inventory.add(item)
        }
        return player
    }

    private fun Player.offer(fish: String) {
        itemOnObject(GameObjects.find(altar, "strange_altar"), inventory.indexOf(fish))
        tickIf { dialogue == null }
    }

    private fun Player.lyre() = inventory.items.first { it.id.contains("lyre") }.id

    private fun assertArrived(player: Player, area: String) {
        tick(8)
        assertTrue(player.tile in Areas[area], "Expected $area but was ${player.tile}")
    }

    private data class Offering(val fish: String, val normal: Int, val boots: Int, val remote: Int)

    private val offerings = listOf(
        Offering("raw_shark", 2, 4, 1),
        Offering("raw_manta_ray", 3, 5, 2),
        Offering("raw_sea_turtle", 4, 6, 3),
    )

    @TestFactory
    fun `Offerings at the altar enchant a lyre`() = offerings.flatMap { (fish, normal, boots) ->
        listOf("lyre", "enchanted_lyre").flatMap { lyre ->
            listOf(false to normal, true to boots).map { (hasBoots, charges) ->
                dynamicTest("$fish on $lyre with boots $hasBoots gives $charges") {
                    val player = fremennik(altar.addY(1), lyre, fish)
                    if (hasBoots) {
                        player.equipment.set(EquipSlot.Feet.index, "fremennik_sea_boots_1")
                    }
                    player.offer(fish)

                    assertEquals("enchanted_lyre_$charges", player.lyre())
                    assertEquals(0, player.inventory.count(fish))
                    tick()
                    assertNotNull(NPCs.findOrNull(player.tile.regionLevel, "fossegrimen"))
                    afterEach()
                    beforeEach()
                }
            }
        }
    }

    @TestFactory
    fun `Contacting the Fossegrimen with worn boots gives one less charge`() = offerings.map { (fish, _, _, charges) ->
        dynamicTest("$fish gives $charges") {
            val player = fremennik(emptyTile, "lyre", fish)
            player.equipment.set(EquipSlot.Feet.index, "fremennik_sea_boots_1")
            player.interfaceOption("worn_equipment", "feet_slot", "*", optionIndex = 1, Item("fremennik_sea_boots_1"))
            tick()

            assertEquals("enchanted_lyre_$charges", player.lyre())
            assertEquals(0, player.inventory.count(fish))
            afterEach()
            beforeEach()
        }
    }

    @Test
    fun `Boots can be operated from the inventory`() {
        val player = fremennik(emptyTile, "fremennik_sea_boots_2", "lyre", "raw_shark")

        player.itemOption("Operate", "fremennik_sea_boots_2")
        tick()
        player.dialogueOption(1)
        tick()

        assertEquals("enchanted_lyre_1", player.lyre())
    }

    @Test
    fun `Lyres with charges left can't be enchanted`() {
        val player = fremennik(altar.addY(1), "enchanted_lyre_1", "raw_shark")

        player.offer("raw_shark")

        assertEquals("enchanted_lyre_1", player.lyre())
        assertEquals(1, player.inventory.count("raw_shark"))
    }

    @Test
    fun `Outerlanders can't make offerings`() {
        val player = createPlayer(altar.addY(1))
        player.inventory.add("lyre")
        player.inventory.add("raw_shark")

        player.itemOnObject(GameObjects.find(altar, "strange_altar"), 1)
        tick(3)

        assertEquals("lyre", player.lyre())
        assertEquals(1, player.inventory.count("raw_shark"))
    }

    @Test
    fun `Raw bass is refused without the ring of charos`() {
        val player = fremennik(altar.addY(1), "lyre", "raw_bass")

        player.offer("raw_bass")
        player.skipDialogues()
        tick()

        assertEquals("lyre", player.lyre())
        assertEquals(1, player.inventory.count("raw_bass"))
        assertFalse(player["you_know_you_want_it_task", false])
    }

    @Test
    fun `Raw bass can be passed off as a shark with an activated ring of charos`() {
        val player = fremennik(altar.addY(1), "lyre", "raw_bass")
        player.equipment.set(EquipSlot.Ring.index, "ring_of_charos_a")

        player.offer("raw_bass")
        player.dialogueContinue()
        player.dialogueOption(2)
        player.skipDialogues()
        tick()

        assertEquals("enchanted_lyre_2", player.lyre())
        assertEquals(0, player.inventory.count("raw_bass"))
        assertTrue(player["you_know_you_want_it_task", false])
    }

    @Test
    fun `Playing uses a charge until the lyre is empty`() {
        val player = fremennik(emptyTile, "enchanted_lyre_2")

        player.itemOption("Play", "enchanted_lyre_2")
        assertArrived(player, "rellekka_lyre_teleport")
        assertEquals("enchanted_lyre_1", player.lyre())

        player.itemOption("Play", "enchanted_lyre_1")
        tick(8)
        assertEquals("enchanted_lyre", player.lyre())
        assertTrue(player.containsMessage("You have used up all your charges"))

        player["lyre_destination"] = "waterbirth"
        player.itemOption("Play", "enchanted_lyre")
        assertArrived(player, "rellekka_lyre_teleport")
    }

    @Test
    fun `Blocked teleports don't use a charge`() {
        val player = fremennik(emptyTile, "enchanted_lyre_2")
        player["mage_training_arena_room"] = "alchemists"

        player.itemOption("Play", "enchanted_lyre_2")
        tick(8)

        assertEquals(emptyTile, player.tile)
        assertEquals("enchanted_lyre_2", player.lyre())
    }

    @Test
    fun `Outerlanders can't play an enchanted lyre`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("enchanted_lyre_2")

        player.itemOption("Play", "enchanted_lyre_2")
        tick(8)

        assertEquals(emptyTile, player.tile)
        assertEquals("enchanted_lyre_2", player.lyre())
    }

    @Test
    fun `Can't play a lyre while teleblocked`() {
        val player = fremennik(emptyTile, "enchanted_lyre_2")
        player["teleport_block"] = 10

        player.itemOption("Play", "enchanted_lyre_2")
        tick(8)

        assertEquals(emptyTile, player.tile)
        assertEquals("enchanted_lyre_2", player.lyre())
    }

    @Test
    fun `Lyres only work up to level 20 wilderness`() {
        val deep = Tile(3100, 3680) // Level 21
        val player = fremennik(deep, "enchanted_lyre_2")

        player.itemOption("Play", "enchanted_lyre_2")
        tick(8)
        assertEquals(deep, player.tile)
        assertEquals("enchanted_lyre_2", player.lyre())

        player.tele(3100, 3679) // Level 20
        tick()
        player.itemOption("Play", "enchanted_lyre_2")
        assertArrived(player, "rellekka_lyre_teleport")
        assertEquals("enchanted_lyre_1", player.lyre())
    }

    @Test
    fun `Enchanted lyres aren't tradeable`() {
        for (id in listOf("enchanted_lyre") + (1..6).map { "enchanted_lyre_$it" }) {
            assertFalse(Item(id).tradeable, id)
        }
    }

    @Test
    fun `Boots give one free teleport a day`() {
        setCurrentTime { TimeUnit.DAYS.toMillis(1) }
        val player = fremennik(emptyTile, "enchanted_lyre")
        player.equipment.set(EquipSlot.Feet.index, "fremennik_sea_boots_2")
        fun free() = player.interfaceOption("worn_equipment", "feet_slot", "*", optionIndex = 2, Item("fremennik_sea_boots_2"))

        free()
        assertArrived(player, "rellekka_lyre_teleport")
        assertEquals("enchanted_lyre", player.lyre())

        player["lyre_destination"] = "waterbirth"
        free()
        assertArrived(player, "rellekka_lyre_teleport")

        setCurrentTime { TimeUnit.DAYS.toMillis(2) }
        free()
        assertArrived(player, "waterbirth_lyre_teleport")
    }

    @Test
    fun `Free teleport needs an enchanted lyre`() {
        val player = fremennik(emptyTile, "fremennik_sea_boots_4", "lyre")

        player.itemOption("Operate", "fremennik_sea_boots_4")
        tick()
        player.dialogueOption(2)
        tick(8)

        assertEquals(emptyTile, player.tile)
        assertFalse(player.contains("lyre_free_teleport_day"))
    }

    @TestFactory
    fun `Olaf teaches the destinations unlocked by boots`() = listOf(
        Triple("fremennik_sea_boots_3", 1, "rellekka"),
        Triple("fremennik_sea_boots_3", 2, "waterbirth"),
        Triple("fremennik_sea_boots_4", 2, "waterbirth"),
        Triple("fremennik_sea_boots_4", 3, "jatizso"),
        Triple("fremennik_sea_boots_4", 4, "neitiznot"),
    ).map { (boots, option, destination) ->
        dynamicTest("$boots teleports to $destination") {
            val player = fremennik(emptyTile, boots, "enchanted_lyre_1")
            val olaf = createNPC("olaf_the_bard", emptyTile.addX(1))
            player.npcOption(olaf, "Talk-to")
            tick(2)
            player.dialogueContinue()
            player.dialogueOption(2) // "Can you teach me a different melody?"
            player.dialogueContinue(2)
            player.dialogueOption(option)
            player.dialogueContinue()
            tick()

            player.itemOption("Play", "enchanted_lyre_1")
            assertArrived(player, "${destination}_lyre_teleport")
            afterEach()
            beforeEach()
        }
    }

    @Test
    fun `Olaf offers no other destinations without boots`() {
        val player = fremennik(emptyTile, "fremennik_sea_boots_2")
        val olaf = createNPC("olaf_the_bard", emptyTile.addX(1))
        player.npcOption(olaf, "Talk-to")
        tick(2)
        player.dialogueContinue()

        assertEquals("dialogue_multi2", player.dialogue)
    }

    @TestFactory
    fun `Destinations are walkable`() = listOf("rellekka", "waterbirth", "jatizso", "neitiznot").map {
        dynamicTest(it) {
            assertNotNull(Areas["${it}_lyre_teleport"].random(createPlayer(emptyTile, "walker_$it")))
        }
    }

    @Test
    fun `Make a lyre`() {
        val player = fremennik(Tile(2737, 3639), "bronze_hatchet", "knife", "golden_wool")
        player.levels.set(Skill.Woodcutting, 40)
        player.levels.set(Skill.Crafting, 40)
        player.levels.set(Skill.Fletching, 25)

        player.objectOption(GameObjects.find(Tile(2738, 3638), "swaying_tree"), "Cut-branch")
        tickIf { !player.inventory.contains("branch") }
        player.itemOnItem("knife", "branch")
        tickIf { !player.inventory.contains("unstrung_lyre") }
        player.itemOnItem("golden_wool", "unstrung_lyre")
        tickIf { !player.inventory.contains("lyre") }

        assertTrue(player.inventory.contains("knife"))
        assertFalse(player.inventory.contains("golden_wool"))
        assertEquals(1.0, player.experience.get(Skill.Woodcutting))
    }

    @Test
    fun `Lalli sells golden fleece`() {
        val player = fremennik()
        player.inventory.add("coins", 1500)
        val lalli = createNPC("lalli_rellekka", emptyTile.addX(1))

        repeat(2) {
            player.npcOption(lalli, "Talk-to")
            tick(2)
            player.skipDialogues()
            player.dialogueOption(1)
            player.skipDialogues()
            tick()
        }

        assertEquals(500, player.inventory.count("coins"))
        assertEquals(1, player.inventory.count("golden_fleece"))
        assertTrue(player.containsMessage("You can not afford that."))
    }

    @Test
    fun `Lalli keeps the fleece if there's no room for it`() {
        val player = fremennik()
        player.inventory.add("coins", 1500)
        player.inventory.add("shark", 27)
        val lalli = createNPC("lalli_rellekka", emptyTile.addX(1))

        player.npcOption(lalli, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(1500, player.inventory.count("coins"))
        assertEquals(0, player.inventory.count("golden_fleece"))
    }
}

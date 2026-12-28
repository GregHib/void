package content.minigame.mobilising_armies

import WorldTest
import containsMessage
import content.entity.player.bank.bank
import dialogueOption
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
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.title
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.canFit
import world.gregs.voidps.type.Tile

class MobilisingArmiesRewardsTest : WorldTest() {

    @Test
    fun `Reward shop sells for reward credits`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        val cole = createNPC("serjeant_cole_camp", Tile(2412, 2841))

        player.npcOption(cole, "Rewards-shop")
        tick(2)
        assertTrue(player.hasOpen("mobilising_armies_reward_shop"))
        assertTrue(player.hasOpen("mobilising_armies_shop_side"))
        // The panel covers the inventory and its tab icons rather than replacing it (footage, 2010-2011)
        assertTrue(player.hasOpen("inventory"))
        assertEquals(2378, player["mobilising_armies_shop_enum", 0])

        player.interfaceOption("mobilising_armies_reward_shop", "main_stock", "Value", item = Item("serjeant_cap"), slot = 2)
        assertTrue(player.containsMessage("Serjeant cap: costs 37,100 reward credits."))

        player.interfaceOption("mobilising_armies_reward_shop", "main_stock", "Buy 1", item = Item("serjeant_cap"), slot = 2)
        assertEquals(0, player.inventory.count("serjeant_cap"))

        player["mobilising_armies_reward_credits"] = 40_000
        player.interfaceOption("mobilising_armies_reward_shop", "main_stock", "Buy 1", item = Item("serjeant_cap"), slot = 2)
        assertEquals(1, player.inventory.count("serjeant_cap"))
        assertEquals(2_900, player["mobilising_armies_reward_credits", 0])
    }

    @Test
    fun `Officers only trade with players of their rank`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        val brogan = createNPC("lord_marshal_brogan_camp", Tile(2412, 2841))
        player["mobilising_armies_rank"] = 299

        player.npcOption(brogan, "Rewards-shop")
        tick(2)
        assertFalse(player.hasOpen("mobilising_armies_reward_shop"))

        player["mobilising_armies_rank"] = 300
        player.npcOption(brogan, "Rewards-shop")
        tick(2)
        assertTrue(player.hasOpen("mobilising_armies_reward_shop"))
        assertEquals(2381, player["mobilising_armies_shop_enum", 0])
    }

    @Test
    fun `Only one locator can be owned`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        val cole = createNPC("serjeant_cole_camp", Tile(2412, 2841))
        player["mobilising_armies_reward_credits"] = 100_000

        player.npcOption(cole, "Rewards-shop")
        tick(2)
        player.interfaceOption("mobilising_armies_reward_shop", "main_stock", "Buy 1", item = Item("inferior_locator"), slot = 1)
        assertEquals(1, player.inventory.count("inferior_locator"))
        assertEquals(75_300, player["mobilising_armies_reward_credits", 0])
        assertEquals(50, player["mobilising_armies_locator_charges", 0])

        player.interfaceOption("mobilising_armies_reward_shop", "main_stock", "Buy 1", item = Item("inferior_locator"), slot = 1)
        assertEquals(1, player.inventory.count("inferior_locator"))
        assertTrue(player.containsMessage("You already own a locator of that type"))

        player.inventory.clear()
        player.bank.add("poor_locator")
        player.interfaceOption("mobilising_armies_reward_shop", "main_stock", "Buy 1", item = Item("inferior_locator"), slot = 1)
        assertEquals(0, player.inventory.count("inferior_locator"))
        assertTrue(player.containsMessage("You've already got a locator in the bank"))
        assertEquals(75_300, player["mobilising_armies_reward_credits", 0])
    }

    @Test
    fun `Uniforms sell back in full, locators and quest kits for four fifths`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        val cole = createNPC("serjeant_cole_camp", Tile(2412, 2841))
        player.inventory.add("serjeant_cap", 1)
        player.inventory.add("serjeant_gloves", 1)
        player.inventory.add("inferior_locator")
        player.inventory.add("quest_kit_basic")
        player["mobilising_armies_quest_kit_basic_items"] = 63

        player.npcOption(cole, "Rewards-shop")
        tick(2)
        player.interfaceOption("mobilising_armies_shop_side", "inventory_layer", "Sell 1", item = Item("serjeant_cap"), slot = 2)
        assertEquals(0, player.inventory.count("serjeant_cap"))
        assertEquals(37_100, player["mobilising_armies_reward_credits", 0])
        assertTrue(player.containsMessage("You sell the item for 37,100 reward credits."))

        player.interfaceOption("mobilising_armies_shop_side", "inventory_layer", "Sell 1", item = Item("inferior_locator"), slot = 1)
        assertEquals(37_100 + 19_760, player["mobilising_armies_reward_credits", 0])

        player.interfaceOption("mobilising_armies_shop_side", "inventory_layer", "Sell 1", item = Item("quest_kit_basic"), slot = 0)
        assertEquals(37_100 + 19_760 + 49_520, player["mobilising_armies_reward_credits", 0])
        assertEquals(0, player["mobilising_armies_quest_kit_basic_items", 0])

        // Nothing is paid for an item that isn't carried
        player.interfaceOption("mobilising_armies_shop_side", "inventory_layer", "Sell 1", item = Item("serjeant_top"), slot = 3)
        assertEquals(37_100 + 19_760 + 49_520, player["mobilising_armies_reward_credits", 0])
        assertEquals(1, player.inventory.count("serjeant_gloves"))
    }

    @Test
    fun `Spoils of War gives three stacks worth a third of the price each`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        val cole = createNPC("serjeant_cole_camp", Tile(2412, 2841))
        player["mobilising_armies_reward_credits"] = 25_000

        player.npcOption(cole, "Rewards-spoils")
        tick(2)
        assertTrue(player.hasOpen("mobilising_armies_reward_spoils"))
        val spoils = EnumDefinitions.get(player["mobilising_armies_shop_enum", 0])
        assertTrue(spoils.stringId in Tables.stringList("mobilising_armies_officers.serjeant_cole.spoils"))
        for (slot in 0 until 5) {
            val item = ItemDefinitions.get(spoils.int(slot))
            val unnoted = if (item.notedTemplateId == -1) item else ItemDefinitions.get(item.noteId)
            val expected = (3333 / unnoted["price", unnoted.cost]).coerceAtLeast(1)
            assertEquals(expected, player["mobilising_armies_spoils_amount_${slot + 1}", 0])
        }

        player.interfaceOption("mobilising_armies_reward_spoils", "radio1", "Select")
        player.interfaceOption("mobilising_armies_reward_spoils", "spoils", "Select", item = Item(ItemDefinitions.get(spoils.int(2)).stringId), slot = 2)
        player.interfaceOption("mobilising_armies_reward_spoils", "buy_button", "Buy spoils")
        assertTrue(player.containsMessage("You must select three spoils of war."))
        assertEquals(25_000, player["mobilising_armies_reward_credits", 0])
        assertTrue(player.inventory.isEmpty())

        player.interfaceOption("mobilising_armies_reward_spoils", "radio5", "Select")
        player.interfaceOption("mobilising_armies_reward_spoils", "buy_button", "Buy spoils")
        assertEquals(15_000, player["mobilising_armies_reward_credits", 0])
        for (slot in listOf(0, 2, 4)) {
            assertEquals(player["mobilising_armies_spoils_amount_${slot + 1}", 0], player.inventory.count(ItemDefinitions.get(spoils.int(slot)).stringId))
        }
        assertEquals(0, player.inventory.count(ItemDefinitions.get(spoils.int(1)).stringId))
        assertEquals(3, player.inventory.count)

        // The radio buttons are cleared by a purchase
        player.interfaceOption("mobilising_armies_reward_spoils", "buy_button", "Buy spoils")
        assertEquals(15_000, player["mobilising_armies_reward_credits", 0])
    }

    @Test
    fun `Imbue a ring and remove the enchantment`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        val brogan = createNPC("lord_marshal_brogan_camp", Tile(2412, 2841))
        player["mobilising_armies_rank"] = 300
        player["mobilising_armies_reward_credits"] = 205_900
        player.inventory.add("berserker_ring")

        player.npcOption(brogan, "Rewards-enchant")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        // No onyx ring is carried
        assertEquals(1, player.inventory.count("berserker_ring"))
        assertEquals(205_900, player["mobilising_armies_reward_credits", 0])

        player.npcOption(brogan, "Rewards-enchant")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(5)
        player.skipDialogues()
        assertEquals(1, player.inventory.count("berserker_ring_i"))
        assertEquals(0, player.inventory.count("berserker_ring"))
        assertEquals(0, player["mobilising_armies_reward_credits", 0])

        // With an imbued ring the menu gains a second page
        player.npcOption(brogan, "Rewards-enchant")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(5)
        player.dialogueOption(3)
        player.skipDialogues()
        assertEquals(1, player.inventory.count("berserker_ring"))
        assertEquals(0, player.inventory.count("berserker_ring_i"))
        assertEquals(0, player["mobilising_armies_reward_credits", 0])
    }

    @Test
    fun `Imbuing needs the reward credits`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        val cole = createNPC("serjeant_cole_camp", Tile(2412, 2841))
        player["mobilising_armies_reward_credits"] = 37_099
        player.inventory.add("gold_ring")

        player.npcOption(cole, "Rewards-enchant")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(1, player.inventory.count("gold_ring"))
        assertEquals(37_099, player["mobilising_armies_reward_credits", 0])
    }

    @Test
    fun `Rank prefix only shows in the command centre`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        val loman = createNPC("commander_loman_camp", Tile(2412, 2841))

        player.npcOption(loman, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(3)
        player.skipDialogues()
        player.dialogueOption(3)
        player.skipDialogues()

        assertEquals(2, player["mobilising_armies_prefix", 0])
        assertEquals(2, player.title)
        assertTrue(player.containsMessage("Your prefix has been changed to: <col=AA44AA>Serjeant </col>."))

        player.tele(3221, 3218)
        tick(2)
        assertEquals(-1, player.title)
        player.tele(2412, 2840)
        tick(2)
        assertEquals(2, player.title)
    }

    @Test
    fun `Tower door swings both leaves open for whoever goes through`() {
        val player = createPlayer(Tile(2419, 2834))
        val tile = Tile(2419, 2832)
        fun pieces() = listOf(2418, 2419, 2420).flatMap { x -> GameObjects.at(tile.copy(x = x)).map { it.id }.filter { it.startsWith("mobilising_armies_officer_tower_door") } }
        val closed = listOf("mobilising_armies_officer_tower_door_left_closed", "mobilising_armies_officer_tower_door", "mobilising_armies_officer_tower_door_right_closed")
        assertEquals(closed, pieces())

        player.objectOption(GameObjects.find(tile, "mobilising_armies_officer_tower_door"), "Enter")
        tick(5)
        assertEquals(closed, pieces())
        assertTrue(player.tile.y >= tile.y)

        player["mobilising_armies_rank"] = 100
        for (y in listOf(2831, 2832)) {
            player.objectOption(GameObjects.find(tile, "mobilising_armies_officer_tower_door"), "Enter")
            tickIf { pieces() == closed }
            assertEquals(listOf("mobilising_armies_officer_tower_door_left_opened", "mobilising_armies_officer_tower_door_opened", "mobilising_armies_officer_tower_door_right_opened"), pieces())
            tick(6)
            assertEquals(Tile(2419, y), player.tile)
            assertEquals(closed, pieces())
        }
    }

    @Test
    fun `Tower stairs need the rank of the floor above`() {
        val player = createPlayer(Tile(2395, 9246))
        player["mobilising_armies_tutorial"] = 38
        val stairs = GameObjects.find(Tile(2396, 9246), "mobilising_armies_stairs_up")
        player["mobilising_armies_rank"] = 20

        player.objectOption(stairs, "Climb-up")
        tick(5)
        assertTrue(player.tile.y > 9000)
        player.skipDialogues()

        player["mobilising_armies_rank"] = 100
        player.objectOption(stairs, "Climb-up")
        tick(5)
        assertEquals(Tile(2424, 2828), player.tile)

        // Commander Loman guards the stairs to War-chief Reeves
        player.objectOption(GameObjects.find(Tile(2421, 2831), "mobilising_armies_stairs_up"), "Climb-up")
        tick(6)
        assertEquals(0, player.tile.level)
        player.skipDialogues()

        player["mobilising_armies_rank"] = 200
        player.objectOption(GameObjects.find(Tile(2421, 2831), "mobilising_armies_stairs_up"), "Climb-up")
        tick(6)
        assertEquals(Tile(2421, 2830, 1), player.tile)
    }

    @Test
    fun `Locator teleport uses a charge`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        player.inventory.add("inferior_locator")
        MobilisingArmiesRewards.rechargeLocator(player)
        assertEquals(50, player["mobilising_armies_locator_charges", 0])

        player.itemOption("Locate", "inferior_locator")
        assertTrue(player.hasOpen("mobilising_armies_locator"))
        assertEquals(1, player["mobilising_armies_locator_tier", 0])

        player.interfaceOption("mobilising_armies_locator", "ore9", "Select")
        tick(10)
        assertTrue(player.containsMessage("You don't have a locator capable of locating that resource."))
        assertEquals(Tile(2412, 2840), player.tile)
        assertEquals(50, player["mobilising_armies_locator_charges", 0])

        player.interfaceOption("mobilising_armies_locator", "ore1", "Select")
        tick(12)
        assertEquals(Tables.tileList("mobilising_armies_locator_spots.ore1.tiles").first(), player.tile)
        assertEquals(49, player["mobilising_armies_locator_charges", 0])
        assertTrue(player.containsMessage("The locator buzzes slightly in your hand."))
    }

    @Test
    fun `Locator without charges doesn't teleport`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        player.inventory.add("superior_locator")

        player.itemOption("Locate", "superior_locator")
        player.interfaceOption("mobilising_armies_locator", "wood6", "Select")
        tick(12)

        assertEquals(Tile(2412, 2840), player.tile)
    }

    @Test
    fun `Locator places can be stood on`() {
        val steps: StepValidator = get()
        for (row in Tables.get("mobilising_armies_locator_spots").rows()) {
            val tiles = row.tileList("tiles")
            assertTrue(tiles.isNotEmpty())
            for (tile in tiles) {
                assertTrue(steps.canFit(tile, CollisionStrategies.Normal, 1, 0)) { "${row.rowId} $tile" }
            }
        }
    }

    @Test
    fun `Quest kit items are withdrawn once and refilled by a game`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        player.inventory.add("quest_kit_basic")
        MobilisingArmiesRewards.refillQuestKit(player)
        assertEquals(63, player["mobilising_armies_quest_kit_basic_items", 0])

        player.itemOption("Open", "quest_kit_basic")
        assertTrue(player.hasOpen("mobilising_armies_quest_kit"))
        assertTrue(player.hasOpen("mobilising_armies_quest_kit_side"))
        player.withdraw("rope", 0)
        assertEquals(1, player.inventory.count("rope"))
        assertEquals(62, player["mobilising_armies_quest_kit_basic_items", 0])
        assertFalse(player["mobilising_armies_quest_kit_item_1", false])
        assertTrue(player["mobilising_armies_quest_kit_item_2", false])

        player.withdraw("rope", 0)
        assertEquals(1, player.inventory.count("rope"))
        player.withdraw("spade", 1)
        assertEquals(60, player["mobilising_armies_quest_kit_basic_items", 0])

        player.interfaceOption("mobilising_armies_quest_kit_side", "side_lay", "Store", item = Item("rope"), slot = player.inventory.indexOf("rope"))
        assertEquals(0, player.inventory.count("rope"))
        assertEquals(61, player["mobilising_armies_quest_kit_basic_items", 0])

        MobilisingArmiesRewards.refillQuestKit(player)
        assertEquals(63, player["mobilising_armies_quest_kit_basic_items", 0])
        assertEquals(1, player.inventory.count("spade"))
    }

    @Test
    fun `Two quest kits don't share their contents`() {
        val player = createPlayer(Tile(2412, 2840))
        player.inventory.add("quest_kit_basic")
        player.inventory.add("quest_kit_elite")
        MobilisingArmiesRewards.refillQuestKit(player)
        val elite = player["mobilising_armies_quest_kit_elite_items", 0]
        val first = ItemDefinitions.get(EnumDefinitions.get("mobilising_armies_quest_kit_elite").int(0)).stringId

        player.itemOption("Open", "quest_kit_elite")
        player.withdraw(first, 0)
        assertEquals(1, player.inventory.count(first))
        assertEquals(elite - 1, player["mobilising_armies_quest_kit_elite_items", 0])
        assertEquals(63, player["mobilising_armies_quest_kit_basic_items", 0])

        player.itemOption("Open", "quest_kit_basic")
        player.withdraw("rope", 0)
        player.interfaceOption("mobilising_armies_quest_kit_side", "side_lay", "Store", item = Item("rope"), slot = player.inventory.indexOf("rope"))
        assertEquals(63, player["mobilising_armies_quest_kit_basic_items", 0])
        assertEquals(elite - 1, player["mobilising_armies_quest_kit_elite_items", 0])
    }

    @Test
    fun `Spoils bought after the day changed are the ones that were shown`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        val cole = createNPC("serjeant_cole_camp", Tile(2412, 2841))
        player["mobilising_armies_reward_credits"] = 10_000
        player.npcOption(cole, "Rewards-spoils")
        tick(2)
        // Any other set than today's stands in for the one of the day before
        val shown = Tables.stringList("mobilising_armies_officers.serjeant_cole.spoils").map { EnumDefinitions.get(it) }.first { it.id != player["mobilising_armies_shop_enum", 0] }
        player["mobilising_armies_shop_enum"] = shown.id
        for (slot in 1..3) {
            player["mobilising_armies_spoils_amount_$slot"] = slot
            player.interfaceOption("mobilising_armies_reward_spoils", "radio$slot", "Select")
        }

        player.interfaceOption("mobilising_armies_reward_spoils", "buy_button", "Buy spoils")

        for (slot in 1..3) {
            assertTrue(player.inventory.contains(ItemDefinitions.get(shown.int(slot - 1)).stringId))
        }
    }

    private fun Player.withdraw(item: String, slot: Int) {
        interfaceOption("mobilising_armies_quest_kit", "content", "Withdraw", item = Item(item), slot = slot)
    }
}

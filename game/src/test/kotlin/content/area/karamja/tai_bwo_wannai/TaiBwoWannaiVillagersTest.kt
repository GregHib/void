package content.area.karamja.tai_bwo_wannai

import FakeRandom
import WorldTest
import containsMessage
import content.entity.player.bank.bank
import dialogueOption
import intEntry
import interfaceOption
import npcOption
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TaiBwoWannaiVillagersTest : WorldTest() {

    private val names = listOf("sharimika", "mamma_bufetta", "layleen", "karaday", "safta_doc", "gabooty", "fanellaman", "jagbakoba", "murcaily", "rionasta")

    private fun visitor(stage: String, favour: Int = 0): Player {
        val player = createPlayer(emptyTile)
        for (name in names) {
            player[name] = "trading_stick"
        }
        player["tai_bwo_wannai_cleanup"] = stage
        player["tai_bwo_wannai_favour"] = favour
        return player
    }

    private fun villager(name: String): NPC = createNPC(if (name == "murcaily") name else "${name}_tai_bwo_wannai", emptyTile.addY(1))

    private fun Player.talk(npc: NPC, option: String = "Talk-to") {
        npcOption(npc, option)
        tick(2)
        skipDialogues()
    }

    private fun Player.pick(option: Int) {
        dialogueOption(option)
        skipDialogues()
        tick(1)
    }

    private fun Player.pack(option: String, slot: Int) {
        interfaceOption("tai_bwo_wannai_parcel", "inventory", option, item = inventory[slot], slot = slot)
    }

    @Test
    fun `Murcaily explains the cleanup`() {
        val player = visitor("unstarted")

        player.talk(villager("murcaily"))
        player.pick(2)

        assertEquals("started", player["tai_bwo_wannai_cleanup", ""])
    }

    @Test
    fun `Murcaily pays first after a fence is repaired`() {
        val player = visitor("repaired_fence", favour = 345)

        player.talk(villager("murcaily"))

        assertEquals(24, player.inventory.count("trading_sticks"))
        assertEquals(321, player["tai_bwo_wannai_favour", 0])
        assertEquals("rewarded", player["tai_bwo_wannai_cleanup", ""])
        assertEquals("no_trading_stick_6", player["murcaily", ""])
    }

    @ParameterizedTest
    @ValueSource(strings = ["sharimika", "mamma_bufetta", "layleen", "karaday", "safta_doc", "gabooty", "fanellaman", "jagbakoba", "rionasta"])
    fun `Villagers pay when asked and on sight above half favour`(name: String) {
        val player = visitor("rewarded", favour = 500)
        val npc = villager(name)

        player.talk(npc)
        assertEquals(0, player.inventory.count("trading_sticks"))
        player.pick(3)
        assertEquals(35, player.inventory.count("trading_sticks"))
        assertEquals("no_trading_stick_6", player[name, ""])

        player[name] = "trading_stick"
        player["tai_bwo_wannai_favour"] = 1000
        player.talk(npc)

        assertEquals(35 + 70, player.inventory.count("trading_sticks"))
    }

    @Test
    fun `Payout is at most a tenth of favour`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(from: Int, until: Int) = until - 1
        })
        val player = visitor("rewarded", favour = 1000)

        player.talk(villager("layleen"))

        assertEquals(100, player.inventory.count("trading_sticks"))
    }

    @Test
    fun `Villager clothes increase the payout`() {
        val player = visitor("rewarded", favour = 1000)
        player.equipment.set(EquipSlot.Chest.index, "tribal_top_blue")
        player.equipment.set(EquipSlot.Legs.index, "villager_robe_blue")

        player.talk(villager("layleen"))

        assertEquals(84, player.inventory.count("trading_sticks"))
    }

    @Test
    fun `Villagers don't pay before Murcaily`() {
        val player = visitor("repaired_fence", favour = 1000)

        player.talk(villager("karaday"))
        player.pick(3)

        assertEquals(0, player.inventory.count("trading_sticks"))
    }

    @Test
    fun `Villagers have more sticks after six steps`() {
        val player = visitor("rewarded", favour = 1000)
        val npc = villager("layleen")
        player.talk(npc)
        val sticks = player.inventory.count("trading_sticks")

        tick(1780)
        assertEquals("no_trading_stick", player["layleen", ""])
        player.talk(npc)
        player.pick(3)
        assertEquals(sticks, player.inventory.count("trading_sticks"))
        tick(20)

        assertEquals("trading_stick", player["layleen", ""])
    }

    @Test
    fun `Full inventory keeps favour`() {
        val player = visitor("rewarded", favour = 1000)
        player.inventory.add("bucket", 28)

        player.talk(villager("layleen"))

        assertEquals(1000, player["tai_bwo_wannai_favour", 0])
        assertEquals("trading_stick", player["layleen", ""])
    }

    @Test
    fun `Tribal masks scare villagers`() {
        val player = visitor("rewarded", favour = 1000)
        player.equipment.set(EquipSlot.Hat.index, "tribal_mask_green")

        player.talk(villager("sharimika"))

        assertNull(player.dialogue)
        assertEquals(0, player.inventory.count("trading_sticks"))
    }

    @Test
    fun `Gabooty's shops unlock after asking what he does`() {
        val player = visitor("unstarted")
        val npc = villager("gabooty")
        player.talk(npc, "Trade-Co-op")
        assertTrue(!player.hasOpen("shop"))
        player.pick(1)
        player.dialogueOption(4)
        player.skipDialogues()
        tick(1)

        player.npcOption(npc, "Trade-Co-op")
        tick(2)

        assertTrue(player.hasOpen("shop"))
    }

    @ParameterizedTest
    @CsvSource("1,opal_machete,300,opal,uncut_opal", "2,jade_machete,600,jade,uncut_jade", "3,red_topaz_machete,1200,red_topaz,uncut_red_topaz")
    fun `Safta Doc makes machetes from cut and uncut gems`(option: Int, machete: String, sticks: Int, gem: String, uncut: String) {
        val player = visitor("rewarded")
        player.inventory.add("trading_sticks", sticks + 5)
        player.inventory.add("gout_tuber")
        player.inventory.add(gem)
        player.inventory.add(uncut, 4)

        player.talk(villager("safta_doc"))
        player.pick(1)
        player.pick(1)
        player.pick(option)
        player.pick(1)

        assertEquals(1, player.inventory.count(machete))
        assertEquals(5, player.inventory.count("trading_sticks"))
        assertEquals(0, player.inventory.count("gout_tuber"))
        assertEquals(0, player.inventory.count(gem))
        assertEquals(2, player.inventory.count(uncut))
        assertTrue(player["thats_not_a_knife_task", false])
    }

    @Test
    fun `Safta Doc needs everything`() {
        val player = visitor("rewarded")
        player.inventory.add("trading_sticks", 300)
        player.inventory.add("opal", 3)

        player.talk(villager("safta_doc"))
        player.pick(1)
        player.pick(1)
        player.pick(1)
        player.pick(1)

        assertEquals(300, player.inventory.count("trading_sticks"))
        assertEquals(3, player.inventory.count("opal"))
    }

    @Test
    fun `Parcels cost ten sticks an item`() {
        val player = visitor("rewarded")
        player.inventory.add("trading_sticks", 65)
        player.inventory.add("bronze_arrow", 50)
        player.talk(villager("rionasta"), "Send-parcel")
        tick(1)
        assertTrue(player.hasOpen("tai_bwo_wannai_parcel"))

        player.pack("Pack 5", 1)
        tick(1)
        assertEquals(15, player.inventory.count("trading_sticks"))
        player.pack("Pack All", 1)
        tick(1)

        assertEquals(6, player.bank.count("bronze_arrow"))
        assertEquals(44, player.inventory.count("bronze_arrow"))
        assertEquals(5, player.inventory.count("trading_sticks"))
    }

    @Test
    fun `Parcels can be any amount`() {
        val player = visitor("rewarded")
        player.inventory.add("trading_sticks", 100)
        player.inventory.add("teak_logs", 6)
        player.open("tai_bwo_wannai_parcel")

        player.pack("Pack X", 3)
        player.intEntry(4)
        tick(1)

        assertEquals(4, player.bank.count("teak_logs"))
        assertEquals(60, player.inventory.count("trading_sticks"))
    }

    @ParameterizedTest
    @ValueSource(strings = ["coins", "trading_sticks"])
    fun `Currency can't be sent`(currency: String) {
        val player = visitor("rewarded")
        player.inventory.add("trading_sticks", 100)
        player.inventory.add("coins", 100)
        player.open("tai_bwo_wannai_parcel")

        player.pack("Pack All", player.inventory.indexOf(currency))
        tick(1)

        assertEquals(0, player.bank.count(currency))
        assertEquals(100, player.inventory.count("trading_sticks"))
        assertTrue(player.containsMessage("currency"))
    }

    @Test
    fun `Sticks aren't taken when the bank is full`() {
        val player = visitor("rewarded")
        player.bank.transaction {
            for (index in inventory.indices) {
                set(index, world.gregs.voidps.engine.entity.item.Item("bucket", 1))
            }
        }
        player.inventory.add("trading_sticks", 100)
        player.inventory.add("teak_logs")
        player.open("tai_bwo_wannai_parcel")

        player.pack("Pack 1", 1)
        tick(1)

        assertEquals(1, player.inventory.count("teak_logs"))
        assertEquals(100, player.inventory.count("trading_sticks"))
    }
}

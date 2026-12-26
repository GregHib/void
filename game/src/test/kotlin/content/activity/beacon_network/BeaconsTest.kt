package content.activity.beacon_network

import WorldTest
import containsMessage
import content.entity.player.bank.bank
import dialogueContinue
import dialogueOption
import itemOnNpc
import itemOnObject
import npcOption
import objectOption
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import set
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.timer.setCurrentTime
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BeaconsTest : WorldTest() {

    private var time = 1_300_000_000_000L

    private val salve = Tile(3395, 3466)

    @BeforeEach
    fun clock() {
        time = 1_300_000_000_000L
        setCurrentTime { time }
    }

    @Test
    fun `Every beacon is placed on the map`() {
        for ((id, tile) in BEACONS) {
            assertNotNull(GameObjects.findOrNull(tile, id), "$id at $tile")
        }
        assertEquals(BEACONS.keys.toList(), Tables.get("beacons").rows().map { it.rowId })
    }

    @Test
    fun `Fires burn, die down and go out`() {
        val player = volunteer()
        light(player, "beacon_river_salve", "logs")
        assertEquals("lit", state(player))

        pass(335)
        assertEquals("lit", state(player))
        pass(2)
        assertEquals("dying", state(player))
        pass(424)
        assertEquals("dying", state(player))
        pass(3)
        assertEquals("empty", state(player))
        assertFalse(player["beacon_river_salve_bonus", false])
    }

    @Test
    fun `Better logs blaze for longer`() {
        val player = volunteer()
        light(player, "beacon_river_salve", "magic_logs")

        pass(614)
        assertEquals("lit", state(player))
        pass(3)
        assertEquals("dying", state(player))
    }

    @Test
    fun `Fires keep burning while logged out`() {
        val player = volunteer()
        light(player, "beacon_river_salve", "logs")
        player.timers.stopAll()

        time += 400_000
        tick(6)
        assertEquals("lit", state(player))
        Spawn.player(player)
        assertEquals("dying", state(player))
        time += 800_000
        Spawn.player(player)
        assertEquals("empty", state(player))
    }

    @Test
    fun `Restoking returns a dying fire to full strength`() {
        val player = volunteer()
        light(player, "beacon_river_salve", "logs")
        pass(400)
        player.inventory.add("willow_logs", 5)
        val experience = player.experience.get(Skill.Firemaking)

        use(player, "beacon_river_salve", "Add-logs")
        player.dialogueOption(1)
        tick(4)

        assertEquals("lit", state(player))
        assertEquals(0, player.inventory.count("willow_logs"))
        assertEquals(experience, player.experience.get(Skill.Firemaking))
        pass(415)
        assertEquals("lit", state(player))
    }

    @Test
    fun `Keepers use the logs left with them`() {
        val player = volunteer()
        light(player, "beacon_river_salve", "logs")
        player.inventory.add("logs", 10)
        val blaze = createNPC("blaze_sharpeye_paterdomus_temple", salve.addX(-1))

        player.itemOnNpc(blaze, player.inventory.indexOf("logs"))
        tick(2)
        player.dialogueOption(1)
        tick()
        assertEquals("logs", player["beacon_river_salve_spare_logs", ""])
        assertEquals(5, player.inventory.count("logs"))
        assertTrue(player.containsMessage("You give the fire tender 5 logs."))
        player.itemOnNpc(blaze, player.inventory.indexOf("logs"))
        tick(2)
        assertTrue(player.containsMessage("You've already left logs with this fire tender."))
        assertEquals(5, player.inventory.count("logs"))

        pass(400)
        assertEquals("lit", state(player))
        assertEquals("", player["beacon_river_salve_spare_logs", ""])
        pass(280)
        assertEquals("dying", state(player))
    }

    @Test
    fun `Bonus experience grows with the number alight and rewards are earned once`() {
        val player = volunteer()
        val bonuses = listOf(608.4, 1622.4, 1987.4, 2149.6, 2149.6, 2514.6, 2555.2, 2758.0, 2839.1, 3041.9, 3123.0, 3244.7, 3366.4, 4867.1)
        val experience = listOf(216.2, 235.8, 193.8, 178.5, 194.3, 86.7, 224.4, 194.8, 195.3, 249.9, 201.0, 255.0, 198.9, 147.9)
        for ((index, beacon) in BEACONS.keys.withIndex()) {
            val before = player.experience.get(Skill.Firemaking)
            light(player, beacon, "magic_logs")
            assertEquals(bonuses[index] + experience[index], player.experience.get(Skill.Firemaking) - before, 0.11, beacon)
            assertEquals(index >= 5, player["ring_of_fire_earned", false])
            assertEquals(index >= 9, player["flame_gloves_earned", false])
            assertEquals(index >= 13, player["inferno_adze_earned", false])
        }
    }

    @Test
    fun `Relighting only gives the bonus again once everything is out`() {
        val player = volunteer()
        light(player, "beacon_river_salve", "logs")
        pass(600)
        light(player, "beacon_rag_and_bone_man", "logs")
        pass(200)
        assertEquals("empty", state(player))

        val before = player.experience.get(Skill.Firemaking)
        light(player, "beacon_river_salve", "logs")
        assertEquals(216.2, player.experience.get(Skill.Firemaking) - before, 0.11)

        pass(1000)
        val after = player.experience.get(Skill.Firemaking)
        light(player, "beacon_river_salve", "logs")
        assertEquals(824.6, player.experience.get(Skill.Firemaking) - after, 0.11)
    }

    @Test
    fun `A lost reward can be earned again but not duplicated`() {
        val player = volunteer()
        player["ring_of_fire_claimed"] = true
        player.bank.add("ring_of_fire")
        for (beacon in BEACONS.keys.take(6)) {
            light(player, beacon, "logs")
        }
        assertFalse(player["ring_of_fire_earned", false])

        player.bank.remove("ring_of_fire")
        light(player, "beacon_monastery", "logs")
        assertTrue(player["ring_of_fire_earned", false])
    }

    @Test
    fun `Beacons need the firemaking level`() {
        val player = volunteer()
        player.levels.set(Skill.Firemaking, 91)
        player.inventory.add("logs", 20)

        use(player, "beacon_frozen_waste_plateau", "Add-logs")

        assertNull(player.dialogue)
        assertEquals(20, player.inventory.count("logs"))
    }

    @Test
    fun `Some beacons have other requirements`() {
        for ((beacon, variable) in mapOf("beacon_monastery" to "edgeville_monastery_order_member", "beacon_goblin_village" to "land_of_the_goblins", "beacon_god_wars" to "beacon_god_wars_repaired")) {
            val player = volunteer()
            player.clear(variable)
            player.inventory.add("logs", 20)

            use(player, beacon, "Add-logs")

            assertEquals("empty", player["${beacon}_state", "empty"], beacon)
            assertEquals(20, player.inventory.count("logs"))
        }
    }

    @Test
    fun `Banknotes can't be burnt`() {
        val player = volunteer()
        player.inventory.add("logs_noted", 20)
        use(player, "beacon_river_salve", "Add-logs")

        assertTrue(player.containsMessage("Banknotes may be paper, but you can't burn them on the beacon."))
    }

    @Test
    fun `Used logs are the ones which are burnt`() {
        val player = volunteer()
        player.levels.set(Skill.Firemaking, 99)
        player.inventory.add("logs", 5)
        player.inventory.add("yew_logs", 20)
        player.tele(salve)

        player.itemOnObject(beacon("beacon_river_salve"), player.inventory.indexOf("yew_logs"))
        tick(5)
        player.dialogueOption(1)
        tick(4)

        assertEquals("yew_logs", player["beacon_river_salve_logs", ""])
        assertEquals(5, player.inventory.count("logs"))
        assertEquals(0, player.inventory.count("yew_logs"))
    }

    @Test
    fun `Keepers show a map from where they are`() {
        val player = volunteer()
        player.tele(salve)
        val fyre = createNPC("squire_fyre_silvarea", salve.addX(-1))

        player.npcOption(fyre, "Information")
        tick(3)

        assertTrue(player.hasOpen("beacon_map"))
        assertEquals(2, player["beacon_map_location", 0])
    }

    @Test
    fun `Keepers take in a macaw`() {
        val player = volunteer()
        player.tele(salve)
        player.inventory.add("macaw_pouch", 2)
        val blaze = createNPC("blaze_sharpeye_paterdomus_temple", salve.addX(-1))

        player.itemOnNpc(blaze, player.inventory.indexOf("macaw_pouch"))
        tick(2)
        player.dialogueOption(1)
        player.skipDialogues()
        assertTrue(player["beacon_river_salve_macaw", false])
        assertEquals(1, player.inventory.count("macaw_pouch"))
        player.itemOnNpc(blaze, player.inventory.indexOf("macaw_pouch"))
        tickIf(20) { player.dialogue == null }
        player.dialogueContinue()
        assertEquals(1, player.inventory.count("macaw_pouch"))
    }

    @Test
    fun `Keepers want favours before they'll help`() {
        for ((npc, item, variable) in listOf(
            Triple("ube_wilderness", "white_tree_fruit", "beacon_ube_fruit"),
            Triple("stubthumb", "davy_kebbit_hat", "beacon_stubthumb_hat"),
            Triple("crate_wilderness", "raw_lava_eel", "beacon_crate_eel"),
        )) {
            val player = volunteer()
            val keeper = createNPC(npc, emptyTile.addY(1))
            player.tele(emptyTile)
            player.npcOption(keeper, "Information")
            tick(2)
            assertFalse(player.hasOpen("beacon_map"))
            player.inventory.add(item)
            player.npcOption(keeper, "Talk-to")
            tick(2)
            player.skipDialogues()
            player.dialogueOption(1)
            player.skipDialogues()

            assertTrue(player[variable, false], npc)
            assertEquals(0, player.inventory.count(item))
            player.npcOption(keeper, "Information")
            tick(2)
            assertTrue(player.hasOpen("beacon_map"), npc)
        }
    }

    @Test
    fun `Every keeper has something to say`() {
        for (row in Tables.get("beacon_keepers").rows()) {
            for (stage in listOf("strangers", "allies")) {
                val player = volunteer()
                player["beacon_keepers"] = stage
                player.tele(emptyTile)
                val keeper = createNPC(row.rowId, emptyTile.addY(1))
                player.npcOption(keeper, if (row.rowId == "squire_fyre_silvarea") "Talk-To" else "Talk-to")
                tick(2)
                if (row.rowId.startsWith("blaze") || row.rowId.startsWith("squire")) {
                    // Speaks by quest stage rather than being a stranger
                    if (stage == "strangers") continue
                }
                assertNotNull(player.dialogue, "${row.rowId} $stage")
            }
        }
    }

    @Test
    fun `Chests need the elite varrock armour`() {
        val player = volunteer()
        val chest = createObject("beacon_chest_chaos_temple", emptyTile.addY(1))
        player.tele(emptyTile)

        use(player, chest, "Open")

        assertTrue(player.containsMessage("You need to claim the reward for the elite set Tasks in Varrock to use this chest."))
        assertEquals("beacon_chest_chaos_temple", GameObjects.find(chest.tile, "beacon_chest_chaos_temple").id)
    }

    @Test
    fun `Chests turn noted logs back into logs`() {
        val player = volunteer()
        val chest = createObject("beacon_chest_chaos_temple", emptyTile.addY(1))
        player.tele(emptyTile)
        player.equipment.set(EquipSlot.Chest.index, "varrock_armour_4")
        player.inventory.add("yew_logs_noted", 45)

        use(player, chest, "Open")
        assertTrue(player.containsMessage("You open the chest."))
        val open = GameObjects.find(chest.tile, "beacon_chest_chaos_temple_opened")
        player.itemOnObject(open, player.inventory.indexOf("yew_logs_noted"))
        tick(3)
        assertEquals("yew_logs", player["beacon_chest_chaos_temple_logs", "empty"])
        assertEquals(25, player.inventory.count("yew_logs_noted"))
        player.itemOnObject(open, player.inventory.indexOf("yew_logs_noted"))
        tick(3)
        assertTrue(player.containsMessage("The chest is already full."))

        use(player, open, "Check")
        assertTrue(player.containsMessage("You peer in the chest and find you have 20 logs of type: yew logs."))
        use(player, open, "Take-logs")
        assertEquals(20, player.inventory.count("yew_logs"))
        assertEquals("empty", player["beacon_chest_chaos_temple_logs", "empty"])

        use(player, open, "Close")
        assertNotNull(GameObjects.findOrNull(chest.tile, "beacon_chest_chaos_temple"))
    }

    @Test
    fun `Chests opened by someone else still need the elite varrock armour`() {
        val player = volunteer()
        val open = createObject("beacon_chest_chaos_temple_opened", emptyTile.addY(1))
        player.tele(emptyTile)
        player.inventory.add("yew_logs_noted", 20)

        player.itemOnObject(open, player.inventory.indexOf("yew_logs_noted"))
        tick(3)
        assertTrue(player.containsMessage("You need to claim the reward for the elite set Tasks in Varrock to use this chest."))
        assertEquals("empty", player["beacon_chest_chaos_temple_logs", "empty"])
        assertEquals(20, player.inventory.count("yew_logs_noted"))

        player["beacon_chest_chaos_temple_logs"] = "yew_logs"
        use(player, open, "Take-logs")
        assertEquals("yew_logs", player["beacon_chest_chaos_temple_logs", "empty"])
        assertEquals(0, player.inventory.count("yew_logs"))
    }

    @Test
    fun `Keepers don't mind drained prayer or summoning points`() {
        for ((npc, skill, level) in listOf(
            Triple("brother_fintan", Skill.Prayer, 53),
            Triple("nanuq", Skill.Summoning, 81),
        )) {
            val player = volunteer()
            player.tele(emptyTile)
            val keeper = createNPC(npc, emptyTile.addY(1))
            player.experience.set(skill, Level.experience(level - 1))
            player.levels.set(skill, level)
            player.npcOption(keeper, "Information")
            tick(2)
            assertFalse(player.hasOpen("beacon_map"), npc)

            player.experience.set(skill, Level.experience(level))
            player.levels.set(skill, 1)
            player.npcOption(keeper, "Information")
            tick(2)
            assertTrue(player.hasOpen("beacon_map"), npc)
        }
    }

    private fun volunteer(): Player {
        val player = createPlayer(emptyTile)
        player["all_fired_up"] = "completed"
        player["edgeville_monastery_order_member"] = true
        player["land_of_the_goblins"] = "completed"
        player["beacon_god_wars_repaired"] = true
        player.levels.set(Skill.Firemaking, 99)
        player.inventory.add("tinderbox")
        return player
    }

    private fun light(player: Player, id: String, logs: String) {
        player.inventory.add(logs, 20)
        use(player, id, "Add-logs")
        player.dialogueOption(1)
        tick(4)
        assertEquals("loaded", player["${id}_state", "empty"], id)
        use(player, id, "Light")
        assertEquals("lit", player["${id}_state", "empty"], id)
        if (player.dialogue != null) {
            player.skipDialogues()
        }
    }

    private fun use(player: Player, id: String, option: String) {
        player.tele(STANDING[id] ?: beacon(id).tile.add(-1, 1))
        tick()
        use(player, beacon(id), option)
    }

    private fun use(player: Player, target: GameObject, option: String) {
        player.objectOption(target, option)
        tick(2)
        tickIf(40) { player.mode != EmptyMode && player.dialogue == null }
        tick(3)
    }

    private fun beacon(id: String): GameObject = GameObjects.find(BEACONS.getValue(id), id)

    private fun state(player: Player) = player["beacon_river_salve_state", "empty"]

    private fun pass(seconds: Int) {
        time += seconds * 1000L
        tick(6)
    }

    private companion object {
        /**
         * Where the ground beside a beacon can't be stood on
         */
        private val STANDING = mapOf(
            "beacon_trollheim" to Tile(2938, 3678),
            "beacon_god_wars" to Tile(2938, 3772),
        )

        private val BEACONS = linkedMapOf(
            "beacon_river_salve" to Tile(3396, 3464),
            "beacon_rag_and_bone_man" to Tile(3343, 3510),
            "beacon_jolly_boar_inn" to Tile(3278, 3525),
            "beacon_varrock_palace" to Tile(3236, 3527),
            "beacon_grand_exchange" to Tile(3170, 3536),
            "beacon_edgeville" to Tile(3087, 3516),
            "beacon_monastery" to Tile(3034, 3518),
            "beacon_goblin_village" to Tile(2968, 3516),
            "beacon_burthorpe" to Tile(2940, 3565),
            "beacon_death_plateau" to Tile(2944, 3622),
            "beacon_trollheim" to Tile(2939, 3680),
            "beacon_god_wars" to Tile(2937, 3773),
            "beacon_chaos_temple" to Tile(2946, 3836),
            "beacon_frozen_waste_plateau" to Tile(2964, 3931),
        )
    }
}

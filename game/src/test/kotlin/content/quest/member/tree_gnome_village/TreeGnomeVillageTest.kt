package content.quest.member.tree_gnome_village

import WorldTest
import content.entity.combat.Combat
import content.entity.combat.damageDealers
import content.entity.combat.target
import content.entity.player.bank.bank
import dialogueContinue
import dialogueOption
import interfaceOption
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import io.mockk.verifyOrder
import messages
import npcOption
import objectOption
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.update.batch.ZoneBatchUpdates
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnNPCInteract
import world.gregs.voidps.engine.entity.character.npc.hunt.Hunt
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.network.login.protocol.encode.zone.ObjectAnimation
import world.gregs.voidps.network.login.protocol.encode.zone.ProjectileAddition
import world.gregs.voidps.network.login.protocol.encode.zone.ZoneUpdate
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TreeGnomeVillageTest : WorldTest() {

    @Test
    fun `Stronghold door lets players walk out and closes before an outside entry attempt`() {
        val player = createPlayer(Tile(2502, 3252))
        val door = GameObjects.find(Tile(2502, 3250), "door_39_closed")
        player.objectOption(door, "Open")
        tick(10)
        assertEquals(Tile(2502, 3250), player.tile)
        val closed = GameObjects.find(Tile(2502, 3250), "door_39_closed")
        player.objectOption(closed, "Open")
        tick(3)
        player.skipDialogues()
        assertEquals(Tile(2502, 3250), player.tile)
        assertEquals("door_39_closed", GameObjects.find(Tile(2502, 3250), "door_39_closed").id)
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `Quest only starts if accepted on the quest interface`(accept: Boolean) {
        val location = Tile(2542, 3168)
        val player = createPlayer(location)
        val king = createNPC("king_bolren_tree_gnome_village", Tile(2542, 3169))
        player.npcOption(king, "Talk-to")
        tick(3)
        player.dialogueContinue(5)
        player.dialogueOption("line2")
        player.dialogueContinue(8) // Player's question and seven lines
        assertEquals("unstarted", player["tree_gnome_village", "unstarted"])
        player.interfaceOption("quest_intro", if (accept) "startyes_layer" else "startno_layer", if (accept) "Yes" else "No")
        assertEquals(if (accept) "started" else "unstarted", player["tree_gnome_village", "unstarted"])
        if (accept) {
            assertTrue(player["tree_gnome_village_coordinate", 0] in 1..4)
            player.dialogueContinue(4)
            assertEquals(Tile(2504, 3191), player.tile)
        }
        player.skipDialogues()
        assertEquals(null, player.dialogue)
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `Bolren replaces a lost amulet but does not duplicate a banked reward`(banked: Boolean) {
        val player = createPlayer(Tile(2542, 3168))
        val king = createNPC("king_bolren_tree_gnome_village", Tile(2542, 3169))
        player["tree_gnome_village"] = "completed"
        if (banked) player.bank.add("gnome_amulet")
        repeat(2) {
            player.npcOption(king, "Talk-to")
            tick(3)
            player.skipDialogues()
            assertEquals(null, player.dialogue)
            assertEquals(if (banked) 0 else 1, player.inventory.count("gnome_amulet"))
        }
    }

    @Test
    fun `Warlord complaint survives losing pursuit outside his movement boundary`() {
        val player = createPlayer(Tile(2457, 3314))
        val warlord = createNPC("khazard_warlord_underground_pass", Tile(2457, 3302))
        player["tree_gnome_village"] = "hunt_warlord"
        warlord["warlord_challenger"] = player.index
        Combat.combat(warlord, player)
        mockkObject(warlord)
        try {
            tick(49)
            assertFalse(warlord.mode is CombatMovement)
            verify(exactly = 0) { warlord.say("Bah, enough of you!") }
            tick()
            verify(exactly = 1) { warlord.say("Bah, enough of you!") }
            tick(20)
            verify(exactly = 1) { warlord.say("Bah, enough of you!") }
        } finally {
            unmockkObject(warlord)
        }
    }

    @ParameterizedTest
    @CsvSource("khazard_commander_battlefield,2509,3254,0", "khazard_commander_battlefield,2503,3255,1", "khazard_warlord_underground_pass,2457,3302,0")
    fun `Stronghold commanders and warlord respawn after death`(id: String, x: Int, y: Int, level: Int) {
        val location = Tile(x, y, level)
        val player = createPlayer(location.addY(1))
        val npc = createNPC(id, location)
        npc["warlord_challenger"] = player.index
        npc.damageDealers[player] = 100
        npc.levels.set(Skill.Constitution, 0)
        tick(20)
        assertTrue(npc.hide)
        if (id == "khazard_commander_battlefield") {
            assertTrue(FloorItems.firstOrNull(location, "bones") != null)
            assertEquals(null, FloorItems.firstOrNull(location, "orb_of_protection"))
        }
        tick(50)
        assertTrue(npc.index >= 0)
        assertFalse(npc.hide)
        assertFalse(npc.dead)
        assertEquals(level, npc.tile.level)
        if (id == "khazard_warlord_underground_pass") {
            assertEquals(-1, npc["warlord_challenger", -1])
            assertEquals(null, npc.target)
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["unstarted", "orb_recovered", "hunt_warlord", "warlord_defeated"])
    fun `Warlord conversation follows the first orb and defeat milestones`(stage: String) {
        val player = createPlayer(Tile(2458, 3302))
        val warlord = createNPC("khazard_warlord_underground_pass", Tile(2457, 3302))
        player["tree_gnome_village"] = stage
        player.npcOption(warlord, "Talk-to")
        tick(3)
        assertEquals(null, warlord.target)
        player.skipDialogues()
        assertEquals(null, player.dialogue)
        assertEquals(if (stage in setOf("hunt_warlord", "warlord_defeated")) player else null, warlord.target)
    }

    @Test
    fun `Warlord hunting requires a completed challenge and stops after recovering the orbs`() {
        val player = createPlayer(Tile(2458, 3302))
        val warlord = createNPC("khazard_warlord_underground_pass", Tile(2457, 3302))
        player["tree_gnome_village"] = "hunt_warlord"
        Hunt.hunt(warlord, player, "tree_gnome_village_warlord")
        assertEquals(null, warlord.target)
        player.npcOption(warlord, "Talk-to")
        tick(3)
        player.dialogueContinue(5)
        assertEquals(null, warlord.target)
        player.dialogueContinue()
        assertEquals(player, warlord.target)
        warlord.target = null
        Hunt.hunt(warlord, player, "tree_gnome_village_warlord")
        assertEquals(player, warlord.target)
        warlord.target = null
        player["tree_gnome_village"] = "orbs_recovered"
        Hunt.hunt(warlord, player, "tree_gnome_village_warlord")
        assertEquals(null, warlord.target)
        val respawned = createNPC("khazard_warlord_underground_pass", Tile(2457, 3303))
        player["tree_gnome_village"] = "warlord_defeated"
        Hunt.hunt(respawned, player, "tree_gnome_village_warlord")
        assertEquals(null, respawned.target)
        player.npcOption(respawned, "Talk-to")
        tick(3)
        player.dialogueContinue(2)
        assertEquals(player, respawned.target)
    }

    @Test
    fun `Blocked warlord aggression complains once without a quest conversation`() {
        val player = createPlayer(Tile(2457, 3307))
        val warlord = createNPC("khazard_warlord_underground_pass", Tile(2457, 3302))
        warlord.start("movement_delay", 1000)
        Combat.combat(warlord, player)
        mockkObject(warlord)
        try {
            tick(49)
            verify(exactly = 0) { warlord.say("Bah, enough of you!") }
            tick()
            verify(exactly = 1) { warlord.say("Bah, enough of you!") }
            tick(20)
            verify(exactly = 1) { warlord.say("Bah, enough of you!") }
        } finally {
            unmockkObject(warlord)
        }
    }

    @Test
    fun `Attacking the warlord resets the wait for his blocked aggression complaint`() {
        val player = createPlayer(Tile(2457, 3307))
        val warlord = createNPC("khazard_warlord_underground_pass", Tile(2457, 3302))
        warlord.start("movement_delay", 1000)
        Combat.combat(warlord, player)
        mockkObject(warlord)
        try {
            tick(49)
            warlord.start("under_attack", 200)
            tick(60)
            verify(exactly = 0) { warlord.say("Bah, enough of you!") }
            warlord.stop("under_attack")
            tick(49)
            verify(exactly = 0) { warlord.say("Bah, enough of you!") }
            tick()
            verify(exactly = 1) { warlord.say("Bah, enough of you!") }
        } finally {
            unmockkObject(warlord)
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `Unstarted Elkoy introductions end without an escort choice`(inside: Boolean) {
        val tile = if (inside) Tile(2514, 3160) else Tile(2504, 3192)
        val player = createPlayer(tile)
        val elkoy = createNPC(if (inside) "elkoy_tree_gnome_village_2" else "elkoy_tree_gnome_village", tile.addY(-1))
        player.npcOption(elkoy, "Talk-to")
        tick(3)
        player.dialogueContinue(8)
        assertEquals(null, player.dialogue)
        assertEquals(tile, player.tile)
        assertEquals("unstarted", player["tree_gnome_village", "unstarted"])
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `Completed Elkoy dialogue escorts through the maze`(inside: Boolean) {
        val tile = if (inside) Tile(2515, 3159) else Tile(2504, 3192)
        val player = createPlayer(tile)
        player["tree_gnome_village"] = "completed"
        val elkoy = createNPC(if (inside) "elkoy_tree_gnome_village_2" else "elkoy_tree_gnome_village", tile.addY(-1))
        player.npcOption(elkoy, "Talk-to")
        tick(3)
        player.dialogueContinue(2)
        player.dialogueOption("line1")
        player.dialogueContinue(2)
        tick(8)
        assertEquals(if (inside) Tile(2504, 3192) else Tile(2515, 3159), player.tile)
        player.dialogueContinue()
        assertEquals(null, player.dialogue)
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `Completed Elkoy refusal stays at the chosen maze endpoint`(inside: Boolean) {
        val tile = if (inside) Tile(2515, 3159) else Tile(2504, 3192)
        val player = createPlayer(tile)
        player["tree_gnome_village"] = "completed"
        val elkoy = createNPC(if (inside) "elkoy_tree_gnome_village_2" else "elkoy_tree_gnome_village", tile.addY(-1))
        player.npcOption(elkoy, "Talk-to")
        tick(3)
        player.dialogueContinue(2)
        player.dialogueOption("line2")
        player.dialogueContinue(2)
        assertEquals(null, player.dialogue)
        assertEquals(tile, player.tile)
    }

    @Test
    fun `Ballista strings animate while the spear message is open without a projectile`() {
        val player = createPlayer(Tile(2508, 3209))
        player["tree_gnome_village"] = "coordinates_obtained"
        player["tree_gnome_village_trackers"] = 7
        player["tree_gnome_village_coordinate"] = 1
        val ballista = GameObjects.find(Tile(2508, 3210), "tree_gnome_village_ballista")
        mockkObject(ZoneBatchUpdates)
        try {
            player.objectOption(ballista, "Fire")
            tick(3)
            player.dialogueContinue()
            player.dialogueOption("line1")
            player.dialogueContinue()
            assertTrue(player.dialogue?.startsWith("dialogue_message") == true)
            val updates = mutableListOf<ZoneUpdate>()
            verify { ZoneBatchUpdates.add(any<Zone>(), capture(updates)) }
            assertEquals(listOf(730), updates.filterIsInstance<ObjectAnimation>().map { it.id })
            assertTrue(updates.filterIsInstance<ProjectileAddition>().isEmpty())
            player.skipDialogues()
        } finally {
            unmockkObject(ZoneBatchUpdates)
        }
    }

    @Test
    fun `Tracker two can give his clue through the bars without walking beside him`() {
        val tile = Tile(2524, 3255)
        val player = createPlayer(tile)
        val tracker = createNPC("tracker_gnome_2_battlefield", Tile(2524, 3257))
        player["tree_gnome_village"] = "logs_delivered"
        player["tree_gnome_village_briefed"] = true
        assertFalse(PlayerOnNPCInteract(tracker, "Attack", player).arrived())
        player.npcOption(tracker, "Talk-to")
        tick(3)
        player.skipDialogues()
        assertEquals(tile, player.tile)
        assertEquals(2, player["tree_gnome_village_trackers", 0])
    }

    @Test
    fun `Opening the upstairs chest starts combat without blocking the orb search`() {
        val player = createPlayer(Tile(2506, 3258, 1))
        player["tree_gnome_village"] = "stronghold_open"
        val commander = createNPC("khazard_commander_battlefield", Tile(2503, 3255, 1))
        player.objectOption(GameObjects.find(Tile(2506, 3259, 1), "tree_gnome_village_chest"), "Open")
        tick(3)
        assertEquals(player, commander.target)
        player.objectOption(GameObjects.find(Tile(2506, 3259, 1), "tree_gnome_village_chest_open"), "Search")
        tick(3)
        assertFalse(commander.dead)
        assertEquals(1, player.inventory.count("orb_of_protection"))
        assertEquals("orb_recovered", player["tree_gnome_village", ""])
    }

    @Test
    fun `Ceremony leads into the quest reward`() {
        val player = createPlayer(Tile(2542, 3168))
        val king = createNPC("king_bolren_tree_gnome_village", Tile(2542, 3169))
        val north = createNPC("local_gnome_tree_gnome_village", Tile(2541, 3171))
        val south = createNPC("local_gnome_tree_gnome_village", Tile(2541, 3168))
        player["tree_gnome_village"] = "orbs_recovered"
        player.inventory.add("orbs_of_protection")
        mockkObject(north, south, king)
        try {
            player.npcOption(king, "Talk-to")
            tick(3)
            player.skipDialogues()
            tick(25)
            player.skipDialogues()
            verifyOrder {
                north.say("Su tana.")
                south.say("En tania.")
                north.say("Su tana.")
                south.say("En tania.")
                king.anim("tree_gnome_village_cast_orbs", delay = 20)
                king.gfx("tree_gnome_village_orbs", delay = 20, height = 124)
            }
            verify(exactly = 2) { north.anim("tree_gnome_village_chant") }
            verify(exactly = 2) { south.anim("tree_gnome_village_chant") }
            assertEquals("completed", player["tree_gnome_village", ""])
            assertEquals(1, player.inventory.count("gnome_amulet"))
            assertEquals(0, player.inventory.count("orbs_of_protection"))
        } finally {
            unmockkObject(north, south, king)
        }
    }

    @Test
    fun `Montai only records an accepted request for wood and takes six logs`() {
        val player = createPlayer(Tile(2523, 3208))
        val montai = createNPC("commander_montai_battlefield", Tile(2523, 3209))
        player["tree_gnome_village"] = "started"
        player.npcOption(montai, "Talk-to")
        tick(3)
        player.dialogueContinue(7)
        player.dialogueOption("line2")
        player.skipDialogues()
        assertFalse(player["tree_gnome_village_montai_met", false])

        player.npcOption(montai, "Talk-to")
        tick(3)
        player.dialogueContinue(7)
        player.dialogueOption("line1")
        player.skipDialogues()
        assertTrue(player["tree_gnome_village_montai_met", false])

        player.inventory.add("logs", 6)
        player.npcOption(montai, "Talk-to")
        tick(3)
        player.skipDialogues()
        assertEquals(0, player.inventory.count("logs"))
        assertEquals("logs_delivered", player["tree_gnome_village", ""])
    }

    @Test
    fun `All three trackers are needed for the firing coordinates`() {
        val player = createPlayer(Tile(2505, 3255))
        player["tree_gnome_village"] = "logs_delivered"
        player["tree_gnome_village_trackers"] = 3
        assertEquals("logs_delivered", player["tree_gnome_village", ""])
        player["tree_gnome_village_trackers"] = 7
        assertEquals("coordinates_obtained", player["tree_gnome_village", ""])
    }

    @ParameterizedTest
    @CsvSource("0,4", "3,3")
    fun `Ballista misses without every coordinate`(trackers: Int, messages: Int) {
        val player = createPlayer(Tile(2508, 3209))
        player["tree_gnome_village"] = "logs_delivered"
        player["tree_gnome_village_trackers"] = trackers
        val ballista = GameObjects.find(Tile(2508, 3210), "tree_gnome_village_ballista")
        player.objectOption(ballista, "Fire")
        tick(3)
        player.dialogueContinue(messages)
        assertEquals(null, player.dialogue)
        assertEquals("logs_delivered", player["tree_gnome_village", ""])
    }

    @Test
    fun `Crumbled wall can be climbed both ways once breached`() {
        val player = createPlayer(Tile(2509, 3252))
        player["tree_gnome_village"] = "stronghold_open"
        player["tree_gnome_village_commander_met"] = true
        val wall = GameObjects.find(Tile(2509, 3253), "tree_gnome_village_crumbled_wall")
        player.objectOption(wall, "Climb-over")
        tick(3)
        player.skipDialogues()
        tick(8)
        assertEquals(Tile(2509, 3254), player.tile)
        player.objectOption(wall, "Climb-over")
        tick(3)
        player.skipDialogues()
        tick(8)
        assertEquals(Tile(2509, 3253), player.tile)
    }

    @Test
    fun `Loose railing is squeezed through north and south`() {
        val player = createPlayer(Tile(2515, 3160))
        val railing = GameObjects.find(Tile(2515, 3161), "tree_gnome_village_railing")
        player.objectOption(railing, "Squeeze-through")
        tick(8)
        assertEquals(Tile(2515, 3161), player.tile)
        player.objectOption(railing, "Squeeze-through")
        tick(8)
        assertEquals(Tile(2515, 3160), player.tile)
    }

    @Test
    fun `Chest rejects early access and full inventories but replaces a lost orb`() {
        val player = createPlayer(Tile(2506, 3258, 1))
        val closed = GameObjects.find(Tile(2506, 3259, 1), "tree_gnome_village_chest")
        player.objectOption(closed, "Open")
        tick(3)
        assertEquals(0, player.inventory.count("orb_of_protection"))
        player["tree_gnome_village"] = "stronghold_open"
        player.objectOption(closed, "Open")
        tick(3)
        val chest = GameObjects.find(Tile(2506, 3259, 1), "tree_gnome_village_chest_open")
        player.inventory.add("logs", 28)
        player.objectOption(chest, "Search")
        tick(3)
        assertEquals("stronghold_open", player["tree_gnome_village", ""])
        player.inventory.clear()
        player.objectOption(chest, "Search")
        tick(3)
        player.skipDialogues()
        assertEquals(1, player.inventory.count("orb_of_protection"), player.messages.toString())
        player.inventory.remove("orb_of_protection")
        player.bank.add("orb_of_protection")
        player.objectOption(chest, "Search")
        tick(3)
        assertEquals(0, player.inventory.count("orb_of_protection"))
        player.bank.clear()
        player.objectOption(chest, "Search")
        tick(3)
        assertEquals(1, player.inventory.count("orb_of_protection"))
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `Killing the warlord awards the orbs or remembers the kill`(full: Boolean) {
        val player = createPlayer(Tile(2457, 3303))
        val warlord = createNPC("khazard_warlord_underground_pass", Tile(2457, 3302))
        player["tree_gnome_village"] = "hunt_warlord"
        if (full) {
            player.inventory.add("logs", 28)
        }
        warlord.damageDealers[player] = 100
        warlord.levels.set(Skill.Constitution, 0)
        tick(20)
        assertEquals(if (full) "warlord_defeated" else "orbs_recovered", player["tree_gnome_village", ""])
        assertEquals(if (full) 0 else 1, player.inventory.count("orbs_of_protection"))
    }

    @Test
    fun `Breached stronghold does not unlock the wall for another player`() {
        val player = createPlayer(Tile(2509, 3252))
        createPlayer()["tree_gnome_village"] = "stronghold_open"
        val wall = GameObjects.find(Tile(2509, 3253), "tree_gnome_village_crumbled_wall")
        player.objectOption(wall, "Climb-over")
        tick(5)
        assertEquals(Tile(2509, 3252), player.tile)
    }

    @Test
    fun `Firing the actual ballista rejects a miss and accepts the stored coordinate`() {
        val player = createPlayer(Tile(2508, 3209))
        player["tree_gnome_village_coordinate"] = 2
        player["tree_gnome_village"] = "coordinates_obtained"
        player["tree_gnome_village_trackers"] = 7
        val ballista = GameObjects.find(Tile(2508, 3210), "tree_gnome_village_ballista")
        player.objectOption(ballista, "Fire")
        tick(3)
        player.dialogueContinue()
        val wrong = player["tree_gnome_village_coordinate", 0] % 4 + 1
        player.dialogueOption("line$wrong")
        player.skipDialogues()
        tick()
        assertEquals("coordinates_obtained", player["tree_gnome_village", ""])
        player.objectOption(ballista, "Fire")
        tick(3)
        player.dialogueContinue()
        player.dialogueOption("line${player["tree_gnome_village_coordinate", 0]}")
        player.skipDialogues()
        tick()
        assertEquals("stronghold_open", player["tree_gnome_village", ""])
    }

    @Test
    fun `Started players can follow Elkoy from both maze endpoints`() {
        val player = createPlayer(Tile(2504, 3192))
        player["tree_gnome_village"] = "started"
        val outside = createNPC("elkoy_tree_gnome_village", Tile(2504, 3191))
        player.npcOption(outside, "Follow")
        tick(3)
        assertTrue(player.interfaces.contains("dialogue_message_np1"))
        tick(8)
        assertEquals(Tile(2515, 3159), player.tile)
        assertFalse(player.interfaces.contains("dialogue_message_np1"))
        val inside = createNPC("elkoy_tree_gnome_village_2", Tile(2515, 3158))
        player.npcOption(inside, "Follow")
        tick(11)
        assertEquals(Tile(2504, 3192), player.tile)
        assertFalse(player.interfaces.contains("dialogue_message_np1"))
    }
}

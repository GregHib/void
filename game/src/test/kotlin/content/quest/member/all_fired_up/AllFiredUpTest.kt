package content.quest.member.all_fired_up

import WorldTest
import containsMessage
import content.quest.quest
import dialogueOption
import npcOption
import objectOption
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AllFiredUpTest : WorldTest() {
    override var loadNpcs: Boolean = true

    private val palace = Tile(3222, 3474)
    private val salve = Tile(3395, 3467)
    private val quarry = Tile(3346, 3511)

    @Test
    fun `Complete the quest`() {
        val player = createPlayer(palace)
        player["priest_in_peril"] = "completed"
        player.levels.set(Skill.Firemaking, 43)

        // Offered a job by the king
        talk(player, "king_roald")
        player.dialogueOption(1) // Oh? Tell me more!
        player.skipDialogues()
        player.dialogueOption(1) // I'd be happy to help.
        player.skipDialogues()
        assertEquals("started", player.quest("all_fired_up"))

        // Blaze explains how to light a beacon
        player.tele(salve)
        useBeacon(player, "beacon_river_salve", "Add-logs")
        assertTrue(player.containsMessage("I don't think I should meddle with this right now."))
        talk(player, "blaze_sharpeye_paterdomus_temple")
        player.dialogueOption(2) // Okay.
        player.skipDialogues()
        assertEquals("first_beacon", player.quest("all_fired_up"))

        player.inventory.add("logs", 19)
        player.inventory.add("oak_logs", 1)
        useBeacon(player, "beacon_river_salve", "Add-logs")
        assertTrue(player.containsMessage("You must have 20 of the same type of log which you have the Firemaking level to burn."))
        player.inventory.add("logs", 1)
        useBeacon(player, "beacon_river_salve", "Add-logs")
        player.dialogueOption(1) // Yes.
        tick(3)
        assertEquals("loaded", player["beacon_river_salve_state", "empty"])
        assertEquals(0, player.inventory.count("logs"))
        player.inventory.add("tinderbox")
        useBeacon(player, "beacon_river_salve", "Light")
        assertEquals("lit", player["beacon_river_salve_state", "empty"])
        assertEquals("first_beacon_lit", player.quest("all_fired_up"))

        // Then asks for the next one along
        useBeacon(player, "beacon_rag_and_bone_man", "Add-logs", quarry)
        assertEquals("empty", player["beacon_rag_and_bone_man_state", "empty"])
        player.tele(salve)
        talk(player, "blaze_sharpeye_paterdomus_temple")
        player.dialogueOption(2) // Okay.
        player.skipDialogues()
        assertEquals("second_beacon", player.quest("all_fired_up"))

        player.tele(quarry)
        player.npcOption(NPCs.find(player.tile.regionLevel, "squire_fyre_silvarea"), "Talk-To")
        tickIf { player.dialogue == null }
        player.skipDialogues()
        player.dialogueOption(3) // Okay, thanks.
        player.skipDialogues()
        player.inventory.add("logs", 20)
        useBeacon(player, "beacon_rag_and_bone_man", "Add-logs", quarry)
        player.dialogueOption(1) // Yes.
        tick(3)
        useBeacon(player, "beacon_rag_and_bone_man", "Light", quarry)
        assertEquals("second_beacon_lit", player.quest("all_fired_up"))
        assertEquals("lit", player["beacon_rag_and_bone_man_state", "empty"])
        assertEquals("dying", player["beacon_river_salve_state", "empty"])

        // By which time the first needs restoking
        player.tele(salve)
        talk(player, "blaze_sharpeye_paterdomus_temple")
        player.dialogueOption(1) // Oh, alright, then.
        player.skipDialogues()
        assertEquals("restoke_beacon", player.quest("all_fired_up"))
        useBeacon(player, "beacon_river_salve", "Add-logs")
        assertTrue(player.containsMessage("You must have 5 of the same type of log which you have the Firemaking level to burn."))
        player.inventory.add("logs", 5)
        useBeacon(player, "beacon_river_salve", "Add-logs")
        player.dialogueOption(1) // Yes.
        tick(3)
        assertTrue(player.containsMessage("The beacon blazes back to life."))
        assertEquals("lit", player["beacon_river_salve_state", "empty"])
        assertEquals("beacon_restoked", player.quest("all_fired_up"))
        talk(player, "blaze_sharpeye_paterdomus_temple")
        player.dialogueOption(1) // When's all this to take place?
        player.skipDialogues()
        assertEquals("report_back", player.quest("all_fired_up"))

        // The fires aren't a race until the quest is over
        tick(20)
        assertEquals("lit", player["beacon_river_salve_state", "empty"])

        // And back to the king
        player.tele(palace)
        talk(player, "king_roald")
        player.dialogueOption(1) // Talk about All Fired Up.
        player.skipDialogues()
        tick(2)
        assertEquals("completed", player.quest("all_fired_up"))
        assertEquals("allies", player["beacon_keepers", "strangers"])
        assertEquals(5_500.0, player.experience.get(Skill.Firemaking))
        assertEquals(20_000, player.inventory.count("coins"))
        assertEquals(1, player["quest_points", 0])
        assertTrue(player["beacon_river_salve_stoked", 0] > 0)
    }

    @Test
    fun `Can't start without the firemaking level`() {
        val player = createPlayer(palace)
        player["priest_in_peril"] = "completed"
        player.levels.set(Skill.Firemaking, 42)

        talk(player, "king_roald")

        assertNull(player.dialogue)
        assertEquals("unstarted", player.quest("all_fired_up"))
    }

    @Test
    fun `Declining leaves the quest unstarted`() {
        val player = createPlayer(palace)
        player["priest_in_peril"] = "completed"
        player.levels.set(Skill.Firemaking, 43)

        talk(player, "king_roald")
        player.dialogueOption(1) // Oh? Tell me more!
        player.skipDialogues()
        player.dialogueOption(2) // Actually, I'm a bit busy right now.
        player.skipDialogues()

        assertNull(player.dialogue)
        assertEquals("unstarted", player.quest("all_fired_up"))
    }

    @Test
    fun `Claim earned rewards from the king`() {
        val player = createPlayer(palace)
        player["priest_in_peril"] = "completed"
        player["all_fired_up"] = "completed"
        player["ring_of_fire_earned"] = true
        player["flame_gloves_earned"] = true

        talk(player, "king_roald")
        player.dialogueOption(1) // Talk about the beacons.
        player.skipDialogues()
        player.dialogueOption(1) // I'm here to claim my reward!
        player.skipDialogues()
        player.dialogueOption(4) // I don't have anything more to talk about, actually.
        player.skipDialogues()

        assertNull(player.dialogue)
        assertEquals(1, player.inventory.count("ring_of_fire"))
        assertEquals(1, player.inventory.count("flame_gloves"))
        assertEquals(0, player.inventory.count("inferno_adze"))
        assertEquals(false, player["ring_of_fire_earned", false])
        assertEquals(true, player["ring_of_fire_claimed", false])
    }

    private fun talk(player: Player, npc: String) {
        player.npcOption(NPCs.find(player.tile.regionLevel, npc), "Talk-to")
        tickIf { player.dialogue == null }
        player.skipDialogues()
    }

    private fun useBeacon(player: Player, id: String, option: String, tile: Tile = salve) {
        player.tele(tile)
        tick()
        val beacon = GameObjects.find(if (id == "beacon_river_salve") Tile(3396, 3464) else Tile(3343, 3510), id)
        player.objectOption(beacon, option)
        tick(2)
        tickIf(40) { player.mode != EmptyMode && player.dialogue == null }
        tick(3)
    }
}

package content.area.fremennik_province.miscellania

import WorldTest
import content.entity.combat.hit.directHit
import content.skill.thieving.Stole
import dialogueOption
import npcOption
import objectOption
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class KingdomApprovalTest : WorldTest() {

    private fun regent(tile: Tile): Player {
        val player = createPlayer(tile)
        player["throne_of_miscellania"] = "completed"
        player["royal_trouble"] = "completed"
        player["kingdom_approval"] = 100
        return player
    }

    @Test
    fun `Killing a villager is frowned upon`() {
        val player = regent(Tile(2510, 3863))
        val villager = createNPC("rannveig", Tile(2511, 3863))

        villager.directHit(player, 10_000)
        tick(5)

        assertEquals(94, player["kingdom_approval", 0])
        assertTrue(player["kingdom_killed_villager", false])

        val ghrim = createNPC("advisor_ghrim", Tile(2499, 3857, 1))
        player.tele(Tile(2499, 3856, 1))
        tick()
        player.npcOption(ghrim, "Talk-to")
        tick(2)
        player.skipDialogues()
        assertFalse(player["kingdom_killed_villager", false])
    }

    @Test
    fun `Etceterians aren't missed`() {
        val player = regent(Tile(2604, 3877))
        val skraeling = createNPC("skraeling", Tile(2605, 3877))

        skraeling.directHit(player, 10_000)
        tick(5)

        assertEquals(100, player["kingdom_approval", 0])
    }

    @Test
    fun `Stealing from Miscellania's stalls lowers approval`() {
        for ((stall, tile) in listOf("veg_stall" to Tile(2517, 3862), "miscellania_fish_stall" to Tile(2513, 3862))) {
            val player = createPlayer(tile.addY(-1), stall)
            player["throne_of_miscellania"] = "completed"
            player["kingdom_approval"] = 100
            player.levels.set(Skill.Thieving, 99)

            player.objectOption(GameObjects.find(tile, stall), "Steal-from")
            tick(6)

            assertEquals(96, player["kingdom_approval", 0], stall)
            assertEquals(27, player.inventory.spaces, stall)
        }
    }

    @Test
    fun `Theft handlers are removed with the rest of the scripts`() {
        assertTrue(Script.interfaces.contains(Stole))
    }

    @Test
    fun `Buy a rake from Gunnhild`() {
        val player = regent(Tile(2526, 3855))
        val gunnhild = createNPC("gardener_gunnhild_miscellania", Tile(2527, 3855))
        player.inventory.add("coins", 20)

        player.npcOption(gunnhild, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1) // Gardener Gunnhild.
        player.skipDialogues()
        player.dialogueOption(2) // What do you have for sale?
        player.skipDialogues()
        player.dialogueOption(1) // I'd like a rake, please.
        player.skipDialogues()

        assertEquals(1, player.inventory.count("rake"))
        assertEquals(5, player.inventory.count("coins"))
    }

    @Test
    fun `Buy flowers`() {
        val player = regent(Tile(2513, 3866))
        val girl = createNPC("flower_girl_miscellania", Tile(2514, 3866))
        player.inventory.add("coins", 15)

        player.npcOption(girl, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1) // Yes, please.
        player.skipDialogues()

        assertEquals(1, player.inventory.count("flowers_mixed"))
        assertEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Everyone who works for the regent can be asked about approval`() {
        val subjects = listOf("lumberjack_leif_miscellania", "miner_magnus_miscellania", "fisherman_frodi_miscellania", "gardener_gunnhild_miscellania", "carpenter_kjallak_miscellania", "farmer_fromund_miscellania")
        for (quests in listOf(true, false)) {
            for (id in subjects) {
                val player = createPlayer(emptyTile, "$id$quests")
                if (quests) {
                    player["throne_of_miscellania"] = "completed"
                    player["royal_trouble"] = "completed"
                }
                val subject = createNPC(id, emptyTile.addY(1))

                player.npcOption(subject, "Talk-to")
                tick(2)
                assertNotNull(player.dialogue, id)
                player.skipDialogues()
                if (player.dialogue != null) {
                    player.dialogueOption(2) // Your approval rating.
                    player.skipDialogues()
                } else {
                    assertFalse(quests, id)
                }
            }
        }
    }
}

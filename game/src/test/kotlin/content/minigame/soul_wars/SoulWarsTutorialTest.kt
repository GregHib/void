package content.minigame.soul_wars

import WorldTest
import content.entity.combat.hit.directHit
import content.entity.effect.transform
import dialogueOption
import floorItemOption
import itemOnObject
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

internal class SoulWarsTutorialTest : WorldTest() {

    @Test
    fun `Nomad's demonstration runs from his camp to the exit portal`() {
        val lobbyNomad = createNPC("nomad_soul_wars", Tile(1892, 3177))
        val avatar = createNPC("soul_wars_tutorial_nomad_avatar", Tile(3535, 5398))
        val supplies = createNPC("soul_wars_tutorial_nomad_supplies", Tile(3534, 5428))
        val ruins = createNPC("soul_wars_tutorial_nomad_ruins", Tile(3573, 5424))
        val firstImp = createNPC("zimberfizz_tutorial_ruins", Tile(3571, 5424))
        val obelisk = createNPC("soul_wars_tutorial_nomad_obelisk", Tile(3611, 5404))
        val secondImp = createNPC("zimberfizz_tutorial_obelisk", Tile(3613, 5406))
        val graveyard = createNPC("soul_wars_tutorial_nomad_graveyard", Tile(3546, 5403))
        val portal = createObject("soul_wars_tutorial_portal_blue", Tile(3551, 5400))
        val player = createPlayer(Tile(1891, 3177))
        player.open(player.interfaces.gameFrame)

        player.talk(lobbyNomad, choices = listOf(1, 1))
        tick(22)
        assertTrue(player.tile in Areas["soul_wars_tutorial"])
        assertEquals("blue_cape_tutorial", player.equipped(EquipSlot.Cape).id)

        player.tele(3535, 5397)
        player.talk(avatar)
        assertEquals(1, player["soul_wars_tutorial_stage", 0])

        player.tele(3534, 5427)
        player.talk(supplies)
        assertEquals(2, player["soul_wars_tutorial_stage", 0])

        player.tele(3573, 5423)
        player.talk(ruins)
        assertEquals(3, player["soul_wars_tutorial_stage", 0])

        firstImp.directHit(player, 100)
        tick(8)
        assertEquals(4, player["soul_wars_tutorial_stage", 0])
        val fragment = FloorItems.at(firstImp.tile).first { it.id == "soul_fragment_tutorial" }
        player.tele(fragment.tile)
        player.floorItemOption(fragment, "Take")
        tick(3)
        assertEquals(5, player["soul_wars_tutorial_stage", 0])

        player.tele(3573, 5423)
        player.talk(ruins)
        assertEquals(6, player["soul_wars_tutorial_stage", 0])

        player.tele(3611, 5403)
        player.talk(obelisk)
        assertEquals(7, player["soul_wars_tutorial_stage", 0])

        secondImp.directHit(player, 100)
        tick(8)
        player.skip()
        assertEquals(9, player["soul_wars_tutorial_stage", 0])
        assertEquals("soul_obelisk_tutorial_blue", GameObjects.at(Tile(3614, 5407)).first().id)

        player.tele(3613, 5406)
        player.itemOnObject(GameObjects.at(Tile(3614, 5407)).first(), player.inventory.indexOf("soul_fragment_tutorial"))
        tick(3)
        player.skip()
        assertEquals(10, player["soul_wars_tutorial_stage", 0])
        assertEquals(99, player["soul_wars_red_avatar_level", 0])

        player.tele(3611, 5403)
        player.talk(obelisk)
        tick(14)
        player.skip()
        tick(6)
        assertEquals(13, player["soul_wars_tutorial_stage", 0])
        assertEquals("soul_wars_ghost", player.transform)

        player.talk(graveyard)
        assertEquals(14, player["soul_wars_tutorial_stage", 0])
        assertEquals("", player.transform)

        player.tele(3550, 5401)
        player.objectOption(portal, "Leave-tutorial")
        tick(3)
        player.skip()
        player.dialogueOption(1)
        tick()
        player.skip()

        assertFalse(player.tile in Areas["soul_wars_tutorial"])
        assertTrue(player.equipped(EquipSlot.Cape).isEmpty())
        assertTrue(player["soul_wars_tutorial_complete", false])
        assertEquals(1, player.inventory.count("soul_wars_guide"))
    }

    private fun Player.talk(npc: NPC, choices: List<Int> = emptyList()) {
        npcOption(npc, "Talk-to")
        tick(3)
        for (choice in choices) {
            skip()
            dialogueOption(choice)
            tick()
        }
        skip()
    }

    /**
     * Clicks through chat until an option, the objective box or nothing is left
     */
    private fun Player.skip() {
        repeat(60) {
            val id = dialogue ?: return
            if (id.startsWith("dialogue_message_np") || id.startsWith("dialogue_multi")) {
                return
            }
            dialogueOption("continue")
            tick()
        }
    }
}

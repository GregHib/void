package content.minigame.soul_wars

import WorldTest
import content.entity.combat.hit.directHit
import content.entity.effect.transform
import content.quest.instanceOffset
import dialogueOption
import floorItemOption
import itemOnObject
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

internal class SoulWarsTutorialTest : WorldTest() {

    @Test
    fun `Nomad's demonstration runs from his camp to the exit portal`() {
        val lobbyNomad = createNPC("nomad_soul_wars", Tile(1892, 3177))
        val player = createPlayer(Tile(1891, 3177))
        player.open(player.interfaces.gameFrame)

        player.talk(lobbyNomad, choices = listOf(1, 1))
        tick(22)
        val offset = player.instanceOffset()
        assertTrue(Instances.owner(player.tile) != null)
        assertEquals("blue_cape_tutorial", player.equipped(EquipSlot.Cape).id)
        fun spot(x: Int, y: Int) = Tile(x, y).add(offset)
        fun npc(id: String) = NPCs.first { it.id == id && Instances.owner(it.tile) == Instances.owner(player.tile) }

        player.tele(spot(3535, 5397))
        player.talk(npc("soul_wars_tutorial_nomad_avatar"))
        assertEquals(1, player["soul_wars_tutorial_stage", 0])

        player.tele(spot(3534, 5427))
        player.talk(npc("soul_wars_tutorial_nomad_supplies"))
        assertEquals(2, player["soul_wars_tutorial_stage", 0])

        player.tele(spot(3573, 5423))
        player.talk(npc("soul_wars_tutorial_nomad_ruins"))
        assertEquals(3, player["soul_wars_tutorial_stage", 0])

        val firstImp = npc("zimberfizz_tutorial_ruins")
        firstImp.directHit(player, 100)
        tick(8)
        assertEquals(4, player["soul_wars_tutorial_stage", 0])
        val fragment = FloorItems.at(firstImp.tile).first { it.id == "soul_fragment_tutorial" }
        player.tele(fragment.tile)
        player.floorItemOption(fragment, "Take")
        tick(3)
        assertEquals(5, player["soul_wars_tutorial_stage", 0])

        player.tele(spot(3573, 5423))
        player.talk(npc("soul_wars_tutorial_nomad_ruins"))
        assertEquals(6, player["soul_wars_tutorial_stage", 0])

        player.tele(spot(3611, 5403))
        player.talk(npc("soul_wars_tutorial_nomad_obelisk"))
        assertEquals(7, player["soul_wars_tutorial_stage", 0])

        npc("zimberfizz_tutorial_obelisk").directHit(player, 100)
        tick(8)
        player.skip()
        assertEquals(9, player["soul_wars_tutorial_stage", 0])
        val obelisk = GameObjects.at(spot(3614, 5407)).first { it.id.startsWith("soul_obelisk") }
        assertEquals("soul_obelisk_tutorial_blue", obelisk.id)

        player.tele(spot(3613, 5406))
        player.itemOnObject(obelisk, player.inventory.indexOf("soul_fragment_tutorial"))
        tick(3)
        player.skip()
        assertEquals(10, player["soul_wars_tutorial_stage", 0])
        assertEquals(99, player["soul_wars_red_avatar_level", 0])

        player.tele(spot(3611, 5403))
        player.talk(npc("soul_wars_tutorial_nomad_obelisk"))
        tick(14)
        player.skip()
        tick(6)
        assertEquals(13, player["soul_wars_tutorial_stage", 0])
        assertEquals("soul_wars_ghost", player.transform)

        player.talk(npc("soul_wars_tutorial_nomad_graveyard"))
        assertEquals(14, player["soul_wars_tutorial_stage", 0])
        assertEquals("", player.transform)

        player.tele(spot(3550, 5401))
        val portal = GameObjects.at(spot(3551, 5400)).first { it.id == "soul_wars_tutorial_portal_blue" }
        player.objectOption(portal, "Leave-tutorial")
        tick(3)
        player.skip()
        player.dialogueOption(1)
        tick()
        player.skip()

        assertEquals(null, Instances.owner(player.tile))
        assertTrue(player.equipped(EquipSlot.Cape).isEmpty())
        assertTrue(player["soul_wars_tutorial_complete", false])
        assertEquals(1, player.inventory.count("soul_wars_guide"))
    }

    @Test
    fun `Two players taking the demonstration are given a battlefield each`() {
        val lobbyNomad = createNPC("nomad_soul_wars", Tile(1892, 3177))
        val first = createPlayer(Tile(1891, 3177))
        val second = createPlayer(Tile(1892, 3176))
        for (player in listOf(first, second)) {
            player.open(player.interfaces.gameFrame)
            player.talk(lobbyNomad, choices = listOf(1, 1))
        }
        tick(22)

        assertTrue(Instances.owner(first.tile) != null)
        assertTrue(Instances.owner(second.tile) != null)
        assertTrue(Instances.owner(first.tile) != Instances.owner(second.tile))
    }

    @Test
    fun `A lost soul fragment can be won from Zimberfizz again`() {
        val lobbyNomad = createNPC("nomad_soul_wars", Tile(1892, 3177))
        val player = createPlayer(Tile(1891, 3177))
        player.open(player.interfaces.gameFrame)
        player.talk(lobbyNomad, choices = listOf(1, 1))
        tick(22)
        player["soul_wars_tutorial_stage"] = 3
        fun imp() = NPCs.first { it.id == "zimberfizz_tutorial_ruins" && Instances.owner(it.tile) == Instances.owner(player.tile) }
        fun fragment(tile: Tile) = FloorItems.at(tile).firstOrNull { it.id == "soul_fragment_tutorial" }

        val tile = imp().tile
        imp().directHit(player, 100)
        tick(8)
        // However long they take to pick it up
        tick(600)
        player.tele(tile)
        player.floorItemOption(fragment(tile)!!, "Take")
        tick(3)
        assertEquals(5, player["soul_wars_tutorial_stage", 0])

        player.itemOption("Destroy", "soul_fragment_tutorial")
        player.dialogueOption("confirm")
        tick(3)
        assertEquals(0, player.inventory.count("soul_fragment_tutorial"))
        assertEquals(3, player["soul_wars_tutorial_stage", 0])
        val again = imp().tile
        imp().directHit(player, 100)
        tick(8)
        assertEquals(4, player["soul_wars_tutorial_stage", 0])
        assertTrue(fragment(again) != null)
    }

    @Test
    fun `Leaving through Nomad takes everything from the demonstration away`() {
        val lobbyNomad = createNPC("nomad_soul_wars", Tile(1892, 3177))
        val player = createPlayer(Tile(1891, 3177))
        player.open(player.interfaces.gameFrame)
        player.talk(lobbyNomad, choices = listOf(1, 1))
        tick(22)
        val nomad = NPCs.first { it.id == "soul_wars_tutorial_nomad_avatar" && Instances.owner(it.tile) == Instances.owner(player.tile) }

        player.tele(nomad.tile.addY(-1))
        player.npcOption(nomad, "Leave-tutorial")
        tick(3)

        assertEquals(SoulWars.LOBBY, player.tile)
        assertTrue(player.equipped(EquipSlot.Cape).isEmpty())
        assertFalse(player.contains("soul_wars_tutorial"))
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

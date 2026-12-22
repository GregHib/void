package content.minigame.gnomeball

import WorldTest
import containsMessage
import content.entity.effect.transform
import dialogueContinue
import dialogueOption
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.Test
import playerOption
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GnomeballTest : WorldTest() {

    private val outside = Tile(2382, 3488)
    private val inside = Tile(2384, 3488)

    private fun gate() = GameObjects.find(Tile(2383, 3488), "gate_gnomeball_closed")

    private fun goal() = GameObjects.find(Tile(2404, 3488), "gnome_goal")

    private fun joined(tile: Tile = inside, name: String = "player"): Player {
        val player = createPlayer(outside, name)
        player.objectOption(gate(), "Open")
        tick(5)
        player.tele(tile)
        tick()
        return player
    }

    private fun Player.weapon() = equipped(EquipSlot.Weapon).id

    @Test
    fun `Entering through the gate puts weapons away and holds gnomeballs`() {
        val player = createPlayer(outside)
        player.equipment.transaction { set(EquipSlot.Weapon.index, world.gregs.voidps.engine.entity.item.Item("bronze_sword")) }
        player.inventory.add("gnomeball")

        player.objectOption(gate(), "Open")
        tick(5)

        assertTrue(player.tile.x >= 2383)
        assertTrue(Gnomeball.playing(player))
        assertEquals("", player.weapon())
        assertTrue(player.inventory.contains("bronze_sword"))
        assertFalse(player.inventory.contains("gnomeball"))

        player.itemOption("Wield", "bronze_sword")
        tick()
        assertEquals("", player.weapon())

        player.objectOption(gate(), "Open")
        tick(5)

        assertFalse(Gnomeball.playing(player))
        assertTrue(player.tile.x < 2383)
        assertTrue(player.inventory.contains("gnomeball"))
    }

    @Test
    fun `Referee explains the rules and throws the ball`() {
        val player = joined()
        val referee = createNPC("gnome_ball_referee", inside.addX(1))

        player.npcOption(referee, "Talk-to")
        tick(2)
        player.dialogueContinue(2)
        player.dialogueOption("line2")
        player.dialogueContinue(5)
        tick(3)

        assertEquals("gnomeball", player.weapon())
        assertTrue(player.containsMessage("You jump up and catch it."))
    }

    @Test
    fun `Winger runs alongside and passes the ball back`() {
        val player = joined(Tile(2390, 3484))
        Gnomeball.giveBall(player)
        val winger = createNPC("gnome_winger", Tile(2390, 3483))

        player.npcOption(winger, "Pass-to")
        tick(4)

        assertEquals("", player.weapon())
        assertEquals("gnome_winger_with_ball", winger.transform)

        tick(30)

        assertEquals("gnomeball", player.weapon())
        assertEquals("", winger.transform)
    }

    @Test
    fun `Gnome ballers tackle the ball carrier who can tackle them back`() {
        val player = joined(Tile(2392, 3488))
        val baller = createNPC("gnome_baller", Tile(2393, 3488))
        Gnomeball.giveBall(player)

        tick(4)

        assertEquals("", player.weapon())
        assertEquals("gnome_baller_with_ball", baller.transform)

        player.npcOption(baller, "Tackle")
        tick(5)

        assertEquals("gnomeball", player.weapon())
        assertEquals("gnome_baller_tackled", baller.transform)
    }

    @Test
    fun `Scoring five goals wins a gnomeball`() {
        val player = joined(Tile(2398, 3488))
        player.levels.set(Skill.Ranged, 99)

        repeat(5) {
            Gnomeball.giveBall(player)
            player.objectOption(goal(), "Shoot")
            tick(14)
        }
        player.objectOption(gate(), "Open")
        tick(20)

        assertTrue(player.experience.get(Skill.Ranged) > 0.0)
        assertTrue(player.inventory.contains("gnomeball"))
        assertEquals("", player.weapon())
    }

    @Test
    fun `Ball can be passed between players on the pitch`() {
        val first = joined(Tile(2392, 3488), "first")
        val second = joined(Tile(2394, 3488), "second")
        Gnomeball.giveBall(first)

        first.playerOption(second, "Pass")
        tick(4)

        assertEquals("", first.weapon())
        assertEquals("gnomeball", second.weapon())
    }

    @Test
    fun `Referee offers the rules while a gnome has the ball`() {
        val player = joined(Tile(2392, 3488))
        player["gnomeball_introduction"] = true
        createNPC("gnome_baller", Tile(2393, 3488))
        Gnomeball.giveBall(player)
        tick(4)
        val referee = createNPC("gnome_ball_referee", Tile(2391, 3488))

        player.npcOption(referee, "Talk-to")
        tick(2)
        player.dialogueContinue()
        player.dialogueOption("line2")
        player.dialogueContinue(2)
        tick(2)

        assertEquals("", player.weapon())
    }

    @Test
    fun `Referee hands out a new ball`() {
        val player = joined()
        player["gnomeball_introduction"] = true
        val referee = createNPC("gnome_ball_referee", inside.addX(1))

        player.npcOption(referee, "Talk-to")
        tick(2)
        player.dialogueContinue()
        tick(3)

        assertEquals("gnomeball", player.weapon())
    }

    @Test
    fun `Can't tackle while holding the ball`() {
        val player = joined(Tile(2392, 3488))
        val baller = createNPC("gnome_baller", Tile(2393, 3488))
        Gnomeball.giveBall(player)

        player.npcOption(baller, "Tackle")
        tick(1)

        assertTrue(player.containsMessage("You may not tackle when you have a ball."))
        assertEquals("", baller.transform)
    }

    @Test
    fun `Teleporting off the pitch ends the game`() {
        val player = joined()
        Gnomeball.giveBall(player)

        player.tele(2440, 3500)
        tick(2)

        assertFalse(Gnomeball.playing(player))
        assertEquals("", player.weapon())
    }
}

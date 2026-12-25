package content.area.troll_country.god_wars_dungeon.zaros

import WorldTest
import containsMessage
import content.entity.combat.hit.directHit
import dialogueOption
import npcOption
import objectOption
import org.junit.jupiter.api.Test
import set
import skipDialogues
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AncientPrisonTest : WorldTest() {

    private val frozenDoor get() = GameObjects.find(Tile(2884, 5276, 2), "godwars_frozen_door")

    @Test
    fun `Frozen door uses a charge going in but not out`() {
        val player = createPlayer(Tile(2885, 5279, 2))
        player.inventory.set(0, "frozen_key", 5)

        player.objectOption(frozenDoor, "Open")
        tick(3)
        assertEquals(Tile(2885, 5275, 2), player.tile)
        assertEquals(4, player.inventory.charges(player, 0))

        player.objectOption(frozenDoor, "Open")
        tick(3)
        assertEquals(Tile(2885, 5279, 2), player.tile)
        assertEquals(4, player.inventory.charges(player, 0))
    }

    @Test
    fun `Last charge opens the door and destroys the key`() {
        val player = createPlayer(Tile(2885, 5279, 2))
        player.inventory.set(0, "frozen_key", 1)

        player.objectOption(frozenDoor, "Open")
        tick(3)

        assertEquals(Tile(2885, 5275, 2), player.tile)
        assertTrue(player.inventory.isEmpty())
    }

    @Test
    fun `Frozen door needs a key`() {
        val player = createPlayer(Tile(2885, 5279, 2))

        player.objectOption(frozenDoor, "Open")
        tick(3)

        assertTrue(player.containsMessage("doesn't seem to budge"))
        assertEquals(Tile(2885, 5279, 2), player.tile)
    }

    @Test
    fun `Skeleton behind the door has a spare rope`() {
        val player = createPlayer(Tile(2888, 5274, 2))

        player.objectOption(GameObjects.find(Tile(2889, 5274, 2), "godwars_prison_skeleton"), "Investigate")
        tick(3)
        player.dialogueOption(1)
        tick(1)
        player.skipDialogues()
        assertEquals(1, player.inventory.count("rope"))

        player.objectOption(GameObjects.find(Tile(2889, 5274, 2), "godwars_prison_skeleton"), "Investigate")
        tick(3)
        assertTrue(player.containsMessage("There's nothing of interest here."))
        assertEquals(1, player.inventory.count("rope"))
    }

    @Test
    fun `Tie a rope to climb down and back up`() {
        val player = createPlayer(Tile(2885, 5274, 2))
        player.inventory.add("rope")
        val hole = GameObjects.find(Tile(2883, 5270, 2), "godwars_prison_hole_base")

        player.objectOption(hole, optionIndex = 0)
        tick(3)
        assertFalse(player.inventory.contains("rope"))
        assertTrue(player.containsMessage("You attach a rope to the broken pillar"))
        player.objectOption(hole, optionIndex = 0)
        tick(5)
        assertEquals(Tile(2855, 5221), player.tile)
        assertTrue(player.containsMessage("You climb down the tunnel..."))

        player.objectOption(GameObjects.find(Tile(2855, 5222), "godwars_prison_rope"), "Climb")
        tick(5)
        assertEquals(Tile(2885, 5274, 2), player.tile)
    }

    @Test
    fun `Squeeze through the pipe both ways`() {
        val player = createPlayer(Tile(2859, 5219))
        val pipe = GameObjects.find(Tile(2860, 5219), "godwars_prison_pipe")

        player.objectOption(pipe, "Squeeze-through")
        tick(2)
        player.dialogueOption(2)
        tick(8)
        assertEquals(Tile(2859, 5219), player.tile)

        player.objectOption(pipe, "Squeeze-through")
        tick(2)
        player.dialogueOption(1)
        tick(8)
        assertEquals(Tile(2862, 5219), player.tile)

        player.objectOption(pipe, "Squeeze-through")
        tick(8)
        assertEquals(Tile(2859, 5219), player.tile)
    }

    @Test
    fun `Followers count towards the kill count`() {
        val player = createPlayer(Tile(2870, 5210))
        val warrior = createNPC("ancient_warrior", Tile(2871, 5210))

        warrior.levels.set(Skill.Constitution, 10)
        warrior.directHit(player, 10)
        tick(2)

        assertEquals(1, player["zaros_killcount", 0])
    }

    @Test
    fun `Big door needs forty kills even in full ceremonial robes`() {
        val player = createPlayer(Tile(2899, 5204))
        for (piece in listOf("mask", "top", "legs", "gloves", "boots")) {
            player.equipment.add("ancient_ceremonial_$piece")
        }
        val door = GameObjects.find(Tile(2899, 5204), "big_door_zaros_closed")
        player["zaros_killcount"] = 39

        player.objectOption(door, "Open")
        tick(5)
        assertTrue(player.containsMessage("You will need to kill at least 40 of his followers"))
        assertEquals(Tile(2899, 5204), player.tile)

        player["zaros_killcount"] = 40
        player.objectOption(door, "Open")
        tick(5)
        assertTrue(player.tile in Areas["zaros_chamber"])
        assertTrue(player.containsMessage("The door devours the life force of 40 followers of Zaros that you have slain."))
        assertEquals(0, player["zaros_killcount", 0])
    }

    @Test
    fun `Kill counts survive climbing between the dungeon and the prison`() {
        val player = createPlayer(Tile(2885, 5274, 2))
        player["zaros_killcount"] = 12
        player["bandos_killcount"] = 7

        player.tele(2855, 5221, 0)
        tick(2)
        assertTrue(player.hasOpen("godwars_overlay"))
        assertEquals(12, player["zaros_killcount", 0])
        assertEquals(7, player["bandos_killcount", 0])

        player.tele(3200, 3200, 0)
        tick(2)
        assertFalse(player.hasOpen("godwars_overlay"))
        assertEquals(0, player["zaros_killcount", 0])
        assertEquals(0, player["bandos_killcount", 0])
    }

    @Test
    fun `Climbing into Nex's chamber warns first and is one way`() {
        val player = createPlayer(Tile(2907, 5204))
        val landslide = GameObjects.find(Tile(2908, 5202), "godwars_prison_landslide")

        player.objectOption(landslide, "Climb-over")
        tick(1)
        player.skipDialogues()
        assertEquals(Tile(2907, 5204), player.tile)
        player.dialogueOption(2)
        tick(1)
        assertTrue(player.containsMessage("Valuing your life, you stay where you are."))
        assertEquals(Tile(2907, 5204), player.tile)

        player.objectOption(landslide, "Climb-over")
        tick(1)
        player.skipDialogues()
        player.dialogueOption(1)
        tick(2)
        assertEquals(Tile(2911, 5204), player.tile)

        player.objectOption(landslide, "Climb-over")
        tick(2)
        assertEquals(Tile(2911, 5204), player.tile)
        assertTrue(player.containsMessage("It's too slippery to climb up from this side; you can't get out this way."))
    }

    @Test
    fun `Ashuelot opens the bank`() {
        val player = createPlayer(Tile(2902, 5206))
        val ashuelot = createNPC("ashuelot_reis", Tile(2902, 5205))

        player.npcOption(ashuelot, "Talk-to")
        tick(1)
        player.skipDialogues()
        player.dialogueOption(2)
        tick(1)

        assertTrue(player.hasOpen("bank"))
    }

    @Test
    fun `Ashuelot opens the bank without talking`() {
        val player = createPlayer(Tile(2902, 5206))
        val ashuelot = createNPC("ashuelot_reis", Tile(2902, 5205))

        player.npcOption(ashuelot, "Bank")
        tick(1)

        assertTrue(player.hasOpen("bank"))
    }
}

package content.skill.agility.shortcut

import WorldTest
import containsMessage
import objectOption
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal class GrappleTest : WorldTest() {

    @Test
    fun `Can't grapple to al kharid without mithril grapple`() {
        val player = createPlayer(Tile(3246, 3179))
        player.levels.set(Skill.Agility, 8)
        player.levels.set(Skill.Ranged, 38)
        player.levels.set(Skill.Strength, 19)
        val obj = GameObjects.find(Tile(3252, 3179), "lumbridge_broken_raft")
        player.objectOption(obj, "Grapple")

        tick()

        assertTrue(player.containsMessage("You need a mithril grapple"))
    }

    @Test
    fun `Can't grapple to al kharid without crossbow`() {
        val player = createPlayer(Tile(3246, 3179))
        player.levels.set(Skill.Agility, 8)
        player.levels.set(Skill.Ranged, 38)
        player.levels.set(Skill.Strength, 19)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        val obj = GameObjects.find(Tile(3252, 3179), "lumbridge_broken_raft")
        player.objectOption(obj, "Grapple")

        tick()

        assertTrue(player.containsMessage("You need a crossbow"))
    }

    @Test
    fun `Can't grapple to al kharid without levels`() {
        val player = createPlayer(Tile(3246, 3179))
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(3252, 3179), "lumbridge_broken_raft")
        player.objectOption(obj, "Grapple")

        tick()

        assertEquals("dialogue_message1", player.dialogue)
    }

    @Test
    fun `Can't grapple to al kharid too far away`() {
        val player = createPlayer(Tile(3246, 3181))
        player.levels.set(Skill.Agility, 8)
        player.levels.set(Skill.Ranged, 38)
        player.levels.set(Skill.Strength, 19)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(3252, 3179), "lumbridge_broken_raft")
        player.objectOption(obj, "Grapple")

        tick()

        assertTrue(player.containsMessage("I can't do that from here"))
    }

    @Test
    fun `Can grapple to al kharid`() {
        val player = createPlayer(Tile(3246, 3180))
        player.levels.set(Skill.Agility, 8)
        player.levels.set(Skill.Ranged, 38)
        player.levels.set(Skill.Strength, 19)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(3252, 3179), "lumbridge_broken_raft")
        player.objectOption(obj, "Grapple")

        tick(24)

        assertEquals(Tile(3259, 3180), player.tile)
    }

    @Test
    fun `Can't grapple to lumbridge too far away`() {
        val player = createPlayer(Tile(3259, 3178))
        player.levels.set(Skill.Agility, 8)
        player.levels.set(Skill.Ranged, 38)
        player.levels.set(Skill.Strength, 19)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(3252, 3179), "lumbridge_broken_raft")
        player.objectOption(obj, "Grapple")

        tick()

        assertTrue(player.containsMessage("I can't do that from here"))
    }

    @Test
    fun `Can grapple to lumbridge`() {
        val player = createPlayer(Tile(3259, 3180))
        player.levels.set(Skill.Agility, 8)
        player.levels.set(Skill.Ranged, 38)
        player.levels.set(Skill.Strength, 19)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(3252, 3179), "lumbridge_broken_raft")
        player.objectOption(obj, "Grapple")

        tick(24)

        assertEquals(Tile(3246, 3179), player.tile)
    }

    @Test
    fun `Grapple falador wall south`() {
        val player = createPlayer(Tile(3005, 3393))
        player.levels.set(Skill.Agility, 11)
        player.levels.set(Skill.Ranged, 19)
        player.levels.set(Skill.Strength, 37)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(3005, 3393), "falador_wall_south")
        player.objectOption(obj, "Grapple")

        tick(13)

        assertEquals(Tile(3005, 3394, 1), player.tile)
    }

    @Test
    fun `Grapple falador wall north`() {
        val player = createPlayer(Tile(3006, 3395))
        player.levels.set(Skill.Agility, 11)
        player.levels.set(Skill.Ranged, 19)
        player.levels.set(Skill.Strength, 37)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(3006, 3395), "falador_wall_north")
        player.objectOption(obj, "Grapple")

        tick(13)

        assertEquals(Tile(3006, 3394, 1), player.tile)
    }

    @Test
    fun `Can't jump down falador wall south`() {
        val player = createPlayer(Tile(3005, 3394, 1))
        val obj = GameObjects.find(Tile(3005, 3393, 1), "falador_wall_jump_south")
        player.objectOption(obj, "Jump")

        tick(2)

        assertTrue(player.containsMessage("You need an agility level of at least 4"))
    }

    @Test
    fun `Jump down falador wall south`() {
        val player = createPlayer(Tile(3005, 3394, 1))
        player.levels.set(Skill.Agility, 4)
        val obj = GameObjects.find(Tile(3005, 3393, 1), "falador_wall_jump_south")
        player.objectOption(obj, "Jump")

        tick(2)

        assertEquals(Tile(3005, 3393), player.tile)
    }

    @Test
    fun `Jump down falador wall north`() {
        val player = createPlayer(Tile(3006, 3394, 1))
        player.levels.set(Skill.Agility, 4)
        val obj = GameObjects.find(Tile(3006, 3395, 1), "falador_wall_jump_north")
        player.objectOption(obj, "Jump")

        tick(2)

        assertEquals(Tile(3006, 3395), player.tile)
    }

    @Test
    fun `Can't jump down falador wall north`() {
        val player = createPlayer(Tile(3006, 3394, 1))
        val obj = GameObjects.find(Tile(3006, 3395, 1), "falador_wall_jump_north")
        player.objectOption(obj, "Jump")

        tick(2)

        assertTrue(player.containsMessage("You need an agility level of at least 4"))
    }

    @Test
    fun `Can grapple from water obelisk to catherby`() {
        val player = createPlayer(Tile(2841, 3425))
        player.levels.set(Skill.Agility, 36)
        player.levels.set(Skill.Ranged, 39)
        player.levels.set(Skill.Strength, 22)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(2841, 3434), "catherby_crossbow_tree")
        player.objectOption(obj, "Grapple")

        tick(12)

        assertEquals(Tile(2841, 3432), player.tile)
    }

    @Test
    fun `Can't grapple to catherby wrong side of island`() {
        val player = createPlayer(Tile(2843, 3432))
        player.levels.set(Skill.Agility, 36)
        player.levels.set(Skill.Ranged, 39)
        player.levels.set(Skill.Strength, 22)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(2841, 3434), "catherby_crossbow_tree")
        player.objectOption(obj, "Grapple")

        tick()

        assertTrue(player.containsMessage("I can't do that from here"))
    }

    @Test
    fun `Can't grapple to catherby without mithril grapple`() {
        val player = createPlayer(Tile(2841, 3425))
        player.levels.set(Skill.Agility, 36)
        player.levels.set(Skill.Ranged, 39)
        player.levels.set(Skill.Strength, 22)
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(2841, 3434), "catherby_crossbow_tree")
        player.objectOption(obj, "Grapple")

        tick()

        assertTrue(player.containsMessage("You need a mithril grapple"))
    }

    @Test
    fun `Can't grapple to catherby without crossbow`() {
        val player = createPlayer(Tile(2841, 3425))
        player.levels.set(Skill.Agility, 36)
        player.levels.set(Skill.Ranged, 39)
        player.levels.set(Skill.Strength, 22)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        val obj = GameObjects.find(Tile(2841, 3434), "catherby_crossbow_tree")
        player.objectOption(obj, "Grapple")

        tick()

        assertTrue(player.containsMessage("You need a crossbow"))
    }

    @Test
    fun `Can't grapple to catherby without levels`() {
        val player = createPlayer(Tile(2841, 3425))
        player.levels.set(Skill.Agility, 35)
        player.levels.set(Skill.Ranged, 39)
        player.levels.set(Skill.Strength, 22)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(2841, 3434), "catherby_crossbow_tree")
        player.objectOption(obj, "Grapple")

        tick()

        assertEquals("dialogue_message2", player.dialogue)
    }

    @Test
    fun `Can grapple to white wolf mountain`() {
        val player = createPlayer(Tile(2866, 3429))
        player.levels.set(Skill.Agility, 32)
        player.levels.set(Skill.Ranged, 35)
        player.levels.set(Skill.Strength, 35)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(2869, 3429), "catherby_rocks")
        player.objectOption(obj, "Grapple")

        tick(12)

        assertEquals(Tile(2869, 3430), player.tile)
    }

    @Test
    fun `Can't grapple from wrong side of white wolf mountain`() {
        val player = createPlayer(Tile(2869, 3428))
        player.levels.set(Skill.Agility, 32)
        player.levels.set(Skill.Ranged, 35)
        player.levels.set(Skill.Strength, 35)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(2869, 3429), "catherby_rocks")
        player.objectOption(obj, "Grapple")

        tick()

        assertTrue(player.containsMessage("I can't do that from here"))
    }

    @Test
    fun `Can't grapple to white wolf mountain without mithril grapple`() {
        val player = createPlayer(Tile(2866, 3429))
        player.levels.set(Skill.Agility, 32)
        player.levels.set(Skill.Ranged, 35)
        player.levels.set(Skill.Strength, 35)
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(2869, 3429), "catherby_rocks")
        player.objectOption(obj, "Grapple")

        tick()

        assertTrue(player.containsMessage("You need a mithril grapple"))
    }

    @Test
    fun `Can't grapple to white wolf mountain without crossbow`() {
        val player = createPlayer(Tile(2866, 3429))
        player.levels.set(Skill.Agility, 32)
        player.levels.set(Skill.Ranged, 35)
        player.levels.set(Skill.Strength, 35)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        val obj = GameObjects.find(Tile(2869, 3429), "catherby_rocks")
        player.objectOption(obj, "Grapple")

        tick()

        assertTrue(player.containsMessage("You need a crossbow"))
    }

    @Test
    fun `Can't grapple to white wolf mountain without levels`() {
        val player = createPlayer(Tile(2866, 3429))
        player.levels.set(Skill.Agility, 31)
        player.levels.set(Skill.Ranged, 35)
        player.levels.set(Skill.Strength, 35)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(2869, 3429), "catherby_rocks")
        player.objectOption(obj, "Grapple")

        tick()

        assertEquals("dialogue_message2", player.dialogue)
    }

    @Test
    fun `Grapple yanille wall south`() {
        val player = createPlayer(Tile(2556, 3072))
        player.levels.set(Skill.Agility, 39)
        player.levels.set(Skill.Ranged, 21)
        player.levels.set(Skill.Strength, 38)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(2556, 3073), "yanille_grapple_wall")
        player.objectOption(obj, "Grapple")

        tick(15)

        assertEquals(Tile(2556, 3073, 1), player.tile)
    }

    @Test
    fun `Grapple yanille wall north`() {
        val player = createPlayer(Tile(2556, 3075))
        player.levels.set(Skill.Agility, 39)
        player.levels.set(Skill.Ranged, 21)
        player.levels.set(Skill.Strength, 38)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        val obj = GameObjects.find(Tile(2556, 3075), "yanille_grapple_wall")
        player.objectOption(obj, "Grapple")

        tick(13)

        assertEquals(Tile(2556, 3074, 1), player.tile)
    }

    @Test
    fun `Jump down yanille wall south`() {
        val player = createPlayer(Tile(2556, 3073, 1))
        player.levels.set(Skill.Agility, 4)
        val obj = GameObjects.find(Tile(2556, 3073, 1), "yanille_grapple_wall_jump")
        player.objectOption(obj, "Jump")

        tick(2)

        assertEquals(Tile(2556, 3072), player.tile)
    }

    @Test
    fun `Jump down yanille wall north`() {
        val player = createPlayer(Tile(2556, 3074, 1))
        player.levels.set(Skill.Agility, 4)
        val obj = GameObjects.find(Tile(2556, 3075, 1), "yanille_grapple_wall_jump")
        player.objectOption(obj, "Jump")

        tick(4)

        assertEquals(Tile(2556, 3075), player.tile)
    }

    @Test
    fun `Can't jump down yanille wall south`() {
        val player = createPlayer(Tile(2556, 3073, 1))
        val obj = GameObjects.find(Tile(2556, 3073, 1), "yanille_grapple_wall_jump")
        player.objectOption(obj, "Jump")

        tick(2)

        assertTrue(player.containsMessage("You need an agility level of at least 4"))
    }

    @Test
    fun `Can't jump down yanille wall north`() {
        val player = createPlayer(Tile(2556, 3074, 1))
        val obj = GameObjects.find(Tile(2556, 3073, 1), "yanille_grapple_wall_jump")
        player.objectOption(obj, "Jump")

        tick(3)

        assertTrue(player.containsMessage("You need an agility level of at least 4"))
    }

    @Test
    fun `Grapple south across the karamja river`() {
        val player = grappler(Tile(2874, 3143), agility = 53)
        player.objectOption(GameObjects.find(Tile(2873, 3134), "karamja_strong_tree"), "Grapple")

        tickIf { player.tile.y != 3136 }
        assertEquals(Tile(2874, 3136), player.tile)
        assertEquals("karamja_crossbow_tree_north_rope", tree(Tile(2874, 3144)))
        assertEquals("karamja_strong_tree_grapple", tree(Tile(2873, 3134)))
        assertEquals("grapple_rope", GameObjects.getShape(Tile(2874, 3139), ObjectShape.GROUND_DECOR)?.id)

        tick(34)
        assertEquals(Tile(2874, 3127), player.tile)
        assertEquals("karamja_crossbow_tree_north", tree(Tile(2874, 3144)))
        assertEquals("karamja_strong_tree", tree(Tile(2873, 3134)))
        assertEquals("karamja_crossbow_tree_south", tree(Tile(2873, 3125)))
        assertEquals(null, GameObjects.getShape(Tile(2874, 3130), ObjectShape.GROUND_DECOR))
        assertEquals(0.0, player.experience.get(Skill.Agility))
    }

    @Test
    fun `Grapple north across the karamja river`() {
        val player = grappler(Tile(2874, 3127), agility = 53)
        player.objectOption(GameObjects.find(Tile(2873, 3134), "karamja_strong_tree"), "Grapple")

        tickIf { player.tile.y != 3133 }
        assertEquals("karamja_strong_tree_grapple_south", tree(Tile(2873, 3134)))

        tick(30)
        assertEquals(Tile(2874, 3142), player.tile)
    }

    @TestFactory
    fun `Grapple off the island in the karamja river`() = listOf(
        Tile(2874, 3136) to Tile(2874, 3142),
        Tile(2874, 3133) to Tile(2874, 3127),
    ).map { (start, end) ->
        dynamicTest("Grapple from $start to $end") {
            val player = grappler(start, agility = 53)
            player.objectOption(GameObjects.find(Tile(2873, 3134), "karamja_strong_tree"), "Grapple")

            tick(25)
            assertEquals(end, player.tile)
            assertEquals("karamja_strong_tree", tree(Tile(2873, 3134)))
        }
    }

    @Test
    fun `Can't grapple across the karamja river without levels`() {
        val player = grappler(Tile(2874, 3142), agility = 52)
        player.objectOption(GameObjects.find(Tile(2873, 3134), "karamja_strong_tree"), "Grapple")

        tick(2)
        assertEquals("dialogue_message1", player.dialogue)
        assertEquals(Tile(2874, 3142), player.tile)
    }

    private fun tree(tile: Tile) = GameObjects.getShape(tile, ObjectShape.CENTRE_PIECE_STRAIGHT)?.id

    private fun grappler(tile: Tile, agility: Int): Player {
        val player = createPlayer(tile)
        player.levels.set(Skill.Agility, agility)
        player.levels.set(Skill.Ranged, 42)
        player.levels.set(Skill.Strength, 21)
        player.equipment.set(EquipSlot.Ammo.index, "mithril_grapple")
        player.equipment.set(EquipSlot.Weapon.index, "bronze_crossbow")
        return player
    }
}

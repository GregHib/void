package content.skill.agility.course

import FakeRandom
import WorldTest
import containsMessage
import floorItemOption
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import walk
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItem
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom

internal class WerewolfCourseTest : WorldTest() {

    private val landing = Tile(3538, 9911)

    @Test
    fun `A full lap gives 540 experience`() {
        val player = runner(Tile(3538, 9873))
        createNPC("agility_boss", Tile(3540, 9873))
        val trainer = createNPC("agility_trainer_2", Tile(3528, 9865))

        for (stone in listOf(Tile(3538, 9875), Tile(3538, 9877), Tile(3540, 9877), Tile(3540, 9879), Tile(3540, 9881))) {
            player.use(stone, "werewolf_stepping_stone", "Jump-to", 4)
            assertEquals(stone, player.tile)
        }
        assertEquals(50.0, player.experience.get(Skill.Agility))

        for (y in listOf(9893, 9896, 9899)) {
            player.use(Tile(3539, y), "werewolf_hurdle", "Jump", 16)
            assertEquals(y + 1, player.tile.y)
        }
        assertEquals(110.0, player.experience.get(Skill.Agility))

        player.use(Tile(3538, 9905), "werewolf_pipe", "Squeeze-through", 15)
        assertEquals(Tile(3538, 9910), player.tile)
        assertEquals(125.0, player.experience.get(Skill.Agility))

        player.floorItemOption(stick(), "Take")
        tick(4)
        assertEquals(1, player.inventory.count("stick"))

        player.use(Tile(3532, 9910), "werewolf_skull_slope", "Climb-up", 14)
        assertEquals(Tile(3530, 9910), player.tile)
        assertEquals(150.0, player.experience.get(Skill.Agility))

        player.use(Tile(3528, 9911), "werewolf_zip_line", "Teeth-grip", 17)
        assertEquals(Tile(3528, 9873), player.tile)
        assertEquals(350.0, player.experience.get(Skill.Agility))

        player.npcOption(trainer, "Give-Stick")
        tick(12)
        assertEquals(0, player.inventory.count("stick"))
        assertEquals(540.0, player.experience.get(Skill.Agility))
    }

    @Test
    fun `First stone needs level 60`() {
        val player = runner(Tile(3538, 9873))
        createNPC("agility_boss", Tile(3540, 9873))
        player.levels.set(Skill.Agility, 59)

        player.use(Tile(3538, 9875), "werewolf_stepping_stone", "Jump-to", 4)

        assertEquals(Tile(3538, 9873), player.tile)
        assertTrue(FloorItems.at(landing).isEmpty())
    }

    @Test
    fun `First stone can be clicked from a distance`() {
        val player = runner(Tile(3541, 9867))

        player.use(Tile(3538, 9875), "werewolf_stepping_stone", "Jump-to", 14)

        assertEquals(Tile(3538, 9875), player.tile)
        assertEquals(10.0, player.experience.get(Skill.Agility))
    }

    @Test
    fun `Walking to the first stone can be interrupted`() {
        val player = runner(Tile(3541, 9867))

        player.use(Tile(3538, 9875), "werewolf_stepping_stone", "Jump-to", 2)
        player.walk(Tile(3543, 9866))
        tick(14)

        assertEquals(Tile(3543, 9866), player.tile)
        assertEquals(0.0, player.experience.get(Skill.Agility))
    }

    @Test
    fun `Stones can't be skipped or crossed backwards`() {
        val player = runner(Tile(3538, 9875))

        player.use(Tile(3540, 9877), "werewolf_stepping_stone", "Jump-to", 4)
        assertEquals(Tile(3538, 9875), player.tile)

        player.tele(Tile(3538, 9877))
        tick()
        player.use(Tile(3538, 9875), "werewolf_stepping_stone", "Jump-to", 4)
        assertEquals(Tile(3538, 9877), player.tile)
        assertEquals(0.0, player.experience.get(Skill.Agility))
    }

    @Test
    fun `Obstacles can't be crossed backwards`() {
        val player = runner(Tile(3540, 9894))
        player.use(Tile(3539, 9893), "werewolf_hurdle", "Jump", 5)
        assertEquals(9894, player.tile.y)

        player.tele(Tile(3541, 9909))
        tick()
        player.use(Tile(3541, 9908), "werewolf_pipe", "Squeeze-through", 9)
        assertTrue(player.tile.y >= 9909)

        player.tele(Tile(3530, 9910))
        tick()
        player.use(Tile(3532, 9910), "werewolf_skull_slope", "Climb-up", 6)
        assertTrue(player.tile.x <= 3531)
        assertEquals(0.0, player.experience.get(Skill.Agility))
    }

    @Test
    fun `Holding a stick stops another being thrown`() {
        val player = runner(Tile(3538, 9873))
        createNPC("agility_boss", Tile(3540, 9873))
        player.inventory.add("stick")

        player.use(Tile(3538, 9875), "werewolf_stepping_stone", "Jump-to", 4)

        assertEquals(Tile(3538, 9875), player.tile)
        assertTrue(FloorItems.at(landing).isEmpty())
    }

    @Test
    fun `Stick is private and disappears after 150 ticks`() {
        val player = runner(Tile(3538, 9873))
        createNPC("agility_boss", Tile(3540, 9873))
        player.use(Tile(3538, 9875), "werewolf_stepping_stone", "Jump-to", 3)

        assertEquals(player.accountName, stick().owner)
        tick(140)
        assertNotNull(FloorItems.at(landing).firstOrNull())
        tick(11)
        assertTrue(FloorItems.at(landing).isEmpty())
    }

    @Test
    fun `Only one stick can be carried`() {
        val player = runner(Tile(3540, 9911))
        player.inventory.add("stick")
        val stick = createFloorItem("stick", Tile(3541, 9911), owner = player)

        player.floorItemOption(stick, "Take")
        tick(4)

        assertEquals(1, player.inventory.count("stick"))
        assertTrue(player.containsMessage("This stick isn't yours!"))
    }

    @Test
    fun `Trainer won't take a stick from a human`() {
        val player = runner(Tile(3528, 9866), ring = false)
        val trainer = createNPC("agility_trainer_2", Tile(3528, 9865))
        player.inventory.add("stick")

        player.npcOption(trainer, "Give-Stick")
        tick(2)

        assertNotNull(player.dialogue)
        assertEquals(1, player.inventory.count("stick"))
        assertEquals(0.0, player.experience.get(Skill.Agility))
    }

    @Test
    fun `Death slide can't be used with headgear`() {
        val player = runner(Tile(3528, 9910))
        player.equipment.set(EquipSlot.Hat.index, "bronze_full_helm")

        player.use(Tile(3528, 9911), "werewolf_zip_line", "Teeth-grip", 5)

        assertNotNull(player.dialogue)
        assertEquals(Tile(3528, 9910), player.tile)
    }

    @TestFactory
    fun `Falling off the death slide`() = listOf(
        Triple(0, 9893, 140.0),
        Triple(1, 9883, 160.0),
        Triple(2, 9879, 180.0),
    ).map { (stage, y, experience) ->
        dynamicTest("Fall at $y") {
            slip(stage)
            val player = runner(Tile(3528, 9910), name = "faller$stage")
            player.levels.set(Skill.Constitution, 990)

            player.use(Tile(3528, 9911), "werewolf_zip_line", "Teeth-grip", 14)

            assertEquals(Tile(3526, y), player.tile)
            assertEquals(experience, player.experience.get(Skill.Agility))
            assertTrue(player.levels.get(Skill.Constitution) in 690..890)
            // Out of the pit
            player.walkTo(Tile(3528, 9868))
            tick(30)
            assertEquals(Tile(3528, 9868), player.tile)
        }
    }

    @Test
    fun `Falling can kill`() {
        slip(0)
        val player = runner(Tile(3528, 9910))
        player.levels.set(Skill.Constitution, 100)
        player["skip_level_up"] = false

        player.use(Tile(3528, 9911), "werewolf_zip_line", "Teeth-grip", 24)

        assertFalse(player.tile.y > 9856)
    }

    @TestFactory
    fun `Never falls at the right levels`() = listOf(
        Triple(93, 1, 60.0),
        Triple(80, 80, 1.9),
    ).map { (agility, strength, weight) ->
        dynamicTest("$agility agility $strength strength ${weight}kg") {
            slip(0)
            val player = runner(Tile(3528, 9910), name = "slider$agility")
            player.levels.set(Skill.Agility, agility)
            player.levels.set(Skill.Strength, strength)
            player["weight"] = weight

            player.use(Tile(3528, 9911), "werewolf_zip_line", "Teeth-grip", 15)

            assertEquals(Tile(3528, 9873), player.tile)
        }
    }

    @Test
    fun `Falls can be turned off`() {
        slip(0)
        Settings.load(settings.apply { put("agility.disableCourseFailure", "true") })
        val player = runner(Tile(3528, 9910))

        player.use(Tile(3528, 9911), "werewolf_zip_line", "Teeth-grip", 15)

        settings.put("agility.disableCourseFailure", "false")
        assertEquals(Tile(3528, 9873), player.tile)
    }

    private fun slip(stage: Int) = setRandom(object : FakeRandom() {
        override fun nextInt(until: Int) = if (until == 3) stage else until - 1
        override fun nextInt(from: Int, until: Int) = from
    })

    private fun runner(start: Tile, ring: Boolean = true, name: String = "runner"): Player {
        // Players who log in on the course are sent back to the ladder
        val player = createPlayer(Tile(3543, 3463), name)
        if (ring) {
            player.equipment.set(EquipSlot.Ring.index, "ring_of_charos")
        }
        player.levels.set(Skill.Agility, 60)
        player.tele(start)
        tick()
        return player
    }

    private fun Player.use(tile: Tile, id: String, option: String, ticks: Int) {
        objectOption(GameObjects.find(tile, id), option)
        tick(ticks)
    }

    private fun stick(): FloorItem = FloorItems.at(landing).first()
}

package content.skill.fishing

import FakeRandom
import WorldTest
import containsMessage
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.definition.AnimationDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.setRandom

internal class FishingTest : WorldTest() {

    @Test
    fun `Fishing gives fish and removes bait`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int): Int = 0
        })
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Fishing, 20)
        val fishingSpot = createNPC("fishing_spot_lure_bait_lumbridge", emptyTile.addY(1))
        player.inventory.add("fly_fishing_rod")
        player.inventory.add("feather", 100)

        player.npcOption(fishingSpot, "Lure")
        tickIf { player.inventory.spaces >= 26 }

        assertTrue(player.inventory.count("feather") < 100)
        assertTrue(player.inventory.contains("raw_trout"))
        assertTrue(player.experience.get(Skill.Fishing) > 0)
    }

    @Test
    fun `Sacred clay harpoons catch fish with a harpoon's animation`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int): Int = 0
        })
        for (harpoon in listOf("sacred_clay_harpoon", "volatile_clay_harpoon")) {
            val player = createPlayer(emptyTile)
            player.levels.set(Skill.Fishing, 99)
            val fishingSpot = createNPC("fishing_spot_cage_harpoon_catherby", emptyTile.addY(1))
            player.inventory.add(harpoon)

            player.npcOption(fishingSpot, "Harpoon")
            assertEquals(AnimationDefinitions.get("fish_harpoon").id, AnimationDefinitions.getOrNull("fish_$harpoon")?.id, harpoon)
            tickIf { player.inventory.spaces >= 27 }

            assertTrue(player.inventory.contains("raw_swordfish"), harpoon)
            assertTrue(player.containsMessage("You start harpooning fish."), harpoon)
        }
    }

    @Test
    fun `Higher level fish are rolled before lower level fish`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int): Int = 0
        })
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Fishing, 99)
        val fishingSpot = createNPC("fishing_spot_tai_bwo_wannai", emptyTile.addY(1))
        player.inventory.add("small_fishing_net")

        player.npcOption(fishingSpot, "Net")
        tickIf { player.inventory.spaces >= 27 }

        assertTrue(player.inventory.contains("raw_karambwanji"))
        assertFalse(player.inventory.contains("raw_shrimps"))
    }

    @Test
    fun `Bait is only used for fish the player can catch`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int): Int = 0
        })
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Fishing, 25)
        val fishingSpot = createNPC("fishing_spot_lure_bait_lumbridge", emptyTile.addY(1))
        player.inventory.add("fly_fishing_rod")
        player.inventory.add("feather", 100)
        player.inventory.add("stripy_feather", 100)

        player.npcOption(fishingSpot, "Lure")
        tickIf { player.inventory.spaces >= 25 }

        assertTrue(player.inventory.contains("raw_trout"))
        assertEquals(100, player.inventory.count("stripy_feather"))
    }

    @Test
    fun `Fishing spot catches have levels and are listed highest level first`() {
        for (spot in Tables.get("fishing_spots").rows()) {
            for (option in listOf("net", "bait", "lure", "cage", "harpoon")) {
                val fish = Tables.itemListOrNull("${spot.stringId}.$option") ?: continue
                val levels = fish.map { Tables.int("fishing.$it.level") }
                assertEquals(levels.sortedDescending(), levels, "${spot.rowId} $option $fish")
            }
        }
    }

    @Test
    fun `Catch cave eels in the lumbridge swamp caves`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int): Int = 0
        })
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Fishing, 38)
        val fishingSpot = createNPC("fishing_spot_lumbridge_swamp_caves", emptyTile.addY(1))
        player.inventory.add("fishing_rod")
        player.inventory.add("fishing_bait", 100)

        player.npcOption(fishingSpot, "Bait")
        tickIf { player.inventory.spaces >= 26 }

        assertTrue(player.inventory.contains("raw_cave_eel"))
    }
}

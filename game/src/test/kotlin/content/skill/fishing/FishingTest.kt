package content.skill.fishing

import FakeRandom
import WorldTest
import containsMessage
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.AnimationDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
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
    fun `Clay harpoons catch fish with the class five harpoon's animation`() {
        setRandom(object : FakeRandom() {
            // Enormous fish roll out of 1000 or more
            override fun nextInt(until: Int): Int = if (until >= 1000) 1 else 0
        })
        for (harpoon in listOf("sacred_clay_harpoon", "volatile_clay_harpoon")) {
            val player = createPlayer(emptyTile)
            player.levels.set(Skill.Fishing, 99)
            val fishingSpot = createNPC("fishing_spot_cage_harpoon_catherby", emptyTile.addY(1))
            player.inventory.add(harpoon)

            player.npcOption(fishingSpot, "Harpoon")
            assertEquals(AnimationDefinitions.get("harpoon_class_5_fish").id, AnimationDefinitions.getOrNull("fish_$harpoon")?.id, harpoon)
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

    @Test
    fun `Agility levels allow two fish to be caught at once`() {
        setRandom(object : FakeRandom() {
            // Enormous fish roll out of 1000 or more
            override fun nextInt(until: Int): Int = if (until >= 1000) 1 else 0
        })
        for ((fish, message) in listOf("raw_tuna" to "two tuna.", "raw_swordfish" to "two swordfish.", "raw_shark" to "two sharks.")) {
            val player = harpoon(fish, agility = Tables.intRange("fishing.$fish.agility").first)

            assertEquals(2, player.inventory.count(fish), fish)
            assertTrue(player.containsMessage("Your quick reactions allow you to catch $message"), fish)
            assertEquals(Tables.int("fishing.$fish.xp").toDouble(), player.experience.get(Skill.Fishing) - Level.experience(player.levels.get(Skill.Fishing)), 0.1, fish)
        }
    }

    @Test
    fun `Only one fish is caught without the agility level or space for two`() {
        setRandom(object : FakeRandom() {
            // Enormous fish roll out of 1000 or more
            override fun nextInt(until: Int): Int = if (until >= 1000) 1 else 0
        })
        for (fish in listOf("raw_tuna", "raw_swordfish", "raw_shark")) {
            val lowLevel = harpoon(fish, agility = Tables.intRange("fishing.$fish.agility").first - 1)
            assertEquals(1, lowLevel.inventory.count(fish), fish)

            val lowSpace = harpoon(fish, agility = 99, spaces = 1)
            assertEquals(1, lowSpace.inventory.count(fish), fish)
            assertFalse(lowSpace.containsMessage("Your quick reactions"), fish)
        }
    }

    @Test
    fun `Double catch chance stops rising at the agility limit`() {
        val row = Rows.get("fishing.raw_tuna")
        val limit = row.intRange("agility").last
        val chances = row.intRange("double_chance")
        // Highest roll which passes at level 99 but not at the limit
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int): Int = chances.last
        })
        assertTrue(Level.success(99, chances))
        assertFalse(Level.success(limit, chances))

        val player = harpoon("raw_tuna", agility = 99)

        assertEquals(1, player.inventory.count("raw_tuna"))
    }

    @Test
    fun `Enormous fish are caught on members worlds`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int): Int = 0
        })
        for ((fish, message) in listOf("raw_swordfish" to "swordfish!", "raw_shark" to "shark!")) {
            val player = harpoon(fish, agility = 1, caught = fish.replace("raw_", "big_"))

            assertFalse(player.inventory.contains(fish), fish)
            assertTrue(player.containsMessage("You catch an enormous $message"), fish)
        }
    }

    @Test
    fun `Enormous fish aren't caught on free worlds`() {
        Settings.load(mapOf("world.members" to "false"))
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int): Int = 0
        })

        val player = harpoon("raw_swordfish", agility = 1)

        assertFalse(player.inventory.contains("big_swordfish"))
    }

    private fun harpoon(fish: String, agility: Int, spaces: Int = 27, caught: String = fish): Player {
        val player = createPlayer(emptyTile)
        val level = Tables.int("fishing.$fish.level")
        player.experience.set(Skill.Fishing, Level.experience(level))
        player.levels.set(Skill.Fishing, level)
        player.levels.set(Skill.Agility, agility)
        val spot = if (fish == "raw_shark") "fishing_spot_big_net_harpoon_catherby" else "fishing_spot_cage_harpoon_catherby"
        val fishingSpot = createNPC(spot, emptyTile.addY(1))
        player.inventory.add("harpoon")
        player.inventory.add("bucket", 27 - spaces)

        player.npcOption(fishingSpot, "Harpoon")
        tickIf { !player.inventory.contains(caught) }
        return player
    }
}

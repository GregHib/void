package content.skill.prayer

import FakeRandom
import WorldTest
import content.entity.combat.hit.hit
import content.skill.prayer.PrayerConfigs.ACTIVE_PRAYERS
import content.skill.prayer.PrayerConfigs.PRAYERS
import content.skill.prayer.PrayerConfigs.USING_QUICK_PRAYERS
import interfaceOption
import itemOnObject
import itemOption
import net.pearx.kasechange.toSentenceCase
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.client.instruction.handle.interactObject
import world.gregs.voidps.engine.data.definition.GraphicDefinitions
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.Experience
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom

internal class PrayerTest : WorldTest() {

    @Test
    fun `Falador castle altar can be used to switch prayers with the ancient hymnal`() {
        val player = createPlayer()
        player.experience.set(Skill.Prayer, Experience.MAXIMUM_EXPERIENCE)
        player.levels.set(Skill.Prayer, 1)
        player.inventory.add("ancient_hymnal")
        val altar = GameObjects.add("prayer_altar_zaros", player.tile)

        player.itemOnObject(altar, 0)
        tick()

        assertEquals(player.levels.getMax(Skill.Prayer), player.levels.get(Skill.Prayer))
        assertEquals("curses", player[PRAYERS])
    }

    @Test
    fun `Senntisten Zaros altar recharges and switches prayers`() {
        val player = createPlayer()
        player.experience.set(Skill.Prayer, Experience.MAXIMUM_EXPERIENCE)
        player.levels.set(Skill.Prayer, 1)
        val altar = GameObjects.add("prayer_altar_zaros_senntisten", player.tile)
        player.addVarbit(ACTIVE_PRAYERS, "protect_from_melee")
        player[USING_QUICK_PRAYERS] = true

        player.interactObject(altar, "Pray")
        tick()

        assertEquals(player.levels.getMax(Skill.Prayer), player.levels.get(Skill.Prayer))
        assertEquals("curses", player[PRAYERS])
        assertFalse(player.containsVarbit(ACTIVE_PRAYERS, "protect_from_melee"))
        assertFalse(player[USING_QUICK_PRAYERS, false])

        player.interactObject(altar, "Pray-at")
        tick()

        assertFalse(player.isCurses())
    }

    @Test
    fun `Active prayers drain prayer points`() {
        val player = createPlayer()
        player.experience.set(Skill.Prayer, Experience.MAXIMUM_EXPERIENCE)

        player.interfaceOption("prayer_list", "regular_prayers", optionIndex = 0, slot = 27)
        tick()
        assertTrue(player.praying("piety"))
        tickIf(limit = 1000) { player.levels.get(Skill.Prayer) > 0 }

        assertEquals(0, player.levels.get(Skill.Prayer))
        assertFalse(player.praying("piety"))
    }

    @Test
    fun `Active curses drain prayer points`() {
        val player = createPlayer()
        player.experience.set(Skill.Prayer, Experience.MAXIMUM_EXPERIENCE)
        player[PrayerConfigs.PRAYERS] = "curses"

        player.interfaceOption("prayer_list", "regular_prayers", optionIndex = 0, slot = 19)
        tick()
        assertTrue(player.praying("turmoil"))
        tickIf(limit = 1000) { player.levels.get(Skill.Prayer) > 0 }

        assertEquals(0, player.levels.get(Skill.Prayer))
        assertFalse(player.praying("turmoil"))
    }

    private val bones = listOf(
        "bones",
        "wolf_bones",
        "big_bones",
        "dragon_bones",
        "babydragon_bones",
        "frost_dragon_bones",
        "wyvern_bones",
    )

    @TestFactory
    fun `Bury bone grants prayer experience`() = bones.map { bone ->
        dynamicTest("Bury ${bone.toSentenceCase()}") {
            val player = createPlayer()
            player.inventory.add(bone)

            player.itemOption("Bury", bone)
            tick()

            assertNotEquals(0.0, player.experience.get(Skill.Prayer))
            assertFalse(player.inventory.contains(bone))
        }
    }

    @TestFactory
    fun `Offering bones on altar grants prayer experience`() = bones.map { bone ->
        dynamicTest("Offer ${bone.toSentenceCase()}") {
            val player = createPlayer(Tile(3244, 3207))
            player.inventory.add(bone)
            val altar = GameObjects.find(Tile(3243, 3206), "prayer_altar_lumbridge")

            player.itemOnObject(altar, 0)
            tick(2)

            assertNotEquals(0.0, player.experience.get(Skill.Prayer))
            assertFalse(player.inventory.contains(bone))
        }
    }

    @Test
    fun `Offering bones grants half again the burying experience`() {
        val player = createPlayer(Tile(3244, 3207))
        player.inventory.add("bones")
        val altar = GameObjects.find(Tile(3243, 3206), "prayer_altar_lumbridge")

        player.itemOnObject(altar, 0)
        tick(2)

        assertEquals(6.7, player.experience.get(Skill.Prayer))
    }

    @Test
    fun `Deflected damage doesn't carry the deflecting player's spell`() {
        setRandom(object : FakeRandom() {
            override fun nextDouble() = 0.5
        })
        val attacker = createPlayer(Tile(3229, 3215))
        val defender = createPlayer(Tile(3230, 3215))
        defender[PRAYERS] = "curses"
        defender.addVarbit(PrayerConfigs.ACTIVE_CURSES, "deflect_magic", refresh = false)
        defender["autocast_spell"] = "ice_burst"

        val impact = GraphicDefinitions.get("ice_burst_impact").id
        var shown = false
        // Not enough to kill the defender, as players are processed in a random order and the dead can't strike back
        attacker.hit(defender, offensiveType = "magic", spell = "fire_strike", damage = 100, delay = 0)
        repeat(3) {
            tick()
            shown = shown || attacker.visuals.primaryGraphic.id == impact || attacker.visuals.secondaryGraphic.id == impact
        }

        // Struck back, but not with an ice burst landing on them
        assertTrue(attacker.levels.get(Skill.Constitution) < attacker.levels.getMax(Skill.Constitution))
        assertFalse(shown)
    }
}

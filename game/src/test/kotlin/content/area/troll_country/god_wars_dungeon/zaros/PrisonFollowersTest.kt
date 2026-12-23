package content.area.troll_country.god_wars_dungeon.zaros

import FakeRandom
import WorldTest
import containsMessage
import content.entity.combat.hit.hit
import content.entity.combat.target
import content.entity.effect.stunned
import content.entity.effect.toxin.poisoned
import content.skill.prayer.PrayerConfigs
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.entity.character.mode.combat.CombatApi
import world.gregs.voidps.engine.entity.character.npc.hunt.Hunt
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PrisonFollowersTest : WorldTest() {

    private val tile = Tile(2870, 5210)

    @ParameterizedTest
    @CsvSource(
        "ancient_warrior,crush_defence,240",
        "ancient_ranger,range_defence,230",
        "ancient_mage_god_wars_dungeon,magic_defence,250",
        "blood_reaver,magic_defence,100",
    )
    fun `Followers ignore those with enough armour`(id: String, bonus: String, required: Int) {
        val player = createPlayer(tile)
        val npc = createNPC(id, tile.addX(2))

        player[bonus] = required
        Hunt.hunt(npc, player, "ancient_prison")
        tick()
        assertEquals(null, npc.target)

        player[bonus] = required - 1
        Hunt.hunt(npc, player, "ancient_prison")
        tick(2)
        assertEquals(player, npc.target)
    }

    @Test
    fun `Rangers stun and disable prayers`() {
        val player = createPlayer(tile)
        val ranger = createNPC("ancient_ranger", tile.addX(3))

        CombatApi.attack(ranger, player, "ancient_ranger:binding_arrow")
        tick(2)
        assertTrue(player.stunned)
        assertTrue(player.containsMessage("The arrow binds you to the spot!"))
        assertFalse(player.containsMessage("You've been stunned!"))
        assertTrue(player.softTimers.contains("sever"))
    }

    @Test
    fun `Warriors dust misses those two tiles away`() {
        val player = createPlayer(tile)
        val still = createPlayer(tile.addY(2))
        player.levels.set(Skill.Constitution, 990)
        still.levels.set(Skill.Constitution, 990)
        val warrior = createNPC("ancient_warrior", tile.addX(8))

        CombatApi.attack(warrior, player, "ancient_warrior:dust")
        CombatApi.attack(createNPC("ancient_warrior", tile.addX(9)), still, "ancient_warrior:dust")
        player.walkTo(tile.addX(-3))
        // Two ticks for each step, the last lands on them before it hurts
        tick(5)
        assertEquals(990, still.levels.get(Skill.Constitution))
        tick(2)

        assertEquals(990, player.levels.get(Skill.Constitution))
        assertTrue(still.levels.get(Skill.Constitution) in 588..790)
    }

    @Test
    fun `Reaver magic goes through prayer at a quarter`() {
        val player = createPlayer(tile)
        player.levels.set(Skill.Constitution, 990)
        player.addVarbit(PrayerConfigs.ACTIVE_PRAYERS, "protect_from_magic")
        val reaver = createNPC("blood_reaver", tile.addX(3))

        assertEquals(25, reaver.hit(player, offensiveType = "magic", damage = 100))
    }

    @ParameterizedTest
    @CsvSource("ancient_mage_god_wars_dungeon,ancient_mage", "glacies,nex_mage")
    fun `Mages can miss`(id: String, definition: String) {
        val player = createPlayer(tile)
        player.levels.set(Skill.Constitution, 990)
        player.levels.set(Skill.Prayer, 90)
        player["magic_defence"] = 249
        val mage = createNPC(id, tile.addX(3))
        setRandom(object : FakeRandom() {
            override fun nextDouble() = 0.999999
            override fun nextInt(until: Int) = until - 1
        })

        CombatApi.attack(mage, player, "$definition:magic")
        tick(5)

        assertEquals(990, player.levels.get(Skill.Constitution))
        assertEquals(90, player.levels.get(Skill.Prayer))
        assertFalse(player.poisoned)
    }
}

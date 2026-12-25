package content.area.troll_country.god_wars_dungeon.zaros

import FakeRandom
import WorldTest
import containsMessage
import content.entity.combat.hit.directHit
import content.entity.combat.hit.hit
import content.entity.combat.target
import content.entity.effect.stunned
import content.entity.effect.toxin.poisoned
import content.skill.prayer.PrayerConfigs
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.entity.character.mode.combat.CombatApi
import world.gregs.voidps.engine.entity.character.npc.hunt.Hunt
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.drop.ItemDrop
import world.gregs.voidps.engine.get
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.math.roundToInt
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

    @ParameterizedTest
    @CsvSource("ancient_warrior", "ancient_ranger", "ancient_mage_god_wars_dungeon", "blood_reaver")
    fun `Followers come back after being killed`(id: String) {
        val player = createPlayer(tile)
        val npc = createNPC(id, tile.addX(2))

        npc.levels.set(Skill.Constitution, 10)
        npc.directHit(player, 10)
        tick(10)
        assertTrue(npc.hide)
        tick(30)

        assertFalse(npc.hide)
        assertFalse(npc.dead)
        assertEquals(npc.levels.getMax(Skill.Constitution), npc.levels.get(Skill.Constitution))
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

    @ParameterizedTest
    @CsvSource("0,1", "1,0")
    fun `Mages only drain prayer some of the time`(roll: Int, drained: Int) {
        val player = createPlayer(tile)
        player.levels.set(Skill.Constitution, 990)
        player.levels.set(Skill.Prayer, 90)
        // Enough to not be attacked by it a second time
        player["magic_defence"] = 250
        val mage = createNPC("ancient_mage_god_wars_dungeon", tile.addX(3))
        setRandom(object : FakeRandom() {
            override fun nextDouble() = 0.0
            override fun nextInt(until: Int) = if (until == 4) roll else until - 1
            override fun nextInt(from: Int, until: Int) = until - 1
        })

        CombatApi.attack(mage, player, "ancient_mage:magic")
        tick(5)

        assertTrue(player.levels.get(Skill.Constitution) < 990)
        assertEquals(90 - drained, player.levels.get(Skill.Prayer))
    }

    @ParameterizedTest
    @CsvSource("ancient_warrior,5,1", "ancient_ranger,3,4")
    fun `Followers attack as often as recorded`(id: String, speed: Int, distance: Int) {
        val player = createPlayer(tile)
        player.levels.set(Skill.Constitution, 990)
        val npc = createNPC(id, tile.addX(distance))
        npc.interactPlayer(player, "Attack")
        val attacks = mutableListOf<Int>()
        for (tick in 0 until 30) {
            val before = npc.remaining("action_delay")
            tick()
            player.levels.set(Skill.Constitution, 990)
            if (npc.remaining("action_delay") > before) {
                attacks.add(tick)
            }
        }
        assertTrue(attacks.size > 3)
        assertTrue(attacks.zipWithNext { a, b -> b - a }.all { it == speed }, "$attacks")
    }

    @ParameterizedTest
    @CsvSource("nex_secondary,torva pernix virtus zaryte,102", "ancient_mage_secondary,ancient_ceremonial,21")
    fun `Rare drops are as common as players logged`(id: String, prefixes: String, rate: Int) {
        val table = get<DropTables>().getValue(id)
        val chance = table.drops.filterIsInstance<ItemDrop>().filter { drop -> prefixes.split(" ").any { drop.id.startsWith(it) } }.sumOf { it.chance }
        assertEquals(rate, (table.roll / chance.toDouble()).roundToInt())
        assertTrue(table.drops.sumOf { it.chance } <= table.roll)
    }
}

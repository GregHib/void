package content.minigame.shades_of_mortton

import WorldTest
import containsMessage
import itemOnItem
import itemOnObject
import objectOption
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import skillCreation
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FuneralPyresTest : WorldTest() {

    private val pyreTile = Tile(3465, 3283)

    private fun mourner(name: String = "mourner", level: Int = 99): Player {
        val player = createPlayer(Tile(3464, 3284), name)
        player["shades_of_mortton"] = "completed"
        player.levels.set(Skill.Firemaking, level)
        return player
    }

    private fun pyre() = GameObjects.find(pyreTile) { it.id.startsWith("funeral_pyre") }

    private fun Player.use(item: String) {
        itemOnObject(pyre(), inventory.indexOf(item))
        tick(2)
    }

    @TestFactory
    fun `Remains only burn on strong enough logs`() = Tables.get("funeral_pyre_logs").rows().flatMap { row ->
        listOf("loar", "phrin", "riyl", "asyn", "fiyr").map { shade ->
            dynamicTest("$shade on ${row.rowId}") {
                val player = mourner("${shade}_${row.rowId}".take(12) + row.id)
                player.inventory.add(row.rowId)
                player.inventory.add("${shade}_remains")
                player.inventory.add("tinderbox")

                player.use(row.rowId)
                assertEquals(row.obj("pyre"), pyre().id)
                player.use("${shade}_remains")

                val xp = row.int("${shade}_remains")
                if (xp == 0) {
                    assertEquals(row.obj("pyre"), pyre().id)
                    assertTrue(player.inventory.contains("${shade}_remains"))
                } else {
                    assertEquals(row.obj("pyre_remains"), pyre().id)
                    player.objectOption(pyre(), "Light")
                    tickIf(40) { player.experience.get(Skill.Prayer) == 0.0 }
                    assertEquals(xp / 10.0, player.experience.get(Skill.Prayer))
                    assertEquals(row.int("burn_xp") / 10.0, player.experience.get(Skill.Firemaking))
                    tick(6)
                    // The stand at the end of the pyre
                    val reward = FloorItems.at(Tile(3465, 3286)).single()
                    assertEquals(player.accountName, reward.owner)
                    assertTrue(reward.id == "coins" || reward.id.contains("_key_"))
                    FloorItems.remove(reward)
                }
                tick(55)
                assertEquals("funeral_pyre", pyre().id)
                Players.remove(player)
            }
        }
    }

    @ParameterizedTest
    @CsvSource(
        "3465, 3283, 3464, 3284, 3465, 3286",
        "3466, 3282, 3467, 3283, 3469, 3282",
        "3465, 3279, 3464, 3280, 3465, 3278",
        "3462, 3282, 3463, 3283, 3461, 3282",
    )
    fun `Rewards appear on the stand at the foot of the pyre`(x: Int, y: Int, playerX: Int, playerY: Int, standX: Int, standY: Int) {
        val stand = Tile(standX, standY)
        assertNotNull(GameObjects.findOrNull(stand, "shade_stone_stand"))
        val player = mourner()
        player.tele(playerX, playerY)
        tick(1)
        player.inventory.add("tinderbox")
        player.inventory.add("arctic_pyre_logs")
        player.inventory.add("loar_remains")

        fun pyre() = GameObjects.find(Tile(x, y)) { it.id.startsWith("funeral_pyre") }
        player.itemOnObject(pyre(), 1)
        tick(2)
        player.itemOnObject(pyre(), 2)
        tick(2)
        player.objectOption(pyre(), "Light")
        tick(10)

        assertEquals(1, FloorItems.at(stand).size)
        tick(5)
    }

    @Test
    fun `Another player's pyre can't be used`() {
        val player = mourner()
        val thief = mourner("thief")
        player.inventory.add("magic_pyre_logs")
        thief.inventory.add("fiyr_remains")

        player.use("magic_pyre_logs")
        thief.use("fiyr_remains")

        assertEquals("funeral_pyre_magic", pyre().id)
        assertTrue(thief.inventory.contains("fiyr_remains"))
        assertTrue(thief.containsMessage("isn't your pyre"))
        tick(55)
    }

    @Test
    fun `Only one of two players arriving together uses the pyre`() {
        val first = mourner()
        val second = mourner("second")
        for (player in listOf(first, second)) {
            player.tele(3462, 3284)
            player.inventory.add("pyre_logs")
        }
        tick(2)

        first.itemOnObject(pyre(), 0)
        second.itemOnObject(pyre(), 0)
        tick(5)

        val players = listOf(first, second)
        assertEquals(1, players.sumOf { it.inventory.count("pyre_logs") })
        assertEquals(1, players.count { it.contains("funeral_pyre_logs_${pyreTile.id}") })
        tick(55)
    }

    @Test
    fun `Unlit pyres are lost`() {
        val player = mourner()
        player.inventory.add("pyre_logs")

        player.use("pyre_logs")
        tick(55)

        assertEquals("funeral_pyre", pyre().id)
        assertNull(player.get<String>("funeral_pyre_logs_${pyreTile.id}"))
    }

    @Test
    fun `Can't place logs without the level`() {
        val player = mourner(level = 79)
        player.inventory.add("magic_pyre_logs")

        player.use("magic_pyre_logs")

        assertEquals("funeral_pyre", pyre().id)
        assertTrue(player.inventory.contains("magic_pyre_logs"))
    }

    @Test
    fun `Doses are taken from several vials`() {
        val player = mourner()
        player.inventory.add("magic_logs")
        player.inventory.add("sacred_oil_1")
        player.inventory.add("sacred_oil_2")
        player.inventory.add("sacred_oil_4")

        player.itemOnItem("sacred_oil_4", "magic_logs")
        tick(4)

        assertEquals(1, player.inventory.count("magic_pyre_logs"))
        assertEquals(2, player.inventory.count("vial"))
        assertEquals(1, player.inventory.count("sacred_oil_3"))
        assertEquals(16.0, player.experience.get(Skill.Firemaking))
    }

    @Test
    fun `Coat several logs`() {
        val player = mourner()
        player.inventory.add("logs", 3)
        player.inventory.add("sacred_oil_4")

        player.itemOnItem("logs", "sacred_oil_4")
        tick(2)
        player.skillCreation("Pyre logs", 2)
        tick(8)

        assertEquals(2, player.inventory.count("pyre_logs"))
        assertEquals(1, player.inventory.count("logs"))
        assertEquals(1, player.inventory.count("vial"))
        assertEquals(24.0, player.experience.get(Skill.Firemaking))
    }

    @Test
    fun `Not enough doses changes nothing`() {
        val player = mourner()
        player.inventory.add("magic_logs")
        player.inventory.add("sacred_oil_3")

        player.itemOnItem("sacred_oil_3", "magic_logs")
        tick(4)

        assertEquals(1, player.inventory.count("magic_logs"))
        assertEquals(1, player.inventory.count("sacred_oil_3"))
    }
}

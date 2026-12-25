package content.area.fremennik_province.miscellania

import WorldTest
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.timer.setCurrentTime
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KingdomTest : WorldTest() {

    private fun regent(royalTrouble: Boolean = true): Player {
        day(100)
        val player = createPlayer(emptyTile)
        player["throne_of_miscellania"] = "completed"
        if (royalTrouble) {
            player["royal_trouble"] = "completed"
        }
        Kingdom.update(player)
        return player
    }

    private fun day(day: Long) = setCurrentTime { TimeUnit.DAYS.toMillis(day) }

    @Test
    fun `A day at full approval pays the most subjects can earn`() {
        val player = regent()
        player["kingdom_coffers"] = 7_500_000
        player["kingdom_approval"] = 127

        day(101)
        Kingdom.update(player)

        assertEquals(7_425_000, player["kingdom_coffers", 0])
        assertEquals(1143, player["kingdom_points", 0])
        assertEquals(126, player["kingdom_approval", 0])
    }

    @Test
    fun `Pay is lower and approval falls faster before Royal Trouble`() {
        val player = regent(royalTrouble = false)
        player["kingdom_coffers"] = 5_000_000
        player["kingdom_approval"] = 127

        day(101)
        Kingdom.update(player)

        assertEquals(4_950_000, player["kingdom_coffers", 0])
        assertEquals(124, player["kingdom_approval", 0])
    }

    @Test
    fun `A tenth of the coffers is paid when it's under the limit`() {
        val player = regent()
        player["kingdom_coffers"] = 10_000

        day(101)
        Kingdom.update(player)

        assertEquals(8_995, player["kingdom_coffers", 0])
    }

    @Test
    fun `Subjects are only paid once a day`() {
        val player = regent()
        player["kingdom_coffers"] = 1_000_000

        day(101)
        repeat(3) {
            Kingdom.update(player)
        }

        assertEquals(925_000, player["kingdom_coffers", 0])
    }

    @Test
    fun `Every day away is paid for`() {
        val once = regent()
        once["kingdom_coffers"] = 1_275_000
        once["kingdom_approval"] = 127
        val daily = createPlayer(emptyTile, "daily")
        daily["throne_of_miscellania"] = "completed"
        daily["royal_trouble"] = "completed"
        Kingdom.update(daily)
        daily["kingdom_coffers"] = 1_275_000
        daily["kingdom_approval"] = 127

        for (day in 101L..107L) {
            day(day)
            Kingdom.update(daily)
        }
        Kingdom.update(once)

        // https://runescape.wiki/w/Managing_Miscellania?oldid=3745236#Coffers 1.275m is enough for seven days
        assertEquals(750_000, once["kingdom_coffers", 0])
        for (variable in listOf("kingdom_coffers", "kingdom_approval", "kingdom_points")) {
            assertEquals(daily[variable, 0], once[variable, 0], variable)
        }
    }

    @Test
    fun `Full coffers last ninety days`() {
        val player = regent()
        player["kingdom_coffers"] = 7_500_000

        day(190)
        Kingdom.update(player)

        assertEquals(750_000, player["kingdom_coffers", 0])
    }

    @Test
    fun `Years away empties the coffers and stops at the lowest approval`() {
        val player = regent()
        player["kingdom_coffers"] = 7_500_000
        player["kingdom_approval"] = 127

        day(20_000)
        Kingdom.update(player)

        assertEquals(0, player["kingdom_coffers", 0])
        assertEquals(32, player["kingdom_approval", 32])
        assertTrue(player["kingdom_points", 0] in 1..Kingdom.MAX_POINTS)
    }

    @Test
    fun `Storerooms hold a limited amount`() {
        val player = regent()
        player["kingdom_coffers"] = 7_500_000
        player["kingdom_approval"] = 127
        player["kingdom_points"] = Kingdom.MAX_POINTS - 10

        day(110)
        Kingdom.update(player)

        assertEquals(Kingdom.MAX_POINTS, player["kingdom_points", 0])
    }

    @Test
    fun `Nothing is paid for the days before the kingdom was first managed`() {
        day(20_000)
        val player = createPlayer(emptyTile)
        player["throne_of_miscellania"] = "completed"
        player["kingdom_coffers"] = 1_000_000

        Kingdom.update(player)

        assertEquals(1_000_000, player["kingdom_coffers", 0])
        assertEquals(0, player["kingdom_points", 0])
    }

    @Test
    fun `Moving the clock back pays nothing`() {
        val player = regent()
        player["kingdom_coffers"] = 1_000_000

        day(50)
        Kingdom.update(player)
        day(100)
        Kingdom.update(player)

        assertEquals(1_000_000, player["kingdom_coffers", 0])
    }

    @Test
    fun `Approval stays within bounds`() {
        val player = regent()

        Kingdom.changeApproval(player, 500)
        assertEquals(100, Kingdom.approvalPercent(player))

        Kingdom.changeApproval(player, -500)
        assertEquals(0, Kingdom.approvalPercent(player))
    }

    @Test
    fun `Only quests make a regent`() {
        val player = createPlayer(emptyTile)
        assertFalse(Kingdom.regent(player))

        player["royal_trouble"] = "completed"
        assertFalse(Kingdom.etceteria(player))

        player["throne_of_miscellania"] = "completed"
        assertTrue(Kingdom.regent(player))
        assertTrue(Kingdom.etceteria(player))
    }
}

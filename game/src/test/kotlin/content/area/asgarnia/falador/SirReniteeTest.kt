package content.area.asgarnia.falador

import WorldTest
import content.entity.player.effect.skull
import dialogueContinue
import dialogueOption
import npcOption
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SirReniteeTest : WorldTest() {

    private fun createCustomer(coins: Int = 0): Player {
        val player = createPlayer(emptyTile, "customer")
        player.levels.set(Skill.Construction, 16)
        if (coins > 0) {
            player.inventory.add("coins", coins)
        }
        return player
    }

    private fun Player.talk() {
        val renitee = createNPC("sir_renitee", emptyTile.addY(1))
        npcOption(renitee, "Talk-to")
        tick()
        dialogueContinue()
        dialogueOption("line1")
        dialogueContinue(3)
    }

    /**
     * Continues to the menu of the first four crests
     */
    private fun Player.changeCrest() {
        talk()
        dialogueOption("line1")
        dialogueContinue(5)
        dialogueOption("line1")
        dialogueContinue(2)
    }

    private fun crest(id: String) = Tables.get("family_crests").rows().indexOfFirst { it.rowId == id } + 1

    @Test
    fun `Discover a family crest for free`() {
        val player = createCustomer()
        player.talk()
        player.dialogueOption("line1")
        player.dialogueContinue(5)

        assertEquals(crest("asgarnia"), player["heraldry_crest", 0])
        assertTrue(player["family_values_task", false])
    }

    @Test
    fun `No crest without the level to display one`() {
        val player = createCustomer()
        player.levels.set(Skill.Construction, 15)
        player.talk()
        player.dialogueOption("line1")
        player.dialogueContinue(5)

        assertEquals(0, player["heraldry_crest", 0])
    }

    @Test
    fun `Change to a different crest`() {
        val player = createCustomer(coins = 5000)
        player["heraldry_crest"] = crest("varrock")
        player.changeCrest()

        player.dialogueOption("line5")
        player.dialogueOption("line5")
        player.dialogueOption("line1")

        assertEquals(crest("jogre"), player["heraldry_crest", 0])
        assertEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Can't change crest without enough coins`() {
        val player = createCustomer(coins = 4999)
        player["heraldry_crest"] = crest("varrock")
        player.changeCrest()

        player.dialogueOption("line2")

        assertEquals(crest("varrock"), player["heraldry_crest", 0])
        assertEquals(4999, player.inventory.count("coins"))
    }

    @ParameterizedTest
    @CsvSource("guthix,1,line2", "horse,1,line4", "saradomin,3,line1", "skull,3,line2")
    fun `Crests with requirements are refused`(crest: String, pages: Int, line: String) {
        val player = createCustomer(coins = 5000)
        player["heraldry_crest"] = crest("varrock")
        player.changeCrest()

        repeat(pages) {
            player.dialogueOption("line5")
        }
        player.dialogueOption(line)

        assertEquals(crest("varrock"), player["heraldry_crest", 0])
        assertEquals(5000, player.inventory.count("coins"))
    }

    @ParameterizedTest
    @CsvSource("guthix,1,line2", "horse,1,line4", "saradomin,3,line1", "skull,3,line2")
    fun `Crests are given to players who meet their requirements`(crest: String, pages: Int, line: String) {
        val player = createCustomer(coins = 5000)
        player["heraldry_crest"] = crest("varrock")
        player.experience.set(Skill.Prayer, Level.experience(70))
        player.inventory.add("toy_horsey_white")
        player.skull()
        player.changeCrest()

        repeat(pages) {
            player.dialogueOption("line5")
        }
        player.dialogueOption(line)

        assertEquals(crest(crest), player["heraldry_crest", 0])
        assertEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Money crest costs more`() {
        val player = createCustomer(coins = 500_000)
        player["heraldry_crest"] = crest("varrock")
        player.changeCrest()

        player.dialogueOption("line5")
        player.dialogueOption("line5")
        player.dialogueOption("line4")
        player.dialogueContinue()
        player.dialogueOption("line1")
        player.dialogueContinue()

        assertEquals(crest("money"), player["heraldry_crest", 0])
        assertEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Voucher gets a money crest back after the Child of Saradomin task`() {
        val player = createCustomer(coins = 10_000)
        player["heraldry_crest"] = crest("money")
        player.experience.set(Skill.Prayer, Level.experience(70))
        player.changeCrest()
        player.dialogueContinue(6)
        repeat(3) {
            player.dialogueOption("line5")
        }
        player.dialogueOption("line1")
        player.dialogueContinue(3)

        assertEquals(crest("saradomin"), player["heraldry_crest", 0])
        assertTrue(player["child_of_saradomin_task", false])
        assertEquals(1, player.inventory.count("money_crest_voucher"))

        player.changeCrest()
        player.dialogueOption("line5")
        player.dialogueOption("line5")
        player.dialogueOption("line4")
        player.dialogueContinue()
        player.dialogueOption("line1")
        player.dialogueContinue()

        assertEquals(crest("money"), player["heraldry_crest", 0])
        assertEquals(0, player.inventory.count("money_crest_voucher"))
        assertEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Buy a map with enough quest points`() {
        val player = createCustomer(coins = 1000)
        player["quest_points"] = 51
        player.talk()
        player.dialogueOption("line2")
        player.dialogueContinue(2)
        player.dialogueOption("line3")
        player.dialogueContinue()
        player.dialogueOption("line1")
        player.dialogueContinue()
        player.dialogueOption("line1")
        player.dialogueContinue()

        assertEquals(1, player.inventory.count("small_map"))
        assertEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Can't buy a painting without its quests`() {
        val player = createCustomer(coins = 1000)
        player.talk()
        player.dialogueOption("line2")
        player.dialogueContinue(2)
        player.dialogueOption("line1")
        player.dialogueContinue()
        player.dialogueOption("line2")
        player.dialogueContinue(3)

        assertFalse(player.inventory.contains("elena_portrait"))
        assertEquals(1000, player.inventory.count("coins"))
    }
}

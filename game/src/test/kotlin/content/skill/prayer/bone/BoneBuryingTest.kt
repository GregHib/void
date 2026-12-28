package content.skill.prayer.bone

import WorldTest
import itemOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

class BoneBuryingTest : WorldTest() {

    @ParameterizedTest
    @CsvSource(
        "bones, 4.5",
        "bones_dungeoneering, 4.5",
        "bat_bones_dungeoneering, 5.3",
        "big_bones_dungeoneering, 15.0",
        "dragon_bones_dungeoneering, 72.0",
        "frost_dragon_bones_dungeoneering, 180.0",
    )
    fun `Bury bones for prayer experience`(bones: String, experience: Double) {
        val player = createPlayer()
        player.inventory.add(bones)

        player.itemOption("Bury", bones)
        tick()

        assertEquals(0, player.inventory.count(bones))
        assertEquals(experience, player.experience.get(Skill.Prayer))
    }
}

package content.entity.death

import WorldTest
import content.entity.player.combat.special.MAX_SPECIAL_ATTACK
import content.entity.player.combat.special.specialAttackEnergy
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.PlayerLevels
import world.gregs.voidps.type.Tile

class PlayerDeathSpecialAttackTest : WorldTest() {

    @Test
    fun `Death restores special attack energy`() {
        val player = createPlayer(Tile(3222, 3218))
        player.experience.player = player
        player.levels.link(player, PlayerLevels(player.experience))
        player.specialAttackEnergy = 0

        player.levels.set(Skill.Constitution, 0)
        tick(10)

        assertEquals(MAX_SPECIAL_ATTACK, player.specialAttackEnergy)
    }
}

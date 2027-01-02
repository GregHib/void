package content.entity.player

import content.bot.isBot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.isAdmin
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.network.LoginRefusal

/**
 * Worlds only for players with a high enough total level
 * https://runescape.wiki/w/Server?oldid=3819483#Skill_Total
 */
class SkillTotalWorld : Script {

    init {
        require(required in setOf(0, 1000, 1500)) { "Unsupported world.skillTotal: $required, use 0, 1000 or 1500." }

        playerLogin {
            if (isBot || isAdmin() || total() >= required) {
                return@playerLogin null
            }
            if (required == 1000) LoginRefusal.SKILL_TOTAL_1000 else LoginRefusal.SKILL_TOTAL_1500
        }
    }

    private val required: Int
        get() = Settings["world.skillTotal", 0]

    private fun Player.total() = Skill.all.sumOf { if (it == Skill.Constitution) levels.getMax(it) / 10 else levels.getMax(it) }
}

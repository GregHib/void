package content.area.misthalin.tutorial_island

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.Experience
import world.gregs.voidps.engine.entity.character.player.skill.level.Level

/**
 * Nothing on the island is meant to outlive it: skills stay at the levels the
 * instructors hand out, and the player can't teleport away or be traded with.
 */
class TutorialRestrictions : Script {

    init {
        playerSpawn {
            // Repair accounts which lost their starting constitution experience on the island
            val constitution = Experience.defaultExperience[Skill.Constitution.ordinal]
            if (experience.direct(Skill.Constitution) < constitution) {
                // Set directly so it doesn't count as gaining experience or levels
                experience.experience[Skill.Constitution.ordinal] = constitution
                levels.clear(Skill.Constitution)
            }
            if (!inTutorial) {
                return@playerSpawn
            }
            options.remove("Trade with")
            options.remove("Req Assist")
        }

        // The instructors only ever hand out a level or two, so clamp rather than block
        // experience; blocking would divert it to the assist handler instead.
        maxLevelChanged { skill, _, to ->
            if (!inTutorial) {
                return@maxLevelChanged
            }
            val cap = cap(skill)
            if (to <= cap) {
                return@maxLevelChanged
            }
            experience.set(skill, Level.experience(skill, cap))
        }

        for (type in listOf("ancient", "lunar", "tablet", "scroll", "jewellery", "lyre")) {
            teleportTakeOff(type) { !inTutorial }
        }

        playerDeath {
            if (!inTutorial) {
                return@playerDeath
            }
            it.dropItems = false
        }
    }

    private fun cap(skill: Skill): Int = if (skill == Skill.Constitution) 100 else 3

    companion object {
        fun restore(player: Player) {
            player.options.set(4, "Trade with")
            player.options.set(7, "Req Assist")
        }
    }
}

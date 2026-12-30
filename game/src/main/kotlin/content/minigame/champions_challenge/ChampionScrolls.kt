package content.minigame.champions_challenge

import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import content.quest.messageScroll
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasMax
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

class ChampionScrolls : Script {

    init {
        itemOption("Read", "*_champions_scroll") { (item) ->
            val champion = Tables.get("champions").rows().first { it.item("scroll") == item.id }
            messageScroll(List(FIRST_LINE) { "" } + champion.stringList("challenge"), handwriting = true)
        }

        // https://youtu.be/6NzA5xHZ01s?t=325
        itemOption("Read", "scroll_of_knowledge") {
            statement("You open the scroll. The moves described in the scroll allow you to advance a combat skill. (Level 50 required)")
            firstSkills()
        }
    }

    private suspend fun Player.firstSkills() {
        choice(TITLE) {
            option("Attack") { learn(Skill.Attack) }
            option("Strength") { learn(Skill.Strength) }
            option("Defence") { learn(Skill.Defence) }
            option("More...") { secondSkills() }
        }
    }

    private suspend fun Player.secondSkills() {
        choice(TITLE) {
            option("Constitution") { learn(Skill.Constitution) }
            option("Ranged") { learn(Skill.Ranged) }
            option("Magic") { learn(Skill.Magic) }
            option("More...") { lastSkills() }
        }
    }

    private suspend fun Player.lastSkills() {
        choice(TITLE) {
            option("Prayer") { learn(Skill.Prayer) }
            option("Summoning") { learn(Skill.Summoning) }
            option("Nothing at the moment")
            option("Back...") { secondSkills() }
        }
    }

    private suspend fun Player.learn(skill: Skill) {
        val level = if (skill == Skill.Constitution) REQUIRED_LEVEL * 10 else REQUIRED_LEVEL
        if (!hasMax(skill, level)) {
            statement("You need a ${skill.name} level of at least $REQUIRED_LEVEL to learn from this scroll.") // TODO proper message
            return
        }
        if (inventory.remove("scroll_of_knowledge")) {
            inc("champions_knowledge_scrolls_used")
            exp(skill, EXPERIENCE)
            message("As you read the scroll, you learn some advanced combat techniques known only to champions. You gain ${EXPERIENCE.toInt()} ${skill.name} XP.")
        }
    }

    private companion object {
        private const val TITLE = "Which stat would you like to advance?"
        private const val REQUIRED_LEVEL = 50
        private const val EXPERIENCE = 10_000.0
        private const val FIRST_LINE = 3
    }
}

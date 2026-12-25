package content.area.misthalin.varrock.museum

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp

class OrlandoSmith : Script {

    init {
        npcOperate("Talk-to", "orlando_smith") {
            if (kudos >= 153) {
                set("kudos_on_the_kudos_task", true)
            }
            if (!get("museum_quiz_started", false)) {
                npc<Happy>("G'day there, mate! We've got a quiz on our displays. Fancy having a go?") // TODO proper message
                choice {
                    option<Happy>("Sure thing.") {
                        // TODO proper message
                        set("museum_quiz_started", true)
                        npc<Happy>("Good on ya! Take a look at the plaque in front of each display and answer the questions.") // TODO proper message
                    }
                    option<Neutral>("No thanks.")
                }
                return@npcOperate
            }
            if (Tables.get("museum_quiz").rows().any { get("museum_quiz_${it.string("display")}", 0) < MuseumDisplays.QUESTIONS }) {
                npc<Happy>("There are still some displays you haven't answered the questions for, mate.") // TODO proper message
                return@npcOperate
            }
            if (!get("museum_quiz_rewarded", false)) {
                set("museum_quiz_rewarded", true)
                exp(Skill.Hunter, 1000.0)
                exp(Skill.Slayer, 1000.0)
            }
            npc<Happy>("Thanks for all your help, mate. Hope you enjoy the museum!")
        }
    }
}

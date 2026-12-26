package content.skill.construction

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.skill.construction.HouseServant.Companion.beds
import content.skill.construction.HouseServant.Companion.say
import content.skill.construction.HouseServant.Companion.speak
import content.skill.construction.HouseServant.Companion.wage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * Servants waiting in the Servants' Guild in Ardougne, who are interviewed before being hired for their first wage
 * https://runescape.wiki/w/Servant?oldid=3565577
 */
class ServantsGuild : Script {
    init {
        npcOperate("Talk-to", "rick_2,maid_ardougne_2,cook_ardougne_2,butler_ardougne_2,demon_butler_ardougne_2") { (target) ->
            interview(target.def(this).stringId.removeSuffix("_2").removeSuffix("_ardougne"))
        }
    }

    private suspend fun Player.interview(id: String) {
        val row = Rows.getOrNull("house_servants.$id") ?: return
        speak(row, "offer")
        choice {
            option<Neutral>("What can you do?") {
                speak(row, "skills")
            }
            option<Neutral>("Tell me about your previous jobs.") {
                for (line in row.stringList("jobs")) {
                    say(row, line)
                }
                if (id == "rick") {
                    player<Neutral>("So you've been in West Ardougne?")
                    npc<Neutral>("poh_rick", "Yeah, but I ain't got the plague or nuthin'! Honest, guv!")
                }
            }
            option("You're hired!") {
                hire(id, row)
            }
        }
    }

    private suspend fun Player.hire(id: String, row: RowDefinition) {
        if (levels.get(Skill.Construction) < row.int("level")) {
            speak(row, "low_level")
            return
        }
        if (get("house_servant", "none") != "none") {
            // https://oldschool.runescape.wiki/w/Transcript:Rick
            statement("You already have a servant.")
            return
        }
        if (beds() < 2) {
            // https://oldschool.runescape.wiki/w/Transcript:Rick
            statement("You need a second bedroom with a bed for your servant to sleep in.")
            return
        }
        if (!inventory.remove("coins", wage(row))) {
            player<Neutral>("You're hired... well, I don't have the money on me, but can I owe you? I'm good for it, honest.")
            speak(row, "unpaid")
            return
        }
        set("house_servant", id)
        set("house_servant_jobs", 0)
        player<Happy>("You're hired!")
        speak(row, "hired")
    }
}

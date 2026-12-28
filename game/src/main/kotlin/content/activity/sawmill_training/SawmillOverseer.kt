package content.activity.sawmill_training

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.ChoiceOption
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.type.random

/**
 * Jill, who runs the place and pays for finished jobs with experience.
 * https://runescape.wiki/w/Transcript:Overseer
 */
class SawmillOverseer : Script {

    init {
        npcOperate("Talk-to", "overseer") {
            npc<Angry>("Yes? What do you want? I'm very busy!")
            choice {
                option<Quiz>("What is this place?") {
                    npc<Neutral>("This is the sawmill training area, where we take the more qualified woodcutters on work experience.")
                    player<Quiz>("Work experience?")
                    npc<Neutral>("Yeah. You work, you gain experience. You DO NOT gain planks, as I have to tell everyone.")
                    player<Quiz>("Not even a few...")
                    npc<Angry>("NO PLANKS!")
                    player<Neutral>("Okay, okay.")
                    questions()
                }
                whoAreYou()
                whatToDo()
                option<Neutral>("Nothing, thanks.")
            }
        }

        npcOperate("Finish job", "overseer") {
            if (!get("sawmill_job", false)) {
                statement("You should get a job from the job board first.")
                return@npcOperate
            }
            choice("Are you ready to complete the order?<br>(All planks remaining in the wagon will be submitted)") {
                option("Yes.") {
                    finish()
                }
                option("No.")
            }
        }
    }

    private suspend fun Player.questions() {
        choice {
            whoAreYou()
            whatToDo()
            option<Neutral>("Bye.")
        }
    }

    private fun ChoiceOption.whoAreYou() {
        option<Quiz>("Who are you?") {
            npc<Neutral>("The name's Jill. I'm the sawmill overseer.")
            player<Happy>("Pleased to meet y-")
            npc<Angry>("I'm in charge of this place, so no fooling around!")
            questions()
        }
    }

    private fun ChoiceOption.whatToDo() {
        option<Quiz>("What should I be doing?") {
            npc<Neutral>("Well, first grab a job from the board. There's short and long jobs: pick whichever you fancy.")
            npc<Neutral>("Then you stock up on wood from the piles and stack it in the hopper. The machine will do its magic and, before you know it, you'll have a stack of planks at the other end.")
            npc<Neutral>("Take these, with a saw, to the workbench to cut the planks you need.")
            npc<Neutral>("All the finished planks go straight into the cart, but you can take out any excess planks and use them for the next batch, if you like.")
            npc<Neutral>("Just let me know when you're ready to send an order.")
            questions()
        }
    }

    private suspend fun Player.finish() {
        val planks = Tables.get("sawmill_planks").rows()
        if (planks.any { SawmillCart.count(this, it) < SawmillCart.target(this, it) }) {
            // Line from another server, not found in a recording
            npc<Neutral>("I don't think you've got all the planks you need for this order. Come back when you're done.")
            return
        }
        val large = get("sawmill_large_job", false)
        for (plank in planks) {
            set("sawmill_cart_${plank.string("type")}", 0)
        }
        set("sawmill_job", false)
        set("sawmill_offers", false)
        // The 2011 wiki has figures from 4,290 to 4,395 for quick jobs, how it varies isn't known
        exp(Skill.Woodcutting, Tables.int("sawmill_jobs.${if (large) "large" else "quick"}.xp").toDouble())
        if (large) {
            set("double_jointed_task", true)
        }
        if (random.nextBoolean()) {
            npc<Happy>("Good job! I'll fill in the paperwork and send them on their way.")
        } else {
            npc<Happy>("Nice work, but don't stop. There's more jobs available.")
        }
    }
}

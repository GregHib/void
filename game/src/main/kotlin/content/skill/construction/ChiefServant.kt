package content.skill.construction

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.skill.construction.HouseServant.Companion.beds
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * The chief servant of the Servants' Guild explains what servants do and dismisses them
 * https://oldschool.runescape.wiki/w/Transcript:Chief_servant
 */
class ChiefServant : Script {
    init {
        npcOperate("Talk-to", "chief_servant_ardougne") {
            agency()
        }
    }

    private suspend fun Player.agency() {
        npc<Neutral>("Welcome to the Ardougne Domestic Service Agency!")
        val hired = get("house_servant", "none") != "none"
        choice {
            if (hired) {
                option<Neutral>("I'd like to dismiss my servant, please.") {
                    npc<Neutral>("Oh dear, are you sure?")
                    choice {
                        option<Neutral>("Yes, I want to dismiss my servant.") {
                            set("house_servant", "none")
                            npc<Neutral>("Very well, you no longer have a servant.")
                        }
                        option<Neutral>("No, I'll keep my servant for now.")
                    }
                }
            } else {
                option<Neutral>("Tell me about servants.") {
                    npc<Neutral>("Do you need help around your house? Our trained, efficient workers are ready to serve you.")
                    npc<Neutral>("They can cook meals for you and your friends, make tea, serve drinks, greet guests, and even take items to and from the bank for you.")
                    npc<Neutral>("The more expensive servants will be able to make trips to the bank more quickly. Some of them can also go to the sawmill to change logs to planks for you.")
                    npc<Neutral>("Remember, you'll need to keep paying your servant. You pay them once when you hire them, and then they'll periodically ask for wages. You can dismiss your servant at any time.")
                }
            }
            option<Neutral>("Can I hire a servant?") {
                npc<Neutral>(
                    when {
                        !contains("house_location") -> "Do you even own a house? These are strictly domestic servants; they won't follow you around the world!"
                        hired -> "According to our records, one of our people is already working for you. If you want to hire a different one you will have to dismiss them."
                        beds() < 2 -> "First you'll need to make sure you have a servant's room. A servant will automatically take the second-best bedroom, leaving the best for yourself, of course! So you will need to build two bedrooms in your house."
                        else -> "Certainly! We have a number of servants here now looking for work. Why not have a chat to them and see which one you would like to hire?"
                    },
                )
            }
            option<Happy>("Thank you.")
        }
    }
}

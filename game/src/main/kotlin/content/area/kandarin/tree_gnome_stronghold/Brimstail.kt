package content.area.kandarin.tree_gnome_stronghold

import content.activity.treasure_trails.ClueScroll
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import content.skill.runecrafting.EssenceMine
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Teleport

class Brimstail : Script {

    init {
        npcOperate("Talk-to", "brimstail") { (target) ->
            if (ClueScroll.challenge(this, target)) {
                return@npcOperate
            }
            if (!questCompleted("rune_mysteries")) {
                npc<Happy>("Hello adventurer, what can I do for you?")
                player<Quiz>("What's that cute creature wandering around?")
                npc<Neutral>("Oh Izzie? He's my pet.")
                player<Happy>("What kind of creature is Izzie?")
                npc<Neutral>("I'm not sure. He's very cute though don't you think? It's very restful having a pet, especially when you are stuck in a cave for as long as I am!")
                player<Happy>("So, what do you do down here anyway?")
                npc<Neutral>("Isn't that obvious? I investigate Thaumaturgy, I research the Arcane, I attempt to explain the inexplicable.")
                npc<Neutral>("Anyway, on that note, it's time for me to get back to work.")
                return@npcOperate
            }
            npc<Happy>("Hello adventurer, Sedridor has told me all about you! What can I do for you?")
            choice {
                option<Quiz>("Can you teleport me to the Rune Essence Mine?") {
                    npc<Happy>("Okay. Hold onto your hat!")
                    EssenceMine.teleport(target, this)
                }
                option<Happy>("Nothing for now, thanks!") {
                    npc<Happy>("Okay. Just remember that a friend of a wizard is a friend of mine!")
                }
            }
        }

        npcOperate("Teleport", "brimstail") { (target) ->
            if (questCompleted("rune_mysteries")) {
                EssenceMine.teleport(target, this)
            } else {
                message("You need to have completed the Rune Mysteries Quest to use this feature.")
            }
        }

        objTeleportTakeOff("Enter", "brimstails_cave_entrance") { _, _ ->
            message("You duck down as you enter this small door.")
            Teleport.CONTINUE
        }

        objTeleportTakeOff("Exit", "brimstails_cave_exit_*") { _, _ ->
            message("You crouch your way through a cramped tunnel.")
            Teleport.CONTINUE
        }
    }
}

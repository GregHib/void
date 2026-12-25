package content.minigame.skullball

import content.area.morytania.haunted_woods.WerewolfGuard
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has

/**
 * https://runescape.wiki/w/Transcript:Skullball_Boss
 */
class SkullballBoss : Script {

    init {
        npcOperate("Talk-To", "skullball_boss") {
            if (!WerewolfGuard.disguised(this)) {
                npc("dog_no", "Grrr - you don't belong in here, human!")
                return@npcOperate
            }
            if (contains("skullball")) {
                playing()
            } else {
                begin()
            }
        }
    }

    private suspend fun Player.begin() {
        choice {
            option("I would like to do the skullball course.") {
                // TODO unsure how he turns away players without the level
                if (!has(Skill.Agility, 25, message = true)) {
                    return@option
                }
                player<Neutral>("I think I'll give the Skullball Course a go.")
                Skullball.start(this)
            }
            option("What are the instructions for the skullball course?") {
                instructions()
            }
        }
    }

    private suspend fun Player.playing() {
        choice {
            option("What are the instructions for using the skullball course?") {
                instructions()
            }
            option<Sad>("I seem to have lost my ball - can I have another one?") {
                npc("dog_normal", "No problem, here's another one. You'll have to start from the beginning again, but the timer will be restarted too.")
                Skullball.start(this)
            }
            option<Sad>("I give up, I can't do it - take my ball away.") {
                npc("dog_down", "Oh dear, such a defeatist.")
                Skullball.stop(this)
            }
        }
    }

    private suspend fun Player.instructions() {
        player<Quiz>("What are the instructions for using the skullball course?")
        npc("dog_normal", "The skullball comes out of one of these four spawnholes. Just kick the ball through the middle of each goal, through the skeleton's feet.")
        npc("dog_normal", "There are 10 goals, which you must complete in order, and one final goal.")
        npc("dog_normal", "An arrow will point to your ball, just in case lots of people are using the course at the same time as yourself.")
        npc("dog_normal", "The better your time, the more agility XP you will be awarded. The timer starts when you score your first goal.")
    }
}

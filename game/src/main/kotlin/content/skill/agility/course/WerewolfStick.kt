package content.skill.agility.course

import content.area.morytania.haunted_woods.WerewolfGuard
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * The stick thrown at the start of a lap, and the trainers who want it back.
 * https://runescape.wiki/w/Stick_(item)?oldid=4341360
 */
class WerewolfStick : Script {

    init {
        npcOperate("Talk-To", "agility_boss") {
            if (!WerewolfGuard.disguised(this)) {
                npc("dog_no", "Grrr - you don't belong in here, human!")
                return@npcOperate
            }
            player<Quiz>("How do I use the agility course?")
            npc("dog_normal", "I'll throw you a stick, which you need to fetch as quickly as possible, from the area beyond the pipes.")
            npc("dog_normal", "Be wary of the deathslide - you must hang by your teeth, and if your strength is not up to the job you will fall into a pit of spikes. Also, I would advise not carrying too much extra weight.")
            npc("dog_normal", "Bring the stick back to the werewolf waiting at the end of the death slide to get your agility bonus.")
            npc("dog_normal", "I will throw your stick as soon as you jump onto the first stone.")
        }

        npcOperate("Give-Stick", "agility_trainer_2") {
            giveStick()
        }

        takeable("stick") { item, _ ->
            if (inventory.contains("stick")) {
                message("This stick isn't yours!")
                return@takeable null
            }
            item.id
        }

        npcSpawn("agility_trainer_2") {
            softTimers.start("werewolf_trainer_reminder")
        }

        npcTimerStart("werewolf_trainer_reminder") { 12 }

        npcTimerTick("werewolf_trainer_reminder") {
            if (Players.any { it.tile.within(tile, 15) }) {
                say(reminders.random(random))
            }
            Timer.CONTINUE
        }

        exited("werewolf_agility_course") {
            if (inventory.remove("stick", inventory.count("stick"))) {
                message("The werewolf trainer removes your stick as you leave.")
            }
        }

        // Logging out loses the stick and ends the lap
        playerSpawn {
            if (tile in Areas["werewolf_agility_course"]) {
                inventory.remove("stick", inventory.count("stick"))
                tele(Tile(3549, 9865))
            }
        }
    }

    private suspend fun Player.giveStick() {
        if (!WerewolfGuard.disguised(this)) {
            npc("dog_no", "Grrr - you don't belong in here, human!")
            return
        }
        if (!inventory.remove("stick")) {
            npc("dog_quiz", "Have you brought the stick yet?")
            player<Quiz>("What stick?")
            npc("dog_no", "Come on, get round that course - I need something to chew!")
            return
        }
        message("You give the stick to the werewolf.", ChatType.Filter)
        exp(Skill.Agility, 190.0)
    }

    companion object {
        // https://oldschool.runescape.wiki/w/Transcript:Agility_Trainer
        private val reminders = listOf(
            "Remember - no stick, no agility bonus!",
            "Bring me the stick when you've finished the course!",
            "Don't forget to give me the stick when you're done!",
        )
    }
}

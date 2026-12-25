package content.area.morytania.haunted_woods

import content.entity.obj.door.Door.closed
import content.entity.obj.door.Door.opened
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import java.util.concurrent.TimeUnit

/**
 * The werewolf guarding the trapdoor to the Agility and Skullball courses.
 * https://runescape.wiki/w/Transcript:Werewolf_(Werewolf_Agility_Course)
 */
class WerewolfGuard : Script {

    init {
        npcOperate("Talk-To", "werewolf_haunted_woods") {
            player<Quiz>("What's beneath the trapdoor?")
            if (disguised(this)) {
                npc("wolf_happy", "It's an agility course designed for lycanthropes like ourselves, my friend.")
                player<Quiz>("Can I come in and use it?")
                npc("dog_normal", "Certainly. The cavern contains two courses - on the west side is a Level 60 Agility Course, and on the east side is a Level 25 Skullball Course.")
                return@npcOperate
            }
            npc("dog_no", "That's none of your business, human, and I'll never tell.")
            player<Neutral>("Oh, come on - I'm only curious.")
            npc("dog_normal", "If it wasn't my duty to stand here and guard our agility course from the likes of you, I would be relieving you of your life right now.")
            player<Quiz>("So it's an agility course, then?")
            npc("dog_down", "No ... yes ... oh blast - you didn't hear me say anything, right?")
            player<Quiz>("No problem. Can I come in?")
            npc("dog_no", "No, human - it's werewolves only.")
        }

        objectOperate("Open", "werewolf_course_trapdoor_closed") { (target) ->
            anim("open_chest")
            sound("trapdoor_open")
            message("The trapdoor opens...")
            target.replace(target.def.opened, ticks = TimeUnit.MINUTES.toTicks(3))
        }

        objectOperate("Close", "werewolf_course_trapdoor_opened") { (target) ->
            anim("close_chest")
            target.replace(target.def.closed)
        }

        objTeleportTakeOff("Climb-down", "werewolf_course_trapdoor_opened") { _, _ ->
            if (!disguised(this)) {
                npc("werewolf_haunted_woods", "dog_no", "You can't go down there, human. If it wasn't my duty to guard this trapdoor, I would be relieving you of the burden of your life right now.")
                return@objTeleportTakeOff Teleport.CANCEL
            }
            npc("werewolf_haunted_woods", "dog_normal", "Good luck down there, my friend. Remember, to the west is the main agility course, while to the east is a skullball course.")
            message("You climb down through the trapdoor...", ChatType.Filter)
            Teleport.CONTINUE
        }
    }

    companion object {
        /**
         * The werewolves take anyone wearing a ring of charos for one of their own
         */
        fun disguised(player: Player): Boolean = player.equipped(EquipSlot.Ring).id.startsWith("ring_of_charos")
    }
}

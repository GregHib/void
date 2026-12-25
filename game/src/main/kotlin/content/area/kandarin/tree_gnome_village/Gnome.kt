package content.area.kandarin.tree_gnome_village

import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.random

class Gnome : Script {

    init {
        npcOperate("Talk-to", "gnome,gnome_2,gnome_3") {
            player<Neutral>("Hello.")
            when (random.nextInt(5)) {
                0 -> enjoying()
                1 -> wife()
                2 -> busy()
                3 -> drunk()
                else -> life()
            }
        }
    }

    private suspend fun Player.enjoying() {
        npc<Happy>("Hello traveller. Are you enjoying your stay?")
        player<Happy>("It's a nice place.")
        npc<Happy>("Yes, we try to keep it that way.")
    }

    private suspend fun Player.wife() {
        npc<Sad>("I don't think I can take much more!")
        player<Quiz>("What's wrong?")
        npc<Sad>("It's just the wife, she won't stop moaning!")
        player<Neutral>("Maybe you should give her less to moan about.")
        npc<Sad>("She'll always find something.")
    }

    private suspend fun Player.busy() {
        npc<Neutral>("Can't stop sorry! Busy, busy, busy!")
        statement("The gnome is too busy to talk.")
    }

    private suspend fun Player.drunk() {
        npc<Confused>("... wha?")
        statement("The gnome seems a little drunk.")
        player<Quiz>("Are you OK?")
        npc<Confused>("Youssh go gesshh em.")
        player<Confused>("Pardon?")
        npc<Confused>("Gessh ush a cosshtail.")
        player<Confused>("A what?")
        npc<Confused>("Blurssh berry.")
        statement("Perhaps he's had enough!")
    }

    private suspend fun Player.life() {
        npc<Happy>("How's life treating you?")
        player<Happy>("Not bad, not bad at all.")
        npc<Happy>("It's good to see a human with a positive attitude.")
    }
}

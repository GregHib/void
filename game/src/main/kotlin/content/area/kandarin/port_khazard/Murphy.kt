package content.area.kandarin.port_khazard

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

class Murphy : Script {
    init {
        npcOperate("Talk-to", "murphy_port_khazard") {
            if (inventory.contains("sextant")) {
                player<Neutral>("Good day to you Sir.")
                npc<Happy>("Well hello my brave adventurer.")
                return@npcOperate
            }
            sextant()
        }
    }

    private suspend fun Player.sextant() {
        player<Happy>("Ahoy there!")
        npc<Happy>("Ahoy!")
        player<Neutral>("I'm trying to learn how to be a navigator.")
        npc<Happy>("Well, you've come to the right place, m'hearty! What do you need to know?")
        player<Quiz>("The professor said that I need to have a sextant. Do you know where I can get one?")
        npc<Neutral>("Hmm. I used to use a sextant when I was a young fella.")
        player<Quiz>("Do you still have it?")
        npc<Neutral>("Aye.")
        player<Quiz>("Could I have it?")
        npc<Neutral>("Aye.")
        if (!inventory.add("sextant")) {
            npc<Neutral>("You don't have enough space for the sextant. Come back to me when you do.")
            return
        }
        item("sextant", "Murphy has given you his old sextant.")
        player<Quiz>("Don't you still need it?")
        npc<Happy>("I can tell from the taste of the sea spray where I am, m'hearty!")
        player<Happy>("Wow!")
    }
}

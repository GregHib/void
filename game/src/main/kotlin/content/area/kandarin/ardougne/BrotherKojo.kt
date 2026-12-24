package content.area.kandarin.ardougne

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

class BrotherKojo : Script {
    init {
        npcOperate("Talk-to", "brother_kojo_monastery") {
            player<Neutral>("Hello.")
            npc<Happy>("Hello, traveller, how can I help?")
            if (inventory.contains("watch")) {
                player<Neutral>("I'm just passing through.") // TODO proper message
                return@npcOperate
            }
            player<Neutral>("I'm trying to learn how to be a navigator.")
            npc<Neutral>("I don't know if I can help you there.")
            player<Neutral>("The professor from the Observatory says that I need a watch.")
            npc<Happy>("Ah, that I can help you with. I've been tinkering with this new idea of a watch and made a few. The problem is the villagers don't see the point as they have the Clock Tower!")
            player<Quiz>("Can I have one?")
            npc<Happy>("You can have this one! It's the display model.")
            if (!inventory.add("watch")) {
                npc<Neutral>("You don't have enough space for the watch. Come back to me when you do.")
                return@npcOperate
            }
            item("watch", "Brother Kojo has given you a watch.")
        }
    }
}

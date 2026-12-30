package content.area.misthalin.wizards_tower

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPCs

class WizardsTowerRailing : Script {

    init {
        objectOperate("Taunt-through", "railing_wizards_tower") {
            val demon = NPCs.findOrNull(tile.regionLevel, "lesser_demon") ?: return@objectOperate
            face(demon)
            anim("emote_raspberry")
            message("You taunt the demon, making it growl.")
            demon.face(this)
            demon.say("Graaaagh!")
            set("come_in_here_and_say_that_task", true)
        }
    }
}

package content.skill.construction

import content.skill.construction.House.Companion.inOwnHouse
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType

/**
 * Bell-pulls in the dining room call the servant over from wherever they are in the house, [HouseServant] has them answer
 */
class HouseBellPull : Script {
    init {
        objectOperate("Ring", "rope_bell_pull,bell_pull,posh_bell_pull") {
            ring()
        }
    }

    private suspend fun Player.ring() {
        anim("ring_bell_pull")
        // https://youtu.be/7VRYU4UqbYo?t=60
        message("You ring the bell.", ChatType.Filter)
        if (!inOwnHouse()) {
            message("I'd better not do that.") // TODO proper message
            return
        }
        val servant: NPC? = get("house_servant_npc")
        if (servant == null) {
            message("The house has no servant.") // TODO proper message
            return
        }
        if (servant.hide) {
            // https://rsprox.net/download/2937
            message("The servant is not back yet.")
            return
        }
        message("The servant is on the way.", ChatType.Filter)
        delay(2)
        servant.tele(tile)
        set("house_servant_rang", true)
    }
}

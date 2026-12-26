package content.minigame.herblore_habitat

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.timer.Timer

/**
 * Poured on the vine flowers to attract rarer jadinkos for ten minutes, or until logging out
 * https://runescape.wiki/w/Juju_hunter_potion?oldid=3559594
 */
class JujuHunterPotion : Script {

    init {
        itemOnObjectOperate("juju_hunter_potion_#", "*_blossom_*") { (target, item, slot) ->
            val state = get(target.id, "")
            if (state.contains("diseased") || state.contains("dead")) {
                noInterest()
                return@itemOnObjectOperate
            }
            val dose = item.id.substringAfterLast("_").toInt()
            if (!inventory.replace(slot, item.id, if (dose == 1) "juju_vial" else "juju_hunter_potion_${dose - 1}")) {
                return@itemOnObjectOperate
            }
            anim("farming_plant_cure")
            sound("farming_plant_cure")
            // https://youtu.be/Irw3C73U6OQ?t=74
            message("You pour some of the juju hunter potion over the vine flower patch. Jadinkos are attracted to the scent.")
            set("juju_hunter", DURATION)
            timers.restart("juju_hunter")
        }

        timerStart("juju_hunter") { INTERVAL }

        timerTick("juju_hunter") {
            val remaining = dec("juju_hunter")
            if (remaining == 1) {
                // https://youtu.be/QYKl41457hU?t=320
                message("<orange>Your juju hunter potion is about to wear off.")
            }
            if (remaining <= 0) Timer.CANCEL else Timer.CONTINUE
        }

        timerStop("juju_hunter") { logout ->
            if (!logout) {
                message("<orange>Your juju hunter potion wears off.")
                clear("juju_hunter")
            }
        }
    }

    private companion object {
        private const val INTERVAL = 50
        private const val DURATION = 1000 / INTERVAL
    }
}

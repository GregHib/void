package content.skill.prayer

import content.entity.player.dialogue.type.statement
import content.minigame.barbarian_assault.penanceWave
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.queue.queue

fun Player.prayersBlocked(): Boolean = penanceWave != null || Areas.get(tile.zone).any { "no_prayer" in it.tags && tile in it.area }

fun Player.refusePrayer() {
    if (penanceWave == null) {
        message("Prayers don't seem to work here.")
        return
    }
    queue("barbarian_assault_prayer") {
        // https://youtu.be/63MEdRRLojE?t=969
        statement("The barbarians forbid the use of prayer in their arena as they don't value such methods!")
    }
}

class PrayerRestrictions : Script {
    init {
        entered("*") { area ->
            if ("no_prayer" in area.tags) {
                clear(PrayerConfigs.ACTIVE_PRAYERS)
                clear(PrayerConfigs.ACTIVE_CURSES)
                set(PrayerConfigs.USING_QUICK_PRAYERS, false)
            }
        }
    }
}

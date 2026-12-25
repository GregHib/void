package content.area.morytania.mort_ton

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.inv.item.addOrDrop
import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.random

/**
 * Curing Razmire and Ulsquire, serum 207 wears off but serum 208 lasts forever.
 * Each player only sees their own cures.
 */
class MortTonSerums : Script {

    init {
        itemOnNPCOperate("serum_207_*,serum_208_*", "razmire_keelgan*,ulsquire_shauncy*") {
            val name = it.target.id
            if (get("${name}_cured_permanently", false)) {
                talkWith(it.target)
                npc<Happy>("You've already used the permanent serum on me, you don't need to use that any more.")
                return@itemOnNPCOperate
            }
            if (!inventory.replace(it.slot, it.item.id, it.item.def["excess"])) {
                return@itemOnNPCOperate
            }
            set("${name}_cured", true)
            if (it.item.id.startsWith("serum_207")) {
                softTimers.clear("${name}_affliction")
                softTimers.start("${name}_affliction")
                return@itemOnNPCOperate
            }
            softTimers.stop("${name}_affliction")
            set("${name}_cured_permanently", true)
            talkWith(it.target)
            reward(name.substringBefore("_").toTitleCase())
        }

        playerSpawn {
            for (name in listOf("razmire_keelgan", "ulsquire_shauncy")) {
                if (get("${name}_cured_permanently", false)) {
                    set("${name}_cured", true)
                }
            }
        }

        for (name in listOf("razmire_keelgan", "ulsquire_shauncy")) {
            timerStart("${name}_affliction") { CURED_TICKS }

            timerTick("${name}_affliction") { Timer.CANCEL }

            timerStop("${name}_affliction") {
                if (!get("${name}_cured_permanently", false)) {
                    set("${name}_cured", false)
                }
            }
        }
    }

    // https://oldschool.runescape.wiki/w/Transcript:Razmire_Keelgan?oldid=15095243
    private suspend fun Player.reward(name: String) {
        addOrDrop("coins", random.nextInt(180, 221))
        npc<Happy>("Well done...I feel this serum is really working on me. I think you've cracked it my friend! I'd like to give you something for your trouble!")
        item("coins_8", "$name gives you some gold coins.")
    }

    companion object {
        // TODO how long serum 207 lasts is a guess
        private const val CURED_TICKS = 200
    }
}

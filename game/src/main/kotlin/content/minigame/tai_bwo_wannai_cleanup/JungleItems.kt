package content.minigame.tai_bwo_wannai_cleanup

import content.entity.player.effect.energy.MAX_RUN_ENERGY
import content.entity.player.effect.energy.runEnergy
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.type.random

class JungleItems : Script {

    init {
        // https://runescape.wiki/w/Gout_tuber?oldid=3684262
        consumed("gout_tuber") { _, _ ->
            runEnergy = MAX_RUN_ENERGY
        }

        // https://runescape.wiki/w/Skewer_stick?oldid=3574715
        itemOnItem("*machete", "thatch_spar_light,thatch_spar_medium,thatch_spar_dense") { machete, spar ->
            val carved = inventory.transaction {
                remove(spar.id)
                add("skewer_stick", random.nextInt(3, 7))
            }
            if (!carved) {
                return@itemOnItem
            }
            anim("${machete.id}_prepare_wood")
            sound("prepare_wood")
            message("You slice the ${spar.def.name.lowercase()} into skewer sticks.") // TODO proper message
        }
    }
}

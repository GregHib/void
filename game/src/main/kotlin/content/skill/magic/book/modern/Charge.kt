package content.skill.magic.book.modern

import content.skill.magic.spell.removeSpellItems
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.timer.TICKS
import world.gregs.voidps.engine.timer.epochSeconds

class Charge : Script {

    init {
        interfaceOption("Cast", "modern_spellbook:charge") {
            if (hasClock("charge_delay", epochSeconds())) {
                val remaining = remaining("charge_delay", epochSeconds())
                message("You must wait another $remaining ${"second".plural(remaining)} before casting this spell again.")
                return@interfaceOption
            }
            val spell = it.component
            if (!removeSpellItems(spell)) {
                return@interfaceOption
            }

            val row = Rows.get("spells.$spell")
            anim(spell)
            sound(spell)
            exp(Skill.Magic, row.int("xp") / 10.0)
            start("charge", TICKS.toSeconds(row.int("effect_ticks")).toInt(), epochSeconds())
            start("charge_delay", TICKS.toSeconds(row.int("delay_ticks")).toInt(), epochSeconds())
        }
    }
}

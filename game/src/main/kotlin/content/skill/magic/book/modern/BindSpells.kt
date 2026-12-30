package content.skill.magic.book.modern

import content.entity.effect.freeze
import content.minigame.fist_of_guthix.fogMatch
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player

class BindSpells : Script {

    init {
        combatAttack("magic", handler = ::attack)
    }

    fun attack(source: Character, attack: world.gregs.voidps.engine.entity.character.mode.combat.CombatAttack) {
        val (target, damage, _, _, spell) = attack
        if ((damage < 0 && (target !is NPC || !target.id.endsWith("_impling"))) || (spell != "bind" && spell != "snare" && spell != "entangle")) {
            return
        }
        val ticks = Tables.int("spells.$spell.freeze_ticks")
        // The guide only says binding spells last much less time: https://www.2011.rs/kb/fist_of_guthix
        source.freeze(target, if ((source as? Player)?.fogMatch != null) ticks / 2 else ticks)
    }
}

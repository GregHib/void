package content.skill.magic.book.lunar

import content.entity.effect.toxin.curePoison
import content.entity.effect.toxin.poisoned
import content.skill.magic.spell.removeSpellItems
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.chat.noAid
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.sound

class CureOther : Script {

    init {
        onPlayerApproach("lunar_spellbook:cure_other,dungeoneering_spellbook:cure_other") { (target) ->
            approachRange(2)
            if (!target.poisoned) {
                message("This player is not poisoned.")
                return@onPlayerApproach
            }
            if (!target["accept_aid", true]) {
                noAid()
                return@onPlayerApproach
            }
            if (!removeSpellItems("cure_other")) {
                return@onPlayerApproach
            }
            start("movement_delay", 2)
            anim("lunar_cast")
            target.gfx("cure_other")
            sound("cure_other")
            exp(Skill.Magic, Tables.int("spells.cure_other.xp") / 10.0)
            target.curePoison()
            target.sound("cure_other_impact")
            target.message("You have been cured by $name.")
        }
    }
}

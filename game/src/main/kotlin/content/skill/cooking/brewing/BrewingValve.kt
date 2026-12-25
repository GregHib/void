package content.skill.cooking.brewing

import content.entity.player.dialogue.type.choice
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.sound

class BrewingValve : Script {

    init {
        objectOperate("Turn", "brewing_valve_#") { (target) ->
            val vat = target.id.replace("valve", "vat")
            val barrel = target.id.replace("valve", "barrel")
            val contents = get(vat, "empty")
            if (contents == "empty") {
                message("The vat is empty.") // TODO proper message
                return@objectOperate
            }
            if (get(barrel, "empty") != "empty") {
                message("The barrel needs to be empty first.") // TODO proper message
                return@objectOperate
            }
            if (finished(contents)) {
                drain(vat, barrel)
                return@objectOperate
            }
            // https://runescape.wiki/w/Brewing?oldid=3843317
            choice("Are you sure you want to drain the vat?") {
                option("Yes.") {
                    drain(vat, barrel)
                }
                option("No.")
            }
        }
    }

    private fun finished(contents: String) = contents.startsWith("bad_") || contents.endsWith("_normal") || contents.endsWith("_mature")

    private fun Player.drain(vat: String, barrel: String) {
        val contents = get(vat, "empty")
        val brew = Rows.getOrNull("brewing.${contents.removeSuffix("_normal").removeSuffix("_mature")}")
        set(
            barrel,
            when {
                brew != null -> "${contents.removeSuffix("_normal")}_8"
                finished(contents) -> contents
                else -> "unfinished_ale"
            },
        )
        clear(vat)
        clear("${vat}_stuff")
        clear("${vat}_turn")
        anim("farming_turn_valve")
        sound("farming_valve")
        message("You turn the valve and the vat drains into the barrel.") // TODO proper message
        if (brew != null) {
            exp(Skill.Cooking, brew.int("xp") / 10.0)
        }
    }
}

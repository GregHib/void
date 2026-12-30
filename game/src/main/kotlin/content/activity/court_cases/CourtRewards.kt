package content.activity.court_cases

import content.entity.player.dialogue.type.skillLamp
import content.entity.player.inv.item.addOrDrop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.type.random

/**
 * The mystery box and humble pie given for some second batch cases.
 */
class CourtRewards : Script {

    init {
        itemOption("Open", "mystery_box_court_cases") { (item, slot) ->
            if (!inventory.remove(slot, item.id)) {
                return@itemOption
            }
            val rows = Tables.get("court_mystery_box").rows()
            val roll = random.nextInt(rows.size + 1)
            if (roll == rows.size) {
                val coins = random.nextInt(1, MAX_COINS + 1)
                addOrDrop("coins", coins)
                message("Inside the box you find $coins ${if (coins == 1) "coin" else "coins"}! Awesome!")
                return@itemOption
            }
            val row = rows[roll]
            addOrDrop(row.item("item"), row.int("amount"))
            message("Inside the box you find ${row.string("message")}")
        }

        // https://runescape.wiki/w/Gavel?oldid=3857578 "The gavel will also give you an 'Order!' emote."
        itemOption("Emote-Order!", "gavel", "worn_equipment") {
            if (delayed) {
                message("Please wait till you've finished performing your current emote.")
                return@itemOption
            }
            animDelay("emote_order")
        }

        // https://runescape.wiki/w/Humble_pie?oldid=3855538
        itemOption("Eat", "humble_pie") { (item, slot) ->
            val skill = skillLamp()
            if (!inventory.replace(slot, item.id, "pie_dish")) {
                return@itemOption
            }
            // Constitution is measured in tenths internally (level 10 = 100)
            val level = if (skill == Skill.Constitution) levels.getMax(skill) / 10 else levels.getMax(skill)
            exp(skill, level * 10.0)
            message("The pie tastes terrible, but you learn an important lesson from it.")
        }
    }

    companion object {
        private const val MAX_COINS = 5000
    }
}

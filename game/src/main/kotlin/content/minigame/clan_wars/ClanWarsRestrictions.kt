package content.minigame.clan_wars

import content.skill.magic.spell.spell
import content.skill.magic.spell.spellBook
import content.skill.prayer.PrayerConfigs
import content.skill.prayer.getActivePrayerVarKey
import content.skill.summoning.dismissFamiliar
import content.skill.summoning.follower
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill

/**
 * Combat rules picked when setting up a war.
 */
class ClanWarsRestrictions : Script {

    init {
        combatPrepare("melee") { _ ->
            allowed("no_melee", "melee")
        }

        combatPrepare("range") { _ ->
            allowed("no_ranged", "ranged")
        }

        combatPrepare("magic") { _ ->
            if (allowedSpell(this, spell)) {
                return@combatPrepare true
            }
            message("You're not permitted to use that spell in this war.") // TODO proper message
            clear("spell")
            false
        }

        teleportTakeOff("*") {
            // "Players may not teleport." cs2 1784, only shown for wars where items are lost
            if (!losesItemsInWar) {
                return@teleportTakeOff true
            }
            message("You can't teleport away from a war.") // TODO proper message
            false
        }
    }

    private fun Player.allowed(rule: String, style: String): Boolean {
        if (clanWar?.rule(rule) != 1) {
            return true
        }
        message("You're not permitted to use $style in this war.") // TODO proper message
        return false
    }

    companion object {
        /**
         * Whether the rules of the war [player] is fighting in let them cast [spell]
         */
        fun allowedSpell(player: Player, spell: String): Boolean {
            val war = player.clanWar ?: return true
            if (war.fighting(player) == null) {
                return true
            }
            return when (war.rule("magic")) {
                0 -> true
                1 -> player.spellBook == "modern_spellbook"
                2 -> spell == "bind" || spell == "snare" || spell == "entangle"
                else -> false
            }
        }

        // Potions message is from https://youtu.be/MwKsRbjySs4?t=85
        // TODO proper messages, the others are worded to match
        fun apply(player: Player, war: ClanWar) {
            if (war.rule("no_food") == 1) {
                player["no_food_message"] = "You're not permitted to eat food in this war."
            }
            if (war.rule("no_potions") == 1) {
                player["no_drinks_message"] = "You're not permitted to drink potions in this war."
                // Would boost levels again every 15 seconds
                player.timers.stop("overload")
                player.softTimers.stop("overload_hits")
                // "Boosted stats will be reset (excluding Prayer boosts)." cs2 1784
                for (skill in Skill.all) {
                    if (skill != Skill.Prayer && player.levels.getOffset(skill) > 0) {
                        player.levels.clear(skill)
                    }
                }
            }
            if (war.rule("no_prayer") == 1) {
                player["no_prayer_message"] = "You're not permitted to use prayers in this war."
                player.clear(player.getActivePrayerVarKey())
                player[PrayerConfigs.USING_QUICK_PRAYERS] = false
            }
            if (war.rule("no_summoning") == 1) {
                player["no_summoning_message"] = "You're not permitted to summon familiars in this war."
                // Drops what it's carrying where it's standing, which is still the hall
                player.follower?.tele(player.tile)
                player.dismissFamiliar()
            }
        }

        fun clear(player: Player) {
            player.clear("no_food_message")
            player.clear("no_drinks_message")
            player.clear("no_prayer_message")
            player.clear("no_summoning_message")
        }
    }
}

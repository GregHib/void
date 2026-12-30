package content.minigame.champions_challenge

import content.entity.player.combat.special.specialAttack
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.skill.melee.weapon.weapon
import content.skill.prayer.PrayerConfigs
import content.skill.prayer.getActivePrayerVarKey
import content.skill.prayer.isCurses
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.EquipType
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.item.slot
import world.gregs.voidps.engine.entity.item.type
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * The special rules each champion sets for their duel
 * https://runescape.wiki/w/Transcript:Larxus
 */
class ChampionRules : Script {

    init {
        combatPrepare("melee") { _ -> canUse("melee") }

        combatPrepare("range") { _ -> canUse("range") }

        combatPrepare("magic") { _ -> canUse("magic") }

        combatPrepare { _ ->
            if (duelRules?.string("items") == "two_handed" && weapon.type != EquipType.TwoHanded) {
                message("You can only use a 2-handed weapon.")
                return@combatPrepare false
            }
            true
        }

        variableSet("special_attack") { _, _, to ->
            if (to == true && duelRules?.bool("special") == false) {
                interrupt("you're not allowed to use special attacks in this duel.")
            }
        }

        teleportTakeOff("*") {
            if (!contains("champions_arena")) {
                return@teleportTakeOff true
            }
            queue("larxus_teleport") {
                npc<Neutral>("larxus_champions_challenge", "There's a ladder for a reason.")
            }
            false
        }
    }

    private val Player.duelRules: RowDefinition?
        get() = if (contains("champions_arena")) Rows.getOrNull("champions.${get("champion_challenge", "")}") else null

    private fun Player.canUse(style: String): Boolean {
        val rules = duelRules ?: return true
        val styles = rules.stringList("styles")
        if (styles.isEmpty() || styles.contains(style)) {
            return true
        }
        if (style == "magic") {
            clear("spell")
        }
        refuse(rules.string("style_message"))
        return false
    }

    /**
     * Larxus butts in to stop the player, once at a time as attacking is retried whenever the champion lands a hit
     */
    private fun Player.refuse(reason: String) {
        if (interrupt(reason)) {
            message("<red>${reason.replaceFirstChar { it.uppercase() }}")
        }
    }

    private fun Player.interrupt(reason: String): Boolean {
        if (dialogue != null || queue.contains("larxus_rule")) {
            return false
        }
        queue("larxus_rule") {
            npc<Neutral>("larxus_champions_challenge", "I believe I mentioned that $reason")
        }
        return true
    }

    companion object {

        /**
         * Whether everything the player is carrying is allowed in a duel with [champion]
         */
        fun allowsItems(player: Player, champion: RowDefinition): Boolean {
            val carried = player.inventory.items.filter { it.isNotEmpty() && it.id != champion.item("scroll") }
            val worn = player.equipment.items.filter { it.isNotEmpty() }
            return when (champion.string("items")) {
                "none" -> carried.isEmpty() && worn.isEmpty()
                "worn" -> carried.isEmpty()
                "weapons" -> (carried + worn).all { it.slot == EquipSlot.Weapon }
                "no_equipment" -> (carried + worn).all { it.slot == EquipSlot.None }
                "two_handed" -> player.equipped(EquipSlot.Weapon).type == EquipType.TwoHanded
                "no_off_hand" -> (carried + worn).none { it.slot == EquipSlot.Shield } && player.equipped(EquipSlot.Weapon).type != EquipType.TwoHanded
                "no_shield" -> (carried + worn).none { it.slot == EquipSlot.Shield }
                else -> true
            }
        }

        /**
         * Rules which are enforced outside of combat
         */
        fun start(player: Player, champion: RowDefinition) {
            player["no_summoning_message"] = "This is a challenge between you and the champion, not some multi-way brawl with everyone allowed!"
            if (champion.string("items") == "no_off_hand") {
                player["blocked_equip_slots"] = setOf(EquipSlot.Shield)
                player["blocked_equip_message"] = "You're not supposed to have anything that can be worn in your shield slot."
            }
            if (!champion.bool("special")) {
                player.specialAttack = false
                player["no_special_message"] = "<red>You're not allowed to use special attacks in this duel."
            }
            val styles = champion.stringList("styles")
            if (styles.isNotEmpty() && !styles.contains("magic")) {
                player["no_magic_message"] = "<red>${champion.string("style_message").replaceFirstChar { it.uppercase() }}"
            }
            if (!champion.bool("prayer")) {
                player.clear(player.getActivePrayerVarKey())
                player[PrayerConfigs.USING_QUICK_PRAYERS] = false
                player["no_prayer_message"] = "You're not allowed to use ${if (player.isCurses()) "curses" else "prayers"} in this duel!"
            }
        }

        fun stop(player: Player) {
            player.clear("no_summoning_message")
            player.clear("blocked_equip_slots")
            player.clear("blocked_equip_message")
            player.clear("no_prayer_message")
            player.clear("no_special_message")
            player.clear("no_magic_message")
        }
    }
}

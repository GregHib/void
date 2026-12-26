package content.minigame.barbarian_assault

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.Colours
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.type.random

/**
 * What the Penance are weak to, which only the partner of the role who needs to know is shown
 * https://runescape.wiki/w/Barbarian_Assault/Gameplay?oldid=5062610#Horn
 */
class PenanceCalls : Script {
    init {
        interfaceOption("Close", "horn_of_glory:close") {
            close("horn_of_glory")
        }

        for (option in listOf("style1", "style2", "style3", "style4", "red", "green", "blue", "tofu", "crackers", "worms", "meat")) {
            itemOption("Tell-$option", "attacker_horn*,defender_horn,collector_horn,healer_horn*") {
                tell(this, it.option, it.item.id)
            }
        }

        itemOption("Medic", "attacker_horn*,defender_horn,collector_horn,healer_horn*") {
            medic(this)
        }

        objectOperate("Call", "horn_of_glory") {
            val wave = penanceWave ?: return@objectOperate
            // "It will be unusable when the Penance Queen appears in the 10th wave"
            if (wave.queen != null) {
                message("The Queen has arrived and you can no longer use the horn of glory!")
                return@objectOperate
            }
            open("horn_of_glory")
        }

        interfaceOpened("horn_of_glory") {
            val wave = penanceWave ?: return@interfaceOpened
            refreshGlory(this, wave)
        }

        interfaceOption("Call", "horn_of_glory:*") {
            val wave = penanceWave ?: return@interfaceOption
            if (Rows.getOrNull("barbarian_assault_calls.${it.component}") == null || wave.queen != null) {
                return@interfaceOption
            }
            announce(this, wave, it.component)
        }
    }

    private fun tell(player: Player, option: String, item: String) {
        val wave = player.penanceWave ?: return
        val role = wave.role(player) ?: return
        if (!item.startsWith("${role}_horn")) {
            return
        }
        val partner = Tables.string("barbarian_assault_roles.$role.partner")
        val call = calls(partner).firstOrNull { it.string("option") == option } ?: return
        announce(player, wave, call.rowId)
    }

    private fun announce(player: Player, wave: PenanceWave, call: String) {
        val row = Rows.get("barbarian_assault_calls.$call")
        val role = row.string("role")
        wave.heard[role] = call
        player.anim("penance_call_horn")
        player.sound("penance_call_horn")
        // Called out over the player's head: https://youtu.be/EgpCfOAtDVY?t=327
        player.say("${role.replaceFirstChar { it.uppercase() }}: ${if (role == "defender") "Drop " else ""}${row.string("glory")}!")
        refresh(wave)
    }

    /**
     * "Do NOT manually type out Medic!, as the healers WILL NOT be notified on their interface"
     */
    private fun medic(player: Player) {
        val wave = player.penanceWave ?: return
        wave.medics.add(player)
        player.anim("penance_call_horn")
        player.sound("penance_call_horn")
        player.say("Medic!") // https://youtu.be/eI22SW7pKlM?t=1776
        refreshLifePoints(wave)
    }

    companion object {
        private const val NOTHING_HEARD = "---"

        private fun calls(role: String) = Tables.get("barbarian_assault_calls").rows().filter { it.string("role") == role }

        fun random(role: String, except: String? = null): String = calls(role).map { it.rowId }.filter { it != except }.random(random)

        /**
         * "The actions change for all players simultaneously", and never to what they already were
         */
        fun change(wave: PenanceWave) {
            for (role in AssaultTeam.ROLES) {
                wave.calls[role] = random(role, wave.calls[role])
            }
            wave.heard.clear()
            refresh(wave)
        }

        fun open(player: Player, wave: PenanceWave) {
            val role = wave.role(player) ?: return
            val overlay = "barbarian_assault_$role"
            player.open(overlay)
            player.interfaces.sendText(overlay, "wave", "Wave ${wave.number}")
            player.interfaces.sendText(overlay, "partner", Tables.string("barbarian_assault_roles.$role.partner").replaceFirstChar { it.uppercase() })
            if (role == "healer") {
                for (index in 0 until 4) {
                    player.clear("healer_overlay_$index")
                }
                for ((index, member) in wave.players.filter { it != player }.withIndex()) {
                    player["barbarian_assault_member_${index + 1}"] = member.name
                }
            }
            refresh(player, wave)
            refreshLifePoints(player, wave)
        }

        private fun refresh(wave: PenanceWave) {
            for (player in wave.players) {
                refresh(player, wave)
                if (player.interfaces.contains("horn_of_glory")) {
                    refreshGlory(player, wave)
                }
            }
        }

        private fun refresh(player: Player, wave: PenanceWave) {
            val role = wave.role(player) ?: return
            val overlay = "barbarian_assault_$role"
            val heard = Rows.getOrNull("barbarian_assault_calls.${wave.heard[role]}")?.stringList("heard") ?: listOf(NOTHING_HEARD)
            player.interfaces.sendText(overlay, "heard", heard.first())
            if (role == "attacker") {
                player.interfaces.sendText(overlay, "heard_2", heard.getOrElse(1) { "" })
            }
            val partner = Tables.string("barbarian_assault_roles.$role.partner")
            val call = wave.calls.getValue(partner)
            player.interfaces.sendText(overlay, "call", Tables.string("barbarian_assault_calls.$call.call"))
            // White until anything is called out, even if it's wrong: https://youtu.be/Jlddn5uKLdM?t=45
            player.interfaces.sendColour(overlay, "call", if (wave.heard.containsKey(partner)) Colours.ORANGE else Colours.WHITE)
        }

        /**
         * "On the left side of this interface you will see a list of what everyone should be doing"
         * https://web.archive.org/web/20111005162246/http://www.runescape.com/kbase/guid/manual/barbarian_assault
         */
        private fun refreshGlory(player: Player, wave: PenanceWave) {
            for (role in AssaultTeam.ROLES) {
                player.interfaces.sendText("horn_of_glory", "${role}_call", Tables.string("barbarian_assault_calls.${wave.calls[role]}.glory"))
            }
        }

        fun refreshLifePoints(wave: PenanceWave) {
            for (player in wave.players("healer")) {
                refreshLifePoints(player, wave)
            }
        }

        private fun refreshLifePoints(player: Player, wave: PenanceWave) {
            if (wave.role(player) != "healer") {
                return
            }
            val others = wave.players.filter { it != player }
            for (index in 0 until 4) {
                val member = others.getOrNull(index)
                val text = if (member == null) "" else "HP ${member.levels.get(Skill.Constitution)}/${member.levels.getMax(Skill.Constitution)}"
                val medic = member in wave.medics
                // Checked every tick, but only sent when something is different
                val shown = "$text $medic"
                if (player["healer_overlay_$index", ""] == shown) {
                    continue
                }
                player["healer_overlay_$index"] = shown
                player.interfaces.sendText("barbarian_assault_healer", "life_points_${index + 1}", text)
                player.interfaces.sendVisibility("barbarian_assault_healer", "medic_${index + 1}", medic)
            }
        }
    }
}

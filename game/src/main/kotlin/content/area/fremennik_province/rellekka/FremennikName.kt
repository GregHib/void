package content.area.fremennik_province.rellekka

import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random

/**
 * Name the Fremennik know a player by
 * Source: "Fremennik name" page of the RuneScape Wiki, January 2011
 */
object FremennikName {
    private val prefixes = listOf("Bal", "Bar", "Dal", "Dar", "Den", "Dok", "Jar", "Jik", "Lar", "Rak", "Ral", "Ril", "Sig", "Tal", "Thor", "Ton")
    private val suffixes = listOf("dar", "dor", "dur", "kal", "kar", "kir", "kur", "lah", "lak", "lim", "lor", "rak", "rar", "tin", "ton", "tor", "vald")

    fun of(player: Player): String {
        if (!player.contains("fremennik_name")) {
            rename(player)
        }
        val name = player["fremennik_name", ""]
        return "$name ${honorific(player) ?: return name}"
    }

    fun rename(player: Player) {
        player["fremennik_name"] = prefixes.random(random) + suffixes.random(random)
    }

    fun honorific(player: Player): String? {
        val hat = player.equipped(EquipSlot.Hat).id
        val chest = player.equipped(EquipSlot.Chest).id
        val legs = player.equipped(EquipSlot.Legs).id
        return when {
            hat == "rock_shell_helm" && chest == "rock_shell_plate" && legs == "rock_shell_legs" -> "Rockcrusher"
            hat == "spined_helm" && chest == "spined_body" && legs == "spined_chaps" -> "Spinewielder"
            hat == "skeletal_helm" && chest == "skeletal_top" && legs == "skeletal_bottoms" -> "Skullbearer"
            player.equipped(EquipSlot.Feet).id.let { it == "fremennik_sea_boots_3" || it == "fremennik_sea_boots_4" } -> "Far-strider"
            else -> null
        }
    }
}

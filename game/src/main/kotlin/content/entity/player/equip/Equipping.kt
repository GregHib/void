package content.entity.player.equip

import com.github.michaelbull.logging.InlineLogger
import content.minigame.castle_wars.CastleWars
import content.minigame.castle_wars.CastleWarsFlag
import content.quest.miniquest.barbarian_training.BarbarianTraining
import content.quest.miniquest.barbarian_training.barbarianTraining
import world.gregs.voidps.cache.definition.data.ItemDefinition
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.ItemOption
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.equip.EquipType
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.equip.has
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasRequirements
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.slot
import world.gregs.voidps.engine.entity.item.type
import world.gregs.voidps.engine.inv.*
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

class Equipping : Script {

    init {
        playerSpawn(::updateWeaponEmote)

        itemOption("Wield", handler = ::equip)
        itemOption("Wear", handler = ::equip)
        itemOption("Hold", handler = ::equip)
        itemOption("Equip", handler = ::equip)

        itemOption("Remove", inventory = "worn_equipment") { (item, slot) ->
            if (item.id == "gas_mask" && tile in Areas["west_ardougne"]) {
                message("You should leave your gas mask on while you're in West Ardougne.")
                return@itemOption
            }
            if (item.id.startsWith("falconers_glove")) {
                message("You should return the falcon to Matthias instead of just dropping it.")
                return@itemOption
            }
            val cloak = item.id.endsWith("_cloak_castle_wars")
            if ((cloak || item.id.startsWith("saradomin_team") || item.id.startsWith("zamorak_team")) && (tile in Areas["castle_wars"] || tile in Areas["castle_wars_basement"])) {
                message("You can't remove your team's colours.")
                return@itemOption
            }
            if (cloak) {
                equipment.clear(slot)
                return@itemOption
            }
            if (item.id.startsWith("runecrafter_hat_the_great_orb_project_")) {
                message("<red>You can't remove that hat during the game.")
                return@itemOption
            }
            if (slot == EquipSlot.Weapon.index && item.id.endsWith("_repeller")) {
                message("<red>You cannot remove the repeller wand, except by replacing it with the attractor wand.")
                return@itemOption
            }
            if (slot == EquipSlot.Weapon.index && item.id.endsWith("_attractor")) {
                message("<red>You cannot remove the attractor wand, except by replacing it with the repeller wand.")
                return@itemOption
            }
            if (item.id == "rubber_chicken" || item.id == "easter_carrot") {
                options.remove("Whack")
            }
            equipment.move(slot, inventory)
            when (equipment.transaction.error) {
                TransactionError.None -> playEquipSound(this, item.def)
                is TransactionError.Full -> inventoryFull()
                else -> {}
            }
        }

        slotChanged("worn_equipment", EquipSlot.Weapon) {
            updateWeaponEmote(this)
        }
    }

    fun equip(player: Player, it: ItemOption) {
        val (item, slot) = it
        if (!player.hasRequirements(item, true)) {
            return
        }
        // The client lists "Barbarian spearmaking" as a requirement for every hasta
        if (item.id.contains("_hasta") && player.barbarianTraining("hasta") < BarbarianTraining.DONE) {
            // TODO proper message
            player.message("You need to have learned Barbarian spearmaking to wield this.")
            return
        }
        val blocked: Set<EquipSlot>? = player["blocked_equip_slots"]
        if (blocked != null && (blocked.contains(item.slot) || (blocked.contains(EquipSlot.Shield) && item.type == EquipType.TwoHanded))) {
            player.message(player["blocked_equip_message", "You can't equip that here."])
            return
        }
        if ((item.slot == EquipSlot.Cape || (item.slot == EquipSlot.Hat && !CastleWars.allowHelmets)) && (player.tile in Areas["castle_wars"] || player.tile in Areas["castle_wars_basement"])) {
            player.message("You can't remove your team's colours.")
            return
        }
        if (item.id.contains("greegree") && player.tile !in Areas["ape_atoll"] && player.tile !in Areas["ape_atoll_agility_dungeon"]) {
            player.message("You attempt to use the Monkey Greegree but nothing happens.")
            return
        }
        if (item.slot == EquipSlot.Hat && player.tile in Areas["west_ardougne"]) {
            player.message("You should leave your gas mask on while you're in West Ardougne.")
            return
        }
        if (player["house_ring", ""] == "boxing" && !item.id.startsWith("boxing_gloves")) {
            player.message("You can't wear weapons or armour in the boxing ring (except boxing gloves).")
            return
        }
        if (player["house_ring", ""] == "fencing" && item.slot != EquipSlot.Weapon) {
            player.message("You can't wear any armour in the fencing ring.")
            return
        }
        if (item.slot == EquipSlot.Hat && player.equipped(EquipSlot.Hat).id.startsWith("runecrafter_hat_the_great_orb_project_")) {
            player.message("<red>You can't remove that hat during the game.")
            return
        }
        if (item.id.endsWith("goblin_mail")) {
            player.message("That armour is too small for a human.")
            return
        }
        if (item.id.startsWith("falconers_glove")) {
            player.message("You need Matthias to provide you with a bird before you can wear that.")
            return
        }
        if (item.slot == EquipSlot.Weapon && player.equipped(EquipSlot.Weapon).id.endsWith("_repeller") && !item.id.endsWith("_attractor")) {
            player.message("<red>You cannot remove the repeller wand, except by replacing it with the attractor wand.")
            return
        }
        if (item.slot == EquipSlot.Weapon && player.equipped(EquipSlot.Weapon).id.endsWith("_attractor") && !item.id.endsWith("_repeller")) {
            player.message("<red>You cannot remove the attractor wand, except by replacing it with the repeller wand.")
            return
        }
        if ((item.slot == EquipSlot.Weapon || item.slot == EquipSlot.Shield) && player.equipped(EquipSlot.Weapon).id.startsWith("falconers_glove")) {
            player.message("You can't wield anything while you have a falcon on your arm.")
            return
        }
        if (item.id.startsWith("bedsheet") && player.tile !in Areas["port_phasmatys"]) {
            player.message("I'll only wear the bedsheet inside Port Phasmatys!")
            return
        }
        if (!equip(player, item, slot)) {
            player.inventoryFull()
        }
    }

    companion object {

        private val logger = InlineLogger()

        private fun replaceWeaponShieldWith2h(player: Player, item: ItemDefinition) = player.has(EquipSlot.Shield) && player.has(EquipSlot.Weapon) && item.type == EquipType.TwoHanded

        private fun replaceShieldWith2h(player: Player, item: ItemDefinition) = player.has(EquipSlot.Shield) && !player.has(EquipSlot.Weapon) && item.type == EquipType.TwoHanded

        private fun replace2hWithShield(player: Player, item: ItemDefinition) = player.equipped(EquipSlot.Weapon).type == EquipType.TwoHanded && item.slot == EquipSlot.Shield

        private fun getOtherHandSlot(slot: EquipSlot) = if (slot == EquipSlot.Shield) EquipSlot.Weapon else EquipSlot.Shield

        private fun updateWeaponEmote(player: Player) {
            val weapon = player.equipped(EquipSlot.Weapon)
            val emote = weapon.def["render_emote", 1426]
            player.appearance.emote = emote
            player.flagAppearance()
        }

        private fun playEquipSound(player: Player, item: ItemDefinition) {
            val name = item.name.lowercase()
            val material = item["material", "cloth"]
            var sound = when (item.slot) {
                EquipSlot.Weapon -> when {
                    // Might be able to improve using attack strategies
                    name.contains("mystic") && name.contains("staff") -> "equip_elemental_staff"
                    name.contains("spear") || name.contains("staff") || name.contains("javelin") || name.contains("hasta") || name.contains("halberd") -> "equip_spear"
                    name.contains("hammer") || name.contains("maul") -> "equip_hammer"
                    name.contains("mace") || name.contains("flail") -> "equip_mace"
                    name.contains("bow") || name.contains("knife") || name.contains("dart") || name.contains("thrownaxe") -> "equip_range"
                    name.contains("whip") -> "equip_whip"
                    name.contains("hatchet") -> "equip_hatchet"
                    name.contains("axe") -> "equip_axe"
                    name.contains("salamander") -> "equip_salamander"
                    name.contains("banner") -> "equip_banner"
                    name.contains("blunt") -> "equip_blunt"
                    name.contains("ghost buster 500") -> "equip_halloween_spray"
                    name == "sled" -> "equip_sled"
                    name == "dark bow" -> "equip_darkbow"
                    name == "silverlight" -> "equip_silverlight"
                    else -> if (material == "metal") "equip_sword" else "equip_clothes"
                }
                EquipSlot.Hat -> when {
                    name == "jack lantern mask" -> "equip_halloween_pumpkin"
                    else -> if (material == "metal") "equip_helm" else "equip_clothes"
                }
                EquipSlot.Chest -> if (material == "metal") "equip_body" else "equip_clothes"
                EquipSlot.Shield -> if (material == "metal") "equip_shield" else "equip_clothes"
                EquipSlot.Legs -> if (material == "metal") "equip_legs" else "equip_clothes"
                EquipSlot.Feet -> if (material == "metal") "equip_feet" else "equip_clothes"
                EquipSlot.Hands -> if (material == "metal") "equip_hands" else "equip_clothes"
                EquipSlot.Ammo -> if (material == "metal") "equip_bolts" else "equip_range"
                EquipSlot.Ring -> if (name == "beacon ring") "equip_surok_ring" else "equip_clothes"
                else -> "equip_clothes"
            }
            if (name.contains("jester")) {
                sound = "equip_jester"
            }
            if (material == "leather") {
                sound = "equip_leather"
            }
            if (material == "wood") {
                sound = "equip_wood"
            }
            player.sound(sound)
            player.queue.clearWeak()
        }

        fun equip(player: Player, item: Item, slot: Int): Boolean {
            val def = item.def
            if (item.slot == EquipSlot.Weapon || item.slot == EquipSlot.Shield) {
                CastleWarsFlag.dropFlag(player)
            }
            if (replaceWeaponShieldWith2h(player, def) && !player.equipment.move(EquipSlot.Shield.index, player.inventory)) {
                return false
            }
            if (replace2hWithShield(player, def) || replaceShieldWith2h(player, def)) {
                player.inventory.move(slot, player.equipment, item.slot.index)
                player.equipment.move(getOtherHandSlot(item.slot).index, player.inventory)
            } else {
                val target = player.equipment[item.slot.index]
                if (item.id == target.id && player.equipment.stackable(target.id)) {
                    player.inventory.move(slot, player.equipment, item.slot.index)
                } else {
                    player.inventory.swap(slot, player.equipment, item.slot.index)
                }
            }
            when (player.inventory.transaction.error) {
                TransactionError.None -> {
                    player.flagAppearance()
                    playEquipSound(player, def)
                    return true
                }
                else -> {
                    logger.warn { "Failed to equip item $player $item ${item.slot.index}" }
                    return false
                }
            }
        }
    }
}

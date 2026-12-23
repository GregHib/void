package content.skill.construction

import content.area.asgarnia.falador.openDressingRoom
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * Better furniture offers more styles than lower tiers.
 * Bedroom furniture: shoe boxes to change shoes, drawers and wardrobes to change clothes or shoes and shaving stands and dressers to change hairstyles
 * https://oldschool.runescape.wiki/w/Bedroom
 */
class HouseBedroom : Script {
    init {
        objectOperate("Change-clothes", "shoe_box") { (target) ->
            set("house_dresser", target.id)
            changeShoes()
        }

        objectOperate("Change-clothes", "oak_drawers,oak_wardrobe,teak_drawers,teak_wardrobe,mahogany_wardrobe,gilded_wardrobe") { (target) ->
            set("house_dresser", target.id)
            choice("What would you like to change?") {
                // TODO proper message
                option("Clothes") {
                    changeClothes()
                }
                option("Shoes") {
                    changeShoes()
                }
            }
        }

        objectOperate("Preen", "shaving_stand,oak_shaving_stand,oak_dresser,teak_dresser,fancy_teak_dresser,mahogany_dresser,gilded_dresser") { (target) ->
            set("house_dresser", target.id)
            changeHair()
        }
    }

    private suspend fun Player.changeClothes() {
        if (!equipment.isEmpty()) {
            message("You need to take off your armour before changing your clothes.") // TODO proper message
            return
        }
        openDressingRoom("thessalias_makeovers")
    }

    private suspend fun Player.changeShoes() {
        if (equipped(EquipSlot.Weapon).isNotEmpty() || equipped(EquipSlot.Shield).isNotEmpty() || equipped(EquipSlot.Feet).isNotEmpty()) {
            message("You need to empty your hands and take off your boots before changing your shoes.") // TODO proper message
            return
        }
        openDressingRoom("yrsas_shoe_store")
    }

    private suspend fun Player.changeHair() {
        val hat = equipped(EquipSlot.Hat)
        if (hat.isNotEmpty()) {
            item(hat.id, "You should take off your hat if you want to get a haircut!")
            return
        }
        openDressingRoom("hairdressers_salon")
    }

    companion object {
        /**
         * Whether the [style] at [index] can be picked, shops have everything but house furniture only offers some of them
         */
        fun Player.canRestyle(style: String, index: Int = 0): Boolean {
            val dresser: String? = get("house_dresser")
            if (!contains("house_owner") || dresser == null) {
                return true
            }
            val row = Rows.getOrNull("house_dressing.$dresser") ?: return true
            val limits = row.intListOrNull(if (male) "limits" else "female_limits")
            val slot = row.stringList("styles").indexOf(style)
            if (slot != -1 && (limits == null || index < limits[slot])) {
                return true
            }
            message("You need better furniture to change to that.") // TODO proper message
            return false
        }
    }
}

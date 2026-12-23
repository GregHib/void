package content.area.fremennik_province.rellekka

import content.area.asgarnia.falador.openDressingRoom
import content.entity.npc.shop.openShop
import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.skill.construction.HouseBedroom.Companion.canRestyle
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.engine.entity.character.player.sex
import world.gregs.voidps.network.login.protocol.visual.update.player.BodyColour
import world.gregs.voidps.network.login.protocol.visual.update.player.BodyPart
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

class Yrsa : Script {

    init {
        npcOperate("Talk-to", "yrsa") {
            npc<Pleased>("Hi. You wanted to buy some clothes? Or did you want to makeover your shoes?")
            choice {
                option<Pleased>("I'd like to buy some clothes.") {
                    openShop("yrsas_shoe_store")
                }
                option<Pleased>("I'd like to change my shoes.") {
                    startShoeShopping()
                }
                option<Neutral>("Neither, thanks.") {
                    npc<Neutral>("As you wish.")
                }
            }
        }

        npcOperate("Change-shoes", "yrsa") {
            startShoeShopping()
        }

        interfaceClosed("yrsas_shoe_store") {
            softTimers.stop("dressing_room")
        }

        interfaceOpened("yrsas_shoe_store") { id ->
            interfaces.sendText(id, "confirm_text", "Change")
            interfaceOptions.unlockAll(id, "styles", 0 until 40)
            val colours = EnumDefinitions.get("colour_shoes")
            interfaceOptions.unlockAll(id, "colours", 0 until colours.length * 2)
            set("makeover_shoes", body.getLook(BodyPart.Feet))
            set("makeover_colour_shoes", body.getColour(BodyColour.Feet))
        }

        interfaceOption(id = "yrsas_shoe_store:styles") { (_, itemSlot) ->
            if (!canRestyle("shoes")) {
                return@interfaceOption
            }
            val value = EnumDefinitions.get("look_shoes_$sex").int(itemSlot / 2)
            set("makeover_shoes", value)
        }

        interfaceOption(id = "yrsas_shoe_store:colours") { (_, itemSlot) ->
            set("makeover_colour_shoes", EnumDefinitions.get("colour_shoes").int(itemSlot / 2))
        }

        interfaceOption("Confirm", "yrsas_shoe_store:confirm") {
            body.setLook(BodyPart.Feet, get("makeover_shoes", 0))
            body.setColour(BodyColour.Feet, get("makeover_colour_shoes", 0))
            flagAppearance()
            closeMenu()
            if (contains("house_owner")) {
                return@interfaceOption
            }
            npc<Happy>("yrsa", "Hey, They look great!")
        }
    }

    suspend fun Player.startShoeShopping() {
        closeDialogue()
        if (equipped(EquipSlot.Weapon).isNotEmpty() || equipped(EquipSlot.Shield).isNotEmpty()) {
            npc<Scared>("I don't feel comfortable showing you shoes when you are wielding something. Please remove what you are holding first.")
            return
        }
        if (equipped(EquipSlot.Feet).isNotEmpty()) {
            npc<Quiz>("You can't try on shoes with those on your feet.")
            return
        }
        openDressingRoom("yrsas_shoe_store")
    }
}

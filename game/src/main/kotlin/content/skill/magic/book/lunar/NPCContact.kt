package content.skill.magic.book.lunar

import content.area.fremennik_province.miscellania.AdvisorGhrim.Companion.advise
import content.area.fremennik_province.miscellania.Kingdom
import content.area.kandarin.ardougne.larryHideAndSeekChat
import content.area.wilderness.abyss.darkMageChat
import content.skill.magic.spell.removeSpellItems
import content.skill.slayer.baseSlayerMaster
import content.skill.slayer.master.slayerMasterChat
import net.pearx.kasechange.toSentenceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.network.login.protocol.encode.npcDialogueHead
import world.gregs.voidps.type.random

class NPCContact : Script {

    private val hidden = listOf(
        "honest_jimmy",
        "bert",
        "spria",
        "lanthus",
        "achtryn",
        "cyrisus",
    )

    private val contactable = listOf(
        "turael",
        "mazchna",
        "vannaka",
        "chaeldar",
        "sumona",
        "duradel",
        "lapalok",
        "dark_mage",
        "larry",
        "advisor_ghrim",
    )

    init {
        interfaceOption("Cast", "lunar_spellbook:npc_contact") {
            if (hasClock("action_delay")) {
                return@interfaceOption
            }
            if (!removeSpellItems("npc_contact")) {
                return@interfaceOption
            }
            start("action_delay", 2)
            anim("lunar_cast_charge")
            gfx("npc_contact")
            sound("npc_contact")
            exp(Skill.Magic, Tables.int("spells.npc_contact.xp") / 10.0)
            delay(2)
            open("npc_contact")
        }

        interfaceOpened("npc_contact") {
            for (npc in hidden) {
                interfaces.sendVisibility("npc_contact", "${npc}_head", false)
                interfaces.sendVisibility("npc_contact", "${npc}_name", false)
            }
            if (!Kingdom.regent(this)) {
                interfaces.sendVisibility("npc_contact", "advisor_ghrim_head", false)
                interfaces.sendVisibility("npc_contact", "advisor_ghrim_name", false)
            }
            // The cache reuses Murphy's slot; replace him with the Abyss's dark mage
            val component = InterfaceDefinitions.getComponent("npc_contact", "dark_mage_head")
            if (component != null) {
                client?.npcDialogueHead(component.id, NPCDefinitions.get("dark_mage").id)
            }
            interfaces.sendText("npc_contact", "dark_mage_name", "Dark mage")
        }

        interfaceOption("*", "npc_contact:*") {
            val npc = it.component.removeSuffix("_head").removeSuffix("_name")
            if (npc == "close") {
                close("npc_contact")
                return@interfaceOption
            }
            val contactable = if (Kingdom.regent(this)) contactable else contactable - "advisor_ghrim"
            val contact = if (npc == "random") contactable[random.nextInt(contactable.size)] else npc
            if (contact !in contactable) {
                return@interfaceOption
            }
            close("npc_contact")
            contact(contact)
        }
    }

    private suspend fun Player.contact(id: String) {
        // Some contacts have no world spawn under their own id; the Canifis and Shilo Village
        // masters spawn as a transforming npc which switches between the original and their
        // stand-in, and Larry only spawns as his Ardougne variants
        val candidates = when (id) {
            "mazchna" -> listOf("mazchna_canifis", "mazchna")
            "duradel", "lapalok" -> listOf("duradel_shilo_village", "duradel")
            "larry" -> listOf("larry_ardougne_normal", "larry_ardougne", "larry_ardougne_2")
            else -> listOf(id)
        }
        val npc = candidates.firstNotNullOfOrNull { candidate -> NPCs.firstOrNull { it.id == candidate } }
        if (npc == null) {
            message("${id.toSentenceCase()} is too busy to talk right now.")
            return
        }
        talkWith(npc)
        when (id) {
            "turael", "mazchna", "vannaka", "chaeldar", "sumona", "duradel", "lapalok" -> slayerMasterChat(baseSlayerMaster(id))
            "dark_mage" -> darkMageChat()
            "larry" -> larryHideAndSeekChat()
            "advisor_ghrim" -> {
                set("kingdom_remote", true)
                advise()
            }
        }
    }
}

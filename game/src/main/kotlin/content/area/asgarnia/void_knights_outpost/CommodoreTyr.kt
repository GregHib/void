package content.area.asgarnia.void_knights_outpost

import content.entity.player.bank.bank
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.quest.questCompleted
import content.quest.questSkipped
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.QuestDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasMax
import world.gregs.voidps.engine.inv.Inventory
import world.gregs.voidps.engine.inv.carriesItem
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

/**
 * Commodore Tyr leads the Void Knights after A Void Dance. Once The Void Stares Back is complete he returns
 * Korasi's sword for a fee and trades regular Void Knight armour for its elite version, in the colour of one of three orders.
 */
class CommodoreTyr(val questDefinitions: QuestDefinitions) : Script {

    private val orders = listOf("guardian", "justiciar", "executioner")

    init {
        // https://runescape.wiki/w/Transcript:A_Void_Dance#Post-Quest_Dialogue
        npcOperate("Talk-to", "commodore_tyr_pest_control") {
            if (!questCompleted("void_dance")) {
                return@npcOperate
            }
            if (!questCompleted("void_stares_back")) {
                npc<Neutral>("Thank you once again for your services, $name. We shall work with the Temple Knights to find out what happened to the cubes that already shipped, and keep you informed.")
                return@npcOperate
            }
            player<Neutral>("Commodore Tyr.")
            npc<Happy>("$name, it's good to see you. What can I do for you?")
            choice("What do you want to ask?") {
                option<Quiz>("How are things at the outpost?") {
                    outpost()
                }
                option<Neutral>("I'm still a little bewildered by what happened.") {
                    bewildered()
                }
                option<Sad>("I've lost Korasi's sword.") {
                    lostSword()
                }
                option<Neutral>("I'd like to trade my regular void knight armour for its elite version.") {
                    upgrade()
                }
                option<Neutral>("I'd like to change the colour of my armour.") {
                    recolour()
                }
            }
        }

        // https://runescape.wiki/w/Transcript:The_Void_Stares_Back#Post-quest
        npcOperate("Talk-to", "commodore_tyr_vallutas_den_2") {
            npc<Neutral>("We should leave this place. If you have questions for the Valluta, now's the time to ask them. I plan to have the portal Grayzag opened disrupted as soon as we return.")
            npc<Neutral>("Any other business you have with me can wait until after we're back at the outpost.")
        }
    }

    private suspend fun Player.outpost() {
        npc<Sad>("We mourn the loss of our friends.")
        npc<Neutral>("But we are Void Knights and we balance our mourning with the destruction of portals. We'll continue fighting for as long as balance requires us to.")
        // Whichever of Korasi and Jessika survived the quest, Korasi until it can be played
        player<Quiz>("Where's Korasi?")
        npc<Neutral>("She's probably on the battlefield. She's really thrown herself into it since the defeat of the Pest Queen. I think she finds relief there.")
        player<Sad>("Oh. I'd kind of hoped to speak to her.")
        npc<Neutral>("Give her time, $name. Korasi and Jessika had become close friends during all of this. It was a hard battle for all of us, but, I think, hardest for her.")
    }

    private suspend fun Player.bewildered() {
        npc<Neutral>("It was an... odd plot that Grayzag hatched, for sure.")
        player<Quiz>("Did he really think he could control the Pest Queen?")
        npc<Neutral>("Grayzag was not mentally sound. There's no telling what he believed. He was a fool, and we paid a heavy price for his foolishness.")
        player<Quiz>("And what about the Valluta? I thought you said it was a weapon.")
        npc<Neutral>("Yes, that was a misintepretation of the text. Our people craved a weapon that would end our struggles against the pests, but, having spoken to the Valluta, I understand the truth:")
        npc<Neutral>("All creatures of Guthix and those who serve him in defending this world from outside imbalance are the Valluta. We are instruments of balance.")
        player<Quiz>("So, was the big turtle the Valluta or a weapon?")
        npc<Neutral>("She is not a weapon. She is the Valluta, but so am I and so are you.")
        npc<Neutral>("Guthix granted her the power to heal rifts between our world and the Void.")
        npc<Neutral>("Grayzag's meddling made too many portals for her to heal at once, distracting her, and then the goo drained her of her power.")
        npc<Neutral>("When the boxes of goo exploded, she regained her power and will now make sure the main portal remains closed.")
        npc<Neutral>("My people must continue to contain the pests using these portals, however, lest the Valluta spread her power too thin again.")
    }

    private suspend fun Player.lostSword() {
        npc<Quiz>("Really? Well, let's take a look.")
        if (carriesItem("korasis_sword") || bank.contains("korasis_sword")) {
            npc<Neutral>("It seems you still have the sword, $name.")
            return
        }
        if (!proven()) {
            return
        }
        npc<Neutral>("Ah, yes, it's returned home. I can give it to you again, but I'll have to ask you for 250,000 coins to honour those who died in the Pest Queen conflict.")
        choice("Will you pay 250,000 coins to retrieve the sword?") {
            option("Yes.") {
                val paid = inventory.transaction {
                    remove("coins", SWORD_COST)
                    add("korasis_sword")
                }
                if (paid) {
                    npc<Happy>("Korasi's sword is yours once again. Look after it.")
                } else {
                    // Guessed wording
                    npc<Neutral>("You will need 250,000 coins and room to carry the sword, I fear.")
                }
            }
            option("No.")
        }
    }

    private suspend fun Player.upgrade() {
        if (!proven()) {
            return
        }
        npc<Neutral>("I can do this for you for a hundred Commendations. Are you looking to trade the top, the legs or both?")
        val pieces = mutableListOf<String>()
        choice("Which piece of armour do you require?") {
            option("The torso.") {
                pieces.add("top")
            }
            option("The legs.") {
                pieces.add("robe")
            }
            option("Both.") {
                pieces.add("top")
                pieces.add("robe")
            }
        }
        for (piece in pieces) {
            val name = if (piece == "top") "top" else "robes"
            if (get("commendations", 0) < UPGRADE_COST || !inventory.contains("void_knight_$piece")) {
                npc<Neutral>("You will need your regular armour piece and a hundred Commendations to upgrade your $name, I fear.")
                continue
            }
            if (get("void_knight_order", "none") == "none") {
                // The quest would have chosen an order from the player's decisions
                npc<Quiz>("What colour do you feel best reflects your inner self?")
                set("void_knight_order", chooseOrder())
            }
            if (!inventory.replace("void_knight_$piece", "elite_void_knight_${piece}_${get("void_knight_order", "guardian")}")) {
                continue
            }
            dec("commendations", UPGRADE_COST)
            // The top's line is guessed from the robes'
            npc<Happy>(if (piece == "top") "Your top is improved. Wear it proudly." else "Your robes are improved. Wear them proudly.")
        }
    }

    private suspend fun Player.recolour() {
        npc<Neutral>("You feel your morality was not correctly reflected? Very well. I can alter your armour, but I must ask for a donation to our cause to ensure this is not merely a passing fancy.")
        statement("Changing your armour's colour will cost 100,000 coins.")
        npc<Quiz>("What colour do you feel best reflects your inner self?")
        val order = chooseOrder()
        val holders = listOf(inventory, equipment, bank)
        // Guessed wording for both refusals
        if (holders.none { holder -> holder.items.any { elite(it.id) } }) {
            npc<Neutral>("You have no elite armour for me to alter, $name.")
            return
        }
        if (!inventory.remove("coins", RECOLOUR_COST)) {
            npc<Neutral>("You will need 100,000 coins for me to alter your armour, I fear.")
            return
        }
        set("void_knight_order", order)
        for (holder in holders) {
            recolour(holder, order)
        }
        npc<Happy>("Your armour is recoloured. Wear it in balance and in Guthix's name.")
    }

    private fun recolour(holder: Inventory, order: String) {
        for (index in holder.indices) {
            val id = holder[index].id
            if (elite(id)) {
                holder.replace(index, id, "${id.substringBeforeLast("_")}_$order")
            }
        }
    }

    private fun elite(id: String) = id.startsWith("elite_void_knight_top_") || id.startsWith("elite_void_knight_robe_")

    private suspend fun Player.chooseOrder(): String {
        var order = orders.first()
        choice("Choose your colour.") {
            option("White (Guardian).") {
                order = "guardian"
            }
            option("Grey (Justiciar).") {
                order = "justiciar"
            }
            option("Black (Executioner).") {
                order = "executioner"
            }
        }
        return order
    }

    /**
     * Whilst The Void Stares Back can't be played, its skill requirements stand in for having completed it
     */
    private suspend fun Player.proven(): Boolean {
        if (!questSkipped("void_stares_back")) {
            return true
        }
        val missing = questDefinitions.get("void_stares_back")["req_skills", emptyMap<String, Int>()].filter { (skill, level) -> !hasMax(Skill.valueOf(skill), level) }
        if (missing.isEmpty()) {
            return true
        }
        // Guessed wording
        npc<Neutral>("That is reserved for those who could have stood with us against the Pest Queen, $name. Return when you are stronger.")
        statement("You need ${missing.entries.joinToString { (skill, level) -> "level $level $skill" }}.")
        return false
    }

    companion object {
        private const val SWORD_COST = 250_000
        private const val UPGRADE_COST = 100
        private const val RECOLOUR_COST = 100_000
    }
}

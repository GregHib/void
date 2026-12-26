package content.area.fremennik_province.miscellania

import content.area.fremennik_province.miscellania.KingdomResources.Companion.collectResources
import content.area.fremennik_province.miscellania.KingdomResources.Companion.hasResources
import content.area.fremennik_province.miscellania.KingdomResources.Companion.manage
import content.area.fremennik_province.miscellania.KingdomResources.Companion.nothingCollected
import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

/**
 * https://runescape.wiki/w/Transcript:Advisor_Ghrim
 */
class AdvisorGhrim : Script {

    init {
        npcOperate("Talk-to", "advisor_ghrim_1") {
            npc<Neutral>("Greetings, ${if (male) "Sir" else "Madam"}.")
            if (get("kingdom_killed_villager", false)) {
                clear("kingdom_killed_villager")
                npc<Neutral>("I can tell you right away that killing someone will not make you popular with anyone.")
            }
            npc<Neutral>("The King needs someone to take over the rule of the kingdom. If I were you, I should consider the position.")
        }

        npcOperate("Talk-to", "advisor_ghrim_2") {
            clear("kingdom_remote")
            advise()
        }

        // Before these options were added the only way was to ask how the kingdom is faring
        npcOperate("Collect", "advisor_ghrim_2") {
            clear("kingdom_remote")
            if (hasResources(this)) {
                collectResources()
            } else {
                nothingCollected()
            }
        }

        npcOperate("Manage", "advisor_ghrim_2") {
            clear("kingdom_remote")
            manage()
        }
    }

    companion object {

        suspend fun Player.advise() {
            npc<Neutral>("Greetings, Your Royal Highness.")
            if (get("kingdom_killed_villager", false)) {
                clear("kingdom_killed_villager")
                npc<Neutral>("Your Royal Highness, I should tell you right away that killing the people of this kingdom will not make you popular with anyone.")
            }
            choice {
                option<Quiz>("How is the kingdom faring?") {
                    faring()
                }
                if (questCompleted("blood_runs_deep")) {
                    option<Happy>("It's good to have King Vargas back.") {
                        npc<Neutral>("It certainly is, and I understand he has you to thank, your Majesty.")
                        npc<Neutral>("Perhaps, now that Queen Sigrid has moved in, he will not be tempted to go on any more 'adventures'.")
                    }
                } else if (questCompleted("glorious_memories")) {
                    option<Quiz>("What happened to King Vargas?") {
                        npc<Neutral>("His Majesty has just set out on his latest great adventure. I do not know when he will return, your Royal Highness.")
                    }
                }
                option<Quiz>("How do I manage the kingdom?") {
                    explain()
                }
                option<Quiz>("What am I meant to be doing again?") {
                    npc<Neutral>("Ruling the kingdom, Your Royal Highness.")
                    npc<Neutral>("And making sure that the king doesn't cause any more trouble.")
                }
            }
        }

        private suspend fun Player.faring() {
            val resources = hasResources(this)
            val percent = Kingdom.approvalPercent(this)
            if (percent >= 75) { // TODO how high it needs to be is unknown
                npc<Neutral>("Your subjects are content, Your Highness.")
            }
            if (!resources) {
                npc<Neutral>("Your approval rating is $percent%. I'm afraid your subjects have not yet collected anything.")
                manage()
                return
            }
            npc<Quiz>("Your approval rating is $percent%. Would you like to collect the resources gathered by your subjects?")
            choice {
                option<Neutral>("Yes, please.") {
                    collectResources()
                }
                option<Neutral>("No, thank you.") {
                    npc<Neutral>("Very well, Your Royal Highness.")
                    manage()
                }
            }
        }

        private suspend fun Player.explain() {
            npc<Neutral>("Your loyal subjects work hard to collect resources for you. Every day they bring what they have collected to the castle. The resources which they collect are coal from the rocks to the north, maple logs from the trees to the east, herbs from the garden just outside the castle, and tuna and swordfish fished at the port to the south.")
            if (questCompleted("royal_trouble")) {
                npc<Neutral>("Etceteria has also pledged you teak and mahogany logs from their trees to the north, and seeds from their farm to the south. They are paid from the money in the coffers; each day, one-tenth of the money in the coffers is distributed to them. A maximum of 75k is paid to your subjects and the Etceterians, and the coffers can store up to 7.5 million gp.")
            } else {
                npc<Neutral>("They are paid from the money in the coffers; each day, one-tenth of the money in the coffers is distributed to them. A maximum of 75k is paid to your subjects, and the coffers can store up to 7.5 million gp.")
            }
            npc<Neutral>("Another thing which affects the amounts of resources collected is your approval rating. The more your subjects love you, the more they will be motivated to work hard. King Vargas would often go and help out his subjects in their daily tasks, when he was still able to do so, and they loved him dearly for it. Finally, you can choose how much of their efforts your subjects devote to each resource; of course, the harder they work at collecting one, the less time they have to spend collecting the others.")
            // The book can't be handed over with NPC Contact
            if (get("kingdom_remote", false) || ownsItem("ghrims_book")) {
                return
            }
            npc<Quiz>("Have you got a copy of my book? It explains everything in more detail.")
            player<Neutral>("No, I don't...")
            if (!inventory.add("ghrims_book")) {
                inventoryFull()
                return
            }
            npc<Neutral>("Here, you can have this one, I have plenty spare.")
            player<Happy>("Thanks!")
        }
    }
}

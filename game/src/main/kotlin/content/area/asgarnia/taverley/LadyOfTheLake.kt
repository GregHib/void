package content.area.asgarnia.taverley

import content.achievement.hasTaskReward
import content.achievement.taskRewardWorn
import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

class LadyOfTheLake : Script {

    init {
        npcOperate("Talk-to", "lady_of_the_lake") {
            npc<Neutral>("Good day to you, ${if (male) "sir" else "madam"}.")
            choice {
                option<Quiz>("Who are you?") {
                    npc<Neutral>("I am the Lady of the Lake.")
                    if (taskRewardWorn("seers_headband", EquipSlot.Hat) >= 3 && inventory.contains("excalibur")) {
                        enhance()
                    }
                }
                option<Neutral>("Good day.")
                if (questCompleted("merlins_crystal")) {
                    option<Neutral>("I seek the sword Excalibur.") {
                        npc<Neutral>("Aye, I have that artefact in my possession.")
                        reclaim()
                    }
                }
            }
        }
    }

    private suspend fun Player.enhance() {
        player<Happy>("And I'm-")
        npc<Happy>("You're $name. And I see from the sign you wear that you have earned the trust of Sir Kay.")
        player<Neutral>("It was nothing.. really...")
        npc<Happy>("You shall be rewarded handsomely!")
        if (!inventory.replace("excalibur", "enhanced_excalibur")) {
            return
        }
        player<Quiz>("What does this do then?")
        npc<Neutral>("I made the blade more powerful, and also gave it a rather healthy effect when you use the special.")
        player<Happy>("Thanks!")
    }

    private suspend fun Player.reclaim() {
        val enhanced = hasTaskReward("seers_village_hard") && !ownsItem("enhanced_excalibur")
        val original = !ownsItem("excalibur")
        if (!enhanced && !original) {
            npc<Neutral>("But you already have it.") // TODO proper message
            return
        }
        var sword = if (enhanced) "enhanced_excalibur" else "excalibur"
        if (enhanced && original) {
            choice("Which sword do you seek?") {
                // TODO proper message
                option("Enhanced Excalibur.")
                option("Excalibur.") {
                    sword = "excalibur"
                }
            }
        }
        npc<Neutral>("... But you have already proved thyself to be worthy of wielding it once already. I shall return it to you if you can prove yourself to still be worthy.")
        player<Quiz>("... And how can I do that?")
        npc<Neutral>("Why, by proving yourself to be above material goods.")
        npc<Neutral>("500 coins ought to do it.")
        inventory.transaction {
            remove("coins", 500)
            add(sword)
        }
        when (inventory.transaction.error) {
            TransactionError.None -> {
                player<Neutral>("Ok, here you go.")
                npc<Happy>("You are still worthy to wield Excalibur! And thanks for the cash! I felt like getting a new haircut!")
                item(sword, "The lady of the Lake hands you Excalibur.")
            }
            is TransactionError.Full -> player<Sad>("Sorry, I don't seem to have enough inventory space.")
            else -> {
                player<Sad>("I don't have that kind of money...")
                npc<Neutral>("Well, come back when you do.")
            }
        }
    }
}

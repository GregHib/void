package content.area.karamja.tai_bwo_wannai

import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.questions
import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.talk
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.minigame.tai_bwo_wannai_cleanup.TaiBwoWannaiCleanup
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

/**
 * https://runescape.wiki/w/Transcript:Safta_Doc
 */
class SaftaDoc : Script {

    init {
        npcOperate("Talk-to", "safta_doc_tai_bwo_wannai_*") { (target) ->
            talk(target) {
                about(target)
            }
        }
    }

    private suspend fun Player.about(target: NPC) {
        npc<Happy>("I's been making da machetes for Gabooty's shop Bwana!")
        if (!TaiBwoWannaiCleanup.reached(this, "rewarded")) {
            npc<Neutral>("If you're ever needing one Bwana, and you're doing some favours in da village, come let me know, we can work on a deal.")
            ask(target)
            return
        }
        npc<Neutral>("If you want me to make you a machete we can do a deal if you like.")
        choice {
            option<Happy>("Yes, I'd like to get a machete.") {
                npc<Neutral>("Ok Bwana, here's the deal. There are three gem bladed machete types, in order of quality and hacking proficiency, they're ordered from low to high as follows.")
                machetes(target)
            }
            option<Neutral>("No thanks, but I'd like to ask another question.") {
                ask(target)
            }
            option<Neutral>("No thanks, I have to go.")
        }
    }

    private suspend fun Player.ask(target: NPC) {
        questions(target) {
            about(target)
        }
    }

    private suspend fun Player.machetes(target: NPC) {
        choice {
            option("Opal machete.") {
                describe(target, "opal_machete")
            }
            option("Jade machete.") {
                describe(target, "jade_machete")
            }
            option("Red Topaz machete.") {
                describe(target, "red_topaz_machete")
            }
            option("Talk to Safta-doc") {
                npc<Quiz>("So Bwana, do you like the look of the machetes?")
                price(target)
            }
        }
    }

    private suspend fun Player.price(target: NPC) {
        choice {
            option<Quiz>("Why do you need gems?") {
                npc<Neutral>("They're tougher than just metal on its own, plus it's the only such resource naturally available in this region.")
                price(target)
            }
            option<Quiz>("Why do you need a gout plant tuber?") {
                npc<Neutral>("It's one of the harder to find resources which I mix with other ingredients in order to bind the ground down gem dust to the surface of the metal bladed machete.")
                npc<Neutral>("You can sometimes, if you're lucky, find the plant if you hack away at the jungle around here. You'll need to find a way to dig up the tubers though, they're the important part of the plant.")
                price(target)
            }
            option<Quiz>("Why is it so expensive?") {
                npc<Neutral>("Expensive bwana, it's quite reasonably priced if you ask me. I can make it cheaper than Gabooty charges for it, that's for sure. And after all, I have to earn a living around here as well you know, I have children to feed!")
                price(target)
            }
            option("Let me see the machetes again.") {
                machetes(target)
            }
            option<Neutral>("Ok, thanks.")
        }
    }

    private suspend fun Player.describe(target: NPC, machete: String) {
        val row = Rows.get("safta_doc_machetes.$machete")
        val name = row.string("name")
        val gems = if (name == "Red Topaz") name else "${name.lowercase()}s"
        item(machete, "$name bladed machete - Safta doc needs the following to make this machete : 3 $gems - cut or uncut, 1 gout tuber plant and ${row.int("sticks")} trading sticks.")
        choice {
            option("Order the $name machete.") {
                npc<Neutral>("Ok Bwana, if you want to order the $name machete, I need 3 $gems, either cut or uncut, 1 gout plant tuber and ${row.int("sticks")} trading sticks please.")
                order(target, row, gems)
            }
            option("Go back to machete descriptions") {
                machetes(target)
            }
        }
    }

    private suspend fun Player.order(target: NPC, row: RowDefinition, gems: String) {
        val missing = when {
            !inventory.contains("trading_sticks", row.int("sticks")) -> "I don't have enough trading sticks, sorry."
            !inventory.contains("gout_tuber") -> "I don't have a gout plant tuber sorry."
            inventory.count(row.item("gem")) + inventory.count(row.item("uncut")) < GEMS -> "I don't have three $gems!"
            else -> null
        }
        if (missing != null) {
            player<Sad>(missing)
            npc<Neutral>("Ok Bwana, come back when you have them.")
            machetes(target)
            return
        }
        val cut = inventory.count(row.item("gem")).coerceAtMost(GEMS)
        val traded = inventory.transaction {
            remove("trading_sticks", row.int("sticks"))
            remove("gout_tuber")
            if (cut > 0) {
                remove(row.item("gem"), cut)
            }
            if (cut < GEMS) {
                remove(row.item("uncut"), GEMS - cut)
            }
            add(row.rowId)
        }
        if (!traded) {
            return
        }
        set("thats_not_a_knife_task", true)
        item(row.rowId, "Safta Doc hands you the machete.") // TODO proper message
    }

    private companion object {
        const val GEMS = 3
    }
}

package content.area.karamja.tai_bwo_wannai

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Scared
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.minigame.tai_bwo_wannai_cleanup.TaiBwoWannaiCleanup
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random

/**
 * What the ten villagers who exchange favour for trading sticks have in common
 * https://runescape.wiki/w/Transcript:Layleen
 */
class TaiBwoWannaiVillagers : Script {

    private val villagers = listOf("sharimika", "mamma_bufetta", "layleen", "karaday", "safta_doc", "gabooty", "fanellaman", "jagbakoba", "murcaily", "rionasta")

    init {
        playerSpawn {
            if (villagers.any { get(it, "hidden") in cooldown }) {
                softTimers.start("villager_trading_sticks")
            }
        }

        timerStart("villager_trading_sticks") { COOLDOWN_TICKS }

        // A villager has more sticks after six steps, so 15 to 18 minutes
        // https://oldschool.runescape.wiki/w/Tai_Bwo_Wannai_Cleanup#Collecting_trading_sticks
        timerTick("villager_trading_sticks") {
            for (villager in villagers) {
                val step = cooldown.indexOf(get(villager, "hidden"))
                if (step != -1) {
                    set(villager, cooldown.getOrElse(step - 1) { "trading_stick" })
                }
            }
            if (villagers.any { get(it, "hidden") in cooldown }) Timer.CONTINUE else Timer.CANCEL
        }
    }

    companion object {
        private const val COOLDOWN_TICKS = 300
        private val cooldown = listOf("no_trading_stick", "no_trading_stick_2", "no_trading_stick_3", "no_trading_stick_4", "no_trading_stick_5", "no_trading_stick_6")

        /**
         * @param about the reply to "What do you do here?"
         * @param work the reply to "Is there anything interesting to do here?"
         */
        suspend fun Player.talk(villager: NPC, work: suspend Player.() -> Unit = { askMurcaily() }, about: suspend Player.() -> Unit) {
            if (scared()) {
                return
            }
            // "Above about 50% favour the villagers will ... automatically give you sticks when you speak to them"
            if (get("tai_bwo_wannai_favour", 0) > TaiBwoWannaiCleanup.MAX_FAVOUR / 2 && canPay(villager)) {
                pay(villager)
                return
            }
            npc<Happy>("Hello there...thanks for helping out Trufitus commune with the gods Bwana. We've been able to return to the village thanks to your help.")
            questions(villager, work, about)
        }

        suspend fun Player.questions(villager: NPC, work: suspend Player.() -> Unit = { askMurcaily() }, about: suspend Player.() -> Unit) {
            choice {
                option<Quiz>("What do you do here?") {
                    about()
                }
                option<Quiz>("Is there anything interesting to do here?") {
                    work()
                }
                if (TaiBwoWannaiCleanup.reached(this@questions, "repaired_fence")) {
                    option<Neutral>("I've been doing some work around the village.") {
                        askForSticks(villager)
                    }
                }
                option<Neutral>("Ok, thanks.")
            }
        }

        /**
         * Villagers won't speak to anyone wearing a mask from a broodoo victim
         */
        suspend fun Player.scared(): Boolean {
            if (!equipped(EquipSlot.Hat).id.startsWith("tribal_mask")) {
                return false
            }
            when (random.nextInt(4)) {
                0 -> npc<Scared>("Ahhhhhhhh - Get away from me you beast!")
                1 -> npc<Scared>("Ahhhhhhhh!")
                2 -> npc<Scared>("Ahhhhhhhh - It's a monster!")
                else -> npc<Scared>("Waahhhhh! - It's da evil broodoo beast come ta eat my very soul!")
            }
            player<Shock>("What's the problem... oh, I'm wearing this big scary mask! I'd better take it off before I start talking to the natives.")
            return true
        }

        private suspend fun Player.askMurcaily() {
            when (random.nextInt(4)) {
                0 -> npc<Neutral>("Bwana, if anyone else asks me that question today, I'll explode! Go and ask Murcaily!")
                1 -> npc<Happy>("I'm just enjoying the sunshine, Bwana. Try asking Murcaily.")
                2 -> npc<Neutral>("Well, I think that there's some work to be done...perhaps Murcaily can help you. He usually tends to the hardwood grove to the east of Trufitus' hut.")
                else -> npc<Neutral>("Sorry Bwana, I'm already busy, why not go and talk to Murcaily! He's around the village somewhere.")
            }
        }

        private suspend fun Player.askForSticks(villager: NPC) {
            when {
                canPay(villager) -> pay(villager)
                // Murcaily is always the first to hand out sticks
                !TaiBwoWannaiCleanup.reached(this, "rewarded") -> npc<Neutral>("Sorry Bwana, I'm already busy, why not go and talk to Murcaily! He's around the village somewhere.")
                get("tai_bwo_wannai_favour", 0) == 0 -> npc<Neutral>("There's still plenty of work to be done around the village, Bwana.") // TODO proper message
                else -> npc<Neutral>("I've already given you some trading sticks and I don't have any more on me at the moment. Why not go and talk to some of the other villagers and get some contributions?")
            }
        }

        private fun Player.canPay(villager: NPC): Boolean {
            val name = variable(villager)
            return TaiBwoWannaiCleanup.reached(this, if (name == "murcaily") "repaired_fence" else "rewarded") &&
                get(name, "hidden") == "trading_stick" &&
                get("tai_bwo_wannai_favour", 0) > 0
        }

        suspend fun Player.pay(villager: NPC, text: String = "Hey, I've seen you working around the village. You've been doing a lot of good work around here for us. Let me give you something for your trouble.") {
            npc<Happy>(text)
            val favour = get("tai_bwo_wannai_favour", 0)
            if (!canPay(villager)) {
                return
            }
            // One stick for each tenth of a percent, up to a tenth of all favour:
            // 35 sticks leaving 31% https://youtu.be/x5clnsQhwtA?t=76
            // 29, 36 then 30 sticks leaving 36%, 33% and 30% https://youtu.be/3oqSnGt6UZs?t=514
            // TODO villager clothes increase the amount, unsure how much by
            val share = random.nextInt(70, 101) * (10 + clothes()) / 10
            val sticks = (favour * share / 1000).coerceIn(1, favour)
            if (!inventory.add("trading_sticks", sticks)) {
                message("You don't have enough inventory space.") // TODO proper message
                return
            }
            set("tai_bwo_wannai_favour", favour - sticks)
            set(variable(villager), cooldown.last())
            softTimers.startIfAbsent("villager_trading_sticks")
            TaiBwoWannaiCleanup.advance(this, "rewarded")
            sound("trading_sticks")
            item("trading_sticks", "You get $sticks trading sticks.<br>Your remaining favour totals ${(favour - sticks) / 10}%.")
        }

        private fun Player.clothes(): Int = equipment.items.count { it.id.startsWith("villager_") || it.id.startsWith("tribal_top_") }

        private fun variable(villager: NPC) = villager.id.removeSuffix("_tai_bwo_wannai")
    }
}

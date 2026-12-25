package content.area.morytania.mort_ton

import content.entity.combat.attackers
import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.inv.item.addOrDrop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.random

class Afflicted(val drops: DropTables) : Script {
    init {
        // Razmire and Ulsquire are the same until they're cured
        npcOperate("Talk-to", "afflicted*,razmire_keelgan_2,ulsquire_shauncy_2") {
            val words = setOf("ughugh", "knows'is", "nots", "pirsl", "wot's", "zurgle", "gurghl", "mee's", "seysyi", "sfriess", "says")
            npc<Shock>(
                buildString {
                    repeat(random.nextInt(1, 7)) {
                        append(words.random())
                        append(" ")
                    }
                },
            )
            npc<Shock>("<blue>~ This person doesn't make any sense at all. ~")
        }

        npcOperate("Talk-to", "mort_ton_local*") {
            npc<Happy>("Thank you, I feel much better now!") // TODO proper message
        }

        npcSpawn("afflicted*") {
            huntMode = null // Dying clears the queue which would have restored it
        }

        itemOnNPCOperate("serum_207_*,serum_208_*", "afflicted*") {
            if (inventory.replace(it.slot, it.item.id, it.item.def["excess"])) {
                cure(it.target)
                thank(it.item.id.substringBeforeLast("_"))
            }
        }
    }

    /**
     * Even serum 208 only cures for a while
     */
    private fun cure(afflicted: NPC) {
        for (attacker in afflicted.attackers.toList()) {
            attacker.mode = EmptyMode
        }
        afflicted.mode = EmptyMode
        afflicted.huntMode = ""
        // The 2nd and 4th are women
        afflicted.transform(if (afflicted.id == "afflicted_2" || afflicted.id == "afflicted_4") "mort_ton_local_2" else "mort_ton_local")
        afflicted.queue("affliction", CURED_TICKS) {
            clearTransform()
            huntMode = null
        }
    }

    private suspend fun Player.thank(serum: String) {
        val reward = drops.getValue("${serum}_reward").roll(player = this).first().toItem()
        if (reward.def.stackable == 1) {
            addOrDrop(reward.id, reward.amount)
        } else {
            repeat(reward.amount) { addOrDrop(reward.id) }
        }
        item(reward.id, "The local gives you a small gift of thanks.") // TODO proper message
    }

    companion object {
        // TODO "do not convert Afflicted into regular humans for longer than a few minutes" https://runescape.wiki/w/Mort'ton?oldid=3940760
        private const val CURED_TICKS = 200
    }
}

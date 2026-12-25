package content.quest.member.monkey_madness

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

/**
 * Source: "Zooknock" and "Greegree" pages of the RuneScape Wiki, January 2011
 */
class Zooknock : Script {

    init {
        // TODO Monkey Madness
        npcOperate("Talk-to", "zooknock") {
            npc<Neutral>("Bring me a monkey talisman and the remains of a monkey, and I can make you a greegree.") // TODO proper message
        }

        itemOnNPCOperate("$REMAINS,monkey_talisman", "zooknock") { (target, item) ->
            talkWith(target)
            val remains = if (item.id == "monkey_talisman") REMAINS.split(",").firstOrNull { inventory.contains(it) } else item.id
            enchant(remains)
        }
    }

    private suspend fun Player.enchant(remains: String?) {
        if (!questCompleted("monkey_madness")) {
            npc<Neutral>("I've no use for that at the moment.") // TODO proper message
            return
        }
        if (remains == null || !inventory.contains("monkey_talisman")) {
            npc<Neutral>("I'll need both a monkey talisman and the remains of a monkey.") // TODO proper message
            return
        }
        val greegree = if (remains == "monkey_corpse") "monkey_greegree" else remains.replace("_bones", "_greegree")
        val made = inventory.transaction {
            remove("monkey_talisman")
            remove(remains)
            add(greegree)
        }
        if (!made) {
            return
        }
        npc<Happy>("There you are. Hold it and you'll take on the monkey's form.") // TODO proper message
        item(greegree, "Zooknock hands you a greegree.") // TODO proper message
    }

    private companion object {
        const val REMAINS = "monkey_bones,monkey_corpse,small_ninja_monkey_bones,medium_ninja_monkey_bones,gorilla_bones,bearded_gorilla_bones,small_zombie_monkey_bones,large_zombie_monkey_bones"
    }
}

package content.minigame.bounty_hunter

import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.drop.ItemDrop
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

/**
 * Mandrith and Nastroth buy the ancient artefacts dropped in bounty and PvP worlds for their full value, and only appear there (varbit 6283)
 * https://runescape.wiki/w/Transcript:Mandrith
 * https://runescape.wiki/w/Transcript:Nastroth
 */
class Mandrith(dropTables: DropTables) : Script {

    private val artefacts = dropTables.getValue("bounty_artefacts").drops.filterIsInstance<ItemDrop>().map { it.id }.toSet()

    init {
        npcOperate("Talk-to", "mandrith_2") {
            val count = inventory.items.count { it.id in artefacts }
            if (count > 0) {
                offer(count)
            } else {
                menu()
            }
        }

        npcOperate("Talk-to", "nastroth_lumbridge_2") {
            npc<Neutral>("Greetings, brave warrior. What can I do for you?")
            choice {
                if (inventory.items.any { it.id in artefacts }) {
                    option<Neutral>("I have some ancient artefacts to sell.") {
                        // TODO proper message
                        sell()
                    }
                }
                option<Quiz>("Who are you?") {
                    npc<Neutral>("I am Nastroth. Like my brother, Mandrith, I'm a collector of ancient artefacts. I'm just not as excited about it as he is.")
                }
                option<Quiz>("What do you do here?") {
                    npc<Neutral>("I collect ancient artefacts acquired by warriors in return for money.")
                }
                if (!ownsItem(manual)) {
                    option<Neutral>("I've lost my manual.") {
                        replaceManual()
                    }
                }
                option<Neutral>("I have to go now.")
            }
        }
    }

    private val manual: String
        get() = "wilderness_manual_${if (pvpWorld) "pvp" else "bounty"}_worlds"

    private suspend fun Player.offer(count: Int) {
        val some = if (count == 1) "one" else "some"
        val them = if (count == 1) "it" else "them"
        npc<Happy>("Glorious, brave warrior! I see you have found $some of the ancient artefacts my brother and I are seeking.")
        npc<Quiz>("You wouldn't be willing to sell $them to me?")
        choice {
            option<Happy>("Sure, I can do that.") {
                sell()
            }
            option<Quiz>("Who are you?") {
                introduce()
            }
        }
    }

    private suspend fun Player.sell() {
        val items: List<Item> = inventory.items.filter { it.id in artefacts }
        val coins = items.sumOf { it.def.cost.toLong() }
        if (inventory.count("coins") + coins > Int.MAX_VALUE) {
            npc<Neutral>("You couldn't carry that many coins. Come back once you've banked some.") // TODO proper message
            return
        }
        val sold = inventory.transaction {
            for (item in items) {
                remove(item.id)
            }
            add("coins", coins.toInt())
        }
        if (!sold) {
            inventoryFull()
            return
        }
        statement("You sold the ${"artefact".plural(items.size)} for ${coins.toDigitGroupString()} coins.")
    }

    private suspend fun Player.menu() {
        choice {
            option<Quiz>("Who are you?") {
                introduce()
            }
            option<Quiz>("Can you explain ${if (pvpWorld) "PvP" else "Bounty"} Worlds?") {
                if (ownsItem(manual)) {
                    npc<Neutral>("The manual you were given explains it all.") // TODO proper message
                } else if (pvpWorld) {
                    npc<Neutral>("Fight anyone you meet outside of the safe zones, and bring me any artefacts they drop.") // TODO proper message
                } else {
                    npc<Neutral>("Hunt your target north of the wall before they hunt you, and bring me any artefacts they drop.") // TODO proper message
                }
            }
            if (!ownsItem(manual)) {
                option<Neutral>("I've lost my manual.") {
                    // TODO proper message
                    replaceManual()
                }
            }
            option<Neutral>("I have to go now.")
        }
    }

    private suspend fun Player.replaceManual() {
        if (inventory.add(manual)) {
            npc<Neutral>("Here, take another.") // TODO proper message
        } else {
            inventoryFull()
        }
    }

    private suspend fun Player.introduce() {
        npc<Happy>("Why, I'm Mandrith! Inspiration to combatants both mighty and puny!")
        player<Neutral>("Okay...fair enough.")
        choice {
            option<Quiz>("What do you do here?") {
                npc<Happy>("I am here to collect ancient artefacts acquired by adventurers in return for some well-deserved money.")
                choice {
                    option<Quiz>("What ancient artefacts?") {
                        artefacts()
                    }
                    option<Happy>("That sounds great. Goodbye.")
                }
            }
            option<Quiz>("Erm, what's with the outfit?") {
                npc<Neutral>("You like not my kingly robes? They were my father's, and his father's before him, and his father's before him, and his father's before him, and-")
                player<Neutral>("Okay! Okay! I get the picture.")
            }
            option<Neutral>("I have to go now.")
        }
    }

    private suspend fun Player.artefacts() {
        npc<Happy>("Haha! I can tell you are new to these parts.")
        npc<Neutral>("As the blood of warriors is spilled on the ground, as it once was during the God Wars, relics of that age feel the call of battle and are drawn into the rays of sun once more.")
        npc<Neutral>("If you happen to come across any of these ancient items, bring them to me or my brother Nastroth in Lumbridge, and we will pay you a fair price for them.")
        npc<Neutral>("We don't accept them noted, though, so remember that. Also, we don't want to buy any weapons or armour.")
    }
}

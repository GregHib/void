package content.skill.crafting

import com.github.michaelbull.logging.InlineLogger
import content.achievement.Tasks
import content.entity.player.dialogue.type.intEntry
import net.pearx.kasechange.toLowerSpaceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace
import world.gregs.voidps.engine.queue.weakQueue

class Jewellery : Script {

    val moulds = listOf("ring", "necklace", "amulet_unstrung", "bracelet")
    val gems = listOf("gold", "sapphire", "emerald", "ruby", "diamond", "dragonstone", "onyx", "enchanted_gem")

    val logger = InlineLogger()

    init {
        itemOnObjectOperate("*_mould", "furnace*", arrive = false) {
            open("make_mould${if (World.members) "_slayer" else ""}")
        }

        interfaceRefresh("make_mould*") {
            makeMould(it)
        }

        interfaceOption(id = "make_mould*:make*") {
            val amount = when (it.option) {
                "Make 1" -> 1
                "Make 5" -> 5
                "Make All" -> Int.MAX_VALUE
                "Make X" -> intEntry("Enter amount:")
                else -> return@interfaceOption
            }
            make(it.component, amount)
        }

        interfaceClosed("make_mould*") {
            sendScript("clear_dialogues")
        }
    }

    fun Player.makeMould(id: String) {
        for (type in moulds) {
            val showText = !inventory.contains("${type}_mould")
            interfaces.sendVisibility(id, "${type}_text", showText)
            for (gem in gems) {
                if (showText) {
                    interfaces.sendVisibility(id, "make_${type}_option_$gem", false)
                } else {
                    var item = Item("${if (inventory.contains("gold_bar") && (gem == "gold" || inventory.contains(gem))) gem else "blank"}_$type")
                    if (item.id == "enchanted_gem_ring" && contains("ring_bling")) {
                        item = Item("ring_of_slaying_8")
                    }

                    val row = Rows.getOrNull("jewellery.${item.id}")
                    if (row == null || !has(Skill.Crafting, row.int("level"))) {
                        item = Item("blank_$type")
                    }
                    interfaces.sendVisibility(id, "make_${type}_option_$gem", !item.id.startsWith("blank"))
                    interfaces.sendItem(id, "make_${type}_$gem", item)
                }
            }
        }
    }

    fun Player.make(component: String, amount: Int) {
        val split = component.removePrefix("make_").split("_option_")
        val type = split.first()
        val gem = split.last()
        val item = Item(if (gem == "enchanted_gem" && type == "ring") "ring_of_slaying_8" else "${gem}_$type")
        if (item.id == "ring_of_slaying_8" && !contains("ring_bling")) {
            message("You have not unlocked the ability to craft this. Purchase the ability from a slayer master.")
            return
        }
        closeMenu()
        make(item, gem, amount)
    }

    fun Player.make(item: Item, gem: String, amount: Int) {
        if (amount <= 0) {
            return
        }
        val rows = Rows.getOrNull("jewellery.${item.id}") ?: return
        val xp = rows.int("xp")
        val level = rows.int("level")
        if (!has(Skill.Crafting, level, message = true)) {
            return
        }
        if (!inventory.contains("gold_bar")) {
            message("You need some gold bars in order to make a ${item.id.toLowerSpaceCase()}.")
            return
        }
        if (gem != "gold" && !inventory.contains(gem)) {
            message("You need some ${gem.toLowerSpaceCase()} in order to make a ${item.id.toLowerSpaceCase()}.")
            return
        }
        anim("cook_range")
        weakQueue("make_jewllery", 3) {
            inventory.transaction {
                if (gem != "gold") {
                    remove(gem)
                }
                replace("gold_bar", item.id)
            }
            when (inventory.transaction.error) {
                TransactionError.None -> {
                    exp(Skill.Crafting, xp.toDouble())
                    if (item.id == "ruby_amulet_unstrung" && tile in Areas["lumbridge"]) {
                        Tasks.step(this, "building_up_strength_task", item.id)
                    }
                    make(item, gem, amount - 1)
                }
                else -> logger.warn { "Error crafting jewellery ${inventory.transaction.error} $name $item $gem $amount ${inventory.items.toList()}" }
            }
        }
    }
}

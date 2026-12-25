package content.area.kandarin.ourania

import com.github.michaelbull.logging.InlineLogger
import content.achievement.taskRewardWorn
import content.skill.summoning.follower
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.drop.ItemDrop
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItemLimit.removeToLimit
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random

class OuraniaAltar(val drops: DropTables) : Script {
    val logger = InlineLogger()

    init {
        objectOperate("Craft-rune", "ourania_altar") {
            val level = levels.get(Skill.Runecrafting)
            val table = drops.get("ourania_rune_table_level_${if (level >= 99) 10 else level / 10}") ?: return@objectOperate
            var experience = 0.0
            var usedArdougneCloak = false
            inventory.transaction {
                val essence = removeToLimit("pure_essence", 28)
                if (essence == 0) {
                    error = TransactionError.Deficient()
                    return@transaction
                }
                val runes = mutableListOf<ItemDrop>()
                for (i in 0 until essence) {
                    table.roll(list = runes)
                }
                for (drop in runes) {
                    val item = drop.toItem()
                    val row = Rows.get("runes.${item.id}")
                    val doubleChance = row.int("ourania_double_chance")
                    val xp = row.int("xp") / 10.0
                    val amount = if (taskRewardWorn("ardougne_cloak", EquipSlot.Cape) >= 2 && random.nextDouble(100.0) <= doubleChance) 2 else 1
                    usedArdougneCloak = usedArdougneCloak || amount == 2
                    add(item.id, amount)
                    experience += xp * 2.0
                }
            }
            start("movement_delay", 3)
            when (inventory.transaction.error) {
                is TransactionError.Deficient, is TransactionError.Invalid -> {
                    message("You don't have any pure essences to bind.")
                }
                TransactionError.None -> {
                    exp(Skill.Runecrafting, experience)
                    set("i_know_a_shortcut_task", true)
                    if (follower?.id == "abyssal_titan_familiar" && beastOfBurden.contains("pure_essence")) {
                        set("abyssal_valet_task", true)
                    }
                    anim("bind_runes")
                    gfx("bind_runes")
                    sound("bind_runes")
                    message("You bind the temple's power into runes.", ChatType.Filter)
                    if (usedArdougneCloak) {
                        message("Your Ardougne cloak seems to shimmer with power.", ChatType.Filter)
                    }
                }
                else -> logger.warn { "Error binding runes $this ${levels.get(Skill.Runecrafting)} $experience" }
            }
        }

        itemOnObjectOperate("*_talisman", "ourania_altar") {
            message("Your talisman has no effect on the altar.")
        }
    }
}

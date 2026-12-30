package content.skill.thieving

import content.achievement.ardougneCloakChances
import content.entity.combat.underAttack
import content.skill.summoning.familiarBoost
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.toIntRange
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnObjectInteract
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

class Stalls(val drops: DropTables) : Script {

    init {
        objectOperate("Steal-from", "*_stall") { stealFromStall(it) }
        objectOperate("Steal from", "*_stall") { stealFromStall(it) }
    }

    private suspend fun Player.stealFromStall(interaction: PlayerOnObjectInteract) {
        val target = interaction.target
        if (underAttack) {
            message("You can't do this while you're in combat.")
            return
        }
        if (equipped(EquipSlot.Weapon).id.endsWith("_greegree")) {
            message("You wouldn't like to blow your cover by getting caught stealing.")
            return
        }
        val def = target.def(this)
        val level: Int = def.getOrNull("level") ?: return
        if (!has(Skill.Thieving, level, " to steal from this stall")) {
            return
        }
        if (inventory.isFull()) {
            inventoryFull()
            return
        }
        if (target.tile in Areas["ardougne"]) {
            set("yoink_task", true)
        }
        start("thieving", 2)
        set("stall_level", level)
        anim("take")
        delay(2)
        val chance: String? = def.getOrNull("chance")
        if (chance != null) {
            val range = ardougneCloakChances(chance.toIntRange(inclusive = true), level = 1)
            if (!Level.success(levels.get(Skill.Thieving) + familiarBoost(Skill.Thieving), range)) {
                message("You attempt to steal from the stall but you miss your chance...")
                return
            }
        }
        if (!hasClock("${target.id}_thief")) {
            start("${target.id}_thief", TimeUnit.MINUTES.toTicks(random.nextInt(20, 30)))
        }
        val table = drops.get("${target.id}_drop_table")
        if (table != null) {
            val drops = table.roll().map { it.toItem() }
            inventory.transaction {
                for (item in drops) {
                    add(item.id, item.amount)
                }
            }
            when (inventory.transaction.error) {
                is TransactionError.Full -> {
                    inventoryFull()
                    return
                }
                TransactionError.None -> for (item in drops) {
                    Stole.stole(this, target, item)
                    if (target.id == "fish_stall" && item.id != "raw_lobster") {
                        set("grand_theft_fish_task", true)
                    }
                }
                else -> {}
            }
        }
        val exp: Double = def.getOrNull("exp") ?: return
        exp(Skill.Thieving, exp)
        val restock: Int = def.getOrNull("restock") ?: return
        target.replace(target.def["empty", "${target.id}_empty"], ticks = restock)
    }
}

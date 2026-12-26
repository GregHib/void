package content.skill.runecrafting

import com.github.michaelbull.logging.InlineLogger
import content.achievement.taskRewardWorn
import net.pearx.kasechange.toSentenceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.chat.toInt
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.*
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random
import kotlin.math.min

class Runecrafting : Script {

    val logger = InlineLogger()

    init {
        itemOnObjectOperate("*_essence", "*_altar") { (target) ->
            val id = target.id.replace("_altar", "_rune")
            bindRunes(this, id)
        }

        objectOperate("Craft-rune", "*_altar") { (target) ->
            val id = target.id.replace("_altar", "_rune")
            bindRunes(this, id)
        }

        itemOnObjectOperate("*_rune", "*_altar") { (target, item) ->
            val element = item.id.removeSuffix("_rune")
            val combo = Rows.getOrNull("combination_runes.${target.id}")
            val combination = combo?.itemOrNull(item.id)?.removeSuffix("_rune")
            if (combo == null || combination == null || !World.members) {
                noInterest()
                return@itemOnObjectOperate
            }
            if (!carriesItem("pure_essence")) {
                message("You need pure essence to bind $combination runes.")
                return@itemOnObjectOperate
            }
            if (!carriesItem("${element}_talisman") && !hasClock("magic_imbue")) {
                message("You need a $element talisman to bind $combination runes.")
                return@itemOnObjectOperate
            }
            val level = Tables.int("runes.${item.id}.level")
            if (!has(Skill.Runecrafting, level, message = false)) {
                message("You need a Runecrafting level of $level to bind $combination runes.")
                return@itemOnObjectOperate
            }
            val count = min(inventory.count("pure_essence"), inventory.count(item.id))
            val bindingNecklace = equipped(EquipSlot.Amulet).id == "binding_necklace" && equipment.charges(this, EquipSlot.Amulet.index) > 0
            val successes = if (bindingNecklace) count else (0 until count).sumOf { random.nextBoolean().toInt() }
            inventory.transaction {
                if (!hasClock("magic_imbue")) {
                    remove("${element}_talisman")
                }
                remove("pure_essence", count)
                remove("${element}_rune", count)
                if (successes > 0) {
                    add("${combination}_rune", successes)
                }
            }
            start("movement_delay", 3)
            when (inventory.transaction.error) {
                is TransactionError.Deficient, is TransactionError.Invalid -> {
                    message("You need pure essence to bind $combination runes.")
                }
                TransactionError.None -> {
                    exp(Skill.Runecrafting, (combo.int("${item.id}_xp") / 10.0) * successes)
                    if (bindingNecklace && equipment.discharge(this, EquipSlot.Amulet.index)) {
                        val charge = equipment.charges(this, EquipSlot.Amulet.index)
                        if (charge > 0) {
                            message("You have $charge ${"charge".plural(charge)} left before your Binding necklace disintegrates.")
                        }
                    }
                    anim("bind_runes")
                    gfx("bind_runes")
                    sound("bind_runes")
                    if (successes != count) {
                        message("You partially succeed to bind the temple's power into $combination runes.", ChatType.Filter)
                    } else {
                        message("You bind the temple's power into $combination runes.", ChatType.Filter)
                    }
                }
                else -> logger.warn { "Error binding runes $this ${item.id} ${levels.get(Skill.Runecrafting)}" }
            }
        }
    }

    fun bindRunes(player: Player, id: String) {
        val rune = Rows.getOrNull("runes.$id") ?: return
        val level = rune.int("level")
        if (!player.has(Skill.Runecrafting, level, message = true)) {
            return
        }
        player.softTimers.start("runecrafting")
        val pure = rune.bool("pure_essence") || !player.inventory.contains("rune_essence")
        val essenceId = if (pure) "pure_essence" else "rune_essence"
        val essence = player.inventory.count(essenceId)
        val count = multiplier(player, rune.intListOrNull("multipliers"))
        val extra = extraRunes(player, id, essence)
        player.inventory.transaction {
            remove(essenceId, essence)
            add(id, essence * count + extra)
        }
        player.start("movement_delay", 3)
        when (player.inventory.transaction.error) {
            is TransactionError.Deficient, is TransactionError.Invalid -> {
                player.message("You don't have any rune essences to bind.")
            }
            TransactionError.None -> {
                player.exp(Skill.Runecrafting, (rune.int("xp") / 10.0) * essence)
                player.anim("bind_runes")
                player.gfx("bind_runes")
                player.sound("bind_runes")
                player.message("You bind the temple's power into ${id.toSentenceCase().plural()}.", ChatType.Filter)
                if (extra > 0) {
                    player.message("Your explorer's ring sparkles to life and creates some extra runes.", ChatType.Filter) // TODO proper message
                }
                completeTasks(player, id, essence * count)
            }
            else -> logger.warn { "Error binding runes $player $id ${player.levels.get(Skill.Runecrafting)} $essence" }
        }
        player.softTimers.stop("runecrafting")
    }

    /**
     * One in ten essence makes another elemental rune when wearing the second explorer's ring or better
     */
    private fun extraRunes(player: Player, rune: String, essence: Int): Int {
        if (rune !in ELEMENTAL_RUNES || player.taskRewardWorn("explorers_ring", EquipSlot.Ring) < 2) {
            return 0
        }
        return (0 until essence).count { random.nextInt(10) == 0 }
    }

    private fun completeTasks(player: Player, rune: String, amount: Int) {
        when (rune) {
            "water_rune" if amount >= 100 -> player["not_waving_but_drowning_task"] = true
            "earth_rune" if amount >= 100 -> player["a_ton_of_earth_task"] = true
            "mind_rune" if amount >= 140 -> player["mass_production_task"] = true
            "astral_rune" if amount >= 56 -> player["astronomical_task"] = true
            "nature_rune" -> {
                player["at_one_with_nature_task"] = true
                if (amount >= 56) {
                    player["at_one_plus_fifty_five_with_nature_task"] = true
                }
            }
        }
    }

    private fun multiplier(player: Player, list: List<Int>?): Int {
        val sorted = list?.withIndex()?.sortedByDescending { it.index } ?: return 1
        var multiplier = 1
        val rc = player.levels.get(Skill.Runecrafting)
        for ((index, level) in sorted) {
            if (rc >= level) {
                multiplier = index + 1
                break
            }
        }
        return multiplier
    }

    private companion object {
        val ELEMENTAL_RUNES = setOf("air_rune", "water_rune", "earth_rune", "fire_rune")
    }
}

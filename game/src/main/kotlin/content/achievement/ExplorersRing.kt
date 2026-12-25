package content.achievement

import content.entity.player.dialogue.type.choice
import content.entity.player.effect.energy.MAX_RUN_ENERGY
import content.entity.player.effect.energy.runEnergy
import content.skill.magic.book.modern.Alchemy
import content.skill.smithing.SuperheatItem
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.InterfaceOption
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.inv.discharge
import world.gregs.voidps.engine.inv.sendInventory
import java.util.concurrent.TimeUnit

/**
 * Source: "Explorer's ring 1" to "Explorer's ring 4" pages of the RuneScape Wiki, January 2011
 */
class ExplorersRing : Script {

    init {
        playerSpawn {
            val lastUse: Long = this["explorers_ring_last_use"] ?: return@playerSpawn
            if (lastUse != -1L && lastUse != TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis())) {
                this["explorers_ring_charges"] = when {
                    hasTaskReward("lumbridge_draynor_medium") -> 3
                    hasTaskReward("lumbridge_draynor_easy") -> 2
                    else -> 1
                }
            }
        }

        itemOption("Run-replenish", "explorers_ring_*", "*") {
            if (inventories.inventory(it.inventory).discharge(this, it.slot)) {
                anim("run_replenish")
                gfx("run_replenish")
                runEnergy += MAX_RUN_ENERGY / 2
                set("explorers_ring_last_use", TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis()))
                message("You feel refreshed as the ring revitalises you and a charge is used up.")
            }
        }

        itemOption("Cabbage-port", "explorers_ring_#", "*") {
            Teleport.teleport(this, "cabbage_field_teleport", "explorers_ring")
        }

        spells()
    }

    private fun spells() {
        itemOption("Low-alchemy", "explorers_ring_#", "*") {
            openSelection("low_level_alchemy")
        }

        itemOption("Low-Alchemy", "explorers_ring_4", "*") {
            openSelection("low_level_alchemy")
        }

        itemOption("High-Alchemy", "explorers_ring_4", "*") {
            openSelection("high_level_alchemy")
        }

        itemOption("Superheat", "explorers_ring_4", "*") {
            openSelection("superheat_item")
        }

        itemOption("Alchemy-or-superheat", "explorers_ring_4") {
            choice {
                option("Low-alchemy") {
                    openSelection("low_level_alchemy")
                }
                option("High-alchemy") {
                    openSelection("high_level_alchemy")
                }
                option("Superheat") {
                    openSelection("superheat_item")
                }
            }
        }

        interfaceOption("Select", "item_select:items", ::cast)
    }

    private fun Player.openSelection(spell: String) {
        set("explorers_ring_spell", spell)
        if (!open("item_select")) {
            return
        }
        interfaces.sendText("item_select", "title", TITLES.getValue(spell))
        interfaceOptions.send("item_select", "items")
        interfaceOptions.unlockAll("item_select", "items", 0 until 28)
        sendInventory("inventory")
    }

    /**
     * Free casts of an explorer's ring, 30 low alchemy, 15 high alchemy and 27 superheat a day
     */
    private suspend fun cast(player: Player, interact: InterfaceOption) {
        val spell = player["explorers_ring_spell", ""]
        val limit = LIMITS[spell] ?: return
        if (interact.item.isEmpty() || !player.has(Skill.Magic, LEVELS.getValue(spell), message = true)) {
            return
        }
        if (player.dailyPerkUsed("explorers_ring_$spell") >= limit) {
            player.message("You have used up all your ${TITLES.getValue(spell).lowercase()} charges for today.") // TODO proper message
            return
        }
        val cast = if (spell == "superheat_item") SuperheatItem.superheat(player, interact.item, free = true) else Alchemy.cast(player, spell, interact.item, free = true)
        if (cast) {
            player.useDailyPerk("explorers_ring_$spell", limit)
        }
    }

    private companion object {
        val TITLES = mapOf("low_level_alchemy" to "Low-alchemy", "high_level_alchemy" to "High-alchemy", "superheat_item" to "Superheat")
        val LIMITS = mapOf("low_level_alchemy" to 30, "high_level_alchemy" to 15, "superheat_item" to 27)
        val LEVELS = mapOf("low_level_alchemy" to 21, "high_level_alchemy" to 55, "superheat_item" to 43)
    }
}

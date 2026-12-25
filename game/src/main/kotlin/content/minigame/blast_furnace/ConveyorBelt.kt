package content.minigame.blast_furnace

import content.entity.player.dialogue.type.choice
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile

/**
 * Carries ore into the furnace while someone pedals. Each load is an npc, and is kept in
 * "blast_furnace_belt_" variables until it falls in so that it isn't lost when its owner logs out.
 */
class ConveyorBelt : Script {

    init {
        objectOperate("Put-ore-on", "blast_furnace_conveyor_belt") {
            if (!allowed()) {
                return@objectOperate
            }
            choice("Really place all your ore on the belt?") {
                option("Yes.") {
                    putOre(ores())
                }
                option("No.")
            }
        }

        itemOnObjectOperate("*_ore,coal", "blast_furnace_conveyor_belt") { (_, item) ->
            if (allowed()) {
                putOre(ores().filter { it.rowId == item.id })
            }
        }

        playerSpawn {
            for (ore in ores()) {
                val amount = onBelt(this, ore.rowId)
                if (amount > 0) {
                    load(this, ore, amount)
                }
            }
        }

        playerDespawn {
            for (npc in NPCs.at(start.regionLevel)) {
                if (npc["blast_furnace_owner", ""] == accountName) {
                    NPCs.remove(npc)
                }
            }
        }

        npcTimerStart("blast_furnace_ore") { 1 }

        npcTimerTick("blast_furnace_ore") {
            // An npc added on the tick its owner disconnects isn't found by playerDespawn
            if (owner(this) == null) {
                NPCs.remove(this)
                return@npcTimerTick Timer.CANCEL
            }
            if (tile != end) {
                if (BlastFurnace.foreman()?.get("blast_furnace_belt_moving", false) == true) {
                    tele(tile.addY(-1), clearMode = false)
                }
                return@npcTimerTick Timer.CONTINUE
            }
            if (!get("blast_furnace_falling", false)) {
                set("blast_furnace_falling", true)
                anim("blast_furnace_ore_fall")
                return@npcTimerTick Timer.CONTINUE
            }
            fallIn(this)
            Timer.CANCEL
        }
    }

    private fun ores() = Tables.get("blast_furnace_ores").rows()

    private fun onBelt(player: Player, ore: String): Int = player["blast_furnace_belt_$ore", 0]

    private fun Player.allowed(): Boolean {
        // https://runescape.wiki/w/Blast_Furnace?oldid=4005632 - boosts don't get you out of paying
        if (levels.getMax(Skill.Smithing) >= 60 || hasClock("blast_furnace_paid")) {
            return true
        }
        message("You need to pay the foreman to use the furnace as you don't have level 60 Smithing.") // TODO proper message
        return false
    }

    private fun Player.putOre(ores: List<RowDefinition>) {
        val carried = ores.filter { inventory.contains(it.rowId) }
        if (carried.isEmpty()) {
            message("You don't have any ore to put on the conveyor belt.") // TODO proper message
            return
        }
        var placed = false
        var problem: String? = null
        for (ore in carried) {
            val bars = ore.itemList("bars")
            if (bars.isNotEmpty() && !has(Skill.Smithing, Tables.int("bars.${bars.last()}.level"), message = true)) {
                continue
            }
            if (bars.isNotEmpty() && bars.all { get("blast_furnace_$it", 0) >= 28 }) {
                problem = "You should collect your bars before making any more."
                continue
            }
            val amount = space(this, ore.rowId).coerceAtMost(inventory.count(ore.rowId))
            if (amount <= 0) {
                // https://runescape.wiki/w/Blast_Furnace?oldid=4005632#Bar_Dispenser
                problem = if (ore.rowId == "coal") {
                    "The furnace can't take any more coal." // TODO proper message
                } else {
                    "You should check and see if the other bars have smelted before adding more."
                }
                continue
            }
            if (!inventory.remove(ore.rowId, amount)) {
                continue
            }
            inc("blast_furnace_belt_${ore.rowId}", amount)
            load(this, ore, amount)
            placed = true
        }
        if (problem != null) {
            message(problem)
        } else if (placed) {
            message("All your ore goes onto the conveyor belt.", ChatType.Filter)
        }
    }

    /**
     * Holds up to 201 coal and enough ore for 28 bars, with tin counted apart from the rest as bronze needs both.
     * https://web.archive.org/web/20110925152744/http://www.tip.it/runescape/?page=blast_furnace.htm
     */
    private fun space(player: Player, ore: String): Int {
        if (ore == "coal" || ore == "tin_ore") {
            return (if (ore == "coal") 201 else 28) - player["blast_furnace_$ore", 0] - onBelt(player, ore)
        }
        return 28 - ores().filter { it.rowId != "coal" && it.rowId != "tin_ore" }.sumOf { player["blast_furnace_${it.rowId}", 0] + onBelt(player, it.rowId) }
    }

    private fun load(player: Player, ore: RowDefinition, amount: Int) {
        val npc = NPCs.add(ore.npc("npc"), start)
        npc.mode = PauseMode
        npc["blast_furnace_owner"] = player.accountName
        npc["blast_furnace_ore"] = ore.rowId
        npc["blast_furnace_amount"] = amount
        npc.softTimers.start("blast_furnace_ore")
    }

    private fun owner(npc: NPC): Player? = Players.firstOrNull { it.accountName == npc["blast_furnace_owner", ""] }

    private fun fallIn(npc: NPC) {
        NPCs.remove(npc)
        val player = owner(npc) ?: return
        val ore: String = npc["blast_furnace_ore"] ?: return
        val amount = npc["blast_furnace_amount", 0].coerceAtMost(onBelt(player, ore))
        if (amount <= 0) {
            return
        }
        player.dec("blast_furnace_belt_$ore", amount)
        player.inc("blast_furnace_$ore", amount)
        player.start("blast_furnace_melt", 2)
        player.sound("blast_furnace_ore_in_furnace")
        BlastFurnace.updateCoalRequired(player)
    }

    private val start = Tile(1942, 4966)
    private val end = Tile(1942, 4963)
}

package content.minigame.barrows

import content.entity.combat.hit.directHit
import content.entity.player.inv.item.addOrDrop
import content.entity.player.logEvent
import content.entity.player.stat.KillTracker
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.shakeCamera
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.drop.ItemDrop
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.random
import kotlin.random.nextInt

class BarrowsChest(val drops: DropTables) : Script {
    init {
        objectOperate("Open", "barrows_chest_closed") {
            set("barrows_chest_open", true)
            val brother = get("barrows_selected_brother", "dharok")
            if (!get("${brother}_killed", false) && !contains("${brother}_spawn")) {
                var tile = Areas["barrows_chest"].random()
                if (tile == this.tile) {
                    tile = tile.addX(1)
                }
                BarrowsCrypts.spawnBrother(this, brother, tile)
                return@objectOperate
            }
        }

        objectOperate("Close", "barrows_chest_open") {
            set("barrows_chest_open", false)
        }

        objectOperate("Search", "barrows_chest_open") {
            if (!interfaces.contains("barrows_overlay") || get("barrows_looted", false)) {
                message("The chest is empty.")
                return@objectOperate
            }
            KillTracker.count(this, "barrows_chests", "Your Barrows chest count is")
            val kills = get("barrows_kills", 0).coerceAtMost(6)
            if (kills == 6) {
                KillTracker.stop(this, "barrows_brothers_timer")
            }
            val drops = reward(this)
            AuditLog.event(this, "barrows_chest", *drops.toTypedArray())
            var value = 0
            for (drop in drops) {
                value += drop.def.cost
                addOrDrop(drop.id, drop.amount)
            }
            if (Settings["world.additional.messages", false]) {
                message("<blue>Your chest is worth around ${value.toDigitGroupString()} coins.")
            }
            reset(this)
            softTimers.start("barrows_cave_shake")
            set("barrows_looted", true)
        }

        timerStart("barrows_cave_shake") {
            shakeCamera(type = 0, intensity = 5)
            message("The cave begins to collapse!")
            9
        }

        timerTick("barrows_cave_shake") {
            gfx("falling_rocks")
            say("Ouch!")
            directHit(random.nextInt(30..50))
            message("Some rocks fall from the ceiling and hit you.")
            Timer.CONTINUE
        }

        timerStop("barrows_cave_shake") {
            clearCamera()
        }

        entered("barrows_tunnels") {
            if (get("barrows_looted", false)) {
                softTimers.restart("barrows_cave_shake")
            }
        }

        exited("barrows_tunnels") {
            softTimers.stop("barrows_cave_shake")
            set("barrows_chest_open", false)
        }
    }

    private fun reward(player: Player): List<Item> {
        val multiplier = Settings["world.itemDropRate", 1.0]
        // This is based off of the osrs algorithm which differs from rs2, but the original alg isn't known
        // https://oldschool.runescape.wiki/w/Chest_(Barrows)#Reward_mechanics
        val runes = drops.getValue("barrows_chest_runes")
        val kills = player["barrows_kills", 0].coerceAtMost(6)
        val levels = player["barrows_kill_levels", 0].coerceAtMost(1012)
        val armour = mutableListOf<ItemDrop>()
        val items = mutableListOf<ItemDrop>()
        repeat(kills + 1) {
            val piece = rollArmour(player, kills, armour, multiplier)
            if (piece != null) {
                armour.add(piece)
            } else if (levels > 0) {
                runes.roll(maximumRoll = levels, list = items, player = player, multiplier = multiplier)
            }
        }
        for (piece in armour) {
            val def = ItemDefinitions.get(piece.id)
            player.logEvent("I found ${def.name}.", "While plundering the Barrows, I looted ${def.name}")
        }
        return (armour + items).map { it.toItem() }
    }

    /**
     * Roll for one of the killed brothers' pieces, the same piece can't be [found] twice in a chest
     */
    private fun rollArmour(player: Player, kills: Int, found: List<ItemDrop>, multiplier: Double): ItemDrop? {
        val armour = drops.getValue("barrows_chest_armour")
        val pieces = armour.drops.filter { it !in found && it.predicate?.invoke(player) != false }
        if (pieces.isEmpty()) {
            return null
        }
        // The chance is for any piece, so it's split evenly between them
        val maximum = (450 - 58 * kills) * pieces.size
        return armour.copy(drops = pieces).roll(maximumRoll = maximum, multiplier = multiplier).firstOrNull()
    }

    private fun reset(player: Player) {
        player.close("barrows_overlay")
        player.clear("barrows_kill_levels")
        player.clear("barrows_killed_monsters")
        player.clear("barrows_kills")
        for (row in Tables.get("barrows_brothers").rows()) {
            player.clear("${row.rowId}_killed")
        }
    }
}

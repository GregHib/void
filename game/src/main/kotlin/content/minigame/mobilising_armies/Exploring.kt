package content.minigame.mobilising_armies

import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.battleMessage
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * The Explore command: the squad wanders the island until it is given another order and now and then something
 * happens to it, good ("POS:") or bad ("NEG:"), or it finds an item its commander is given after the battle.
 * The numbers are in the mobilising_armies_explore tables.
 */
internal object Exploring {

    /**
     * Sends [squad] off exploring
     */
    fun start(game: NPC, squad: NPC) {
        squad.clear("mobilising_armies_target")
        squad["mobilising_armies_explore_roll"] = game["mobilising_armies_ticks", 0] + Tables.int("mobilising_armies_battle.explore_ticks.amount")
        // The Squad Commands tab shows values 1 and 2 as "Exploring" (clientscript 2628)
        Squads.order(squad, "explore", 1)
        wander(game, squad)
    }

    /**
     * Keeps an exploring [squad] wandering and rolls for a find when one is due
     */
    fun tick(game: NPC, squad: NPC, ticks: Int) {
        if (squad.mode == EmptyMode) {
            wander(game, squad)
        }
        if (ticks < squad["mobilising_armies_explore_roll", 0]) {
            return
        }
        squad["mobilising_armies_explore_roll"] = ticks + Tables.int("mobilising_armies_battle.explore_ticks.amount")
        if (random.nextInt(100) < Tables.int("mobilising_armies_battle.explore_chance.amount")) {
            find(game, squad)
        }
    }

    private fun wander(game: NPC, squad: NPC) {
        val reach = Tables.int("mobilising_armies_battle.explore_wander.amount")
        // Kept off the island's edge, which is all sea
        val x = (squad.tile.x - game.tile.x + random.nextInt(-reach, reach + 1)).coerceIn(EDGE, 63 - EDGE)
        val y = (squad.tile.y - game.tile.y + random.nextInt(-reach, reach + 1)).coerceIn(EDGE, 63 - EDGE)
        squad.walkTo(Tile(game.tile.x + x, game.tile.y + y, squad.tile.level))
    }

    private fun find(game: NPC, squad: NPC) {
        val finds = Tables.get("mobilising_armies_explore").rows()
        var roll = random.nextInt(finds.sumOf { it.int("weight") })
        val find = finds.first {
            roll -= it.int("weight")
            roll < 0
        }
        val commander = MobilisingArmiesGame.commander(game, squad["mobilising_armies_team", ""])
        if (find.rowId == "item") {
            // An army without a commander has nobody to keep what is found
            commander ?: return
            val row = Rows.get("mobilising_armies_squads.${squad["mobilising_armies_type", "dwarf_light"]}")
            val loot = Rows.get("mobilising_armies_explore_loot.${row.string("race")}")
            val index = random.nextInt(loot.stringList("items").size)
            val item = loot.stringList("items")[index]
            val amount = random.nextInt(1, loot.intList("amounts")[index] + 1)
            val found: MutableMap<String, Int> = commander.getOrPut("mobilising_armies_loot") { mutableMapOf() }
            found[item] = (found[item] ?: 0) + amount
            // Footage, August 2010: the line has no verb
            commander.battleMessage("${Squads.name(squad)} the following while exploring: ${ItemDefinitions.get(item).name} !")
            return
        }
        val max = Rows.get("mobilising_armies_squads.${squad["mobilising_armies_type", "dwarf_light"]}").int("life_points")
        // TODO estimate: bad food can't finish a squad off
        squad["mobilising_armies_life_points"] = (squad["mobilising_armies_life_points", 0] + find.int("life_points")).coerceIn(1, max)
        squad["mobilising_armies_combat_change"] = squad["mobilising_armies_combat_change", 0] + find.int("combat")
        squad["mobilising_armies_discipline_change"] = squad["mobilising_armies_discipline_change", 0] + find.int("discipline")
        commander?.battleMessage("${if (find.bool("good")) "POS" else "NEG"}: ${Squads.name(squad)} ${find.string("message")}")
    }

    private const val EDGE = 6
}

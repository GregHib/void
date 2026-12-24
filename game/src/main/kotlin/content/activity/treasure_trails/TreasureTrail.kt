package content.activity.treasure_trails

import content.area.wilderness.inWilderness
import content.entity.player.bank.bank
import content.entity.player.dialogue.type.item
import world.gregs.voidps.engine.client.clearHint
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.event.wildcardEquals
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.map.collision.blocked
import world.gregs.voidps.network.login.protocol.encode.HintType
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Progress along a treasure trail; every step is its own scroll so the item held is the step a player is on.
 * https://runescape.wiki/w/Treasure_Trails
 */
class TreasureTrail(private val drops: DropTables) {

    private val items = listOf("clue_scroll_*", "*scroll_box_*", "casket_easy*", "casket_medium*", "casket_hard*", "*casket_elite")

    /**
     * The step of a carried clue scroll which meets [condition]
     */
    fun step(player: Player, condition: (RowDefinition) -> Boolean): RowDefinition? {
        for (item in player.inventory.items) {
            if (!item.id.startsWith("clue_scroll_")) {
                continue
            }
            val row = Rows.getOrNull("clue_steps.${item.id}") ?: continue
            if (condition(row)) {
                return row
            }
        }
        return null
    }

    fun onTrail(player: Player): Boolean = (player.inventory.items + player.bank.items).any { item -> items.any { wildcardEquals(it, item.id) } }

    /**
     * Replace the solved [scroll] with what comes next: the reward casket once the trail is over, otherwise
     * the next clue, inside a scroll box unless it was handed over by [giver].
     */
    suspend fun complete(player: Player, scroll: String, giver: String? = null) {
        val tier = tier(scroll)
        val seal = if (tier == "elite") obstacle(player).takeIf { it != WIZARD } else null
        val prefix = if (seal != null) "puzzle_" else ""
        val left = stepsLeft(player, tier, scroll) - 1
        val finished = left <= 0
        val next = when {
            finished -> "${prefix}casket_$tier"
            giver != null -> nextClue(player, tier, scroll)
            else -> "${prefix}scroll_box_$tier"
        }
        if (!player.inventory.replace(scroll, next)) {
            return
        }
        reset(player, tier)
        if (!finished) {
            player["${tier}_clue_steps_left"] = left
            // Scroll boxes don't have a clue until they're opened
            if (giver != null) {
                player["clue_trail_scroll"] = next
            }
        }
        if (seal != null) {
            player["elite_clue_obstacle"] = seal
        }
        player.item(
            next,
            when {
                finished -> "You've found a casket!"
                giver != null -> "$giver has given you another clue scroll!"
                else -> "You've found a scroll box!"
            },
        )
    }

    fun nextClue(player: Player, tier: String, previous: String = ""): String {
        val table = drops.getValue("${tier}_clue_steps")
        var clue: String
        do {
            clue = table.roll(player = player).first().id
        } while (clue == previous)
        return clue
    }

    fun tier(item: String): String = Tables.get("clue_tiers").rows().first { item.contains(it.rowId) }.rowId

    /**
     * Forget everything about the current trail, for when a clue is solved
     */
    fun reset(player: Player, tier: String) {
        player.clear("${tier}_clue_steps_left")
        player.clear("clue_trail_scroll")
        player.clear("clue_trail_dropped")
        if (player.contains("elite_clue_spot")) {
            player.clear("elite_clue_spot")
            player.clearHint(HintType.TILE)
        }
        player.clear("clue_guardian_defeated")
        player.clear("clue_guardian_index")
        player.clear("elite_clue_obstacle")
        player.clear("puzzle_box_tiles")
        player.clear("puzzle_box_solved")
    }

    /**
     * The clue solved by digging where [player] is stood
     */
    fun buried(player: Player): String? = step(player) { step ->
        when (step.string("type")) {
            "map", "dig", "coordinate" -> step.tileList("tiles").any { player.tile.within(it, step.int("radius")) }
            "scan", "compass" -> player.tile == spot(player, step.rowId)
            else -> false
        }
    }?.rowId

    /**
     * Coordinates of hard clues always have a wizard guarding them, elite clues only when it's their [obstacle].
     */
    fun unguarded(player: Player, clue: String): Boolean {
        val tier = tier(clue)
        val guarded = when (tier) {
            "hard" -> Tables.string("clue_steps.$clue.type") == "coordinate"
            "elite" -> obstacle(player) == WIZARD
            else -> false
        }
        if (!guarded) {
            return true
        }
        val wizard = wizard(player, tier)
        val god = wizard.substringBefore("_").replaceFirstChar { it.uppercase() }
        return !guarded(player, clue, wizard, "For $god!")
    }

    /**
     * Make sure the guardian of [clue] has been defeated, sending [id] after the player if not.
     */
    fun guarded(player: Player, clue: String, id: String, shout: String): Boolean {
        if (player["clue_guardian_defeated", ""] == clue) {
            return false
        }
        val index: Int = player["clue_guardian_index", -1]
        val current = NPCs.indexed(index)
        if (current != null && current.owner == player && current.id == id && current["clue", ""] == clue) {
            current.interactPlayer(player, "Attack")
            return true
        }
        val guardian = spawn(player, id)
        guardian["clue"] = clue
        player["clue_guardian_index"] = guardian.index
        guardian.say(shout)
        guardian.interactPlayer(player, "Attack")
        return true
    }

    fun spawn(player: Player, id: String, ticks: Int = GUARDIAN_TICKS): NPC {
        // Never the far side of a wall or fence, where the player couldn't get to them
        val direction = Direction.all.filterNot { player.blocked(player.tile, it) }.randomOrNull(random) ?: Direction.NONE
        val npc = NPCs.add(id, player.tile.add(direction), ticks = ticks, owner = player)
        npc.gfx("random_event_puff")
        return npc
    }

    /**
     * Where an elite [clue] leads, picked the first time it's needed or when the last was for a clue since lost
     */
    fun spot(player: Player, clue: String): Tile {
        val spots = EnumDefinitions.get(Tables.string("elite_clues.$clue.spots")).map!!.values.map { tile(it as Int) }
        val current: Int? = player["elite_clue_spot"]
        if (current != null && Tile(current) in spots) {
            return Tile(current)
        }
        val spot = spots.random(random)
        player["elite_clue_spot"] = spot.id
        return spot
    }

    private fun tile(packed: Int) = Tile(packed shr 14 and 0x3fff, packed and 0x3fff, packed shr 28)

    /**
     * Every elite clue has one of a puzzle box, celtic knot or wizard to get past; how common each is isn't documented.
     */
    private fun obstacle(player: Player): String = player.getOrPut("elite_clue_obstacle") { (SEALS + WIZARD).random(random) }

    /**
     * The puzzle keeping an elite scroll box or casket shut
     */
    fun seal(player: Player): String {
        if (player["elite_clue_obstacle", ""] !in SEALS) {
            player["elite_clue_obstacle"] = SEALS.random(random)
        }
        return player["elite_clue_obstacle", ""]
    }

    fun unseal(player: Player) {
        player.clear("elite_clue_obstacle")
        for (type in listOf("scroll_box_elite", "casket_elite")) {
            if (player.inventory.replace("puzzle_$type", type)) {
                return
            }
        }
    }

    fun wizard(player: Player, tier: String): String = when {
        tier == "elite" && player.inWilderness -> "guthix_wizard_level_110"
        tier == "elite" -> "guthix_wizard_level_125"
        player.inWilderness -> "zamorak_wizard"
        else -> "saradomin_wizard"
    }

    /**
     * Steps left with [scroll], ignoring any left over from a trail which was lost
     */
    private fun stepsLeft(player: Player, tier: String, scroll: String): Int {
        val left: Int? = player["${tier}_clue_steps_left"]
        if (left != null && player["clue_trail_scroll", ""] == scroll && !player.contains("clue_trail_dropped")) {
            return left
        }
        return Tables.intRange("clue_tiers.$tier.length").random(random)
    }

    private companion object {
        private const val WIZARD = "wizard"
        private val SEALS = listOf("puzzle_box", "celtic_knot")
        private const val GUARDIAN_TICKS = 500
    }
}

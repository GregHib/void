package content.activity.treasure_trails

import content.area.wilderness.inWilderness
import content.entity.player.bank.bank
import content.entity.player.dialogue.type.item
import world.gregs.voidps.engine.client.clearHint
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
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
import world.gregs.voidps.network.login.protocol.encode.HintType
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
     * the next clue, inside a scroll box unless it was handed over in person.
     */
    suspend fun complete(player: Player, scroll: String, direct: Boolean = false) {
        val tier = tier(scroll)
        val left = stepsLeft(player, tier) - 1
        val finished = left <= 0
        val next = when {
            finished -> container("casket", tier)
            direct -> nextClue(player, tier, scroll)
            else -> container("scroll_box", tier)
        }
        if (!player.inventory.replace(scroll, next)) {
            return
        }
        reset(player, tier)
        if (!finished) {
            player["${tier}_clue_steps_left"] = left
        }
        player.item(next, if (finished) "You've found a casket!" else "You've found another clue!")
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
     * Forget everything about the current trail, for when it's finished or its clue is destroyed
     */
    fun reset(player: Player, tier: String) {
        player.clear("${tier}_clue_steps_left")
        if (player.contains("elite_clue_spot")) {
            player.clear("elite_clue_spot")
            player.clearHint(HintType.TILE)
        }
        player.clear("clue_guardian_defeated")
        player.clear("clue_guardian_index")
        player.clear("elite_clue_seal")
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
     * Coordinates of hard clues always have a wizard guarding them, elite clues only sometimes; how often isn't documented.
     */
    fun unguarded(player: Player, clue: String): Boolean {
        val tier = tier(clue)
        val guarded = when (tier) {
            "hard" -> Tables.string("clue_steps.$clue.type") == "coordinate"
            "elite" -> player.contains("clue_guardian_index") || random.nextBoolean()
            else -> false
        }
        if (!guarded) {
            return true
        }
        val wizard = wizard(player, tier)
        val god = wizard.substringBefore("_").replaceFirstChar { it.uppercase() }
        return !guarded(player, wizard, "For $god!")
    }

    /**
     * Make sure the guardian of a clue has been defeated, sending [id] after the player if not.
     */
    fun guarded(player: Player, id: String, shout: String): Boolean {
        if (player["clue_guardian_defeated", false]) {
            return false
        }
        val index: Int = player["clue_guardian_index", -1]
        val current = NPCs.indexed(index)
        if (current != null && current.owner == player && current.id == id) {
            player.message("You must defeat the ${current.def.name} first.") // TODO proper message
            current.interactPlayer(player, "Attack")
            return true
        }
        val guardian = spawn(player, id)
        player["clue_guardian_index"] = guardian.index
        guardian.say(shout)
        guardian.interactPlayer(player, "Attack")
        return true
    }

    fun spawn(player: Player, id: String, ticks: Int = GUARDIAN_TICKS): NPC {
        val npc = NPCs.addRandom(id, player.tile.toCuboid(1), ticks = ticks, owner = player) ?: NPCs.add(id, player.tile, ticks = ticks, owner = player)
        npc.gfx("random_event_puff")
        return npc
    }

    /**
     * Where an elite [clue] leads, picked the first time it's needed
     */
    fun spot(player: Player, clue: String): Tile {
        val current: Int? = player["elite_clue_spot"]
        if (current != null) {
            return Tile(current)
        }
        val unreachable = Tables.tileListOrNull("elite_clues.$clue.unreachable") ?: emptyList()
        val spots = EnumDefinitions.get(Tables.string("elite_clues.$clue.spots")).map!!.values
        val spot = spots.map { tile(it as Int) }.filter { it !in unreachable }.random(random)
        player["elite_clue_spot"] = spot.id
        return spot
    }

    private fun tile(packed: Int) = Tile(packed shr 14 and 0x3fff, packed and 0x3fff, packed shr 28)

    /**
     * The puzzle keeping an elite scroll box or casket shut, half of each type as it's not documented.
     */
    fun seal(player: Player): String = player.getOrPut("elite_clue_seal") { if (random.nextBoolean()) "puzzle_box" else "celtic_knot" }

    fun unseal(player: Player) {
        player.clear("elite_clue_seal")
        for (type in listOf("scroll_box_elite", "casket_elite")) {
            if (player.inventory.replace("puzzle_$type", type)) {
                player.message("You've solved the puzzle and can now open the ${if (type == "casket_elite") "casket" else "scroll box"}.") // TODO proper message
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

    private fun stepsLeft(player: Player, tier: String): Int = player["${tier}_clue_steps_left"] ?: Tables.intRange("clue_tiers.$tier.length").random(random)

    /**
     * Half of elite scroll boxes and caskets are sealed by a puzzle; how many isn't documented so this is a guess.
     */
    private fun container(type: String, tier: String): String = if (tier == "elite" && random.nextBoolean()) "puzzle_${type}_$tier" else "${type}_$tier"

    private companion object {
        private const val GUARDIAN_TICKS = 500
    }
}

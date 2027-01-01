package content.bot.behaviour.action

import content.skill.magic.spell.spellBook
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Set [player]'s autocast to [spell] (a [book] component id, e.g. "ice_barrage" or "fire_bolt").
 * No-op when [spell] is null. Idempotent — re-call with the same spell short-circuits.
 *
 * Shared between [BotCastSpell] (per-attack autocast selection) and [BotSwitchLoadout] (autocast
 * binding when entering a magic loadout).
 */
internal fun ensureAutocast(player: Player, spell: String?, book: String = ANCIENT_SPELLBOOK) {
    if (spell == null) return
    if (player.spellBook != book) {
        player.open(book)
    }
    val castId: Int = InterfaceDefinitions.getComponent(book, spell)?.getOrNull("cast_id") ?: return
    if (player["autocast", 0] == castId) return
    player["autocast_spell"] = spell
    player["autocast"] = castId
}

internal const val ANCIENT_SPELLBOOK = "ancient_spellbook"
internal const val MODERN_SPELLBOOK = "modern_spellbook"

/**
 * Modern autocast attacks, best first
 */
internal val MODERN_ATTACKS = listOf(
    "fire_blast", "earth_blast", "water_blast", "wind_blast",
    "fire_bolt", "earth_bolt", "water_bolt", "wind_bolt",
    "fire_strike", "earth_strike", "water_strike", "wind_strike",
)

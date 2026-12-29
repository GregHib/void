package content.bot.behaviour.action

import content.area.wilderness.inMultiCombat
import content.area.wilderness.inWilderness
import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.Reason
import content.bot.behaviour.condition.BotTarget.Companion.combatTarget
import content.bot.behaviour.condition.Condition
import content.entity.combat.target
import content.entity.effect.frozen
import content.entity.effect.frozenImmune
import content.skill.magic.book.modern.teleBlockImmune
import content.skill.magic.book.modern.teleBlocked
import content.skill.magic.spell.SpellRunes
import content.skill.magic.spell.spellBook
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnFloorItemInteract
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnPlayerInteract
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.Spiral
import world.gregs.voidps.network.client.instruction.InteractInterfacePlayer
import world.gregs.voidps.network.client.instruction.InteractPlayer
import world.gregs.voidps.network.client.instruction.Walk
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

/**
 * Fights players with magic. Bots with the runes for ice rush autocast ancient spells, otherwise the best
 * modern strike, bolt or blast they have the level and runes for.
 *
 * [priority] is checked against each enemy in [radius], the nearest match is attacked before any other,
 * switching to it mid-fight, and is frozen first: with ice spells on the ancient spellbook, or by casting
 * entangle, snare or bind on the modern spellbook (which can't be autocast).
 */
data class BotCastSpell(
    val delay: Int = 0,
    val success: Condition? = null,
    val radius: Int = 10,
    val family: String = "ice",
    val kite: Boolean = true,
    val area: String? = null,
    val priority: Condition? = null,
    val giveUp: Boolean = false,
    /**
     * Casts Tele Block on anyone in the Wilderness and freezes those who are running away.
     * Freezing somebody who stays to fight costs more damage than it's worth.
     */
    val control: Boolean = false,
) : BotAction {
    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState? {
        // Success first so a retreat-by-teleport (bot now outside `area`) can complete the
        // activity even at low HP — otherwise eat() spins forever when food is exhausted.
        if (success?.check(bot.player) == true) return BehaviourState.Success
        val target = engagedTarget(bot)
        if (target != null) return handleCombat(bot, world, target)
        if (bot.mode is PlayerOnFloorItemInteract) return BehaviourState.Running
        if (bot.mode is EmptyMode) return search(bot, world)
        return null
    }

    private fun engagedTarget(bot: Bot): Player? {
        val mode = bot.mode
        if (mode is PlayerOnPlayerInteract) return mode.target
        if (mode is CombatMovement) return bot.player.target as? Player
        return null
    }

    private fun handleCombat(bot: Bot, world: BotWorld, currentTarget: Player): BehaviourState {
        if (currentTarget.dead) return BehaviourState.Running
        if (targetGone(bot, currentTarget)) {
            // Target left (teleport-out etc.). Clear the stale interact so search() picks a new
            // target when the activity loops back.
            bot.player.mode = EmptyMode
            return if (success == null) BehaviourState.Success else BehaviourState.Running
        }
        if (priority != null) {
            val preferred = if (priority.check(currentTarget)) currentTarget else pickTarget(bot, priority)
            if (preferred != null && (preferred !== currentTarget || needsFreezing(bot, preferred))) {
                if (engage(bot, world, preferred)) {
                    return BehaviourState.Running
                }
            }
        } else if (controlSpell(bot, currentTarget) != null && engage(bot, world, currentTarget)) {
            return BehaviourState.Running
        }

        anchorIfNeeded(bot, currentTarget)
        ensureAutocast(bot.player, chooseSpell(bot, currentTarget), spellbook(bot))
        if (!BotArenaCenter.maybeRecenter(bot, world, area)) {
            maybeKite(bot, world, currentTarget)
        }

        return if (success == null) BehaviourState.Success else BehaviourState.Running
    }

    /**
     * Cheap, non-throwing "target obviously left" check. See [BotFightPlayer.targetGone].
     */
    private fun targetGone(bot: Bot, target: Player): Boolean {
        if (target.tile.level != bot.player.tile.level) return true
        return bot.player.tile.distanceTo(target.tile) > radius * 2
    }

    private fun maybeKite(bot: Bot, world: BotWorld, target: Player) {
        if (!kite || !target.frozen) return
        if (bot.tile.distanceTo(target.tile) > 2) return
        val dx = (bot.tile.x - target.tile.x).coerceIn(-1, 1)
        val dy = (bot.tile.y - target.tile.y).coerceIn(-1, 1)
        if (dx == 0 && dy == 0) return
        val kx = bot.tile.x + dx * 2
        val ky = bot.tile.y + dy * 2
        val dest = Tile(kx, ky, bot.tile.level)
        val anchor = bot.player.get<Tile>("bot_kite_anchor")
        if (anchor != null && dest.distanceTo(anchor) > 5) return
        if (area != null && dest !in Areas[area]) return
        world.execute(bot.player, Walk(kx, ky))
    }

    private fun anchorIfNeeded(bot: Bot, target: Player) {
        val current = bot.player.get<Int>("bot_kite_anchor_target")
        if (current == target.index) return
        bot.player["bot_kite_anchor"] = bot.tile
        bot.player["bot_kite_anchor_target"] = target.index
    }

    private fun search(bot: Bot, world: BotWorld): BehaviourState {
        val player = bot.player
        if (player.options.indexOf("Attack") == -1) return handleNoTarget()
        val target = (if (priority != null) pickTarget(bot, priority) else null) ?: pickTarget(bot) ?: run {
            if (BotArenaCenter.maybeRecenter(bot, world, area)) return BehaviourState.Running
            return handleNoTarget()
        }
        if (giveUp && BotFightPlayer.unreachable(world, player, target)) {
            bot.ignore(target)
            return BehaviourState.Running
        }
        if (!engage(bot, world, target)) {
            return BehaviourState.Failed(Reason.Invalid("Invalid player interaction: ${target.index}"))
        }
        // Open a brief window for fight-start reactives (e.g. boost potions) to fire once
        // per new engagement; gated on this clock so they don't re-drink on every decay tick.
        player.start("fight_starting", 5)
        return BehaviourState.Running
    }

    /**
     * Casts a modern freezing spell on [target] when it needs one, otherwise attacks with autocast
     */
    private fun engage(bot: Bot, world: BotWorld, target: Player): Boolean {
        val player = bot.player
        anchorIfNeeded(bot, target)
        val spell = controlSpell(bot, target)
        if (spell != null && castOn(player, world, target, spell)) {
            return true
        }
        ensureAutocast(player, chooseSpell(bot, target), spellbook(bot))
        val attackOption = player.options.indexOf("Attack")
        if (attackOption == -1) return false
        return world.execute(player, InteractPlayer(target.index, attackOption))
    }

    /**
     * The spell which has to be cast by hand to keep [target] from getting away, if any
     */
    private fun controlSpell(bot: Bot, target: Player): String? {
        val blockable = control && !target.teleBlocked && !target.teleBlockImmune && target.inWilderness
        if (blockable && spellbook(bot) == MODERN_SPELLBOOK && castable(bot.player, MODERN_SPELLBOOK, TELE_BLOCK) && blocking(bot.player)) {
            return TELE_BLOCK
        }
        return if (needsFreezing(bot, target)) freezingSpell(bot) else null
    }

    /**
     * Tele Block splashes a lot, so it's only tried for part of a fight
     */
    private fun blocking(player: Player): Boolean {
        if (!player.hasClock(TELE_BLOCK_CLOCK)) {
            player.start(TELE_BLOCK_CLOCK, TELE_BLOCK_INTERVAL)
        }
        return player.remaining(TELE_BLOCK_CLOCK) > TELE_BLOCK_INTERVAL - TELE_BLOCK_TICKS
    }

    /**
     * Modern freezing spells have to be cast by hand, ancient ice spells are autocast by [chooseSpell]
     */
    private fun needsFreezing(bot: Bot, target: Player): Boolean = (control || priority != null) &&
        spellbook(bot) == MODERN_SPELLBOOK &&
        !target.frozen &&
        !target.frozenImmune &&
        (priority?.check(target) == true || (control && target.combatTarget() == null && target.steps.isNotEmpty()))

    private fun freezingSpell(bot: Bot): String? = MODERN_FREEZES.firstOrNull { castable(bot.player, MODERN_SPELLBOOK, it) }

    private fun castOn(player: Player, world: BotWorld, target: Player, spell: String): Boolean {
        if (player.spellBook != MODERN_SPELLBOOK) {
            player.open(MODERN_SPELLBOOK)
        }
        val book = InterfaceDefinitions.getOrNull(MODERN_SPELLBOOK) ?: return false
        val component = InterfaceDefinitions.getComponentId(MODERN_SPELLBOOK, spell) ?: return false
        return world.execute(player, InteractInterfacePlayer(target.index, book.id, component, -1, -1))
    }

    private fun pickTarget(bot: Bot, filter: Condition? = null): Player? {
        if (bot.combatContext?.hasEnemy(filter) == false) {
            return null
        }
        if (filter == null) {
            BotFightPlayer.quarry(bot, radius)?.let { return it }
        }
        for (tile in Spiral.spiral(bot.player.tile, radius)) {
            val enemies = BotFightPlayer.enemiesAt(bot, tile)
            val first = if (filter == null) enemies.firstOrNull() else enemies.firstOrNull { filter.check(it) }
            if (first != null) return first
        }
        return null
    }

    private fun handleNoTarget(): BehaviourState {
        if (success == null) return BehaviourState.Failed(Reason.NoTarget)
        if (delay > 0) return BehaviourState.Wait(delay, BehaviourState.Running)
        return BehaviourState.Running
    }

    /**
     * Ancient magicks once the bot can cast ice rush, modern spells before then
     */
    private fun spellbook(bot: Bot): String {
        val player = bot.player
        if (family == "modern" || bot.levels.get(Skill.Magic) < ICE_RUSH_LEVEL) return MODERN_SPELLBOOK
        return if (castable(player, ANCIENT_SPELLBOOK, "ice_rush")) ANCIENT_SPELLBOOK else MODERN_SPELLBOOK
    }

    private fun chooseSpell(bot: Bot, target: Player): String? {
        if (spellbook(bot) == MODERN_SPELLBOOK) {
            return MODERN_ATTACKS.firstOrNull { castable(bot.player, MODERN_SPELLBOOK, it) }
        }
        val player = bot.player
        val maxHp = bot.levels.getMax(Skill.Constitution)
        val hpFraction = if (maxHp > 0) bot.levels.get(Skill.Constitution).toDouble() / maxHp else 1.0
        // Re-evaluate only when target identity, frozen state, or HP bucket changes; otherwise reuse last spell.
        val hpBucket = (hpFraction * 4).toInt().coerceIn(0, 4)
        val targetKey = (target.index shl 3) or (hpBucket shl 1) or (if (target.frozen) 1 else 0)
        if (player["autocast_choice_key", Int.MIN_VALUE] == targetKey) {
            return player["autocast_choice_spell"]
        }
        val magic = bot.levels.get(Skill.Magic)
        // Multi-target spells only matter in multi-combat zones; skip the spiral scan otherwise.
        val multi = bot.player.inMultiCombat
        val freeze = priority != null && !target.frozen && priority.check(target)
        val fam = when {
            freeze -> "ice"
            hpFraction < 0.50 && magic >= 68 -> "blood"
            !target.frozen && magic >= 58 -> "ice"
            else -> family
        }
        val tier = when {
            multi && magic >= 94 -> "barrage"
            multi && magic >= 70 -> "burst"
            magic >= 84 -> "blitz"
            magic >= 58 -> "rush"
            else -> null
        } ?: return null
        val spell = "${fam}_$tier"
        player["autocast_choice_key"] = targetKey
        player["autocast_choice_spell"] = spell
        return spell
    }

    private companion object {
        private const val ICE_RUSH_LEVEL = 58
        private const val TELE_BLOCK = "teleport_block"
        private const val TELE_BLOCK_CLOCK = "bot_tele_block"
        private const val TELE_BLOCK_INTERVAL = 30
        private const val TELE_BLOCK_TICKS = 12

        /**
         * Autocast attacks, best first
         */
        private val MODERN_ATTACKS = listOf(
            "fire_surge", "fire_wave",
            "fire_blast", "earth_blast", "water_blast", "wind_blast",
            "fire_bolt", "earth_bolt", "water_bolt", "wind_bolt",
            "fire_strike", "earth_strike", "water_strike", "wind_strike",
        )

        /**
         * Freezing spells, longest first
         */
        private val MODERN_FREEZES = listOf("entangle", "snare", "bind")

        private val ELEMENTS = listOf("air", "water", "earth", "fire")

        /**
         * Has the magic level and the runes for [spell], counting elemental staves as an unlimited supply of their rune
         */
        fun castable(player: Player, book: String, spell: String): Boolean {
            val level = SpellRunes.magicLevel(book, spell) ?: return false
            if (player.levels.get(Skill.Magic) < level) return false
            val required = SpellRunes.requiredItems(book, spell) ?: return false
            val weapon = player.equipped(EquipSlot.Weapon).id
            return required.all { (item, amount) ->
                player.inventory.count(item) >= amount || ELEMENTS.any { item == "${it}_rune" && weapon.contains(it) && weapon.contains("staff") }
            }
        }
    }
}

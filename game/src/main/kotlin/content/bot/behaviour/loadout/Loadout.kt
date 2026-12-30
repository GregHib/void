package content.bot.behaviour.loadout

import content.bot.behaviour.condition.BotEquipmentSetup
import content.bot.behaviour.condition.BotItem
import content.entity.player.bank.bank
import content.entity.player.bank.ownsItem
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * A set of equipment (and the inventory items it depends on) a bot uses for an activity.
 * Slots either list explicit item [LoadoutSlot.ids] or reference a [Gear] list to pick the best usable item from.
 * [inventory] entries work the same way, except [Gear] entries (e.g. pickaxes) are picked by the levels needed to use them rather than equip them.
 * A [variance] above zero lets each bot wear up to that many ranks below the best item it could use, the same drop for every slot so
 * armour stays matching, and fixed per bot so it keeps the same setup every time it's bound.
 * A [familiar] is summoned along with it, a beast of burden carries the items in [burden].
 * Hybrid loadouts list the other loadouts they [swaps] to mid-fight by [style], whose kits are carried in the inventory.
 * Defined in `*.loadouts.toml`.
 */
data class Loadout(
    val id: String,
    val slots: Map<EquipSlot, LoadoutSlot>,
    val inventory: List<LoadoutSlot> = emptyList(),
    val autocast: String? = null,
    val weight: Int = 1,
    val style: String? = null,
    val swaps: List<String> = emptyList(),
    val variance: Int = 0,
    val familiar: String? = null,
    val burden: List<LoadoutSlot> = emptyList(),
) {

    /**
     * Every candidate item for each slot, used by hybrid swaps and kit grants which don't select per bot.
     */
    val equipment: BotEquipmentSetup by lazy {
        BotEquipmentSetup(slots.mapValues { (_, slot) -> slot.item(slot.candidates.toSet()) })
    }

    /**
     * For each required gear slot, the distinct requirements of its items (any one of which needs meeting).
     * Slots containing an item without requirements can always be met so are left out.
     */
    private val requirements: List<List<List<Pair<Skill, Int>>>> by lazy {
        slots.values.mapNotNull { slot -> options(slot) { it.requirements } } +
            inventory.mapNotNull { slot -> options(slot) { it.useRequirements } }
    }

    private inline fun options(slot: LoadoutSlot, requirements: (GearItem) -> List<Pair<Skill, Int>>): List<List<Pair<Skill, Int>>>? {
        val gear = slot.gear
        if (slot.optional || gear == null) {
            return null
        }
        val options = gear.items.map(requirements).distinct()
        return if (options.any { it.isEmpty() }) null else options
    }

    /**
     * Skills which affect whether a bot [qualifies] for this loadout
     */
    val skills: Set<Skill>
        get() = requirements.flatMapTo(mutableSetOf()) { options ->
            options.flatMap { reqs -> reqs.map { it.first } }
        }

    /**
     * Whether [player] has the levels to equip at least one item in every required gear slot
     */
    fun qualifies(player: Player): Boolean {
        for (options in requirements) {
            if (options.none { player.meets(it) }) {
                return false
            }
        }
        return true
    }

    /**
     * Raise [player]'s levels to the easiest requirements of each required gear slot
     */
    fun grantLevels(player: Player) {
        for (options in requirements) {
            if (options.any { player.meets(it) }) {
                continue
            }
            val easiest = options.minBy { reqs -> reqs.sumOf { (skill, level) -> (level - player.levels.getMax(skill)).coerceAtLeast(0) } }
            for ((skill, level) in easiest) {
                if (player.levels.getMax(skill) >= level) {
                    continue
                }
                player.experience.set(skill, Level.experience(skill, level))
                player.levels.set(skill, level)
            }
        }
    }

    /**
     * Pick the concrete items [player] should use for each slot.
     * Gear slots use the best item the player can equip and owns, otherwise required slots use the best they can [obtain].
     * Optional slots only use owned items (so a failed purchase can't block an activity) and are dropped otherwise.
     * Required slots with nothing owned or obtainable fall back to the best equippable item.
     */
    fun bind(player: Player, obtain: (id: String, amount: Int) -> Boolean): Map<EquipSlot, BotItem> = select(
        player,
        owned = { id, amount -> owns(player, id, amount) },
        obtain = obtain,
    )

    /**
     * The items [player] should carry from the [inventory], picked like [bind]
     */
    fun bindInventory(player: Player, obtain: (id: String, amount: Int) -> Boolean): List<BotItem> = selectInventory(
        player,
        owned = { id, amount -> owns(player, id, amount) },
        obtain = obtain,
    )

    /**
     * Whether [player] has [id], whether it has been used already or not
     */
    private fun owns(player: Player, id: String, amount: Int): Boolean {
        if (player.ownsItem(id, amount)) {
            return true
        }
        if (ItemDefinitions.getOrNull(id)?.contains("deplete") != true) {
            return false
        }
        val item = BotItem(setOf(id))
        return listOf(player.equipment, player.inventory, player.bank).any { inventory -> inventory.items.any { item.matches(it.id) } }
    }

    /**
     * Every item which could be carried, with all candidates for each [inventory] entry
     */
    val inventoryCandidates: List<BotItem>
        get() = inventory.map { it.item(it.candidates.toSet()) }

    /**
     * Give [player] the best item they can equip for every slot (including optional ones) plus the loadout's inventory, all in the bank.
     */
    fun grant(player: Player) {
        for (item in best(player).values + bestInventory(player)) {
            val id = item.primaryId ?: continue
            player.bank.transaction { addBotItem(id, item.min ?: 1) }
        }
    }

    /**
     * Wear the best item [player] can equip for every slot (including optional ones) and add the loadout's inventory.
     * @return false if the items didn't fit
     */
    fun equip(player: Player): Boolean {
        val selected = best(player)
        val worn = player.equipment.transaction {
            for ((slot, item) in selected) {
                val id = item.primaryId?.takeIf(::available) ?: continue
                set(slot.index, botItem(id, item.min ?: 1))
            }
        }
        val items = bestInventory(player)
        val carried = player.inventory.transaction {
            for (item in items) {
                val id = item.primaryId?.takeIf(::available) ?: continue
                addBotItem(id, item.min ?: 1)
            }
        }
        return worn && carried
    }

    /**
     * Free worlds have no members items, those without a free alternative are left out
     */
    private fun available(id: String) = World.members || !ItemDefinitions.get(id).members

    /**
     * Add the best item [player] can equip for every slot and the loadout's inventory to their inventory,
     * skipping equipment they're already wearing or carrying (e.g. the kits of switch loadouts not being worn).
     * @return false if the items didn't fit
     */
    fun carry(player: Player): Boolean {
        val selected = best(player)
        val items = bestInventory(player)
        return player.inventory.transaction {
            for (item in selected.values) {
                val id = item.primaryId ?: continue
                if (player.equipment.contains(id) || player.inventory.contains(id)) {
                    continue
                }
                addBotItem(id, item.min ?: 1)
            }
            for (item in items) {
                val id = item.primaryId ?: continue
                addBotItem(id, item.min ?: 1)
            }
        }
    }

    /**
     * The best item [player] can equip for every slot, including optional ones, regardless of ownership
     */
    private fun best(player: Player) = select(player, fillOptional = true, owned = { _, _ -> true }, obtain = { _, _ -> false })

    /**
     * The [inventory] items with the best usable tools, regardless of ownership
     */
    private fun bestInventory(player: Player) = selectInventory(player, fillOptional = true, owned = { _, _ -> true }, obtain = { _, _ -> false })

    private inline fun select(
        player: Player,
        fillOptional: Boolean = false,
        owned: (String, Int) -> Boolean,
        obtain: (String, Int) -> Boolean,
    ): Map<EquipSlot, BotItem> {
        val selected = LinkedHashMap<EquipSlot, BotItem>(slots.size)
        val skip = rankDrop(player)
        val shield = slots[EquipSlot.Shield]
        val excludeTwoHanded = shield != null && !shield.optional
        var twoHanded = false
        var weapon: GearItem? = null
        // Weapon first as a two-handed weapon removes the shield, and weak bows can't fire strong arrows
        for ((slot, spec) in slots.entries.sortedBy { if (it.key == EquipSlot.Weapon) 0 else 1 }) {
            val gear = spec.gear
            if (gear == null) {
                selected[slot] = spec.item(spec.ids)
                continue
            }
            if (slot == EquipSlot.Shield && twoHanded) {
                continue
            }
            val chosen = choose(spec, gear, fillOptional, owned, obtain, skip) { item ->
                (!excludeTwoHanded || !item.twoHanded) && item.canEquip(player) && (!spec.usable || item.canUse(player)) && (slot != EquipSlot.Ammo || fires(weapon, item))
            }
            if (chosen == null) {
                if (!spec.optional) {
                    // Nothing equippable; leave all candidates for the resolvers to fail on
                    selected[slot] = spec.item(gear.ids.toSet())
                }
                continue
            }
            if (slot == EquipSlot.Weapon) {
                weapon = chosen
                twoHanded = chosen.twoHanded
            }
            selected[slot] = spec.item(setOf(chosen.id))
        }
        return selected
    }

    /**
     * Whether [weapon] is strong enough to fire [ammo], see [content.skill.ranged.ammo.Ammo]
     * Weapons which don't fire anything are worn by bots which switch to a bow later on
     */
    private fun fires(weapon: GearItem?, ammo: GearItem) = weapon == null ||
        ItemDefinitions.getOrNull(weapon.id)?.contains("ammo_group") != true ||
        rangedLevel(ammo) <= rangedLevel(weapon)

    private fun rangedLevel(item: GearItem) = item.requirements.firstOrNull { it.first == Skill.Ranged }?.second ?: 1

    /**
     * Pick a concrete item for each [inventory] gear entry by the levels needed to use it rather than equip it, explicit entries are kept as is
     */
    private inline fun selectInventory(
        player: Player,
        fillOptional: Boolean = false,
        owned: (String, Int) -> Boolean,
        obtain: (String, Int) -> Boolean,
    ): List<BotItem> {
        val selected = ArrayList<BotItem>(inventory.size)
        val skip = rankDrop(player)
        for (spec in inventory) {
            val gear = spec.gear
            if (gear == null) {
                selected.add(spec.item(spec.ids))
                continue
            }
            val chosen = choose(spec, gear, fillOptional, owned, obtain, skip) { item ->
                item.canUse(player) && (!spec.equippable || item.canEquip(player))
            }
            if (chosen != null) {
                selected.add(spec.item(setOf(chosen.id)))
            } else if (!spec.optional) {
                // Nothing usable; leave all candidates for the resolvers to fail on
                selected.add(spec.item(gear.ids.toSet()))
            }
        }
        return selected
    }

    /**
     * The best [eligible] item in [gear] which is owned, otherwise the best obtainable (required slots only), otherwise the best [eligible].
     * Optional slots only use owned items unless [fillOptional].
     */
    private inline fun choose(
        spec: LoadoutSlot,
        gear: Gear,
        fillOptional: Boolean,
        owned: (String, Int) -> Boolean,
        obtain: (String, Int) -> Boolean,
        skip: Int = 0,
        eligible: (GearItem) -> Boolean,
    ): GearItem? {
        val chosen = scan(spec, gear, fillOptional, owned, obtain, skip, eligible)
        // Nothing owned or obtainable that far down, such as an optional slot, so go back to the best
        return if (chosen == null && skip > 0) scan(spec, gear, fillOptional, owned, obtain, 0, eligible) else chosen
    }

    private inline fun scan(
        spec: LoadoutSlot,
        gear: Gear,
        fillOptional: Boolean,
        owned: (String, Int) -> Boolean,
        obtain: (String, Int) -> Boolean,
        skip: Int,
        eligible: (GearItem) -> Boolean,
    ): GearItem? {
        val amount = spec.min ?: 1
        var best: GearItem? = null
        var obtainable: GearItem? = null
        val last = if (skip > 0) gear.items.count(eligible) - 1 else 0
        var rank = 0
        for (item in gear.items) {
            if (!eligible(item)) {
                continue
            }
            // Always leave at least the last eligible item to pick from
            if (rank++ < skip && rank <= last) {
                continue
            }
            if (best == null) {
                best = item
            }
            if (owned(item.id, amount)) {
                return item
            }
            if (obtainable == null && !spec.optional && obtain(item.id, amount)) {
                obtainable = item
            }
        }
        return obtainable ?: if (spec.optional && !fillOptional) null else best
    }

    /**
     * How many ranks below the best item [player] steps down, favouring none, fixed for the same player and loadout
     */
    private fun rankDrop(player: Player): Int {
        if (variance <= 0) {
            return 0
        }
        val weights = IntArray(variance + 1) { (variance + 1 - it) * (variance + 1 - it) }
        var roll = Math.floorMod((player.index * -1640531535) xor id.hashCode(), weights.sum())
        for ((drop, weight) in weights.withIndex()) {
            roll -= weight
            if (roll < 0) {
                return drop
            }
        }
        return 0
    }

    /**
     * Check gear slots reference gear for the same equipment slot
     */
    fun validate() {
        if (!ItemDefinitions.loaded) {
            return
        }
        for ((slot, spec) in slots) {
            val gear = spec.gear ?: continue
            for ((id1, slot1) in gear.items) {
                require(slot1 == slot) { "Loadout '$id' slot ${slot.name.lowercase()} references gear '${gear.id}' with ${slot1.name.lowercase()} item '$id1'." }
            }
        }
    }

    override fun toString() = "Loadout($id)"

    companion object {
        /**
         * Parse a loadout from a map of equipment slot names to items, optionally nested inside an `equipment` map, along with `inventory`, `autocast`, `weight`, `style`, `swaps`, `familiar` and `burden`.
         * Slot values accept `id` or `gear` along with `min`, `max`, `optional`, `usable` and `equippable`.
         */
        @Suppress("UNCHECKED_CAST")
        fun parse(id: String, map: Map<String, Any>, gear: (String) -> Gear?): Loadout {
            val slots = LinkedHashMap<EquipSlot, LoadoutSlot>()
            var inventory: List<LoadoutSlot> = emptyList()
            var autocast: String? = null
            var weight = 1
            var style: String? = null
            var swaps: List<String> = emptyList()
            var variance = 0
            var familiar: String? = null
            var burden: List<LoadoutSlot> = emptyList()
            fun items(key: String, value: Any): List<LoadoutSlot> {
                val list = when (value) {
                    is Map<*, *> -> listOf(value as Map<String, Any>)
                    is List<*> -> value as List<Map<String, Any>>
                    else -> error("Loadout '$id' $key expecting list, found: $value")
                }
                return list.map { LoadoutSlot.parse(it, gear) { "loadout '$id' $key" } }
            }
            fun slot(key: String, value: Any?) {
                val slot = EquipSlot.by(key)
                require(slot != EquipSlot.None) { "Invalid equipment slot '$key' in loadout '$id'." }
                val spec = value as? Map<String, Any> ?: error("Loadout '$id' slot '$key' expecting map, found: $value")
                slots[slot] = LoadoutSlot.parse(spec, gear) { "loadout '$id' slot '$key'" }
            }
            for ((key, value) in map) {
                when (key) {
                    "inventory" -> inventory = items(key, value)
                    "familiar" -> familiar = value as String
                    "burden" -> burden = items(key, value)
                    "autocast" -> autocast = value as String
                    "weight" -> weight = value as Int
                    "style" -> style = value as String
                    "swaps" -> swaps = (value as List<*>).map { it as String }
                    "variance" -> variance = value as Int
                    "equipment" -> for ((slotKey, slotValue) in value as Map<String, Any>) {
                        slot(slotKey, slotValue)
                    }
                    else -> slot(key, value)
                }
            }
            return Loadout(id, slots, inventory, autocast, weight, style, swaps, variance, familiar, burden)
        }
    }
}

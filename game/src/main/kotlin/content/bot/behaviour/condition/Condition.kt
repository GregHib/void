package content.bot.behaviour.condition

import content.bot.behaviour.loadout.Loadout
import content.bot.behaviour.loadout.LoadoutDefinitions
import content.bot.weightedRandom
import content.entity.player.bank.bank
import net.pearx.kasechange.toPascalCase
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasRequirements
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasRequirementsToUse
import world.gregs.voidps.engine.event.Wildcard
import world.gregs.voidps.engine.event.Wildcards
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random
import kotlin.collections.iterator

/**
 * Checks if the world state is as expected or not
 * Sorted by [priority] (lowest first) to avoid resolvers being executed in a weird order
 * E.g. going to an area before getting the equipment.
 */
sealed class Condition(val priority: Int) {
    abstract fun keys(): Set<String>
    abstract fun events(): Set<String>
    abstract fun check(player: Player): Boolean

    companion object {
        internal fun inRange(value: Int, min: Int?, max: Int?): Boolean {
            if (min != null && value < min) {
                return false
            }
            if (max != null && value > max) {
                return false
            }
            return true
        }

        internal fun contains(player: Player, inventory: world.gregs.voidps.engine.inv.Inventory, items: List<BotItem>): Boolean {
            for (item in items) {
                var found = false
                for (id in item.ids) {
                    val amount = if (id == "empty") {
                        inventory.spaces
                    } else {
                        inventory.count(id)
                    }
                    if (!inRange(amount, item.min, item.max)) {
                        continue
                    }
                    if (item.usable && amount > 0 && id != "empty") {
                        val index = inventory.indexOf(id)
                        if (index == -1) {
                            error("Unable to find item $id in inventory.")
                        }
                        val item = inventory[index]
                        if (!player.hasRequirementsToUse(item)) {
                            continue
                        }
                    }
                    if (item.equippable && amount > 0 && id != "empty") {
                        val index = inventory.indexOf(id)
                        if (index == -1) {
                            error("Unable to find item $id in inventory.")
                        }
                        val item = inventory[index]
                        if (!player.hasRequirements(item)) {
                            continue
                        }
                    }
                    found = true
                }
                if (!found) {
                    return false
                }
            }
            return true
        }

        fun parse(list: List<Pair<String, List<Map<String, Any>>>>, name: String): List<Condition> {
            val requirements = mutableListOf<Condition>()
            for ((type, value) in list) {
                val condition = parse(type, value) ?: error("No condition parser for '$type' in $name.")
                requirements.add(condition)
            }
            requirements.sortBy { it.priority }
            return requirements
        }

        private fun parse(type: String, list: List<Map<String, Any>>): Condition? = when (type) {
            "inventory" -> parseInventory(list)
            "equipment" -> parseEquipment(list)
            "loadout" -> parseLoadout(list)
            "bank" -> parseBank(list)
            "owns" -> parseOwns(list)
            "variable" -> parseVariable(list)
            "clock" -> parseClock(list)
            "members" -> parseMembers(list)
            "timer" -> parseTimer(list)
            "queue" -> parseQueue(list)
            "area" -> parseArea(list)
            "tile" -> parseTile(list)
            "object" -> parseObject(list)
            "combat_level" -> parseCombat(list)
            "interface_open" -> parseInterface(list)
            "interface_closed" -> parseInterfaceClosed(list)
            "mode" -> parseMode(list)
            "skill" -> parseSkills(list)
            "skill_percent" -> parseSkillPercent(list)
            "attacker_style" -> parseAttackerStyle(list)
            "target_hp_percent" -> parseTargetHpPercent(list)
            "target_frozen" -> parseTargetFrozen(list)
            "pvp_retreat_needed" -> BotPvpRetreatNeeded()
            "losing" -> BotLosing(list.single()["food"] as? Int ?: 2, list.single()["percent"] as? Int ?: 50)
            "boldness" -> BotBoldness(list.single()["percent"] as? Int ?: 50)
            "praying" -> parsePraying(list)
            "target" -> BotTarget(parseChildren(list, "target").single())
            "target_fighting_back" -> BotTargetFightingBack
            "target_combat_difference" -> parseTargetCombatDifference(list)
            "enemies_nearby" -> parseEnemiesNearby(list)
            "npc_nearby" -> parseNpcNearby(list)
            "floor_item_nearby" -> parseFloorItemNearby(list)
            "object_nearby" -> parseObjectNearby(list)
            "any" -> BotAnyCondition(parseChildren(list, "any"))
            "all" -> BotAllCondition(parseChildren(list, "all"))
            "not" -> BotNotCondition(parseChildren(list, "not").single())
            else -> null
        }

        @Suppress("UNCHECKED_CAST")
        private fun parseChildren(list: List<Map<String, Any>>, type: String): List<Condition> {
            val children = mutableListOf<Condition>()
            for (map in list) {
                val key = map.keys.singleOrNull() ?: error("$type child must be single-key map: $map")
                val subList: List<Map<String, Any>> = when (val value = map[key]) {
                    is Map<*, *> -> listOf(value as Map<String, Any>)
                    is List<*> -> value as List<Map<String, Any>>
                    else -> error("$type child value must be map or list: $map")
                }
                val child = parse(key, subList) ?: error("No condition parser for '$key' in $type.")
                children.add(child)
            }
            return children
        }

        private fun parseFloorItemNearby(list: List<Map<String, Any>>): Condition {
            val map = list.single()
            var min = map["min"] as? Int
            val max = map["max"] as? Int
            if (min == null && max == null) {
                min = 1
            }
            return BotFloorItemNearby(id = map["id"] as String, radius = map["radius"] as? Int ?: 10, min = min, max = max)
        }

        private fun parseObjectNearby(list: List<Map<String, Any>>): Condition {
            val map = list.single()
            var min = map["min"] as? Int
            val max = map["max"] as? Int
            if (min == null && max == null) {
                min = 1
            }
            return BotObjectNearby(id = map["id"] as String, radius = map["radius"] as? Int ?: 10, min = min, max = max)
        }

        private fun parseNpcNearby(list: List<Map<String, Any>>): Condition {
            val map = list.single()
            var min = map["min"] as? Int
            val max = map["max"] as? Int
            if (min == null && max == null) {
                min = 1
            }
            return BotNpcNearby(id = map["id"] as String, radius = map["radius"] as? Int ?: 10, min = min, max = max)
        }

        private fun parseEnumSet(list: List<Map<String, Any>>): Set<String>? {
            val map = list.single()
            val raw = map["equals"] as? String ?: return null
            return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        }

        private fun parseAttackerStyle(list: List<Map<String, Any>>): Condition? {
            val equals = parseEnumSet(list) ?: return null
            return BotAttackerStyle(equals, list.single()["delay"] as? Boolean ?: false)
        }

        private fun parseTargetHpPercent(list: List<Map<String, Any>>): Condition? {
            val map = list.single()
            val min = (map["min"] as? Number)?.toDouble()
            val max = (map["max"] as? Number)?.toDouble()
            if (min == null && max == null) return null
            return BotTargetHpPercent(min = min, max = max)
        }

        private fun parsePraying(list: List<Map<String, Any>>): Condition? {
            val ids = strings(list.single()["id"]).toSet()
            if (ids.isEmpty()) return null
            return BotPraying(ids)
        }

        private fun parseTargetCombatDifference(list: List<Map<String, Any>>): Condition? {
            val map = list.single()
            val min = map["min"] as? Int
            val max = map["max"] as? Int
            if (min == null && max == null) return null
            return BotTargetCombatDifference(min, max)
        }

        private fun parseEnemiesNearby(list: List<Map<String, Any>>): Condition {
            val map = list.singleOrNull() ?: emptyMap()
            var min = map["min"] as? Int
            val max = map["max"] as? Int
            if (min == null && max == null) {
                min = 1
            }
            return BotEnemiesNearby(radius = map["radius"] as? Int ?: 10, min = min, max = max)
        }

        private fun parseTargetFrozen(list: List<Map<String, Any>>): Condition {
            val map = list.singleOrNull() ?: emptyMap()
            val hpMin = (map["hp_min"] as? Number)?.toDouble()
            val hpMax = (map["hp_max"] as? Number)?.toDouble()
            return BotTargetFrozen(hpMin = hpMin, hpMax = hpMax)
        }

        private fun parseInventory(list: List<Map<String, Any>>): BotInventorySetup = BotInventorySetup(parseItems(list))

        private fun parseItems(list: List<Map<String, Any>>): MutableList<BotItem> {
            val items = mutableListOf<BotItem>()
            for (map in list) {
                val id = map["id"] as? String ?: error("Missing item id in $list")
                var min = map["min"] as? Int
                val max = map["max"] as? Int
                if (min == null && max == null) {
                    min = 1
                }
                val ids = toIds(id)
                items.add(BotItem(ids, min, max, usable = map["usable"] as? Boolean ?: false, equippable = map["equippable"] as? Boolean ?: false))
            }
            return items
        }

        internal fun toIds(id: String): Set<String> = id.split(",").flatMap { if (it.any { char -> char == '*' || char == '#' }) Wildcards.get(it, Wildcard.Item) else setOf(it) }.toSet()

        @Suppress("UNCHECKED_CAST")
        private fun parseEquipment(list: List<Map<String, Any>>): BotEquipmentSetup {
            val items = mutableMapOf<EquipSlot, BotItem>()
            for (map in list) {
                for ((key, value) in map) {
                    val slot = EquipSlot.by(key)
                    require(slot != EquipSlot.None) { "Invalid equipment slot: $key in $list" }
                    value as? Map<String, Any> ?: error("Equipment $key expecting map, found: $value")
                    val id = value["id"] as? String ?: error("Missing item id in $list")
                    var min = value["min"] as? Int
                    val max = value["max"] as? Int
                    if (min == null && max == null) {
                        min = 1
                    }
                    items[slot] = BotItem(
                        ids = toIds(id),
                        min = min,
                        max = max,
                        usable = value["usable"] as? Boolean ?: false,
                        equippable = value["equippable"] as? Boolean ?: false,
                    )
                }
            }
            return BotEquipmentSetup(items)
        }

        /**
         * `{ loadout = { id = "a,b" } }` or weighted `{ loadout = [{ id = "a", weight = 3 }, { id = "b" }] }`
         */
        private fun parseLoadout(list: List<Map<String, Any>>): BotLoadout {
            val options = mutableListOf<Pair<Loadout, Int>>()
            for (map in list) {
                val ids = map["id"] as? String ?: error("Missing loadout id in $list")
                val weight = map["weight"] as? Int
                for (id in ids.split(",").map { it.trim() }.filter { it.isNotEmpty() }) {
                    val loadout = LoadoutDefinitions.getOrNull(id) ?: error("Unknown loadout '$id' in $list")
                    options.add(loadout to (weight ?: loadout.weight))
                }
            }
            require(options.isNotEmpty()) { "No loadouts found in $list" }
            return BotLoadout(options)
        }

        private fun parseBank(list: List<Map<String, Any>>): BotBankSetup = BotBankSetup(parseItems(list))

        private fun parseOwns(list: List<Map<String, Any>>): BotOwnsItem? {
            val map = list.single()
            if (map.containsKey("id")) {
                return BotOwnsItem(map["id"] as String, min = map["min"] as? Int, max = map["max"] as? Int)
            }
            return null
        }

        @Suppress("UNCHECKED_CAST")
        private fun parseVariable(list: List<Map<String, Any>>): Condition? {
            val map = list.single()
            if (map.containsKey("equals")) {
                return BotVariable(
                    id = map["id"] as String,
                    equals = map["equals"]!!,
                    default = map["default"]!!,
                )
            } else if (map.containsKey("min") || map.containsKey("max")) {
                return BotVariableIn(
                    id = map["id"] as String,
                    default = map["default"] as Int,
                    min = map["min"] as? Int ?: 0,
                    max = map["max"] as? Int,
                )
            }
            return null
        }

        private fun parseClock(list: List<Map<String, Any>>): Condition? {
            val map = list.single()
            if (map.containsKey("id")) {
                if (map.containsKey("min") || map.containsKey("max")) {
                    return BotClockRemaining(
                        id = map["id"] as String,
                        min = map["min"] as? Int,
                        max = map["max"] as? Int,
                        seconds = map["seconds"] as? Boolean ?: false,
                    )
                }
                return BotHasClock(id = map["id"] as String)
            }
            return null
        }

        private fun parseMembers(list: List<Map<String, Any>>): BotMembers? {
            val map = list.single()
            if (map.containsKey("req")) {
                return BotMembers(map["req"] as Boolean)
            }
            return null
        }

        private fun parseTimer(list: List<Map<String, Any>>): Condition? {
            val map = list.single()
            if (map.containsKey("id")) {
                return BotHasTimer(id = map["id"] as String)
            }
            return null
        }

        private fun parseQueue(list: List<Map<String, Any>>): Condition? {
            val map = list.single()
            if (map.containsKey("id")) {
                return BotHasQueue(id = map["id"] as String)
            }
            return null
        }

        private fun parseObject(list: List<Map<String, Any>>): Condition? {
            val map = list.single()
            if (map.containsKey("id")) {
                return BotObjectExists(
                    id = map["id"] as String,
                    x = map["x"] as Int,
                    y = map["y"] as Int,
                    level = map["level"] as? Int,
                )
            }
            return null
        }

        private fun parseTile(list: List<Map<String, Any>>): Condition? {
            val map = list.single()
            if (map.containsKey("x") || map.containsKey("y") || map.containsKey("level")) {
                return BotAtTile(
                    x = map["x"] as? Int,
                    y = map["y"] as? Int,
                    level = map["level"] as? Int,
                )
            }
            return null
        }

        private fun parseArea(list: List<Map<String, Any>>): Condition? {
            val map = list.single()
            val ids = buildList {
                val id = map["id"] as? String
                if (id != null) {
                    add(id)
                }
                addAll(strings(map["ids"]))
            }
            val tags = strings(map["tags"]).toSet()
            if (ids.isEmpty() && tags.isEmpty()) {
                return null
            }
            val present = map["present"] as? Boolean ?: true
            return BotInArea(ids = ids, tags = tags, present = present)
        }

        /**
         * Accepts a list or comma separated string
         */
        private fun strings(value: Any?): List<String> = when (value) {
            is String -> value.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            is List<*> -> value.map { it as String }
            else -> emptyList()
        }

        private fun parseCombat(list: List<Map<String, Any>>): Condition? {
            val map = list.single()
            if (map.containsKey("min") || map.containsKey("max")) {
                return BotCombatLevel(min = map["min"] as? Int, max = map["max"] as? Int)
            }
            return null
        }

        private fun parseInterface(list: List<Map<String, Any>>): Condition? {
            val map = list.single()
            if (map.containsKey("id")) {
                return BotInterfaceOpen(id = map["id"] as String)
            }
            return null
        }

        private fun parseInterfaceClosed(list: List<Map<String, Any>>): Condition? {
            val map = list.single()
            if (map.containsKey("id")) {
                return BotInterfaceClosed(id = map["id"] as String)
            }
            return null
        }

        private fun parseMode(list: List<Map<String, Any>>): Condition? {
            val map = list.single()
            if (map.containsKey("id")) {
                return BotHasMode(id = map["id"] as String)
            }
            return null
        }

        private fun parseSkills(list: List<Map<String, Any>>): Condition? {
            val map = list.single()
            if (map.containsKey("id")) {
                return BotSkillLevel(
                    skill = Skill.of((map["id"] as String).toPascalCase()) ?: error("Unknown skill: '${map["id"]}'"),
                    min = map["min"] as? Int,
                    max = map["max"] as? Int,
                    current = map["current"] as? Boolean ?: false,
                )
            }
            return null
        }

        private fun parseSkillPercent(list: List<Map<String, Any>>): Condition? {
            val map = list.single()
            if (!map.containsKey("id")) return null
            if (!map.containsKey("min_percent") && !map.containsKey("max_percent")) return null
            return BotSkillPercent(
                skill = Skill.of((map["id"] as String).toPascalCase()) ?: error("Unknown skill: '${map["id"]}'"),
                minPercent = map["min_percent"] as? Int,
                maxPercent = map["max_percent"] as? Int,
            )
        }

        fun grant(player: Player, condition: Condition) {
            when (condition) {
                is BotCombatLevel -> {
                    val skills = setOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Constitution, Skill.Ranged, Skill.Magic, Skill.Prayer)
                    for (@Suppress("UNUSED_PARAMETER") i in 0 until 50) {
                        val skill = skills.random(random)
                        val level = (player.levels.getMax(skill) + 5).coerceAtMost(99)
                        player.levels.set(skill, level)
                        player.experience.set(skill, Level.experience(skill, level))
                        if (player.combatLevel > (condition.min ?: break)) {
                            break
                        }
                    }
                }
                is BotBankSetup -> for (item in condition.items) {
                    player.bank.add(item.ids.random(random), item.min ?: 1)
                }
                is BotEquipmentSetup -> for (item in condition.items.values) {
                    player.bank.add(item.ids.random(random), item.min ?: 1)
                }
                is BotInventorySetup -> for (item in condition.items) {
                    player.bank.add(item.ids.random(random), item.min ?: 1)
                }
                is BotLoadoutQualified -> condition.loadouts.map { it to it.weight }.weightedRandom()?.grantLevels(player)
                is BotLoadout -> condition.pick(player, any = true)?.grant(player)
                is BotOwnsItem -> player.bank.add(condition.id, condition.min ?: 1)
                is BotSkillLevel -> player.levels.set(condition.skill, condition.min ?: 1)
                is BotVariable -> player[condition.id] = condition.equals
                is BotVariableIn -> player[condition.id] = condition.min ?: condition.max ?: return
                else -> return
            }
        }
    }
}

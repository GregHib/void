package content.bot.behaviour.action

import content.bot.behaviour.condition.Condition
import net.pearx.kasechange.toPascalCase
import world.gregs.voidps.engine.client.update.view.Viewport
import world.gregs.voidps.engine.entity.character.player.skill.Skill

sealed class ActionParser {
    open val required = emptySet<String>()
    open val optional = emptySet<String>()

    abstract fun parse(map: Map<String, Any>): BotAction

    fun check(map: Map<String, Any>): String? {
        for (key in required) {
            if (!map.containsKey(key)) {
                return "missing key '$key' in map $map"
            }
        }
        for (key in map.keys) {
            if (!map.containsKey(key) && !optional.contains(key)) {
                return "unexpected key '$key' in map $map"
            }
        }
        return null
    }

    object InteractNpcParser : ActionParser() {
        override val required = setOf("id", "option")
        override val optional = setOf("delay", "success", "radius", "loot_over_value")

        override fun parse(map: Map<String, Any>): BotAction {
            val option = map["option"] as String
            val id = map["id"] as String
            val delay = map["delay"] as? Int ?: 0
            val success = requirement(map, "success").singleOrNull()
            val radius = map["radius"] as? Int ?: 10
            radiusCheck(radius)
            return if (option == "Attack") {
                val lootOverValue = map["loot_over_value"] as? Int ?: 0
                BotFightNpc(id, delay, success, radius, lootOverValue)
            } else {
                BotInteractNpc(option, id, delay, success, radius)
            }
        }
    }

    object InteractPlayerParser : ActionParser() {
        override val required = setOf("option")
        override val optional = setOf("delay", "success", "radius", "loot_over_value", "loot_strategy", "area", "chase", "priority", "give_up", "kite", "step_under")

        override fun parse(map: Map<String, Any>): BotAction {
            val option = map["option"] as String
            require(option == "Attack") { "Only 'Attack' option is supported for 'player' actions, got '$option'." }
            val delay = map["delay"] as? Int ?: 0
            val success = requirement(map, "success").singleOrNull()
            val radius = map["radius"] as? Int ?: 10
            radiusCheck(radius)
            val lootOverValue = map["loot_over_value"] as? Int ?: 0
            val lootStrategy = BotLootStrategy.of(map["loot_strategy"] as? String)
            val area = map["area"] as? String
            val chase = requirement(map, "chase").singleOrNull()
            val priority = requirement(map, "priority").singleOrNull()
            return BotFightPlayer(delay, success, radius, lootOverValue, lootStrategy, area, chase, priority, map["give_up"] as? Boolean ?: false, map["kite"] as? Boolean ?: false, map["step_under"] as? Boolean ?: false)
        }
    }

    object InterceptParser : ActionParser() {
        override val required = setOf("priority")
        override val optional = setOf("radius", "if", "chase")

        override fun parse(map: Map<String, Any>): BotAction {
            val priority = requirement(map, "priority").single()
            val radius = map["radius"] as? Int ?: 10
            radiusCheck(radius)
            return BotIntercept(priority, radius, requirement(map, "if").singleOrNull(), requirement(map, "chase").singleOrNull())
        }
    }

    object ClearBarricadeParser : ActionParser() {
        override val optional = setOf("id", "radius", "stuck_ticks", "if")

        override fun parse(map: Map<String, Any>): BotAction {
            val radius = map["radius"] as? Int ?: 2
            radiusCheck(radius)
            return BotClearBarricade(
                id = map["id"] as? String ?: "castle_wars_barricade_*",
                radius = radius,
                stuckTicks = map["stuck_ticks"] as? Int ?: 6,
                condition = requirement(map, "if").singleOrNull(),
            )
        }
    }

    object PrayParser : ActionParser() {
        override val required = setOf("id")
        override val optional = setOf("if", "cooldown")

        override fun parse(map: Map<String, Any>): BotAction {
            val id = map["id"] as String
            val condition = requirement(map, "if").singleOrNull()
            return BotPray(id, condition, (map["cooldown"] as? Number)?.toInt() ?: 0)
        }
    }

    object SpecAttackParser : ActionParser() {
        override val optional = setOf("weapon", "fallback", "min_energy", "if", "chance")

        override fun parse(map: Map<String, Any>): BotAction {
            val weapon = map["weapon"] as? String ?: ""
            val fallback = map["fallback"] as? String ?: ""
            require(fallback.isEmpty() || weapon.isNotEmpty()) { "spec_attack 'fallback' needs a 'weapon' to swap back from in $map." }
            val minEnergy = map["min_energy"] as? Int ?: 250
            val condition = requirement(map, "if").singleOrNull()
            return BotSpecAttack(weapon, fallback, minEnergy, condition, map["chance"] as? Int ?: 100)
        }
    }

    object DrinkPotionParser : ActionParser() {
        override val required = setOf("item", "skill")
        override val optional = setOf("if")

        override fun parse(map: Map<String, Any>): BotAction {
            val item = map["item"] as String
            val skillName = map["skill"] as String
            val skill = Skill.of(skillName.toPascalCase())
                ?: error("Unknown skill '$skillName' in drink_potion action.")
            val condition = requirement(map, "if").singleOrNull()
            return BotDrinkPotion(item, skill, condition)
        }
    }

    object SummonFamiliarParser : ActionParser() {
        override val optional = setOf("if")

        override fun parse(map: Map<String, Any>): BotAction = BotSummonFamiliar(requirement(map, "if").singleOrNull())
    }

    object PickupAmmoParser : ActionParser() {
        override val optional = setOf("radius", "if")

        override fun parse(map: Map<String, Any>): BotAction {
            val radius = map["radius"] as? Int ?: 8
            radiusCheck(radius)
            return BotPickupAmmo(radius, requirement(map, "if").singleOrNull())
        }
    }

    object EatFoodParser : ActionParser() {
        override val required = setOf("heal_percent")

        override fun parse(map: Map<String, Any>): BotAction {
            val healPercentage = map["heal_percent"] as Int
            val condition = requirement(map, "if").singleOrNull()
            return BotEatFood(healPercentage, condition)
        }
    }

    object PlantSeedsParser : ActionParser() {
        override fun parse(map: Map<String, Any>): BotAction = BotPlantSeeds
    }

    object CastVengeanceParser : ActionParser() {
        override fun parse(map: Map<String, Any>): BotAction = BotCastVengeance
    }

    object CastSpellParser : ActionParser() {
        override val optional = setOf("delay", "success", "radius", "family", "kite", "area", "priority", "give_up", "control")

        override fun parse(map: Map<String, Any>): BotAction {
            val delay = map["delay"] as? Int ?: 0
            val success = requirement(map, "success").singleOrNull()
            val radius = map["radius"] as? Int ?: 10
            radiusCheck(radius)
            val family = map["family"] as? String ?: "ice"
            val kite = map["kite"] as? Boolean ?: true
            val area = map["area"] as? String
            val priority = requirement(map, "priority").singleOrNull()
            return BotCastSpell(delay, success, radius, family, kite, area, priority, map["give_up"] as? Boolean ?: false, map["control"] as? Boolean ?: false)
        }
    }

    object SwitchSetupParser : ActionParser() {
        override val required = setOf("equipment")
        override val optional = setOf("if")

        @Suppress("UNCHECKED_CAST")
        override fun parse(map: Map<String, Any>): BotAction {
            val raw = map["equipment"] as? Map<String, Any>
                ?: error("switch_setup 'equipment' must be a map in $map.")
            val setup = Condition.parse(listOf("equipment" to listOf(raw)), "SwitchSetupParser").single()
            val equipment = (setup as content.bot.behaviour.condition.BotEquipmentSetup).items
            val condition = requirement(map, "if").singleOrNull()
            return BotSwitchSetup(equipment, condition)
        }
    }

    object EquipLoadoutParser : ActionParser() {
        override val optional = setOf("if")

        override fun parse(map: Map<String, Any>): BotAction = BotEquipLoadout(requirement(map, "if").singleOrNull())
    }

    object SwitchLoadoutParser : ActionParser() {
        override val optional = setOf("to", "counter_attacker", "exploit_target", "if", "cooldown", "swaps_per_tick")

        override fun parse(map: Map<String, Any>): BotAction {
            val to = map["to"] as? String
            val counterAttacker = map["counter_attacker"] as? Boolean ?: false
            val exploitTarget = map["exploit_target"] as? Boolean ?: false
            require(to != null || counterAttacker || exploitTarget) { "switch_loadout: must set 'to', 'counter_attacker' or 'exploit_target' in $map" }
            val condition = requirement(map, "if").singleOrNull()
            val cooldown = map["cooldown"] as? Int ?: 3
            val swapsPerTick = map["swaps_per_tick"] as? Int ?: 1
            return BotSwitchLoadout(to, counterAttacker, condition, cooldown, swapsPerTick, exploitTarget)
        }
    }

    object RetreatParser : ActionParser() {
        override val required = setOf("safe_area", "regroup_hp_percent")
        override val optional = setOf("if")

        override fun parse(map: Map<String, Any>): BotAction {
            val safeArea = map["safe_area"] as String
            val regroup = map["regroup_hp_percent"] as Int
            val condition = requirement(map, "if").singleOrNull()
            return BotRetreat(safeArea, regroup, condition)
        }
    }

    object HuntParser : ActionParser() {
        override val required = setOf("spots", "target", "success")
        override val optional = setOf("leash")

        override fun parse(map: Map<String, Any>): BotAction = BotHunt(map["spots"] as String, map["target"] as String, requirement(map, "success").single(), map["leash"] as? Int ?: 0)
    }

    object FleeParser : ActionParser() {
        override val required = setOf("area", "if")
        override val optional = setOf("fallback")

        override fun parse(map: Map<String, Any>): BotAction {
            val area = map["area"] as String
            return BotFlee(area, requirement(map, "if").single(), map["fallback"] as? String ?: area)
        }
    }

    object TakeFamiliarItemsParser : ActionParser() {
        override val required = setOf("food")

        override fun parse(map: Map<String, Any>): BotAction = BotTakeFamiliarItems(map["food"] as Int)
    }

    object InterfaceParser : ActionParser() {
        override val required = setOf("option", "id")
        override val optional = setOf("success", "if")

        override fun parse(map: Map<String, Any>): BotAction {
            val option = map["option"] as String
            val id = map["id"] as String
            val success = requirement(map, "success").singleOrNull()
            val condition = requirement(map, "if").singleOrNull()
            return BotInterfaceOption(option, id, success, condition)
        }
    }

    object JewelleryTeleportParser : ActionParser() {
        // TODO use navigation to figure out best escape route
        override val required = setOf("item", "area")
        override val optional = setOf("if", "success")

        override fun parse(map: Map<String, Any>): BotAction {
            val item = map["item"] as String
            val area = map["area"] as String
            val condition = requirement(map, "if").singleOrNull()
            val success = requirement(map, "success").singleOrNull()
            return BotJewelleryTeleport(item, area, condition, success)
        }
    }

    object Firemaking : ActionParser() {
        override val required = setOf("id", "area")

        override fun parse(map: Map<String, Any>): BotAction {
            val area = map["area"] as String
            val id = map["id"] as String
            return BotFiremaking(id, area)
        }
    }

    object CloseInterfaceParser : ActionParser() {
        override val required = setOf("id")
        override fun parse(map: Map<String, Any>): BotAction = BotCloseInterface
    }

    object DialogueParser : ActionParser() {
        override val required = setOf("id")
        override val optional = setOf("option", "success")

        override fun parse(map: Map<String, Any>): BotAction {
            val option = map["option"] as? String ?: ""
            val id = map["id"] as String
            val success = requirement(map, "success").singleOrNull()
            return BotDialogueContinue(option, id, success)
        }
    }

    object ItemOnNpcParser : ActionParser() {
        override val required = setOf("id", "npc")
        override val optional = setOf("radius", "delay", "if", "success")

        override fun parse(map: Map<String, Any>): BotAction {
            val radius = map["radius"] as? Int ?: 10
            radiusCheck(radius)
            return BotItemOnNpc(
                item = map["id"] as String,
                id = map["npc"] as String,
                radius = radius,
                delay = map["delay"] as? Int ?: 0,
                condition = requirement(map, "if").singleOrNull(),
                success = requirement(map, "success").singleOrNull(),
            )
        }
    }

    object ItemOnObjectParser : ActionParser() {
        override val required = setOf("id", "object")
        override val optional = setOf("success", "delay")

        override fun parse(map: Map<String, Any>): BotAction {
            val id = map["id"] as String
            val obj = map["object"] as String
            val delay = map["delay"] as? Int ?: 0
            val success = requirement(map, "success").singleOrNull()
            return BotItemOnObject(id, obj, delay, success)
        }
    }

    object ItemOnItemParser : ActionParser() {
        override val required = setOf("id", "on")
        override val optional = setOf("success")

        override fun parse(map: Map<String, Any>): BotAction {
            val id = map["id"] as String
            val item = map["on"] as String
            val success = requirement(map, "success").singleOrNull()
            return BotItemOnItem(id, item, success)
        }
    }

    object InteractObjectParser : ActionParser() {
        override val required = setOf("option", "id", "success")
        override val optional = setOf("delay", "radius", "x", "y", "if", "interrupt")

        override fun parse(map: Map<String, Any>): BotAction {
            val option = map["option"] as String
            val id = map["id"] as String
            val delay = map["delay"] as? Int ?: 0
            val success = requirement(map, "success").singleOrNull()
            val radius = map["radius"] as? Int ?: 10
            radiusCheck(radius)
            val x = map["x"] as? Int
            val y = map["y"] as? Int
            val condition = requirement(map, "if").singleOrNull()
            val interrupt = map["interrupt"] as? Boolean ?: false
            return BotInteractObject(option, id, delay, success, radius, x, y, condition, interrupt)
        }
    }

    object InteractFloorItemParser : ActionParser() {
        override val required = setOf("option", "id", "success")
        override val optional = setOf("delay", "radius", "x", "y", "if")

        override fun parse(map: Map<String, Any>): BotAction {
            val option = map["option"] as String
            val id = map["id"] as String
            val delay = map["delay"] as? Int ?: 0
            val success = requirement(map, "success").singleOrNull()
            val radius = map["radius"] as? Int ?: 10
            radiusCheck(radius)
            val x = map["x"] as? Int
            val y = map["y"] as? Int
            return BotInteractFloorItem(option, id, delay, success, radius, x, y, requirement(map, "if").singleOrNull())
        }
    }

    object GoToParser : ActionParser() {
        override val optional = setOf("area", "nearest", "if", "spread", "scatter")
        override fun parse(map: Map<String, Any>) = when {
            map.containsKey("area") -> BotGoTo(map["area"] as String, requirement(map, "if").singleOrNull(), map["spread"] as? Boolean ?: false, map["scatter"] as? Boolean ?: false)
            map.containsKey("nearest") -> BotGoToNearest(map["nearest"] as String)
            else -> error("Expected field 'area' or 'nearest', but got '${map["area"]}'")
        }
    }

    object WalkToParser : ActionParser() {
        override val required = setOf("x", "y")
        override val optional = setOf("radius")
        override fun parse(map: Map<String, Any>): BotWalkTo {
            val radius = map["radius"] as? Int ?: 4
            radiusCheck(radius)
            return BotWalkTo(map["x"] as Int, map["y"] as Int, radius)
        }
    }

    object WaitParser : ActionParser() {
        override val required = setOf("ticks")
        override val optional = setOf("if", "max_ticks")
        override fun parse(map: Map<String, Any>): BotWait {
            val ticks = map["ticks"] as Int
            val max = map["max_ticks"] as? Int ?: ticks
            require(max >= ticks) { "Wait max_ticks must be at least ticks." }
            return BotWait(ticks, condition = requirement(map, "if").singleOrNull(), maxTicks = max)
        }
    }

    object EnterParser : ActionParser() {
        override val optional = setOf("int", "string")
        override fun parse(map: Map<String, Any>) = when {
            map.containsKey("int") -> BotIntEntry(map["int"] as Int)
            map.containsKey("string") -> BotStringEntry(map["string"] as String)
            else -> error("Expected field 'int' or 'string', but got '${map["area"]}'")
        }
    }

    object FletchLogsParser : ActionParser() {
        override val required = setOf("wood", "product")
        override fun parse(map: Map<String, Any>) = BotFletchLogs(map["wood"] as String, map["product"] as String)
    }

    object RestartParser : ActionParser() {
        override val required = setOf("success")
        override val optional = setOf("wait_if")

        @Suppress("UNCHECKED_CAST")
        override fun parse(map: Map<String, Any>): BotAction {
            val requirement = requirement(map, "success").single()
            val wait = map["wait_if"]
            val waitIf = if (wait is List<*>) {
                val requirements = mutableListOf<Condition>()
                wait as List<Map<String, Any>>
                for (element in wait) {
                    requirements.addAll(requirement(element))
                }
                requirements
            } else {
                requirement(map, "wait_if")
            }
            return BotRestart(wait = waitIf, success = requirement)
        }
    }

    companion object {
        @Suppress("UNCHECKED_CAST")
        private fun requirement(map: Map<String, Any>, key: String): List<Condition> {
            val value = map[key] ?: return listOf()
            val parent = value as? Map<String, Any> ?: error("Expected map for key $key but found $map")
            return requirement(parent)
        }

        @Suppress("UNCHECKED_CAST")
        private fun requirement(map: Map<String, Any>): List<Condition> {
            val key = map.keys.singleOrNull() ?: error("Collection $map has more than one element.")
            val value = map[key] ?: return listOf()
            val list = when (value) {
                is Map<*, *> -> listOf(value as Map<String, Any>)
                is List<*> -> value as List<Map<String, Any>>
                else -> return listOf()
            }
            return Condition.parse(listOf(key to list), "ActionParser.$key in $map")
        }

        fun parse(list: List<Pair<String, Map<String, Any>>>, name: String): List<BotAction> {
            val actions = mutableListOf<BotAction>()
            for ((type, map) in list) {
                val parser = parsers[type] ?: error("No action parser for '$type' in $name.")
                val error = parser.check(map)
                if (error != null) {
                    error("Action '$type' $error in $name.")
                }
                val action = parser.parse(map)
                actions.add(action)
            }
            return actions
        }

        private val parsers = mapOf(
            "npc" to InteractNpcParser,
            "player" to InteractPlayerParser,
            "object" to InteractObjectParser,
            "floor_item" to InteractFloorItemParser,
            "item_on_object" to ItemOnObjectParser,
            "item_on_npc" to ItemOnNpcParser,
            "item_on_item" to ItemOnItemParser,
            "go_to" to GoToParser,
            "tile" to WalkToParser,
            "wait" to WaitParser,
            "restart" to RestartParser,
            "interface" to InterfaceParser,
            "jewellery_teleport" to JewelleryTeleportParser,
            "pray" to PrayParser,
            "clear_barricade" to ClearBarricadeParser,
            "intercept" to InterceptParser,
            "spec_attack" to SpecAttackParser,
            "drink_potion" to DrinkPotionParser,
            "eat" to EatFoodParser,
            "summon_familiar" to SummonFamiliarParser,
            "pickup_ammo" to PickupAmmoParser,
            "cast_vengeance" to CastVengeanceParser,
            "plant_seeds" to PlantSeedsParser,
            "cast_spell" to CastSpellParser,
            "switch_setup" to SwitchSetupParser,
            "switch_loadout" to SwitchLoadoutParser,
            "equip_loadout" to EquipLoadoutParser,
            "retreat" to RetreatParser,
            "hunt" to HuntParser,
            "flee" to FleeParser,
            "take_familiar_items" to TakeFamiliarItemsParser,
            "interface_close" to CloseInterfaceParser,
            "continue" to DialogueParser,
            "enter" to EnterParser,
            "firemaking" to Firemaking,
            "fletch_logs" to FletchLogsParser,
        )
    }
}

private fun radiusCheck(radius: Int) {
    require(radius <= Viewport.VIEW_RADIUS) { "Radius cannot exceed ${Viewport.VIEW_RADIUS} tiles." }
}

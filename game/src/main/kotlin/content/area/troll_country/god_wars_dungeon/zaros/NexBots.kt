package content.area.troll_country.god_wars_dungeon.zaros

import content.bot.behaviour.loadout.LoadoutDefinitions
import content.bot.isStandIn
import content.entity.effect.toxin.poisoned
import content.entity.player.bank.BankDeposit
import content.skill.prayer.getActivePrayerVarKey
import content.skill.summoning.follower
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.command.adminCommand
import world.gregs.voidps.engine.client.ui.InterfaceApi
import world.gregs.voidps.engine.client.ui.ItemOption
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.inv.Inventory
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.queue.queue

/**
 * Keeps a record of how bots do against Nex in the audit log, for working out what to improve:
 * - `NEX_BOT_DEATH` phase, last special, supplies left and everything which happened in the [TICKS] ticks before
 * - `NEX_BOT_HIT` anything which could have been avoided and the few ticks before
 * - `NEX_BOT_FIGHT` won or lost, ticks spent in each phase, number of deaths and how much damage each avoidable special did
 */
class NexBots : Script {

    init {
        adminCommand("nex_loadout", desc = "Bank everything you have on you and get the gear, supplies and pack yak bots use against Nex", handler = ::loadout)

        combatDamage { (_, type, damage, _, spell) ->
            if (!isStandIn || damage <= 0 || tile !in Areas["nex_chamber"]) {
                return@combatDamage
            }
            val nex = nex() ?: return@combatDamage
            val cause = cause(nex, type, spell, damage)
            history(this).lastOrNull()?.append(" -$damage $cause")
            val hits: MutableMap<String, Int> = nex.getOrPut("nex_bot_hits") { mutableMapOf() }
            hits[cause] = (hits[cause] ?: 0) + damage
            if (cause in avoidable) {
                AuditLog.event(this, "nex_bot_hit", cause, damage, history(this).takeLast(5).joinToString(" | "))
            }
        }

        combatAttack { (target, damage) ->
            if (isStandIn && target is NPC) {
                val nex = nex() ?: return@combatAttack
                nex.inc("nex_bot_shots")
                nex["nex_bot_damage"] = nex["nex_bot_damage", 0] + damage.coerceAtLeast(0)
            }
        }

        playerDeath {
            if (!isStandIn || tile !in Areas["nex_chamber"]) {
                return@playerDeath
            }
            val nex = nex() ?: return@playerDeath
            // Out until the next kill
            this["nex_bot_sit_out"] = true
            nex.inc("nex_bot_deaths")
            AuditLog.event(this, "nex_bot_death", nex["nex_phase", ""], nex["nex_last_special", ""], supplies(this), history(this).joinToString(" | "))
            clear("nex_bot_history")
        }

        npcDespawn("nex") {
            val phases: Map<String, Int> = get("nex_bot_phases") ?: return@npcDespawn
            val starts = phases.values + GameLoop.tick
            val lengths = phases.keys.mapIndexed { index, phase -> "$phase=${starts[index + 1] - starts[index]}" }
            val left = Nex.players().filter { it.isStandIn }.joinToString(",") { supplies(it) }
            AuditLog.event(this, "nex_bot_fight", if (dead) "won" else "lost", "ticks=${GameLoop.tick - starts.first()}", lengths.joinToString(" "), "deaths=${get("nex_bot_deaths", 0)}", "shots=${get("nex_bot_shots", 0)} damage=${get("nex_bot_damage", 0)}", get<Map<String, Int>>("nex_bot_hits") ?: "", left)
        }
    }

    private suspend fun loadout(player: Player, @Suppress("UNUSED_PARAMETER") args: List<String>) {
        for (carried in listOf(player.inventory, player.equipment)) {
            for (index in carried.indices) {
                val item = carried[index]
                if (item.isNotEmpty()) {
                    BankDeposit.deposit(player, carried, item, item.amount, index, check = false)
                }
            }
            if (!carried.isEmpty()) {
                return
            }
        }
        LoadoutDefinitions.get("nex_ranger").equip(player)
        if (player.follower == null) {
            InterfaceApi.itemOption(player, ItemOption(Item("pack_yak_pouch"), player.inventory.indexOf("pack_yak_pouch"), "inventory", "Summon"))
        }
        // Familiars take a couple of ticks to arrive
        player.queue("nex_loadout", 3) {
            if (follower?.id == "pack_yak_familiar") {
                LoadoutDefinitions.get("nex_pack_yak").fillFamiliar(this)
            }
        }
    }

    private fun cause(nex: NPC, type: String, spell: String, damage: Int): String {
        val phase = nex["nex_phase", ""]
        return when {
            spell != "" -> spell
            type == "damage" -> when {
                damage == 100 -> "overload"
                phase == "shadow" -> if (damage <= 50) "darkness" else "trap"
                phase == "ice" -> "prison"
                else -> phase
            }
            type == "poison" -> type
            phase == "smoke" -> "dash_$type"
            phase == "ice" -> "containment_$type"
            else -> type
        }
    }

    companion object {
        private const val TICKS = 15
        private val avoidable = setOf("trap", "prison", "dash_magic", "containment_magic")

        private fun nex() = NPCs.findOrNull(Areas["nex_chamber"].random().regionLevel, "nex")

        private fun history(player: Player): ArrayDeque<StringBuilder> = player.getOrPut("nex_bot_history") { ArrayDeque() }

        /**
         * Add what [player] is up to this tick to its history
         */
        fun record(player: Player, nex: NPC, action: String) {
            val phases: MutableMap<String, Int> = nex.getOrPut("nex_bot_phases") { linkedMapOf() }
            phases.putIfAbsent(nex["nex_phase", ""], GameLoop.tick)
            val history = history(player)
            if (history.size >= TICKS) {
                history.removeFirst()
            }
            val entry = StringBuilder("t${GameLoop.tick} hp=${player.levels.get(Skill.Constitution)} pray=${player.levels.get(Skill.Prayer)}")
            entry.append(" ${player.tile.x},${player.tile.y} nex=${player.tile.distanceTo(nex.tile.add(1, 1))} $action")
            entry.append(" ${player.get<List<String>>(player.getActivePrayerVarKey()) ?: ""}")
            if (player.poisoned) {
                entry.append(" poisoned")
            }
            history.addLast(entry)
        }

        /**
         * Doses and food [player] and their familiar have left
         */
        fun supplies(player: Player) = "brew=${doses(player, "saradomin_brew")} restore=${doses(player, "super_restore")} food=${player.inventory.count("rocktail")}"

        private fun doses(player: Player, potion: String) = (1..4).sumOf { (count(player.inventory, "${potion}_$it") + count(player.beastOfBurden, "${potion}_$it")) * it }

        private fun count(inventory: Inventory, id: String) = inventory.count(id)
    }
}

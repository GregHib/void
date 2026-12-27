package content.minigame.barbarian_assault

import content.entity.combat.Combat
import content.entity.combat.attacking
import content.entity.effect.stunned
import content.entity.effect.toxin.curePoison
import content.entity.effect.toxin.poisoned
import content.entity.player.effect.energy.MAX_RUN_ENERGY
import content.entity.player.effect.energy.runEnergy
import content.entity.world.music.playTrack
import content.quest.clearInstance
import content.quest.joinInstance
import content.quest.setInstanceLogout
import content.quest.smallInstance
import content.skill.prayer.PrayerConfigs
import content.skill.summoning.dismissFamiliar
import org.rsmod.game.pathfinder.LineValidator
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.move.hasLineOfSight
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.move
import world.gregs.voidps.engine.inv.removeToLimit
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Runs a team's wave from their descent into the arena until every Penance is dead or one of the team is
 * https://web.archive.org/web/20111005162246/http://www.runescape.com/kbase/guid/manual/barbarian_assault
 */
class BarbarianAssault(val lineOfSight: LineValidator) : Script {
    init {
        npcSpawn("egg_launcher_barbarian_assault") {
            if (penanceWave != null) {
                softTimers.start("penance_wave")
            }
        }

        npcTimerStart("penance_wave") { 1 }

        npcTimerTick("penance_wave") {
            val wave = penanceWave
            if (wave == null || wave.over) {
                return@npcTimerTick Timer.CANCEL
            }
            tick(wave)
            Timer.CONTINUE
        }

        // The wave decides where they go, wandering about by themselves would get in its way
        npcDefaultMode("penance_fighter_wave_*,penance_ranger_wave_*,penance_healer_wave_*,penance_runner_wave_*,penance_queen") { EmptyMode }

        npcDeath("penance_fighter_wave_*,penance_ranger_wave_*,penance_healer_wave_*,penance_runner_wave_*") {
            val wave = penanceWave ?: return@npcDeath
            val kind = PenanceWave.kind(this)
            wave.killed.merge(kind, 1, Int::plus)
            if (wave.killed(kind) == wave.row.int("${kind}s")) {
                // https://youtu.be/7DARxffD5dk?t=52
                wave.team.message("All of the Penance ${kind.replaceFirstChar { it.uppercase() }}s have been killed!")
            }
        }

        npcAfterDeath("penance_fighter_wave_*,penance_ranger_wave_*,penance_healer_wave_*,penance_runner_wave_*") {
            val wave = penanceWave ?: return@npcAfterDeath
            wave.penance.remove(this)
            if (!wave.over) {
                PenanceEggs.drop(this)
            }
            NPCs.remove(this)
        }

        playerDeath { onDeath ->
            val wave = penanceWave ?: return@playerDeath
            val team = wave.team
            onDeath.dropItems = false
            // The team is moved out as the player falls, so they rejoin the others once they are back up
            onDeath.teleport = Rows.get("barbarian_assault_rooms.room_${team.room}").tile("inside")
            fail(wave, "The game ended early because one of your teammates died.", this) // https://youtu.be/bMMjy8vOPEk?t=609
        }

        playerDespawn {
            val wave = penanceWave ?: return@playerDespawn
            quit(this, wave)
        }

        // Nothing from the arena may be kept by someone who was in it as the server closed
        playerSpawn {
            if (penanceWave == null) {
                removeSupplies(this)
            }
        }

        objectOperate("Climb-up", "barbarian_assault_arena_ladder_up") {
            val wave = penanceWave ?: return@objectOperate
            anim("climb_up")
            delay(1)
            if (wave.over) {
                return@objectOperate
            }
            quit(this, wave)
        }

        // Whoever died is only out of the instance once they are back on their feet
        for (room in 1..PenanceWave.QUEEN_WAVE) {
            entered("barbarian_assault_room_$room") {
                clearInstance()
            }
        }

        blockTeleports("You can't teleport out of the arena.") { penanceWave != null } // TODO proper message

        droppable { item ->
            if (penanceWave == null || !supply(item.id)) {
                return@droppable true
            }
            PenanceRunners.isBait(item.id)
        }
    }

    private fun quit(player: Player, wave: PenanceWave) {
        val outside = Rows.get("barbarian_assault_rooms.room_${wave.team.room}").tile("outside")
        abandon(player, wave)
        player.tele(outside)
    }

    /**
     * Ends the wave for everyone as [player] is no longer part of it, wherever they are now
     */
    private fun abandon(player: Player, wave: PenanceWave) {
        fail(wave, "${player.name} has left the arena. Your team must start the wave again.", player) // TODO proper message
        release(player)
        AssaultRecruitment.leave(player)
    }

    private fun tick(wave: PenanceWave) {
        wave.ticks++
        // However they got out, nobody can be in a wave without being in its arena
        val missing = wave.players.firstOrNull { Instances.owner(it.tile) != wave.instance }
        if (missing != null) {
            abandon(missing, wave)
            return
        }
        if (wave.ticks % CALL_TICKS == 0) {
            PenanceCalls.change(wave)
        }
        PenanceRunners.tick(wave, lineOfSight)
        PenanceHealers.tick(wave, lineOfSight)
        PenanceQueen.tick(wave)
        PenanceCalls.refreshLifePoints(wave)
        // "which the game checks for every 10 ticks starting from the beginning of the wave"
        // https://oldschool.runescape.wiki/w/Penance_Queen
        if (wave.ticks % CHECK_TICKS != 0) {
            attack(wave, false)
            return
        }
        PenanceCaves.check(wave)
        spawn(wave)
        attack(wave, true)
        resupply(wave)
        if (wave.cleared && wave.penance.isEmpty()) {
            if (!wave.queenWave || wave.queenDead) {
                complete(wave)
                return
            }
            PenanceQueen.cleared(wave)
        }
    }

    private fun spawn(wave: PenanceWave) {
        for (kind in PenanceWave.KINDS) {
            val out = wave.alive(kind).size
            if (out >= wave.row.int("${kind}_limit") || wave.killed(kind) + out >= wave.row.int("${kind}s") || kind in wave.blocked) {
                continue
            }
            val npc = NPCs.add(wave.row.npc(kind), wave.tile(kind))
            npc["penance_wave"] = wave
            npc["in_multi_combat"] = true
            npc["penance_age"] = 0
            wave.penance.add(npc)
        }
    }

    /**
     * Fighters and rangers go for anyone in sight as they come out and every six seconds after, and otherwise roam the arena
     * as healers do. It's why somebody has to "gain aggression" of them to stop them "roaming east immediately after spawning"
     * https://oldschool.runescape.wiki/w/Barbarian_Assault/Advanced_strategies#Solo_Attacker
     */
    private fun attack(wave: PenanceWave, search: Boolean) {
        for (kind in listOf("fighter", "ranger")) {
            for (npc in wave.alive(kind)) {
                if (npc.stunned || !search && npc.attacking) {
                    continue
                }
                val target = if (search) {
                    wave.players
                        .filter { wave.alive(it) && it.tile.within(npc.tile, SIGHT) && lineOfSight.hasLineOfSight(npc, it) }
                        .randomOrNull(random)
                } else {
                    null
                }
                if (target != null) {
                    Combat.combat(npc, target)
                } else if (!npc.attacking) {
                    PenanceRunners.roam(npc)
                }
            }
        }
    }

    /**
     * "A hammer and two logs respawn at the north end of the battlefield"
     * https://runescape.wiki/w/Barbarian_Assault/Gameplay?oldid=5062610
     */
    private fun resupply(wave: PenanceWave) {
        val hammer = wave.tile("hammer")
        if (FloorItems.firstOrNull(hammer, "hammer") == null) {
            FloorItems.add(hammer, "hammer")
        }
        for (offset in wave.arena.tileList("logs")) {
            val tile = wave.tile(offset)
            if (FloorItems.firstOrNull(tile, "logs") == null) {
                FloorItems.add(tile, "logs")
            }
        }
    }

    private fun complete(wave: PenanceWave) {
        val team = wave.team
        val players = wave.players.toList()
        val charged = mutableSetOf<Player>()
        for (player in players) {
            if (AssaultScore.reward(player, wave)) {
                charged.add(player)
            }
            if (wave.queenWave) {
                player["barbarian_assault_wave"] = 1
            } else {
                player["barbarian_assault_wave"] = maxOf(player["barbarian_assault_wave", 1], wave.number + 1)
            }
        }
        team.room = if (wave.queenWave) 1 else wave.number + 1
        end(wave)
        val roles = players.associateWith { wave.role(it) }
        for (player in players) {
            player.jingle("barbarian_assault_wave_complete")
            AssaultScore.show(player, wave, roles[player] ?: continue, player in charged)
        }
        AssaultRooms.countdown(team)
    }

    private fun fail(wave: PenanceWave, reason: String, cause: Player) {
        if (wave.over) {
            return
        }
        wave.team.message(reason)
        end(wave, cause)
        AssaultRecruitment.showOverlay(wave.team)
    }

    /**
     * Moves everyone but [except], who is already being moved, up into the room their team is to carry on from
     */
    private fun end(wave: PenanceWave, except: Player? = null) {
        wave.over = true
        wave.team.wave = null
        for (npc in wave.penance + listOfNotNull(wave.queen) + PenanceQueen.spawn(wave)) {
            NPCs.remove(npc)
        }
        for (player in wave.players) {
            release(player)
            if (player != except) {
                player.tele(Rows.get("barbarian_assault_rooms.room_${wave.team.room}").tile("inside"))
            }
        }
    }

    private fun release(player: Player) {
        val wave = player.penanceWave ?: return
        player.clear("penance_wave")
        for (key in BLOCKED) {
            player.clear(key)
        }
        player["minigame_format"] = "none"
        player.close("barbarian_assault_${wave.role(player)}")
        // The price checker gives back what was put in it
        player.closeInterfaces()
        removeSupplies(player)
        if (player.dead) {
            return
        }
        player.clearInstance()
        // Anything still in the air was aimed at someone in the arena
        player.queue.clear("hit")
        player.mode = EmptyMode
        player.levels.clear()
        if (player.poisoned) {
            player.curePoison()
        }
        player.runEnergy = MAX_RUN_ENERGY
    }

    companion object {
        private const val CALL_TICKS = 50 // "changes every 30 seconds" https://runescape.wiki/w/Barbarian_Assault/Gameplay?oldid=5062610
        private const val CHECK_TICKS = 10
        private const val SIGHT = 15 // The same as healers, how far fighters and rangers really see is a guess
        private val BLOCKED = listOf("no_food_message", "no_summoning_message", "blocked_equip_slots", "blocked_equip_message", "in_multi_combat")
        private val SUPPLIES = listOf(
            "attacker_horn", "healer_horn", "defender_horn", "collector_horn", "collection_bag",
            "crackers", "tofu", "worms", "poisoned_tofu", "poisoned_worms", "poisoned_meat", "healing_vial",
            "red_egg", "green_egg", "blue_egg", "yellow_egg", "poisoned_egg", "spiked_and_poisoned_egg", "omega_egg", "spikes_barbarian_assault",
        )
        private val AMMUNITION = listOf("bronze_arrow", "iron_arrow", "steel_arrow", "mithril_arrow", "elemental_rune", "catalytic_rune", "logs")

        fun supply(id: String): Boolean = SUPPLIES.any { id == it || (id.startsWith("${it}_") && id.last().isDigit()) }

        /**
         * Players can't take ammunition, runes or logs in with them, so any they have on the way out came from the arena
         */
        private fun removeSupplies(player: Player) {
            for (inventory in listOf(player.inventory, player.equipment)) {
                for ((index, item) in inventory.items.withIndex()) {
                    if (supply(item.id) || icon(item)) {
                        inventory.clear(index)
                    }
                }
            }
            for (type in EGG_TYPES) {
                player.clear("collection_bag_$type")
            }
            val hammers = player["barbarian_assault_hammers", -1]
            if (hammers < 0) {
                return
            }
            for (item in AMMUNITION) {
                player.inventory.removeToLimit(item, Int.MAX_VALUE)
                player.equipment.removeToLimit(item, Int.MAX_VALUE)
            }
            player.inventory.removeToLimit("hammer", player.inventory.count("hammer") - hammers)
            player.clear("barbarian_assault_hammers")
        }

        private fun icon(item: Item) = AssaultTeam.ROLES.any { item.id.startsWith("${it}_lvl_") }

        val EGG_TYPES = listOf("green_egg", "red_egg", "blue_egg")

        /**
         * Takes a team who are ready down into an arena of their own
         */
        fun start(team: AssaultTeam) {
            val leader = team.leader
            val number = team.room
            val region = Region(if (number == PenanceWave.QUEEN_WAVE) 7508 else 7509)
            val instance = leader.smallInstance(region, levels = 2)
            val wave = PenanceWave(number, team, instance)
            team.wave = wave
            for (kind in AssaultTeam.ROLES) {
                wave.calls[kind] = PenanceCalls.random(kind)
            }
            for (offset in listOf(Tile(15, 33), Tile(45, 34))) {
                wave.traps[wave.tile(offset)] = RunnerTraps.CHARGES
            }
            val room = Rows.get("barbarian_assault_rooms.room_$number")
            for ((index, player) in team.members.withIndex()) {
                if (player != leader) {
                    player["instance_logout"] = true
                    player["instance_offset"] = instance.offset(region).id
                    player.joinInstance(instance)
                }
                player.setInstanceLogout(room.tile("outside"))
                prepare(player, wave)
                player.tele(wave.tile(wave.arena.tileList("starts")[index]))
            }
            for ((index, offset) in wave.arena.tileList("launchers").withIndex()) {
                val launcher = NPCs.add("egg_launcher_barbarian_assault", wave.tile(offset))
                if (index == 0) {
                    launcher["penance_wave"] = wave
                }
            }
            World.queue("penance_wave_start_${instance.id}", 1) {
                if (wave.over) {
                    return@queue
                }
                for (player in wave.players) {
                    PenanceCalls.open(player, wave)
                    // "Assault and Battery - Wave 1-10, Pirates of Penance - Wave 10 queen part"
                    // https://runescape.wiki/w/Barbarian_Assault?oldid=5093215#Music
                    player.playTrack("assault_and_battery")
                    // https://youtu.be/Cg4dLFlDTc4
                    player.message("---- Wave: ${wave.number} ----")
                }
            }
        }

        private fun prepare(player: Player, wave: PenanceWave) {
            val role = wave.role(player) ?: return
            val row = Rows.get("barbarian_assault_roles.$role")
            val level = player.assaultLevel(role)
            player.closeInterfaces()
            player.close("barbarian_assault_countdown")
            player.close("barbarian_assault_team")
            player["penance_wave"] = wave
            player["minigame_format"] = "barbarian_assault"
            player["in_multi_combat"] = true
            player["barbarian_assault_hammers"] = player.inventory.count("hammer")
            // TODO proper messages
            player["no_food_message"] = "You can't eat in the arena."
            player["no_summoning_message"] = "You can't summon a familiar in the arena."
            player["blocked_equip_slots"] = setOf(EquipSlot.Cape)
            player["blocked_equip_message"] = "You can't wear a cape in the arena."
            // "prayer cannot be used" https://runescape.wiki/w/Penance_Queen?oldid=5083451
            player.clear(PrayerConfigs.ACTIVE_PRAYERS)
            player.clear(PrayerConfigs.ACTIVE_CURSES)
            player[PrayerConfigs.USING_QUICK_PRAYERS] = false
            player.dismissFamiliar()
            // "Store your cape as well - it will be put in your pack when you enter the game", there's always space as teams can't
            // start without it https://web.archive.org/web/20100315132758/http://www.tip.it/runescape/?page=barbarian_assault.htm
            val cape = !player.equipped(EquipSlot.Cape).isEmpty()
            if (!cape || player.equipment.move(EquipSlot.Cape.index, player.inventory)) {
                if (cape) {
                    player.message("Your cape has been removed to make space for your icon.") // https://youtu.be/E_B9fD_HjD4?t=5
                }
                player.equipment.transaction { set(EquipSlot.Cape.index, Item(row.itemList("icons")[level - 1])) }
            }
            player.inventory.add(row.itemList("horns")[level - 1])
            if (role == "collector") {
                player.inventory.add(if (level == 1) "collection_bag" else "collection_bag_$level")
            }
        }
    }
}

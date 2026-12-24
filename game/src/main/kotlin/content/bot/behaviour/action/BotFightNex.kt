package content.bot.behaviour.action

import content.area.troll_country.god_wars_dungeon.zaros.Nex
import content.area.troll_country.god_wars_dungeon.zaros.NexBots
import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.loadout.LoadoutDefinitions
import content.bot.isBot
import content.bot.isStandIn
import content.entity.combat.target
import content.entity.effect.stunned
import content.skill.magic.jewellery.teleport
import content.skill.melee.weapon.attackRange
import content.skill.summoning.dismissFamiliar
import content.skill.summoning.follower
import content.skill.summoning.hasBeastOfBurden
import org.rsmod.game.pathfinder.LineValidator
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.mode.interact.Interact
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnNPCInteract
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnObjectInteract
import world.gregs.voidps.engine.entity.character.mode.move.Movement
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.instruction.InteractDialogue
import world.gregs.voidps.network.client.instruction.InteractNPC
import world.gregs.voidps.network.client.instruction.InteractObject
import world.gregs.voidps.network.client.instruction.Walk
import world.gregs.voidps.type.Tile

/**
 * Fights Nex as part of a team, from climbing down out of the bank room to teleporting back to it once she's dead.
 * Only goes by what anyone in the room can see: her shouts and overheads, the shadows and ice on the floor and who is glowing.
 *
 * Every tick each tile within reach is given a [cost] for how dangerous it would be to stand there, bots move whenever
 * there's a tile which is enough of an improvement on their own and shoot whenever there isn't.
 * Eating, potions and prayers are the activity's reactive actions.
 */
data object BotFightNex : BotAction {

    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        val player = bot.player
        if (player.dead || player.delayed) {
            return BehaviourState.Running
        }
        val nex = NPCs.findOrNull(centre.regionLevel, "nex")
        player["nex_bot_fighting"] = nex != null && !nex.dead && player.tile in Areas["nex_chamber"]
        if (player.tile !in Areas["nex_chamber"]) {
            prepare(player, nex, world)
        } else if (nex == null) {
            // Wait for her to return if she's never been here, otherwise go for more supplies
            if (player["nex_bot_fought", false]) {
                player["nex_bot_fought"] = false
                player.teleport(Areas["zaros_chamber_teleport"].random(), "modern", force = true)
            }
        } else {
            player["nex_bot_fought"] = true
            takeSupplies(bot, world, frame)
            fight(player, nex, world)
        }
        return BehaviourState.Running
    }

    /**
     * Summons and fills up a pack yak then climbs down, unless there's still a kill to sit out or players to wait for
     */
    private fun prepare(player: Player, nex: NPC?, world: BotWorld) {
        if (nex == null) {
            player["nex_bot_sit_out"] = false
        }
        if (player["nex_bot_sit_out", false] || waiting()) {
            return
        }
        player["vial_smashing"] = true
        if (player.follower != null && player["familiar_details_minutes_remaining", 0] < FAMILIAR_MINUTES && player.inventory.contains("pack_yak_pouch")) {
            // Would leave with everything it's carrying during the fight
            player.beastOfBurden.clear()
            player.dismissFamiliar()
            return
        }
        if (player.follower == null && (player.inventory.contains("pack_yak_pouch") || player.queue.contains("summon_familiar"))) {
            return
        }
        if (player.hasBeastOfBurden()) {
            LoadoutDefinitions.get("nex_pack_yak").fillFamiliar(player)
        }
        val click = when {
            player.interfaces.contains("dialogue_message3") -> "dialogue_message3" to "continue"
            player.interfaces.contains("dialogue_multi_var2") -> "dialogue_multi_var2" to "line1"
            else -> null
        }
        if (click != null) {
            val (id, component) = click
            world.execute(player, InteractDialogue(InterfaceDefinitions.get(id).id, InterfaceDefinitions.getComponentId(id, component) ?: return, -1))
        } else if (player.mode is EmptyMode) {
            interact(player, GameObjects.findOrNull(landslide, "godwars_prison_landslide") ?: return, "Climb-over", world)
        }
    }

    /**
     * Real players go first
     */
    private fun waiting(): Boolean {
        val bank = Areas["zaros_chamber"]
        return bank.toZones(0).any { zone -> Players.at(zone).any { !it.isBot && it.tile in bank } } && Nex.players().none { !it.isBot }
    }

    private fun fight(player: Player, nex: NPC, world: BotWorld) {
        val room = Room(player, nex)
        if (player["nex_imprisoned", false]) {
            player["nex_bot_prison"] = player.tile.id
            player["nex_bot_prison_until"] = GameLoop.tick + 10
        }
        val target = target(player, nex, room)
        if (target == null && engaged(player) != null) {
            // Nothing should land on her while she siphons
            player.mode = EmptyMode
        }
        NexBots.record(player, nex, "${target?.id} ${player.mode::class.simpleName}")
        if (player.stunned) {
            return
        }
        val stalagmite = rescue(player, room)
        if (stalagmite != null) {
            if (player.mode !is PlayerOnObjectInteract) {
                interact(player, stalagmite, "Attack", world)
            }
            return
        }
        val costs = reachable(player, world).mapValues { (tile, steps) -> cost(tile, room, player, target) + steps * STEP_COST }
        val current = costs.getValue(player.tile)
        val inRange = target != null && inRange(player.tile, target, player.attackRange)
        val (best, cost) = costs.minBy { it.value }
        if (inRange && current - cost < DANGEROUS && player.remaining("action_delay") <= 1) {
            attack(player, target!!, world)
            return
        }
        val heading = player.steps.destination.takeIf { player.mode is Movement && player.steps.isNotEmpty() }
        val headingCost = if (heading == null) null else costs[player.tile.copy(heading.x, heading.y)]
        if (headingCost != null && headingCost - cost < COMMITMENT && current - headingCost >= MARGIN) {
            // Already on the way to somewhere just as good
            return
        }
        if (best != player.tile && current - cost >= MARGIN) {
            player["nex_bot_heading"] = best
            world.execute(player, Walk(best.x, best.y))
            return
        }
        if (inRange) {
            // Attacking from further away would walk through whatever is in between
            attack(player, target!!, world)
        }
    }

    private fun attack(player: Player, target: NPC, world: BotWorld) {
        if (engaged(player) != target) {
            world.execute(player, InteractNPC(target.index, target.def(player).options.indexOf("Attack") + 1))
        }
    }

    private fun engaged(player: Player) = (player.mode as? CombatMovement)?.target ?: (player.mode as? PlayerOnNPCInteract)?.target

    /**
     * The mage she has called on, then blood reavers, then Nex unless she's healing from damage
     */
    private fun target(player: Player, nex: NPC, room: Room): NPC? {
        if (nex.dead || room.phase == "intro") {
            return null
        }
        if (nex["nex_barrier", false]) {
            return room.npcs.firstOrNull { it["nex_exposed", false] && !it.dead }
        }
        val reaver = room.npcs.filter { it.id == "blood_reaver" && !it.dead && it["nex_summoned", false] }.minByOrNull { it.tile.distanceTo(player.tile) }
        return reaver ?: nex.takeIf { !it["nex_siphoning", false] }
    }

    /**
     * An icicle to break if this is one of the closest to a trapped team-mate
     */
    private fun rescue(player: Player, room: Room): GameObject? {
        if (room.phase != "ice") {
            return null
        }
        val trapped = room.players.firstOrNull { it != player && it["nex_imprisoned", false] } ?: return null
        val closest = room.players.filter { it != trapped && it.isBot && !it.stunned }.sortedBy { it.tile.distanceTo(trapped.tile) }.take(RESCUERS)
        if (player !in closest) {
            return null
        }
        return trapped.tile.toCuboid(1).mapNotNull { GameObjects.findOrNull(it, "nex_prison_stalagmite") }.minByOrNull { it.tile.distanceTo(player.tile) }
    }

    private fun takeSupplies(bot: Bot, world: BotWorld, frame: BehaviourFrame) {
        val player = bot.player
        if (player.inventory.spaces < TAKE_SPACES || !player.hasBeastOfBurden() || player.beastOfBurden.isEmpty()) {
            return
        }
        takeAll.update(bot, world, frame)
    }

    private fun interact(player: Player, target: GameObject, option: String, world: BotWorld) {
        val index = target.def(player).options?.indexOf(option) ?: return
        world.execute(player, InteractObject(target.intId, target.x, target.y, index + 1))
    }

    /**
     * What can be seen of the fight
     */
    private class Room(player: Player, val nex: NPC) {
        val phase = nex["nex_phase", ""]
        val centre = nex.tile.add(1, 1)
        val npcs = NPCs.at(nex.tile.regionLevel)
        val players = Nex.players()
        val others = players.filter { it != player }.map { heading(it) }
        val target = nex.target?.tile
        val dark = phase == "shadow" && nex.hasClock("nex_dark")
        val dying = nex.dead || nex.levels.get(Skill.Constitution) < WRATH_HEALTH && phase == "zaros"
        val sacrifice = phase == "blood" && player.softTimers.contains("colour_overlay")
        val traps = traps(player)
        val prison = if (GameLoop.tick < player["nex_bot_prison_until", 0]) Tile(player["nex_bot_prison", 0]) else null
    }

    /**
     * Where [player] is, or is about to be if they're a bot. Otherwise those next to each other would all pick the
     * same free tile and go back and forth together.
     */
    private fun heading(player: Player): Tile {
        val walking = player.isStandIn && player.mode is Movement && player.mode !is CombatMovement && player.mode !is Interact
        return if (walking) player["nex_bot_heading"] ?: player.tile else player.tile
    }

    /**
     * Shadows on the floor, they erupt just after fading
     */
    private fun traps(player: Player): Set<Int> {
        val seen: MutableMap<Int, Int> = player.getOrPut("nex_bot_traps") { mutableMapOf() }
        for (tile in player.tile.toCuboid(TRAP_RADIUS)) {
            if (GameObjects.findOrNull(tile, "nex_shadow_trap") != null) {
                seen[tile.id] = GameLoop.tick
            }
        }
        seen.values.removeIf { GameLoop.tick - it > 2 }
        return seen.keys
    }

    /**
     * How dangerous it is to stand on [tile], in roughly the damage which would be taken there
     */
    private fun cost(tile: Tile, room: Room, player: Player, target: NPC?): Int {
        var cost = 0
        val distance = tile.distanceTo(room.centre)
        if (tile == room.prison) {
            cost += 1000
        }
        if (target != null && !inRange(tile, target, player.attackRange)) {
            cost += 100 + tile.distanceTo(target.tile) * STEP_COST * 2
        }
        // In reach of her claws
        if (distance <= 2) {
            cost += 100
        } else if (distance == 3) {
            cost += 20
        }
        if (room.others.any { it.within(tile, 1) }) {
            // Splashes, the virus and icicles all reach those next to each other
            cost += 25
        }
        when (room.phase) {
            "smoke" -> {
                if (onWalkway(tile)) {
                    cost += 300
                }
            }
            "shadow" -> {
                if (distance <= 10) {
                    cost += Nex.MAX_HIT / (distance - 1).coerceAtLeast(1)
                }
                if (room.dark && distance <= 3) {
                    cost += 300
                }
                if (tile.id in room.traps) {
                    cost += 1000
                }
            }
            "blood" -> {
                if (room.target != null && room.target != player.tile && room.target.within(tile, 1)) {
                    cost += 80
                }
                if (room.sacrifice && distance <= 10) {
                    cost += if (distance <= 9) 1000 - distance * 50 else 100
                }
            }
            "ice" -> if (distance <= 2) {
                cost += 200
            }
        }
        if (room.dying && distance <= 6) {
            cost += 400 - distance * 20
        }
        return cost
    }

    /**
     * She dashes down one of the four walkways after vanishing, there's no telling which
     */
    private fun onWalkway(tile: Tile): Boolean {
        val x = tile.x - centre.x
        val y = tile.y - centre.y
        return x in -1..1 && y in -12..12 || y in -1..1 && x in -12..12
    }

    private fun inRange(tile: Tile, target: NPC, range: Int): Boolean {
        val size = target.size
        val nearest = Tile(tile.x.coerceIn(target.tile.x, target.tile.x + size - 1), tile.y.coerceIn(target.tile.y, target.tile.y + size - 1), tile.level)
        return nearest != tile &&
            tile.within(nearest, range) &&
            get<LineValidator>().hasLineOfSight(tile.level, tile.x, tile.y, target.tile.x, target.tile.y, 1, size, size)
    }

    /**
     * Number of steps to every tile close enough to walk to
     */
    private fun reachable(player: Player, world: BotWorld): Map<Tile, Int> {
        val area = Areas["nex_chamber"]
        val start = player.tile
        val steps = linkedMapOf(start to 0)
        val queue = ArrayDeque<Tile>()
        queue.add(start)
        while (queue.isNotEmpty()) {
            val tile = queue.removeFirst()
            val count = steps.getValue(tile)
            if (count >= MAX_STEPS) {
                continue
            }
            for (x in -1..1) {
                for (y in -1..1) {
                    if (x == 0 && y == 0) {
                        continue
                    }
                    val next = tile.add(x, y)
                    if (next !in steps && next in area && world.canTravel(tile, x, y)) {
                        steps[next] = count + 1
                        queue.add(next)
                    }
                }
            }
        }
        return steps
    }

    private val centre = Tile(2925, 5203)
    private val landslide = Tile(2908, 5202)
    private val takeAll = BotInterfaceOption("Take BoB", "familiar_details:take_bob_items")
    private const val MAX_STEPS = 24
    private const val TRAP_RADIUS = 6
    private const val STEP_COST = 3
    private const val MARGIN = 15
    private const val COMMITMENT = 45
    private const val DANGEROUS = 90
    private const val RESCUERS = 2
    private const val FAMILIAR_MINUTES = 30
    private const val TAKE_SPACES = 10
    private const val WRATH_HEALTH = 2500
}

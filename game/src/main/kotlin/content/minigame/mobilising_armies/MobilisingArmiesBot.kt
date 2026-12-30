package content.minigame.mobilising_armies

import content.bot.Bot
import content.bot.BotManager
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.game
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.InstructionHandlers
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.data.AccountManager
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.network.client.DummyClient
import world.gregs.voidps.network.client.instruction.InteractInterface
import world.gregs.voidps.network.client.instruction.InteractInterfaceNPC
import world.gregs.voidps.network.client.instruction.InteractInterfaceTile
import world.gregs.voidps.network.client.instruction.InteractNPC
import world.gregs.voidps.network.client.instruction.InteractObject
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import java.io.File
import kotlin.math.abs

/**
 * Commanders for the seats of a battle no player took, so a battle can start with one player waiting
 * (mobilisingArmies.botFill). [fill] logs a bot in for each empty seat with ten squad contracts, some special units, a
 * rank near the players' and a stake; [MobilisingArmiesGame] seats them like anyone else and they log out when their
 * battle is over.
 *
 * A bot looks the battle over every few ticks and decides what each of its squads should be doing, then gives the
 * orders that differ from what the squads are doing already the way a player does: one click a tick, selecting the
 * squad and then using a command, through the same instructions a client sends. How often it looks, how many orders
 * it gives and how well it picks its fights are set by mobilisingArmies.botDifficulty, a row of mobilising_armies_bots
 * or by default the one that suits the players, see [MobilisingArmiesRating].
 */
class MobilisingArmiesBot(private val accounts: AccountManager, private val handlers: InstructionHandlers) : Script {

    /**
     * A click waiting to be made: a [command] for [squad], or a special unit when there is none
     */
    private class Order(val squad: NPC?, val command: String, val npc: NPC? = null, val obj: GameObject? = null, val tile: Tile? = null, val index: Int = -1, val victim: String = "") {
        var tries = 0
    }

    /**
     * What a bot remembers between looks at the battle
     */
    private class Mind {
        val orders = ArrayDeque<Order>()
        var think = 0
        var greeted = false
        var farewell = false
        var kills = 0
        var engaged = false
        var rival = ""
        var rivalUntil = 0
        var victim = ""
        var terrain: List<Tile>? = null

        // Where each squad was last sent and the tick each squad pulled out of the fighting sits out until, by squad index
        val sent = mutableMapOf<Int, Tile>()
        val resting = mutableMapOf<Int, Int>()
    }

    /**
     * The battle as a bot sees it on one look, [jobs] is what it wants each of its squads to be doing in order of importance
     */
    private class Field(val player: Player, val game: NPC, val mind: Mind, val row: RowDefinition) {
        val colour: String = player["mobilising_armies_team", "none"]
        val ticks = game["mobilising_armies_ticks", 0]
        val own: List<NPC>
        val enemies: List<NPC>
        val tent: Tile
        val rally: Tile
        val jobs = LinkedHashMap<NPC, Order>()
        private val scenario = Rows.get("mobilising_armies_scenarios.${game["mobilising_armies_scenario", "conflict"]}")

        init {
            val (mine, theirs) = Squads.squads(game).partition { it["mobilising_armies_team", ""] == colour }
            own = mine.sortedBy { it["mobilising_armies_slot", 0] }
            enemies = theirs
            tent = tent(colour)
            // A little way out from the tent towards the middle of the island
            val x = game.tile.x + 32 - tent.x
            val y = game.tile.y + 32 - tent.y
            rally = if (abs(y) >= abs(x)) tent.addY(if (y > 0) RALLY else -RALLY) else tent.addX(if (x > 0) RALLY else -RALLY)
        }

        /**
         * Where the command tent of [colour]'s army stands
         */
        fun tent(colour: String): Tile = spot(scenario.tileList("tents")[scenario.stringList("teams").indexOf(colour).coerceAtLeast(0)])

        /**
         * Where [tile] of the scenario's island is in this battle's copy of it
         */
        fun spot(tile: Tile): Tile = game.tile.add(tile.delta(Region(scenario.int("region")).tile))

        fun move(squad: NPC, tile: Tile) {
            jobs[squad] = Order(squad, "move", tile = tile)
        }
    }

    init {
        timerStart("mobilising_armies_bot") { 1 }

        timerTick("mobilising_armies_bot") { act() }
    }

    private fun Player.act(): Int {
        val game = game()
        val mind: Mind? = get("mobilising_armies_bot_mind")
        if (game == null || mind == null) {
            // The battle is over, or never began
            val player = this
            Script.launch {
                accounts.logout(player, false)
            }
            return Timer.CANCEL
        }
        // Whatever a new account is told when it logs in would hold the battle's screens up
        closeDialogue()
        if (get("mobilising_armies_settled", false) || game["mobilising_armies_over", false]) {
            if (!mind.farewell) {
                mind.farewell = true
                say(if (get("mobilising_armies_winner", false)) "won" else "lost")
            }
            return Timer.CONTINUE
        }
        // Nothing can be done until the loading card has gone
        if (!interfaces.contains("mobilising_armies_status_overlay")) {
            return Timer.CONTINUE
        }
        if (!mind.greeted) {
            mind.greeted = true
            say("start")
        }
        val kills = get("mobilising_armies_squads_defeated", 0)
        if (kills > mind.kills) {
            mind.kills = kills
            say("kill")
        }
        if (mind.orders.isNotEmpty()) {
            click(mind)
            return Timer.CONTINUE
        }
        val ticks = game["mobilising_armies_ticks", 0]
        if (ticks < mind.think) {
            return Timer.CONTINUE
        }
        val row = Rows.getOrNull("mobilising_armies_bots.${get("mobilising_armies_bot_difficulty", Settings["mobilisingArmies.botDifficulty", "normal"])}") ?: Rows.get("mobilising_armies_bots.normal")
        mind.think = ticks + row.int("think_ticks") + random.nextInt(row.int("think_jitter") + 1)
        plan(Field(this, game, mind, row))
        return Timer.CONTINUE
    }

    /**
     * Makes the next click of the order at the front of the queue: the squad is selected first, the command follows
     * a tick later
     */
    private fun Player.click(mind: Mind) {
        val order = mind.orders.first()
        val squad = order.squad
        if (squad != null) {
            if (squad["mobilising_armies_life_points", 0] <= 0 || SpecialUnits.distracted(squad) || order.tries++ > SELECT_TRIES) {
                mind.orders.removeFirst()
                return
            }
            if (get("mobilising_armies_selected", -1) != squad.index) {
                handlers.handle(this, InteractNPC(squad.index, squad.def(this).options.indexOf("Select") + 1))
                return
            }
        }
        mind.orders.removeFirst()
        val npc = order.npc
        val obj = order.obj
        val tile = order.tile
        when {
            order.command == "attack" && npc != null -> handlers.handle(this, InteractNPC(npc.index, npc.def(this).options.indexOf("Attack-Squad") + 1))
            order.command == "glider" && npc != null -> {
                val component = InterfaceDefinitions.getComponent("mobilising_armies_side_special", "glider") ?: return
                handlers.handle(this, InteractInterfaceNPC(npc.index, component.id shr 16, component.id and 0xffff, -1, -1))
            }
            order.command == "move" && squad != null && tile != null -> {
                mind.sent[squad.index] = tile
                use("mobilising_armies_side_command", "button2", tile)
            }
            obj != null -> {
                val option = obj.def(this).optionsIndex(order.command)
                // A cave can run dry or a fissure empty between deciding and clicking
                if (option != -1 && GameObjects.getLayer(obj.tile, ObjectLayer.GROUND)?.id == obj.id) {
                    handlers.handle(this, InteractObject(obj.intId, obj.tile.x, obj.tile.y, option + 1))
                }
            }
            tile != null -> use("mobilising_armies_side_special", order.command, tile)
        }
    }

    /**
     * An interface button used on the ground
     */
    private fun Player.use(id: String, component: String, tile: Tile) {
        val definition = InterfaceDefinitions.getComponent(id, component) ?: return
        handlers.handle(this, InteractInterfaceTile(tile.x, tile.y, definition.id shr 16, definition.id and 0xffff, -1, -1))
    }

    /**
     * Now and then a bot has something to say for itself with the battle's quick chat
     */
    private fun Player.say(event: String) {
        val row = Rows.get("mobilising_armies_bot_chat.$event")
        if (random.nextInt(100) >= row.int("chance")) {
            return
        }
        val definition = InterfaceDefinitions.getComponent("mobilising_armies_chat", "text${row.intList("phrases").random(random) + 1}") ?: return
        val options: Array<String?> = definition.options ?: definition.getOrNull("options") ?: return
        handlers.handle(this, InteractInterface(definition.id shr 16, definition.id and 0xffff, -1, -1, options.indexOf("Select")))
    }

    /**
     * Decides what every squad should be doing and queues orders for the first few that aren't doing it
     */
    private fun plan(field: Field) {
        if (field.own.isEmpty()) {
            return
        }
        when (field.game["mobilising_armies_scenario", "conflict"]) {
            "siege" -> siege(field)
            "hoard" -> hoard(field)
            "rescue" -> rescue(field)
            else -> conflict(field)
        }
        withdraw(field)
        // A squad with its hands full loses what it carries when it is given something else to do. One a distractor stopped
        // on the way still has it, but won't bring it home unless it is sent again.
        field.jobs.keys.removeAll { ((it.contains("mobilising_armies_tzhaar") || it.contains("mobilising_armies_carrying")) && it["mobilising_armies_order", "idle"] in hauling) || SpecialUnits.distracted(it) }
        val mind = field.mind
        val special = special(field)
        if (special != null) {
            mind.orders.add(special)
        }
        mind.orders.addAll(field.jobs.values.filter { !done(it, mind) }.take(field.row.int("orders")))
    }

    /**
     * Whether the squad of [order] is already doing as it says
     */
    private fun done(order: Order, mind: Mind): Boolean {
        val squad = order.squad ?: return false
        val current = squad["mobilising_armies_order", "idle"]
        val obj = order.obj
        return when {
            order.command == "attack" -> (current == "attack" || current == "retaliate") && Squads.target(squad) == order.npc
            order.command == "move" -> squad.tile == order.tile || (current == "move" && mind.sent[squad.index] == order.tile)
            obj == null -> false
            order.command == "Attack" && obj.id == "mobilising_armies_catapult" -> current == "catapult" && squad.get<GameObject>("mobilising_armies_object") == obj
            order.command == "Attack" -> current == "wall"
            order.command == "Collect" && order.index != -1 -> current == "gold" && squad["mobilising_armies_cave", -1] == order.index
            order.command == "Collect" -> current == "collect" && squad.get<GameObject>("mobilising_armies_object")?.id == obj.id
            order.command == "Rescue" -> current == "rescue" && squad["mobilising_armies_fissure", -1] == order.index
            order.command == "Steal" -> current == "steal" && squad["mobilising_armies_victim", ""] == order.victim
            else -> false
        }
    }

    /**
     * Conflict: the army gathers a little way out from its tent, then goes for the enemy together
     */
    private fun conflict(field: Field) {
        val mind = field.mind
        if (field.row.bool("regroup") && !mind.engaged) {
            val contact = field.own.any { squad -> field.enemies.any { it.tile.distanceTo(squad.tile) <= CONTACT } }
            val gathered = field.own.count { it.tile.distanceTo(field.rally) <= GATHERED } * 10 >= field.own.size * 8
            if (!contact && !gathered && field.ticks < RALLY_TICKS) {
                for (squad in field.own) {
                    field.move(squad, muster(field, squad))
                }
                return
            }
            mind.engaged = true
        }
        fight(field, field.own, field.enemies)
    }

    /**
     * Siege: the two quickest squads fetch the catapult's parts and the quickest few then keep it in rocks, the rest
     * batter the wall facing their tent but for a few who see off enemy squads and go for enemy catapults.
     * A squad waits where it handed over, so each trip is an order of its own.
     */
    private fun siege(field: Field) {
        val game = field.game
        val colour = field.colour
        val piles: List<GameObject> = game["mobilising_armies_piles", emptyList()]
        val wall = game["mobilising_armies_walls", emptyList<GameObject>()].minByOrNull { it.tile.distanceTo(field.tent) }
        val missing = Tables.get("mobilising_armies_siege_parts").rows().map { it.rowId }.filter { it != "rocks" && !game["mobilising_armies_part_${it}_$colour", false] }.toMutableList()
        val built = game.contains("mobilising_armies_catapult_$colour") || game["mobilising_armies_catapult_due_$colour", 0] > 0
        val haulers = field.own.sortedBy { pace(it) }.take(if (built) field.row.int("loaders") else HAULERS)
        val body = field.own.toMutableList()
        val free = mutableListOf<NPC>()
        for (squad in haulers) {
            val fetching = if (squad["mobilising_armies_order", "idle"] == "collect") squad.get<GameObject>("mobilising_armies_object")?.id?.removePrefix("mobilising_armies_pile_of_") else null
            if (fetching != null && (missing.remove(fetching) || (fetching == "rocks" && built))) {
                body.remove(squad)
            } else {
                free.add(squad)
            }
        }
        // Back from a trip and idle, or not sent yet
        for (squad in free) {
            // Rocks brought before the catapult stands are wasted
            val kind = missing.removeFirstOrNull() ?: if (built) "rocks" else continue
            val pile = piles.filter { it.id == "mobilising_armies_pile_of_$kind" }.minByOrNull { it.tile.distanceTo(squad.tile) } ?: continue
            field.jobs[squad] = Order(squad, "Collect", obj = pile)
            body.remove(squad)
        }
        val guards = body.takeLast(field.row.int("guards"))
        val own: GameObject? = game["mobilising_armies_catapult_$colour"]
        // The armies stand side by side at the castle, a fight there is only picked with squads that have started one
        val threats = threats(field, emptyList()) + field.enemies.filter { own != null && it["mobilising_armies_order", "idle"] == "catapult" && it.get<GameObject>("mobilising_armies_object") == own }
        val stage = wall?.nearestTo(field.tent)?.let { near ->
            val x = field.tent.x - near.x
            val y = field.tent.y - near.y
            if (abs(x) >= abs(y)) near.addX(if (x > 0) STAGE else -STAGE) else near.addY(if (y > 0) STAGE else -STAGE)
        }
        val others = MobilisingArmiesGame.playing(game).filter { it != colour }
        // The guards go for the catapult of whichever army is further through its wall, and whoever keeps it in rocks
        val leader = others.minByOrNull { wall(field, it) }?.takeIf { wall(field, it) < wall(field, colour) }
        val catapult: GameObject? = game["mobilising_armies_catapult_$leader"]
        val loaders = field.enemies.filter { it["mobilising_armies_team", ""] == leader && it["mobilising_armies_order", "idle"] == "collect" }
        for (squad in body) {
            val attacker = field.enemies.firstOrNull { Squads.target(it) == squad && Squads.inReach(squad, it) }
            when {
                squad in guards && threats.isNotEmpty() -> fight(field, listOf(squad), threats)
                squad in guards && catapult != null -> field.jobs[squad] = Order(squad, "Attack", obj = catapult)
                squad in guards && loaders.isNotEmpty() -> fight(field, listOf(squad), loaders)
                // They keep out of the mages' reach until they are needed
                squad in guards && field.row.bool("regroup") -> field.move(squad, post(field, squad, field.rally))
                // A squad at the wall doesn't strike back by itself
                field.row.bool("regroup") && attacker != null -> field.jobs[squad] = Order(squad, "attack", npc = attacker)
                wall == null -> continue
                // The castle's mages strike every stack of squads once a round, so the squads go at the wall as one stack
                squad["mobilising_armies_order", "idle"] == "wall" || !field.row.bool("regroup") || squad.tile == stage -> field.jobs[squad] = Order(squad, "Attack", obj = wall)
                stage != null -> field.move(squad, stage)
            }
        }
    }

    /**
     * Life points left in the castle wall that faces the tent of [colour]'s army, which crumbles for all to see
     */
    private fun wall(field: Field, colour: String): Int {
        val tent = field.tent(colour)
        val x = tent.x - field.game.tile.x - 32
        val y = tent.y - field.game.tile.y - 32
        val side = if (abs(x) > abs(y)) if (x > 0) "east" else "west" else if (y > 0) {
            "north"
        } else {
            "south"
        }
        return field.game["mobilising_armies_wall_$side", 0]
    }

    /**
     * Hoard: the quickest squads collect together at the nearest cave with gold in it, a few hunt the enemy's
     * collectors and the rest stand guard over their own
     */
    private fun hoard(field: Field) {
        val game = field.game
        val caves: List<GameObject> = game["mobilising_armies_caves", emptyList()]
        val collectors = field.own.sortedBy { pace(it) }.filter { field.ticks >= (field.mind.resting[it.index] ?: 0) }.take(field.row.int("collectors"))
        val current = collectors.filter { it["mobilising_armies_order", "idle"] == "gold" }.groupingBy { it["mobilising_armies_cave", -1] }.eachCount().maxByOrNull { it.value }?.key
        val anchor = collectors.firstOrNull()?.tile ?: field.tent
        // It takes two squads at a cave to get any gold out of it, so they all work the same one until it runs dry or
        // a cave nobody else is emptying is worth the walk: two armies at one cave halve what each takes from it
        val cost = caves.indices.filter { game["mobilising_armies_cave_gold_$it", 0] > 0 }.associateWith { cave ->
            caves[cave].tile.distanceTo(anchor) + CROWD * field.enemies.count { it["mobilising_armies_order", "idle"] == "gold" && it["mobilising_armies_cave", -1] == cave }
        }
        val best = cost.minByOrNull { it.value }?.key
        val index = if (current != null && best != null && cost.getOrDefault(current, Int.MAX_VALUE) - SWITCH <= cost.getValue(best)) current else best
        if (index != null && collectors.size >= Tables.int("mobilising_armies_hoard.squads.amount")) {
            for (squad in collectors) {
                field.jobs[squad] = Order(squad, "Collect", obj = caves[index], index = index)
            }
        }
        val rest = field.own - collectors.toSet()
        // Only one army's collectors are hunted, going for whoever is nearest would fall on the army at the middle cave
        // every time: the army well out in front, otherwise the rival of the moment
        val gold = game["mobilising_armies_gold_${field.colour}", 0]
        val leader = MobilisingArmiesGame.playing(game).filter { it != field.colour }.maxByOrNull { game["mobilising_armies_gold_$it", 0] }
        val rival = if (leader != null && game["mobilising_armies_gold_$leader", 0] >= gold + LEAD) leader else rival(field)
        val prey = field.enemies.filter { it["mobilising_armies_order", "idle"] == "gold" && it["mobilising_armies_team", ""] == rival }
        val strikers = if (prey.isEmpty()) emptyList() else rest.take(field.row.int("strikers"))
        fight(field, strikers, prey)
        // The east and south caves are a dozen tiles apart, so armies collecting at them stand within sight of each
        // other: the guards only go for squads that have started a fight, or they would never stop fighting there
        guard(field, rest - strikers.toSet(), threats(field, emptyList()), caves.getOrNull(index ?: current ?: -1)?.tile ?: field.rally)
    }

    /**
     * Rescue: the quickest squads each carry TzHaar from a fissure of their own, a couple steal from the army in the
     * lead and the rest guard the rescued
     */
    private fun rescue(field: Field) {
        val game = field.game
        val colour = field.colour
        val fissures: List<GameObject> = game["mobilising_armies_fissures", emptyList()]
        val home = field.spot(Rows.get("mobilising_armies_rescue_stock.$colour").tileList("tiles").first())
        val rescuers = field.own.sortedBy { pace(it) }.filter { field.ticks >= (field.mind.resting[it.index] ?: 0) }.take(field.row.int("rescuers"))
        val taken = mutableSetOf<Int>()
        val free = mutableListOf<NPC>()
        for (squad in rescuers) {
            // Mode 6 is a squad waiting at an empty fissure, which could be fetching from another
            val waiting = squad["mobilising_armies_mode", 0] == 6 && field.row.bool("regroup")
            if (squad["mobilising_armies_order", "idle"] == "rescue" && !waiting && taken.add(squad["mobilising_armies_fissure", -1])) {
                continue
            }
            free.add(squad)
        }
        for (squad in free) {
            val index = fissures.indices.filter { it !in taken && fissures[it].id == "mobilising_armies_tzhaar" }.minByOrNull { fissures[it].tile.distanceTo(squad.tile) + fissures[it].tile.distanceTo(home) } ?: continue
            taken.add(index)
            field.jobs[squad] = Order(squad, "Rescue", obj = fissures[index], index = index)
        }
        val rest = field.own - rescuers.toSet()
        // Armies level in the lead are picked between by chance and the pick kept to while it stays level: taking the
        // first of them would rob the same army every time
        val others = MobilisingArmiesGame.playing(game).filter { it != colour }
        val most = others.maxOfOrNull { game["mobilising_armies_tzhaar_$it", 0] }
        val level = others.filter { game["mobilising_armies_tzhaar_$it", 0] == most }
        val leader = if (field.mind.victim in level) field.mind.victim else level.randomOrNull(random)
        field.mind.victim = leader ?: ""
        val stock = game.get<List<GameObject>>("mobilising_armies_stock_$leader")?.firstOrNull()
        val thieves = if (leader != null && stock != null && game["mobilising_armies_tzhaar_$leader", 0] + field.row.int("lead") >= game["mobilising_armies_tzhaar_$colour", 0]) rest.take(field.row.int("thieves")) else emptyList()
        for (squad in thieves) {
            field.jobs[squad] = Order(squad, "Steal", obj = stock, victim = leader ?: "")
        }
        val robbers = field.enemies.filter { it["mobilising_armies_order", "idle"] == "steal" && it["mobilising_armies_victim", ""] == colour }
        guard(field, rest - thieves.toSet(), threats(field, rescuers) + robbers, home)
    }

    /**
     * Sends [squads] after [threats], or to stand by [tile] when there are none
     */
    private fun guard(field: Field, squads: List<NPC>, threats: List<NPC>, tile: Tile) {
        if (threats.isNotEmpty()) {
            fight(field, squads, threats)
            return
        }
        for (squad in squads) {
            field.move(squad, post(field, squad, tile))
        }
    }

    /**
     * Enemy squads going for the bot's own or coming close to [squads]
     */
    private fun threats(field: Field, squads: List<NPC>): List<NPC> = field.enemies.filter { enemy ->
        Squads.target(enemy)?.get("mobilising_armies_team", "") == field.colour || squads.any { it.tile.distanceTo(enemy.tile) <= GUARD }
    }

    /**
     * Gives each of [squads] the one of [targets] most worth its while. The squads of a bot that knows its terrain
     * step onto special terrain beside their target first.
     */
    private fun fight(field: Field, squads: List<NPC>, targets: List<NPC>) {
        for (squad in squads) {
            val target = targets.maxByOrNull { value(field, squad, it) } ?: return
            val chance = field.row.int("terrain")
            val perch = if (chance > 0 && random.nextInt(100) < chance) perch(field, squad, target) else null
            if (perch != null) {
                field.move(squad, perch)
            } else {
                field.jobs[squad] = Order(squad, "attack", npc = target)
            }
        }
    }

    /**
     * How good a target [enemy] is for [squad]: near, of the race it beats, weak, already under attack, outnumbered
     */
    private fun value(field: Field, squad: NPC, enemy: NPC): Int {
        val row = field.row
        var score = -squad.tile.distanceTo(enemy.tile) * TILE_VALUE
        val race = race(squad)
        val other = race(enemy)
        if (race.string("beats") == other.rowId) {
            score += row.int("triangle")
        } else if (other.string("beats") == race.rowId) {
            score -= row.int("triangle")
        }
        score += row.int("focus") * (100 - life(enemy)) / 100
        if (field.own.any { it != squad && Squads.target(it) == enemy }) {
            score += row.int("focus") / 2
        }
        val team: String = enemy["mobilising_armies_team", ""]
        score += row.int("numbers") * (field.own.count { it.tile.distanceTo(enemy.tile) <= NEAR } - field.enemies.count { it["mobilising_armies_team", ""] == team && it.tile.distanceTo(enemy.tile) <= GUARD })
        if (team == rival(field)) {
            score += RIVAL_VALUE
        }
        if (Squads.target(enemy)?.get("mobilising_armies_team", "") == field.colour) {
            score += THREAT_VALUE
        }
        // Squads don't chop and change between targets worth about the same
        if (Squads.target(squad) == enemy) {
            score += STICK_VALUE
        }
        return score
    }

    /**
     * Special terrain close by from which [squad] could strike [target], if it isn't doing so from some already
     */
    private fun perch(field: Field, squad: NPC, target: NPC): Tile? {
        if (SquadCombat.onTerrain(squad) && Squads.inReach(squad, target)) {
            return null
        }
        return terrain(field).filter { it.distanceTo(squad.tile) <= PERCH && maxOf(abs(it.x - target.tile.x), abs(it.y - target.tile.y)) <= squad.size }.minByOrNull { it.distanceTo(squad.tile) }
    }

    /**
     * Where [squad] forms up for the advance: in rows across the way to the enemy with the first on the rally point and
     * the rest behind it. Special terrain doesn't lie the same for both armies, one that gathered on it stood nearer
     * the middle of the island than the other.
     */
    private fun muster(field: Field, squad: NPC): Tile {
        val slot = squad["mobilising_armies_slot", 1] - 1
        val back = field.tent.delta(field.rally)
        val x = back.x.coerceIn(-1, 1)
        val y = back.y.coerceIn(-1, 1)
        val across = (slot % ROW - ROW / 2) * 2
        val behind = slot / ROW * 2
        return field.rally.add(abs(y) * across + x * behind, abs(x) * across + y * behind)
    }

    /**
     * Where [squad] waits around [tile]: on special terrain if the bot knows to and there is some, spread out by contract
     */
    private fun post(field: Field, squad: NPC, tile: Tile): Tile {
        val slot = squad["mobilising_armies_slot", 1] - 1
        if (field.row.bool("regroup")) {
            val terrain = terrain(field).filter { it.distanceTo(tile) <= GUARD }.sortedBy { it.distanceTo(tile) }
            if (terrain.isNotEmpty()) {
                return terrain[slot % terrain.size]
            }
        }
        return tile.add((slot % ROW - ROW / 2) * 2, slot / ROW * 2)
    }

    private fun terrain(field: Field): List<Tile> {
        val known = field.mind.terrain
        if (known != null) {
            return known
        }
        val tiles = mutableListOf<Tile>()
        for (x in 0 until 64) {
            for (y in 0 until 64) {
                val tile = field.game.tile.add(x, y)
                if (GameObjects.getLayer(tile, ObjectLayer.GROUND_DECORATION)?.id?.startsWith("mobilising_armies_special_terrain") == true) {
                    tiles.add(tile)
                }
            }
        }
        field.mind.terrain = tiles
        return tiles
    }

    /**
     * Pulls squads that are badly hurt and being struck out of the fighting for a while; one caught where it rests
     * turns on its attacker
     */
    private fun withdraw(field: Field) {
        val limit = field.row.int("retreat")
        if (limit == 0) {
            return
        }
        val mind = field.mind
        for (squad in field.own) {
            val attacker = field.enemies.firstOrNull { Squads.target(it) == squad && Squads.inReach(it, squad) }
            if (field.ticks < (mind.resting[squad.index] ?: 0)) {
                if (attacker == null) {
                    field.move(squad, post(field, squad, field.rally))
                } else if (squad.tile.distanceTo(field.rally) <= GATHERED) {
                    field.jobs[squad] = Order(squad, "attack", npc = attacker)
                }
            } else if (attacker != null && life(squad) < limit && squad.tile.distanceTo(field.rally) > GATHERED && field.own.size > 1) {
                mind.resting[squad.index] = field.ticks + REST_TICKS
                field.move(squad, post(field, squad, field.rally))
            }
        }
    }

    /**
     * The enemy army the bot has it in for at the moment. The army in the lead draws the most attention but nobody is
     * singled out for long, so three bots don't all set upon the same commander.
     */
    private fun rival(field: Field): String {
        val mind = field.mind
        val game = field.game
        val others = MobilisingArmiesGame.playing(game) - field.colour
        if (others.isEmpty()) {
            return ""
        }
        if (mind.rival !in others || field.ticks >= mind.rivalUntil) {
            mind.rivalUntil = field.ticks + RIVAL_TICKS + random.nextInt(RIVAL_TICKS)
            val siege = game["mobilising_armies_scenario", ""] == "siege"
            val weights = others.map { RIVAL_WEIGHT + game["mobilising_armies_gold_$it", 0] / GOLD_WEIGHT + game["mobilising_armies_tzhaar_$it", 0] + if (siege) (Tables.int("mobilising_armies_siege.wall_life.amount") - wall(field, it)) / WALL_WEIGHT else 0 }
            var roll = random.nextInt(weights.sum())
            mind.rival = others[weights.indexOfFirst { weight -> (roll - weight).also { roll = it } < 0 }.coerceAtLeast(0)]
        }
        return mind.rival
    }

    /**
     * A special unit worth using now, if the bot has it: a distractor on squads closing in, a cannon down a line of
     * squads, a chinchompa among squads standing together, a glider at the strongest heavy squad about or a barricade
     * between squads closing in and those busy with the scenario. Never where it would catch the bot's own squads.
     */
    private fun special(field: Field): Order? {
        val player = field.player
        if (random.nextInt(100) >= field.row.int("specials")) {
            return null
        }
        val near = field.enemies.filter { enemy -> field.own.any { it.tile.distanceTo(enemy.tile) <= NEAR } }
        if (near.isEmpty()) {
            return null
        }
        val still = near.filter { it.mode == EmptyMode }
        val advancing = near.filter { it.mode != EmptyMode && Squads.target(it)?.get("mobilising_armies_team", "") == field.colour }
        if (player["mobilising_armies_distractor", 0] > 0) {
            val tile = cluster(field, advancing, Rows.get("mobilising_armies_special_units.distractor").int("reach"))
            if (tile != null) {
                return Order(null, "distract", tile = tile)
            }
        }
        if (player["mobilising_armies_cannon", 0] > 0) {
            val reach = Rows.get("mobilising_armies_special_units.cannon").int("reach")
            var best: Order? = null
            var most = GROUP - 1
            for (enemy in still) {
                for ((component, direction) in cannons) {
                    // Right behind the squad, a cannon can't stand where one does
                    val tile = when (direction) {
                        Direction.NORTH -> enemy.tile.addY(-1)
                        Direction.EAST -> enemy.tile.addX(-1)
                        Direction.SOUTH -> enemy.tile.addY(enemy.size)
                        else -> enemy.tile.addX(enemy.size)
                    }
                    if (tile.region != enemy.tile.region || (field.own + field.enemies).any { covers(it, tile) }) {
                        continue
                    }
                    val line = (0..reach).map { tile.add(direction.delta.x * it, direction.delta.y * it) }
                    if (field.own.any { squad -> line.any { covers(squad, it) } }) {
                        continue
                    }
                    val struck = field.enemies.count { squad -> line.any { covers(squad, it) } }
                    if (struck > most) {
                        most = struck
                        best = Order(null, component, tile = tile)
                    }
                }
            }
            if (best != null) {
                return best
            }
        }
        if (player["mobilising_armies_chinchompa", 0] > 0) {
            val tile = cluster(field, still, Rows.get("mobilising_armies_special_units.chinchompa").int("reach"))
            if (tile != null) {
                return Order(null, "mine", tile = tile)
            }
        }
        if (player["mobilising_armies_glider", 0] > 0) {
            val target = near.filter { it["mobilising_armies_type", ""].endsWith("heavy") }.maxByOrNull { it["mobilising_armies_life_points", 0] }
            if (target != null) {
                return Order(null, "glider", npc = target)
            }
        }
        val busy = field.own.filter { it["mobilising_armies_order", "idle"] in objectives }
        if (player["mobilising_armies_barricade", 0] > 0 && busy.isNotEmpty() && advancing.size >= GROUP) {
            val from = centre(busy.map { it.tile })
            val to = centre(advancing.map { it.tile })
            val x = to.x - from.x
            val y = to.y - from.y
            val distance = maxOf(abs(x), abs(y))
            if (distance > BARRICADE * 2) {
                // Across the way they are coming, a few tiles out
                return Order(null, if (abs(x) >= abs(y)) "barricade1" else "barricade2", tile = from.add(x * BARRICADE / distance, y * BARRICADE / distance))
            }
        }
        return null
    }

    /**
     * The tile of whichever of [squads] has the most of them within [reach], when that is a few and none of the bot's own
     */
    private fun cluster(field: Field, squads: List<NPC>, reach: Int): Tile? {
        val centre = squads.maxByOrNull { squad -> squads.count { it.tile.distanceTo(squad.tile) <= reach } } ?: return null
        if (squads.count { it.tile.distanceTo(centre.tile) <= reach } < GROUP || field.own.any { it.tile.distanceTo(centre.tile) <= reach + 2 }) {
            return null
        }
        return centre.tile
    }

    private fun centre(tiles: List<Tile>) = Tile(tiles.sumOf { it.x } / tiles.size, tiles.sumOf { it.y } / tiles.size, tiles.first().level)

    private fun covers(squad: NPC, tile: Tile) = tile.x in squad.tile.x until squad.tile.x + squad.size && tile.y in squad.tile.y until squad.tile.y + squad.size

    private fun race(squad: NPC) = Rows.get("mobilising_armies_races.${Rows.get("mobilising_armies_squads.${squad["mobilising_armies_type", "dwarf_light"]}").string("race")}")

    private fun pace(squad: NPC) = Rows.get("mobilising_armies_squads.${squad["mobilising_armies_type", "dwarf_light"]}").int("ticks_per_tile")

    /**
     * Percentage of its life points [squad] has left
     */
    private fun life(squad: NPC) = squad["mobilising_armies_life_points", 0] * 100 / Rows.get("mobilising_armies_squads.${squad["mobilising_armies_type", "dwarf_light"]}").int("life_points")

    companion object {
        private val cannons = mapOf("cannon_n" to Direction.NORTH, "cannon_e" to Direction.EAST, "cannon_s" to Direction.SOUTH, "cannon_w" to Direction.WEST)

        // Orders of squads busy with a scenario's objective
        private val objectives = setOf("wall", "collect", "gold", "rescue")

        // Orders a squad carries something home on
        private val hauling = setOf("collect", "rescue", "steal")

        private val names: List<String> by lazy { File(Settings["bots.names"]).readLines() }

        // TODO estimate: everything below, tuned with MobilisingArmiesBotSimulation
        private const val SELECT_TRIES = 3
        private const val RALLY = 12
        private const val RALLY_TICKS = 150
        private const val CONTACT = 10
        private const val GATHERED = 5
        private const val GUARD = 8
        private const val NEAR = 12
        private const val PERCH = 4
        private const val ROW = 5
        private const val HAULERS = 2
        private const val STAGE = 6
        private const val CROWD = 4
        private const val SWITCH = 8
        private const val LEAD = 5000
        private const val REST_TICKS = 60
        private const val GROUP = 2
        private const val BARRICADE = 4
        private const val TILE_VALUE = 15
        private const val RIVAL_VALUE = 100
        private const val THREAT_VALUE = 150
        private const val STICK_VALUE = 60
        private const val RIVAL_TICKS = 100
        private const val RIVAL_WEIGHT = 10
        private const val GOLD_WEIGHT = 1000
        private const val WALL_WEIGHT = 3000
        private const val RANK_SPREAD = 25
        private const val STAKE_STEP = 100

        /**
         * Logs in a bot commander for each of the [seats] of a battle of [scenario] that [players] leave empty
         * @return the bots, to be seated with the players
         */
        fun fill(scenario: String, players: List<Player>, seats: Int = Rows.get("mobilising_armies_scenarios.$scenario").stringList("teams").size - players.size): List<Player> {
            val rank = if (players.isEmpty()) 0 else players.sumOf { it["mobilising_armies_rank", 0] } / players.size
            val levels = MobilisingArmiesRating.levels(scenario, players, seats)
            return (0 until seats).mapNotNull { seat ->
                val bot = commander(Rows.get("mobilising_armies_scenarios.$scenario").tile("briefing_room"), rank)
                if (levels.isNotEmpty()) {
                    bot?.set("mobilising_armies_bot_difficulty", levels[seat])
                }
                bot
            }
        }

        /**
         * A bot at [tile] ready to command: trained, of about [rank], with ten squads, up to five special units, a
         * formation its rank allows and a stake
         */
        private fun commander(tile: Tile, rank: Int): Player? {
            val accounts: AccountManager = get()
            val name = name() ?: return null
            val player = Player(tile = tile, accountName = name)
            player["bot"] = Bot(player)
            // Only here for the battle, a saved bot of this name keeps what it has
            player["unsaved"] = true
            // As a bot logging in is, without waiting a tick for the login queue
            accounts.setup(player, DummyClient(), 0, viewport = false)
            if (!accounts.index(player)) {
                return null
            }
            accounts.spawn(player, player.client)
            val own = (rank + random.nextInt(-RANK_SPREAD, RANK_SPREAD + 1)).coerceAtLeast(0)
            player["mobilising_armies_rank"] = own
            player["mobilising_armies_tutorial"] = Tables.int("mobilising_armies_battle.tutorial_finished.amount")
            player["mobilising_armies_scenario_unlocked"] = Tables.get("mobilising_armies_scenarios").rows().size
            player["mobilising_armies_formation"] = Tables.get("mobilising_armies_formations").rows().filter { own >= it.int("rank") }.random(random).int("id")
            player.inventory.clear()
            val armies = Tables.get("mobilising_armies_bot_armies").rows()
            var roll = random.nextInt(armies.sumOf { it.int("weight") })
            val army = armies.first { army -> (roll - army.int("weight")).also { roll = it } < 0 }
            for (type in army.stringList("squads")) {
                player.inventory.add(Rows.get("mobilising_armies_squads.$type").item("contract"))
            }
            val units = Tables.get("mobilising_armies_special_units").rows()
            for (unit in units) {
                player["mobilising_armies_${unit.rowId}"] = 0
            }
            val owned = random.nextInt(Tables.int("mobilising_armies_costs.special_unit_limit.amount") + 1)
            repeat(owned) {
                player.inc("mobilising_armies_${units.random(random).rowId}")
            }
            if (owned > 0) {
                player.inventory.add("special_unit_contract")
            }
            val limit = Tables.get("mobilising_armies_ranks").rows().last { own >= it.int("rank") }.int("stake")
            val stake = random.nextInt(limit / STAKE_STEP + 1) * STAKE_STEP
            player["mobilising_armies_investment_credits"] = stake
            player["mobilising_armies_stake"] = stake
            player["mobilising_armies_bot_mind"] = Mind()
            player.softTimers.start("mobilising_armies_bot")
            return player
        }

        /**
         * A name from the bots' own list that nobody online or logging in has
         */
        private fun name(): String? {
            val loading = get<BotManager>().loading
            if (Settings["bots.numberedNames", false]) {
                return (1..Short.MAX_VALUE).asSequence().map { "Bot $it" }.firstOrNull { Players.findByAccount(it) == null && it !in loading }
            }
            val prefix = Settings["bots.namePrefix", ""].trim('"')
            return names.shuffled(random).map { "$prefix$it" }.firstOrNull { it.length <= 12 && Players.findByAccount(it) == null && it !in loading }
        }
    }
}

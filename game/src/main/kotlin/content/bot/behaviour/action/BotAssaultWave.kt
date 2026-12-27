package content.bot.behaviour.action

import content.bot.behaviour.BotWorld
import content.bot.isBot
import content.entity.combat.target
import content.entity.effect.stunned
import content.minigame.barbarian_assault.AssaultTeam
import content.minigame.barbarian_assault.PenanceRunners
import content.minigame.barbarian_assault.PenanceWave
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItem
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.instruction.InteractFloorItem
import world.gregs.voidps.network.client.instruction.InteractInterface
import world.gregs.voidps.network.client.instruction.InteractInterfaceItem
import world.gregs.voidps.network.client.instruction.InteractInterfaceNPC
import world.gregs.voidps.network.client.instruction.InteractInterfacePlayer
import world.gregs.voidps.network.client.instruction.InteractNPC
import world.gregs.voidps.network.client.instruction.Walk
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.math.sign

/**
 * What a bot does with its next tick of a wave. Only goes by what a player could know: what their partner has called out,
 * and what can be seen in the arena.
 *
 * - Attackers wear the arrows called for and shoot the nearest fighter or ranger, holding fire while the call is changing.
 * - Defenders keep the called bait on a trail to the eastern trap, mend it, and turn back runners which get past.
 * - Collectors pick up the called eggs and fire them at whatever is left, runners first.
 * - Healers keep feeding Penance healers, those which aren't poisoned first, and heal whoever is hurt.
 *
 * Once only the Queen is left everybody passes eggs around until she's dead.
 */
class BotAssaultWave(private val player: Player, private val wave: PenanceWave, private val world: BotWorld) {
    private val role = wave.role(player) ?: ""
    private val inventory = player.inventory

    /**
     * What this role has been told to do, null when nobody has called anything out
     */
    private val call: String? = wave.heard[role]
    private val free: Boolean
        get() = player.mode is EmptyMode

    /**
     * A target is still remembered after it's gone
     */
    private val fighting: Boolean
        get() = !free && player.target in wave.penance

    fun play() {
        if (wave.over || wave.ticks < LANDED_TICKS || role == "") {
            return
        }
        tell()
        unstick()
        if (recover()) {
            return
        }
        if (wave.queen != null && wave.cleared) {
            omega()
            return
        }
        if (glory()) {
            return
        }
        when (role) {
            "attacker" -> attack()
            "defender" -> defend()
            "collector" -> collect()
            "healer" -> heal()
        }
    }

    /**
     * Calls out what the partner needs to know a few seconds after it changes, and for a medic when hurt
     */
    private fun tell() {
        if (role != "healer" && player !in wave.medics && health(player) < HURT) {
            horn("Medic")
            return
        }
        val partner = Tables.string("barbarian_assault_roles.$role.partner")
        if (partner in wave.heard) {
            player.clear("assault_bot_call")
            return
        }
        val due = player.getOrPut("assault_bot_call") { wave.ticks + random.nextInt(REACTION) }
        if (wave.ticks >= due) {
            horn(Tables.string("barbarian_assault_calls.${wave.calls[partner]}.option"))
        }
    }

    /**
     * Stays beside the Healer while weak, rather than have them chase after
     */
    private fun recover(): Boolean {
        if (role == "healer" || health(player) >= WEAK) {
            return false
        }
        val healer = wave.players("healer").filter { wave.alive(it) }.minByOrNull { it.tile.distanceTo(player.tile) } ?: return false
        if (!healer.tile.within(player.tile, 2)) {
            world.execute(player, Walk(healer.tile.x, healer.tile.y))
        }
        return true
    }

    /**
     * "If your role is done, use the horn of glory". The spare member of the team does so once anyone else's call is late.
     */
    private fun glory(): Boolean {
        if (wave.queen != null || wave.ticks % CALL_TICKS < LATE_TICKS || spare() != player) {
            return false
        }
        val role = AssaultTeam.ROLES.firstOrNull { it !in wave.heard } ?: return false
        if (fighting) {
            player.mode = EmptyMode
        }
        if (free) {
            if (player.hasOpen("horn_of_glory")) {
                BotBarbarianAssault.click(world, player, "horn_of_glory", wave.calls.getValue(role), "Call")
            } else {
                use("horn_of_glory", "Call")
            }
        }
        return true
    }

    /**
     * Somebody whose role is shared, as far as there is anyone
     */
    private fun spare(): Player? = wave.players.filter { it.isBot && wave.alive(it) }.maxByOrNull { member -> wave.players(wave.role(member) ?: "").size }

    private fun horn(option: String) {
        option(slot { it.id.startsWith("${role}_horn") }, option)
    }

    /**
     * Gives up on anything which hasn't got them anywhere, such as a path somebody is standing in
     */
    private fun unstick() {
        if (free || fighting || player["assault_bot_tile", -1] != player.tile.id) {
            player["assault_bot_tile"] = player.tile.id
            player["assault_bot_moved"] = wave.ticks
        } else if (wave.ticks - player["assault_bot_moved", wave.ticks] > STUCK_TICKS) {
            player.mode = EmptyMode
        }
    }

    private fun attack() {
        if (wave.finished("fighter") && wave.finished("ranger")) {
            help()
            return
        }
        if (inventory.contains(BOW)) {
            option(inventory.indexOf(BOW), "Wield")
            return
        }
        val arrow = call?.let { Tables.item("barbarian_assault_calls.$it.arrow") }
        if (arrow == null) {
            if (fighting) {
                player.mode = EmptyMode
            }
            if (inventory.items.none { it.id.endsWith("_arrow") }) {
                use("attacker_item_machine", "Take-arrows")
            } else {
                stand(24, 40)
            }
            return
        }
        if (player.equipped(EquipSlot.Ammo).id != arrow) {
            val slot = inventory.indexOf(arrow)
            if (slot == -1) {
                use("attacker_item_machine", "Take-arrows")
            } else {
                option(slot, "Wield")
            }
            return
        }
        if (fighting && !(player.target as NPC).dead) {
            return
        }
        val others = wave.players("attacker").filter { it != player }.mapNotNull { it.target }
        val penance = (wave.alive("fighter") + wave.alive("ranger")).filter { !it.stunned }
        val nearest = penance.minByOrNull { it.tile.distanceTo(player.tile) + if (it in others) SHARED else 0 }
        if (nearest == null) {
            stand(24, 40)
        } else {
            world.execute(player, InteractNPC(nearest.index, nearest.def(player).options.indexOf("Attack") + 1))
        }
    }

    private fun defend() {
        val trap = wave.tile(EAST_TRAP)
        val charges = wave.traps.getValue(trap)
        val logs = inventory.count("logs")
        val bait = inventory.items.count { PenanceRunners.isBait(it.id) }
        val runners = wave.alive("runner")
        val escaping = runners.filter { still(it) or (wave.local(it.tile).y <= SOUTH && it.tile.within(player.tile, INTERCEPT)) }.minByOrNull { it.tile.y }
        // Chasing one matters less than having somewhere for the others to go, until it's about to get out
        val baited = wave.bait.any { it.good && it.item.tile.within(trap, 1) }
        when {
            // Food they don't like sends them back where they came from
            escaping != null && (baited || still(escaping) || wave.local(escaping.tile).y <= LEAVING) && turnBack(escaping) -> return
            !free -> return
            bait == 0 -> use("defender_item_machine", "Stock-up")
            !inventory.contains("hammer") && take("hammer", listOf(wave.tile("hammer"))) -> return
            charges == 0 && logs > 0 && inventory.contains("hammer") -> use("runner_trap_broken", "Fix", trap)
            logs < LOGS && (logs == 0 || runners.isEmpty()) && take("logs", wave.arena.tileList("logs").map { wave.tile(it) }) -> return
            wave.finished("runner") -> help()
            call != null && inventory.contains(call) -> lay(call, trap, charges, logs)
            call != null && inventory.spaces < STOCK_SPACES -> dump()
            call != null -> use("defender_item_machine", "Stock-up")
            else -> stand(47, 33)
        }
    }

    /**
     * Two on the trap for them to finish on, then a trail for them to follow there
     */
    private fun lay(bait: String, trap: Tile, charges: Int, logs: Int) {
        for ((offset, amount) in if (wave.queenWave) QUEEN_TRAIL else TRAIL) {
            val tile = wave.tile(offset)
            if (wave.bait.count { it.good && it.item.tile == tile } >= amount || wave.alive("runner").any { stuck(it, tile) }) {
                continue
            }
            if (player.tile == tile) {
                option(inventory.indexOf(bait), "Drop")
            } else {
                world.execute(player, Walk(tile.x, tile.y))
            }
            return
        }
        if (charges == 1 && logs > 0 && inventory.contains("hammer") && wave.alive("runner").none { it.tile.within(trap, CLOSE) }) {
            use("runner_trap_used", "Fix", trap)
        } else {
            stand(47, 33)
        }
    }

    /**
     * Runners walk straight at bait and don't look for a way around, so anything they'd get stuck trying to reach has to go
     */
    private fun turnBack(runner: NPC): Boolean {
        val hidden = wave.bait.filter { stuck(runner, it.item.tile) }.minByOrNull { it.item.tile.distanceTo(player.tile) }
        if (hidden != null) {
            if (inventory.isFull()) {
                option(slot { it.id == hidden.item.id }, "Drop")
            } else {
                pickUp(hidden.item)
            }
            return true
        }
        val slot = slot { PenanceRunners.isBait(it.id) && it.id != wave.calls["defender"] }
        if (slot == -1 || wave.bait.any { !it.good && it.item.tile.within(runner.tile, BAITED) }) {
            return false
        }
        val north = if (wave.queenWave) 30 else 38
        val tile = runner.tile.toCuboid(BAITED)
            .filter { follows(runner.tile, it) && follows(it, wave.tile(Tile(wave.local(it).x, north))) }
            .minByOrNull { it.distanceTo(runner.tile) } ?: return false
        if (player.tile == tile) {
            option(slot, "Drop")
        } else {
            world.execute(player, Walk(tile.x, tile.y))
        }
        return true
    }

    private fun stuck(runner: NPC, bait: Tile) = still(runner) && bait.within(runner.tile, SMELL) && !follows(runner.tile, bait)

    /**
     * Runners are never in one place for long unless something is in their way
     */
    private fun still(runner: NPC): Boolean {
        val seen: MutableMap<Int, Pair<Tile, Int>> = player.getOrPut("assault_bot_runners") { mutableMapOf() }
        val last = seen[runner.index]
        if (last == null || last.first != runner.tile || last.second > wave.ticks) {
            seen[runner.index] = runner.tile to wave.ticks
            return false
        }
        return wave.ticks - last.second > STILL_TICKS
    }

    /**
     * Whether a runner at [from] would get to [target], see [PenanceRunners.step]
     */
    private fun follows(from: Tile, target: Tile): Boolean {
        var tile = from
        while (tile != target) {
            val x = (target.x - tile.x).sign
            val y = (target.y - tile.y).sign
            tile = when {
                passable(tile, x, y) -> tile.add(x, y)
                x != 0 && y != 0 && passable(tile, x, 0) -> tile.add(x, 0)
                x != 0 && y != 0 && passable(tile, 0, y) -> tile.add(0, y)
                else -> return false
            }
        }
        return true
    }

    /**
     * Anyone else standing about is as much in a runner's way as a rock is
     */
    private fun passable(tile: Tile, x: Int, y: Int) = world.canTravel(tile, x, y) && wave.players.none { it != player && it.mode is EmptyMode && it.tile == tile.add(x, y) }

    /**
     * Gets rid of bait nobody wants where it will turn back anything on its way south
     */
    private fun dump() {
        val tile = wave.tile(BARRIER)
        if (player.tile.within(tile, 1)) {
            option(slot { PenanceRunners.isBait(it.id) && it.id != call }, "Drop")
        } else {
            world.execute(player, Walk(tile.x, tile.y))
        }
    }

    private fun collect() {
        if (!free) {
            return
        }
        val carried = EGGS.filter { inventory.contains(it) || player["collection_bag_$it", 0] > 0 }
        val amount = carried.sumOf { inventory.count(it) + player["collection_bag_$it", 0] }
        val egg = call?.let { id -> floor(id).minByOrNull { it.tile.distanceTo(player.tile) } }
        val shot = shot()
        when {
            shot != null && (egg == null || shot.kind == "runner" || wave.eggs.getOrDefault("red_egg", 0) >= LOAD) -> shoot(shot)
            // They blow up with nowhere to put them
            inventory.isFull() -> option(slot { it.id in EGGS }, "Destroy")
            (egg == null || amount >= LOAD) && carried.any { wave.eggs.getOrDefault(it, 0) < HOPPER } -> use("egg_hopper", "Load", launchers().first())
            egg != null -> pickUp(egg)
            else -> stand(24, 37)
        }
    }

    /**
     * "Anyone can use the egg launcher", so those with nothing left to do fire what the Collector has loaded
     */
    private fun help() {
        if (!free) {
            return
        }
        val shot = shot()
        if (shot != null) {
            shoot(shot)
        } else if (!player.hasOpen("egg_launcher")) {
            stand(23, 32)
        }
    }

    private class Shot(val launcher: Tile, val kind: String, val egg: String)

    /**
     * The closest first
     */
    private fun launchers() = wave.arena.tileList("launchers").map { wave.tile(it) }.sortedBy { it.distanceTo(player.tile) }

    /**
     * What to fire and at what kind of Penance. Poison would only replace the stronger one healers are already given.
     */
    private fun shot(): Shot? {
        for (kind in PenanceWave.KINDS) {
            val egg = when {
                wave.eggs.getOrDefault("red_egg", 0) > 0 -> "explosive"
                kind != "healer" && wave.eggs.getOrDefault("green_egg", 0) > 0 -> "poison"
                else -> continue
            }
            val targets = wave.alive(kind).filter { !it.stunned }
            val launcher = launchers().firstOrNull { launcher -> targets.any { it.tile.within(launcher, RANGE) } } ?: continue
            return Shot(launcher, kind, egg)
        }
        return null
    }

    private fun shoot(shot: Shot) {
        if (player.hasClock("egg_launcher")) {
            return
        }
        if (player.hasOpen("egg_launcher") && player["egg_launcher_tile", -1] == shot.launcher.id) {
            BotBarbarianAssault.click(world, player, "egg_launcher", "${shot.kind}_${shot.egg}", "Select")
        } else {
            use("egg_launcher_barbarian_assault", "Shoot", shot.launcher)
        }
    }

    private fun heal() {
        if (!free || mend()) {
            return
        }
        val patients = wave.alive("healer").filter { !it.stunned }
        val patient = patients.filter { it["penance_poison", 0] <= 0 }.minByOrNull { it.tile.distanceTo(player.tile) }
        when {
            wave.ticks < CALL_TICKS && inventory.spaces > STOCK_SPACES -> use("healer_item_machine", "Stock-up")
            patient != null && treat(patient) -> return
            doses() < FULL -> use("healer_spring", "Take-from")
            wave.finished("healer") -> help()
            // More of the same still hurts them, rather than wait for what they've had to wear off
            else -> if (!treat(patients.minByOrNull { it["penance_poison", 0] })) {
                stand(30, 30)
            }
        }
    }

    private fun treat(patient: NPC?): Boolean {
        if (patient == null || call == null) {
            return false
        }
        if (restock(call)) {
            return true
        }
        val slot = inventory.indexOf(call)
        if (slot == -1) {
            return false
        }
        feed(patient, slot)
        return true
    }

    /**
     * Keeps everyone on their feet, before anything else
     */
    private fun mend(): Boolean {
        val vial = slot { it.id.startsWith("healing_vial") }
        if (vial == -1) {
            return use("healer_item_machine", "Take-vial")
        }
        if (health(player) < HURT) {
            return use("healer_spring", "Drink-from")
        }
        val hurt = wave.players.filter { it != player && wave.alive(it) && (it in wave.medics || health(it) < HURT) }.minByOrNull { health(it) } ?: return false
        if (doses() == 0) {
            return use("healer_spring", "Take-from")
        }
        give(hurt, vial)
        return true
    }

    /**
     * Only takes a handful of what's being asked for once the first load has run out, the Queen's eggs need space too
     */
    private fun restock(food: String): Boolean {
        val held = inventory.count(food)
        val beside = player.tile.within(wave.tile(MACHINE), 3)
        if (held >= HANDFUL || held > 0 && !beside || inventory.isFull()) {
            return false
        }
        return use("healer_item_machine", "Take-${food.removePrefix("poisoned_")}")
    }

    private fun feed(target: NPC, slot: Int) {
        world.execute(player, InteractInterfaceNPC(target.index, INVENTORY, 0, inventory[slot].def.id, slot))
    }

    private fun doses(): Int = inventory.items.firstOrNull { it.id.startsWith("healing_vial") }?.id?.substringAfterLast("_")?.toIntOrNull() ?: 0

    /**
     * Yellow eggs go from the Collector to the Healer, the Attacker, the Defender and back again, each of them adding to it
     */
    private fun omega() {
        if (!free || role == "healer" && mend()) {
            return
        }
        when (role) {
            "collector" -> {
                val egg = floor("yellow_egg").minByOrNull { it.tile.distanceTo(player.tile) }
                when {
                    wave.eggs.getOrDefault("omega_egg", 0) > 0 -> shoot(Shot(launchers().first(), "queen", "omega"))
                    inventory.spaces < QUEEN_SPACES && inventory.items.any { it.id in EGGS } -> option(slot { it.id in EGGS }, "Destroy")
                    inventory.contains("omega_egg") -> use("egg_hopper", "Load", launchers().first())
                    egg != null && inventory.count("yellow_egg") < YELLOW && !inventory.isFull() -> pickUp(egg)
                    !pass("yellow_egg", "healer") -> stand(22, 28)
                }
            }
            "healer" -> if (!pass("poisoned_egg", "attacker")) {
                dunk("yellow_egg", "poison_crater")
            }
            "attacker" -> if (!pass("spiked_and_poisoned_egg", "defender")) {
                spike()
            }
            "defender" -> {
                val bait = slot { PenanceRunners.isBait(it.id) }
                when {
                    inventory.spaces < QUEEN_SPACES && bait != -1 -> option(bait, "Drop")
                    !pass("omega_egg", "collector") -> dunk("spiked_and_poisoned_egg", "lava_crater")
                }
            }
        }
    }

    private fun pass(egg: String, receiver: String): Boolean {
        val slot = inventory.indexOf(egg)
        // Whoever has the least to do, someone might be slow to pass theirs on
        val target = wave.players(receiver).filter { wave.alive(it) && !it.inventory.isFull() }.minWithOrNull(compareBy({ it.inventory.count(egg) }, { it.tile.distanceTo(player.tile) }))
        if (slot == -1 || target == null) {
            return false
        }
        give(target, slot)
        return true
    }

    private fun dunk(egg: String, crater: String) {
        if (inventory.contains(egg)) {
            use(crater, "Dunk")
        } else {
            stand(22, 25)
        }
    }

    private fun spike() {
        val egg = inventory.indexOf("poisoned_egg")
        val spikes = inventory.indexOf("spikes_barbarian_assault")
        when {
            egg != -1 && spikes != -1 -> world.execute(player, InteractInterfaceItem(inventory[spikes].def.id, inventory[egg].def.id, spikes, egg, INVENTORY, 0, INVENTORY, 0))
            // One to be ready with
            inventory.count("spikes_barbarian_assault") <= inventory.count("poisoned_egg") -> use("petrified_mushroom", "Get-spikes")
            else -> stand(22, 25)
        }
    }

    private fun give(target: Player, slot: Int) {
        world.execute(player, InteractInterfacePlayer(target.index, INVENTORY, 0, inventory[slot].def.id, slot))
    }

    private fun health(player: Player) = player.levels.get(Skill.Constitution) * 100 / player.levels.getMax(Skill.Constitution).coerceAtLeast(1)

    private fun slot(filter: (Item) -> Boolean) = inventory.items.indexOfFirst { it.isNotEmpty() && filter(it) }

    private fun option(slot: Int, option: String) {
        if (slot == -1) {
            return
        }
        val item = inventory[slot]
        val index = item.def.options.indexOf(option)
        if (index != -1) {
            world.execute(player, InteractInterface(INVENTORY, 0, item.def.id, slot, index))
        }
    }

    private fun stand(x: Int, y: Int) {
        val tile = wave.tile(Tile(x, y))
        if (free && !player.tile.within(tile, 2)) {
            val spot = tile.toCuboid(1).random()
            world.execute(player, Walk(spot.x, spot.y))
        }
    }

    private fun take(id: String, tiles: List<Tile>): Boolean {
        val item = tiles.firstNotNullOfOrNull { FloorItems.firstOrNull(it, id) } ?: return false
        if (inventory.isFull()) {
            // Makes room, bait dropped by the caves isn't wasted
            option(slot { PenanceRunners.isBait(it.id) && it.id != call }, "Drop")
        } else {
            pickUp(item)
        }
        return true
    }

    private fun pickUp(item: FloorItem) {
        world.execute(player, InteractFloorItem(item.def.id, item.tile.x, item.tile.y, item.def.floorOptions.indexOf("Take")))
    }

    private fun floor(id: String): List<FloorItem> = wave.instance.toCuboid(levels = 1).toZones().flatMap { zone -> FloorItems.at(zone).flatten() }.filter { it.id == id }

    /**
     * Uses the closest [id], or the one within reach of [near]
     */
    private fun use(id: String, option: String, near: Tile? = null): Boolean {
        val scenery: MutableMap<String, List<Tile>> = player.getOrPut("assault_bot_scenery_${wave.instance.id}") { mutableMapOf() }
        val tiles = if (near != null) {
            near.toCuboid(3).toList()
        } else {
            scenery.getOrPut(id) { wave.instance.toCuboid(levels = 1).filter { tile -> find(tile, id) != null } }
        }
        val target = tiles.sortedBy { it.distanceTo(near ?: player.tile) }.firstNotNullOfOrNull { find(it, id) } ?: return false
        return BotBarbarianAssault.operate(world, player, target, option)
    }

    private fun find(tile: Tile, id: String): GameObject? = GameObjects.at(tile).firstOrNull { it.id == id || it.id == "${id}_large" || it.id.removePrefix("${id}_").toIntOrNull() != null }

    companion object {
        private const val INVENTORY = 149
        private const val LANDED_TICKS = 3
        private const val STUCK_TICKS = 10
        private const val REACTION = 5
        private const val CALL_TICKS = 50
        private const val LATE_TICKS = 12
        private const val HURT = 60
        private const val WEAK = 35
        private const val SHARED = 5
        private const val CLOSE = 4

        private const val BOW = "magic_shortbow"

        private val EAST_TRAP = Tile(45, 34)
        private val TRAIL = listOf(Tile(45, 35) to 2, Tile(43, 37) to 1, Tile(40, 40) to 1, Tile(37, 43) to 1)

        // A rock holds back anything lured straight down to the trap
        private val QUEEN_TRAIL = listOf(Tile(44, 35) to 2, Tile(43, 37) to 1, Tile(43, 40) to 1, Tile(42, 43) to 1)
        private val BARRIER = Tile(33, 22)
        private const val SOUTH = 26
        private const val LEAVING = 20
        private const val INTERCEPT = 14
        private const val BAITED = 3
        private const val LOGS = 2
        private const val SMELL = 16
        private const val STILL_TICKS = 12
        private const val STOCK_SPACES = 6

        private val EGGS = listOf("red_egg", "green_egg", "blue_egg")
        private const val RANGE = 15
        private const val LOAD = 4
        private const val HOPPER = 5

        private val MACHINE = Tile(35, 16)
        private const val HANDFUL = 4
        private const val FULL = 4

        private const val QUEEN_SPACES = 8
        private const val YELLOW = 3
    }
}

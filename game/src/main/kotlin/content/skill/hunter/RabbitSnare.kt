package content.skill.hunter

import content.entity.gfx.areaGfx
import content.entity.proj.shoot
import world.gregs.voidps.cache.definition.Params
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.floor.FloorItem
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class RabbitSnare : Script {
    // Neighbouring holes of a warren are at most 9 tiles apart, different warrens at least 14
    private val neighbourRadius = 10

    // TODO how long a hole stays empty is a guess
    private val holeEmptyTicks = 10
    private val clientTicks = 30

    // Client ticks per tile; a guess, the catch graphics only line up with multiples of 10
    private val runSpeed = 10

    init {
        itemOption("Lay", "rabbit_snare") {
            layTrap(null)
        }

        floorItemOperate("Lay") { (item) ->
            if (item.id == "rabbit_snare") {
                layTrap(item)
            }
        }

        objectOperate("Dismantle", "rabbit_snare,rabbit_snare_fail") { (target) ->
            dismantleTrap(target, caught = false)
        }

        objectOperate("Check", "rabbit_snare_caught") { (target) ->
            dismantleTrap(target, caught = true)
        }

        objectOperate("Investigate", "rabbit_snare") { (target) ->
            Traps.investigate(this, NPCs.find(target.tile, "hunting_snare_trap_npc"))
        }

        itemOnObjectOperate("*", "rabbit_snare") {
            when {
                it.item.id == "unlit_torch" -> message("I should light the torch before using it to smoke the trap.")
                it.item.id == "lit_torch" -> Traps.smoke(this, "rabbit_snare", it.target.tile)
                it.item.def.contains(Params.HEALS) -> message("There isn't really anywhere to put any bait on this trap.")
                else -> noInterest()
            }
        }

        objectOperate("Flush", "rabbit_hole") { (target) ->
            flush(target)
        }

        itemOption("Release", "ferret") { (item) ->
            inventory.remove(item.id)
            message("You release the ferret and it darts away.", ChatType.Filter) // TODO proper message
        }

        npcTimerStart("rabbit_snare") { get("rabbit_arrival", 0) / clientTicks }

        npcTimerTick("rabbit_snare") { catch() }

        npcDespawn("hunting_snare_trap_npc") {
            Traps.despawn(this, "rabbit_snare", "The snare that you placed has fallen over.")
        }
    }

    private suspend fun Player.layTrap(floorItem: FloorItem?) {
        Traps.lay(this, "rabbit_snare", "set_snare", floorItem)
    }

    /**
     * https://runescape.wiki/w/Hunter?oldid=3941437#Rabbit_Snaring
     * https://oldschool.runescape.wiki/w/Rabbit_hole?oldid=15159121
     */
    private suspend fun Player.flush(hole: GameObject) {
        if (!inventory.contains("ferret")) {
            message("I'm too big to get in there to scare the rabbits out myself.")
            return
        }
        if (!has(Skill.Hunter, Rows.get("creatures.rabbit").int("level"), message = true)) {
            return
        }
        if (exits(hole.tile).isEmpty()) {
            message("There are no rabbits left to scare out of the warren.") // TODO proper message
            return
        }
        anim("lay_trap_small") // TODO animation is a guess
        delay(2)
        if (!inventory.contains("ferret")) {
            return
        }
        // Ferret stays 191/256 of the time at level 1 up to always at 99
        // https://oldschool.runescape.wiki/w/Ferret?oldid=15206912
        if (!Level.success(levels.get(Skill.Hunter), 190..255)) {
            // TODO whether a rabbit still runs when the ferret is lost is unknown
            inventory.remove("ferret")
            message("There is no sign of your ferret. It seems to have run away.")
            return
        }
        val holes = warren(hole.tile)
        val exits = exits(hole.tile)
        if (exits.isEmpty()) {
            message("There are no rabbits left to scare out of the warren.") // TODO proper message
            return
        }
        message("You place a ferret down the rabbit hole. A second later, a rabbit runs out from the other side of the warren.")
        val exit = exits.random(random)
        GameObjects.getLayer(exit, ObjectLayer.GROUND)?.replace("rabbitless_hole", ticks = holeEmptyTicks)
        val destination = (holes - exit + hole.tile).random(random)
        val snare = snare(exit, destination)
        val end = snare?.tile ?: destination
        val arrival = exit.shoot("rabbit_travel", end, delay = clientTicks, flightTime = exit.distanceTo(end) * runSpeed)
        if (snare == null) {
            return
        }
        // TODO a snare the rabbit reaches always catches it, whether it can fail is unknown
        val npc = NPCs.findOrNull(snare.tile, "hunting_snare_trap_npc") ?: return
        npc["caught"] = true
        npc["rabbit_arrival"] = arrival
        npc.softTimers.start("rabbit_snare")
    }

    /**
     * Plays the catch as the rabbit reaches the snare, then swaps the snare for a full one.
     * The three catch graphics only differ in how long the last frame is held, so that
     * whichever part of a tick the rabbit arrives on the snare is replaced as one ends.
     */
    private fun NPC.catch(): Int {
        val snare = GameObjects.getLayer(tile, ObjectLayer.GROUND)
        if (snare?.id != "rabbit_snare") {
            return Timer.CANCEL
        }
        val offset = get("rabbit_arrival", 0) % clientTicks
        val variant = if (offset == 0) 0 else 3 - offset / 10
        if (remove<Boolean>("rabbit_running") == null) {
            set("rabbit_running", true)
            areaGfx("rabbit_caught_$variant", tile, delay = offset)
            return (offset + 90 + variant * 10) / clientTicks
        }
        snare.replace("rabbit_snare_caught")
        despawn(100)
        owner?.message("Something has been caught in your trap!")
        return Timer.CANCEL
    }

    /**
     * Holes around [hole] which still have a rabbit to flush out
     */
    private fun exits(hole: Tile) = warren(hole).filter { GameObjects.getLayer(it, ObjectLayer.GROUND)?.id == "rabbit_hole" }

    /**
     * Holes of the warren [hole] is part of, without the hole itself.
     */
    private fun warren(hole: Tile): List<Tile> {
        val holes = mutableListOf(hole)
        var index = 0
        while (index < holes.size) {
            for (tile in holes[index++].toCuboid(neighbourRadius)) {
                val id = GameObjects.getLayer(tile, ObjectLayer.GROUND)?.id ?: continue
                if ((id == "rabbit_hole" || id == "rabbitless_hole") && tile !in holes) {
                    holes.add(tile)
                }
            }
        }
        holes.remove(hole)
        return holes
    }

    /**
     * First empty snare on or beside the straight run from [from] to [to].
     * TODO how close to the run a snare has to be is a guess
     */
    private fun snare(from: Tile, to: Tile): GameObject? {
        val steps = max(abs(to.x - from.x), abs(to.y - from.y))
        for (step in 1 until steps) {
            val x = from.x + ((to.x - from.x) * step / steps.toDouble()).roundToInt()
            val y = from.y + ((to.y - from.y) * step / steps.toDouble()).roundToInt()
            for (tile in Tile(x, y, from.level).toCuboid(1)) {
                val obj = GameObjects.getLayer(tile, ObjectLayer.GROUND) ?: continue
                if (obj.id != "rabbit_snare") {
                    continue
                }
                val npc = NPCs.findOrNull(tile, "hunting_snare_trap_npc") ?: continue
                if (!npc["caught", false]) {
                    return obj
                }
            }
        }
        return null
    }

    private suspend fun Player.dismantleTrap(target: GameObject, caught: Boolean) {
        val npc = NPCs.findOrNull(target.tile, "hunting_snare_trap_npc") ?: return
        if (npc["owner", ""] != accountName) {
            message("This is not your trap.")
            return
        }
        val creature = Rows.get("creatures.rabbit")
        val loot = if (caught) creature.itemList("loot") else emptyList()
        val size = 1 + loot.size
        if (inventory.spaces < size) {
            val slots = size - inventory.spaces
            message("You don't have enough inventory space. You need $slots more free ${"slot".plural(slots)}.")
            return
        }
        anim("take_trap")
        sound("trap_dismantle", delay = 25)
        delay(2)
        if (GameObjects.getLayer(target.tile, ObjectLayer.GROUND)?.id != target.id) {
            return
        }
        val added = inventory.transaction {
            add("rabbit_snare")
            for (item in loot) {
                add(item)
            }
        }
        if (!added) {
            message("You don't have enough inventory space.")
            return
        }
        dec("trap_count")
        NPCs.remove(npc)
        GameObjects.remove(target)
        message("You dismantle the trap.", ChatType.Filter)
        if (caught) {
            exp(Skill.Hunter, creature.int("xp") / 10.0)
            // https://runescape.wiki/w/Hunter?oldid=3941437#Rabbit_Snaring
            message("You've caught a white rabbit.", ChatType.Filter)
        }
    }
}

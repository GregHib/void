package content.skill.hunter

import content.entity.gfx.areaGfx
import content.entity.proj.shoot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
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
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class RabbitSnare : Script {
    private val warrenRadius = 18
    private val holeEmptyTicks = 10
    private val clientTicks = 30

    // Client ticks per tile; the catch graphics only line up with multiples of 10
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

        objectOperate("Flush", "rabbit_hole") { (target) ->
            flush(target)
        }

        itemOption("Release", "ferret") { (item) ->
            inventory.remove(item.id)
            message("You release the ferret and it darts away.", ChatType.Filter)
        }

        npcDespawn("hunting_snare_trap_npc") {
            Traps.despawn(this, "rabbit_snare", "The snare that you placed has fallen over.")
        }
    }

    private suspend fun Player.layTrap(floorItem: FloorItem?) {
        Traps.lay(this, "rabbit_snare", "set_snare", floorItem)
    }

    private suspend fun Player.flush(hole: GameObject) {
        if (!inventory.contains("ferret")) {
            message("I'm too big to get in there to scare the rabbits out myself.")
            return
        }
        if (!has(Skill.Hunter, Rows.get("creatures.rabbit").int("level"), message = true)) {
            return
        }
        if (exits(hole.tile).isEmpty()) {
            return
        }
        anim("lay_trap_small")
        delay(2)
        // Ferret stays 190/256 of the time at level 1 up to 255/256 at 99
        if (!Level.success(levels.get(Skill.Hunter), 190..255)) {
            inventory.remove("ferret")
            message("There is no sign of your ferret. It seems to have run away.")
            return
        }
        val holes = warren(hole.tile)
        val exits = exits(hole.tile)
        if (exits.isEmpty()) {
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
        val npc = NPCs.findOrNull(snare.tile, "hunting_snare_trap_npc") ?: return
        npc["caught"] = true
        // The three catch graphics only differ in how long the last frame is held, so that
        // whichever part of a tick the rabbit arrives on the snare is replaced as one ends.
        val offset = arrival % clientTicks
        val variant = if (offset == 0) 0 else 3 - offset / 10
        // World actions run the tick after their delay
        World.queue("rabbit_snare_${snare.tile.id}", arrival / clientTicks - 1) {
            if (!set(snare, npc)) {
                return@queue
            }
            areaGfx("rabbit_caught_$variant", snare.tile, delay = offset)
            World.queue("rabbit_caught_${snare.tile.id}", (offset + 90 + variant * 10) / clientTicks - 1) {
                if (set(snare, npc)) {
                    snare.replace("rabbit_snare_caught")
                    npc.despawn(100)
                    Players.findByAccount(npc["owner", ""])?.message("Something has been caught in your trap!")
                }
            }
        }
    }

    /**
     * Whether the [snare] the rabbit was running at is still standing
     */
    private fun set(snare: GameObject, npc: NPC) = GameObjects.getLayer(snare.tile, ObjectLayer.GROUND)?.id == "rabbit_snare" && NPCs.findOrNull(snare.tile, "hunting_snare_trap_npc") === npc

    /**
     * Holes around [hole] which still have a rabbit to flush out
     */
    private fun exits(hole: Tile) = warren(hole).filter { GameObjects.getLayer(it, ObjectLayer.GROUND)?.id == "rabbit_hole" }

    /**
     * Holes of the warren around [hole], without the hole itself.
     * Holes of one warren are at most 18 tiles apart, different warrens are at least 19.
     */
    private fun warren(hole: Tile): List<Tile> {
        val holes = mutableListOf<Tile>()
        for (tile in hole.toCuboid(warrenRadius)) {
            val id = GameObjects.getLayer(tile, ObjectLayer.GROUND)?.id ?: continue
            if (tile != hole && (id == "rabbit_hole" || id == "rabbitless_hole")) {
                holes.add(tile)
            }
        }
        return holes
    }

    /**
     * First empty snare on or beside the straight run from [from] to [to].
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
            message("You've caught a white rabbit.", ChatType.Filter)
        }
    }
}

package content.skill.construction

import content.skill.construction.House.Companion.inOwnHouse
import content.skill.summoning.pet.KittenInteract.Companion.chase
import content.skill.summoning.pet.pet
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.map.collision.blocked
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.random

/**
 * Toys made on crafting tables which walk around once wound up and released, until they run down or whoever released them catches them.
 * Soldiers march straight ahead and fall over at walls, dolls turn around and mice run all over the place.
 * Cats can be told to chase mice, which are lost if they're caught.
 * https://runescape.wiki/w/Toy_doll?oldid=3617875
 * https://youtu.be/QSN5QBWeCQs?t=134
 * https://rsprox.net/download/2598
 */
class ClockworkToys : Script {
    private val toys = "toy_soldier,toy_doll,toy_mouse"
    private val windTicks = 50 // Guessed
    private val fallenTicks = 5 // Guessed
    private val chaseRadius = 8 // Guessed
    private val headStart = 5 // Guessed

    init {
        itemOption("Wind", toys) { (item, slot) ->
            if (inventory.replace(slot, item.id, "${item.id}_wound")) {
                sound("poh_clockwork")
                message("You wind up the ${item.id.removePrefix("toy_")}.")
            }
        }

        itemOption("Release", "toy_soldier_wound,toy_doll_wound,toy_mouse_wound") { (item, slot) ->
            release(item.id, slot)
        }

        npcTimerStart("clockwork_toy") { 1 }

        npcTimerTick("clockwork_toy") {
            if (dec("toy_ticks") <= 0) {
                runDown(this)
                return@npcTimerTick Timer.CANCEL
            }
            if (!contains("toy_fallen")) {
                move(this)
            }
            if (id == "toy_mouse" && !contains("toy_chased") && get("toy_ticks", 0) < windTicks - headStart) {
                chase(this)
            }
            Timer.CONTINUE
        }

        npcOperate("Pick-up", toys) { (target) ->
            pickUp(target)
        }
    }

    private fun Player.release(item: String, slot: Int) {
        if (inOwnHouse() && get("house_build_mode", false)) {
            message("You cannot release clockwork toys while in building mode.")
            return
        }
        if (!inventory.remove(slot, item)) {
            return
        }
        val facing = if (direction == Direction.NONE) Direction.SOUTH else direction
        val toy = NPCs.add(item.removeSuffix("_wound"), tile, facing, ticks = -1, owner = this)
        toy["toy_direction"] = facing
        toy["toy_ticks"] = windTicks
        toy.softTimers.start("clockwork_toy")
    }

    private fun Player.pickUp(toy: NPC) {
        if (toy["owner", ""] != accountName) {
            message("That isn't your toy.") // TODO proper message
            return
        }
        if (inventory.isFull()) {
            inventoryFull()
            return
        }
        anim("climb_down")
        // Catch chances from https://oldschool.runescape.wiki/w/Toy_mouse
        val chance = when (toy.id) {
            "toy_mouse" -> 60..250
            "toy_doll" -> 180..250
            else -> null
        }
        if (chance != null && !Level.success(levels.get(Skill.Agility), chance)) {
            message("You fail to catch the ${toy.id.removePrefix("toy_")}.") // TODO proper message
            return
        }
        inventory.add(toy.id)
        NPCs.remove(toy)
        if (chance != null) {
            message("You catch the ${toy.id.removePrefix("toy_")}.")
            exp(Skill.Agility, 3.0)
        }
    }

    private fun move(toy: NPC) {
        var direction: Direction = toy["toy_direction"] ?: return
        if (toy.id == "toy_mouse" && random.nextInt(3) == 0) {
            direction = Direction.all.random(random)
        }
        if (toy.blocked(toy.tile, direction)) {
            if (toy.id == "toy_soldier") {
                toy["toy_fallen"] = true
                toy["toy_ticks"] = fallenTicks
                toy.anim("toy_soldier_fall")
                return
            }
            direction = Direction.all.filter { !toy.blocked(toy.tile, it) }.randomOrNull(random) ?: return
        }
        toy["toy_direction"] = direction
        toy.walkTo(toy.tile.add(direction))
    }

    /**
     * Clockwork cats chase mice like other cats chase rats https://runescape.wiki/w/Toy_mouse?oldid=3844642
     * They can't be told to, so go after each of their owner's mice near them once by themselves. Guessed
     */
    private fun chase(mouse: NPC) {
        val owner = mouse.owner ?: return
        val cat = owner.pet ?: return
        if (cat.id != "pet_clockwork_cat_baby" || (cat.mode as? Follow)?.target != owner || cat.tile.distanceTo(mouse.tile) > chaseRadius) {
            return
        }
        mouse["toy_chased"] = true
        owner.chase(cat, mouse)
    }

    /**
     * Toys which weren't caught are left on the ground for their owner
     */
    private fun runDown(toy: NPC) {
        val owner = Players.findByAccount(toy["owner", ""])
        FloorItems.add(toy.tile, toy.id, revealTicks = 100, disappearTicks = 200, owner = owner)
        NPCs.remove(toy)
    }
}

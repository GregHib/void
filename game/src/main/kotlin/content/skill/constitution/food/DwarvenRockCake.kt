package content.skill.constitution.food

import content.entity.combat.hit.directHit
import content.entity.combat.killer
import content.entity.player.bank.bank
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.floor.FloorItem
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.Inventory
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import java.util.concurrent.TimeUnit

/**
 * Too hot to handle until cooled, and too hard to eat either way, so it's never used up.
 * https://runescape.wiki/w/Dwarven_rock_cake?oldid=3930550
 * https://runescape.wiki/w/Transcript:Recipe_for_Disaster:_Freeing_the_Mountain_Dwarf
 */
class DwarvenRockCake : Script {

    init {
        consumable(HOT) {
            bite("Ow! Ow! That's hot!", "You burn your mouth on the hot rock cake.")
            false
        }

        consumable(COOLED) {
            // https://oldschool.runescape.wiki/w/Transcript:Dwarven_rock_cake
            bite("Ow! I nearly broke a tooth!", "The cake resists all attempts to eat it.")
            false
        }

        takeable(HOT) { item, telegrab ->
            if (telegrab || inventory.isFull() || item !in FloorItems.at(item.tile)) {
                return@takeable item.id
            }
            val gloves = equipped(EquipSlot.Hands).id
            when {
                gloves == "ice_gloves" -> {
                    message("Your ice gloves cool the hot rock cake as you pick it up.")
                    COOLED
                }
                // TODO confirm whether gauntlets, vambraces and bracelets protect too
                gloves.contains("gloves") -> {
                    message("Your gloves sizzle with the heat from the hot rock cake.")
                    item.id
                }
                else -> {
                    burnHands(item)
                    null
                }
            }
        }

        taken(HOT) {
            if (!inventory.contains(HOT)) {
                return@taken
            }
            // shortcut: one clock for all of a player's cakes, track each cake if they need to cool separately
            if (!contains("rock_cake_cooling")) {
                start("rock_cake_cooling", TimeUnit.HOURS.toSeconds(4).toInt(), epochSeconds())
            }
            softTimers.start("rock_cake_cooling")
        }

        playerSpawn {
            if (contains("rock_cake_cooling")) {
                softTimers.start("rock_cake_cooling")
            }
        }

        timerStart("rock_cake_cooling") {
            TimeUnit.SECONDS.toTicks(get("rock_cake_cooling", 0) - epochSeconds()).coerceAtLeast(1)
        }

        timerTick("rock_cake_cooling") {
            clear("rock_cake_cooling")
            val carried = cool(inventory)
            val banked = cool(bank)
            if (carried || banked) {
                message("Your rock cake has cooled down.") // TODO proper message
            }
            Timer.CANCEL
        }

        timerStop("rock_cake_cooling") {
            // Death stops all timers but doesn't stop banked or kept cakes from cooling
            if (dead && contains("rock_cake_cooling")) {
                softTimers.start("rock_cake_cooling")
            }
        }

        npcDeath("icefiend,icefiend_normal") {
            val killer = killer
            val player = (if (killer is NPC) Players.indexed(killer.ownerIndex) else killer as? Player) ?: return@npcDeath
            if (cool(player.inventory)) {
                player.message("The dying breath of the icefiend cools your hot rock cake.")
            }
        }
    }

    /**
     * Can't kill since 21 April 2009: https://runescape.wiki/w/Self-injury?oldid=3844964
     */
    private fun Player.bite(shout: String, text: String) {
        // https://oldschool.runescape.wiki/w/Dwarven_rock_cake#Hitpoint_depletion
        if (levels.get(Skill.Constitution) <= 20) {
            return
        }
        anim("eat_drink")
        sound("rock_cake_eat")
        say(shout)
        message(text)
        directHit(10)
    }

    /**
     * https://runescape.wiki/w/File:Picking_up_dwarven_rock_cake_without_gloves.gif
     */
    private suspend fun Player.burnHands(item: FloorItem) {
        if (!FloorItems.remove(item)) {
            return
        }
        // Queued on the world so the cake is still dropped if the player disconnects while juggling it
        World.queue("rock_cake_drop_${accountName}_${GameLoop.tick}", 10) {
            FloorItems.add(item.tile, item.id, item.amount, disappearTicks = 300, owner = this)
        }
        sound("rock_cake_burn_fingers")
        animDelay("hot_cake_juggle")
        sound("rock_cake_drop")
        say("Ow! Ow! That's hot!")
        message("You burn your hands on the hot rock cake then drop it.")
        delay(1)
        // https://oldschool.runescape.wiki/w/Dwarven_rock_cake
        if (levels.get(Skill.Constitution) > 30) {
            directHit(20)
        }
    }

    private fun cool(inventory: Inventory): Boolean {
        val slots = inventory.indices.filter { inventory[it].id == HOT }
        for (slot in slots) {
            inventory.replace(slot, HOT, COOLED)
        }
        return slots.isNotEmpty()
    }

    private companion object {
        private const val HOT = "dwarven_rock_cake"
        private const val COOLED = "dwarven_rock_cake_cooled"
    }
}

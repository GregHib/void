package content.area.asgarnia.burthorpe.rogues_den

import content.entity.combat.hit.directHit
import content.entity.combat.underAttack
import content.skill.summoning.familiarBoost
import content.skill.thieving.Stole
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.type.random

class WallSafes(val drops: DropTables) : Script {

    init {
        objectOperate("Crack", "roguesden_walldecor_safe") { (target) ->
            crack(target)
        }

        itemOnObjectOperate("stethoscope", "roguesden_walldecor_safe") { (target) ->
            crack(target)
        }

        // https://runescape.wiki/w/Wall_safe?oldid=4579254
        objectOperate("Search", "roguesden_trap_floor_spikes") {
            anim("roguesden_player_disarm_floor")
            levels.drain(Skill.Thieving, 1)
            message("You temporarily disable the trap.") // TODO proper message
            delay(2) // Guessed
        }
    }

    private suspend fun Player.crack(safe: GameObject) {
        if (underAttack) {
            message("You can't do this while you're in combat.")
            return
        }
        if (!has(Skill.Thieving, safe.def["level"], " to crack this safe")) {
            return
        }
        if (inventory.isFull()) {
            inventoryFull()
            return
        }
        message("You start cracking the safe.", ChatType.Filter) // TODO proper message
        // First attempt after three ticks then every four until it opens or the trap goes off
        // https://oldschool.runescape.wiki/w/Wall_safe_(lobby)#Drops
        while (GameObjects.contains(safe)) {
            anim("rogue_player_crack_safe_start")
            sound("safe_crack")
            pause(1)
            anim("rogue_player_crack_safe_mid")
            pause(2)
            if (!GameObjects.contains(safe)) {
                return
            }
            // https://oldschool.runescape.wiki/w/Wall_safe_(lobby)#Success_chance
            val chances = if (inventory.contains("stethoscope")) 16..192 else 8..160
            if (Level.success(levels.get(Skill.Thieving) + familiarBoost(Skill.Thieving), chances)) {
                loot(safe)
                return
            }
            // https://runescape.wiki/w/Wall_safe#Success_chance
            if (random.nextInt(2) == 0) {
                springTrap()
                return
            }
            anim("rogue_player_crack_safe_end")
            pause(1)
        }
    }

    private fun Player.loot(safe: GameObject) {
        val items = drops.getValue("${safe.id}_drop_table").roll().map { it.toItem() }
        inventory.transaction {
            for (item in items) {
                add(item.id, item.amount)
            }
        }
        if (inventory.transaction.error != TransactionError.None) {
            inventoryFull()
            return
        }
        sound("rogue_safe_open")
        message("You get some loot.", ChatType.Filter) // TODO proper message
        exp(Skill.Thieving, safe.def["exp"])
        for (item in items) {
            Stole.stole(this, safe, item)
        }
        safe.replace(safe.def["empty"], ticks = safe.def["restock"])
    }

    private suspend fun Player.springTrap() {
        val spikes = GameObjects.findOrNull(tile, "roguesden_trap_floor_spikes")
            ?: GameObjects.add("roguesden_trap_floor_spikes", tile, ticks = 20) // Guessed duration
        // The client drops an animation sent in the same tick as the object it's for
        delay(1)
        spikes.anim("floor_spikes")
        anim("player_spiked")
        sound("floor_spikes")
        message("You slip and trigger a trap!", ChatType.Filter) // TODO proper message
        // https://runescape.wiki/w/Wall_safe?oldid=4579254
        directHit(random.nextInt(20, 61))
        delay(2) // Guessed
    }
}

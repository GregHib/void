package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.combat.hit.damage
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.entity.player.effect.energy.MAX_RUN_ENERGY
import content.entity.player.effect.energy.energyPercent
import content.entity.player.effect.energy.runEnergy
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.clearRenderEmote
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.equip.has
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.renderEmote
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Up to five kegs are stacked on the head; the longer they stay up and the more there are the more tokens are earned.
 * Run energy is what keeps them balanced. Keg tag is played at the same time for a little Strength experience.
 */
class KegBalance : Script {

    private val stacks = listOf("one_barrel", "two_barrels", "three_barrels", "four_barrels", "five_barrels")

    // Each keg in the room is hidden by its own varbit once picked up
    private val kegs = mapOf(
        Tile(2870, 3542, 1) to 1,
        Tile(2867, 3536, 1) to 2,
        Tile(2871, 3536, 1) to 3,
        Tile(2877, 3540, 1) to 4,
        Tile(2866, 3539, 1) to 5,
    )
    private val tags = listOf("warriors_guild_tag_keg", "crate_375", "warriors_guild_tag_barrel", "warriors_guild_tag_boxes", "warriors_guild_tag_shelves")

    private val ordinals = listOf("First", "Second", "Third", "Fourth", "Fifth")

    init {
        objectOperate("Pick-up", "warriors_guild_keg*") { (target) ->
            val keg = kegs[target.tile] ?: return@objectOperate
            val count = get("warriors_guild_kegs", 0)
            if (energyPercent() < 5) {
                statement("You're too exhausted to continue. Take a break.")
                return@objectOperate
            }
            if (has(EquipSlot.Weapon) || has(EquipSlot.Shield) || has(EquipSlot.Hands) || (count == 0 && has(EquipSlot.Hat))) {
                statement("To balance kegs you will need your head and hands free!")
                return@objectOperate
            }
            // Set before the lift so nothing can be equipped under the keg
            set("blocked_equip_slots", setOf(EquipSlot.Hat, EquipSlot.Weapon, EquipSlot.Shield, EquipSlot.Hands))
            set("blocked_equip_message", "You're too busy balancing barrels to do that!")
            anim("warriors_guild_keg_lift")
            sound("warguild_take_barrel_grunt")
            jimmyHeckle(this, count)
            delay(3)
            message("You pick up the keg and balance it on your head carefully.")
            set("warriors_guild_keg_$keg", true)
            set("warriors_guild_kegs", count + 1)
            equipment.transaction { set(EquipSlot.Hat.index, Item(stacks[count])) }
            if (count == 0) {
                renderEmote("keg_balance")
                softTimers.start("warriors_guild_keg_balance")
                shuffleTags(this)
                interfaces.sendVisibility("warriors_guild", "tags", true)
            }
        }

        timerStart("warriors_guild_keg_balance") { 10 }

        timerTick("warriors_guild_keg_balance") {
            val count = get("warriors_guild_kegs", 0)
            if (count == 0) {
                return@timerTick Timer.CANCEL
            }
            exp(Skill.Strength, 1.2 * count)
            runEnergy -= MAX_RUN_ENERGY / 20
            // Guess: steady above half energy, so a full-energy game with five kegs passes the wiki's hundred tokens
            if (random.nextInt(100) >= energyPercent() * 2) {
                dropKegs(this, hurt = true)
                return@timerTick Timer.CANCEL
            }
            inc("warriors_guild_keg_tokens", count * 2, max = 65535)
            Timer.CONTINUE
        }

        objectOperate("Tag", "warriors_guild_tag_*,crate_375") { (target) ->
            val count = get("warriors_guild_kegs", 0)
            if (count == 0) {
                message("You must be balancing a keg on your head before you can start keg tag.")
                return@objectOperate
            }
            val next = (1..5).first { !get("warriors_guild_tagged_$it", false) }
            if (get("warriors_guild_tag_$next", 0) != tags.indexOf(target.id) + 1) {
                message("Wrong location to tag. Check at the top of your screen for the order.")
                return@objectOperate
            }
            anim("take")
            set("warriors_guild_tagged_$next", true)
            message("${ordinals[next - 1]} location tagged correctly.")
            if (next == 5) {
                message("You may start another round of tag if you wish.")
                // Two kegs give 4 experience, scaling with the number of kegs is a guess
                exp(Skill.Strength, 2.0 * count)
                shuffleTags(this)
            }
        }

        exited("warriors_guild_keg_room") { dropKegs(this, hurt = false) }
        playerDespawn { dropKegs(this, hurt = false) }
        playerDeath { dropKegs(this, hurt = false) }
        playerSpawn {
            // Kegs can't be carried out of the room
            if (stacks.contains(equipped(EquipSlot.Hat).id)) {
                equipment.clear(EquipSlot.Hat.index)
            }
        }
    }

    private fun jimmyHeckle(player: Player, count: Int) {
        val jimmy = NPCs.firstOrNull { it.id == "jimmy" } ?: return
        if (count == 4) {
            jimmy.say("Wow! That'sh bery impr....imp...impresh.... good ${player.name}! Equalsh my record!")
            return
        }
        when (random.nextInt(8)) {
            in 0..2 -> jimmy.say("Ya got no chance o' beatin' me ${player.name}!")
            in 3..5 -> jimmy.say("No one's stronger than me, 'speshly not ${player.name}!")
        }
    }

    private fun shuffleTags(player: Player) {
        for ((index, tag) in (1..5).shuffled(random).withIndex()) {
            player["warriors_guild_tag_${index + 1}"] = tag
            player["warriors_guild_tagged_${index + 1}"] = false
        }
    }

    private fun dropKegs(player: Player, hurt: Boolean) {
        val count = player["warriors_guild_kegs", 0]
        if (count == 0) {
            return
        }
        player.clear("warriors_guild_kegs")
        player.softTimers.stop("warriors_guild_keg_balance")
        player.equipment.clear(EquipSlot.Hat.index)
        player.clearRenderEmote()
        player.clear("blocked_equip_slots")
        player.clear("blocked_equip_message")
        for (index in 1..5) {
            player["warriors_guild_keg_$index"] = false
            player["warriors_guild_tagged_$index"] = false
        }
        player.interfaces.sendVisibility("warriors_guild", "tags", false)
        if (!hurt) {
            return
        }
        // Whatever was earned is only paid when the kegs fall, walking out leaves it for the next time
        player.inc("warriors_guild_balance_tokens", player["warriors_guild_keg_tokens", 0], max = 65535)
        player.clear("warriors_guild_keg_tokens")
        player.anim("warriors_guild_kegs_fall")
        player.sound("warguild_drop_barrels")
        player.gfx("warriors_guild_kegs_fall_$count")
        player.say("Ouch!")
        player.message("Some of the barrels hit you on their way to the floor.")
        // Guess: 39 was seen from one keg and 10 from two
        player.damage(random.nextInt(10, 41))
    }
}

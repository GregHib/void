package content.skill.dungeoneering.boss

import content.entity.combat.hit.Damage
import content.entity.combat.hit.Hit
import content.entity.combat.hit.damage
import content.entity.effect.transform
import content.entity.player.inv.item.addOrDrop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.mode.combat.CombatDamage
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.random
import kotlin.random.nextInt

/**
 * https://runescape.wiki/w/Bulwark_beast
 */
class BulwarkBeast : Script {
    init {
        npcCondition("bulwark_beast_broken") { transformed }

        npcAttack("bulwark_beast", "rock_fall") { target ->
            target.damage(random.nextInt(0..Damage.npcMaximum(this, "crush", 0)), delay = 2, source = this)
        }

        npcCombatDamage("rand_boulder_beast_*_armoured", handler = ::chipArmour)

        objectOperate("Take-pickaxe", "bulwark_beast_pickaxe_rock") {
            if (hasPickaxe()) {
                message("You already have a pickaxe.") // TODO proper message
                return@objectOperate
            }
            if (inventory.isFull()) {
                inventoryFull()
                return@objectOperate
            }
            addOrDrop("novite_pickaxe") // Guess
        }
    }

    private fun chipArmour(beast: NPC, hit: CombatDamage) {
        val player = hit.source as? Player ?: return
        if (beast.transformed || hit.damage < 0 || !Hit.meleeType(hit.type) || !player.hasPickaxe()) {
            return
        }
        if (!beast.contains("bulwark_beast_chipped")) {
            beast["bulwark_beast_chipped"] = true
            // TODO message for a pickaxe which is not on the toolbelt
            player.message("You use your pickaxe to chip away at the beast's armour plates alongside your attack.")
        }
        // Hits recorded against the armour ranged from 15 to 46
        // TODO better pickaxes are more accurate against the armour
        beast.inc("bulwark_beast_armour_damage", random.nextInt(15..46))
        if (beast["bulwark_beast_armour_damage", 0] < ARMOUR) {
            return
        }
        beast.gfx("bulwark_beast_armour_break")
        beast.transform(beast.id.replace("armoured", "broken"))
        // TODO armour cracking sound
        player.message("Your pickaxe finally breaks through the heavy armour plates.")
    }

    private fun Player.hasPickaxe() = inventory.items.any { it.id.contains("pickaxe") } || equipment.items.any { it.id.contains("pickaxe") }

    companion object {
        /**
         * Amount of damage the armour can take, a level 115 beast broke after ~500
         */
        private const val ARMOUR = 500 // TODO scale with level

        /**
         * The armour completely blocks everything but magic
         */
        fun damage(beast: NPC, damage: Int, type: String): Int {
            if (damage <= 0 || beast.transformed) {
                return damage
            }
            return if (Hit.meleeType(type) || type == "range") 0 else damage
        }
    }
}

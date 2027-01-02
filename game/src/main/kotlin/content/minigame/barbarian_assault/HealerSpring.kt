package content.minigame.barbarian_assault

import content.entity.effect.toxin.curePoison
import content.entity.effect.toxin.poisoned
import content.entity.player.effect.energy.MAX_RUN_ENERGY
import content.entity.player.effect.energy.runEnergy
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace

/**
 * Where Healers fill their vial, and what it does for the rest of the team
 * https://runescape.wiki/w/Barbarian_Assault/Gameplay?oldid=5062610#Healer_Spring
 */
class HealerSpring : Script {
    init {
        objectOperate("Drink-from", "healer_spring") {
            if (!healer(this)) {
                return@objectOperate
            }
            anim("healer_spring_drink_from")
            // "1 + 10% for tier 1, 2 + 20% for tier 2" https://oldschool.runescape.wiki/w/Barbarian_Assault/Strategies#Healer
            val level = assaultLevel("healer")
            restore(this, level, 10 * level + levels.getMax(Skill.Constitution) * level / 10)
        }

        objectOperate("Take-from", "healer_spring") {
            fill(this, inventory.items.indexOfFirst { it.id.startsWith("healing_vial") }, "Your vial has been filled.") // https://youtu.be/sUtUvVA_Ugw?t=169
        }

        itemOnObjectOperate("healing_vial,healing_vial_1,healing_vial_2,healing_vial_3", "healer_spring") { (_, _, slot) ->
            fill(this, slot, "You filled the vial.") // https://youtu.be/sUtUvVA_Ugw?t=128
        }

        itemOnPlayerOperate("healing_vial,healing_vial_1,healing_vial_2,healing_vial_3,healing_vial_4") { (target, _, item, slot) ->
            heal(this, target, item.id, slot)
        }
    }

    private fun healer(player: Player): Boolean {
        val wave = player.penanceWave ?: return false
        if (wave.role(player) == "healer") {
            return true
        }
        player.message("Only the Healer can use the spring.") // TODO proper message
        return false
    }

    private fun fill(player: Player, slot: Int, filled: String) {
        if (!healer(player)) {
            return
        }
        if (slot == -1) {
            player.message("There was nothing to fill.") // https://youtu.be/Q_auOReO_2Y?t=477
            return
        }
        val vial = player.inventory[slot].id
        // Items can be moved about on the way to the spring
        if (!vial.startsWith("healing_vial")) {
            return
        }
        if (vial == "healing_vial_4") {
            player.message("Your vial is already full.") // TODO proper message
            return
        }
        if (!player.inventory.replace(slot, vial, "healing_vial_4")) {
            return
        }
        player.anim("healer_spring_take_from")
        player.sound("healing_vial_fill")
        player.message(filled)
    }

    private fun heal(player: Player, target: Player, vial: String, slot: Int) {
        val wave = player.penanceWave ?: return
        if (wave.role(player) != "healer" || !wave.alive(target)) {
            return
        }
        if (vial == "healing_vial") {
            player.message("Nothing happened; the vial is empty.") // https://youtu.be/OrT1jsgiUsE?t=150
            return
        }
        if (target.levels.getOffset(Skill.Constitution) >= 0 && !target.poisoned && target.runEnergy >= MAX_RUN_ENERGY && target !in wave.medics) {
            player.message("That player has full life points.") // https://youtu.be/sUtUvVA_Ugw?t=488
            return
        }
        val doses = vial.last().digitToInt() - 1
        if (!player.inventory.replace(slot, vial, if (doses == 0) "healing_vial" else "healing_vial_$doses")) {
            return
        }
        player.anim("take")
        wave.medics.remove(target)
        // "Healing the person firing the egg launcher interrupts the cannon menu"
        // https://web.archive.org/web/20100315132758/http://www.tip.it/runescape/?page=barbarian_assault.htm
        target.close("egg_launcher")
        val poisoned = target.poisoned
        val level = player.assaultLevel("healer")
        val healed = restore(target, level, HEALED[level - 1])
        wave.score(player, "life_points_healed", healed)
        player.message("You healed $healed health.") // https://youtu.be/sUtUvVA_Ugw?t=138
        // https://youtu.be/7DARxffD5dk?t=81
        target.message("You've been healed $healed life points${if (poisoned) " and your poison is cured" else ""}.")
    }

    /**
     * @return the life points gained
     */
    private fun restore(player: Player, level: Int, amount: Int): Int {
        val before = player.levels.get(Skill.Constitution)
        player.levels.restore(Skill.Constitution, amount)
        // Curing also ends any protection from an antipoison
        if (player.poisoned) {
            player.curePoison()
        }
        // From 20% up to 40% https://oldschool.runescape.wiki/w/Barbarian_Assault/Strategies#Healer
        player.runEnergy = (player.runEnergy + MAX_RUN_ENERGY * (level + 3) / 20).coerceAtMost(MAX_RUN_ENERGY)
        return player.levels.get(Skill.Constitution) - before
    }

    companion object {
        // https://runescape.wiki/w/Rewards_(Barbarian_Assault)?oldid=5043915#Level_Upgrade
        private val HEALED = intArrayOf(100, 150, 200, 250, 350)
    }
}

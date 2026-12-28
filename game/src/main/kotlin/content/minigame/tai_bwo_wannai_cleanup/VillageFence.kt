package content.minigame.tai_bwo_wannai_cleanup

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.suspend.awaitDialogues
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random

/**
 * Four thatch spars rebuild a section of rotten fence, any more only reinforce it
 * https://runescape.wiki/w/Tai_Bwo_Wannai_Cleanup?oldid=3793145#Repairing_the_village_fences
 */
class VillageFence : Script {

    private val stages = listOf("village_fence_rotten", "village_fence_partial", "village_fence_short", "village_fence_medium", "village_fence")

    init {
        objectOperate("Repair", "village_fence_*") { (target) ->
            repair(target)
        }

        objectOperate("Reinforce", "village_fence") { (target) ->
            repair(target)
        }

        itemOnObjectOperate("thatch_spar_*", "village_fence*") { (target, item) ->
            repair(target, item.id)
        }
    }

    /**
     * Uses up the [chosen] spars first, otherwise the densest carried
     */
    private suspend fun Player.repair(target: GameObject, chosen: String = "") {
        if (!TaiBwoWannaiCleanup.reached(this, "started")) {
            message("I should probably talk to someone like Murcaily before I start repairing this.")
            return
        }
        while (awaitDialogues()) {
            val machete = equipped(EquipSlot.Weapon).id
            if (machete != "machete" && !machete.endsWith("_machete")) {
                message("You need to be holding a machete to repair this fence.") // TODO proper message
                break
            }
            val spar = if (inventory.contains(chosen)) chosen else Tables.get("thatch_spars").rows().lastOrNull { inventory.contains(it.rowId) }?.rowId
            if (spar == null) {
                // https://youtu.be/x5clnsQhwtA?t=189
                message("You need some thatching spars in order to repair this fence.")
                break
            }
            anim("${machete}_repair_fence")
            sound("repair_fence")
            pause(Tables.intRange("thatch_spars.$spar.ticks").random(random) - 1)
            // Someone else could have added to it, or it may have collapsed
            val fence = stages.firstNotNullOfOrNull { GameObjects.findOrNull(target.tile, it) } ?: break
            if (!inventory.remove(spar)) {
                break
            }
            anim("${machete}_repair_fence_end")
            sound("repair_fence_end")
            build(fence)
            val row = Rows.get("thatch_spars.$spar")
            exp(Skill.Woodcutting, row.int("xp") / 10.0)
            TaiBwoWannaiCleanup.advance(this, "repaired_fence")
            TaiBwoWannaiCleanup.addFavour(this, row.int("favour"))
            pause(1)
        }
        clearAnim()
    }

    /**
     * Reinforcing a finished [fence] doesn't stop it collapsing
     */
    private fun build(fence: GameObject) {
        val next = stages.getOrNull(stages.indexOf(fence.id) + 1) ?: return
        GameObjects.replace(fence, next, ticks = COLLAPSE_TICKS)
    }

    private companion object {
        // "Fences will always last around 16 minutes"
        const val COLLAPSE_TICKS = 1600
    }
}

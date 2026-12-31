package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.player.bank.bank
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.timer.toTicks
import java.util.concurrent.TimeUnit

class ArmourAnimator : Script {
    private val active = mutableMapOf<String, NPC>()

    init {
        itemOnObjectOperate(obj = "magical_animator") { (target, item) ->
            val metal = METALS.firstOrNull { item.id in pieces(it) }
            if (metal == null) {
                message("Use an unnoted full helm, platebody or platelegs from a bronze to rune armour set.")
                return@itemOnObjectOperate
            }
            animate(target, metal)
        }

        npcCombatAttack(ARMOUR) { refreshDespawn() }
        npcCombatDamage(ARMOUR) { refreshDespawn() }
        canAttack(ARMOUR) { target ->
            if (target.owner != null && target.owner != this) {
                message("That armour isn't yours to fight.") // TODO proper message
                false
            } else {
                true
            }
        }

        npcDeath(ARMOUR) {
            it.respawn = false
            active.remove(get<String>("owner"))
            owner?.inc("warriors_guild_combat_tokens", TOKENS[METALS.indexOf(id.removePrefix("animated_").removeSuffix("_armour"))], max = 65535)
        }
        npcDespawn(ARMOUR) {
            val account = get<String>("owner") ?: return@npcDespawn
            if (active[account] === this) {
                active.remove(account)
                owner?.let { returnArmour(it, this) }
            }
        }
        exited("warriors_guild") { abandon(this) }
        playerDespawn { abandon(this) }
        // Armour is lost when it kills its owner
        playerDeath { abandon(this, returned = false) }
        worldSpawn { active.clear() }
    }

    private suspend fun Player.animate(animator: GameObject, metal: String) {
        if (active.containsKey(accountName)) {
            message("You must finish fighting your animated armour first.")
            return
        }
        val pieces = pieces(metal)
        if (pieces.any { !inventory.contains(it) }) {
            statement("You need a plate body, plate legs and full helm of the same type to activate the armour animator.")
            return
        }
        anim("climb_down")
        statement("You place your armour on the platform where it disappears...", clickToContinue = false)
        delay(2)
        statement("The animator hums, something appears to be working. You stand back...", clickToContinue = false)
        walkToDelay(animator.tile.addY(4))
        face(animator.tile)
        delay(2)
        closeDialogue()
        if (!inventory.transaction { pieces.forEach { remove(it) } }) {
            return
        }
        val npc = NPCs.add("animated_${metal}_armour", animator.tile.addY(1), ticks = IDLE_TICKS, owner = this)
        if (npc.index < 0) {
            inventory.transaction { pieces.forEach { add(it) } }
            message("The animator cannot start right now. Please try again.")
            return
        }
        active[accountName] = npc
        npc.say("I'M ALIVE!")
        npc.anim("warriors_guild_armour_rise")
        npc.interactPlayer(this, "Attack")
    }

    private fun returnArmour(player: Player, npc: NPC) {
        for (piece in pieces(npc.id.removePrefix("animated_").removeSuffix("_armour"))) {
            if (!player.inventory.add(piece)) {
                player.bank.add(piece)
            }
        }
    }

    private fun abandon(player: Player, returned: Boolean = true) {
        val npc = active.remove(player.accountName) ?: return
        if (returned && !npc.dead) {
            returnArmour(player, npc)
        }
        if (!npc.dead && !npc.hide && NPCs.indexed(npc.index) === npc) {
            NPCs.remove(npc)
        }
    }

    private fun NPC.refreshDespawn() {
        if (!dead && !hide && lifecycle < 0) {
            despawn(IDLE_TICKS)
        }
    }

    companion object {
        val METALS = listOf("bronze", "iron", "steel", "black", "mithril", "adamant", "rune")
        val ARMOUR = METALS.joinToString(",") { "animated_${it}_armour" }
        val IDLE_TICKS = TimeUnit.MINUTES.toTicks(2)

        // https://runescape.wiki/w/Warriors%27_Guild?oldid=3754794
        private val TOKENS = listOf(10, 20, 30, 40, 50, 60, 80)

        fun pieces(metal: String) = listOf("${metal}_full_helm", "${metal}_platebody", "${metal}_platelegs")
    }
}

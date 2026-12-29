package content.quest.free.vampire_slayer

import content.entity.combat.killer
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.player
import content.quest.quest
import content.quest.refreshQuestJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.Death.OnDeath
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.carriesItem
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.random

class CountDraynor : Script {
    init {
        npcTimerStart("vampire_slayer_count") { 2 }

        npcTimerTick("vampire_slayer_count") { regenerate() }

        npcCanDie("count_draynor_normal") { canDie() }

        npcDeath("count_draynor_normal") { death -> completeQuest(death) }

        npcDespawn("count_draynor_normal") { clearOwner() }

        playerDespawn { removeCount() }

        playerDeath { removeCount() }
    }

    private fun NPC.regenerate(): Int {
        // Leave a dying Count for the death handler to remove
        if (dead) {
            return Timer.CANCEL
        }
        val owner = Players.findByAccount(get("owner", ""))
        if (owner == null || owner.dead || owner.quest("vampire_slayer") != "armed" || owner.tile.level != tile.level || owner.tile.distanceTo(tile) > 16) {
            NPCs.remove(this)
            return Timer.CANCEL
        }
        owner.remindGarlic()
        // Fast regeneration which garlic reduces: https://runescape.wiki/w/Count_Draynor?oldid=3825112
        // Chance and amounts are guessed
        if (random.nextInt(7) == 0) {
            levels.restore(Skill.Constitution, if (owner.carriesItem("garlic")) 10 else 100)
        }
        return Timer.CONTINUE
    }

    // Repeats every 60 seconds
    private fun Player.remindGarlic() {
        if (carriesItem("garlic") && !hasClock("vampire_slayer_garlic")) {
            start("vampire_slayer_garlic", 100)
            message("The garlic in your pack weakens the vampire.")
        }
    }

    private fun NPC.canDie(): Boolean {
        val owner = Players.findByAccount(get("owner", ""))
        if (owner != null && owner.quest("vampire_slayer") == "armed" && owner.hasVampireTools()) {
            return true
        }
        levels.clear(Skill.Constitution)
        // TODO proper message
        owner?.message("The vampyre regenerates. You need a stake and hammer to finish him off.")
        return false
    }

    private fun NPC.completeQuest(death: OnDeath) {
        death.respawn = false
        death.dropItems = false
        val player = killer as? Player ?: return
        if (player.accountName != get<String>("owner") || player.quest("vampire_slayer") != "armed" || !player.hasVampireTools()) {
            return
        }
        player.slay()
    }

    // https://runescape.wiki/w/Transcript:Vampyre_Slayer#Upon_defeating_Count_Draynor
    private fun Player.slay() {
        if (!consumeStake()) {
            return
        }
        set("vampire_slayer_slain", true)
        clear("vampire_slayer_count")
        refreshQuestJournal()
        message("You have slain the vampire.")
        // Wait for the death animation
        queue("vampire_slayer_slain", 20) {
            player<Neutral>("I should tell Morgan that I've killed the vampire!")
        }
    }

    private fun NPC.clearOwner() {
        val owner = Players.findByAccount(get("owner", ""))
        if (owner?.get<NPC>("vampire_slayer_count") === this) {
            owner.clear("vampire_slayer_count")
        }
    }

    private fun Player.removeCount() {
        NPCs.remove(get<NPC>("vampire_slayer_count"))
        clear("vampire_slayer_count")
    }

    private fun Player.consumeStake(): Boolean {
        if (inventory.remove("stake")) {
            return true
        }
        return equipment.remove("stake")
    }

    companion object {
        internal fun Player.hasVampireTools(): Boolean = carriesItem("stake") && (carriesItem("stake_hammer") || carriesItem("hammer"))
    }
}

package content.quest.member.tree_gnome_village

import content.entity.combat.Combat
import content.entity.combat.killer
import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.quest.quest
import content.quest.refreshQuestJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.Timer

class KhazardWarlord : Script {

    init {
        npcOperate("Talk-to", "khazard_warlord_underground_pass") { (target) ->
            when (quest("tree_gnome_village")) {
                "orb_recovered" -> {
                    // TODO proper dialogues and expressions
                    player<Neutral>("Hello there.")
                    npc<Neutral>("You think you're so clever. You know nothing!")
                    player<Neutral>("What?")
                    npc<Neutral>("I'll crush you and those pesky little green men!")
                }
                "hunt_warlord" -> {
                    challenge()
                    fight(target)
                }
                "warlord_defeated" -> {
                    taunt()
                    recoverOrbs()
                    fight(target)
                }
                "orbs_recovered", "completed" -> {
                    taunt()
                    fight(target)
                }
                else -> {
                    player<Neutral>("Hello, how are you?")
                    npc<Neutral>("Don't speak to me you insignificant wretch! Die in the name of Khazard!")
                }
            }
        }

        npcDeath("khazard_warlord_underground_pass") {
            val player = killer as? Player ?: return@npcDeath
            if (player.quest("tree_gnome_village") !in setOf("hunt_warlord", "warlord_defeated", "orbs_recovered")) {
                return@npcDeath
            }
            if (player["tree_gnome_village_ceremony", 0] != 0 || player.ownsItem("orbs_of_protection")) {
                return@npcDeath
            }
            // Remember the kill if the inventory is full so the orbs can be recovered later
            player["tree_gnome_village"] = "warlord_defeated"
            player.refreshQuestJournal()
            if (!player.recoverOrbs()) {
                player.message("You need a free inventory space to recover the orbs.") // TODO proper message
                return@npcDeath
            }
            Script.launch {
                player.statement("As the warlord falls to the ground, a ghostly vapour floats upwards from his battle-worn armour. Out of sight you hear a shrill scream in the still air of the valley. You search his satchel and find the orbs of protection.")
            }
        }

        npcSpawn("khazard_warlord_underground_pass") {
            clear("warlord_challenger")
            clear("warlord_blocked_ticks")
            clear("warlord_blocked_target")
            softTimers.start("tree_gnome_village_warlord_patience")
        }

        huntPlayer("khazard_warlord_underground_pass", "tree_gnome_village_warlord") { player ->
            if (get("warlord_challenger", -1) == player.index && player.quest("tree_gnome_village") in setOf("hunt_warlord", "warlord_defeated")) {
                Combat.combat(this, player)
            }
        }

        npcTimerStart("tree_gnome_village_warlord_patience") { 1 }

        npcTimerTick("tree_gnome_village_warlord_patience") {
            checkPatience()
            Timer.CONTINUE
        }
    }

    private suspend fun Player.challenge() {
        player<Neutral>("You there, stop!")
        npc<Neutral>("Go back to your pesky little green friends.")
        player<Neutral>("I've come for the orbs.")
        npc<Neutral>("You're out of your depth traveller. These orbs are part of a much larger picture.")
        player<Neutral>("They're stolen goods, now give them here!")
        npc<Neutral>("Ha, you really think you stand a chance? I'll crush you.")
    }

    private suspend fun Player.taunt() {
        // TODO proper dialogues and expressions
        player<Neutral>("I thought I killed you?")
        npc<Neutral>("Fool, warriors blessed by Khazard don't die. You can't kill that which is already dead. However I can kill you!")
    }

    private fun Player.fight(warlord: NPC) {
        warlord["warlord_challenger"] = index
        Combat.combat(warlord, this)
    }

    private fun Player.recoverOrbs(): Boolean {
        if (ownsItem("orbs_of_protection") || !inventory.add("orbs_of_protection")) {
            return false
        }
        set("tree_gnome_village", "orbs_recovered")
        refreshQuestJournal()
        return true
    }

    private fun NPC.checkPatience() {
        val movement = mode as? CombatMovement
        val player = movement?.target as? Player ?: Players.indexed(get("warlord_challenger", -1))
        val encounter = player != null && player.quest("tree_gnome_village") in setOf("hunt_warlord", "warlord_defeated")
        if (dead || player == null || player.dead || player.tile.level != tile.level || (!encounter && movement == null) || hasClock("under_attack") || (movement ?: CombatMovement(this, player)).inAttackRange()) {
            clear("warlord_blocked_ticks")
            clear("warlord_blocked_target")
            return
        }
        if (get("warlord_blocked_target", -1) != player.index) {
            set("warlord_blocked_target", player.index)
            set("warlord_blocked_ticks", 0)
        }
        // Complain once per blocked episode, after roughly thirty seconds (guessed)
        val ticks = get("warlord_blocked_ticks", 0) + 1
        set("warlord_blocked_ticks", ticks.coerceAtMost(51))
        if (ticks == 50) {
            say("Bah, enough of you!")
        }
    }
}

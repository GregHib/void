package content.skill.thieving

import content.entity.combat.attacking
import content.entity.combat.hit.directHit
import content.entity.combat.underAttack
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import org.rsmod.game.pathfinder.LineValidator
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.CombatDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.mode.move.hasLineOfSight
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Interpolation.interpolate
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random

/**
 * Lure a Pollnivneach villager, bandit or thug out of sight, knock them out with a blackjack
 * and pick their pocket twice before they come round.
 * The Lure and Knock-Out options only show once The Feud is complete (the_feud_blackjacking).
 */
class Blackjacking(val combatDefinitions: CombatDefinitions, val lineOfSight: LineValidator) : Script {

    init {
        for (npc in listOf("villager_pollnivneach*", "bandit_pollnivneach*", "menaphite_thug_pollnivneach*")) {
            npcOperate("Lure", npc) { (target) ->
                lure(target)
            }

            npcOperate("Knock-Out", npc) { (target) ->
                knockOut(target)
            }
        }

        npcTimerStart("blackjack_lured") { 1 }

        npcTimerTick("blackjack_lured") {
            // Follow would teleport the victim after a player who has left
            if (dead || inc("blackjack_lure_ticks") >= 17 || !near(lurer())) { // Unknown duration
                Timer.CANCEL
            } else {
                Timer.CONTINUE
            }
        }

        npcTimerStop("blackjack_lured") {
            clear("blackjack_lurer")
            clear("blackjack_lure_ticks")
            resume()
        }

        npcTimerStart("blackjack_knocked_out") { 8 } // Unknown duration

        npcTimerTick("blackjack_knocked_out") { Timer.CANCEL }

        npcTimerStop("blackjack_knocked_out") { death ->
            clear("blackjack_pickpockets")
            if (death) {
                return@npcTimerStop
            }
            clearAnim()
            say("Arghh my head.")
            resume()
        }

        // A failed knock-out can be retried straight away before the victim attacks
        npcTimerStart("blackjack_retaliate") { 2 }

        npcTimerTick("blackjack_retaliate") {
            val attacker = Players.indexed(remove("blackjack_attacker") ?: -1)
            if (!dead && attacker != null && near(attacker)) {
                interactPlayer(attacker, "Attack")
            }
            Timer.CANCEL
        }
    }

    private suspend fun Player.lure(target: NPC) {
        if (target.softTimers.contains("blackjack_knocked_out") || inFight(target)) {
            return
        }
        player<Neutral>("Psst. Come here, I want to show you something.")
        npc<Quiz>("What is it?")
        if (target.softTimers.contains("blackjack_knocked_out") || target.attacking || underAttack || !target.near(this)) {
            return
        }
        target.softTimers.start("blackjack_lured")
        target["blackjack_lurer"] = index
        target.mode = Follow(target, this)
    }

    private suspend fun Player.knockOut(target: NPC) {
        val def = target.def(this)
        val type = Tables.stringOrNull("pickpocket.${def.stringId}.type") ?: return
        val blackjack = Rows.getOrNull("blackjacking.$type") ?: return
        if (target.softTimers.contains("blackjack_knocked_out") || inFight(target)) {
            return
        }
        val weapon = equipped(EquipSlot.Weapon).id
        if (!weapon.contains("blackjack") || weapon == "rubber_blackjack") {
            message("You need to wield a blackjack to do that.") // Unknown message
            return
        }
        if (!has(Skill.Thieving, Tables.int("thieving_types.$type.level"), true)) {
            return
        }
        val name = def.name.lowercase()
        anim("blackjack_knock_out")
        if (watched(target, type) || !success(blackjack.intRange("chance"), weapon)) {
            message("Your blow only glances off the $name's head.", ChatType.Filter)
            target.face(this)
            target.say("I'll kill you for that!")
            target.anim(combatDefinitions.get(def["combat_def", "human"]).attacks.values.first().anim)
            directHit(target, blackjack.int("damage"))
            if (def.options.contains("Attack")) {
                target["blackjack_attacker"] = index
                target.softTimers.start("blackjack_retaliate")
            }
            delay(2)
            return
        }
        target.softTimers.start("blackjack_knocked_out")
        target.mode = PauseMode
        target.anim("blackjack_unconscious")
        target.say("Zzzzzz")
        target["blackjack_pickpockets"] = 2
        exp(Skill.Thieving, blackjack.int("xp") / 10.0)
        message("You smack the $name over the head and render them unconscious.", ChatType.Filter)
        delay(2)
    }

    private fun Player.inFight(target: NPC): Boolean {
        if (underAttack || target.attacking) {
            message("You can't do that during combat.") // Unknown message
            return true
        }
        return false
    }

    /**
     * Blackjacking only works when nobody else of the victim's kind can see it happen
     */
    private fun Player.watched(target: NPC, type: String): Boolean {
        for (npc in NPCs.at(target.tile.regionLevel)) {
            if (npc == target || npc.dead || npc.hide || npc.softTimers.contains("blackjack_knocked_out") || !npc.tile.within(target.tile, 15)) {
                continue
            }
            if (Tables.stringOrNull("pickpocket.${npc.def(this).stringId}.type") == type && lineOfSight.hasLineOfSight(npc, target)) {
                return true
            }
        }
        return false
    }

    private fun Player.success(chances: IntRange, weapon: String): Boolean {
        val level = levels.get(Skill.Thieving).coerceIn(Level.MIN_LEVEL, Level.MAX_LEVEL)
        var chance = interpolate(level, chances.first, chances.last, Level.MIN_LEVEL, Level.MAX_LEVEL)
        if (weapon.startsWith("maple")) {
            chance += chance / 10 // Maple is better than oak or willow, by an unknown amount
        }
        return chance > random.nextInt(255)
    }

    private fun NPC.lurer(): Player? = Players.indexed(get("blackjack_lurer", -1))

    /**
     * Alive, visible and close enough to [player] for the two to still be dealing with each other
     */
    private fun NPC.near(player: Player?): Boolean = player != null && !dead && !hide && tile.level == player.tile.level && tile.within(player.tile, 15)

    private fun NPC.resume() {
        if (!dead && (mode is Follow || mode == PauseMode)) {
            mode = EmptyMode
        }
    }
}

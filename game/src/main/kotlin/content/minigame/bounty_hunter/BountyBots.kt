package content.minigame.bounty_hunter

import content.area.wilderness.inWilderness
import content.entity.combat.killer
import content.entity.combat.underAttack
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.network.client.instruction.ChatPublic
import world.gregs.voidps.type.random

/**
 * Bots which fight in bounty worlds talk like other players and don't have to start from scratch to be given a target
 */
class BountyBots : Script {

    init {
        variableSet("in_wilderness") { _, _, to ->
            if (to == true && bountyHunter && bountyBot && !contains("bounty_target") && get("bounty_bullseye", 0) < 20) {
                set("bounty_bullseye", random.nextInt(20, 61))
            }
        }

        variableSet("bot_fled") { _, _, _ ->
            if (bountyHunter && bountyBot && inWilderness && underAttack) {
                chat("flee")
            }
        }

        playerDeath {
            if (!bountyWorld) {
                return@playerDeath
            }
            chat("death")
            (killer as? Player)?.chat("kill")
        }

        combatStart { target ->
            if (target is Player && bountyHunter && bountyBot) {
                if (!hasClock("bounty_bot_fighting")) {
                    chat("fight")
                }
                start("bounty_bot_fighting", 100)
            }
        }
    }

    /**
     * Sometimes says a random [type] of line from the bounty_bot_chat table, after taking a moment to type it
     */
    private fun Player.chat(type: String) {
        if (!bountyBot || hasClock("bounty_bot_chatted") || random.nextInt(100) >= Tables.int("bounty_bot_chat.$type.chance")) {
            return
        }
        start("bounty_bot_chatted", 50)
        val line = Tables.stringList("bounty_bot_chat.$type.lines").random(random)
        World.queue("bounty_bot_chat_$accountName", initialDelay = random.nextInt(2, 6)) {
            instructions.trySend(ChatPublic(line, 0))
        }
    }
}

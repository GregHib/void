package content.entity.player

import content.area.wilderness.daemonheim.DungeoneeringParty.Companion.inDungeoneering
import content.entity.combat.underAttack
import content.entity.player.dialogue.type.choice
import content.minigame.duel_arena.duel
import content.minigame.duel_arena.forfeitDuel
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.AccountManager
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.entity.character.player.Player

class Exit(val accounts: AccountManager, val worlds: Worlds) : Script {

    init {
        interfaceOption("Exit", "toplevel*:logout") {
            open("logout")
        }

        interfaceOption(id = "logout:*") {
            // Duellers are offered a forfeit instead of a refusal
            if (duel?.active == true) {
                forfeitDuel()
                return@interfaceOption
            }
            if (underAttack) {
                message("You can't log out until 8 seconds after the end of combat.")
                return@interfaceOption
            }
            if (worlds.shared && inDungeoneering && !leaveDungeon()) {
                return@interfaceOption
            }
            accounts.logout(this, true, toLobby = it.component == "lobby")
        }
    }

    /**
     * Dungeons only exist on the world they were started on
     */
    private suspend fun Player.leaveDungeon(): Boolean {
        var leave = false
        // TODO proper message
        choice("You can only return to this dungeon on ${Settings.worldName}. Log out?") {
            option("Yes.") { leave = true }
            option("No.")
        }
        return leave
    }
}

package content.minigame.clan_wars

import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.nameEntry
import content.social.clan.clan
import content.social.friend.friend
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.type.random

/**
 * The purple portal in the Challenge Hall, for joining your clan's war or watching someone else's.
 */
class ClanWarsPortal : Script {

    init {
        objectOperate("Enter", "clan_wars_challenge_portal") {
            val war = clan?.let { ClanWarsBattle.war(it) }
            if (war == null) {
                watchOther()
                return@objectOperate
            }
            showRules(war)
        }

        interfaceOption(id = "clan_wars_setup:fight") {
            val war = joining() ?: return@interfaceOption
            if (war.open) {
                ClanWarsBattle.fight(this, war)
                // Either is sent, but not to the leaders as the war starts https://youtu.be/HiBfqT4aFP0
                message(if (random.nextBoolean()) "Get ready for battle!" else "Get ready for war!")
            } else {
                ClanWarsBattle.watch(this, war)
                message("This battle can't accept new players now that it's started. You can watch from here.") // https://youtu.be/VUrbXy6lDd0
            }
        }

        interfaceOption(id = "clan_wars_setup:watch") {
            ClanWarsBattle.watch(this, joining() ?: return@interfaceOption)
        }

        objectOperate("Escape", "clan_wars_exit_portal_*") {
            ClanWarsBattle.leave(this)
        }

        objectOperate("Leave", "clan_wars_viewing_portal*") {
            ClanWarsBattle.leave(this)
        }
    }

    /**
     * Same screen as when setting up, but with buttons to watch or fight. https://youtu.be/pD04mp5q-NE?t=21
     */
    private fun Player.showRules(war: ClanWar) {
        this["clan_wars_challenge"] = -1
        for (rule in ClanWar.ruleNames) {
            clear("clan_wars_$rule")
        }
        open("clan_wars_setup")
        // The client resets the rules it shows when opened, so they have to be sent afterwards
        World.queue("clan_wars_rules_$index", 1) {
            if (hasOpen("clan_wars_setup") && clanWar == null) {
                for (rule in ClanWar.ruleNames) {
                    set("clan_wars_$rule", war.rule(rule))
                }
            }
        }
    }

    private fun Player.joining(): ClanWar? {
        if (clanWar != null) {
            return null
        }
        val war = clan?.let { ClanWarsBattle.war(it) }
        if (war == null) {
            message("The war has ended.") // TODO proper message
            closeMenu()
        }
        return war
    }

    // https://runescape.wiki/w/Clan_Wars?oldid=3861059#Challenging_and_Entering_the_Portal
    // Options are from https://youtu.be/da053KpTwh8?t=206
    // TODO proper messages when there's nothing to watch
    private suspend fun Player.watchOther() {
        choice("Your clan does not appear to be in a clan war.") {
            option("I want to watch a friend's clan war.") {
                val friend = Players.find(nameEntry("Enter the name of a friend:"))
                val war = friend?.clanWar
                if (friend == null || war == null || !friend(friend) || war.stage == ClanWarStage.Setup || war.stage == ClanWarStage.Finished) {
                    message("That friend isn't in a clan war.")
                    return@option
                }
                ClanWarsBattle.watch(this, war)
            }
            option("Show me a battle - any battle.") {
                val war = ClanWarsBattle.random()
                if (war == null) {
                    message("There are no clan wars taking place at the moment.")
                    return@option
                }
                ClanWarsBattle.watch(this, war)
            }
            option("Oh, forget it.")
        }
    }
}

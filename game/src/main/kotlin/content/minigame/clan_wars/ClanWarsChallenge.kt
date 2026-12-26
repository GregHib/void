package content.minigame.clan_wars

import content.area.wilderness.inWilderness
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import content.social.clan.clan
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.menu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.clan.Clan
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.req.hasRequest
import world.gregs.voidps.engine.entity.character.player.req.request

/**
 * Challenging another clan and agreeing on the rules of the war.
 *
 * Follows the game guide from January 2011:
 * https://web.archive.org/web/20110111011533/http://www.runescape.com/kbase/guid/clan_wars
 */
class ClanWarsChallenge : Script {

    init {
        entered("clan_wars") {
            updateOption()
        }

        exited("clan_wars") {
            options.remove("Challenge")
            // The wilderness outside takes the same slot
            if (inWilderness) {
                options.set(1, "Attack")
            }
        }

        variableSet("clan") { _, _, _ ->
            if (tile in Areas["clan_wars"]) {
                updateOption()
            }
            if (clanWar?.stage == ClanWarStage.Setup) {
                closeMenu()
            }
        }

        // Those knocked out as a war ends are back in the hall before they've left it
        variableSet("clan_war") { _, _, to ->
            if (to == null && tile in Areas["clan_wars"]) {
                updateOption()
            }
        }

        playerOperate("Challenge") { (target) ->
            if (tile in Areas["clan_wars"]) {
                challenge(target)
            }
        }

        interfaceOption(id = "clan_wars_setup:victory_*,clan_wars_setup:time_limit_*,clan_wars_setup:ignore_stragglers_*") {
            change(it.component.substringBeforeLast("_"), it.component.substringAfterLast("_").toInt())
        }

        interfaceOption(id = "clan_wars_setup:item_loss,clan_wars_setup:no_*") {
            change(it.component, 1 - (clanWar?.rule(it.component) ?: return@interfaceOption))
        }

        interfaceOption(id = "clan_wars_setup:magic") {
            val current = clanWar?.rule("magic") ?: return@interfaceOption
            // Free worlds only have the standard spellbook
            change("magic", if (World.members) (current + 1) % 4 else current % 3 + 1)
        }

        interfaceOption(id = "clan_wars_setup:arena") {
            // Each arena is made of four components
            val arena = it.itemSlot / 4
            if (arena in 0 until ARENAS) {
                change("arena", arena)
            }
        }

        interfaceOption(id = "clan_wars_setup:accept") {
            accept()
        }

        interfaceOption(id = "clan_wars_setup:close") {
            closeMenu()
        }

        interfaceOpened("clan_wars_setup") { id ->
            interfaces.sendText(id, "title", "Clan Wars Options")
            interfaceOptions.unlockAll(id, "arena", 0 until ARENAS * 4)
            close("inventory")
            open("clan_wars_overview")
            tab(Tab.Inventory)
        }

        // Walking away or closing the rules calls off the challenge
        interfaceClosed("clan_wars_setup") {
            close("clan_wars_overview")
            open("inventory")
            val war = clanWar
            if (war == null) {
                // Only reading the rules
                for (rule in ClanWar.ruleNames) {
                    clear("clan_wars_$rule")
                }
                return@interfaceClosed
            }
            if (war.stage == ClanWarStage.Setup) {
                decline(this, war)
            }
        }

        playerDespawn {
            val war = clanWar ?: return@playerDespawn
            if (war.stage == ClanWarStage.Setup) {
                decline(this, war)
            }
        }
    }

    private fun Player.updateOption() {
        options.remove("Challenge")
        val clan = clan ?: return
        if (clan.hasRank(this, ClanRank.Captain)) {
            options.set(1, "Challenge")
        }
    }

    private fun Player.challenge(target: Player) {
        if (clanWar != null || !canChallenge(target)) {
            return
        }
        if (target.clanWar != null || target.menu != null) {
            message("The other player is busy.", ChatType.Trade)
            return
        }
        message("Sending challenge request...", ChatType.Trade) // https://youtu.be/Ka7CZpzbm_0?t=3
        if (!target.hasRequest(this, "clan_war")) {
            target.message("wishes to challenge your clan to a Clan War.", ChatType.ChallengeClanWar, name = name) // TODO proper message, only the end is seen in https://youtu.be/0b4MKSTUrxo?t=6
        }
        request(target, "clan_war") { requester, acceptor ->
            setup(requester, acceptor)
        }
    }

    // Messages about the other player are from https://youtu.be/Ka7CZpzbm_0?t=3
    // TODO proper messages for the rest
    private fun Player.canChallenge(target: Player): Boolean {
        val clan = clan
        val other = target.clan
        val refusal = when {
            clan == null -> "You have to be in a clan to challenge players."
            !clan.hasRank(this, ClanRank.Captain) -> "Your clan rank is not high enough to challenge other clans."
            other == null -> "This player is not in a clan."
            other.owner == clan.owner -> "You can't challenge someone from your own clan."
            !other.hasRank(target, ClanRank.Captain) -> "They don't have a high-enough rank to accept a challenge."
            ClanWarsBattle.war(clan) != null -> "Your clan is already in a war."
            ClanWarsBattle.war(other) != null -> "Their clan appears to be fighting already."
            target.tile !in Areas["clan_wars"] -> "The other player has left the Challenge Hall."
            else -> return true
        }
        message(refusal)
        return false
    }

    private fun setup(challenger: Player, opponent: Player) {
        val first: Clan = challenger.clan ?: return
        val second: Clan = opponent.clan ?: return
        val war = ClanWar(ClanWarTeam(challenger, first, "south"), ClanWarTeam(opponent, second, "north"))
        if (!World.members) {
            war.rules["magic"] = 1
        }
        for (team in war.teams) {
            val player = team.leader
            // Opened first so closing whatever they had open doesn't decline the new challenge
            player.closeMenu()
            for (rule in ClanWar.ruleNames) {
                player["clan_wars_$rule"] = war.rule(rule)
            }
            player["clan_wars_challenge"] = war.opponent(team).leader.index
            player.open("clan_wars_setup")
            player["clan_war"] = war
        }
    }

    private fun Player.change(rule: String, value: Int) {
        val war = clanWar ?: return
        if (war.stage != ClanWarStage.Setup) {
            return
        }
        war.rules[rule] = value
        war.accepted.clear()
        for (team in war.teams) {
            team.leader["clan_wars_$rule"] = value
            team.leader["clan_wars_accepted"] = false
            team.leader["clan_wars_opponent_accepted"] = false
        }
    }

    private fun Player.accept() {
        val war = clanWar ?: return
        // The client doesn't let rules without any way to fight be accepted either
        if (war.stage != ClanWarStage.Setup || !canFight(war)) {
            return
        }
        val team = war.teams.first { it.leader == this }
        war.accepted.add(team)
        this["clan_wars_accepted"] = true
        war.opponent(team).leader["clan_wars_opponent_accepted"] = true
        if (war.accepted.size < war.teams.size) {
            return
        }
        val opponent = war.opponent(team).leader
        if (!canChallenge(opponent)) {
            closeMenu()
            return
        }
        ClanWarsBattle.start(war)
    }

    /**
     * Binding spells don't do damage, so aren't enough on their own
     */
    private fun canFight(war: ClanWar): Boolean = war.rule("no_melee") == 0 ||
        war.rule("no_ranged") == 0 ||
        war.rule("magic") < 2 ||
        (World.members && war.rule("no_summoning") == 0)

    private fun decline(player: Player, war: ClanWar) {
        war.stage = ClanWarStage.Finished
        for (team in war.teams) {
            val leader = team.leader
            leader.clear("clan_war")
            leader.clear("clan_wars_accepted")
            leader.clear("clan_wars_opponent_accepted")
            for (rule in ClanWar.ruleNames) {
                leader.clear("clan_wars_$rule")
            }
            if (leader != player) {
                leader.message("Other player declined the challenge.", ChatType.Trade) // TODO proper message
                leader.closeMenu()
            }
        }
    }

    companion object {
        private const val ARENAS = 5
    }
}

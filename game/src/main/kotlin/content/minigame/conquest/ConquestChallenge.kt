package content.minigame.conquest

import content.minigame.conquest.ConquestBattle.Companion.canStartConquest
import content.minigame.conquest.ConquestBattle.Companion.startConquest
import content.minigame.duel_arena.DuelArena.Companion.duelReturnItems
import content.social.ignore.ignores
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.menu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.req.hasRequest
import world.gregs.voidps.engine.entity.character.player.req.removeRequest
import world.gregs.voidps.engine.entity.character.player.req.request
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.sendInventory
import world.gregs.voidps.engine.queue.strongQueue

/**
 * Challenging another player in the challenge chamber: pick a regular or staked Conquest, agree the maximum turn time
 * (and stakes) on the options screen, then both confirm.
 */
class ConquestChallenge : Script {

    init {
        playerOperate("Challenge") { (target) ->
            if (tile !in Areas["conquest_challenge_chamber"] || target.tile !in Areas["conquest_challenge_chamber"]) {
                return@playerOperate
            }
            if (conquestMatch != null || !canStartConquest()) {
                return@playerOperate
            }
            // Accepting a pending challenge skips the type selection
            for (type in TYPES) {
                if (target.hasRequest(this, type)) {
                    challenge(target, type)
                    return@playerOperate
                }
            }
            set("conquest_challenge_target", target)
            set("conquest_challenge_type", "regular")
            open("conquest_challenge_type")
        }

        interfaceOption("Regular Conquest", "conquest_challenge_type:regular") {
            set("conquest_challenge_type", "regular")
        }

        interfaceOption("Staked Conquest", "conquest_challenge_type:staked") {
            set("conquest_challenge_type", "staked")
        }

        interfaceOption("Challenge", "conquest_challenge_type:challenge") {
            val target: Player = get("conquest_challenge_target") ?: return@interfaceOption
            val type = "conquest_${get("conquest_challenge_type", "regular")}"
            closeMenu()
            challenge(target, type)
        }

        interfaceClosed("conquest_challenge_type") {
            clear("conquest_challenge_target")
        }

        interfaceOption(id = "conquest_options:time_*,conquest_stake_options:time_*") {
            val match = conquestMatch ?: return@interfaceOption
            if (match.stage != ConquestMatch.Stage.Options) {
                return@interfaceOption
            }
            val time = it.component.removePrefix("time_").toInt()
            for (player in match.players) {
                player["conquest_turn_time"] = time
            }
            resetAccept(match)
        }

        interfaceOption("Accept", "conquest_options:accept,conquest_stake_options:accept") {
            val match = conquestMatch ?: return@interfaceOption
            if (match.stage != ConquestMatch.Stage.Options || !hasSpace(match)) {
                return@interfaceOption
            }
            accept(match, match.screen)
            if (match.accepted.size == 2) {
                confirm(match)
            }
        }

        interfaceOption("Accept", "conquest_options_confirm:accept,conquest_stake_confirm:accept") {
            val match = conquestMatch ?: return@interfaceOption
            if (match.stage != ConquestMatch.Stage.Confirm) {
                return@interfaceOption
            }
            accept(match, match.confirmScreen)
            if (match.accepted.size == 2) {
                begin(match)
            }
        }

        interfaceOption(id = "conquest_options:decline,conquest_stake_options:decline,conquest_options_confirm:decline,conquest_stake_confirm:decline") {
            decline(conquestMatch ?: return@interfaceOption, this)
        }

        // Walking away or any other close whilst agreeing terms declines the challenge.
        // Moving between screens also closes the previous one, so only the current stage's screen counts.
        interfaceClosed("conquest_options,conquest_stake_options,conquest_options_confirm,conquest_stake_confirm") { id ->
            val match = conquestMatch ?: return@interfaceClosed
            val current = when (match.stage) {
                ConquestMatch.Stage.Options -> match.screen
                ConquestMatch.Stage.Confirm -> match.confirmScreen
                else -> return@interfaceClosed
            }
            if (id == current) {
                decline(match, this)
            }
        }

        playerDespawn {
            decline(conquestMatch ?: return@playerDespawn, this)
        }
    }

    private fun Player.challenge(target: Player, type: String) {
        if (conquestMatch != null || tile !in Areas["conquest_challenge_chamber"] || target.tile !in Areas["conquest_challenge_chamber"]) {
            return
        }
        if (target.conquestMatch != null || target.menu != null) {
            message("The other player is busy at the moment.") // Guessed wording
            return
        }
        val staked = type == "conquest_staked"
        message("Challenging ${target.name}.")
        // No challenge reaches a player who is ignoring the challenger
        if (target.ignores(this)) {
            return
        }
        if (!target.hasRequest(this, type)) {
            target.message("$name has challenged you to a ${if (staked) "staked" else "regular"} Conquest.")
        }
        request(target, type) { requester, acceptor ->
            start(requester, acceptor, staked)
        }
    }

    private fun start(requester: Player, acceptor: Player, staked: Boolean) {
        val match = ConquestMatch(requester, acceptor, staked)
        for (player in match.players) {
            val opponent = match.opponent(player)
            for (type in TYPES) {
                player.removeRequest(opponent, type)
            }
            player.closeMenu()
            player["conquest_match"] = match
            player["conquest_turn_time"] = DEFAULT_TURN_TIME
            player.duelReturnItems(player.conquestStake)
            player.otherConquestStake.clear()
            val screen = match.screen
            player.open(screen)
            player.interfaces.sendText(screen, "title", "Conquest vs. ${opponent.name}")
            if (!staked) {
                player.interfaces.sendText(screen, "status", "")
                continue
            }
            player.interfaces.close("inventory")
            player.interfaces.open("duel2_side")
            player.interfaceOptions.apply {
                send("duel2_side", "offer")
                unlockAll("duel2_side", "offer", 0 until 28)
                unlockAll(screen, "offer", 0 until STAKE_SLOTS)
                unlockAll(screen, "other_offer", 0 until STAKE_SLOTS)
            }
            player.sendInventory("conquest_stake")
        }
        if (staked) {
            ConquestStake.sendValues(match)
        }
    }

    /**
     * Both players are checked but only the accepting player is told why the Conquest can't start
     */
    private fun Player.hasSpace(match: ConquestMatch): Boolean {
        if (!match.staked) {
            return true
        }
        val opponent = match.opponent(this)
        val needed = conquestStake.count + opponent.conquestStake.count
        // Wording guessed
        when {
            needed > inventory.spaces -> message("You do not have enough space for the stake.")
            needed > opponent.inventory.spaces -> message("Your opponent does not have enough space for the stake.")
            else -> return true
        }
        return false
    }

    private fun Player.accept(match: ConquestMatch, screen: String) {
        val opponent = match.opponent(this)
        match.accepted.add(accountName)
        // The staked options screen's only text line describes the stakes
        if (screen != "conquest_stake_options") {
            interfaces.sendText(screen, "status", "Waiting for other player...")
            opponent.interfaces.sendText(screen, "status", "Other player has accepted.")
        }
    }

    private fun confirm(match: ConquestMatch) {
        match.stage = ConquestMatch.Stage.Confirm
        match.accepted.clear()
        for (player in match.players) {
            player.interfaces.remove(match.screen)
            if (match.staked) {
                player.interfaces.close("duel2_side")
                player.interfaces.open("inventory")
            }
            player.open(match.confirmScreen)
            player.interfaces.sendText(match.confirmScreen, "status", "")
        }
    }

    private fun begin(match: ConquestMatch) {
        match.stage = ConquestMatch.Stage.Battle
        // 0:30 is the variable's default so isn't stored
        val turnTime: Int = match.challenger["conquest_turn_time", 0]
        for (player in match.players) {
            player.closeMenu()
            player.message("Loading - please wait.")
        }
        match.challenger.strongQueue("conquest_start") {
            startConquest(match.challenged, turnTime)
        }
    }

    companion object {
        val TYPES = listOf("conquest_regular", "conquest_staked")
        private const val DEFAULT_TURN_TIME = 1
        private const val STAKE_SLOTS = 40

        fun resetAccept(match: ConquestMatch) {
            if (match.accepted.isEmpty()) {
                return
            }
            match.accepted.clear()
            if (match.staked) {
                return
            }
            for (player in match.players) {
                player.interfaces.sendText(match.screen, "status", "")
            }
        }

        /**
         * Calls the Conquest off whilst terms are being agreed, or whilst it loads before either player is on the board
         */
        fun decline(match: ConquestMatch, player: Player) {
            val loading = match.stage == ConquestMatch.Stage.Battle && match.players.none { it.contains("conquest_battle") }
            if (match.stage != ConquestMatch.Stage.Options && match.stage != ConquestMatch.Stage.Confirm && !loading) {
                return
            }
            match.stage = ConquestMatch.Stage.Finished
            for (it in match.players) {
                it.clear("conquest_match")
                it.closeMenu()
                if (match.staked) {
                    it.interfaces.close("duel2_side")
                    it.interfaces.open("inventory")
                }
            }
            if (match.staked) {
                ConquestStake.settle(match, null)
            }
            match.opponent(player).message("Your opponent has declined the Conquest.") // Guessed wording
        }
    }
}

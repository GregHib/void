package content.minigame.fist_of_guthix

import content.entity.combat.attackers
import content.entity.combat.damageDealers
import content.entity.combat.hit.directHit
import content.entity.effect.toxin.cureDisease
import content.entity.effect.toxin.curePoison
import content.entity.player.combat.special.MAX_SPECIAL_ATTACK
import content.entity.player.combat.special.specialAttackEnergy
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.effect.energy.MAX_RUN_ENERGY
import content.entity.player.effect.energy.runEnergy
import content.entity.proj.shoot
import content.skill.magic.book.modern.unblockTeleport
import content.skill.prayer.getActivePrayerVarKey
import world.gregs.voidps.cache.definition.data.InterfaceDefinition
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHint
import world.gregs.voidps.engine.client.clearHinted
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.encode.HintType
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

/**
 * Two rounds of one player hunting the other, who gathers charges until they're killed or time runs out.
 * Every match shares one arena and is run by Fiara, the guardian of the site.
 * https://runescape.wiki/w/Fist_of_Guthix?oldid=5080457
 */
class FistOfGuthix : Script {

    private val waiting = LinkedHashSet<Player>()
    private val matches = mutableListOf<FogMatch>()
    private var fiara: NPC? = null
    private var pairingTicks = 0

    init {
        npcSpawn("fiara") {
            // Another Fiara watches over the Tears of Guthix cavern
            if (tile in Areas["fist_of_guthix_lobby"]) {
                fiara = this
            }
        }

        objectOperate("Go-through", "fist_of_guthix_lobby_passageway") {
            if (tile in Areas["fist_of_guthix_waiting_room"]) {
                leaveWaitingRoom(this)
                tele(LOBBY_PASSAGE)
            } else {
                enterWaitingRoom()
            }
        }

        objectOperate("Exit-through", "fist_of_guthix_forfeit_tunnel_*") {
            val match = fogMatch ?: return@objectOperate
            choice("Leave the arena and forfeit the game?") {
                // TODO proper message
                option("Yes.") {
                    if (fogMatch === match) {
                        forfeit(match, match.side(this))
                    }
                }
                option("No.")
            }
        }

        npcTimerStart("fist_of_guthix") { 1 }

        npcTimerTick("fist_of_guthix") {
            tickWaitingRoom()
            for (match in matches.toList()) {
                tick(match)
            }
            matches.removeIf { it.stage == FogStage.Finished }
            if (waiting.isEmpty() && matches.isEmpty()) Timer.CANCEL else Timer.CONTINUE
        }

        playerDeath {
            if (waiting.contains(this)) {
                leaveWaitingRoom(this)
                it.dropItems = false
                it.teleport = Areas["fist_of_guthix_lobby_return"].random()
                return@playerDeath
            }
            val match = fogMatch ?: return@playerDeath
            val side = match.side(this)
            side.death = it
            it.dropItems = false
            it.teleport = side.start
            if (match.stage != FogStage.Hunt) {
                return@playerDeath
            }
            if (match.isHunted(this)) {
                endRound(match)
            }
        }

        playerSpawn {
            // Matches don't survive a restart
            if (tile in Areas["fist_of_guthix_arena"] || tile in Areas["fist_of_guthix_waiting_room"]) {
                FogSupplies.remove(this)
                tele(Areas["fist_of_guthix_lobby_return"])
            }
        }

        playerDespawn {
            val match = fogMatch ?: return@playerDespawn
            if (World.stopping) {
                cancel(match)
            } else {
                forfeit(match, match.side(this))
            }
        }

        // Anyone moved out by other means, such as a moderator
        exited("fist_of_guthix_waiting_room") {
            leaveWaitingRoom(this)
        }

        exited("fist_of_guthix_arena") {
            val match = fogMatch ?: return@exited
            if (tile !in Areas["fist_of_guthix_arena"]) {
                forfeit(match, match.side(this), teleport = false)
            }
        }
    }

    private suspend fun Player.enterWaitingRoom() {
        if (!get("fist_of_guthix_completed_fiara_what_is_this_place_dialogue", false)) {
            npc<Angry>("getorix", "You cannot go in there unless you've talked to Lady Fiara!")
            return
        }
        if (waiting.size + matches.size * 2 >= MAX_PLAYERS) {
            message("The game is full at the moment. Please try again later.") // TODO proper message
            return
        }
        if (FogSupplies.forbidden(this) != null) {
            message("You can't take that item into the arena.") // TODO proper message
            return
        }
        if (!FogSupplies.give(this)) {
            message("You don't have enough inventory space for your supplies.") // TODO proper message
            return
        }
        waiting.add(this)
        tele(WAITING_PASSAGE)
        val fiara = fiara ?: return
        if (!fiara.softTimers.contains("fist_of_guthix")) {
            fiara.softTimers.start("fist_of_guthix")
        }
    }

    private fun leaveWaitingRoom(player: Player) {
        if (waiting.remove(player)) {
            FogSupplies.remove(player)
        }
    }

    /**
     * Those who enter wait a few seconds before being told there's not enough players https://youtu.be/ZiG1y4tLTSY?t=190
     */
    private fun tickWaitingRoom() {
        if (waiting.isEmpty() || ++pairingTicks < PAIRING_TICKS) {
            return
        }
        pairingTicks = 0
        if (waiting.size < minPlayers) {
            for (player in waiting) {
                player.interfaces.sendText("fist_of_guthix_waiting", "status", "Not enough<br>players.")
            }
            return
        }
        val players = waiting.filter { it.queue.isEmpty() && !it.dead }.shuffled(random)
        for (index in 0 until players.size - 1 step 2) {
            startMatch(players[index], players[index + 1])
        }
    }

    private fun startMatch(first: Player, second: Player) {
        val match = FogMatch(first, second)
        matches.add(match)
        for (side in match.sides) {
            val player = side.player
            waiting.remove(player)
            player["fist_of_guthix_match"] = match
            player["in_pvp"] = true
            player.options.set(ATTACK_SLOT, "Attack")
            // Would otherwise keep on boosting throughout the match
            player.softTimers.stop("overload_hits")
            player.timers.stop("overload")
        }
        prepareRound(match)
        for (side in match.sides) {
            openHud(match, side)
        }
        announce(match, "first")
    }

    /**
     * https://youtu.be/suDefmvoGrI?t=311
     */
    private fun announce(match: FogMatch, round: String) {
        for (side in match.sides) {
            side.player.message("<dark_green>The $round round of the game is about to begin.")
        }
        match.hunted.player.message("<red>The effectiveness of your stats has been reduced.")
    }

    private fun openHud(match: FogMatch, side: FogSide) {
        val player = side.player
        val opponent = match.opponent(player)
        player["fist_of_guthix_opponent"] = opponent.name
        player["fist_of_guthix_opponent_combat"] = opponent.combatLevel
        player.open("fist_of_guthix")
        refreshRole(match, side)
        match.refreshCharges()
    }

    /**
     * Puts both players by opposite stone dispensers with their stats restored
     */
    private fun prepareRound(match: FogMatch) {
        val starts = Tables.get("fist_of_guthix_starts").rows().random(random)
        val swap = random.nextBoolean()
        match.stage = FogStage.Countdown
        match.ticks = 0
        for ((index, side) in match.sides.withIndex()) {
            side.start = starts.tile(if ((index == 0) != swap) "first" else "second")
            restore(side)
            val player = side.player
            player.closeInterfaces()
            player.mode = EmptyMode
            player.steps.clear()
            player.start("movement_delay", COUNTDOWN_TICKS)
            player.tele(side.start)
            player["fist_of_guthix_time"] = 0
            refreshRole(match, side)
        }
        markOpponents(match)
    }

    private fun refreshRole(match: FogMatch, side: FogSide) {
        val hunted = match.hunted === side
        val player = side.player
        // Lets the client count elemental and catalytic runes (cs2 19) and tell the hunted to pick up a stone (cs2 955)
        player["minigame_format"] = if (hunted) "fist_of_guthix" else "fist_of_guthix_hunter"
        player["fist_of_guthix_played_hunted"] = side.playedHunted
        player.interfaces.sendVisibility("fist_of_guthix", "hunting", !hunted)
        player.interfaces.sendVisibility("fist_of_guthix", "hunted_by", hunted)
        remindStone(match, side)
    }

    /**
     * The hunted are told to pick up a stone for as long as they don't have one
     */
    private fun remindStone(match: FogMatch, side: FogSide) {
        side.player.interfaces.sendVisibility("fist_of_guthix", "stone_reminder", match.hunted === side && !FogSupplies.hasStone(side.player))
    }

    private fun markOpponents(match: FogMatch) {
        for (side in match.sides) {
            if (match.other(side).house == null) {
                side.player.markHint(match.other(side).player)
            }
        }
    }

    private fun tick(match: FogMatch) {
        match.ticks++
        when (match.stage) {
            FogStage.Countdown -> countdown(match)
            FogStage.Hunt -> hunt(match)
            // The dead are only moved once they've finished dying
            FogStage.Break -> if (match.ticks >= BREAK_TICKS && match.sides.none { it.player.dead }) {
                nextRound(match)
            }
            FogStage.Finished -> {}
        }
    }

    private fun countdown(match: FogMatch) {
        if (match.ticks == 1 && match.round == 0) {
            // The script reads the opponent's name, which the client only applies after a frame
            for (side in match.sides) {
                side.player.shortenOpponentName()
            }
        }
        remindStone(match, match.hunted)
        // Three, two, one, two ticks apart https://youtu.be/suDefmvoGrI?t=397
        val remaining = COUNTDOWN_TICKS - match.ticks
        for (side in match.sides) {
            if (remaining > 0 && remaining % 2 == 0) {
                side.player.say((remaining / 2).toString())
            } else if (remaining <= 0) {
                side.player.say("Go!")
                side.player.stop("movement_delay")
            }
        }
        if (remaining <= 0) {
            match.stage = FogStage.Hunt
            match.ticks = 0
            match.hunted.playedHunted = true
        }
    }

    private fun Player.shortenOpponentName() {
        val definition = InterfaceDefinitions.get("fist_of_guthix")
        val text = InterfaceDefinitions.getComponent("fist_of_guthix", "opponent") ?: return
        val tooltip = InterfaceDefinitions.getComponent("fist_of_guthix", "opponent_tooltip") ?: return
        sendScript("fist_of_guthix_opponent_name", InterfaceDefinition.pack(definition.id, text.index), InterfaceDefinition.pack(definition.id, tooltip.index))
    }

    private fun hunt(match: FogMatch) {
        for (side in match.sides) {
            side.player["fist_of_guthix_time"] = match.ticks
        }
        if (match.sides.any { it.death != null && !it.player.dead }) {
            // Dying clears any arrows pointing at a player
            match.sides.forEach { it.death = null }
            markOpponents(match)
        }
        val hunted = match.hunted
        val player = hunted.player
        val wielding = player.equipped(EquipSlot.Weapon).id.startsWith("stone_of_power")
        remindStone(match, hunted)
        if (hunted.house != null) {
            if (++hunted.houseTicks % HOUSE_DAMAGE_TICKS == 0) {
                player.directHit(HOUSE_DAMAGE.random(random))
            }
        } else if (wielding && match.ticks % CHARGE_TICKS == 0 && !player.dead) {
            charge(match, hunted)
        }
        if (match.stage == FogStage.Hunt && (match.ticks >= ROUND_TICKS || hunted.charges >= MAX_CHARGES)) {
            endRound(match)
        }
    }

    /**
     * The closer to the fist the more a stone charges, and the more it hurts.
     * https://runescape.wiki/w/Stone_of_power?oldid=4550611
     */
    private fun charge(match: FogMatch, side: FogSide) {
        val player = side.player
        val gathered = match.charge(player.tile)
        side.charges = (side.charges + gathered).coerceAtMost(MAX_CHARGES)
        side.pulses++
        // Energy is drawn from close by, not from the fist itself https://youtu.be/suDefmvoGrI?t=453
        player.tile.add(random.nextInt(-3, 4), random.nextInt(-3, 4)).shoot("stone_of_power_energy", player, delay = 0, flightTime = 35)
        player.gfx("stone_of_power_charge", delay = 45)
        match.refreshCharges()
        val stone = FogSupplies.stone(side.charges)
        val held = player.equipped(EquipSlot.Weapon).id
        if (held != stone) {
            player.equipment.replace(EquipSlot.Weapon.index, held, stone)
        }
        if (side.pulses % CHARGES_PER_DAMAGE != 0) {
            return
        }
        player.gfx("stone_of_power_damage")
        player.directHit(if (gathered > LOW_CHARGE) HIGH_DAMAGE else LOW_DAMAGE)
    }

    private fun endRound(match: FogMatch) {
        match.stage = FogStage.Break
        match.ticks = 0
        for (side in match.sides) {
            side.house = null
            side.player.unseen = false
            // Projectiles in the air must not land in the next round
            side.player.queue.clear("hit")
            side.player.attackers.clear()
            side.player.clearHint(HintType.PLAYER)
            FogSupplies.removeStone(side.player)
            if (side.player.mode != EmptyMode) {
                side.player.mode = EmptyMode
            }
        }
    }

    private fun nextRound(match: FogMatch) {
        if (match.round++ == 0) {
            match.hunted = match.hunter
            prepareRound(match)
            match.refreshCharges()
            announce(match, "second")
            return
        }
        val (first, second) = match.sides
        finish(
            match,
            when {
                first.charges > second.charges -> first
                second.charges > first.charges -> second
                else -> null
            },
        )
    }

    private fun finish(match: FogMatch, winner: FogSide?) {
        match.stage = FogStage.Finished
        for (side in match.sides) {
            leave(side)
            side.player.tele(Areas["fist_of_guthix_lobby_return"])
            FogSupplies.returnAmmo(side.player)
        }
        val first = winner ?: match.sides.first()
        FogResults.record(first, match.other(first), tied = winner == null)
        for (side in match.sides) {
            FogResults.give(side, match.other(side), won = side === winner)
        }
    }

    /**
     * Ends the match without a result as neither player is to blame
     */
    private fun cancel(match: FogMatch) {
        match.stage = FogStage.Finished
        for (side in match.sides) {
            leave(side)
            side.player.tele(Areas["fist_of_guthix_lobby_return"])
            FogSupplies.returnAmmo(side.player)
        }
    }

    /**
     * Ends the match with the [quitter]'s opponent as the winner, no matter their charges
     */
    private fun forfeit(match: FogMatch, quitter: FogSide, teleport: Boolean = true) {
        if (match.stage == FogStage.Finished) {
            return
        }
        val winner = match.other(quitter)
        when {
            !winner.playedHunted -> winner.charges = if (match.stage == FogStage.Countdown && match.round == 0) EARLY_COMPENSATION else COMPENSATION
            // https://youtu.be/R5FhT4vKgHY?t=768
            match.hunted === winner && match.stage == FogStage.Hunt -> winner.charges = (winner.charges + INTERRUPTED_COMPENSATION).coerceAtMost(MAX_CHARGES)
        }
        winner.player.message("Your opponent has left, so the game is ending.")
        match.stage = FogStage.Finished
        for (side in match.sides) {
            leave(side)
            if (side === winner || teleport) {
                side.player.tele(Areas["fist_of_guthix_lobby_return"])
            }
            FogSupplies.returnAmmo(side.player)
        }
        FogResults.record(winner, quitter)
        FogResults.forfeit(quitter.player)
        FogResults.give(winner, quitter, won = true)
    }

    /**
     * Restores stats and drops pending hits so nothing carries over into the next round, or out of the arena
     */
    private fun restore(side: FogSide) {
        val player = side.player
        side.house = null
        side.houseTicks = 0
        player.unseen = false
        player.stop("fist_of_guthix_house_delay")
        FogSupplies.removeStone(player)
        player.queue.clear("hit")
        player.attackers.clear()
        player.damageDealers.clear()
        for (clock in listOf("under_attack", "frozen", "freeze_immunity", "movement_delay")) {
            player.stop(clock)
        }
        player.curePoison()
        player.cureDisease()
        player.clear(player.getActivePrayerVarKey())
        player.levels.clear()
        player.runEnergy = MAX_RUN_ENERGY
        player.specialAttackEnergy = MAX_SPECIAL_ATTACK
    }

    private fun leave(side: FogSide) {
        val player = side.player
        if (player.dead) {
            // Where to respawn was picked before their opponent left
            side.death?.teleport = Areas["fist_of_guthix_lobby_return"].random()
        }
        player.stop("vengeance")
        player.unblockTeleport()
        restore(side)
        player.clear("fist_of_guthix_match")
        player.clear("minigame_format")
        player.clear("in_pvp")
        player.options.remove("Attack")
        player.clearHint(HintType.PLAYER)
        player.clearHinted()
        player.close("fist_of_guthix")
        for (variable in listOf("charges", "opponent_charges", "opponent_combat", "time", "played_hunted", "opponent")) {
            player.clear("fist_of_guthix_$variable")
        }
        player.closeInterfaces()
        if (player.mode != EmptyMode) {
            player.mode = EmptyMode
        }
        FogSupplies.remove(player)
    }

    private companion object {
        val minPlayers by Settings.int("fistOfGuthix.minPlayers", 2)
        const val MAX_PLAYERS = 250
        const val ATTACK_SLOT = 1
        val LOBBY_PASSAGE = Tile(1718, 5598)
        val WAITING_PASSAGE = Tile(1653, 5600)

        const val PAIRING_TICKS = 6
        const val COUNTDOWN_TICKS = 7
        const val BREAK_TICKS = 6
        const val ROUND_TICKS = 1000

        const val MAX_CHARGES = 5000
        const val CHARGE_TICKS = 5

        const val CHARGES_PER_DAMAGE = 6
        const val LOW_CHARGE = 15
        const val LOW_DAMAGE = 10
        const val HIGH_DAMAGE = 20

        val HOUSE_DAMAGE_TICKS = TimeUnit.SECONDS.toTicks(5)
        val HOUSE_DAMAGE = listOf(30, 40)

        // Given to those whose opponent leaves before they've had a turn at being hunted
        const val COMPENSATION = 500
        const val EARLY_COMPENSATION = 150

        // Given on top of their own to those whose opponent leaves in the middle of hunting them
        const val INTERRUPTED_COMPENSATION = 400
    }
}

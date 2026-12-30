package content.minigame.clan_wars

import content.entity.combat.attackers
import content.entity.combat.damageDealers
import content.entity.death.PlayerDeath
import content.entity.player.bank.bank
import content.entity.player.inv.item.addOrDrop
import content.entity.world.music.playTrack
import content.quest.instanceOffset
import content.skill.summoning.dismissFamiliar
import content.skill.summoning.follower
import content.skill.summoning.updateFamiliarPvpForm
import content.social.clan.clan
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.Death
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.clan.Clan
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.engine.map.zone.DynamicZones
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.area.Rectangle
import world.gregs.voidps.type.random

/**
 * Runs wars from the arena being created to everyone being sent back to the Challenge Hall.
 */
class ClanWarsBattle : Script {

    init {
        playerDeath {
            val war = clanWar ?: return@playerDeath
            if (war.stage == ClanWarStage.Setup) {
                return@playerDeath
            }
            it.dropItems = losesItemsInWar
            respawnAt(this, it, if (war.stage == ClanWarStage.Finished) hall(this) else die(this, war))
            set("clan_wars_death", it)
            afterDeath(this, war)
        }

        playerDespawn {
            val death: Death.OnDeath? = get("clan_wars_death")
            if (dead && death != null) {
                finishDeath(this, death)
            }
            leave(this)
        }

        playerSpawn {
            // Left inside by a crash
            if (get("clan_wars_inside", false)) {
                clear("clan_wars_inside")
                tele(hall(this))
            }
        }

        variableSet("clan") { _, from, to ->
            val war = clanWar ?: return@variableSet
            val clan = from as? Clan ?: return@variableSet
            if (to != null || war.teams.none { it.clan.owner == clan.owner }) {
                return@variableSet
            }
            World.queue("clan_wars_leave_$index", LEAVE_TICKS - 1) {
                if (clanWar === war && war.teams.none { it.includes(this@variableSet) }) {
                    leftClan(this@variableSet, war)
                }
            }
        }

        // Anything else which moves a player out of the arena counts as leaving, wherever they end up
        for (arena in Tables.get("clan_wars_arenas").rows()) {
            exited("clan_wars_${arena.rowId}") { area ->
                // Those knocked out as the war ended are dealt with after their items are,
                // and players logging out haven't moved yet so are sent back when they despawn
                if (!contains("clan_wars_death") && tile.minus(instanceOffset()) !in area.area) {
                    moved(this)
                }
            }
        }
    }

    private fun leftClan(player: Player, war: ClanWar) {
        val death: Death.OnDeath? = player["clan_wars_death"]
        if (death == null) {
            leave(player)
            return
        }
        // Leaving has to wait until their items are dealt with
        war.viewers.remove(player)
        respawnAt(player, death, hall(player))
    }

    /**
     * The rest of a death is skipped when logging out part way through it, which would save everything the player carries
     */
    private fun finishDeath(player: Player, death: Death.OnDeath) {
        if (death.dropItems) {
            val killer = PlayerDeath.killer(player)
            player.dismissFamiliar()
            PlayerDeath.dropItems(player, killer, PlayerDeath.dropTile(player, killer, death, player.tile))
        }
        player.levels.clear()
    }

    companion object {
        private const val COUNTDOWN_TICKS = 200
        private const val MINUTE_TICKS = 100
        private const val IGNORED_STRAGGLERS = 5

        // "it also takes like ~3 or so seconds AFTER you leave the chat before you're removed from the arena" and they can be killed until then
        // https://web.archive.org/web/20130622022156/http://forums.zybez.net/topic/1527619-how-to-save-your-items-in-a-clan-wars-lure/
        private const val LEAVE_TICKS = 5

        // Results in cs2 1816, wins are followed four later by the matching defeat
        private const val ABORTED = 1
        private const val EQUAL_KILLS = 2
        private const val EQUAL_SURVIVORS = 3
        private const val KNOCKED_OUT = 4
        private const val REACHED_TARGET = 5
        private const val MOST_KILLS = 6
        private const val MOST_SURVIVORS = 7
        private const val DEFEAT = 4

        private val hallTile = Tile(3270, 3684)

        private val wars = mutableListOf<ClanWar>()

        /**
         * The war [clan] is currently taking part in
         */
        fun war(clan: Clan): ClanWar? = wars.firstOrNull { war -> war.teams.any { it.clan.owner == clan.owner } }

        fun random(): ClanWar? = wars.randomOrNull(random)

        fun clear() {
            wars.clear()
        }

        fun start(war: ClanWar) {
            war.stage = ClanWarStage.Countdown
            war.end = GameLoop.tick + COUNTDOWN_TICKS
            wars.add(war)
            val arena = war.arena
            // Kept for as long as the countdown in case both leaders leave before anyone else arrives
            val instance = Instances.small(timeout = 3)
            val corner = arena.tile("corner")
            get<DynamicZones>().copy(corner.zone, instance.tile.zone, arena.int("width"), arena.int("height"), levels = 4)
            war.offset = instance.tile.delta(corner)
            val barrier = raiseBarrier(war)
            for (team in war.teams) {
                fight(team.leader, war)
                for (member in team.clan.members) {
                    if (member == team.leader) {
                        continue
                    }
                    announce(member)
                }
            }
            AuditLog.event(war.teams[0].leader, "started_clan_war", war.teams[1].leader, arena.rowId)
            World.queue("clan_war_${war.id}", COUNTDOWN_TICKS - 1) {
                begin(war, barrier)
            }
        }

        /**
         * Sent as a war starts: https://youtu.be/da053KpTwh8?t=325
         */
        private fun announce(player: Player) {
            player.message("<red>Your clan has been challenged to a clan war!", ChatType.ClanChat)
            player.message("<red>Step through the purple portal in the Challenge Hall.", ChatType.ClanChat)
            player.message("<red>Battle will commence in 2 minutes.", ChatType.ClanChat)
        }

        /**
         * Sent on returning to the hall during a war: https://youtu.be/FrZ6dKCt60Q?t=122
         * Even if it can't be joined anymore: https://youtu.be/VUrbXy6lDd0
         */
        private fun invite(player: Player) {
            player.message("<red>You have been invited to a clan war!", ChatType.ClanChat)
            player.message("<red>Step through the purple portal in the southern end of the Challenge Hall.", ChatType.ClanChat)
        }

        /**
         * Sends [player] to their clan's end of the arena
         */
        fun fight(player: Player, war: ClanWar) {
            val team = war.teams.firstOrNull { it.includes(player) } ?: return
            enter(player, war, team, team.side)
            team.fighters.add(player)
            player.options.remove("Challenge")
            player.options.set(1, "Attack")
            player["in_pvp"] = true
            ClanWarsRestrictions.apply(player, war)
            player.updateFamiliarPvpForm()
            update(war)
        }

        /**
         * Sends [player] to a viewing area, beside their own clan if they have one in the war
         */
        fun watch(player: Player, war: ClanWar) {
            val team = war.teams.firstOrNull { it.includes(player) }
            enter(player, war, team, "${team?.side ?: war.teams.random(random).side}_viewing")
            war.viewers.add(player)
            update(war)
        }

        /**
         * Takes [player] out of the war they're in, which their opponents are given a kill for if they were fighting.
         */
        fun leave(player: Player) {
            val war = player.clanWar
            if (!remove(player)) {
                return
            }
            sendToHall(player)
            if (war != null && war.stage != ClanWarStage.Finished && war.teams.any { it.includes(player) }) {
                invite(player)
            }
        }

        private fun moved(player: Player) {
            if (!remove(player)) {
                return
            }
            // Other scripts still need to know which part of the arena was left
            World.queue("clan_wars_moved_${player.index}") {
                if (player.clanWar == null) {
                    player.clear("instance_offset")
                    returnAmmo(player)
                }
            }
        }

        private fun remove(player: Player): Boolean {
            val war = player.clanWar ?: return false
            if (war.stage == ClanWarStage.Setup) {
                return false
            }
            val team = removeFighter(player, war)
            war.viewers.remove(player)
            restore(player)
            if (team != null) {
                check(war)
            }
            update(war)
            return true
        }

        /**
         * Why [attacker] can't fight [defender], or null if they can
         */
        fun refusal(attacker: Player, defender: Player): String? {
            // Prayers such as retribution go off once the player using them is out of the fight
            val team = if (attacker.contains("clan_wars_death")) attacker.clanWar?.teams?.firstOrNull { it.includes(attacker) } else attacker.clanWarTeam
            val other = defender.clanWarTeam
            return when {
                team == null || other == null || attacker.clanWar != defender.clanWar -> "You can only attack players taking part in the war." // TODO proper message
                team === other -> "That player is on your side. Don't attack them!" // https://youtu.be/FrZ6dKCt60Q?t=112
                attacker.clanWar?.stage != ClanWarStage.Fighting -> "The war hasn't started yet." // TODO proper message
                else -> null
            }
        }

        private fun enter(player: Player, war: ClanWar, team: ClanWarTeam?, spot: String) {
            player.closeMenu()
            for (rule in ClanWar.ruleNames) {
                player["clan_wars_$rule"] = war.rule(rule)
            }
            player["clan_war"] = war
            player.clear("clan_wars_result")
            player["clan_wars_inside"] = true
            player["instance_offset"] = war.offset.id
            player.tele(spot(player, war, spot))
            player.open("clan_wars_battle")
            player["clan_wars_orb_model"] = 344
            player["clan_wars_own_clan"] = team != null
        }

        private fun spot(player: Player, war: ClanWar, name: String): Tile {
            val area = Areas["clan_wars_${war.arena.rowId}_$name"] as Rectangle
            val delta = war.offset
            val copy = Rectangle(area.minX + delta.x, area.minY + delta.y, area.maxX + delta.x, area.maxY + delta.y)
            return copy.random(player) ?: copy.random()
        }

        private fun hall(player: Player): Tile = Areas["clan_wars_teleport"].random(player) ?: hallTile

        private fun sendToHall(player: Player) {
            player.tele(hall(player))
            // Needed until they've moved to know which part of the arena was left
            player.clear("instance_offset")
            returnAmmo(player)
        }

        /**
         * Everything carried on being in a war is undone, but levels, prayer and energy are left as they are.
         * https://youtu.be/SxQPm-157os?t=348
         * "If you are poisoned, and you leave the clan wars arena, you will remain poisoned."
         * https://runescape.wiki/w/Clan_Wars?oldid=3861059#Trivia
         */
        private fun restore(player: Player) {
            player.options.remove("Attack")
            player.clear("clan_war")
            player.clear("clan_wars_inside")
            player.clear("clan_wars_death")
            player.clear("in_pvp")
            ClanWarsRestrictions.clear(player)
            player.stop("under_attack")
            player.attackers.clear()
            player.damageDealers.clear()
            // Projectiles still in the air must not land after the players leave the arena
            player.queue.clear("hit")
            if (player.mode != EmptyMode) {
                player.mode = EmptyMode
            }
            player.close("clan_wars_battle")
            for (variable in overlay) {
                player.clear(variable)
            }
            for (rule in ClanWar.ruleNames) {
                player.clear("clan_wars_$rule")
            }
            player.updateFamiliarPvpForm()
        }

        private val overlay = listOf("clan_wars_started", "clan_wars_players", "clan_wars_opponents", "clan_wars_kills", "clan_wars_opponent_kills", "clan_wars_clock", "clan_wars_own_clan", "clan_wars_accepted", "clan_wars_opponent_accepted")

        // https://runescape.wiki/w/Clan_Wars?oldid=3861059#Turrets
        private fun returnAmmo(player: Player) {
            val fired: Map<String, Int> = player.remove("clan_wars_ammo") ?: return
            for ((ammo, amount) in fired) {
                if (player.equipment.contains(ammo) && player.equipment.add(ammo, amount)) {
                    continue
                }
                if (!player.inventory.add(ammo, amount) && !player.bank.add(ammo, amount)) {
                    player.addOrDrop(ammo, amount)
                }
            }
        }

        private fun raiseBarrier(war: ClanWar): List<GameObject> {
            val arena = war.arena
            val objects = Tables.objList("${arena.stringId}.barrier")
            val rotation = arena.intOrNull("barrier_rotation") ?: 0
            return barrierTiles(war).mapIndexed { index, tile ->
                GameObjects.add(objects[index % objects.size], tile, ObjectShape.CENTRE_PIECE_STRAIGHT, rotation)
            }
        }

        private fun barrierTiles(war: ClanWar): List<Tile> {
            val y = war.arena.int("barrier_y")
            return war.arena.intList("barrier_x").chunked(2).flatMap { (first, last) ->
                (first..last).map { x -> Tile(x, y).add(war.offset) }
            }
        }

        /**
         * The barrier starts to sink as soon as the countdown ends, the war starts without waiting for it.
         */
        private fun begin(war: ClanWar, barrier: List<GameObject>) {
            val arena = war.arena
            if (war.teams.any { it.fighters.size <= stragglers(war) }) {
                // TODO unverified if a clan with nobody to fight wins instead
                finish(war, null, ABORTED)
                return
            }
            val animations = arena.stringList("barrier_anim")
            for ((index, obj) in barrier.withIndex()) {
                obj.anim(animations[index % animations.size])
            }
            World.queue("clan_war_${war.id}_barrier", arena.int("barrier_ticks") - 1) {
                lowerBarrier(war, barrier)
            }
            war.stage = ClanWarStage.Fighting
            val minutes = EnumDefinitions.get("clan_wars_time_limits").int(war.rule("time_limit"))
            war.end = if (minutes == 0) -1 else GameLoop.tick + minutes * MINUTE_TICKS
            for (player in war.teams.flatMap { it.fighters }) {
                // "Music will not unlock while waiting inside the arena; you have to wait for the actual fight."
                player.playTrack("clan_wars")
            }
            update(war)
            if (minutes != 0) {
                countDown(war)
            }
        }

        private fun lowerBarrier(war: ClanWar, barrier: List<GameObject>) {
            if (war.stage != ClanWarStage.Fighting) {
                return
            }
            val sunk = war.arena.objOrNull("barrier_sunk")
            for (obj in barrier) {
                obj.remove()
                if (sunk != null) {
                    GameObjects.add(sunk, obj.tile, ObjectShape.GROUND_DECOR, obj.rotation)
                }
            }
        }

        private fun countDown(war: ClanWar) {
            World.queue("clan_war_${war.id}", MINUTE_TICKS - 1) {
                if (war.stage != ClanWarStage.Fighting) {
                    return@queue
                }
                if (GameLoop.tick >= war.end) {
                    timeUp(war)
                    return@queue
                }
                update(war)
                countDown(war)
            }
        }

        private fun timeUp(war: ClanWar) {
            if (war.knockout) {
                finish(war, war.leading { it.fighters.size }, MOST_SURVIVORS, EQUAL_SURVIVORS)
            } else {
                finish(war, war.leading { it.kills }, MOST_KILLS, EQUAL_KILLS)
            }
        }

        private fun ClanWar.leading(score: (ClanWarTeam) -> Int): ClanWarTeam? {
            val (first, second) = teams
            return when {
                score(first) > score(second) -> first
                score(first) < score(second) -> second
                else -> null
            }
        }

        private fun stragglers(war: ClanWar) = if (war.rule("ignore_stragglers") == 1) IGNORED_STRAGGLERS else 0

        /**
         * Checked on the next tick so clans who knock each other out at the same time are treated equally.
         */
        private fun check(war: ClanWar) {
            World.queue("clan_war_${war.id}_check") {
                if (war.stage != ClanWarStage.Fighting) {
                    return@queue
                }
                if (war.target > 0 && war.teams.any { it.kills >= war.target }) {
                    finish(war, war.leading { it.kills }, REACHED_TARGET, EQUAL_KILLS)
                } else if (war.teams.any { it.fighters.size <= stragglers(war) }) {
                    finish(war, war.leading { it.fighters.size }, KNOCKED_OUT, EQUAL_SURVIVORS)
                }
            }
        }

        private fun removeFighter(player: Player, war: ClanWar): ClanWarTeam? {
            val team = war.fighting(player) ?: return null
            team.fighters.remove(player)
            if (war.stage == ClanWarStage.Fighting) {
                war.opponent(team).kills++
            }
            return team
        }

        /**
         * Moves a dying [player] over to the viewing area, where they'll be when they come round
         */
        private fun die(player: Player, war: ClanWar): Tile {
            val team = removeFighter(player, war)
            if (team != null) {
                war.viewers.add(player)
                check(war)
                update(war)
            }
            return spot(player, war, "${(team ?: war.teams.first()).side}_viewing")
        }

        private fun respawnAt(player: Player, death: Death.OnDeath, tile: Tile) {
            death.teleport = tile
            val familiar = player.follower
            if (familiar != null && !death.dropItems) {
                // It drops what it's carrying where it's standing, which has to be somewhere they can pick it up
                familiar.tele(tile)
                familiar.mode = PauseMode
            }
        }

        /**
         * Items are dropped once the death animation ends, so everything deciding what's lost has to stay until then.
         */
        private fun afterDeath(player: Player, war: ClanWar) {
            World.queue("clan_war_death_${player.index}") {
                if (player.clanWar != war) {
                    return@queue
                }
                if (player.dead) {
                    afterDeath(player, war)
                    return@queue
                }
                player.clear("clan_wars_death")
                if (player !in war.viewers) {
                    restore(player)
                    sendToHall(player)
                    showResult(player)
                    return@queue
                }
                player.clear("in_pvp")
                player.options.remove("Attack")
                ClanWarsRestrictions.clear(player)
            }
        }

        /**
         * Everyone is sent back to the hall as soon as the last opponent is out:
         * https://youtu.be/SxQPm-157os?t=347 and https://youtu.be/pX_tYtSLmDc?t=102
         * @param winner the winning team or null if it's a draw
         * @param result why the [winner] won
         * @param draw why nobody won
         */
        private fun finish(war: ClanWar, winner: ClanWarTeam?, result: Int, draw: Int = result) {
            war.stage = ClanWarStage.Finished
            wars.remove(war)
            World.clearQueue("clan_war_${war.id}")
            AuditLog.event(war.teams[0].leader, "finished_clan_war", winner?.clan?.owner ?: "draw", result)
            val inside = war.players
            for (team in war.teams) {
                val outcome = when (winner) {
                    null -> draw
                    team -> result
                    else -> result + DEFEAT
                }
                for (player in inside) {
                    if (team.includes(player)) {
                        player["clan_wars_result"] = outcome
                    }
                }
                for (member in team.clan.members) {
                    if (member !in inside) {
                        member.message(announcement(team, winner), ChatType.ClanChat)
                    }
                }
            }
            war.viewers.clear()
            for (team in war.teams) {
                team.fighters.clear()
            }
            for (player in inside) {
                val death: Death.OnDeath? = player["clan_wars_death"]
                if (death != null) {
                    // They're sent back once they've finished dying
                    respawnAt(player, death, hall(player))
                    continue
                }
                restore(player)
                sendToHall(player)
                showResult(player)
            }
        }

        // https://runescape.wiki/w/Clan_Wars?oldid=3861059#Ending_a_Clan_War
        private fun announcement(team: ClanWarTeam, winner: ClanWarTeam?) = when (winner) {
            null -> "Your clan's battle has ended in a draw." // TODO proper message
            team -> "Your clan has triumphed in battle!"
            else -> "Your clan has been defeated in battle."
        }

        /**
         * Shown in the Challenge Hall rather than in the arena https://youtu.be/SxQPm-157os?t=350
         */
        private fun showResult(player: Player) {
            if (!player.contains("clan_wars_result")) {
                return
            }
            // The client reads the result as the screen opens, so has to have been sent it beforehand
            World.queue("clan_wars_result_${player.index}") {
                player.open("clan_wars_result")
            }
        }

        /**
         * Updates everyone's overlay, which is relative to the clan they're in or are watching from the side of
         */
        private fun update(war: ClanWar) {
            val started = war.stage == ClanWarStage.Fighting
            val clock = when {
                war.end == -1 -> 0
                started -> (war.end - GameLoop.tick - 1).coerceAtLeast(0) / MINUTE_TICKS
                else -> war.end - GameLoop.tick
            }
            for (player in war.players) {
                val team = war.fighting(player) ?: war.teams.firstOrNull { it.includes(player) } ?: war.teams.first()
                val opponent = war.opponent(team)
                player["clan_wars_started"] = started
                player["clan_wars_clock"] = clock
                player["clan_wars_players"] = team.fighters.size
                player["clan_wars_opponents"] = opponent.fighters.size
                player["clan_wars_kills"] = team.kills
                player["clan_wars_opponent_kills"] = opponent.kills
            }
        }
    }
}

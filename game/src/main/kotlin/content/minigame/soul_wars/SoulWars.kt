package content.minigame.soul_wars

import content.bot.isBot
import content.entity.combat.attackers
import content.entity.combat.damageDealers
import content.entity.combat.target
import content.entity.effect.clearTransform
import content.entity.effect.toxin.curePoison
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.statement
import content.entity.player.effect.energy.MAX_RUN_ENERGY
import content.entity.player.effect.energy.runEnergy
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.command.adminCommand
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.removeToLimit
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.network.login.protocol.encode.sendPlayerPriority
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * The cycle of waiting and games, run by Nomad
 * https://runescape.wiki/w/Soul_Wars?oldid=4447092
 */
class SoulWars : Script {
    init {
        npcSpawn("nomad_soul_wars,avatar_of_*_soul_wars") {
            npcs[id] = this
        }

        npcSpawn("nomad_soul_wars") {
            softTimers.start("soul_wars_rotation")
        }

        npcTimerStart("soul_wars_rotation") { ROTATION_TICKS }

        npcTimerTick("soul_wars_rotation") {
            rotate()
            Timer.CONTINUE
        }

        // Spells, jewellery, tablets and the like can't be used to leave a waiting room or a game
        blockTeleports("You can't teleport out of Soul Wars.") { contains("soul_wars_team") } // TODO proper message

        playerSpawn {
            if (!contains("soul_wars_team") && (inArena() || inWaitingRoom())) {
                recover()
            }
        }

        playerDespawn {
            val playing = team(this) != null
            leave(deserted = playing) ?: return@playerDespawn
            tele(LOBBY)
        }

        // Includes anyone who died as their game ended, and so comes back to life in a graveyard
        entered("soul_wars") {
            if (!contains("soul_wars_team")) {
                recover()
            }
        }

        // Anyone moved out by something other than the game itself, a moderator for example
        exited("soul_wars") {
            if (team(this) != null && tile !in Areas["soul_wars"]) {
                leave(deserted = true)
            }
        }

        for (team in TEAMS) {
            exited("soul_wars_${team}_waiting_room") {
                if (contains("soul_wars_team") && team(this) == null && !inWaitingRoom()) {
                    leave()
                }
            }
        }

        // Set up as a game ended, npcs only appear on the tick after they're added
        npcSpawn("soul_wars_barricade_*") {
            if (!gameActive()) {
                NPCs.remove(this)
            }
        }

        for (place in PLACES) {
            entered("soul_wars_${place}_control") {
                interfaces.sendVisibility("soul_wars", "${place}_bar", true)
            }

            exited("soul_wars_${place}_control") {
                interfaces.sendVisibility("soul_wars", "${place}_bar", false)
            }
        }

        adminCommand("soul_wars_start", desc = "Start a soul wars game with whoever is waiting") {
            if (gameActive()) {
                message("There is already a soul wars game in progress.", ChatType.Console)
                return@adminCommand
            }
            nomad().startGame()
        }

        adminCommand("soul_wars_end", desc = "End the current soul wars game early") {
            if (!gameActive()) {
                message("There isn't a soul wars game in progress.", ChatType.Console)
                return@adminCommand
            }
            nomad().endGame()
        }
    }

    private fun NPC.rotate() {
        val minute = inc("soul_wars_rotations") % ROTATIONS_PER_MINUTE == 0
        if (minute) {
            raisePriority()
        }
        if (gameActive() && playing("blue").isEmpty() && playing("red").isEmpty()) {
            endGame()
            return
        }
        if (gameActive()) {
            capture()
            provokeAvatars()
            if (minute && gameMinute()) {
                return
            }
        } else {
            if (minute) {
                inc("soul_wars_minutes", max = lobbyMinutes)
            }
            if (get("soul_wars_minutes", 0) >= lobbyMinutes && enoughWaiting()) {
                startGame()
                return
            }
        }
        refresh()
    }

    /**
     * @return true if the game ended
     */
    private fun NPC.gameMinute(): Boolean {
        val minutes = inc("soul_wars_minutes")
        if (minutes >= gameMinutes) {
            endGame()
            return true
        }
        if (minutes <= gameMinutes - JOIN_CUTOFF_MINUTES) {
            topUp()
        }
        return false
    }

    /**
     * "Each minute in the waiting room raises priority"
     */
    private fun raisePriority() {
        for (player in waiting("blue") + waiting("red")) {
            player.inc("soul_wars_priority")
            player.message("You now have a higher priority to enter a game of Soul Wars.")
        }
    }

    private fun enoughWaiting(): Boolean {
        val minimum = Settings["soulWars.minPlayers", 10].coerceAtLeast(1)
        return waiting("blue").size >= minimum && waiting("red").size >= minimum
    }

    private fun NPC.startGame() {
        set("soul_wars_game_active", true)
        clear("soul_wars_minutes")
        clear("soul_wars_rotations")
        for (team in TEAMS) {
            clear("soul_wars_${team}_avatar_deaths")
            avatar(team)["soul_wars_level"] = 100
        }
        for (place in PLACES) {
            clear("soul_wars_${place}_control")
        }
        val size = minOf(waiting("blue").size, waiting("red").size)
        for (team in TEAMS) {
            for (player in byPriority(team).take(size)) {
                player.start(team)
            }
        }
        refresh()
    }

    /**
     * "Once per minute, a few new soldiers with the highest priority will be added to the battle, provided the
     * number of players on each team remains equal"
     */
    private fun topUp() {
        for (team in TEAMS) {
            val missing = playing(enemy(team)).size - playing(team).size
            for (player in byPriority(team).take(missing.coerceAtLeast(0))) {
                player.start(team)
            }
        }
        if (playing("blue").size == playing("red").size) {
            val pairs = minOf(waiting("blue").size, waiting("red").size)
            for (team in TEAMS) {
                for (player in byPriority(team).take(pairs)) {
                    player.start(team)
                }
            }
        }
        for (team in TEAMS) {
            replaceBots(team)
        }
    }

    /**
     * Bots only make up the numbers, so they give their places to any players who would be left waiting
     */
    private fun replaceBots(team: String) {
        val bots = playing(team).filter { it.isBot && !it.dead }
        val players = byPriority(team).filter { !it.isBot }
        for ((bot, player) in bots.zip(players)) {
            bot.leave()
            bot.resetCombat()
            bot.tele(Areas["soul_wars_${team}_lobby_graveyard"])
            player.start(team)
        }
    }

    /**
     * Players before bots, then whoever has waited longest
     */
    private fun byPriority(team: String) = waiting(team).sortedWith(compareBy<Player> { it.isBot }.thenByDescending { it["soul_wars_priority", 0] })

    /**
     * A team takes a graveyard or the obelisk by having more players stood around it than the other team
     */
    private fun NPC.capture() {
        for (place in PLACES) {
            val area = Areas["soul_wars_${place}_control"]
            val blue = playing("blue").count { it.tile in area && it.counts() }
            val red = playing("red").count { it.tile in area && it.counts() }
            if (blue == red) {
                continue
            }
            val before = owner(place)
            val value = (get("soul_wars_${place}_control", NEUTRAL) + if (red > blue) CAPTURE_STEP else -CAPTURE_STEP).coerceIn(0, 30)
            set("soul_wars_${place}_control", value)
            val owner = owner(place)
            if (owner != before) {
                changeOwner(place, before, owner)
            }
        }
    }

    /**
     * An avatar attacks enemies who come into its enclosure, and never its own team
     */
    private fun provokeAvatars() {
        for (team in TEAMS) {
            val avatar = avatar(team)
            if (avatar.dead || avatar.target != null) {
                continue
            }
            val area = Areas["soul_wars_${team}_avatar"]
            val target = playing(enemy(team)).filter { it.tile in area && !it.dead }.randomOrNull(random) ?: continue
            avatar.interactPlayer(target, "Attack")
        }
    }

    /**
     * "Anyone in the sanctuary area of the graveyard will not count in regards to capturing it"
     */
    private fun Player.counts() = !dead && !sheltered(this)

    /**
     * Wording from recordings of games in 2009 and 2011: https://youtu.be/yWtNM5GsuR4 https://youtu.be/DCvtvyO-UrE
     */
    private fun changeOwner(place: String, before: String?, owner: String?) {
        val id = if (place == "obelisk") "soul_obelisk" else "soul_wars_graveyard_barrier_${place.removeSuffix("_graveyard")}"
        val obj = GameObjects.at(OBJECTS.getValue(place)).firstOrNull { it.id.startsWith(id) } ?: return
        GameObjects.replace(obj, if (owner == null) id else "${id}_$owner")
        val name = when (place) {
            "obelisk" -> "soul obelisk"
            "east_graveyard" -> "eastern graveyard"
            else -> "western graveyard"
        }
        val colour = coloured(owner ?: before)
        val change = if (owner == null) "lost" else "taken"
        for (player in playing("blue") + playing("red")) {
            player.message("The $colour team has $change control of the $name.")
        }
    }

    private fun coloured(team: String?) = if (team == "red") "<col=ff0000>red<col=000000>" else "<col=0000ff>blue<col=000000>"

    private fun NPC.endGame() {
        val blueDeaths = get("soul_wars_blue_avatar_deaths", 0)
        val redDeaths = get("soul_wars_red_avatar_deaths", 0)
        val winner = when {
            blueDeaths < redDeaths -> "blue"
            redDeaths < blueDeaths -> "red"
            else -> null
        }
        // Deactivated first so leaving players aren't treated as deserters
        clear("soul_wars_game_active")
        clear("soul_wars_minutes")
        clear("soul_wars_rotations")
        for (team in TEAMS) {
            for (player in playing(team).toList()) {
                val late = player["soul_wars_late", false]
                player.leave()
                player.resetCombat()
                player.tele(Areas["soul_wars_${team}_lobby_graveyard"])
                player.reward(team, winner, late)
            }
            for (player in waiting(team)) {
                player.clear("soul_wars_late")
            }
        }
        resetArena()
        refresh()
    }

    private fun Player.reward(team: String, winner: String?, late: Boolean) {
        inc("soul_wars_games_played")
        if (late) {
            return
        }
        val zeal = when (winner) {
            team -> 3
            null -> 2
            else -> 1
        }
        inc("zeal", zeal, max = MAX_ZEAL)
        jingle(if (winner == team) "soul_wars_win" else "soul_wars_loss")
        // Winners and losers are told the same thing: https://youtu.be/mdsn253mGv4?t=220 https://youtu.be/yWtNM5GsuR4?t=553
        val result = if (winner == null) {
            // https://youtu.be/Qbp2sNpmcGI
            "The battle was drawn! You receive $zeal Zeal for your participation in this game!"
        } else {
            "The ${coloured(winner)} team was victorious! You receive $zeal Zeal for your participation in this game."
        }
        message(result)
        queue("soul_wars_end") {
            npc<Neutral>("nomad_soul_wars_2", result)
        }
    }

    /**
     * Restores stats and drops pending hits and actions so nothing from the game can kill the player once they're outside
     */
    private fun Player.resetCombat() {
        attackers.clear()
        damageDealers.clear()
        visuals.hits.clear()
        if (dead) {
            return
        }
        levels.clear()
        runEnergy = MAX_RUN_ENERGY
        queue.clear()
    }

    private fun resetArena() {
        for (npc in NPCs.filter { it.id.startsWith("soul_wars_barricade_") }) {
            NPCs.remove(npc)
        }
        for (zone in Areas["soul_wars"].toZones(0)) {
            GameObjects.timers.cancel(zone)
            GameObjects.reset(zone)
            for (item in FloorItems.at(zone).flatten().toList()) {
                FloorItems.remove(item)
            }
        }
        for (team in TEAMS) {
            val avatar = avatar(team)
            avatar["soul_wars_level"] = 100
            if (!avatar.dead) {
                avatar.damageDealers.clear()
                avatar.levels.clear()
            }
        }
    }

    /**
     * Someone found inside without a team, after a crash for example
     */
    private fun Player.recover() {
        removeGear()
        tele(LOBBY)
    }

    private fun Player.inArena() = tile in Areas["soul_wars"]

    private fun Player.inWaitingRoom() = tile in Areas["soul_wars_blue_waiting_room"] || tile in Areas["soul_wars_red_waiting_room"]

    companion object {
        const val NEUTRAL = 15
        const val MAX_ZEAL = 50_000 // https://runescape.wiki/w/Soul_Wars/Rewards?oldid=4462228
        private const val CAPTURE_STEP = 3 // A lone player takes about ten seconds from neutral in recordings
        private const val DESERTER_MINUTES = 5 // "Unable to join another game for five minutes"
        private const val ROTATION_TICKS = 5
        private const val ROTATIONS_PER_MINUTE = 20
        private const val JOIN_CUTOFF_MINUTES = 3
        private const val ATTACK_SLOT = 1
        private const val ACTIVITY_GRACE_TICKS = 200
        private val lobbyMinutes by Settings.int("soulWars.lobbyMinutes", 3)
        private val gameMinutes by Settings.int("soulWars.gameMinutes", 20)
        val LOBBY = Tile(1886, 3172)
        val TEAMS = listOf("blue", "red")
        val PLACES = listOf("obelisk", "east_graveyard", "west_graveyard")
        private val OBJECTS = mapOf(
            "obelisk" to Tile(1886, 3231),
            "east_graveyard" to Tile(1933, 3243),
            "west_graveyard" to Tile(1842, 3220),
        )
        private val SANCTUARIES = listOf("soul_wars_east_graveyard", "soul_wars_west_graveyard", "soul_wars_blue_base_graveyard", "soul_wars_red_base_graveyard")
        private val items = listOf("bones_soul_wars", "soul_fragment", "bandages_soul_wars", "barricade_soul_wars", "explosive_potion_soul_wars")

        /**
         * Nomad and the avatars as they spawned, pets and familiars called where they stand would hide them from a search by tile
         */
        private val npcs = mutableMapOf<String, NPC>()

        fun nomad(): NPC = npcs.getValue("nomad_soul_wars")

        fun waiting(team: String): MutableList<Player> = nomad().getOrPut("${team}_waiting") { mutableListOf() }

        fun playing(team: String): MutableList<Player> = nomad().getOrPut("${team}_playing") { mutableListOf() }

        fun gameActive() = nomad()["soul_wars_game_active", false]

        fun enemy(team: String) = if (team == "blue") "red" else "blue"

        /**
         * The Avatar of Creation fights for blue, the Avatar of Destruction for red
         */
        fun avatar(team: String): NPC = npcs.getValue(if (team == "blue") "avatar_of_creation_soul_wars" else "avatar_of_destruction_soul_wars")

        /**
         * The team [player] is currently playing a game for, if any.
         * Called for every combat check so it reads flags on the player instead of searching the team's list
         */
        fun team(player: Player): String? {
            if (!player["soul_wars_playing", false]) {
                return null
            }
            return player["soul_wars_team"]
        }

        /**
         * The avatar levels and health which quick chat phrases can report
         */
        fun quickChat(id: Int): Int {
            if (!gameActive()) {
                return 0
            }
            return when (id) {
                850 -> avatar("blue")["soul_wars_level", 100]
                851 -> avatar("red")["soul_wars_level", 100]
                866 -> health(avatar("blue"))
                867 -> health(avatar("red"))
                else -> 0
            }
        }

        private fun health(avatar: NPC): Int {
            if (avatar.dead) {
                return 0
            }
            val max = avatar.levels.getMax(Skill.Constitution)
            return (avatar.levels.get(Skill.Constitution) * 100 + max - 1) / max
        }

        /**
         * Players in a graveyard, and ghosts, can't fight or be fought
         */
        fun sheltered(player: Player) = player.contains("soul_wars_ghost") || SANCTUARIES.any { player.tile in Areas[it] }

        /**
         * The team holding the obelisk or a graveyard, if any
         */
        fun owner(place: String): String? {
            val value = nomad()["soul_wars_${place}_control", NEUTRAL]
            return when {
                value <= 5 -> "blue"
                value >= 25 -> "red"
                else -> null
            }
        }

        /**
         * Minutes until [this] may play again after walking out of or being thrown out of a game
         */
        fun Player.deserterMinutes(): Int {
            val seconds = get("soul_wars_left_game", 0) - System.currentTimeMillis() / 1000
            return ((seconds + 59) / 60).toInt().coerceAtLeast(0)
        }

        /**
         * Puts [this] in [team]'s waiting room wearing its cape, queued for a game
         */
        internal fun Player.joinWaitingRoom(team: String): Boolean {
            equipment.transaction {
                set(EquipSlot.Cape.index, Item("${team}_cape_2"))
            }
            if (equipment.transaction.error != TransactionError.None) {
                return false
            }
            set("soul_wars_team", team)
            set("blocked_equip_slots", setOf(EquipSlot.Cape))
            set("blocked_equip_message", "You cannot equip a cape during this game.") // https://youtu.be/XRZ7b1KusXE?t=37
            val nomad = nomad()
            if (gameActive() && nomad["soul_wars_minutes", 0] >= gameMinutes / 2) {
                set("soul_wars_late", true)
            }
            waiting(team).add(this)
            if (contains("soul_wars_late")) {
                queue("soul_wars_late") {
                    // Spelt as it was in game: https://youtu.be/j2Kz9k2MaWg?t=126
                    statement("Warning: the current game is almost over. If you enter this game, you will not recieve any Zeal for your participation.")
                }
            }
            // The overlay draws itself from the values it has when it opens
            refresh(this)
            open("soul_wars_waiting")
            return true
        }

        /**
         * Takes [this] out of a waiting room or a game
         * @param deserted if they can't join again until the current game is over
         * @return the team they were on
         */
        internal fun Player.leave(deserted: Boolean = false, minutes: Int = DESERTER_MINUTES): String? {
            val team: String = remove("soul_wars_team") ?: return null
            if (deserted && gameActive()) {
                set("soul_wars_left_game", (System.currentTimeMillis() / 1000).toInt() + minutes * 60)
            }
            waiting(team).remove(this)
            playing(team).remove(this)
            if (remove<Boolean>("soul_wars_playing") == true) {
                // Dying to it outside would cost them their items
                curePoison()
            }
            clear("soul_wars_priority")
            clear("soul_wars_late")
            clear("soul_wars_ghost")
            clear("blocked_equip_slots")
            clear("blocked_equip_message")
            for (key in STATUS) {
                clear(key)
            }
            clear("soul_wars_activity")
            softTimers.stop("soul_wars_activity")
            softTimers.stop("soul_wars_ghost")
            clearTransform()
            options.remove("Attack")
            client?.sendPlayerPriority(false)
            close("soul_wars_waiting")
            close("soul_wars")
            removeGear()
            return team
        }

        private fun Player.removeGear() {
            equipment.remove(EquipSlot.Cape.index, "blue_cape_2")
            equipment.remove(EquipSlot.Cape.index, "red_cape_2")
            for (item in items) {
                inventory.removeToLimit(item, Int.MAX_VALUE)
            }
        }

        private fun Player.start(team: String) {
            if (!waiting(team).remove(this)) {
                return
            }
            playing(team).add(this)
            set("soul_wars_playing", true)
            clear("soul_wars_priority")
            set("soul_wars_activity", 1000)
            start("soul_wars_activity_grace", ACTIVITY_GRACE_TICKS)
            softTimers.start("soul_wars_activity")
            close("soul_wars_waiting")
            refresh(this)
            open("soul_wars")
            levels.clear()
            runEnergy = MAX_RUN_ENERGY
            // "When the battle begins, you will be in your base's graveyard."
            tele(Areas["soul_wars_${team}_base_graveyard"])
            options.set(ATTACK_SLOT, "Attack")
            client?.sendPlayerPriority(true)
            refresh(this)
            queue("soul_wars_start") {
                // https://youtu.be/DCvtvyO-UrE?t=4
                npc<Angry>("nomad_soul_wars_2", "The time is now! Crush their souls!")
            }
        }

        private val STATUS = listOf(
            "soul_wars_game_running",
            "soul_wars_lobby_minutes",
            "soul_wars_blue_players",
            "soul_wars_red_players",
            "soul_wars_blue_waiting",
            "soul_wars_red_waiting",
            "soul_wars_game_minutes",
            "soul_wars_blue_avatar_health",
            "soul_wars_red_avatar_health",
            "soul_wars_blue_avatar_level",
            "soul_wars_red_avatar_level",
            "soul_wars_blue_avatar_deaths",
            "soul_wars_red_avatar_deaths",
            "soul_wars_obelisk_control",
            "soul_wars_east_graveyard_control",
            "soul_wars_west_graveyard_control",
        )

        private fun refresh() {
            for (team in TEAMS) {
                for (player in waiting(team) + playing(team)) {
                    refresh(player)
                }
            }
        }

        /**
         * Shows the state of the waiting rooms and the game on [player]'s overlay.
         * The client redraws a line only when the last value it reads from arrives, so the order matters and those are always resent
         */
        private fun refresh(player: Player) {
            val nomad = nomad()
            val active = gameActive()
            val minutes = nomad["soul_wars_minutes", 0]
            player["soul_wars_game_running"] = if (active) 1 else 0
            player["soul_wars_lobby_minutes"] = if (active) 0 else minutes
            player["soul_wars_blue_players"] = playing("blue").size
            player["soul_wars_red_players"] = playing("red").size
            player["soul_wars_blue_waiting"] = waiting("blue").size
            player["soul_wars_red_waiting"] = waiting("red").size
            player["soul_wars_game_minutes"] = if (active) minutes else 0
            player.sendVariable("soul_wars_blue_waiting")
            player.sendVariable("soul_wars_red_waiting")
            player.sendVariable("soul_wars_game_minutes")
            if (team(player) == null) {
                return
            }
            for (team in TEAMS) {
                val avatar = avatar(team)
                player["soul_wars_${team}_avatar_health"] = health(avatar)
                player["soul_wars_${team}_avatar_level"] = avatar["soul_wars_level", 100]
                player["soul_wars_${team}_avatar_deaths"] = nomad["soul_wars_${team}_avatar_deaths", 0]
                player.sendVariable("soul_wars_${team}_avatar_level")
            }
            for (place in PLACES) {
                player["soul_wars_${place}_control"] = nomad["soul_wars_${place}_control", NEUTRAL]
            }
        }
    }
}

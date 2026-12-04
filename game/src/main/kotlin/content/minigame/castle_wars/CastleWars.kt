package content.minigame.castle_wars

import content.entity.combat.killer
import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.player.bank.bank
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import content.entity.player.modal.Tab
import content.minigame.castle_wars.CastleWarsFlag.Companion.clearFlagHint
import content.minigame.castle_wars.CastleWarsFlag.Companion.showFlagHint
import content.quest.closeTabs
import content.quest.openTabs
import content.skill.summoning.dismissFamiliar
import content.skill.summoning.follower
import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.*
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

class CastleWars : Script {
    init {
        objectOperate("Enter", "saradomin_portal_castle_wars") {
            enter("saradomin")
        }

        objectOperate("Enter", "guthix_portal_castle_wars") {
            enter("guthix")
        }

        objectOperate("Enter", "zamorak_portal_castle_wars") {
            enter("zamorak")
        }

        exited("castle_wars") {
            removeIfOutside()
        }

        exited("castle_wars_basement") {
            removeIfOutside()
        }

        playerSpawn {
            if (inGameArea() && !contains("castle_wars_team")) {
                recover()
            }
        }

        playerDeath { onDeath ->
            val team: String = get("castle_wars_team") ?: return@playerDeath
            recordKill(team)
            val respawn = when (this) {
                in playingList(team) -> "start_room"
                in waitingList(team) -> "waiting_room"
                else -> return@playerDeath
            }
            CastleWarsFlag.dropFlag(this)
            onDeath.dropItems = false
            onDeath.teleport = Areas["castle_wars_${team}_${respawn}_teleport"].random()
        }

        entered("castle_wars") {
            removeIfTeamless()
        }

        entered("castle_wars_basement") {
            removeIfTeamless()
        }

        entered("castle_wars_saradomin_start_room") {
            enterStartRoom()
        }

        entered("castle_wars_zamorak_start_room") {
            enterStartRoom()
        }

        exited("castle_wars_saradomin_start_room") {
            softTimers.stop("castle_wars_start_room")
        }

        exited("castle_wars_zamorak_start_room") {
            softTimers.stop("castle_wars_start_room")
        }

        timerStart("castle_wars_start_room") {
            showStartRoomWarning(START_ROOM_WARNING)
            TimeUnit.MINUTES.toTicks(START_ROOM_MINUTES)
        }

        timerTick("castle_wars_start_room") {
            val team: String = get("castle_wars_team") ?: return@timerTick Timer.CANCEL
            message("You took too long to leave the respawn room.") // TODO proper message
            exit(team)
            Timer.CANCEL
        }

        timerStop("castle_wars_start_room") {
            showStartRoomWarning("")
        }

        entered("castle_wars_saradomin_waiting_room") {
            enterWaitingRoom()
        }

        entered("castle_wars_zamorak_waiting_room") {
            enterWaitingRoom()
        }

        objectOperate("Exit", "castle_wars_zamorak_exit") {
            exit("zamorak")
        }

        objectOperate("Exit", "castle_wars_saradomin_exit") {
            exit("saradomin")
        }

        objectOperate("Exit", "castle_wars_zamorak_quit") {
            exit("zamorak")
        }

        objectOperate("Exit", "castle_wars_saradomin_quit") {
            exit("saradomin")
        }

        playerDespawn {
            val team = removeFromGame() ?: return@playerDespawn
            tele(lobbyTile(team))
        }

        // https://youtu.be/c6Wn-zKCEEI?t=214
        // message("Your familiar has been killed.")
        /*

            "You have two minutes to leave the respawn room."
            "WARNING! YOU HAVE ... ... ..... TO LEAVE THE STARTING
            https://youtu.be/jpxVDaLInOQ?t=39
            "Your hard work around Ardougne pays off. You feel Zamorak smiling upon you."
         */

        npcTimerStart("castle_wars_rotation") { TimeUnit.SECONDS.toTicks(60) }

        npcTimerTick("castle_wars_rotation") {
            if (get("castle_wars_game_active", false)) {
                gameTick()
            } else {
                countDownTick()
            }
            Timer.CONTINUE
        }
    }

    private fun NPC.countDownTick() {
        val minutes = inc("castle_wars_timer")
        if (minutes >= lobbyMinutes) {
            startGame()
            return
        }
        val remaining = lobbyMinutes - minutes
        say("The next game will start in $remaining ${"minute".plural(remaining)}")
        updateTimers()
    }

    private fun NPC.gameTick() {
        if (inc("castle_wars_timer") >= gameMinutes) {
            endGame()
            return
        }
        updateTimers()
    }

    private fun NPC.startGame() {
        set("castle_wars_game_active", true)
        clear("castle_wars_timer")
        resetStatus()
        for (team in listOf("saradomin", "zamorak")) {
            for (player in waitingList(team).toList()) {
                player.start(team)
            }
        }
        // Anyone left waiting is shown the time until the game after
        updateTimers()
    }

    private fun endGame() {
        val lanthus = lanthus()
        val saradomin = lanthus["castle_wars_saradomin_score", 0]
        val zamorak = lanthus["castle_wars_zamorak_score", 0]
        val winner = when {
            saradomin > zamorak -> "saradomin"
            zamorak > saradomin -> "zamorak"
            else -> null
        }
        val players = playingList("saradomin") + playingList("zamorak")
        val topKiller = players.maxByOrNull { it["castle_wars_kills", 0] }?.takeIf { it["castle_wars_kills", 0] > 0 }
        val topCapturer = players.maxByOrNull { it["castle_wars_flags_captured", 0] }?.takeIf { it["castle_wars_flags_captured", 0] > 0 }
        val summary = CastleWarsSummary(
            saradomin = saradomin,
            zamorak = zamorak,
            saradominKills = lanthus["castle_wars_saradomin_kills", 0],
            zamorakKills = lanthus["castle_wars_zamorak_kills", 0],
            // https://youtu.be/ZSx_uoeSDl8?t=1194
            topKiller = topKiller,
            topCapturer = topCapturer,
            mostKills = topKiller?.let { "${it.name} (${it["castle_wars_kills", 0]})" } ?: "-----",
            mostCaptures = topCapturer?.let { "${it.name} (${it["castle_wars_flags_captured", 0]})" } ?: "-----",
        )
        // Deactivate first so players leaving don't create free space offers
        lanthus.clear("castle_wars_game_active")
        lanthus.clear("castle_wars_timer")
        lanthus.clear("castle_wars_saradomin_kills")
        lanthus.clear("castle_wars_zamorak_kills")
        lanthus.softTimers.stop("castle_wars_rotation")
        CastleWarsBallista.returnAll()
        for (team in listOf("saradomin", "zamorak")) {
            for (player in playingList(team).toList()) {
                val playTime = GameLoop.tick - player["castle_wars_start_tick", GameLoop.tick]
                player.removeFromGame()
                player.tele(Areas["castle_wars_teleport"])
                player.reward(team, winner, playTime, summary)
            }
        }
        resetArena()
        resetStatus()
        startCountDown()
        updateTimers()
    }

    private fun Player.reward(team: String, winner: String?, playTime: Int, summary: CastleWarsSummary) {
        // 2 for a win, 1 for a draw, 0 for a loss: https://oldschool.runescape.wiki/w/Castle_Wars
        val total = Settings["castleWars.gameMinutes", 20]
        val minimumPlay = Settings["castleWars.minPlayMinutes", 15].coerceAtMost(total)
        val eligible = playTime >= TimeUnit.MINUTES.toTicks(minimumPlay)
        val tickets = when {
            !eligible || (winner != null && winner != team) -> 0
            winner == team -> 2
            else -> 1
        }
        if (tickets > 0 && !inventory.add("castle_wars_ticket_gold", tickets)) {
            bank.add("castle_wars_ticket_gold", tickets)
            message("Your Castle Wars tickets have been sent to your bank.") // TODO proper message
        }
        val games = inc("castle_wars_games_played")
        inc("castle_wars_total_tickets", tickets)
        unlockCapes(games, summary)
        val result = when (winner) {
            null -> "It was a draw!" // https://youtu.be/ZSx_uoeSDl8?t=1194
            team -> "You won!" // https://youtu.be/y5CsLeDx4MU?t=4274
            else -> "You lost!" // https://youtu.be/y5CsLeDx4MU?t=1277
        }
        if (!eligible) {
            message("You must spend at least $minimumPlay minutes in a game to earn tickets.")
        }
        jingle(
            when (winner) {
                null -> "castle_wars_draw"
                team -> "castle_wars_win"
                else -> "castle_wars_loss"
            },
        )
        showSummary(result, tickets, summary)
    }

    /**
     * Capes are unlocked for purchase by being the player named with the most captures or kills, or by the number of games played
     */
    private fun Player.unlockCapes(games: Int, summary: CastleWarsSummary) {
        if (summary.topCapturer === this) {
            unlockCape("flag")
        }
        if (summary.topKiller === this) {
            unlockCape("kills")
        }
        if (games >= 500) {
            unlockCape("hobbyist")
        }
        if (games >= 1000) {
            unlockCape("enthusiast")
        }
        if (games >= 5000) {
            unlockCape("professional")
        }
    }

    private fun Player.unlockCape(type: String) {
        if (get("castle_wars_${type}_cape_unlocked", false)) {
            return
        }
        set("castle_wars_${type}_cape_unlocked", true)
        // https://youtu.be/y5CsLeDx4MU?t=2773 https://youtu.be/BpU1PHc7fDU?t=3
        message("Congratulations! You can now buy the Castle Wars $type cape from the shop.")
    }

    /**
     * The scoreboard shown at the end of a game
     */
    private fun Player.showSummary(result: String, tickets: Int, summary: CastleWarsSummary) {
        val id = "castle_wars_game_end"
        open(id)
        interfaces.sendText(id, "title", result)
        interfaces.sendText(id, "zamorak_score", summary.zamorak.toString())
        interfaces.sendText(id, "saradomin_score", summary.saradomin.toString())
        interfaces.sendText(id, "zamorak_kills", summary.zamorakKills.toString())
        interfaces.sendText(id, "saradomin_kills", summary.saradominKills.toString())
        interfaces.sendText(id, "most_kills", summary.mostKills)
        interfaces.sendText(id, "most_captures", summary.mostCaptures)
        interfaces.sendText(id, "tickets_won", tickets.toString())
        interfaces.sendText(id, "total_tickets", get("castle_wars_total_tickets", 0).toString())
        interfaces.sendText(id, "total_kills", get("castle_wars_total_kills", 0).toString())
        interfaces.sendText(id, "total_captures", get("castle_wars_total_captures", 0).toString())
        interfaces.sendText(id, "games_played", get("castle_wars_games_played", 0).toString())
        for (type in CAPES) {
            val unlocked = get("castle_wars_${type}_cape_unlocked", false)
            interfaces.sendVisibility(id, "${type}_cape_unlocked", unlocked)
            interfaces.sendVisibility(id, "${type}_cape_locked", !unlocked)
            if (unlocked) {
                interfaces.sendItem(id, "${type}_cape", Item("castle_wars_${type}_cape"))
            }
        }
    }

    /**
     * Credits the killer of a dying player if they're on the opposing team
     */
    private fun Player.recordKill(team: String) {
        val attacker = killer as? Player ?: return
        val attackerTeam = playingTeam(attacker) ?: return
        if (playingTeam(this) == null || attackerTeam == team) {
            return
        }
        val kills = attacker.inc("castle_wars_kills")
        attacker.inc("castle_wars_total_kills")
        lanthus().inc("castle_wars_${attackerTeam}_kills")
        if (kills == KILL_STREAK) {
            // https://youtu.be/5g30mPtSkx8?t=132
            val title = if (attackerTeam == "saradomin") "the might of Saradomin" else "the wrath of Zamorak"
            for (player in playingList("saradomin") + playingList("zamorak")) {
                player.message("<b><red>${attacker.name} is $title!")
            }
        }
    }

    private class CastleWarsSummary(
        val saradomin: Int,
        val zamorak: Int,
        val saradominKills: Int,
        val zamorakKills: Int,
        val mostKills: String,
        val mostCaptures: String,
        val topKiller: Player?,
        val topCapturer: Player?,
    )

    private fun resetArena() {
        for (npc in NPCs.filter { it.id.startsWith("castle_wars_barricade_") }) {
            NPCs.remove(npc)
        }
        for (team in listOf("saradomin", "zamorak")) {
            removeDroppedFlag(team)
            lanthus().clear("castle_wars_${team}_flag_carrier")
        }
        // Restores doors, tunnels and catapults
        // Doors opened by players revert on a timer, which would otherwise fire in a later game and re-add the closed door over the reset one
        for (level in 0..3) {
            for (zone in Areas["castle_wars"].toZones(level)) {
                GameObjects.timers.cancel(zone)
                GameObjects.reset(zone)
            }
        }
        for (zone in Areas["castle_wars_basement"].toZones(0)) {
            GameObjects.timers.cancel(zone)
            GameObjects.reset(zone)
        }
        clearFloorItems()
    }

    /**
     * Removes anything left on the ground, such as ammo and dropped supplies
     */
    private fun clearFloorItems() {
        val zones = (0..3).flatMap { Areas["castle_wars"].toZones(it) } + Areas["castle_wars_basement"].toZones(0)
        for (zone in zones) {
            for (item in FloorItems.at(zone).flatten().toList()) {
                FloorItems.remove(item)
            }
        }
    }

    private fun startCountDown() {
        val lanthus = lanthus()
        if (gameActive() || !enoughWaiting() || lanthus.softTimers.contains("castle_wars_rotation")) {
            return
        }
        lanthus.clear("castle_wars_timer")
        lanthus.softTimers.start("castle_wars_rotation")
        updateTimers()
    }

    private fun cancelCountDown() {
        if (enoughWaiting()) {
            return
        }
        val lanthus = lanthus()
        lanthus.softTimers.stop("castle_wars_rotation")
        lanthus.clear("castle_wars_timer")
        updateTimers()
    }

    private fun gameActive() = lanthus()["castle_wars_game_active", false]

    private fun enoughWaiting(): Boolean {
        val minimum = Settings["castleWars.minPlayers", 1].coerceAtLeast(1)
        return waitingList("saradomin").size >= minimum && waitingList("zamorak").size >= minimum
    }

    private fun updateTimers() {
        val waiting = waitingMinutes()
        for (player in waitingList("saradomin") + waitingList("zamorak")) {
            player["castle_wars_count_down_minutes"] = waiting
        }
        if (!gameActive()) {
            return
        }
        val remaining = gameMinutes - lanthus()["castle_wars_timer", 0]
        for (player in playingList("saradomin") + playingList("zamorak")) {
            player["castle_wars_count_down_minutes"] = remaining
        }
    }

    /**
     * Minutes until the next game starts, or -1 if waiting for more players
     */
    private fun waitingMinutes(): Int {
        val lanthus = lanthus()
        val minutes = lanthus["castle_wars_timer", 0]
        return when {
            gameActive() -> (gameMinutes + lobbyMinutes - minutes).coerceAtMost(24) // The client shows a value of 25 as 0
            lanthus.softTimers.contains("castle_wars_rotation") -> lobbyMinutes - minutes
            else -> -1
        }
    }

    private fun Player.exit(portal: String) {
        val team = removeFromGame()
        if (team == null) {
            removeGear()
        }
        tele(lobbyTile(team ?: portal))
    }

    private fun Player.recover() {
        val cape = equipped(EquipSlot.Cape).id
        removeGear()
        when (cape) {
            "saradomin_team_cape" -> tele(lobbyTile("saradomin"))
            "zamorak_team_cape" -> tele(lobbyTile("zamorak"))
            else -> tele(Areas["castle_wars_teleport"])
        }
    }

    private fun lobbyTile(team: String) = if (team == "saradomin") Tile(2440, 3096) else Tile(2440, 3083)

    private fun Player.inGameArea() = tile in Areas["castle_wars"] || tile in Areas["castle_wars_basement"]

    /**
     * Anyone entering without a team is removed, such as a bot finishing a climb or jump it started before its game ended
     */
    private fun Player.removeIfTeamless() {
        // Spectators watching through the viewing orb are teleported in unseen
        if (contains("castle_wars_orb")) {
            return
        }
        // A team cape marks someone as in a game, the same as when recovering after a login
        val cape = equipped(EquipSlot.Cape).id
        if (!contains("castle_wars_team") && !dead && cape != "saradomin_team_cape" && cape != "zamorak_team_cape") {
            recover()
        } else {
            correctRespawn()
        }
    }

    private fun Player.removeIfOutside() {
        if (inGameArea()) {
            return
        }
        removeFromGame()
    }

    /**
     * The respawn tile is picked on death, so is out of date if the player's game changed while dying
     */
    private fun Player.correctRespawn() {
        if (!dead) {
            return
        }
        val team: String? = get("castle_wars_team")
        if (team == null) {
            tele(Areas["castle_wars_teleport"])
            return
        }
        val room = if (this in playingList(team)) "start_room" else "waiting_room"
        val area = Areas["castle_wars_${team}_${room}_teleport"]
        if (tile !in area) {
            tele(area)
        }
    }

    private fun Player.enterWaitingRoom() {
        if (playingTeam(this) == null) {
            open("castle_wars_status_overlay")
        } else {
            correctRespawn()
        }
    }

    /**
     * Players have to leave the room they spawn in within [START_ROOM_MINUTES] minutes or they're removed from the game
     */
    private fun Player.enterStartRoom() {
        if (!contains("castle_wars_playing") || softTimers.contains("castle_wars_start_room")) {
            return
        }
        softTimers.start("castle_wars_start_room")
    }

    private fun Player.showStartRoomWarning(text: String) {
        for (team in listOf("saradomin", "zamorak")) {
            val id = "castle_wars_status_overlay_$team"
            if (interfaces.contains(id)) {
                interfaces.sendText(id, "start_room_warning", text)
            }
        }
    }

    private fun Player.removeFromGame(): String? {
        softTimers.stop("castle_wars_start_room")
        val team: String = remove("castle_wars_team") ?: return null
        clear("castle_wars_playing")
        waitingList(team).remove(this)
        playingList(team).remove(this)
        returnFlags()
        if (follower != null) {
            dismissFamiliar()
        }
        clearGameVariables()
        clearFlagHint()
        options.remove("Attack")
        options.remove("Heal")
        options.remove("Take-from")
        close("castle_wars_status_overlay")
        close("castle_wars_status_overlay_$team")
        removeGear()
        when {
            !gameActive() -> cancelCountDown()
            playingList("saradomin").isEmpty() && playingList("zamorak").isEmpty() -> endGame()
            else -> offer()
        }
        return team
    }

    private fun Player.returnFlags() {
        for (team in listOf("saradomin", "zamorak")) {
            if (equipped(EquipSlot.Weapon).id == "${team}_flag" || inventory.contains("${team}_flag")) {
                CastleWarsFlag.returnFlag(team)
            }
        }
    }

    private fun Player.clearGameVariables() {
        clear("castle_wars_start_tick")
        clear("castle_wars_flags_captured")
        clear("castle_wars_kills")
        clear("castle_wars_brace")
        clear("castle_wars_flag_tick")
        clear("castle_wars_count_down_minutes")
        for (key in statusDefaults.keys) {
            clear(key)
        }
    }

    private fun resetStatus() {
        for ((key, value) in statusDefaults) {
            updateStatus(key, value)
        }
    }

    private fun Player.removeGear() {
        for (team in listOf("saradomin", "zamorak")) {
            equipment.remove(EquipSlot.Hat.index, "${team}_team_hood")
            equipment.remove(EquipSlot.Cape.index, "${team}_team_cape")
            equipment.remove(EquipSlot.Weapon.index, "${team}_flag")
        }
        equipment.remove(EquipSlot.Weapon.index, "bronze_pickaxe")
        for (item in items) {
            inventory.removeToLimit(item, 28)
        }
        removeDisguise()
    }

    private fun Player.disguise(npc: String) {
        transform(npc, collision = false)
        closeTabs(*transformTabs)
    }

    private fun Player.removeDisguise() {
        if (transform !in transforms) {
            return
        }
        clearTransform()
        openTabs(*transformTabs)
    }

    private fun offer() {
        // https://youtu.be/s-MRj2b37PU?t=51
        val saradomin = playingList("saradomin")
        val zamorak = playingList("zamorak")
        if (saradomin.size < zamorak.size) {
            offer("saradomin", saradomin, zamorak)
        } else if (zamorak.size < saradomin.size) {
            offer("zamorak", zamorak, saradomin)
        }
    }

    private fun offer(name: String, team: MutableList<Player>, other: MutableList<Player>) {
        val waiting = waitingList(name)
        for (player in waiting) {
            player.queue("castle_wars_entry") {
                choice("There's a free space - do you want to join?") {
                    option("Yes, please!") {
                        if (team.size >= other.size) {
                            return@option
                        }
                        start(name)
                    }
                    option("No, thanks.")
                }
            }
        }
    }

    private fun Player.start(team: String) {
        if (!waitingList(team).remove(this)) {
            return
        }
        playingList(team).add(this)
        set("castle_wars_playing", true)
        set("castle_wars_start_tick", GameLoop.tick)
        close("castle_wars_status_overlay")
        removeDisguise()
        if (equipped(EquipSlot.Hands).id.startsWith("castle_wars_brace") && equipment.discharge(this, EquipSlot.Hands.index)) {
            set("castle_wars_brace", true)
        }
        tele(Areas["castle_wars_${team}_start_room_teleport"])
        // https://youtu.be/sbSTrMo0EPA?t=169
        options.set(1, "Attack")
        options.set(3, "Heal")
        options.set(5, "Take-from")
        for (key in statusDefaults.keys) {
            set(key, status(key))
        }
        updateTimers()
        open("castle_wars_status_overlay_$team")
        showFlagHint(team)
        if (softTimers.contains("castle_wars_start_room")) {
            showStartRoomWarning(START_ROOM_WARNING)
        } else {
            enterStartRoom()
        }
    }

    private fun removeDroppedFlag(team: String) {
        val flag: GameObject = lanthus().remove("castle_wars_${team}_dropped_flag") ?: return
        GameObjects.remove(flag, collision = false)
    }

    private suspend fun Player.enter(portal: String) {
        if (equipped(EquipSlot.Cape).isNotEmpty()) {
            message("No capes!") // TODO proper message
            return
        }
        if (equipped(EquipSlot.Hat).isNotEmpty()) {
            message("No hats!") // TODO proper message
            return
        }
        val illegal = (inventory.items.asSequence() + equipment.items.asSequence()).firstOrNull { it.isNotEmpty() && !allowedInside(it) }
        if (illegal != null) {
            message("You can't take your ${illegal.def.name.lowercase()} into the Castle Wars arena.") // TODO proper message
            return
        }
        val team = if (portal == "guthix") smallestTeam() else portal
        val opposite = if (team == "saradomin") "zamorak" else "saradomin"
        if (teamSize(team) >= teamSize(opposite) + 2) {
            // https://youtu.be/fMI0QS8HX24?t=748
            message("The ${team.toTitleCase()} team is powerful enough already! Guthix demands balance - join the ${opposite.toTitleCase()} team instead!")
            return
        }
        equipment.transaction {
            set(EquipSlot.Hat.index, Item("${team}_team_hood"))
            set(EquipSlot.Cape.index, Item("${team}_team_cape"))
        }
        if (equipment.transaction.error != TransactionError.None) {
            println(equipment.transaction.error)
            return
        }

        set("castle_wars_team", team)
        tele(Areas["castle_wars_${team}_waiting_room_teleport"])
        waitingList(team).add(this)
        startCountDown()
        updateTimers()
        // Offer before the sheep dialogue as nothing after it runs if it's closed
        if (gameActive()) {
            offer()
        }
        val enemyGods = setOf(opposite, "guthix")
        if (equipment.items.none { it.isNotEmpty() && it.def["god", ""] in enemyGods }) {
            return
        }
        when (portal) {
            "saradomin" -> disguise("castle_wars_rabbit")
            "zamorak" -> disguise("castle_wars_imp")
            else -> {
                disguise("castle_wars_sheep")
                statement("I pity your faith in my brothers. I shall bless you with some time in the most holy of forms; maybe its wisdom will rub off on you and you'll see the errors of your ways.")
            }
        }
    }

    /**
     * Players in game count towards a team's size, as those waiting can fill their spaces
     */
    private fun teamSize(team: String) = waitingList(team).size + playingList(team).size

    private fun smallestTeam(): String {
        val saradomin = teamSize("saradomin")
        val zamorak = teamSize("zamorak")
        return when {
            saradomin < zamorak -> "saradomin"
            zamorak < saradomin -> "zamorak"
            random.nextBoolean() -> "saradomin"
            else -> "zamorak"
        }
    }

    companion object {
        private const val KILL_STREAK = 10
        private const val START_ROOM_MINUTES = 2
        private const val START_ROOM_WARNING = "You have two minutes to leave the respawn room." // https://youtu.be/6BFobY9-Y1o?t=44
        private val CAPES = listOf("flag", "kills", "hobbyist", "enthusiast", "professional")
        private val lobbyMinutes by Settings.int("castleWars.lobbyMinutes", 5)
        private val gameMinutes by Settings.int("castleWars.gameMinutes", 20)

        /**
         * Only Castle Wars tickets, potions, runes, summoning pouches and scrolls and combat equipment (excluding capes and scarves) can be taken in
         */
        private fun allowedInside(item: Item): Boolean {
            val id = item.id
            if (id.startsWith("castle_wars_ticket") || id.startsWith("cw_") || id.endsWith("_rune") || id.endsWith("_pouch") || id.endsWith("_scroll")) {
                return true
            }
            if (item.def.noted) {
                return false
            }
            if (item.def.options.contains("Drink") && item.def.getOrNull<String>("empty") != null) {
                return true
            }
            val slot = item.def["slot", EquipSlot.None]
            return slot != EquipSlot.None && slot != EquipSlot.Cape && !id.endsWith("_scarf")
        }

        private val transforms = setOf("castle_wars_sheep", "castle_wars_rabbit", "castle_wars_imp")
        private val transformTabs = arrayOf(Tab.FriendsList, Tab.IgnoreList, Tab.ClanChat)

        private val items = listOf(
            "rock_castle_wars",
            "explosive_potion",
            "climbing_rope",
            "bandages_castle_wars",
            "toolkit_castle_wars",
            "barricade_castle_wars",
            "flare",
            "bucket",
            "tinderbox",
            "bronze_pickaxe",
            "bucket_of_water",
            "saradomin_flag",
            "zamorak_flag",
        )

        /**
         * The state of the game shown on the team overlays, with its values at the start of a game
         */
        private val statusDefaults: Map<String, Any> = listOf("saradomin", "zamorak").flatMap { team ->
            listOf(
                "castle_wars_${team}_score" to 0,
                "castle_wars_${team}_door_health_percent" to 100,
                "castle_wars_${team}_side_door_open" to false,
                "castle_wars_${team}_debris_cleared_1" to false,
                "castle_wars_${team}_debris_cleared_2" to false,
                "castle_wars_${team}_catapult_destroyed" to false,
                "castle_wars_${team}_flag" to "safe",
            )
        }.toMap()

        /**
         * Changes part of the game's state and shows it to everyone playing
         */
        fun updateStatus(key: String, value: Any) {
            lanthus()[key] = value
            for (player in playingList("saradomin") + playingList("zamorak")) {
                player[key] = value
            }
        }

        fun status(key: String): Any = lanthus()[key] ?: statusDefaults.getValue(key)

        /**
         * The team [player] is currently playing a game for, if any.
         * Called for every combat check so it reads flags on the player instead of searching the team's list
         */
        fun playingTeam(player: Player): String? {
            if (!player["castle_wars_playing", false]) {
                return null
            }
            return player["castle_wars_team"]
        }

        /**
         * The tier of decorative armour set (basic, detailed, intricate or profound) [player] is wearing,
         * which needs the platebody, platelegs and shield of the same tier
         */
        fun decorativeSet(player: Player): String? {
            val tier = player.equipped(EquipSlot.Chest).id.removeSuffix("_decorative_platebody")
            if (tier !in decorativeTiers) {
                return null
            }
            return tier.takeIf {
                player.equipped(EquipSlot.Legs).id == "${tier}_decorative_platelegs" &&
                    player.equipped(EquipSlot.Shield).id == "${tier}_decorative_shield"
            }
        }

        /**
         * Percentage bonus damage dealt by [source] to [target] from a decorative armour set
         */
        fun decorativeDamageBonus(source: Player, target: Character): Int {
            if (playingTeam(source) == null) {
                return 0
            }
            val tier = decorativeSet(source) ?: return 0
            return when (target) {
                is Player if playingTeam(target) != null -> when (tier) {
                    "basic" -> 10
                    "detailed" -> 15
                    "intricate" -> 20
                    else -> 25
                }
                is NPC if tier != "basic" && (target.id.startsWith("castle_wars_barricade_") || target.id.startsWith("castle_wars_ballista_")) -> 10
                else -> 0
            }
        }

        /**
         * Intricate and profound sets make a player immune to catapult damage
         */
        fun catapultImmune(player: Player) = decorativeSet(player).let { it == "intricate" || it == "profound" }

        private val decorativeTiers = setOf("basic", "detailed", "intricate", "profound")

        fun waitingList(team: String): MutableList<Player> = lanthus().getOrPut("${team}_waiting") { mutableListOf() }

        fun playingList(team: String): MutableList<Player> = lanthus().getOrPut("${team}_playing") { mutableListOf() }

        fun lanthus(): NPC = NPCs.findBySpawn(Tile(2442, 3089), "lanthus")
    }
}

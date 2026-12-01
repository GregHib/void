package content.minigame.castle_wars

import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.player.bank.bank
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import content.entity.player.modal.Tab
import content.quest.closeTabs
import content.quest.openTabs
import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHint
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.move
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.removeToLimit
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.map.Spiral
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.encode.HintType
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

        // The team isn't saved, so anyone logging in here didn't leave cleanly
        playerSpawn {
            // TODO re-enable after completed
//            if (inGameArea() && !contains("castle_wars_team")) {
//                recover()
//            }
        }

        playerDeath { onDeath ->
            val team: String = get("castle_wars_team") ?: return@playerDeath
            val respawn = when (this) {
                in playingList(team) -> "start_room"
                in waitingList(team) -> "waiting_room"
                else -> return@playerDeath
            }
            dropFlag(this)
            onDeath.dropItems = false
            onDeath.teleport = Areas["castle_wars_${team}_${respawn}_teleport"].random()
        }

        entered("castle_wars") {
            correctRespawn()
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

        playerDespawn {
            val team = removeFromGame() ?: return@playerDespawn
            tele(lobbyTile(team))
        }

        // https://youtu.be/c6Wn-zKCEEI?t=214
        // message("Your familiar has been killed.")
        /*
            You've been awarded 4 tickets for your contributions.
            You now have 7 tickets.
            <red>You've won 2 games of Castle Wars!

            https://youtu.be/5g30mPtSkx8?t=132
            "<b><red><name> is the might of Saradomin!"
            "<b><red><name> is the wrath of Zamorak!"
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
        if (minutes >= LOBBY_MINUTES) {
            startGame()
            return
        }
        val remaining = LOBBY_MINUTES - minutes
        say("The next game will start in $remaining ${"minute".plural(remaining)}")
        updateTimers()
    }

    private fun NPC.gameTick() {
        if (inc("castle_wars_timer") >= GAME_MINUTES) {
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
        // Deactivate first so players leaving don't create free space offers
        lanthus.clear("castle_wars_game_active")
        lanthus.clear("castle_wars_timer")
        lanthus.softTimers.stop("castle_wars_rotation")
        for (team in listOf("saradomin", "zamorak")) {
            for (player in playingList(team).toList()) {
                val playTime = GameLoop.tick - player["castle_wars_start_tick", GameLoop.tick]
                player.removeFromGame()
                player.tele(lobbyTile(team))
                player.reward(team, winner, playTime)
            }
        }
        resetArena()
        resetStatus()
        startCountDown()
        updateTimers()
    }

    private fun Player.reward(team: String, winner: String?, playTime: Int) {
        // 2 for a win and 1 for a draw: https://oldschool.runescape.wiki/w/Castle_Wars
        // None for a loss is a guess
        val eligible = playTime >= TimeUnit.MINUTES.toTicks(MINIMUM_PLAY_MINUTES)
        val tickets = when {
            !eligible || (winner != null && winner != team) -> 0
            winner == team -> 2
            else -> 1
        }
        if (tickets > 0 && !inventory.add("castle_wars_ticket_gold", tickets)) {
            bank.add("castle_wars_ticket_gold", tickets)
            message("Your Castle Wars tickets have been sent to your bank.") // TODO proper message
        }
        // TODO proper messages
        val result = when (winner) {
            null -> "The game was a draw!"
            team -> "Your team won the game!"
            else -> "Your team lost the game."
        }
        val summary = when {
            !eligible -> "You must spend at least $MINIMUM_PLAY_MINUTES minutes in a game to earn tickets."
            tickets == 0 -> "$result You haven't been awarded any tickets."
            else -> "$result You've been awarded $tickets Castle Wars ${"ticket".plural(tickets)}."
        }
        jingle(
            when (winner) {
                null -> "castle_wars_draw"
                team -> "castle_wars_win"
                else -> "castle_wars_loss"
            },
        )
        queue("castle_wars_result") {
            statement(summary)
        }
    }

    private fun resetArena() {
        for (npc in NPCs.filter { it.id.startsWith("castle_wars_barricade_") }) {
            NPCs.remove(npc)
        }
        for (team in listOf("saradomin", "zamorak")) {
            removeDroppedFlag(team)
            lanthus().clear("castle_wars_${team}_flag_carrier")
        }
        // Restores doors, tunnels and catapults
        for (level in 0..3) {
            for (zone in Areas["castle_wars"].toZones(level)) {
                GameObjects.reset(zone)
            }
        }
        for (zone in Areas["castle_wars_basement"].toZones(0)) {
            GameObjects.reset(zone)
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

    private fun enoughWaiting() = waitingList("saradomin").size >= MINIMUM_PLAYERS && waitingList("zamorak").size >= MINIMUM_PLAYERS

    private fun updateTimers() {
        val waiting = waitingMinutes()
        for (player in waitingList("saradomin") + waitingList("zamorak")) {
            player["castle_wars_count_down_minutes"] = waiting
        }
        if (!gameActive()) {
            return
        }
        val remaining = GAME_MINUTES - lanthus()["castle_wars_timer", 0]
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
            // The client shows a value of 25 as 0
            gameActive() -> (GAME_MINUTES + LOBBY_MINUTES - minutes).coerceAtMost(GAME_MINUTES + LOBBY_MINUTES - 1)
            lanthus.softTimers.contains("castle_wars_rotation") -> LOBBY_MINUTES - minutes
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
            val side = if (tile in Areas["castle_wars_saradomin_start_room_teleport"]) "saradomin" else "zamorak"
            tele(lobbyTile(side))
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

    private fun Player.removeFromGame(): String? {
        val team: String = remove("castle_wars_team") ?: return null
        waitingList(team).remove(this)
        playingList(team).remove(this)
        returnFlags()
        clearGameVariables()
        clearFlagHint()
        options.remove("Attack")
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
                returnFlag(team)
            }
        }
    }

    private fun Player.clearGameVariables() {
        clear("castle_wars_start_tick")
        clear("castle_wars_flags_captured")
        clear("castle_wars_kills")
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
        set("castle_wars_start_tick", GameLoop.tick)
        close("castle_wars_status_overlay")
        removeDisguise()
        tele(Areas["castle_wars_${team}_start_room_teleport"])
        options.set(1, "Attack")
        for (key in statusDefaults.keys) {
            set(key, status(key))
        }
        updateTimers()
        open("castle_wars_status_overlay_$team")
        showFlagHint(team)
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
        // TODO equipment checks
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
        private const val MINIMUM_PLAYERS = 2
        private const val MINIMUM_PLAY_MINUTES = 15

        private const val LOBBY_MINUTES = 5
        private const val GAME_MINUTES = 20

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

        private fun status(key: String): Any = lanthus()[key] ?: statusDefaults.getValue(key)

        private fun standTile(team: String) = if (team == "saradomin") Tile(2429, 3074, 3) else Tile(2370, 3133, 3)

        /**
         * Takes [team]'s flag off of its stand and into [player]'s hands
         */
        fun takeFlag(player: Player, team: String): Boolean {
            val stand = GameObjects.at(standTile(team)).firstOrNull { it.id == "castle_wars_${team}_banner_stand" } ?: return false
            if (!player.holdFlag("${team}_flag")) {
                return false
            }
            GameObjects.replace(stand, "castle_wars_${team}_banner_stand_empty")
            carry(player, team)
            return true
        }

        /**
         * [player] picks [owner]s flag up off of the floor, returning it if it's their own team's
         */
        fun takeDroppedFlag(player: Player, owner: String, flag: GameObject) {
            val team = playingTeam(player) ?: return
            if (droppedFlag(owner) != flag) {
                return
            }
            if (team == owner) {
                returnFlag(owner)
                player.message("You return your team's flag to its stand.") // TODO proper message
                return
            }
            if (!player.holdFlag("${owner}_flag")) {
                return
            }
            removeDroppedFlag(owner)
            carry(player, owner)
        }

        /**
         * Puts the flag [player] is holding, if any, on the floor
         */
        fun dropFlag(player: Player) {
            for (team in listOf("saradomin", "zamorak")) {
                if (!player.equipment.remove(EquipSlot.Weapon.index, "${team}_flag") || playingTeam(player) == null) {
                    continue
                }
                lanthus().clear("castle_wars_${team}_flag_carrier")
                // Collision is skipped so the flag doesn't block anyone in
                lanthus()["castle_wars_${team}_dropped_flag"] = GameObjects.add("castle_wars_${team}_banner", dropTile(player.tile), collision = false)
                updateStatus("castle_wars_${team}_flag", "dropped")
                refreshFlagHints(team)
            }
        }

        /**
         * [tile], or the closest tile to it where a flag won't replace another object
         */
        private fun dropTile(tile: Tile): Tile = Spiral.spiral(tile, 2).asSequence().firstOrNull { GameObjects.getLayer(it, ObjectLayer.GROUND) == null } ?: tile

        private fun carry(player: Player, team: String) {
            lanthus()["castle_wars_${team}_flag_carrier"] = player
            updateStatus("castle_wars_${team}_flag", "taken")
            refreshFlagHints(team)
        }

        private fun droppedFlag(team: String): GameObject? = lanthus()["castle_wars_${team}_dropped_flag"]

        private fun removeDroppedFlag(team: String) {
            val flag: GameObject = lanthus().remove("castle_wars_${team}_dropped_flag") ?: return
            GameObjects.remove(flag, collision = false)
        }

        /**
         * Points everyone on [team] to wherever their flag has been taken
         */
        private fun refreshFlagHints(team: String) {
            for (player in playingList(team)) {
                player.showFlagHint(team)
            }
        }

        private fun Player.showFlagHint(team: String) {
            clearFlagHint()
            val carrier: Player? = lanthus()["castle_wars_${team}_flag_carrier"]
            if (carrier != null) {
                markHint(carrier)
                return
            }
            markHint(droppedFlag(team)?.tile ?: return)
        }

        private fun Player.clearFlagHint() {
            clearHint(HintType.PLAYER)
            clearHint(HintType.TILE)
        }

        /**
         * Puts [team]'s flag back on its stand
         */
        fun returnFlag(team: String) {
            removeDroppedFlag(team)
            lanthus().clear("castle_wars_${team}_flag_carrier")
            val empty = GameObjects.at(standTile(team)).firstOrNull { it.id == "castle_wars_${team}_banner_stand_empty" }
            if (empty != null) {
                GameObjects.replace(empty, "castle_wars_${team}_banner_stand")
            }
            updateStatus("castle_wars_${team}_flag", "safe")
            refreshFlagHints(team)
        }

        /**
         * [player] scores a point for [team] by bringing back the [enemy]s flag
         */
        fun captureFlag(player: Player, team: String, enemy: String) {
            if (!player.equipment.remove(EquipSlot.Weapon.index, "${enemy}_flag") && !player.inventory.remove("${enemy}_flag")) {
                return
            }
            returnFlag(enemy)
            updateStatus("castle_wars_${team}_score", status("castle_wars_${team}_score") as Int + 1)
            player.inc("castle_wars_flags_captured")
        }

        /**
         * Wield [flag], moving any weapon and shield into the inventory
         */
        private fun Player.holdFlag(flag: String): Boolean {
            val slots = listOf(EquipSlot.Weapon, EquipSlot.Shield).filter { equipment[it.index].isNotEmpty() && equipment[it.index].id != flag }
            val carried = inventory.contains(flag)
            if (inventory.spaces + (if (carried) 1 else 0) < slots.size) {
                message("You don't have enough free inventory space to do that.")
                return false
            }
            if (carried && !inventory.remove(flag)) {
                return false
            }
            for (slot in slots) {
                equipment.move(slot.index, inventory)
            }
            return equipment.transaction { set(EquipSlot.Weapon.index, Item(flag)) }
        }

        /**
         * The team [player] is currently playing a game for, if any
         */
        fun playingTeam(player: Player): String? {
            val team: String = player["castle_wars_team"] ?: return null
            return if (player in playingList(team)) team else null
        }

        private fun waitingList(team: String): MutableList<Player> = lanthus().getOrPut("${team}_waiting") { mutableListOf() }

        private fun playingList(team: String): MutableList<Player> = lanthus().getOrPut("${team}_playing") { mutableListOf() }

        private fun lanthus(): NPC = NPCs.findBySpawn(Tile(2442, 3089), "lanthus")
    }
}

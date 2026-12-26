package content.minigame.castle_wars

import content.entity.combat.attackers
import content.entity.combat.damageDealers
import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.player.dialogue.type.choice
import content.entity.player.combat.special.specialAttackEnergy
import content.entity.player.combat.special.MAX_SPECIAL_ATTACK
import content.minigame.castle_wars.CastleWars.Companion.START_ROOM_MINUTES
import content.minigame.castle_wars.CastleWarsFlag.Companion.clearFlagHint
import content.minigame.castle_wars.CastleWarsFlag.Companion.showFlagHint
import content.quest.openTabs
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHinted
import world.gregs.voidps.engine.client.command.adminCommand
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.discharge
import world.gregs.voidps.engine.inv.equipment
import content.entity.player.bank.bank
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.removeToLimit
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.encode.sendPlayerPriority
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import java.util.concurrent.TimeUnit

class CastleWars : Script {
    init {
        consumable("cw_*") {
            if (!get("castle_wars_playing", false)) {
                message("You can only drink this potion inside a game of Castle Wars.") // TODO proper message
                return@consumable false
            }
            true
        }

        // Spells, jewellery, tablets and the like can't be used to leave a waiting room or a game
        blockTeleports("You can't teleport out of Castle Wars.") { contains("castle_wars_team") } // TODO proper message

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
            val respawn = when (this) {
                in playingList(team) -> "start_room"
                in waitingList(team) -> "waiting_room"
                else -> return@playerDeath
            }
            specialAttackEnergy = MAX_SPECIAL_ATTACK
            onDeath.dropItems = false
            onDeath.teleport = Areas["castle_wars_${team}_${respawn}_teleport"].random()
            if (respawn == "start_room") {
                set("castle_wars_restart_start_timer", true)
            }
        }

        entered("castle_wars") {
            removeIfTeamless()
        }

        entered("castle_wars_basement") {
            removeIfTeamless()
        }

        moved { from ->
            if (remove<Boolean>("castle_wars_restart_start_timer") == true && from.level == tile.level) {
                strongQueue("restart_start_room", 3) {
                    softTimers.start("castle_wars_start_room")
                }
            }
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
            TimeUnit.MINUTES.toTicks(START_ROOM_MINUTES - 1)
        }

        timerTick("castle_wars_start_room") {
            val team: String = get("castle_wars_team") ?: return@timerTick Timer.CANCEL
            if (!contains("castle_wars_start_room_warned")) {
                set("castle_wars_start_room_warned", true)
                showStartRoomWarning(START_ROOM_FINAL_WARNING)
                return@timerTick TimeUnit.MINUTES.toTicks(1)
            }
            message("You took too long to leave the respawn room.") // TODO proper message
            quit(team)
            Timer.CANCEL
        }

        timerStop("castle_wars_start_room") {
            clear("castle_wars_start_room_warned")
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
            quit("zamorak")
        }

        objectOperate("Exit", "castle_wars_saradomin_quit") {
            quit("saradomin")
        }

        playerDespawn {
            val team = removeFromGame() ?: return@playerDespawn
            tele(lobbyTile(team))
        }

        adminCommand("castle_wars_end", desc = "End the current castle wars game early") {
            if (!end()) {
                message("There isn't a castle wars game in progress.", ChatType.Console)
            }
        }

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
        if (!softTimers.contains("castle_wars_rotation")) {
            softTimers.start("castle_wars_rotation")
        }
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

    private fun Player.exit(portal: String) {
        val team = removeFromGame()
        if (team == null) {
            removeGear()
        }
        tele(lobbyTile(team ?: portal))
    }

    /**
     * Leaving a game through a start room portal puts the player back in their team's waiting room for the next game
     */
    private fun Player.quit(portal: String) {
        val team = removeFromGame()
        if (team == null || !wearTeamColours(team)) {
            removeGear()
            tele(lobbyTile(team ?: portal))
            return
        }
        joinWaitingRoom(team)
    }

    private fun Player.recover() {
        val cape = equipped(EquipSlot.Cape).id
        removeGear()
        when (cape) {
            "saradomin_cloak_castle_wars" -> tele(lobbyTile("saradomin"))
            "zamorak_cloak_castle_wars" -> tele(lobbyTile("zamorak"))
            else -> tele(Areas["castle_wars_teleport"])
        }
    }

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
        if (!contains("castle_wars_team") && !dead && cape != "saradomin_cloak_castle_wars" && cape != "zamorak_cloak_castle_wars") {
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
        if (matchReady()) {
            lanthus().startGame()
        }
    }

    companion object {
        private const val ATTACK_SLOT = 1
        private const val HEAL_SLOT = 3
        private const val TAKE_FROM_SLOT = 5
        private const val START_ROOM_MINUTES = 2
        private const val START_ROOM_WARNING = "You have two minutes to leave the respawn room." // https://youtu.be/6BFobY9-Y1o?t=44
        private const val START_ROOM_FINAL_WARNING = "<red>WARNING: YOU HAVE LESS THAN A MINUTE TO LEAVE THE RESPAWN ROOM!"
        private val lobbyMinutes by Settings.int("castleWars.lobbyMinutes", 5)
        val freeRunesAndAmmo by Settings.bool("castleWars.freeRunesAndAmmo", false)
        val allowHelmets by Settings.bool("castleWars.allowHelmets", false)
        private val gameMinutes by Settings.int("castleWars.gameMinutes", 20)

        /**
         * Ends the running game early, giving rewards as if the time had run out
         * @return false if there is no game in progress
         */
        fun end(): Boolean {
            if (!gameActive()) {
                return false
            }
            endGame()
            return true
        }

        /**
         * Makes the next game start as soon as [size] players are waiting on each team
         */
        fun startMatch(size: Int) {
            lanthus()["castle_wars_match_size"] = size
        }

        private fun matchReady(): Boolean {
            val size: Int = lanthus()["castle_wars_match_size"] ?: return false
            return !gameActive() && waitingList("saradomin").size >= size && waitingList("zamorak").size >= size
        }

        fun lobbyTile(team: String) = if (team == "saradomin") Tile(2440, 3096) else Tile(2440, 3083)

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

        private fun endGame() {
            val lanthus = lanthus()
            val players = playingList("saradomin") + playingList("zamorak")
            val summary = CastleWarsRewards.summarise(players)
            // Deactivate first so players leaving don't create free space offers
            lanthus.clear("castle_wars_game_active")
            lanthus.clear("castle_wars_timer")
            lanthus.clear("castle_wars_match_size")
            lanthus.clear("castle_wars_saradomin_kills")
            lanthus.clear("castle_wars_zamorak_kills")
            lanthus.softTimers.stop("castle_wars_rotation")
            CastleWarsBallista.returnAll()
            for (team in listOf("saradomin", "zamorak")) {
                for (player in playingList(team).toList()) {
                    val playTime = GameLoop.tick - player["castle_wars_start_tick", GameLoop.tick]
                    player.removeFromGame()
                    player.resetCombat()
                    player.tele(Areas["castle_wars_teleport"])
                    CastleWarsRewards.reward(player, team, playTime, summary)
                }
            }
            resetArena()
            resetStatus()
            startCountDown()
            updateTimers()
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
            queue.clear()
            clearHinted()
        }

        private fun resetArena() {
            for (npc in NPCs.filter { it.id.startsWith("castle_wars_barricade_") }) {
                NPCs.remove(npc)
            }
            for (team in listOf("saradomin", "zamorak")) {
                CastleWarsFlag.removeDroppedFlag(team)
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

        private fun Player.removeFromGame(): String? {
            softTimers.stop("castle_wars_start_room")
            val team: String = remove("castle_wars_team") ?: return null
            clear("castle_wars_playing")
            waitingList(team).remove(this)
            playingList(team).remove(this)
            returnFlags()
            clearGameVariables()
            clearFlagHint()
            options.remove("Attack")
            options.remove("Heal")
            options.remove("Take-from")
            client?.sendPlayerPriority(false)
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

        private fun Player.removeGear() {
            for (team in listOf("saradomin", "zamorak")) {
                equipment.remove(EquipSlot.Hat.index, "${team}_team_hood")
                equipment.remove(EquipSlot.Cape.index, "${team}_cloak_castle_wars")
                equipment.remove(EquipSlot.Weapon.index, "${team}_flag")
            }
            for (item in items) {
                inventory.removeToLimit(item, 28)
                bank.removeToLimit(item, Int.MAX_VALUE)
                beastOfBurden.removeToLimit(item, Int.MAX_VALUE)
            }
            for (item in sharedItems) {
                inventory.removeToLimit(item, 28)
                beastOfBurden.removeToLimit(item, Int.MAX_VALUE)
            }
            removeDisguise()
        }

        private fun resetStatus() {
            for ((key, value) in statusDefaults) {
                updateStatus(key, value)
            }
        }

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
            val team: String = player["castle_wars_team"] ?: return null
            if (!player["castle_wars_playing", false]) {
                return null
            }
            return team
        }

        /**
         * If [player] and [other] are playing on different teams
         */
        fun opposingTeams(player: Player, other: Player): Boolean {
            val team = playingTeam(player) ?: return false
            val otherTeam = playingTeam(other) ?: return false
            return team != otherTeam
        }

        private val transforms = setOf("castle_wars_sheep", "castle_wars_rabbit", "castle_wars_imp")

        private val items = listOf(
            "rock_castle_wars",
            "explosive_potion",
            "climbing_rope",
            "bandages_castle_wars",
            "toolkit_castle_wars",
            "barricade_castle_wars",
            "flare",
            "saradomin_flag",
            "zamorak_flag",
        )

        private val sharedItems = listOf(
            "bronze_pickaxe",
            "bucket",
            "tinderbox",
            "bucket_of_water",
        )

        internal fun startCountDown() {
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

        /**
         * Equips [team]'s cloak, and hood unless helmets are allowed
         */
        internal fun Player.wearTeamColours(team: String): Boolean {
            equipment.transaction {
                if (!allowHelmets) {
                    set(EquipSlot.Hat.index, Item("${team}_team_hood"))
                }
                set(EquipSlot.Cape.index, Item("${team}_cloak_castle_wars"))
            }
            return equipment.transaction.error == TransactionError.None
        }

        /**
         * Puts [this] somewhere in [team]'s waiting room and queues them for the next game
         */
        internal fun Player.joinWaitingRoom(team: String) {
            set("castle_wars_team", team)
            tele(Areas["castle_wars_${team}_waiting_room_teleport"])
            waitingList(team).add(this)
            startCountDown()
            updateTimers()
            if (gameActive()) {
                offer()
            }
        }

        internal fun gameActive() = lanthus()["castle_wars_game_active", false]

        private fun enoughWaiting(): Boolean {
            val minimum = lanthus()["castle_wars_match_size", Settings["castleWars.minPlayers", 1].coerceAtLeast(1)]
            return waitingList("saradomin").size >= minimum && waitingList("zamorak").size >= minimum
        }

        internal fun updateTimers() {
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

        /**
         * Players have to leave the room they spawn in within [START_ROOM_MINUTES] minutes or they're removed from the game
         */
        private fun Player.enterStartRoom() {
            if (!contains("castle_wars_playing")) {
                return
            }
            if (!softTimers.contains("castle_wars_start_room")) {
                softTimers.start("castle_wars_start_room")
            } else {
                showStartRoomWarning(if (contains("castle_wars_start_room_warned")) START_ROOM_FINAL_WARNING else START_ROOM_WARNING)
            }
        }

        private fun Player.showStartRoomWarning(text: String) {
            for (team in listOf("saradomin", "zamorak")) {
                val id = "castle_wars_status_overlay_$team"
                if (interfaces.contains(id)) {
                    interfaces.sendText(id, "start_room_warning", text)
                }
            }
        }

        internal fun offer() {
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

        private fun Player.removeDisguise() {
            if (transform !in transforms) {
                return
            }
            clearTransform()
            openTabs()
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
                message("Your Castle Wars bracelet is active: your bandages heal more and you deal extra damage to flag carriers.") // TODO proper message
            }
            tele(Areas["castle_wars_${team}_start_room_teleport"])
            // https://youtu.be/sbSTrMo0EPA?t=169
            options.set(ATTACK_SLOT, "Attack")
            options.set(HEAL_SLOT, "Heal")
            options.set(TAKE_FROM_SLOT, "Take-from")
            client?.sendPlayerPriority(true)
            for (key in statusDefaults.keys) {
                set(key, status(key))
            }
            updateTimers()
            open("castle_wars_status_overlay_$team")
            showFlagHint(team)
            if (softTimers.contains("castle_wars_start_room")) {
                showStartRoomWarning(if (contains("castle_wars_start_room_warned")) START_ROOM_FINAL_WARNING else START_ROOM_WARNING)
            } else {
                enterStartRoom()
            }
        }

        private val decorativeTiers = setOf("basic", "detailed", "intricate", "profound")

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

        fun waitingList(team: String): MutableList<Player> = lanthus().getOrPut("${team}_waiting") { mutableListOf() }

        fun playingList(team: String): MutableList<Player> = lanthus().getOrPut("${team}_playing") { mutableListOf() }

        fun lanthus(): NPC = NPCs.findBySpawn(Tile(2442, 3089), "lanthus")
    }
}

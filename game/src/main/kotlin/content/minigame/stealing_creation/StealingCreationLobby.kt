package content.minigame.stealing_creation

import content.bot.Bot
import content.bot.BotCommands
import content.bot.BotManager
import content.bot.isBot
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.skill.summoning.follower
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import java.util.concurrent.TimeUnit

/**
 * The free-for-all waiting enclosures. A game starts two minutes after both teams have five players.
 * https://runescape.wiki/w/Stealing_Creation?oldid=5087110#Joining_a_game
 */
class StealingCreationLobby : Script {

    init {
        objectOperate("Climb-over", "stealing_creation_stile,stealing_creation_stile_2") { (target) ->
            val team = if (target.id == "stealing_creation_stile") "blue" else "red"
            if (tile in Areas["stealing_creation_${team}_lobby"]) {
                climb(this, target, inside = false)
                return@objectOperate
            }
            if (!inventory.isEmpty() || !equipment.isEmpty()) {
                npc<Neutral>("head_mystic", "You must free yourself of all wordly attachments before you can walk the path between worlds.")
                return@objectOperate
            }
            if (!canJoin(team)) {
                return@objectOperate
            }
            // Joined before climbing so players clicking at the same time are balanced
            join(this, team)
            climb(this, target, inside = true)
            invite(this)
        }

        exited("stealing_creation_blue_lobby") {
            leaveLobby("blue")
        }

        exited("stealing_creation_red_lobby") {
            leaveLobby("red")
        }

        playerDespawn {
            for (team in listOf("blue", "red")) {
                if (tile in Areas["stealing_creation_${team}_lobby"]) {
                    tele(Areas["stealing_creation_exit"].random())
                }
                // Players are listed before they finish climbing in, so leave whichever side of the stile they're on
                if (NPCs.findBySpawnOrNull(HEAD_MYSTIC, "head_mystic") != null) {
                    leaveLobby(team)
                }
            }
        }

        // A server that stops saves those waiting inside a pen they're no longer listed for
        playerSpawn {
            if (tile in Areas["stealing_creation_blue_lobby"] || tile in Areas["stealing_creation_red_lobby"] || tile in Areas["stealing_creation_clan_lobby"]) {
                tele(Areas["stealing_creation_exit"].random())
            }
        }

        teleportTakeOff("*") { spell ->
            if (StealingCreation.controller(this) != null) {
                // Home Teleport is the one way out by magic, and no different to walking out on the team. Nothing made in a game leaves with them
                if (spell.endsWith("home_teleport")) {
                    StealingCreation.leave(this, deserter = true)
                } else {
                    message("You can't teleport out of Stealing Creation.") // TODO proper message
                }
                return@teleportTakeOff false
            }
            if (tile in Areas["stealing_creation_blue_lobby"] || tile in Areas["stealing_creation_red_lobby"] || tile in Areas["stealing_creation_clan_lobby"]) {
                message("A magical force prevents you from teleporting from the waiting area.") // TODO proper message
                return@teleportTakeOff false
            }
            true
        }

        // Bots wait for players from the start rather than turning up once someone does
        npcSpawn("head_mystic") {
            topUp()
        }

        npcTimerStart("stealing_creation_lobby") { 1 }

        npcTimerTick("stealing_creation_lobby") {
            countDown()
        }
    }

    companion object {
        /**
         * Climbs [player] over a [stile] into its enclosure or back out of it.
         * Stiles are two tiles deep, climbed from right in front to right beside them; landing on the stile itself left
         * other players' clicks on it without a path. The all-comer enclosures are on the west of theirs, the clan area on the east.
         */
        suspend fun climb(player: Player, stile: GameObject, inside: Boolean) {
            val west = stile.id != "stealing_creation_clan_stile"
            val outside = Tile(stile.tile.x + if (west) 2 else -1, stile.tile.y)
            val within = Tile(stile.tile.x + if (west) -1 else 2, stile.tile.y)
            player.walkOverDelay(if (inside) outside else within)
            val direction = if (inside == west) Direction.WEST else Direction.EAST
            player.face(direction)
            player.delay()
            // A game can start mid-climb
            if (StealingCreation.controller(player) != null) {
                return
            }
            player.anim("stealing_creation_climb_stile")
            player.exactMoveDelay(if (inside) within else outside, CLIMB, direction)
        }

        /**
         * Whether [player] may wait for a game: nothing carried and not turned away for deserting the last one
         */
        fun allowed(player: Player): Boolean {
            if (player.hasClock("stealing_creation_deserter", epochSeconds())) {
                val minutes = (player.remaining("stealing_creation_deserter", epochSeconds()) + 59) / 60
                player.message("You have betrayed the mystics and must wait $minutes ${if (minutes == 1) "minute" else "minutes"}.") // TODO proper message
                return false
            }
            if (player.follower != null) {
                player.message("You may not take a follower into Stealing Creation.")
                return false
            }
            if (!player.inventory.isEmpty() || !player.equipment.isEmpty()) {
                player.message("You may not take any items into Stealing Creation. You can use the nearby bank deposit box to empty your inventory and store worn items.")
                return false
            }
            return true
        }

        /**
         * Puts [player] in the waiting area of the smaller team, or the weaker one when they're the same size
         */
        fun assign(player: Player) {
            val team = weaker(waiting("blue"), waiting("red"))
            if (!player.canJoin(team)) {
                return
            }
            // The east edge of each area is the fence the stiles stand on
            val area = Areas["stealing_creation_${team}_lobby"]
            var tile = area.random()
            repeat(FENCE_TRIES) {
                if (tile.x >= FENCE_X) {
                    tile = area.random()
                }
            }
            player.tele(tile)
            join(player, team)
            invite(player)
        }

        /**
         * Offers [player] a place in the game being played from the pens rather than have them wait for the next one.
         * An addition of ours, the wiki only describes waiting for the next game
         */
        private fun invite(player: Player) {
            if (player.isBot || !player.isWaiting() || running() == null) {
                return
            }
            player.queue("stealing_creation_invite") {
                choice("There's a game in progress - do you want to join it?") {
                    // TODO proper message
                    option("Yes, please!") {
                        // The game can finish or be left behind while they think about it
                        val npc = running()
                        if (npc == null) {
                            message("It's too late to join that game.") // TODO proper message
                            return@option
                        }
                        if (!isWaiting()) {
                            return@option
                        }
                        leaveLobby("blue")
                        leaveLobby("red")
                        // Whichever pen they waited in, they even up the teams
                        StealingCreation.joinLate(npc, this, weaker(StealingCreation.players(npc, "blue"), StealingCreation.players(npc, "red")))
                    }
                    option("No, thanks.")
                }
            }
        }

        private fun Player.isWaiting() = this in waiting("blue") || this in waiting("red")

        /**
         * The game last started from the pens, while it can still be joined
         */
        private fun running(): NPC? = headMystic().get<NPC>("stealing_creation_running")?.takeIf { StealingCreation.joinable(it) }

        /**
         * The smaller team, or the one with the lower levels when they're the same size
         */
        private fun weaker(blue: List<Player>, red: List<Player>) = if (blue.size < red.size || (blue.size == red.size && strength(blue) <= strength(red))) "blue" else "red"

        /**
         * Players must bring nothing with them and can't join the bigger team, or the stronger one when sizes are even
         */
        private fun Player.canJoin(team: String): Boolean {
            if (!allowed(this)) {
                return false
            }
            val enemy = if (team == "blue") "red" else "blue"
            // Head count first so teams fill evenly, otherwise one strong player locks their team below the minimum
            val size = waiting(team).size
            val enemySize = waiting(enemy).size
            if (size > enemySize || (size == enemySize && strength(waiting(team)) > strength(waiting(enemy)))) {
                message("This team is too strong for you to join at present.")
                return false
            }
            return true
        }

        private fun strength(players: List<Player>) = players.sumOf { skillTotal(it) + combatTotal(it) }

        private fun skillTotal(player: Player) = skillingSkills.sumOf { player.levels.get(it) }

        private fun combatTotal(player: Player) = player.combatLevel

        private fun join(player: Player, team: String) {
            val list = waiting(team)
            if (player in list) {
                return
            }
            list.add(player)
            player["no_emote_message"] = EMOTE_REFUSAL
            player.open("stealing_creation")
            refresh()
            if (!player.isBot) {
                topUp()
            }
            val mystic = headMystic()
            if (enoughPlayers() && !mystic.softTimers.contains("stealing_creation_lobby")) {
                mystic["stealing_creation_countdown"] = TimeUnit.MINUTES.toTicks(Settings["stealingCreation.lobbyMinutes", 2])
                mystic.softTimers.start("stealing_creation_lobby")
                refresh()
            }
        }

        const val EMOTE_REFUSAL = "Doing an emote in the waiting area might make you miss the start of the game."

        private fun Player.leaveLobby(team: String) {
            clear("no_emote_message")
            if (!waiting(team).remove(this)) {
                return
            }
            close("stealing_creation")
            clear("stealing_creation_lobby_countdown")
            if (!enoughPlayers()) {
                val mystic = headMystic()
                mystic.softTimers.stop("stealing_creation_lobby")
                mystic.clear("stealing_creation_countdown")
            }
            refresh()
        }

        private fun NPC.countDown(): Int {
            if (!enoughPlayers()) {
                clear("stealing_creation_countdown")
                refresh()
                return Timer.CANCEL
            }
            val remaining = dec("stealing_creation_countdown")
            if (remaining > 0) {
                // The overlay shows whole minutes, worked out by the client from the ticks it was last sent
                if (remaining % TimeUnit.MINUTES.toTicks(1) == 0) {
                    refresh()
                }
                return Timer.CONTINUE
            }
            clear("stealing_creation_countdown")
            begin()
            return Timer.CANCEL
        }

        /**
         * Starts a game with everyone waiting in the two pens
         */
        internal fun begin() {
            val blue = waiting("blue").toList()
            val red = waiting("red").toList()
            waiting("blue").clear()
            waiting("red").clear()
            for (player in blue + red) {
                player.close("stealing_creation")
                player.clear("stealing_creation_lobby_countdown")
            }
            headMystic()["stealing_creation_running"] = StealingCreation.start(blue, red)
        }

        /**
         * Shows both teams' combat and skill totals, their sizes and how long until the game starts
         */
        private fun refresh() {
            val countdown = headMystic()["stealing_creation_countdown", 0]
            for (team in listOf("blue", "red")) {
                val enemy = if (team == "blue") "red" else "blue"
                for (player in waiting(team)) {
                    player.interfaces.sendText("stealing_creation", "team_skill", waiting(team).sumOf { skillTotal(it) }.toString())
                    player.interfaces.sendText("stealing_creation", "team_combat", waiting(team).sumOf { combatTotal(it) }.toString())
                    player.interfaces.sendText("stealing_creation", "enemy_skill", waiting(enemy).sumOf { skillTotal(it) }.toString())
                    player.interfaces.sendText("stealing_creation", "enemy_combat", waiting(enemy).sumOf { combatTotal(it) }.toString())
                    player["stealing_creation_lobby_team_size"] = waiting(team).size
                    player["stealing_creation_lobby_enemy_size"] = waiting(enemy).size
                    player["stealing_creation_lobby_countdown"] = countdown
                    // The overlay only redraws when it receives these, and zeros aren't sent by default.
                    // The countdown goes last, the client reads the team sizes when it arrives.
                    player.variables.send("stealing_creation_lobby_team_size")
                    player.variables.send("stealing_creation_lobby_enemy_size")
                    player.variables.send("stealing_creation_lobby_countdown")
                }
            }
        }

        /**
         * Asks for enough bots to fill both teams
         */
        private fun topUp() {
            val waiting = waiting("blue").size + waiting("red").size
            val arriving = get<BotManager>().bots.count { it.allocation == allocation && StealingCreation.controller(it.player) == null && it.player !in waiting("blue") && it.player !in waiting("red") }
            // Bots already waiting or playing count towards the limit as much as those on their way
            val bots = get<BotManager>().bots.count { it.allocation == allocation }
            val requested = BotCommands.requested(allocation)
            val needed = (fill - waiting - arriving - requested).coerceAtMost(limit - bots - requested)
            BotCommands.request(allocation, needed)
        }

        /**
         * Whether [bot] isn't needed for another game, as the settings now ask for fewer bots or ones of another difficulty
         */
        fun surplus(bot: Bot) = get<BotManager>().bots.filter { it.allocation == allocation }.indexOf(bot) !in 0 until limit

        // Teams can be filled past the size a game needs to start
        private val fill: Int
            get() = Settings["stealingCreation.botTeamSize", 16] * 2

        private val limit: Int
            get() = Settings["bots.minigame.stealing_creation.max", fill]

        /**
         * Hard games are filled with higher level bots
         */
        private val allocation: String
            get() = if (Settings["stealingCreation.botDifficulty", "normal"] == "hard") "stealing_creation_hard" else "stealing_creation"

        // Bots make up the numbers, they don't play a game on their own
        private fun enoughPlayers() = waiting("blue").size >= minimum && waiting("red").size >= minimum && attended()

        private fun attended() = (waiting("blue") + waiting("red")).any { !it.isBot }

        // Client cycles of 20ms, as recorded
        private const val CLIMB = 90
        private const val FENCE_X = 3131
        private const val FENCE_TRIES = 20

        private val minimum: Int
            get() = Settings["stealingCreation.minTeamSize", 5].coerceAtLeast(1)

        private val skillingSkills = listOf(
            Skill.Woodcutting,
            Skill.Mining,
            Skill.Fishing,
            Skill.Hunter,
            Skill.Cooking,
            Skill.Herblore,
            Skill.Crafting,
            Skill.Smithing,
            Skill.Fletching,
            Skill.Runecrafting,
            Skill.Construction,
        )

        fun waiting(team: String): MutableList<Player> = headMystic().getOrPut("stealing_creation_${team}_waiting") { mutableListOf() }

        private val HEAD_MYSTIC = Tile(3134, 3633)

        fun headMystic(): NPC = NPCs.findBySpawn(HEAD_MYSTIC, "head_mystic")
    }
}

package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.isBot
import content.minigame.barbarian_assault.AssaultRecruitment
import content.minigame.barbarian_assault.AssaultTeam
import content.minigame.barbarian_assault.PenanceWave
import content.minigame.barbarian_assault.assaultTeam
import content.minigame.barbarian_assault.penanceWave
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.network.client.instruction.InteractInterface
import world.gregs.voidps.network.client.instruction.InteractObject
import world.gregs.voidps.network.client.instruction.Walk
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Stands around beneath the Barbarian Outpost until a real player's team is short of people, then makes up the numbers for
 * as long as they keep playing. How each role is played is in [BotAssaultWave].
 *
 * Bots go to whoever is waiting in the quick start room, and to the room of anyone with a recruitment scroll and spaces left
 * where they have to be asked to join like anybody else.
 */
data object BotBarbarianAssault : BotAction {

    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        val player = bot.player
        if (player.dead || player.delayed) {
            return BehaviourState.Running
        }
        if (player.dialogue != null) {
            // New accounts are welcomed to Lumbridge, which holds up everything else
            player.closeDialogue()
        }
        val wave = player.penanceWave
        if (wave != null) {
            BotAssaultWave(player, wave, world).play()
            return BehaviourState.Running
        }
        val offer: AssaultTeam? = player["barbarian_assault_offer"]
        if (offer != null) {
            answer(player, offer, world)
            return BehaviourState.Running
        }
        if (player.mode !is EmptyMode || GameLoop.tick % THINK_TICKS != 0) {
            return BehaviourState.Running
        }
        val team = player.assaultTeam
        if (team != null) {
            if (team.members.all { it.isBot }) {
                // Nobody left to stand in for
                pass(player, room(player) ?: return BehaviourState.Running, world)
            }
            return BehaviourState.Running
        }
        // Back to what they came in after shooting for a team
        outfit.update(bot, world, frame)
        // Bots never hold a team back, whoever has got the least far decides which wave is played
        player["barbarian_assault_wave"] = PenanceWave.QUEEN_WAVE
        for (role in AssaultTeam.ROLES) {
            player["barbarian_assault_${role}_level"] = MAX_LEVEL
        }
        val post = post(player)
        val room = room(player)
        when {
            room != null && room != post -> pass(player, room, world)
            post != null && room == null -> pass(player, post, world)
            // Out of the doorway
            room != null && player.tile == door(room) -> stroll(player, area(room), world)
            room == null && random.nextInt(STROLL_CHANCE) == 0 -> stroll(player, "barbarian_assault_corridor", world)
        }
        return BehaviourState.Running
    }

    /**
     * Picks what the team is missing, or to share the leader's role when nothing is
     */
    private fun answer(player: Player, team: AssaultTeam, world: BotWorld) {
        if (!player.hasOpen("barbarian_assault_recruit") || team.recruitAccepted) {
            return
        }
        if (team.recruitRole != null) {
            click(world, player, "barbarian_assault_recruit", "accept", "Accept")
            return
        }
        val role = team.missing.firstOrNull() ?: team.roles[team.leader] ?: return
        click(world, player, "barbarian_assault_recruit", role, role.replaceFirstChar { it.uppercase() })
    }

    /**
     * The room this bot is needed in. Each one keeps to theirs until enough real players have turned up.
     */
    private fun post(player: Player): String? {
        val current: String? = player["barbarian_assault_bot_post"]
        val needed = needed()
        val taken = Players.filter { it != player && it.isBot && it.assaultTeam == null }.groupingBy { it["barbarian_assault_bot_post", ""] }.eachCount()
        val post = needed.keys.sortedByDescending { it == current }.firstOrNull { (taken[it] ?: 0) < needed.getValue(it) }
        if (post == null) {
            player.clear("barbarian_assault_bot_post")
        } else {
            player["barbarian_assault_bot_post"] = post
        }
        return post
    }

    /**
     * How many bots each room with real players in could do with
     */
    private fun needed(): Map<String, Int> {
        val needed = mutableMapOf<String, Int>()
        val waiting = Players.filter { !it.isBot && it.contains("quick_start_role") }
        if (waiting.any { GameLoop.tick - it["quick_start_entered", GameLoop.tick] >= PATIENCE_TICKS }) {
            needed["quick_start"] = AssaultTeam.size - waiting.size
        }
        for (leader in Players.filter { !it.isBot && it.assaultTeam?.leader == it }) {
            val team = leader.assaultTeam ?: continue
            if (team.wave == null && !team.full) {
                needed.merge(team.room.toString(), AssaultTeam.size - team.members.size, Int::plus)
            }
        }
        return needed
    }

    private fun room(player: Player): String? = when {
        player.tile in Areas["barbarian_assault_quick_start_room"] -> "quick_start"
        else -> AssaultRecruitment.room(player)?.toString()
    }

    private fun area(room: String) = if (room == "quick_start") "barbarian_assault_quick_start_room" else "barbarian_assault_room_$room"

    private fun door(room: String) = if (room == "quick_start") quickStartDoor else Rows.get("barbarian_assault_rooms.room_$room").tile("inside")

    private fun stroll(player: Player, area: String, world: BotWorld) {
        val tile = Areas[area].random()
        world.execute(player, Walk(tile.x, tile.y))
    }

    private fun pass(player: Player, room: String, world: BotWorld) {
        operate(world, player, GameObjects.findOrNull(door(room), "barbarian_assault_door_$room") ?: return, "Pass")
    }

    fun operate(world: BotWorld, player: Player, target: GameObject, option: String): Boolean {
        val index = target.def(player).options?.indexOf(option) ?: return false
        return index != -1 && world.execute(player, InteractObject(target.intId, target.x, target.y, index + 1))
    }

    fun click(world: BotWorld, player: Player, id: String, component: String, option: String): Boolean {
        val definition = InterfaceDefinitions.getComponent(id, component) ?: return false
        val options: Array<String?>? = definition.options ?: definition.getOrNull("options")
        val index = options?.indexOf(option) ?: 0
        if (index == -1) {
            return false
        }
        return world.execute(player, InteractInterface(InterfaceDefinitions.get(id).id, InterfaceDefinitions.getComponentId(id, component) ?: return false, -1, -1, index))
    }

    private val outfit = BotEquipLoadout()
    private val quickStartDoor = Tile(2605, 5276)
    private const val MAX_LEVEL = 5
    private const val THINK_TICKS = 5
    private const val PATIENCE_TICKS = 25 // Other players get a chance to join first
    private const val STROLL_CHANCE = 30
}

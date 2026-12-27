package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.isBot
import content.minigame.barbarian_assault.AssaultBots
import content.minigame.barbarian_assault.AssaultBots.Companion.QUICK_START
import content.minigame.barbarian_assault.AssaultRecruitment
import content.minigame.barbarian_assault.AssaultTeam
import content.minigame.barbarian_assault.PenanceWave
import content.minigame.barbarian_assault.assaultTeam
import content.minigame.barbarian_assault.penanceWave
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.AccountManager
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.network.client.instruction.InteractInterface
import world.gregs.voidps.network.client.instruction.InteractObject

/**
 * Appears in the room a real player's team is short of people in, makes up the numbers for as long as they keep playing and
 * then logs out, see [AssaultBots] for when they're asked for. How each role is played is in [BotAssaultWave].
 *
 * In the quick start room they take any role. Everywhere else they have to be asked to join with a recruitment scroll like
 * anybody else.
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
        val team = player.assaultTeam
        if (team != null) {
            if (team.members.all { it.isBot }) {
                // Nobody left to stand in for
                AssaultRecruitment.leave(player)
            }
            return BehaviourState.Running
        }
        // Bots never hold a team back, whoever has got the least far decides which wave is played
        player["barbarian_assault_wave"] = PenanceWave.QUEEN_WAVE
        for (role in AssaultTeam.ROLES) {
            player["barbarian_assault_${role}_level"] = MAX_LEVEL
        }
        val post = post(player)
        if (post == null) {
            logout(player)
        } else if (room(player) != post) {
            appear(player, post)
        }
        return BehaviourState.Running
    }

    private fun appear(player: Player, room: String) {
        val tile = Areas[if (room == QUICK_START) "barbarian_assault_quick_start_room" else "barbarian_assault_room_$room"].random(player) ?: return
        if (room == QUICK_START) {
            player["quick_start_role"] = "any"
        }
        player.tele(tile)
    }

    private fun logout(player: Player) {
        if (!player["logged_out", false]) {
            Script.launch {
                get<AccountManager>().logout(player, true)
            }
        }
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
        val needed = AssaultBots.needed()
        val taken = Players.filter { it != player && it.isBot && it.assaultTeam == null }.groupingBy { it["barbarian_assault_bot_post", ""] }.eachCount()
        val post = needed.keys.sortedByDescending { it == current }.firstOrNull { (taken[it] ?: 0) < needed.getValue(it) }
        if (post == null) {
            player.clear("barbarian_assault_bot_post")
        } else {
            player["barbarian_assault_bot_post"] = post
        }
        return post
    }

    private fun room(player: Player): String? = when {
        player.tile in Areas["barbarian_assault_quick_start_room"] -> QUICK_START
        else -> AssaultRecruitment.room(player)?.toString()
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

    private const val MAX_LEVEL = 5
}

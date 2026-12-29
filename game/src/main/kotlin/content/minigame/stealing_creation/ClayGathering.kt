package content.minigame.stealing_creation

import content.minigame.stealing_creation.StealingCreation.Companion.PLOTS
import content.minigame.stealing_creation.StealingCreation.Companion.START_CLAY
import content.minigame.stealing_creation.StealingCreation.Companion.controller
import content.minigame.stealing_creation.StealingCreation.Companion.plot
import content.minigame.stealing_creation.StealingCreation.Companion.plotType
import content.minigame.stealing_creation.StealingCreation.Companion.resourceClass
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.success
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.suspend.awaitDialogues
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * Collecting sacred clay from the rocks, trees, pools and swarms around the arena, and class 1 fragments by hand.
 * A source needs (class - 1) * 20 in its skill and is very slow to gather from with a tool two or more classes lower.
 * https://runescape.wiki/w/Stealing_Creation/Guide?oldid=4623181
 */
class ClayGathering : Script {

    init {
        objectOperate("Collect", "stealing_creation_*") { (target) ->
            gather(target)
        }
    }

    private suspend fun Player.gather(target: GameObject) {
        val npc = controller(this) ?: return
        val index = plot(npc, target.tile)
        if (index == -1) {
            return
        }
        val type = plotType(npc, index)
        val clay = resourceClass(type)
        if (clay == 0) {
            return
        }
        val resource = if (clay == 1) "fragments" else type.substringBeforeLast('_')
        if (StealingCreationTutorial.refuses(this, resource)) {
            return
        }
        val row = Rows.get("stealing_creation_resources.$resource")
        val skill = row.skill("skill")
        if (!has(skill, level(clay))) {
            message("You need at least level ${level(clay)} ${skill.name} to collect that clay.")
            return
        }
        val tool = bestTool(row.string("tool"), skill)
        val anim = if (tool == 0) "stealing_creation_gather" else "${row.string("tool")}_class_${tool}_${row.string("anim")}"
        // The client trails the server by part of a tile after a run and this animation holds the player still where they are seen
        arriveDelay()
        // Where that wait hasn't covered the player's last step, the first swing is shown late enough for the client to arrive
        var catchUp: Int? = if (steps.last >= GameLoop.tick) CATCH_UP else null
        // Walking off drops this without reaching the end, so the animation is ended by the first step instead
        start("stealing_creation_held", -1)
        while (awaitDialogues()) {
            // The game can end mid-swing, or the player be moved away without choosing to walk
            if (controller(this) != npc || tile.distanceTo(target.tile) > REACH) {
                break
            }
            if (remaining(npc, index) <= 0) {
                message("There is no clay left here.") // TODO proper message
                break
            }
            if (inventory.isFull()) {
                message("You don't have any room in your inventory for the sacred clay.")
                break
            }
            face(target)
            anim(anim, delay = catchUp)
            catchUp = null
            pause(if (npc["stealing_creation_tutorial", false]) TUTORIAL_GATHER_DELAY else GATHER_DELAY)
            if (controller(this) != npc) {
                break
            }
            if (!success(levels.get(skill), chance(clay, tool))) {
                continue
            }
            if (!inventory.add("sacred_clay_class_$clay")) {
                break
            }
            inc("stealing_creation_gathered", POINTS_PER_CLASS * clay)
            deplete(npc, index, resource, clay)
            if (remaining(npc, index) <= 0) {
                message("You take the last of the clay at this location.")
                break
            }
        }
        stop("stealing_creation_held")
        clearAnim()
    }

    /**
     * Highest class tool for [skill] carried or wielded that the player has the level to use, 0 if none
     */
    private fun Player.bestTool(tool: String, skill: Skill): Int {
        if (tool.isEmpty()) {
            return 0
        }
        val weapon = equipped(EquipSlot.Weapon).id
        return (5 downTo 1).firstOrNull { tier ->
            val id = "${tool}_class_$tier"
            (weapon == id || inventory.contains(id)) && levels.get(skill) >= level(tier)
        } ?: 0
    }

    /**
     * Success chance per attempt, one attempt every [GATHER_DELAY] ticks.
     * Calibrated to clay gathered per minute with a tool of the same class or better (2010 guide statistics), out of 33 attempts:
     * class 2-3 at 99: all of them, class 4 at 99: 32, class 5 at 99: 26 and at 80: 22.
     * https://www.youtube.com/watch?v=1mlpFOF2Fqk&t=3047
     *
     * How much slower a lesser tool is comes from a recorded game, all at level 99: a class 4 harpoon took class 5 clay on
     * 16 of 86 attempts, a class 1 pickaxe class 3 on 15 of 103, a class 1 net class 4 on 2 of 46 and bare hands class 5 on 1 of 62.
     */
    private fun chance(clay: Int, tool: Int): IntRange {
        val base = when (clay) {
            // Fragments come away every time
            1 -> return 255..255
            2, 3 -> 58..255
            4 -> 54..247
            else -> 39..199
        }
        val slower = when (clay - tool) {
            in Int.MIN_VALUE..0 -> 1
            1 -> 4
            2 -> 7
            3 -> 20
            4 -> 35
            else -> 50
        }
        return base.first / slower..base.last / slower
    }

    private fun remaining(npc: NPC, index: Int) = npc.get<IntArray>("stealing_creation_clay")!![index]

    /**
     * Takes some clay from a source, showing it half-empty then empty, and ends the game soon after the last one runs out
     */
    private fun deplete(npc: NPC, index: Int, resource: String, clay: Int) {
        val amounts = npc.get<IntArray>("stealing_creation_clay")!!
        if (amounts[index] <= 0) {
            return
        }
        amounts[index]--
        val left = amounts[index]
        val id = when {
            left == 0 && resource == "fragments" -> "stealing_creation_fragments_empty"
            left == 0 -> "stealing_creation_${resource}_class_${clay}_empty"
            left <= START_CLAY / 2 && resource != "fragments" -> "stealing_creation_${resource}_class_${clay}_half"
            else -> null
        }
        if (id != null) {
            val origin = StealingCreation.plotTile(npc, index)
            val spot = origin.add(3, 3)
            val obj = GameObjects.at(spot).firstOrNull { it.id.startsWith("stealing_creation_") } ?: return
            if (obj.id != id) {
                GameObjects.replace(obj, id)
            }
        }
        if (left == 0 && (0 until PLOTS).none { resourceClass(plotType(npc, it)) > 0 && amounts[it] > 0 }) {
            StealingCreation.clayExhausted(npc)
        }
    }

    companion object {
        // Every swing in a recorded game, by hand or with a tool, was three ticks after the last
        private const val GATHER_DELAY = 3

        // Fragments came away two ticks apart in a recording of the training game
        private const val TUTORIAL_GATHER_DELAY = 2
        private const val REACH = 2

        // Client cycles of 20ms, a full tick's worth
        private const val CATCH_UP = 30
        private const val POINTS_PER_CLASS = 15

        private fun level(clay: Int) = (clay - 1) * 20
    }
}

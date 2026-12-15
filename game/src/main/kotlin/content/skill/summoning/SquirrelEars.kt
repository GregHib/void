package content.skill.summoning

import content.entity.gfx.areaGfx
import content.skill.summoning.pet.pet
import content.skill.summoning.pet.talkToPetTranscript
import org.rsmod.game.pathfinder.PathFinder
import org.rsmod.game.pathfinder.StepValidator
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.map.collision.CollisionStrategyProvider
import world.gregs.voidps.engine.map.collision.canFit
import world.gregs.voidps.engine.map.spiral
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

val Player.squirrelMinions: List<NPC>
    get() = listOf("squirrel_minion_charlie_index", "squirrel_minion_fluffy_index")
        .mapNotNull { NPCs.indexed(get(it, -1)) }
        .filter {
            (it.id == "charlie_the_squirrel_pet_easter_2010" || it.id == "fluffy_pet_easter_2010") &&
                it.ownerIndex == index
        }

fun Player.hasSquirrelMinions(): Boolean = squirrelMinions.isNotEmpty()

class SquirrelEars : Script {

    private companion object {
        const val SQUIRREL_LIFETIME_MINUTES = 3
        const val SQUIRREL_COOLDOWN_MINUTES = 30
        const val SQUIRREL_OVERHEAD_MIN_SECONDS = 30
        const val SQUIRREL_OVERHEAD_MAX_SECONDS = 60
        const val SQUIRREL_SPAWN_MIN_DISTANCE = 6
        const val SQUIRREL_SPAWN_MAX_DISTANCE = 8
    }

    private fun Player.squirrelMinion(target: NPC): Boolean = (target.id == "charlie_the_squirrel_pet_easter_2010" || target.id == "fluffy_pet_easter_2010") &&
        target.ownerIndex == index

    private fun Player.clearSquirrelMinionIndexes() {
        clear("squirrel_minion_charlie_index")
        clear("squirrel_minion_fluffy_index")
    }

    private fun Player.removeSquirrelMinions() {
        squirrelMinions.forEach {
            areaGfx("squirrel_minion_dismiss", it.tile)
            NPCs.remove(it)
        }
        clearSquirrelMinionIndexes()
        timers.stop("squirrel_minion_charlie_overhead")
        timers.stop("squirrel_minion_fluffy_overhead")
    }

    private fun Player.summonSquirrelMinions() {
        when {
            hasSquirrelMinions() -> message("You cannot summon your squirrels at this time.")
            hasClock("squirrel_minion_cooldown", epochSeconds()) -> message("You have to wait 30 minutes before summoning your squirrels again.")
            follower != null || pet != null -> message("You already have a follower.")
            else -> {
                val charlieTile = squirrelSpawnTile("charlie_the_squirrel_pet_easter_2010", emptySet()) ?: run {
                    message("You cannot summon your squirrels at this time.")
                    return
                }
                val fluffyTile = squirrelSpawnTile("fluffy_pet_easter_2010", setOf(charlieTile)) ?: run {
                    message("You cannot summon your squirrels at this time.")
                    return
                }
                val charlie = NPCs.add("charlie_the_squirrel_pet_easter_2010", charlieTile)
                val fluffy = NPCs.add("fluffy_pet_easter_2010", fluffyTile)
                charlie.ownerIndex = index
                fluffy.ownerIndex = index
                charlie.mode = Follow(charlie, this)
                fluffy.mode = Follow(fluffy, this)
                set("squirrel_minion_charlie_index", charlie.index)
                set("squirrel_minion_fluffy_index", fluffy.index)
                timers.start("squirrel_minions")
                timers.start("squirrel_minion_charlie_overhead")
                timers.start("squirrel_minion_fluffy_overhead")
            }
        }
    }

    private fun Player.dismissSquirrelMinions() {
        if (!hasSquirrelMinions()) {
            message("This isn't your minion.")
            return
        }
        removeSquirrelMinions()
        timers.stop("squirrel_minions")
        stop("squirrel_minion_cooldown")
    }

    private fun Player.squirrelSpawnTile(id: String, occupied: Set<Tile>): Tile? {
        val definition = NPCDefinitions.getOrNull(id) ?: return null
        val collision = CollisionStrategyProvider.get(definition)
        val steps: StepValidator = get()
        val pathFinder: PathFinder = get()
        val candidates = tile.spiral(SQUIRREL_SPAWN_MAX_DISTANCE)
            .asSequence()
            .filter { candidate -> candidate != tile && candidate !in occupied }
            .filter { candidate -> steps.canFit(candidate, collision, definition.size, 0) }
            .filter { candidate ->
                val route = pathFinder.findPath(tile.level, tile.x, tile.y, candidate.x, candidate.y)
                route.success && !route.alternative
            }
            .toList()
        val preferred = candidates.filter { it.distanceTo(tile) in SQUIRREL_SPAWN_MIN_DISTANCE..SQUIRREL_SPAWN_MAX_DISTANCE }
        return (preferred.ifEmpty { candidates }).randomOrNull(random)
    }

    private fun randomSquirrelOverheadDelay(): Int = TimeUnit.SECONDS.toTicks(random.nextInt(SQUIRREL_OVERHEAD_MAX_SECONDS - SQUIRREL_OVERHEAD_MIN_SECONDS + 1) + SQUIRREL_OVERHEAD_MIN_SECONDS)

    init {
        itemOption("Summon Minion", "squirrel_ears", "worn_equipment") {
            summonSquirrelMinions()
        }

        npcOperate("Dismiss", "charlie_the_squirrel_pet_easter_2010,fluffy_pet_easter_2010") { interact ->
            if (!squirrelMinion(interact.target)) {
                message("This isn't your minion.")
                return@npcOperate
            }
            dismissSquirrelMinions()
        }

        npcOperate("Talk-to", "charlie_the_squirrel_pet_easter_2010,fluffy_pet_easter_2010") { interact ->
            if (!squirrelMinion(interact.target)) {
                talkToPetTranscript(interact.target, "fluffy_easter_2010_other", "rodent_happy")
                return@npcOperate
            }
            if (interact.target.id == "fluffy_pet_easter_2010") {
                talkToPetTranscript(interact.target, "fluffy_easter_2010", "rodent_happy")
            } else {
                talkToPetTranscript(interact.target, "charlie_the_squirrel_pet_easter_2010", "rodent_happy")
            }
        }

        timerStart("squirrel_minions") { TimeUnit.MINUTES.toTicks(SQUIRREL_LIFETIME_MINUTES) }
        timerTick("squirrel_minions") { Timer.CANCEL }
        timerStop("squirrel_minions") { logout ->
            removeSquirrelMinions()
            if (!logout) {
                start("squirrel_minion_cooldown", TimeUnit.MINUTES.toSeconds(SQUIRREL_COOLDOWN_MINUTES.toLong()).toInt(), epochSeconds())
            }
        }

        timerStart("squirrel_minion_charlie_overhead") { randomSquirrelOverheadDelay() }
        timerTick("squirrel_minion_charlie_overhead") {
            val speaker = squirrelMinions.firstOrNull { it.id == "charlie_the_squirrel_pet_easter_2010" } ?: return@timerTick Timer.CANCEL
            val lines = Rows.getOrNull("squirrel_overhead.charlie_easter_2010")?.stringListOrNull("lines")
            if (lines.isNullOrEmpty()) {
                return@timerTick Timer.CANCEL
            }
            speaker.say(lines[random.nextInt(lines.size)])
            randomSquirrelOverheadDelay()
        }

        timerStart("squirrel_minion_fluffy_overhead") { randomSquirrelOverheadDelay() }
        timerTick("squirrel_minion_fluffy_overhead") {
            val speaker = squirrelMinions.firstOrNull { it.id == "fluffy_pet_easter_2010" } ?: return@timerTick Timer.CANCEL
            val lines = Rows.getOrNull("squirrel_overhead.fluffy_easter_2010")?.stringListOrNull("lines")
            if (lines.isNullOrEmpty()) {
                return@timerTick Timer.CANCEL
            }
            speaker.say(lines[random.nextInt(lines.size)])
            randomSquirrelOverheadDelay()
        }

        playerDespawn {
            if (hasSquirrelMinions()) {
                removeSquirrelMinions()
            }
        }
    }
}

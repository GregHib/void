package content.minigame.barbarian_assault

import content.entity.combat.hit.directHit
import content.entity.effect.stunned
import org.rsmod.game.pathfinder.LineValidator
import org.rsmod.game.pathfinder.StepValidator
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.move.Movement
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItem
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.math.sign

/**
 * Runners head south for the lure cave, stopping to eat any bait the Defender has left within reach.
 * They take turns of five ticks looking for bait and wandering https://oldschool.runescape.wiki/w/Penance_Runner#Mechanics,
 * exactly when and where to was worked out in https://solar754.github.io/BaSim
 */
class PenanceRunners : Script {
    init {
        itemOption("Drop", "crackers,tofu,worms") { (item, slot) ->
            val wave = penanceWave ?: return@itemOption
            if (wave.role(this) != "defender" || !inventory.remove(slot, item.id)) {
                return@itemOption
            }
            // "Whether a bait is considered right or wrong is determined when the bait is dropped"
            // https://runescape.wiki/w/Barbarian_Assault/Gameplay?oldid=5062610#Defender
            val food = FloorItems.add(tile, item.id)
            wave.bait.add(PenanceWave.Bait(food, item.id == wave.calls["defender"]))
        }

        takeable("crackers,tofu,worms") { item, _ ->
            val wave = penanceWave ?: return@takeable null
            if (wave.role(this) != "defender") {
                message("Only the Defender can pick that up.") // TODO proper message
                return@takeable null
            }
            item.id
        }

        taken("crackers,tofu,worms") { item ->
            penanceWave?.bait?.removeIf { it.item === item }
        }
    }

    companion object {
        private const val EXIT_Y = 14
        private const val WALK = 5
        private const val LEAVE_TICKS = 3
        private const val ROAM = 60

        /**
         * 8x8 zones around a runner in the order it looks in them, the most recently dropped bait in each comes first
         */
        private val ZONES = listOf(1 to 1, 1 to 0, 1 to -1, 0 to 1, 0 to 0, 0 to -1, -1 to 1, -1 to 0, -1 to -1)

        /**
         * The ticks of a turn on which bait is looked for, which come around every third turn
         */
        private val HUNTS = listOf(listOf(3), listOf(1, 4), listOf(2, 5))

        fun isBait(id: String) = id == "crackers" || id == "tofu" || id == "worms"

        fun tick(wave: PenanceWave, lineOfSight: LineValidator) {
            val eaten = mutableSetOf<PenanceWave.Bait>()
            val sprung = mutableMapOf<Tile, Int>()
            for (runner in wave.alive("runner")) {
                if (runner.stunned) {
                    continue
                }
                if (runner.contains("penance_leaving")) {
                    leave(runner, wave)
                    continue
                }
                if (runner.contains("penance_trapped")) {
                    die(runner, wave, sprung)
                    continue
                }
                val bait = move(runner, wave, lineOfSight) ?: continue
                // Everything which gets to a piece of bait at once has some: "It is possible for multiple runners to be killed
                // in one go" https://runescape.wiki/w/Penance_runner?oldid=4925928
                eaten.add(bait)
                eat(runner, wave, bait)
            }
            for (bait in eaten) {
                wave.bait.remove(bait)
                FloorItems.remove(bait.item)
            }
            for ((trap, runners) in sprung) {
                RunnerTraps.spring(wave, trap, runners)
            }
        }

        /**
         * @return bait which the runner has reached
         */
        private fun move(runner: NPC, wave: PenanceWave, lineOfSight: LineValidator): PenanceWave.Bait? {
            val age = runner.inc("penance_age")
            val phase = age % (WALK * 2)
            val local = wave.local(runner.tile)
            if (phase % WALK == 0 && local.y <= EXIT_Y) {
                // https://oldschool.runescape.wiki/w/Transcript:Penance_Runner
                runner.say("Raaa!")
                runner["penance_leaving"] = LEAVE_TICKS
                wave.escaped++
                return null
            }
            val retreating = age < runner["penance_retreat", 0]
            if (phase == 0 && !retreating) {
                runner["penance_hunt"] = runner["penance_hunt", 0] % HUNTS.size + 1
            }
            var target: PenanceWave.Bait? = runner["penance_bait"]
            if (target == null && phase in (HUNTS.getOrNull(runner["penance_hunt", 0] - 1) ?: emptyList())) {
                target = search(runner, wave, lineOfSight)
                if (target != null) {
                    runner["penance_bait"] = target
                    runner["penance_destination"] = target.item.tile
                    runner["penance_hunt"] = 0
                }
            }
            if (target != null && target !in wave.bait) {
                // Pauses before going on to where it used to be
                runner.clear("penance_bait")
                return null
            }
            if (target != null && runner.tile == target.item.tile) {
                runner.clear("penance_bait")
                return target
            }
            if (target == null && !retreating) {
                when (phase) {
                    0 -> runner["penance_destination"] = runner.tile
                    WALK -> runner["penance_destination"] = wander(wave, local)
                }
            }
            step(runner, runner["penance_destination"] ?: return null)
            return null
        }

        /**
         * South four times out of six, otherwise east or west, and along the southern wall towards the cave
         */
        private fun wander(wave: PenanceWave, local: Tile): Tile {
            val x = local.x
            val y = local.y
            val offset = when {
                x <= 27 && (y == 16 || y == 17) -> Tile(30, 16)
                x == 25 && y == 15 -> Tile(26, 16)
                x in 28..32 && y <= 16 -> Tile(30, EXIT_Y)
                x > 32 && (y == 15 || y == 16) -> Tile(31, 16)
                else -> when (random.nextInt(6)) {
                    4 -> Tile((x - WALK).coerceAtLeast(14), y)
                    5 -> Tile((x + WALK).coerceAtMost(if (wave.queenWave) 44 else 45), y)
                    else -> Tile(x, y - WALK)
                }
            }
            return wave.tile(offset)
        }

        private fun leave(runner: NPC, wave: PenanceWave) {
            if (runner.dec("penance_leaving") > 0) {
                return
            }
            wave.penance.remove(runner)
            NPCs.remove(runner)
        }

        private fun eat(runner: NPC, wave: PenanceWave, bait: PenanceWave.Bait) {
            if (bait.good) {
                runner.say("Chomp, chomp.")
                val trap = wave.traps.entries.firstOrNull { (tile, charges) -> charges > 0 && tile.within(runner.tile, 1) } ?: return
                runner["penance_trapped"] = trap.key
                return
            }
            runner.say("Blughhhh.")
            // Starts its turn over, and doesn't look for bait again until it has next wandered
            val phase = runner["penance_age", 0] % (WALK * 2)
            if (phase >= WALK) {
                runner.dec("penance_age", WALK)
            }
            val turn = runner["penance_age", 0] - phase % WALK
            runner["penance_retreat"] = turn + WALK * 3
            // "Will walk a considerable distance North" https://runescape.wiki/w/Barbarian_Assault/Gameplay?oldid=5062610#Defender
            runner["penance_destination"] = wave.tile(Tile(wave.local(runner.tile).x, if (wave.queenWave) 30 else 38))
        }

        /**
         * A tick after its last meal https://youtu.be/6r_1oR4SFFY?t=60
         */
        private fun die(runner: NPC, wave: PenanceWave, sprung: MutableMap<Tile, Int>) {
            val trap: Tile = runner.remove("penance_trapped") ?: return
            sprung.merge(trap, 1, Int::plus)
            runner.say("Urghhh!")
            runner.directHit(wave.players("defender").firstOrNull() ?: runner, runner.levels.get(Skill.Constitution))
        }

        private fun search(runner: NPC, wave: PenanceWave, lineOfSight: LineValidator): PenanceWave.Bait? {
            val level = wave.players("defender").maxOfOrNull { it.assaultLevel("defender") } ?: 1
            val seen = wave.bait.filter { visible(lineOfSight, it.item, runner) }
            if (seen.none { it.item.tile.within(runner.tile, REACH[level - 1]) }) {
                return null
            }
            // Any food in reach sets it looking, but the one it picks can be further off
            for ((x, y) in ZONES) {
                val zone = runner.tile.zone.add(x, y)
                return seen.lastOrNull { it.item.tile.zone == zone } ?: continue
            }
            return null
        }

        private fun visible(lineOfSight: LineValidator, food: FloorItem, runner: NPC) = lineOfSight.hasLineOfSight(
            srcX = food.tile.x,
            srcZ = food.tile.y,
            level = food.tile.level,
            srcSize = 1,
            destX = runner.tile.x,
            destZ = runner.tile.y,
            destWidth = 1,
            destHeight = 1,
        )

        /**
         * Penance walk through each other but not through players: "You can stand in front of the lure cave to block runners"
         * https://runescape.wiki/w/Barbarian_Assault?oldid=5093215
         */
        fun step(npc: NPC, destination: Tile): Boolean {
            val dx = (destination.x - npc.tile.x).sign
            val dy = (destination.y - npc.tile.y).sign
            val (x, y) = when {
                dx == 0 && dy == 0 -> return false
                canStep(npc, dx, dy) -> dx to dy
                dx != 0 && dy != 0 && canStep(npc, dx, 0) -> dx to 0
                dx != 0 && dy != 0 && canStep(npc, 0, dy) -> 0 to dy
                else -> return false
            }
            if (npc.mode == EmptyMode || npc.mode !is Movement) {
                npc.mode = Movement(npc)
            }
            npc.steps.queueStep(npc.tile.add(x, y), noCollision = true)
            return true
        }

        /**
         * "For any game tick where a healer isn't targeting anything, there is a 1/8 chance that it picks an end tile to move to in
         * a 60 tile radius around the healer spawn. This extends outside of the map"
         * https://docs.google.com/document/d/1g4QEFpU8VSQsRaXT-1hQePnj7gCUAelnacYxWmsV2tg
         */
        fun roam(npc: NPC) {
            if (random.nextInt(8) == 0) {
                val spawn: Tile = npc["spawn_tile"] ?: return
                npc["penance_destination"] = spawn.add(random.nextInt(-ROAM, ROAM + 1), random.nextInt(-ROAM, ROAM + 1))
            }
            step(npc, npc["penance_destination"] ?: return)
        }

        private fun canStep(npc: NPC, x: Int, y: Int) = get<StepValidator>().canTravel(
            x = npc.tile.x,
            z = npc.tile.y,
            level = npc.tile.level,
            size = 1,
            offsetX = x,
            offsetZ = y,
            extraFlag = CollisionFlag.BLOCK_PLAYERS,
            collision = npc.collision,
        )

        // https://runescape.wiki/w/Rewards_(Barbarian_Assault)?oldid=5043915#Level_Upgrade
        private val REACH = intArrayOf(4, 5, 6, 8, 10)
    }
}

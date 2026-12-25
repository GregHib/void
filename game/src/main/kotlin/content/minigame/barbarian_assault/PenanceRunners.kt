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
 * They take turns of five ticks wandering and looking for bait https://oldschool.runescape.wiki/w/Penance_Runner#Mechanics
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
        private const val RETREAT_Y = 38
        private const val WALK = 5
        private val EXIT = 29..32
        private val COLUMNS = 14..45

        /**
         * 8x8 zones around a runner in the order it looks in them, the most recently dropped bait in each comes first
         */
        private val ZONES = listOf(1 to 1, 1 to 0, 1 to -1, 0 to 1, 0 to 0, 0 to -1, -1 to 1, -1 to 0, -1 to -1)

        fun isBait(id: String) = id == "crackers" || id == "tofu" || id == "worms"

        fun tick(wave: PenanceWave, lineOfSight: LineValidator) {
            val eaten = mutableSetOf<PenanceWave.Bait>()
            val sprung = mutableMapOf<Tile, Int>()
            for (runner in wave.alive("runner")) {
                if (runner.stunned) {
                    continue
                }
                val bait = move(runner, wave, lineOfSight) ?: continue
                // Everything which gets to a piece of bait at once has some: "It is possible for multiple runners to be killed
                // in one go" https://runescape.wiki/w/Penance_runner?oldid=4925928
                eaten.add(bait)
                eat(runner, wave, bait, sprung)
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
            val hunting = phase < WALK
            val local = wave.local(runner.tile)
            if (age % WALK == 0 && local.y <= EXIT_Y) {
                escape(runner, wave)
                return null
            }
            val target: PenanceWave.Bait? = runner["penance_bait"]
            if (target != null) {
                if (target !in wave.bait) {
                    runner.clear("penance_bait")
                } else if (runner.tile == target.item.tile) {
                    runner.clear("penance_bait")
                    return target
                } else {
                    step(runner, target.item.tile)
                    return null
                }
            }
            val sick = age < runner["penance_sick", 0]
            // Looking for bait runs on a timer of its own, out of time with the five ticks
            if (hunting && !sick && age % 3 == 0) {
                val found = search(runner, wave, lineOfSight)
                if (found != null) {
                    runner["penance_bait"] = found
                    if (found.item.tile == runner.tile) {
                        runner.clear("penance_bait")
                        return found
                    }
                    step(runner, found.item.tile)
                    return null
                }
            }
            if (phase == WALK && age >= runner["penance_retreat", 0]) {
                runner["penance_destination"] = wander(runner, wave, local)
            }
            step(runner, runner["penance_destination"] ?: return null)
            return null
        }

        /**
         * South four times out of six, otherwise east or west, and along the southern wall towards the cave
         */
        private fun wander(runner: NPC, wave: PenanceWave, local: Tile): Tile {
            val south = canStep(runner, 0, -1)
            val offset = when {
                local.y <= EXIT_Y + 3 && local.x in EXIT -> Tile(local.x, EXIT_Y)
                local.y <= EXIT_Y + 3 || !south && local.y < EXIT_Y + 8 -> {
                    val exit = if (local.x < EXIT.first) EXIT.first else EXIT.last
                    Tile(local.x + (exit - local.x).coerceIn(-WALK, WALK), local.y)
                }
                else -> when (random.nextInt(6)) {
                    4 -> Tile((local.x - WALK).coerceIn(COLUMNS), local.y)
                    5 -> Tile((local.x + WALK).coerceIn(COLUMNS), local.y)
                    else -> Tile(local.x, (local.y - WALK).coerceAtLeast(EXIT_Y))
                }
            }
            return wave.tile(offset)
        }

        private fun escape(runner: NPC, wave: PenanceWave) {
            // https://oldschool.runescape.wiki/w/Transcript:Penance_Runner
            runner.say("Raaa!")
            wave.escaped++
            wave.penance.remove(runner)
            runner["penance_escaped"] = true
            NPCs.remove(runner)
        }

        private fun eat(runner: NPC, wave: PenanceWave, bait: PenanceWave.Bait, sprung: MutableMap<Tile, Int>) {
            val age: Int = runner["penance_age", 0]
            if (!bait.good) {
                runner.say("Blughhhh.")
                val local = wave.local(runner.tile)
                runner["penance_destination"] = wave.tile(Tile(local.x, RETREAT_Y))
                // "They automatically run 5 squares back north" https://runescape.wiki/w/Barbarian_Assault/Strategies?oldid=5086565#Defender
                runner["penance_retreat"] = age + WALK
                // "The following hunting state is skipped, meaning the runner will always walk in a random direction"
                val walk = age - age % (WALK * 2) + if (age % (WALK * 2) < WALK) WALK else WALK * 3
                runner["penance_sick"] = walk + WALK * 2
                return
            }
            runner.say("Chomp, chomp.")
            runner["penance_destination"] = runner.tile
            val trap = wave.traps.entries.firstOrNull { (tile, charges) -> charges > 0 && tile.within(runner.tile, 1) }?.key ?: return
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

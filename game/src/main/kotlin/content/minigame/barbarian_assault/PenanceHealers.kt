package content.minigame.barbarian_assault

import content.entity.combat.hit.directHit
import content.entity.effect.stunned
import content.entity.effect.toxin.poison
import org.rsmod.game.pathfinder.LineValidator
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.mode.move.hasLineOfSight
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.random

/**
 * Healers go between poisoning players and healing runners, and die from poisoned food
 * https://runescape.wiki/w/Penance_healer?oldid=5062309
 */
class PenanceHealers : Script {
    init {
        itemOnNPCOperate("poisoned_tofu,poisoned_worms,poisoned_meat", "penance_healer_wave_*") { (target, item, slot) ->
            val wave = penanceWave ?: return@itemOnNPCOperate
            if (wave.role(this) != "healer") {
                message("Nothing interesting happens.")
                return@itemOnNPCOperate
            }
            if (target.dead || target.stunned || !inventory.remove(slot, item.id)) {
                return@itemOnNPCOperate
            }
            anim("take")
            if (item.id != wave.calls["healer"]) {
                wave.score(this, "wrong_poison")
                // https://youtu.be/sUtUvVA_Ugw?t=198
                message("<red>That's the wrong type of poisoned food to use! Penalty!")
                return@itemOnNPCOperate
            }
            poison(target, this, POISON)
        }

        itemOnNPCOperate("poisoned_tofu,poisoned_worms,poisoned_meat", "penance_runner_wave_*,penance_fighter_wave_*,penance_ranger_wave_*") {
            message("You can only use poison packs on the Penance Healers.") // https://youtu.be/sUtUvVA_Ugw?t=192
        }
    }

    companion object {
        // "Each correct piece of food causes 48 damage to the Penance healer, and resets its poison damage to 48"
        private const val POISON = 48
        private const val POISON_TICKS = 5 // "Unlike other monsters, Penance Healers tick poison damage every 3 seconds" https://oldschool.runescape.wiki/w/Penance_Healer
        private const val PLAYER_POISON = 28

        // https://docs.google.com/document/d/1g4QEFpU8VSQsRaXT-1hQePnj7gCUAelnacYxWmsV2tg "Healer Aggro"
        private const val PLAYER_SIGHT = 15
        private const val RUNNER_SIGHT = 5
        private const val PLAYER_REST = 5
        private const val RUNNER_REST = 3
        private val SIDES = listOf(0 to 1, 0 to -1, 1 to 0, -1 to 0)

        /**
         * Only the latest poison counts: "using green eggs on penance healers will replace the healer's poison with a weaker
         * poison" https://runescape.wiki/w/Barbarian_Assault?oldid=5093215
         */
        fun poison(target: NPC, source: Player, damage: Int) {
            target.directHit(source, damage, "poison")
            target["penance_poison"] = damage
            target["penance_poison_source"] = source
            val wave = target.penanceWave ?: return
            if (target["penance_poison_due", 0] <= wave.ticks) {
                target["penance_poison_due"] = wave.ticks + POISON_TICKS
            }
        }

        fun tick(wave: PenanceWave, lineOfSight: LineValidator) {
            for (npc in wave.penance.toList()) {
                if (!npc.dead && !npc.stunned) {
                    poisoned(npc, wave)
                }
            }
            for (healer in wave.alive("healer")) {
                if (!healer.stunned) {
                    move(healer, wave, lineOfSight)
                }
            }
        }

        /**
         * Weakens by two each time and wears off below twelve, as poison does everywhere else
         */
        private fun poisoned(npc: NPC, wave: PenanceWave) {
            val poison = npc["penance_poison", 0]
            if (poison <= 0 || wave.ticks < npc["penance_poison_due", 0]) {
                return
            }
            if (poison - 2 <= 10) {
                npc.clear("penance_poison")
                return
            }
            npc["penance_poison"] = poison - 2
            npc["penance_poison_due"] = wave.ticks + POISON_TICKS
            npc.directHit(npc["penance_poison_source", npc as Character], poison - 2, "poison")
        }

        /**
         * "It will continue to alternate between targeting players and Runners"
         * https://oldschool.runescape.wiki/w/Penance_Healer
         */
        private fun move(healer: NPC, wave: PenanceWave, lineOfSight: LineValidator) {
            val target: Character? = healer["penance_target"]
            if (target != null && target.index != -1 && if (target is Player) wave.alive(target) else target in wave.penance) {
                // "A healer will never lose aggro on a player or runner"
                chase(healer, target, wave, lineOfSight)
                return
            }
            healer.clear("penance_target")
            val tagged: Int? = healer["penance_tagged"]
            val rest = wave.ticks - (tagged ?: 0)
            val candidates = when {
                // On spawning, and when whoever it was after is gone
                tagged == null || target != null -> players(healer, wave, lineOfSight)
                // "The healer will random walk for 3 ticks before trying to target a player every tick"
                healer["penance_healed", false] -> if (rest >= RUNNER_REST) players(healer, wave, lineOfSight) else emptyList()
                // "The healer will random walk for 5 ticks before trying to target a runner", then "it will retry every 3 ticks"
                rest >= PLAYER_REST && (rest - PLAYER_REST) % 3 == 0 -> wave.alive("runner").filter { sees(healer, it, RUNNER_SIGHT, lineOfSight) }
                else -> emptyList()
            }
            val next = candidates.randomOrNull(random)
            if (next != null) {
                healer["penance_target"] = next
                chase(healer, next, wave, lineOfSight)
            } else if (tagged != null) {
                PenanceRunners.roam(healer)
            }
        }

        private fun players(healer: NPC, wave: PenanceWave, lineOfSight: LineValidator) = wave.players.filter { wave.alive(it) && sees(healer, it, PLAYER_SIGHT, lineOfSight) }

        private fun sees(healer: NPC, target: Character, distance: Int, lineOfSight: LineValidator) = target.tile.within(healer.tile, distance) && lineOfSight.hasLineOfSight(healer, target)

        /**
         * Goes to whichever side of [target] is nearest
         */
        private fun chase(healer: NPC, target: Character, wave: PenanceWave, lineOfSight: LineValidator) {
            val side = SIDES.map { (x, y) -> target.tile.add(x, y) }.minBy { it.distanceTo(healer.tile) }
            if (healer.tile != side) {
                PenanceRunners.step(healer, side)
                return
            }
            if (!lineOfSight.hasLineOfSight(healer, target)) {
                return
            }
            healer.clear("penance_target")
            healer["penance_tagged"] = wave.ticks
            healer["penance_healed"] = target is NPC
            spray(healer, target)
        }

        private fun spray(healer: NPC, target: Character) {
            healer.face(target)
            if (target is NPC) {
                // "They accomplish by breathing a white cloud onto them"
                healer.gfx("penance_healer_heal")
                areaSound("penance_healer_heal", healer.tile)
                target.levels.clear(Skill.Constitution)
                return
            }
            // "They accomplish by breathing a green cloud of toxic gas. The poison starts at 28 life points"
            healer.gfx("penance_healer_poison")
            areaSound("penance_healer_poison", healer.tile)
            healer.poison(target, PLAYER_POISON)
        }
    }
}

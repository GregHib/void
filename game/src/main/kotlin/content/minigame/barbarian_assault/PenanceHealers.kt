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
        private const val SIGHT = 15 // Guessed
        private const val REST_TICKS = 10 // "It will wander for a short duration of time", guessed
        private const val WANDER = 5 // Guessed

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
         * "It will continue to alternate between targeting players and Runners. If there are no runners, the Penance Healer
         * will cease chasing players and Runners and wander" https://oldschool.runescape.wiki/w/Penance_Healer
         */
        private fun move(healer: NPC, wave: PenanceWave, lineOfSight: LineValidator) {
            val target: Character? = healer["penance_target"]
            if (target != null) {
                if (target.dead || target.index == -1 || target is Player && !wave.alive(target) || target is NPC && target !in wave.penance) {
                    healer.clear("penance_target")
                } else if (healer.tile != target.tile && healer.tile.within(target.tile, 1)) {
                    healer.clear("penance_target")
                    healer["penance_rest"] = wave.ticks + REST_TICKS
                    spray(healer, target)
                } else if (!PenanceRunners.step(healer, target.tile) && random.nextInt(4) == 0) {
                    // Can't get to them, so look for someone else
                    healer.clear("penance_target")
                }
                return
            }
            if (wave.ticks >= healer["penance_rest", 0]) {
                val runners = wave.alive("runner")
                val heals = healer["penance_heals_next", false]
                val candidates: List<Character> = if (heals) {
                    runners
                } else if (runners.isEmpty() && healer["penance_sprayed", false]) {
                    emptyList()
                } else {
                    wave.players.filter { wave.alive(it) }
                }
                val next = candidates.filter { it.tile.within(healer.tile, SIGHT) && lineOfSight.hasLineOfSight(healer, it) }.randomOrNull(random)
                if (next != null) {
                    healer["penance_target"] = next
                    PenanceRunners.step(healer, next.tile)
                    return
                }
                if (heals && runners.isEmpty()) {
                    healer["penance_heals_next"] = false
                }
            }
            if (healer.steps.isEmpty() && random.nextInt(8) == 0) {
                healer["penance_destination"] = healer.tile.toCuboid(WANDER).random()
            }
            PenanceRunners.step(healer, healer["penance_destination"] ?: return)
        }

        private fun spray(healer: NPC, target: Character) {
            healer.face(target)
            healer["penance_sprayed"] = true
            if (target is NPC) {
                healer["penance_heals_next"] = false
                // "They accomplish by breathing a white cloud onto them"
                healer.gfx("penance_healer_heal")
                areaSound("penance_healer_heal", healer.tile)
                target.levels.clear(Skill.Constitution)
                return
            }
            healer["penance_heals_next"] = true
            // "They accomplish by breathing a green cloud of toxic gas. The poison starts at 28 life points"
            healer.gfx("penance_healer_poison")
            areaSound("penance_healer_poison", healer.tile)
            healer.poison(target, PLAYER_POISON)
        }
    }
}

package content.minigame.mobilising_armies

import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.flagHits
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.network.login.protocol.visual.update.HitSplat
import world.gregs.voidps.type.random

/**
 * Squad against squad fighting. Every round each squad with a target in reach strikes it once, all at the same moment,
 * and a squad struck without orders of its own turns on its attacker.
 * The numbers are in the mobilising_armies_battle table. Discipline has no known effect and isn't used.
 */
internal object SquadCombat {

    /**
     * One round of the battle [game] controls
     */
    fun round(game: NPC) {
        val strikes = mutableListOf<Triple<NPC, NPC, Int>>()
        for (squad in Squads.squads(game)) {
            val order = squad["mobilising_armies_order", "idle"]
            if (order != "attack" && order != "retaliate") {
                continue
            }
            val target = Squads.target(squad) ?: continue
            if (!Squads.inReach(squad, target)) {
                continue
            }
            strikes.add(Triple(squad, target, damage(squad, target)))
        }
        for ((squad, target, amount) in strikes) {
            // Defeated earlier in the round by another squad
            if (target["mobilising_armies_life_points", 0] <= 0) {
                continue
            }
            squad.face(target)
            squad.say(Tables.stringList("mobilising_armies_shouts.${squad["mobilising_armies_order", "attack"]}.lines").random(random))
            squad.anim("mobilising_armies_squad_attack_${race(squad)}")
            if (!hit(game, target, amount, squad["mobilising_armies_team", ""])) {
                target.anim("mobilising_armies_squad_defend_${race(target)}")
            }
            if (target["mobilising_armies_life_points", 0] > 0 && target["mobilising_armies_order", "idle"] == "idle" && !SpecialUnits.distracted(target)) {
                Squads.attack(target, squad, retaliate = true)
            }
        }
    }

    /**
     * Life points [attacker] takes off [defender] with one strike
     */
    fun damage(attacker: NPC, defender: NPC): Int {
        if (random.nextInt(100) < Tables.int("mobilising_armies_battle.block.amount")) {
            return 0
        }
        // A squad's Combat can drop while it explores
        val combat = (Rows.get("mobilising_armies_squads.${attacker["mobilising_armies_type", "dwarf_light"]}").int("combat") + attacker["mobilising_armies_combat_change", 0]).coerceAtLeast(0)
        val roll = random.nextInt(Tables.int("mobilising_armies_battle.damage_min.amount"), Tables.int("mobilising_armies_battle.damage_max.amount") + 1)
        return (combat * roll / 100 * modifier(attacker, defender) / 100).coerceAtMost(Tables.int("mobilising_armies_battle.damage_cap.amount"))
    }

    /**
     * Percentage of a strike's damage that gets through: the combat triangle, special terrain under either squad,
     * striking a squad that isn't fighting back yet and striking it from the side or behind.
     */
    fun modifier(attacker: NPC, defender: NPC): Int {
        var modifier = 100
        val attackerRace = race(attacker)
        val defenderRace = race(defender)
        if (Rows.get("mobilising_armies_races.$attackerRace").string("beats") == defenderRace) {
            modifier = modifier * Tables.int("mobilising_armies_battle.advantage.amount") / 100
        } else if (Rows.get("mobilising_armies_races.$defenderRace").string("beats") == attackerRace) {
            modifier = modifier * Tables.int("mobilising_armies_battle.disadvantage.amount") / 100
        }
        val order = defender["mobilising_armies_order", "idle"]
        if (order != "attack" && order != "retaliate") {
            modifier = modifier * Tables.int("mobilising_armies_battle.first_strike.amount") / 100
        }
        modifier = modifier * Tables.int("mobilising_armies_battle.${side(attacker, defender)}.amount") / 100
        // Official game guide, December 2010: "squads collecting gold are more susceptible to damage"
        if (order == "gold") {
            modifier = modifier * Tables.int("mobilising_armies_hoard.collector_damage.amount") / 100
        }
        if (onTerrain(attacker)) {
            modifier = modifier * Tables.int("mobilising_armies_battle.terrain_attack.amount") / 100
        }
        // Footage shows a squad on special terrain barely being hurt
        if (onTerrain(defender)) {
            modifier = modifier * Tables.int("mobilising_armies_battle.terrain.amount") / 100
        }
        return modifier
    }

    /**
     * Takes [amount] life points off [squad], which is defeated at none; [colour] is the team that dealt it and [cause]
     * what with: "squad" or the special unit
     * @return whether the squad was defeated
     */
    fun hit(game: NPC, squad: NPC, amount: Int, colour: String, cause: String = "squad"): Boolean {
        val max = Rows.get("mobilising_armies_squads.${squad["mobilising_armies_type", "dwarf_light"]}").int("life_points")
        val lifePoints = (squad["mobilising_armies_life_points", 0] - amount).coerceAtLeast(0)
        squad["mobilising_armies_life_points"] = lifePoints
        // Health bar out of 255, a surviving squad always shows a sliver of green
        val percentage = (lifePoints * 255 / max).coerceIn(if (lifePoints > 0) 1 else 0, 255)
        squad.visuals.hits.add(HitSplat(amount, if (amount == 0) HitSplat.Mark.Missed else HitSplat.Mark.Regular, percentage))
        squad.flagHits()
        if (lifePoints > 0) {
            return false
        }
        squad.say(Tables.stringList("mobilising_armies_shouts.defeat.lines").random(random))
        MobilisingArmiesGame.defeated(game, squad, colour, cause)
        // Footage, August 2010: a defeated squad is gone by the next round
        squad.steps.clear()
        squad.mode = EmptyMode
        squad.anim("mobilising_armies_squad_death")
        squad.softTimers.start("mobilising_armies_squad_death")
        return true
    }

    fun onTerrain(squad: NPC): Boolean = GameObjects.getLayer(squad.tile, ObjectLayer.GROUND_DECORATION)?.id?.startsWith("mobilising_armies_special_terrain") == true

    private fun race(squad: NPC) = Rows.get("mobilising_armies_squads.${squad["mobilising_armies_type", "dwarf_light"]}").string("race")

    /**
     * Whether [attacker] stands in "front" of, on the "flank" of or to the "rear" of [defender], going by the way it faces
     */
    private fun side(attacker: NPC, defender: NPC): String {
        val facing = defender.direction.delta
        val x = attacker.tile.x - defender.tile.x
        val y = attacker.tile.y - defender.tile.y
        if ((x == 0 && y == 0) || (facing.x == 0 && facing.y == 0)) {
            return "front"
        }
        val dot = facing.x * x + facing.y * y
        val cross = facing.x * y - facing.y * x
        return when {
            dot > 0 && dot >= kotlin.math.abs(cross) -> "front"
            dot < 0 && -dot >= kotlin.math.abs(cross) -> "rear"
            else -> "flank"
        }
    }
}

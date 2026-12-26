package content.minigame.barbarian_assault

import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.interact.Interact
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import kotlin.math.ceil

/**
 * Waves can be spent on doubling Agility, Firemaking and Mining experience instead of points
 * https://runescape.wiki/w/Penance_master_horn?oldid=5098980
 */
class PenanceHorn : Script {
    init {
        // "You need to have the switch set to XP", horn or no horn
        objectOperate("Rotate", "barbarian_assault_reward_statue*") {
            anim("reward_statue_rotate")
            delay(2)
            val xp = get("barbarian_assault_reward_type", "points") == "points"
            set("barbarian_assault_reward_type", if (xp) "xp" else "points")
            // Only "on your horn when you complete" can be read in https://youtu.be/BL9hOc2IgKo?t=83 TODO proper messages
            statement(if (xp) "You will now gain XP potential on your horn when you complete a wave." else "You will now gain Honour Points when you complete a wave.")
        }

        objectOperate("Read-inscription", "barbarian_assault_reward_statue*") {
            // TODO proper message
            statement("Turn the statue to choose between Honour Points and XP potential for completing waves.")
        }

        itemOption("Read-inscription", "penance_horn,penance_master_horn") {
            statement("Take me here, take me there, for skill improvement if you dare. From my saved potential, when training, I will grant you double experience in the arts of burning logs, mining ores and completing agility courses.")
        }

        itemOption("Check-potential", "penance_horn,penance_master_horn") {
            check(this)
        }

        itemOption("Check-potential", "penance_horn,penance_master_horn", "worn_equipment") {
            check(this)
        }

        itemOption("Call", "penance_master_horn", "worn_equipment") {
            val mastered = AssaultTeam.ROLES.filter { assaultLevel(it) == 5 }.toSet()
            anim("penance_master_horn_call")
            gfx("penance_master_horn_${CALLS.firstOrNull { it.split("_").toSet() == mastered } ?: return@itemOption}")
        }

        experience { skill, from, to ->
            spend(this, skill, to - from)
        }
    }

    private suspend fun check(player: Player) {
        // https://youtu.be/8YSMMo0_0Tw?t=54
        player.statement("While equipped, the horn doubles the XP you receive. The amount you can use the horn to gain this XP depends upon the activity and your skill level. ${stage(player)}")
    }

    /**
     * Matches the experience again until the horn runs out
     * @param gained in tenths, as experience is stored
     */
    private fun spend(player: Player, skill: Skill, gained: Int) {
        if (gained <= 0 || player["penance_horn_bonus", false] || !doubled(player, skill)) {
            return
        }
        val potential = player["penance_horn_potential", 0]
        if (potential <= 0) {
            // "It will continue to give you the message every time you do something the horn gives xp while charged"
            empty(player)
            return
        }
        val worth = worth(skill, player.levels.getMax(skill)) / FULL * 10
        val bonus = gained.coerceAtMost((potential * worth).toInt())
        val left = (potential - ceil(bonus / worth).toInt()).coerceAtLeast(0)
        player["penance_horn_potential"] = left
        if (left == 0) {
            empty(player)
        }
        // Setting experience comes back around as another gain
        player["penance_horn_bonus"] = true
        player.experience.set(skill, player.experience.direct(skill) + bonus)
        player.clear("penance_horn_bonus")
    }

    private fun empty(player: Player) {
        // https://youtu.be/8YSMMo0_0Tw?t=29
        player.message("Your Penance horn ran out of XP potential. You can get more by playing Barbarian Assault.")
    }

    private fun doubled(player: Player, skill: Skill): Boolean {
        val horn = player.equipped(EquipSlot.Shield).id
        if (horn != "penance_horn" && horn != "penance_master_horn") {
            return false
        }
        val target = (player.mode as? Interact)?.target as? GameObject
        return when (skill) {
            // "Not including Werewolf Skullball, Brimhaven Agility Arena or the Agility Pyramid"
            // https://web.archive.org/web/20111005162246/http://www.runescape.com/kbase/guid/manual/barbarian_assault
            Skill.Agility -> EXCLUDED.none { player.tile in Areas[it] }
            // "The horn does not double experience whilst mining stardust"
            Skill.Mining -> player.softTimers.contains("mining") && target != null && !target.id.startsWith("crashed_star")
            // Only for "burning logs", which unlike beacons, pyres and evil trees isn't done to an object
            Skill.Firemaking -> player.softTimers.contains("firemaking") && target == null
            else -> false
        }
    }

    companion object {
        private const val FULL = 1_000_000 // "Averaging around 120 waves, or 12 rounds of all 10 waves, for a full horn"
        private val EXCLUDED = listOf("brimhaven_agility_arena", "agility_pyramid", "werewolf_skullball")

        /**
         * How full the horn has to be for each, from the waves they came up after while filling it twice over
         * https://runescape.wiki/w/Talk:Penance_master_horn?oldid=4948893
         */
        private val STAGES = listOf(
            0.0 to "Your horn is empty.",
            0.01 to "Your horn is almost empty.",
            0.02 to "Your horn has only a little potential remaining.",
            0.085 to "Your horn is less than a quarter full.",
            0.18 to "Your horn is around a quarter full.",
            0.265 to "Your horn is around a third full.",
            0.35 to "Your horn is almost half full.",
            0.415 to "Your horn is around half full.",
            0.52 to "Your horn is around two thirds full.",
            0.68 to "Your horn is less than three quarters full.",
            0.70 to "Your horn is around three quarters full.",
            0.745 to "Your horn is more than three quarters full.",
            0.848 to "Your horn is almost full.",
            1.0 to "Your horn is full.",
        )
        private val CALLS = listOf(
            "defender", "healer", "attacker", "collector",
            "healer_collector", "defender_healer", "defender_collector", "defender_attacker", "attacker_healer", "attacker_collector",
            "attacker_healer_collector", "defender_attacker_collector", "defender_attacker_healer", "defender_healer_collector",
            "defender_attacker_healer_collector",
        )

        /**
         * Extra experience a full horn gives at [level], lines fitted to the tables on the wiki
         */
        private fun worth(skill: Skill, level: Int): Double = when (skill) {
            Skill.Agility -> 85_000.0 + level * 6_200.0
            Skill.Mining -> 300_000.0 + level * 3_000.0
            else -> level * 19_300.0
        }

        fun full(player: Player) = player["penance_horn_potential", 0] >= FULL

        /**
         * @return false if there's no space left for more
         */
        fun charge(player: Player, amount: Int): Boolean {
            if (full(player)) {
                return false
            }
            player["penance_horn_potential"] = (player["penance_horn_potential", 0] + amount).coerceAtMost(FULL)
            return true
        }

        fun stage(player: Player): String = STAGES.last { (filled) -> player["penance_horn_potential", 0] >= filled * FULL }.second
    }
}

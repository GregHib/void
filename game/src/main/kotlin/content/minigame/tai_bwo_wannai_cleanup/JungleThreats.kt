package content.minigame.tai_bwo_wannai_cleanup

import content.entity.combat.killer
import content.entity.effect.clearTransform
import content.entity.effect.transform
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.map.collision.blocked
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.random

/**
 * Creatures which hide in the jungle, and those already roaming the village
 */
class JungleThreats : Script {

    init {
        npcDeath("jungle_spider*,tribesman*,bush_snake,large_mosquito,mosquito_swarm_*,broodoo_victim_*") {
            reward(this)
        }

        // https://oldschool.runescape.wiki/w/Insect_repellent, animation 2394 is numbered amongst the activity's own
        itemOnNPCOperate("insect_repellent", "large_mosquito,mosquito_swarm_*") { (target) ->
            anim("use_insect_repellent")
            sound("insect_repellent")
            for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Ranged, Skill.Magic)) {
                target.levels.set(skill, (target.levels.get(skill) + 1) / 2)
            }
            target.start("action_delay", REPEL_TICKS)
        }
    }

    private fun reward(npc: NPC) {
        var killer = npc.killer
        if (killer is NPC) {
            killer = Players.indexed(killer.ownerIndex)
        }
        if (killer !is Player || npc.tile !in Areas["tai_bwo_wannai_cleanup"]) {
            return
        }
        val threat = Rows.getOrNull("jungle_threats.${npc.id}") ?: return
        val agility = threat.int("agility_xp")
        if (agility > 0) {
            killer.exp(Skill.Agility, agility / 10.0)
            killer.message("You gain experience in agility for defeating such an agile foe.")
        }
        // Creatures which weren't found in the jungle don't count until the first trading sticks have been claimed
        // https://oldschool.runescape.wiki/w/Tai_Bwo_Wannai_Cleanup#Threats_to_the_village
        if (!TaiBwoWannaiCleanup.reached(killer, if (threat.int("weight") > 0) "started" else "rewarded")) {
            return
        }
        killer.message("You get favour for killing a threat to the village.")
        TaiBwoWannaiCleanup.addFavour(killer, threat.intRange("favour").random(random))
    }

    companion object {
        private const val REPEL_TICKS = 10

        /**
         * [player] jumps back from the [jungle] as a [threat] comes out of it
         */
        fun appear(player: Player, jungle: GameObject, threat: RowDefinition) {
            val tile = player.tile
            jungle.anim("jungle_shake")
            areaSound("jungle_shake", jungle.tile)
            areaSound(threat.string("sound"), jungle.tile)
            player.message(threat.string("message"))
            player.anim("jungle_surprise_stepback", override = true)
            val towards = jungle.tile.delta(tile).toDirection()
            val back = towards.inverse()
            if (back != Direction.NONE && !player.blocked(back)) {
                player.exactMove(back.delta, delay = 30, direction = towards)
            }
            val npc = NPCs.add(threat.rowId, tile, back, ticks = threat.int("ticks"))
            val hidden = threat.npcOrNull("hidden")
            if (hidden == null) {
                npc.interactPlayer(player, "Attack")
                return
            }
            // Can't be attacked until out in the open
            npc.mode = PauseMode
            npc.transform(hidden)
            val delay = npc.anim(threat.anim("anim"))
            npc.queue("jungle_threat_appear", delay) {
                clearTransform()
                interactPlayer(player, "Attack")
            }
        }
    }
}

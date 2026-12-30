package content.area.misthalin.varrock

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasMax

class SilasDahcsnu : Script {

    init {
        npcOperate("Talk-To", "silas_dahcsnu_tunnel_of_chaos") { (target) ->
            npc<Neutral>("Who are you, and what are you doing in the lair of the Dagon'hai?") // TODO proper message
            choice {
                option<Happy>("I'm the leader of the Dagon'hai!") {
                    npc<Angry>("You? I sense no such power in you. Let us see how you resist this!") // TODO proper message
                    target.face(this)
                    dance(target)
                }
                option<Neutral>("Just passing through.")
            }
        }
    }

    /**
     * Backfires on anyone with level 80 Magic; boosts don't count.
     * Source: "Sil'as Dahcsnu" and "Varrock achievements" pages of the RuneScape Wiki, January 2011
     */
    private suspend fun Player.dance(target: NPC) {
        val backfired = hasMax(Skill.Magic, 80)
        val (emote, shout) = listOf(
            "emote_dance" to "Argh! I can't stop dancing!",
            "emote_headbang" to "Argh! I can't stop headbanging!",
            "emote_jump_for_joy" to "Argh! I can't stop jumping!",
        ).random()
        val victim = if (backfired) target else this
        victim.anim(emote)
        victim.say(shout)
        delay(4)
        if (backfired) {
            set("mind_your_back_task", true)
        }
    }
}

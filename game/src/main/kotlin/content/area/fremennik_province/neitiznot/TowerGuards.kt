package content.area.fremennik_province.neitiznot

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.Tile

class TowerGuards : Script {

    init {
        npcOperate("Talk-to", "guard_jatizso,guard_neitiznot") { (target) ->
            val rival = if (target.id == "guard_jatizso") "NEITIZNOT" else "JATIZSO"
            val leader = if (target.id == "guard_jatizso") "king" else "burgher"
            player<Quiz>("What are you doing here?")
            npc<Angry>("I'M ON SHOUTING DUTY!")
            player<Neutral>("No need to shout.")
            npc<Angry>("I'M SORRY I'VE BEEN SHOUTING INSULTS SO LONG I CAN'T HELP IT!")
            player<Quiz>("Who are you insulting?")
            npc<Angry>("THE TOWER IN $rival. THEY SHOUT INSULTS BACK.")
            player<Confused>("Err, why?")
            npc<Angry>("THE ${leader.uppercase()} TELLS US TO.")
            player<Neutral>("Your $leader is a strange person.")
            choice {
                option<Quiz>("Can I watch? I'm curious.") {
                    npc<Angry>("IF YOU LIKE!")
                    watchShouting(target)
                }
                option<Neutral>("Oh well, I'd better get going.")
            }
        }

        npcOperate("Watch-shouting", "guard_jatizso,guard_neitiznot") { (target) ->
            watchShouting(target)
        }
    }

    // TODO proper cutscene and insults
    private suspend fun Player.watchShouting(guard: NPC) {
        val jatizso = guard.id == "guard_jatizso"
        val rival = NPCs.findBySpawnOrNull(if (jatizso) NEITIZNOT_TOWER else JATIZSO_TOWER, if (jatizso) "guard_neitiznot" else "guard_jatizso")
        for ((shout, reply) in INSULTS) {
            guard.say(shout)
            delay(3)
            rival?.say(reply)
            delay(3)
        }
        set("cool_story_bro_task", true)
    }

    private companion object {
        val JATIZSO_TOWER = Tile(2372, 3801, 2)
        val NEITIZNOT_TOWER = Tile(2364, 3800, 2)
        val INSULTS = listOf(
            "Your king smells of fish!" to "At least we can catch fish!",
            "Your bridges are falling down!" to "Not as fast as your walls!",
        )
    }
}

package content.minigame.fight_pits

import content.area.karamja.tzhaar_city.TzHaar
import content.area.karamja.tzhaar_city.TzHaar.whatDidYouCallMe
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Shifty
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.name

class TzHaarMejKah : Script {

    init {
        npcOperate("Talk-to", "tzhaar_mej_kah") { (target) ->
            npc<Shifty>("You want help JalYt-${TzHaar.caste(this)}-$name?")
            choice {
                option<Quiz>("What is this place?") {
                    npc<Neutral>("This is the fight pit, TzHaar-Xil made it for their sport but many JalYt come here to fight too. If you are wanting to fight then enter the cage, you will be summoned when next round is ready to begin.")
                    choice {
                        option<Quiz>("Are there any rules?") {
                            npc<Neutral>("No rules, you use whatever you want. Last person standing wins and is declared champion, they stay in the pit for next fight.")
                            choice {
                                option<Quiz>("Do I win anything?") {
                                    npc<Neutral>("You ask a lot of questions. Champion gets TokKul as reward, more fights the more TokKul they get.")
                                }
                                option<Happy>("Sounds good.")
                            }
                        }
                        option<Happy>("Ok thanks.")
                    }
                }
                option<Quiz>("Who's the current champion?") {
                    val champion: String? = target["fight_pits_champion"]
                    if (champion == null) {
                        npc<Neutral>("There is no champion yet, JalYt.")
                    } else {
                        npc<Neutral>("Ah that would be $champion.")
                    }
                }
                whatDidYouCallMe(target)
                option<Neutral>("No I'm fine thanks.")
            }
        }
    }
}

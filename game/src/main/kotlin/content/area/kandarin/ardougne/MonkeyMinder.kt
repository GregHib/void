package content.area.kandarin.ardougne

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

class MonkeyMinder : Script {

    init {
        // They can be spoken to from inside the cage
        npcApproach("Talk-to", "monkey_minder_ardougne*") { (target) ->
            approachRange(3)
            if (equipped(EquipSlot.Weapon).id == "monkey_greegree") {
                caged(target)
                return@npcApproach
            }
            if (tile in Areas["ardougne_monkey_cage"]) {
                release()
                return@npcApproach
            }
            player<Neutral>("Hello there.")
            npc<Neutral>("Hello, ${if (male) "sir" else "madam"}.")
            player<Quiz>("I haven't seen Monkey Minders here before...")
            npc<Neutral>("Yes, you wouldn't have. We have newly been posted here.")
            player<Quiz>("But why do we need Monkey Minders?")
            npc<Neutral>("It's entirely necessary: just take a look at the monkeys. They've been multiplying out of control!")
            npc<Neutral>("Every time we turn our backs another one of them tries to break free. It's almost as if they're plotting to escape!")
            choice {
                option<Quiz>("Why have the monkeys been multiplying?") {
                    npc<Neutral>("We just don't know. Perhaps it's the weather. Perhaps it's something in the food. Perhaps it's just that time of year. Your guess is as good as ours.")
                }
                option<Quiz>("What are you going to do about the monkeys?") {
                    npc<Neutral>("We're going to post enough men here to be able to contain the monkeys in case they manage to escape.")
                    player<Quiz>("Is that very likely?")
                    npc<Neutral>("Stranger things have happened in Ardougne.")
                }
            }
        }
    }

    private suspend fun Player.caged(minder: NPC) {
        if (tile in Areas["ardougne_monkey_cage"]) {
            npc<Angry>("Back in your cage, you!") // TODO proper message
            return
        }
        player<Happy>("Ook! Ook!")
        npc<Angry>("Why do you monkeys keep trying to escape? Good thing I've caught you before you got away, you little scoundrel.")
        player<Happy>("Ook!")
        npc<Neutral>("Let's put you back in your cage where you belong...")
        player<Neutral>("Ok!")
        npc<Confused>("What??")
        player<Neutral>("Er... Ook?")
        npc<Confused>("I must be imagining things... monkeys can't talk.")
        minder.face(this)
        tele(2603, 3279)
        set("get_your_stinking_hands_off_me_task", true)
    }

    private suspend fun Player.release() {
        npc<Confused>("My word - what are you doing in there?")
        player<Confused>("I ... er ... I don't know! One minute I was asleep, and the next minute I was here surrounded by monkeys!")
        npc<Neutral>("Well, don't worry. We'll have you out of there shortly.")
        tele(2602, 3273)
        player<Happy>("Thank you.")
        npc<Neutral>("No problem.")
    }
}

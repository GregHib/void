package content.area.karamja.tai_bwo_wannai

import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.questions
import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.talk
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Scared
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player

class Sharimika : Script {

    init {
        // https://runescape.wiki/w/Transcript:Sharimika
        npcOperate("Talk-to", "sharimika_tai_bwo_wannai_*") { (target) ->
            talk(target) {
                about(target)
            }
        }
    }

    private suspend fun Player.about(target: NPC) {
        npc<Neutral>("I's not doing a great deal now Bwana, as I'm no spring chicken. I do my fair share around the village bwana, though, I could tell you a thing or two about the jungle slashing.")
        choice {
            option<Happy>("Ok, tell me about jungle slashing!") {
                jungle()
            }
            option("Previous questions.") {
                questions(target) {
                    about(target)
                }
            }
        }
    }

    private suspend fun Player.jungle() {
        npc<Neutral>("Ok Bwana, I will! To begin with you'll need a machete in order to hack your way through the jungle. There are some better gem edged weapons which you may be able to purchase from Gabooty.")
        npc<Neutral>("Safta Doc makes them for him. You should be aware that hacking away at the jungle is not without its dangers though Bwana. Many times you may find some scary creatures lurking inside.")
        player<Quiz>("What sort of creatures?")
        npc<Neutral>("Ok, to start with there are spiders! These are pretty tough but if you defeat it, you can get a good meal from it, if you know how to cook it that is. My wife cooks them to a turn - Mmmm, delicious.")
        player<Neutral>("Ok go on!")
        npc<Neutral>("Yes Bwana, of course. Then there are snakes...these are dangerous because they're poisonous - so be prepared! However, they're not without their uses. A bush snake is large enough to have a useful hide.")
        npc<Neutral>("Once the hide is tanned you get a snakeskin and you're able to make things from it, the same way that mainlanders use normal leather! However, it's actually still quite small.")
        npc<Neutral>("You may need several skins in order to make something useful.")
        player<Happy>("Hmm, sounds interesting!")
        npc<Neutral>("Then there are giant mosquitoes bwana, they're fast and agile. You'll need to be quick if you're to hit them at all! However, it certainly does train your reactions. They're not very tough, just difficult to hit.")
        npc<Neutral>("I also believe that their proboscis is useful in someway, I believe Timfraku's sons sometimes use them for hunting.")
        player<Quiz>("Ok, that sounds helpful...anything else?")
        npc<Neutral>("Yes Bwana... and this is serious... The jungle is very ancient and many unspeakable acts have been witnessed on these lands. Bizarre supernatural curses were placed on criminals and then they were buried alive!")
        npc<Neutral>("These strange creatures have the curse of the Broodoo on them! They'll rise from their grave with their heads in their chests and move like crazy spirits of the afterlife.")
        npc<Neutral>("If they're disturbed they will attack anything in the area with their magical abilities! They suffer little from being attacked as they seem to be protected by some form of defence.")
        npc<Neutral>("However... it is said that the means of their death provides the clue to their destruction. So far three distinct Broodoo have been identified. The Broodoo with a green hued skin is said to have died from poison.")
        npc<Neutral>("There is a broodoo of yellow hue and a pale skinned broodoo, but little is known of these two!")
        player<Scared>("Erk! Well that sounds pretty scary!")
        npc<Neutral>("Yes Bwana...")
        player<Neutral>("Ok, thanks a lot....")
        npc<Neutral>("Wait Bwana, there's more!")
        player<Neutral>("More...<br>Blimey!<br>Ok carry on...")
        npc<Neutral>("Some of the local villagers have found strange plants which grow here-abouts. If you cut away at the jungle and find one, it's considered a blessing, though the useful part of the plant is usually buried underground. And also, you")
        npc<Neutral>("may find an uncommon rock type which is impregnated with mineral wealth! Well that concludes all the help I can give you regarding the jungle in Tai Bwo Wannai!")
        player<Happy>("I have to say, that's quite a lot of information...thanks very much!")
        npc<Happy>("You're more than welcome bwana!")
    }
}

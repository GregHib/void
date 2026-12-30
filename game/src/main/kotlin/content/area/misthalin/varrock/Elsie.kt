package content.area.misthalin.varrock

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Laugh
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

class Elsie : Script {

    init {
        npcOperate("Talk-to", "elsie") {
            menu()
        }
    }

    private suspend fun Player.menu() {
        choice {
            option<Quiz>("What are you making?") {
                npc<Happy>("I'm knitting a new stole for Father Lawrence downstairs.")
                npc<Happy>("He could do with something to keep his neck warm, standing in that draughty old church all day.")
                menu()
            }
            option<Quiz>("Can you tell me a story?") {
                if (!inventory.contains("cup_of_tea")) {
                    npc<Neutral>("Maybe I could tell you a story if you'd fetch me a nice cup of tea.")
                    player<Neutral>("I'll think about it.")
                    menu()
                    return@option
                }
                npc<Quiz>("Perhaps... Can I have that lovely cup of tea you have over there?")
                choice {
                    option<Happy>("Yes, you can have it.") {
                        story()
                    }
                    option<Angry>("No, keep your hands off my tea.") {
                        npc<Sad>("Aww. Maybe another time, then... Anyway, what can old Elsie do for you?")
                        menu()
                    }
                }
            }
            option<Quiz>("Can you tell me how to get rich?") {
                npc<Neutral>("Well, dearie, I am probably not the best person to ask about money, but I think the best thing would be for you to get a good trade.")
                npc<Neutral>("If you've got a good trade you can earn your way. That's what my old father would tell me.")
                npc<Sad>("Saradomin rest his soul. I hear people try to get rich by fighting in the Wilderness north of here or the Duel Arena in the south... But that's no way for honest folk to earn a living!")
                npc<Neutral>("So get yourself a good trade, and keep working at it. There's always folks wanting to buy ore and food around here.")
                player<Neutral>("Thanks, old woman.")
                menu()
            }
            option<Neutral>("I've got to go.")
        }
    }

    private suspend fun Player.story() {
        if (!inventory.remove("cup_of_tea")) {
            return
        }
        item("cup_of_tea", "Elsie takes a sip from the cup of tea.")
        npc<Happy>("Ahh, there's nothing like a nice cuppa tea. You know what, I'll tell you a story as a thank-you for that lovely tea...")
        npc<Neutral>("A long time ago, when I was a little girl, there was a handsome young man living in Varrock...")
        npc<Sad>("I saw him here in the church quite often. Everyone said he was going to become a priest and we girls were so sad about that...")
        npc<Neutral>("But young Dissy - that was the young man's nickname - he was a wild young thing.")
        npc<Neutral>("One night he gathered some lads together, and after the evening prayer-meeting they all put their masks on...")
        npc<Neutral>("Then, they snuck down to the temple in the south of the city - the evil one. The next day, there was quite a hubbub...")
        npc<Laugh>("The guards told us that someone had painted 'Saradomin pwns' on the wall of the Zamorakian temple!")
        npc<Neutral>("Now, we'd always been taught to keep well away from that dreadful place...")
        npc<Happy>("But it really did us all good to see someone wasn't afraid of the scum who live at that end of town.")
        npc<Neutral>("Old Father Packett was furious, but Dissy just laughed it off. Dissy left town after that, saying he wanted to see the world.")
        npc<Sad>("It was such a shame, he had the most handsome... Shoulders...")
        npc<Happy>("One day, a young man came here looking for stories about Dissy - of course, that's not his proper name, but his friends called him Dissy - and I told him that one.")
        npc<Sad>("He said Dissy had become a really famous man and there was going to be a book about him. That's good and all, but I do wish Dissy had just come back to Varrock. I did miss him so much...")
        npc<Happy>("Well, until I met my Freddie and we got married. But that's another story.")
        player<Happy>("Thank you. I'll leave you to your knitting now.")
        set("jackanory_task", true)
    }
}

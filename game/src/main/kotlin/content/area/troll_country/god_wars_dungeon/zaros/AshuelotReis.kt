package content.area.troll_country.god_wars_dungeon.zaros

import content.entity.player.bank.pin.openBank
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name

// https://runescape.wiki/w/Transcript:Ashuelot_Reis
class AshuelotReis : Script {

    init {
        npcOperate("Talk-to", "ashuelot_reis") {
            player<Neutral>("Hello? I'm $name.")
            npc<Neutral>("Hello, $name.")
            menu()
        }

        npcOperate("Bank", "ashuelot_reis") {
            openBank()
        }
    }

    private suspend fun Player.menu() {
        choice {
            option<Quiz>("Who are you?") {
                npc<Sad>("Ashuelot...Ashuelot Reis, and I'm sorry.")
                npc<Sad>("I've been through more than many can imagine, waiting here, guarding our mistake...ensuring it never returns to full strength.")
                choice {
                    option<Quiz>("Can you start at the beginning?") {
                        beginning()
                    }
                    option("Can we talk about something else?") {
                        menu()
                    }
                }
            }
            option("Can I access my bank account?") {
                openBank()
            }
            option<Neutral>("That's all, thanks.") {
                npc<Neutral>("Guthix guide you, $name.")
            }
        }
    }

    private suspend fun Player.beginning() {
        npc<Quiz>("Are you sure? It's not a short story.")
        choice {
            option<Neutral>("I want to know; tell me what happened here.") {
                imprisonment()
                godWars()
                release()
            }
            option("Actually, lets discuss something else.") {
                menu()
            }
        }
    }

    private suspend fun Player.imprisonment() {
        npc<Neutral>("Following Zaros's downfall in the Second Age, Azzanadra, the Mahjarrat-general of Zarosian forces, was defeated by the armies of Zamorak and Saradomin. He was driven back and imprisoned in the great pyramid of Jaldraocht.")
        if (questCompleted("desert_treasure")) {
            player<Neutral>("I've actually seen and worked with Azzanadra myself. I first met him in the same pyramid you speak of.")
            npc<Neutral>("Interesting, $name. Zaros and his followers have changed a lot over the ages - be careful.")
            player<Neutral>("You don't have to worry about that, please carry on with the story.")
        }
        npc<Neutral>("Before the destruction of the city and his imprisonment, Azzanadra was working at Senntisten to reestablish contact with his master, but other Zarosian forces did not sleep. Many stayed in this area, trying to gain control")
        npc<Neutral>("of the area around the Mahjarrat ritual site, in an effort to gain the upper hand over their Zamorakian counterparts. The leader of these Zarosian forces was Nex, Zaros's most powerful weapon.")
        player<Quiz>("Nex? This thing could take on entire armies?")
        npc<Neutral>("Although time wears down all things, Nex could not be stopped, only gaining in power the more it fought. Eventually, Saradominists managed to lure it into a series of icy caverns - the same in which we now stand.")
        player<Sad>("Now I don't feel so safe standing here...")
        npc<Neutral>("After great effort and sacrifice, they managed to subdue the Zarosian forces and place them and Nex into a frozen, enchanted sleep. They promptly regrouped and created a massive temple to lock the beast within, the remains of")
        npc<Neutral>("which you see still scattered around today.")
    }

    private suspend fun Player.godWars() {
        player<Quiz>("So Nex was trapped in this temple and forgotten - are we safe?")
        npc<Sad>("If only. Many years later, a flock of aviansie were transporting the newly created godsword through the mountains where they were ambushed by an army of demons.")
        npc<Neutral>("With too few numbers to repel the ambush, they instead retreated into this temple. Eventually, reinforcements arrived from each side and the battle grew, and so began the god wars.")
        player<Neutral>("What a coincidence this all took place on the same grounds as this temple.")
        npc<Neutral>("Don't mistake coincidence with fate, $name.")
        npc<Neutral>("This is where I came into the story. Tired of the seemingly unending god wars, myself and a few of my kin were approached by a mysterious figure who spoke of Guthix. He taught us that Guthix was the only god who")
        npc<Neutral>("could end the chaos and stop the war.")
        npc<Neutral>("We abandoned the cause of Saradomin and became followers of Guthix. Our new leader taught us the ways of druids, including an ancient ritual that had the power to awaken Guthix himself.")
        player<Quiz>("I'm guessing that's not what happened?")
        npc<Sad>("No, that's not what happened at all. Our leader led us to a quiet area of these caverns - right here, in fact. The ritual was successful...from his point of view, at least. He got exactly what he wanted - the temple was reopened")
        npc<Sad>("and our leader revealed himself to be a Zarosian Mahjarrat going by the name of Sliske.")
        player<Shock>("Sliske!")
    }

    private suspend fun Player.release() {
        npc<Sad>("Nex was once again let loose. Having been trapped for so long, it was not at full strength, but quickly laid waste to vast numbers from all sides.")
        npc<Neutral>("It was at this time I used my learnings of Guthix to become a nature spirit, so as to survive the chaos that followed, and with the goal of one day undoing what had been done.")
        if (questCompleted("nature_spirit")) {
            player<Quiz>("I've actually helped someone with the process of becoming a nature spirit. Have you heard of Filliman Tarlock?")
            npc<Neutral>("That name is not familiar to me, but I have been down here for a time unknown to me now.")
            player<Neutral>("Sorry, carry on.")
        }
        npc<Neutral>("Nex was rapidly gaining power and nearing full strength once again. For the first and last time in history, all sides stood together and, with their massive numbers, managed to drive Nex back once more, sealing it behind the massive")
        npc<Neutral>("frozen door which I'm sure you've seen.")
        player<Quiz>("Indeed, I have. I can't believe they all banded together, but what of Sliske?")
        npc<Neutral>("Sliske disappeared and hasn't been seen here again since.")
        npc<Sad>("Now it comes to you. Nex remains contained, the door locked once again. I beg you go no further!")
        choice {
            option<Neutral>("Well, I've come this far, sorry.") {
                npc<Sad>("It cannot be defeated, and probably has ways of returning even if such a feat were to be achieved. If you won't leave it trapped, Guthix be with you...with all of us.")
            }
            option<Neutral>("Okay, I won't.") {
                npc<Neutral>("A wise move.")
            }
        }
    }
}

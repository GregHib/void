package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male

class HarrallakMenarous : Script {

    init {
        npcOperate("Talk-to", "harrallak_menarous*") {
            npc<Happy>("Greetings, young warrior. Welcome to the meeting hall of the Warriors' guild. I am Harrallak Menarous, the Guild Master, at your service.")
            choice {
                option<Happy>("Quite a place you've got here. Tell me more about it.") {
                    npc<Happy>("Yes indeed. What would you like to know?")
                    topics()
                }
                option<Quiz>("You any good with a sword?") {
                    npc<Shock>("'Am I any good with a sword'? Have you any clue who I am?")
                    player<Neutral>("Not really, no.")
                    npc<Happy>("Why, I could best any person alive in a rapier duel!")
                    player<Quiz>("Try me, then!")
                    npc<Happy>("My dear ${if (male) "man" else "lady"}, I couldn't possibly duel you, I might hurt you and then what would happen to my reputation! Besides, I have this wonderful guild to run. Why don't you take a look at the various activities we have. You might even collect enough tokens to be allowed in to kill the strange beasts from the east!")
                    topics()
                }
                option<Happy>("Bye!") {
                    farewell()
                }
            }
        }
    }

    /**
     * The topic which was just talked about makes way for saying goodbye.
     */
    private suspend fun Player.topics(last: String? = null) {
        choice {
            if (last != "strength") {
                option<Neutral>("Tell me about the Strength training area.") {
                    strength()
                }
            }
            if (last != "attack") {
                option<Neutral>("Tell me about the Attack training area.") {
                    attack()
                }
            }
            if (last != "defence") {
                option<Neutral>("Tell me about the Defence training area.") {
                    defence()
                }
            }
            if (last != "combat") {
                option<Neutral>("Tell me about the Combat training area.") {
                    combat()
                }
            }
            option<Neutral>("Tell me about tokens.") {
                tokens()
            }
            if (last != null) {
                option<Happy>("Bye!") {
                    farewell()
                }
            }
        }
    }

    private suspend fun Player.farewell() {
        npc<Neutral>("Farewell, brave warrior, I do hope you enjoy my guild.")
    }

    private suspend fun Player.strength() {
        npc<Happy>("Ahh, the mighty warrior, Sloane, guards the Strength training area. This intriguing little area consists of two shotput lanes for different weights of shot. It's fairly simple, the referee or Sloane can explain more. There's also the store room next door where Jimmy might share his talents with you, but don't tell him that I know he's not on guard duty!")
        player<Quiz>("Oh? Why?")
        npc<Happy>("Well, he's doing no harm and let's face it, with all these warriors around, the guild is hardly unguarded. You can find the strength area just up the stairs behind the bank.")
        topics("strength")
    }

    private suspend fun Player.attack() {
        npc<Happy>("Ahhh, dummies.")
        player<Confused>("I'm no dummy, I just want to know what is there!")
        npc<Happy>("Oh no, my dear ${if (male) "man" else "lady"}, I did not mean you at all! The training area has mechanical dummies that pop up out of holes in the floor. The noble dwarf, Gamfred, invented the mechanism and Ajjat can explain more about what to do there.")
        player<Happy>("Oh, okay, I'll have to try it out.")
        npc<Happy>("You can find it just down the corridor and on your right.")
        topics("attack")
    }

    private suspend fun Player.defence() {
        npc<Happy>("To polish your defensive skills to the very highest level, we've employed a most inventive dwarf and a catapult.")
        player<Quiz>("You're going to throw dwarves at me?")
        npc<Laugh>("Oh my, no! I think Gamfred would object to that most strongly.")
        npc<Happy>("He's an inventor, you see, and has built a marvellous contraption that can throw all sorts of things at you. Things such as magic missiles...")
        player<Neutral>("Mmmm?")
        npc<Happy>("...spiked iron balls...")
        player<Neutral>("Er...")
        npc<Happy>("...spinning, slashing blades...")
        player<Scared>("Ummm...")
        npc<Happy>("...and anvils.")
        player<Shock>("ANVILS?")
        npc<Happy>("No need to be afraid, it's all under very controlled conditions! You can find it just up the stairs behind the bank.")
        topics("defence")
    }

    private suspend fun Player.combat() {
        npc<Happy>("Ahh, yes, our resident magician from foreign lands created a most amazing gadget that can turn your own armour against you! It's really quite intriguing.")
        player<Quiz>("That sounds dangerous. What if I'm wearing it at the time?")
        npc<Laugh>("So far, that's not happened. You need to speak to Shanomi about the specifics of the process, but as I understand it, putting a suit of armour in one of these devices will make it come to life somehow. The better the armour, the harder it is to defeat.")
        player<Laugh>("Fighting my own armour sounds weird. I could be killed by it...")
        npc<Sad>("Indeed, we have had a few fatalities from warriors overstretching themselves and not knowing their limits. Start small and work up, is my motto! That and go see Lidio for some food if you need it.")
        player<Happy>("Okay, thanks for the warning.")
        topics("combat")
    }

    private suspend fun Player.tokens() {
        npc<Happy>("Ahh, yes! The tokens allow you to spend an amount of time with my 'discovery', located on the top floor of the guild. Now, the amount of tokens you collect from the five activities around the guild will dictate how long Kamfreena will allow you in the enclosure on the very top floor. More tokens equals more time. There are also some bonuses available should you take part in all of the activities around the guild.")
        player<Quiz>("Okay, okay. So, how do I earn these tokens?")
        npc<Happy>("You can earn them by simply using the training exercises around the guild. The staff will enter your token earnings into a ledger as you play.")
        player<Happy>("Sounds easy enough. What are the bonuses?")
        npc<Happy>("Should you take part in all five activities around the guild you can choose to pay for your time on the top floor with tokens of all types. Should you do this then you'll find you spend less tokens overall and have a better chance of getting the dragon defender, amongst other things.")
        player<Happy>("Excellent, sounds good. So, what's up on the top floor?")
        npc<Happy>("Well, without giving too much away, they're big and mean, and you get to fight them for defenders. If you're really lucky, they'll summon a cyclossus...although that might be unlucky. Still, if you manage to defeat him, you could win his hat.")
        player<Happy>("Interesting...I will have to explore the top floor then!")
        topics()
    }
}

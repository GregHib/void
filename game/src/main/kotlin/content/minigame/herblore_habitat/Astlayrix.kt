package content.minigame.herblore_habitat

import content.entity.player.dialogue.Amazed
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Laugh
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Scared
import content.entity.player.dialogue.type.ChoiceOption
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * https://runescape.wiki/w/Transcript:Astlayrix
 */
class Astlayrix : Script {

    init {
        npcOperate("Talk-to", "astlayrix_kharazi_jungle") {
            npc<Happy>("Hello! Isn't this place exciting? So many different jadinkos, so many factors that influence their life here. Truly, Guthix moves in mysterious ways.")
            choice {
                option<Quiz>("Who are you?") {
                    npc<Happy>("My name is Astlayrix. I'm originally from Taverley, but I simply had to come and see this astounding habitat in person.")
                    choice {
                        whatIsSpecial()
                        whatInfluences()
                        howToAttract()
                    }
                }
                whatInfluences()
                if (hasAttracted()) {
                    attractedSoFar()
                }
                howToAttract()
            }
        }

        npcOperate("Jadinko-requirements", "astlayrix_kharazi_jungle") {
            open("jadinko_requirements")
        }
    }

    private fun ChoiceOption.whatIsSpecial(): Unit = option<Quiz>("What's so special about it?") {
        npc<Amazed>("Everything! Well, okay, maybe not everything, but a decent proportion. For a start, did you know that you can grow combinations of plants to attract different jadinkos?")
        choice {
            whatIsJadinko()
            whatCanIGrow()
            whatInfluences()
            if (hasAttracted()) {
                attractedSoFar()
            }
            howToAttract()
        }
    }

    private fun ChoiceOption.whatIsJadinko(): Unit = option<Quiz>("What's a jadinko?") {
        npc<Neutral>("It's a curious name, I agree. Papa Mambo apparently named them. A jadinko is a strange lizard-like creature. They're evidently some kind of walking plant: fascinating, really.")
        npc<Happy>("What's more, they have vines growing from them, each infused with remarkable magical energies. Imagine the potions you could create using those vines as ingredients.")
        choice {
            whichPotions("What potions do you think I could create?")
            whatInfluences()
            if (hasAttracted()) {
                attractedSoFar()
            }
            howToAttract()
        }
    }

    private fun ChoiceOption.whatCanIGrow(): Unit = option<Quiz>("What can I grow?") {
        npc<Neutral>("Well, there are new species of plant to grow here. Each one must be grown from the vine herself - erm, I mean, 'itself'. There are two new species of bush, three different flowers and five herbs. All can be grown from the vine itself.")
        npc<Neutral>("There's also a fruit tree patch, but there's nothing new about that. Each of these plants can attract a bizarre race of plant creatures called the jadinko.")
        choice {
            whichHerbs()
            whatIsJadinko()
            whatInfluences()
            if (hasAttracted()) {
                attractedSoFar()
            }
            howToAttract()
        }
    }

    private fun ChoiceOption.whichHerbs(): Unit = option<Quiz>("What herbs can I grow here?") {
        npc<Neutral>("Well, certainly not the herbs you'll be used to growing. Everything you can grow here, with the exception of certain fruit trees, is grown from the vine herself. So, you can only grow special vine herbs here.")
        choice {
            option<Quiz>("Herself?") {
                npc<Confused>("Grimy toadflax! He's got me thinking the vine is a female now! It! Clearly, I meant to refer to the vine as 'itself', rather than 'herself'.")
                choice {
                    option<Quiz>("Who's got you thinking the vine is a female?") {
                        npc<Scared>("Oh, that creepy shaman chap. Calls himself 'Papa Mambo', or something. Quite an unnerving fellow.")
                        npc<Laugh>("papa_mambo_kharazi_jungle", "Heh heh heh. I's can hear you talking 'bout me. Heh Heh heh.")
                        npc<Scared>("Sheesh! It really unnerves me when he does that. That shaman is responsible for encouraging this vine to become such a miraculous habitat. I've absolutely no idea how he did it, but I suspect he has no idea either.")
                        choice {
                            whatIsJadinko()
                            whatInfluences()
                            if (hasAttracted()) {
                                attractedSoFar()
                            }
                            howToAttract()
                        }
                    }
                    if (hasAttracted()) {
                        attractedSoFar()
                    }
                    howToAttract()
                }
            }
            whatCanIGrow()
            if (hasAttracted()) {
                attractedSoFar()
            }
            howToAttract()
        }
    }

    private fun ChoiceOption.whatInfluences(): Unit = option<Quiz>("What influences the jadinkos?") {
        npc<Neutral>("Well, now, that's a bit of a loaded question. You see, not all creatures are attracted by the same things; in fact, some species of jadinko can never be in the habitat at the same time.")
        npc<Neutral>("If you look around the habitat, you'll notice several vines growing out of the ground, as well as a patch of land ideal for construction.")
        npc<Neutral>("If you grow the right things in the vine patches, and if you build the right environmental feature, you'll attract a jadinko. I can show you what I mean, if you like.")
        choice {
            howToAttract()
            option<Quiz>("What's the point of attracting different jadinkos?") {
                npc<Neutral>("Well, each jadinko has a different vine crest, which you can glean if you successfully hunt them. These vines each have different magical properties and can be turned into different potions.")
                npc<Happy>("Each week, Papa Mambo offers a reward for anyone able to catch every type of jadinko. Should definitely be worth a try.")
                choice {
                    whichPotions("What potions do you think I could make?")
                    option<Quiz>("What reward is he offering?") {
                        npc<Neutral>("I don't really know, you'd have to ask him. I know it's likely to involve a gift of knowledge and he's been crafting some...interesting clothes.")
                        choice {
                            whatInfluences()
                            howToAttract()
                            if (hasAttracted()) {
                                attractedSoFar()
                            }
                        }
                    }
                    howToAttract()
                }
            }
        }
    }

    private fun ChoiceOption.whichPotions(text: String): Unit = option<Quiz>(text) {
        npc<Confused>("Hmm...I'm afraid you have me a little stumped there, friend, but I'm willing to bet that the potions have unique effects.")
        npc<Neutral>("Why, there are even new herbs that can be grown here. I'm guessing that, combined with some of those magical vines, you can get a variety of effects.")
        choice {
            whichHerbs()
            whatCanIGrow()
            howToAttract()
        }
    }

    private fun ChoiceOption.attractedSoFar(): Unit = option<Quiz>("Can you show me which creatures I've attracted so far?") {
        npc<Happy>("Of course.")
        open("jadinko_requirements")
    }

    private fun Player.hasAttracted(): Boolean = Tables.get("jadinkos").rows().any { get("jadinko_known_${it.rowId}", 0) == 1 }

    /**
     * TODO the cutscene which goes with this is missing, only the parts which make sense without it are said
     */
    private fun ChoiceOption.howToAttract(): Unit = option<Quiz>("Can you show me how to attract jadinkos?") {
        npc<Happy>("But of course!")
        npc<Neutral>("A common jadinko! These are the easiest of the jadinkos to attract, as they are enticed by the aroma of all flower types that grow here.")
        npc<Neutral>("Sometimes, you won't want to attract all available creature types. Talk to Papa Mambo to ward them away.")
        npc<Neutral>("Constructing different features is likely to attract different creatures. You'll need a certain degree of construction knowledge to be able to build these features. They're not easy to make!")
        npc<Neutral>("Of course, if you can't build them yourself, you can always pay Papa Mambo to build them for you. He makes quite a lucrative business out of it.")
        npc<Neutral>("Most jadinkos are caught using marasamaw plants. You lay these plants on the ground, much as you would a standard boxtrap. Marasamaw plants can only be planted in the herblore habitat, however.")
        npc<Neutral>("In addition to marasamaw plants, you can catch some jadinkos using tracking. There are networks of tunnels beneath the herblore habitat; so, if a jadinko goes down one of those holes, they could emerge at any other hole. It's worth being thorough.")
        npc<Neutral>("I've heard Papa Mambo talk about some rare jadinkos whose tastes are more whimsical. Evidently, there are three types of jadinko that frequent the nearby island. These creatures share traits with Guthix, Saradomin or Zamorak and their tastes vary each week.")
        npc<Neutral>("One week they could be attracted to apple trees, the next orange trees, and so on; however, I have no doubt that their vines would make for powerful potions within this habitat. I bet Papa Mambo will offer an additional reward if you can catch them all in a week as well.")
        npc<Neutral>("Well, I think that covers everything. If you manage to attract a new type of jadinko, I'll record the combination of plants you used to do it. As the whimsical jadinkos change each week, I won't keep a record of their tastes.")
        npc<Neutral>("You can also find plant seeds by hunting jadinkos: they seem to hoard them, for some reason.")
    }
}

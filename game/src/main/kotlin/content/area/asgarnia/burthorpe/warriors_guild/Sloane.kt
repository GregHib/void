package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill

class Sloane : Script {

    init {
        npcOperate("Talk-to", "sloane") { (target) ->
            npc<Happy>("Ahhh, hello there, $name.")
            menu(target)
        }

        npcOperate("Talk-to", "sloane_falador") {
            player<Quiz>("What is that cape you're wearing?")
            skillcapeMasterDialogue(Skill.Strength, "as strong as is possible")
        }
    }

    private suspend fun Player.menu(sloane: NPC) {
        choice {
            if (skillcapeMastered(Skill.Strength)) {
                // Guess: worded like Ajjat's offer
                option("May I buy a Skillcape of Strength, please?") {
                    skillcape()
                }
            } else {
                option<Quiz>("Can you tell me a bit about skillcapes?") {
                    npc<Neutral>("Sure. You can buy a skillcape when you reach level 99 in a skill. Apart from boosting your statistics in that skill, they can also be used to perform some pretty amazing emotes! Is there anything else you would like to know?")
                    menu(sloane)
                }
            }
            option<Quiz>("What can I do here?") {
                shotPut()
                menu(sloane)
            }
            option<Shock>("That's a big axe!") {
                axe()
                menu(sloane)
            }
            option<Happy>("Bye!") {
                npc<Neutral>("Be well, warrior $name.")
                sloane.anim("emote_bow")
            }
        }
    }

    private suspend fun Player.skillcape() {
        npc<Neutral>("Most certainly; unfortunately being such a prestigious item, they are appropriately expensive. I'm afraid I must ask you for 99,000 gold.")
        choice("Choose an option:") {
            option("99,000 coins? That's much too expensive.") {
                player<Neutral>("I know where to find you if I change my mind.")
            }
            option<Happy>("I think I have the money right here, actually.") {
                buySkillcape(Skill.Strength)
            }
        }
    }

    private suspend fun Player.shotPut() {
        npc<Neutral>("Ahh, the shot put is a great test of strength and can be quite rewarding. Mind you do it properly, though, you might want to dust your hands with some powdery substance first. It'll give better grip.")
        player<Happy>("I'll remember that. What should I use?")
        npc<Happy>("I personally prefer ground ashes, it makes a nice fine powder and gives some really good grip.")
        player<Quiz>("Okay, what else?")
        npc<Neutral>("Basically you'll need to go in there, make sure you've got nothing cluttering up your hands, pick up a shot and throw it. Depending upon your technique, you can get quite long throws.")
        player<Quiz>("What was your best?")
        npc<Happy>("Ahh, that would be telling.")
    }

    private suspend fun Player.axe() {
        npc<Laugh>("Yes, indeed, it is. Have to be mighty strong to wield it too.")
        player<Quiz>("But you don't look that strong!")
        npc<Happy>("Maybe, maybe not, but I still had to beat a barbarian to get it. Mind you, usually they don't part with them. This was an unusual circumstance.")
        player<Quiz>("Oh?")
        npc<Laugh>("I bet him he couldn't catch a squirrel while still holding his axe, but that I could...and that if I won I'd get his axe.")
        player<Quiz>("What happened?")
        npc<Laugh>("He went running after the squirrel...nearly caught it too, but it shot up a tree and he tried to climb up it. Only he got a bit tangled up with his axe 'cause he couldn't hang on to it at the same time and...he fell out of the tree.")
        npc<Laugh>("Then it was my turn...")
        npc<Happy>("I simply went and chopped the tree down with this big old axe, still holding it. The squirrel was so petrified it simply jumped straight out of the tree onto me. I won the axe and let the poor creature go!")
        player<Quiz>("I sense a moral in there somewhere.")
        npc<Laugh>("Aye, indeed. Brawn isn't all you need to wield a big axe, brains are required too!")
    }
}

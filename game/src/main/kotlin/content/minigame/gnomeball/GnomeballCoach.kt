package content.minigame.gnomeball

import content.activity.treasure_trails.ClueScroll
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Bored
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Scared
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.random

/**
 * The coach shouts at the players and knows all about the history of the game
 */
class GnomeballCoach : Script {

    init {
        npcSpawn("gnome_coach") {
            softTimers.start("gnome_coaching")
        }

        npcTimerStart("gnome_coaching") {
            random.nextInt(MIN_SHOUT, MAX_SHOUT)
        }

        npcTimerTick("gnome_coaching") {
            say(SHOUTS[random.nextInt(SHOUTS.size)])
            random.nextInt(MIN_SHOUT, MAX_SHOUT)
        }

        npcOperate("Talk-to", "gnome_coach") { (target) ->
            if (ClueScroll.challenge(this, target)) {
                return@npcOperate
            }
            npc<Angry>("Run faster! Faster!")
            player<Quiz>("Excuse me?")
            npc<Shock>("Oh, sorry, I didn't notice you there.")
            player<Quiz>("I take it you're a coach?")
            npc<Shock>("That I am. Now get to the point, I'm very busy!")
            topics()
        }
    }

    private suspend fun Player.topics() {
        choice {
            option("What's the History of Gnome ball?") {
                player<Quiz>("What's the history of Gnome ball?")
                history()
            }
            option("Are there any special tactics?") {
                player<Quiz>("Are there any special tactics?")
                tactics()
            }
            option("Does the game bring fame?") {
                player<Quiz>("Does the game bring fame?")
                fame()
            }
            option("Yawn") {
                yawn()
            }
        }
    }

    private suspend fun Player.anythingElse() {
        npc<Quiz>("Anything else?")
        topics()
    }

    private suspend fun Player.history() {
        npc<Angry>("Be more precise, stranger.")
        choice {
            option("How did it all start?") {
                start()
            }
            option("What is the ball made from?") {
                ball()
            }
            option("Those nets are strange.") {
                nets()
            }
        }
    }

    private suspend fun Player.start() {
        player<Quiz>("How did it all start?")
        npc<Neutral>("Strangely enough, by accident.")
        player<Quiz>("Accident?")
        npc<Angry>("Don't interrupt!")
        player<Scared>("Sorry.")
        npc<Neutral>("A great many years ago, before I was even born, there were two young Gnomes. Brothers to be exact.")
        npc<Neutral>("They were always arguing with each other over the most trivial things - who was the faster runner or who was the tallest.")
        npc<Neutral>("One day they were up at the swamp throwing stones at the toads.")
        player<Neutral>("As you do.")
        npc<Neutral>("Yep. You know nothing tastes better than toasted toad?")
        player<Neutral>("Oh, I'm sure")
        npc<Neutral>("Anyway, they decided to compete to see who could kill the most toads. This gradually became a daily game, to which they invited friends and family to join in.")
        npc<Neutral>("It all evolved from there. Creating a playing arena, making up teams and leagues.")
        player<Neutral>("Interesting.")
        anythingElse()
    }

    private suspend fun Player.ball() {
        player<Quiz>("What is the ball made from?")
        npc<Shock>("Toads of course")
        player<Quiz>("Toads?")
        npc<Neutral>("What with the swamp nearby, and their robust skin, there is nothing better to stretch over some common sand.")
        player<Shock>("I'd never have guessed.")
        npc<Neutral>("Well, of course. You humans know nothing!")
        anythingElse()
    }

    private suspend fun Player.nets() {
        player<Quiz>("Those nets are strange.")
        npc<Happy>("Ah, made from the finest thread in all the land.")
        player<Quiz>("And that is?")
        npc<Happy>("Gnome hair.")
        player<Shock>("You're kidding, right?")
        npc<Happy>("I have no time for jokes. It's a serious matter, we go through plenty of nets every day.")
        player<Quiz>("So that's why you don't see many Gnomes with long hair?")
        npc<Neutral>("Exactly.")
        player<Confused>("The world makes sense at last.")
        anythingElse()
    }

    private suspend fun Player.tactics() {
        npc<Angry>("Well of course, like what?")
        choice {
            option("How about in passing?") {
                passing()
            }
            option("How about teamwork?") {
                teamwork()
            }
            option("What about my personal physique?") {
                physique()
            }
            option("Any information would be appreciated!") {
                information()
            }
        }
    }

    private suspend fun Player.passing() {
        player<Quiz>("How about passing?")
        npc<Neutral>("There's the good old one-two tactic.")
        player<Quiz>("And that is?")
        npc<Neutral>("You don't know anything do you? You pass the ball onto a team mate, giving him all the attention of your opposition, and giving you the chance to run further ahead.")
        player<Quiz>("Then what?")
        npc<Neutral>("Well, he passes back to you and you've made an advantage. It's useful in a variety of situations!")
        player<Neutral>("I'll remember that one.")
        anythingElse()
    }

    private suspend fun Player.teamwork() {
        player<Quiz>("How about teamwork?")
        npc<Neutral>("Well, don't forget that you can block the opposition whilst a team mate has the ball. Very useful if you want to stop or slow down anyone approaching him.")
        player<Quiz>("Block for team mates. Got it.")
        anythingElse()
    }

    private suspend fun Player.physique() {
        player<Quiz>("What about my personal physique?")
        npc<Neutral>("You'd look better if you were shorter.")
        player<Neutral>("I meant in regards to scoring more goals!")
        npc<Neutral>("I see. Your agility is important if you want to avoid being tackled, so that would be a good attribute to improve. Also many Gnomes say that being able to attack well with a ranged weapon makes you better at")
        npc<Neutral>("scoring goals.")
        player<Neutral>("I suppose I should go away and work on those skills.")
        npc<Neutral>("Yes, although playing the game itself will improve these skills too. Also you should remember that your distance from the goal affects your chance of scoring, so get close enough and your ranged ability won't matter as")
        npc<Neutral>("much.")
        anythingElse()
    }

    private suspend fun Player.information() {
        player<Neutral>("Any information would be appreciated!")
        npc<Quiz>("Hmm, some general facts?")
        player<Neutral>("Please!")
        npc<Neutral>("OK. Have you noticed the different colour clothes for your opposing Gnomes?")
        player<Neutral>("Nope.")
        npc<Neutral>("The colours correspond to their skill level. The red ones are the professionals. They've been playing since before you were born! The orange ones are in the middle of their careers, whereas the yellow players know very")
        npc<Neutral>("little. Just like you!")
        player<Quiz>("Thanks... Anything else?")
        npc<Neutral>("It's always good to get a group of friends to play with you. That way you can score goals more easily, and if you take it in turns to score the goals you'll all reap the rewards.")
        topics()
    }

    private suspend fun Player.fame() {
        npc<Quiz>("You mean you've never heard of Speedy Sam The Striker or Norda 'Steal Arms' van Druman?")
        player<Neutral>("Afraid not.")
        npc<Shock>("Not even Great Thunder Legs MacKnee?")
        player<Neutral>("Nope.")
        npc<Neutral>("Well, they're all richer than you'll ever be!")
        player<Neutral>("Good for them.")
        npc<Quiz>("Indeed, anything else?")
        topics()
    }

    private suspend fun Player.yawn() {
        player<Bored>("Yawn.")
        npc<Quiz>("I beg your pardon?")
        player<Neutral>("Erm... thanks, catch you later.")
    }

    companion object {
        private const val MIN_SHOUT = 30
        private const val MAX_SHOUT = 70
        private val SHOUTS = listOf(
            "One-Two, One-Two!",
            "There are others to pass to you know",
            "Hey human, get moving!",
            "Pass to your left! Pass now!",
            "Run faster! Don't be so lazy!",
            "Take him out you wuss",
        )
    }
}

package content.activity.beacon_network.keeper

import content.activity.beacon_network.BeaconKeepers.Companion.beaconKeeper
import content.activity.beacon_network.BeaconKeepers.Companion.catspeak
import content.activity.beacon_network.BeaconKeepers.Companion.helps
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory

/**
 * https://runescape.wiki/w/Transcript:Doronbol
 */
class Doronbol : Script {

    init {
        npcOperate("Talk-to", "doronbol_2") {
            if (!catspeak()) {
                npc<Neutral>("Meow?")
                return@npcOperate
            }
            player<Quiz>("Hello, cat. What on earth are you doing here?")
            npc<Happy>("Oh, I'm looking after this beacon for King Roald.")
            player<Quiz>("How's that going for you?")
            chatter()
        }

        npcOperate("Talk-to", "doronbol_3") { (target) ->
            if (!helps("doronbol")) {
                noGossip()
                return@npcOperate
            }
            beaconKeeper(target, farAway = { farAway() }) {
                option<Quiz>("How's it going?") {
                    chatter()
                }
            }
        }
    }

    private suspend fun Player.chatter() {
        npc<Happy>("All's well, life is peaceful, the flowers are blooming, the birds are singing and it's the most lovely of days today.")
        player<Happy>("Wow, you seem very pleased about things!")
        npc<Happy>("I am! I'm so happy, I can't help but wag my tail and bound about recklessly!")
        npc<Happy>("It's nice to have such a high purpose in life and to have earned the trust and affection of such a noble human as King Roald.")
        player<Confused>("Wait - you're a cat, right? Not a dog in disguise?")
        npc<Neutral>("Uh, by 'wag my tail' I meant...um...'purr really loudly'. And, just for the record, I'm, uh, thoroughly indifferent to humans. And aloof. I'm very, very aloof.")
        player<Neutral>("That sounds more like it.")
        npc<Quiz>("Say, you won't repeat what I said before, will you? I wouldn't want any more marks on my cat license.")
        player<Happy>("Don't worry, moggy; your secrets are safe with me.")
        npc<Happy>("Purrrrrrr!")
    }

    private suspend fun Player.farAway() {
        npc<Neutral>("Well, I might be short, but I can see very far indeed. I can tell you how many beacons are lit in either direction.")
        npc<Neutral>("However, if you want to know about beacons beyond that, I'll need the help of a creature whose eyes are even keener than mine.")
        player<Quiz>("What sort of creature is that?")
        npc<Neutral>("A creature that can view the world from above and which is smart enough to report back about what it has discovered.")
        player<Quiz>("Yes, but what sort of creature, exactly?")
        npc<Happy>("Purr...a macaw.")
        player<Quiz>("A macaw?")
        npc<Happy>("Yes, a yummy, delicious macaw. Purr.")
        player<Neutral>("You're just trying to trick me into bringing you a snack, aren't you?")
        npc<Sad>("No, no. Sadly, if you brought me a macaw for the purpose of obtaining information about the beacons, my integrity as a fire tender would demand that I not make brunch of it.")
        if (inventory.contains("macaw_pouch")) {
            player<Neutral>("I see. How very noble.")
        }
    }

    private suspend fun Player.noGossip() {
        if (!catspeak()) {
            npc<Neutral>("Meow?")
            return
        }
        player<Happy>("Hi, there. I was wondering if you could help me.")
        npc<Quiz>("That depends. Can you tell me any interesting stories? It's rather boring around here, you see.")
        player<Happy>("Of course, I can tell you great stories! I'm an amazingly interesting adventurer, don't you know.")
        npc<Angry>("Pshaw! I'm not interested in your boring human stories - I'm interested in some good feline gossip.")
        player<Confused>("Oh, uhh...")
        npc<Neutral>("Oh, never mind; it was asking a lot. If you ever come across any juicy tidbits, do stop by for a chinwag.")
        statement("Doronbol will only help you after you have completed <blue>A Tail of Two Cats<black>.")
    }
}

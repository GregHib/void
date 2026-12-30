package content.minigame.mobilising_armies

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Shifty
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * The junior cadets around the command centre. Until Junior Cadet Mal's training is over they only send the player
 * back to him (footage, July 2009).
 */
class JuniorCadets : Script {

    init {
        npcOperate("Talk-to", "junior_cadet_boff*") {
            if (training("sir")) {
                return@npcOperate
            }
            player<Quiz>("Hello. What do you do here?")
            npc<Happy>("Me? I'm the best junior cadet you'll ever find! Cream of the crop!")
            player<Neutral>("Prove it.")
            npc<Neutral>("I don't need to. It's as sure as eggs.")
            player<Quiz>("Arrogant much?")
            npc<Quiz>("Annoying much?")
            player<Quiz>("Time-wasting much?")
            npc<Quiz>("Duh! Much?")
            player<Quiz>("What?")
        }

        npcOperate("Talk-to", "junior_cadet_finda*") {
            if (training("ma'am")) {
                return@npcOperate
            }
            player<Quiz>("Hi. You look quite important. What do you do here?")
            npc<Shifty>("Shhh, they're watching!")
            player<Quiz>("What? Who?")
            npc<Shifty>("There are secret agents everywhere. Trust no-one!")
            player<Quiz>("Why, what's the matter?")
            npc<Shifty>("Such a conspiracy like you wouldn't imagine. I believe this place is the source, as I shall soon find out.")
            player<Neutral>("Okay...")
            npc<Shifty>("I've said too much. Please - go on your way.")
        }

        npcOperate("Talk-to", "junior_cadet_grimeface*") {
            if (training("sir")) {
                return@npcOperate
            }
            player<Quiz>("Hi. It looks like you're planning a complex battle?")
            npc<Neutral>("We talking tactics. Trying to make tactic that beat any opponent.")
            player<Neutral>("That sounds somewhat impossible.")
            npc<Neutral>("Nothing impossible. Nothing at all.")
            player<Quiz>("So, what's the tactic?")
            npc<Neutral>("I can tell, but remember it a work in progress.")
            player<Neutral>("Of course, I understand.")
            npc<Neutral>("Okay. The plan start with running at them.")
            player<Quiz>("Running at them?")
            npc<Neutral>("Yes, and shout 'Die, die!' at top of our voices. Then, when the enemy least expects, we do what they least expect.")
            player<Quiz>("And that is?")
            npc<Happy>("Attack them!")
            player<Neutral>("Hmmm, that sounds rather basic and predictable, but good luck.")
        }

        npcOperate("Talk-to", "junior_cadet_nirol*") {
            if (training("sir")) {
                return@npcOperate
            }
            player<Quiz>("Hello. What do you do here?")
            npc<Neutral>("I'm the token gnome round here at the moment. Most officers think I'm here to to make drinks and serve gnome snacks.")
            player<Neutral>("It's a start, I guess.")
            npc<Neutral>("Pfft. Just you wait till my gnome unit comes back from battle, then I'll show 'em.")
            player<Neutral>("Good luck with that.")
        }

        npcOperate("Talk-to", "junior_cadet_bertol*") {
            if (training("sir")) {
                return@npcOperate
            }
            player<Quiz>("Hello, what's your job?")
            npc<Neutral>("One of upmost importance.")
            player<Quiz>("Which is?")
            if (equipment.items.any { it.id.startsWith("ham_") }) {
                npc<Neutral>("Well, I see from your clothes that you're a member of H.A.M. I am too.")
                ham()
                return@npcOperate
            }
            npc<Neutral>("It's so incredibly top-secret that I'd have to kill you if you found out.")
            if (equipped(EquipSlot.Ring).id == "ring_of_charos_a") {
                choice {
                    option<Neutral>("Best I not prod further, then.")
                    option("I can keep a secret. (Charm.)") {
                        player<Neutral>("I can keep a secret.")
                        npc<Neutral>("Very well. I'm a member of H.A.M.")
                        ham()
                    }
                }
                return@npcOperate
            }
            player<Neutral>("I can keep a secret.")
            npc<Neutral>("The knowledge alone would fry your little brain.")
            player<Neutral>("I doubt it.")
            npc<Neutral>("It so would!")
            player<Neutral>("Wouldn't.")
            npc<Neutral>("Would.")
            player<Neutral>("Wouldn't.")
            npc<Neutral>("Would.")
            player<Neutral>("Wouldn't times ten!")
            npc<Neutral>("Would times infinity!")
            player<Neutral>("Prove it.")
            npc<Neutral>("Okay, I'm under cover as...ah you almost had me, there.")
            player<Neutral>("Ah, so close!")
        }
    }

    /**
     * @return whether the player is still in Junior Cadet Mal's training and was sent back to him
     */
    private suspend fun Player.training(address: String): Boolean {
        if (get("mobilising_armies_tutorial", 0) >= MobilisingArmiesTutorial.FINISHED) {
            return false
        }
        player<Neutral>("Excuse me, $address.")
        npc<Neutral>("You're the one who helped Junior Cadet Mal in battle. Impressive. You should continue working with him.")
        return true
    }

    private suspend fun Player.ham() {
        choice {
            option<Quiz>("What's H.A.M.?") {
                npc<Neutral>("It stands for 'Humans Against Monsters': a group keen on enforcing that humans are all that belongs on RuneScape.")
                ham()
            }
            option<Quiz>("What's H.A.M. got to do with this command centre?") {
                npc<Neutral>("Open your eyes! It's crawling with all manner of disgusting creatures. At least they've got one thing right - humans are officers rather than grunts.")
                player<Quiz>("But what can H.A.M. do about it?")
                npc<Neutral>("My friend, I'm on a mission to stop it all - by any means necessary.")
                choice {
                    option<Neutral>("I wish you good luck.") {
                        npc<Neutral>("Thanks. I can assure you that I'll need no luck with the ingenuity of my plans.")
                    }
                    option<Neutral>("How awful.") {
                        npc<Neutral>("There's nothing awful about my mission.")
                        player<Neutral>("I disagree. Give me one reason why I shouldn't head to an officer and tell them of your secret agenda.")
                        npc<Neutral>("Do as you wish. He'll never believe some stranger over a cadet.")
                        player<Neutral>("You mean junior cadet.")
                        npc<Neutral>("How observant of you.")
                    }
                }
                ham()
            }
            option<Quiz>("What have you done while undercover?") {
                npc<Happy>("Plenty! Spreading rumours, sabotaging special units; recently, I've hit upon mixing up the battle orders so commanders end up travelling to the wrong destinations! He he.")
                player<Neutral>("Cunning.")
                ham()
            }
            option<Neutral>("I've heard enough.") {
                npc<Neutral>("Fine by me.")
            }
        }
    }
}

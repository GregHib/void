package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

class Gamfred : Script {

    init {
        npcOperate("Claim-Shield", "gamfred") {
            player<Quiz>("May I have a shield please?")
            claimShield()
        }

        npcOperate("Talk-to", "gamfred") {
            npc<Neutral>("Ello there. I'm Gamfred, the engineer in this here guild. Have you seen my catapult?")
            choice {
                option<Happy>("That's not a catapult, it's a large crossbow.") {
                    npc<Angry>("WHAT!? I'll have you know that is the finest piece of dwarven engineering for miles around! How DARE you insult my work!")
                }
                option<Happy>("Yes, beautiful piece of engineering.") {
                    npc<Happy>("Nice to meet someone who appreciates fine work, have you tried it out yet?")
                    choice {
                        option<Happy>("Yes.") {
                            feedback()
                        }
                        option<Quiz>("No, how do I do that?") {
                            instructions()
                        }
                    }
                }
                option<Quiz>("No, where is it?") {
                    npc<Confused>("Are ye blind lad? Tis over there in the next room with me assistant working it!")
                }
                option<Happy>("Bye!") {
                    npc<Happy>("Come back soon! My catapult needs more test subjects.")
                }
            }
        }
    }

    private suspend fun Player.feedback() {
        npc<Quiz>("What did you think?")
        choice {
            option<Neutral>("It was ok I guess.") {
                npc<Sad>("Well I guess not everyone will like it.")
            }
            option<Happy>("It was fun!") {
                npc<Happy>("Glad ta hear it. Try it again sometime. We have more tests to run.")
            }
            option<Neutral>("I didn't like it.") {
                npc<Sad>("Well I guess not everyone will like it. But give it another chance before you go.")
            }
            option<Quiz>("May I have a shield please?") {
                claimShield()
            }
        }
    }

    private suspend fun Player.instructions() {
        npc<Neutral>("Well ye take the big defence shield in both hands and watch the catapult. My assistant will fire different things at you and you need to defend against them. To see what might be coming your way and which defensive mode to choose, see the poster on the wall.")
        choice {
            option<Quiz>("May I have a shield please?") {
                claimShield()
            }
            option<Sad>("Sounds boring.") {
                npc<Neutral>("Your loss...")
            }
        }
    }

    private suspend fun Player.claimShield() {
        if (inventory.contains("defensive_shield") || equipped(EquipSlot.Shield).id == "defensive_shield") {
            npc<Happy>("Silly muffin, you have one already!")
            return
        }
        npc<Happy>("Of course!")
        if (!inventory.add("defensive_shield")) {
            npc<Neutral>("Muffin, make some room in your inventory first!")
            return
        }
        item("defensive_shield", "The dwarf hands you a large shield.")
    }
}

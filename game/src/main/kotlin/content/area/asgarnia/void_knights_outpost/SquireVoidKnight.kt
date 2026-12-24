package content.area.asgarnia.void_knights_outpost

import content.entity.npc.shop.openShop
import content.entity.obj.ship.boatTravel
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Bored
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.Shifty
import content.entity.player.dialogue.type.ChoiceOption
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.Tile

class SquireVoidKnight : Script {
    init {
        npcOperate("Talk-to", "squire_rangeshop_pest_control,squire_blacksmith_pest_control,squire_runeshop_pest_control,void_knight_general_store") { (target) ->
            npc<Neutral>("Hi, how can I help you?")
            choice {
                option("What do you have for sale?") {
                    openShop(target.def["shop"])
                }
                option<Neutral>("I'm fine thanks.")
            }
        }

        npcOperate("Talk-to", "squire*pest_control,void_knight*pest_control,jessika_pest_control,terry_gord_spawn_pest_control,mariah_spawn_pest_control") { (target) ->
            if (target.id == "squire_instance_pest_control") return@npcOperate // Handled by the Pest Control match
            npc<Neutral>("Hi, how can I help you?")
            choice {
                if (target.id != "squire_ship_island_pest_control") {
                    option<Quiz>("Who are you?") {
                        when (target.id) {
                            "jessika_pest_control" -> npc<Happy>("I'm Jessika. I'm a mage from the Wizards' Tower, doing research on pests.")
                            "terry_gord_pest_control" -> {
                                npc<Bored>("I'm Terry.")
                                player<Confused>("Are you a Void Knight?")
                                npc<Angry>("No. I want to be. My father was, but when he died fighting the pests, my mother forbade me from joining up.")
                            }
                            "mariah_spawn_pest_control" -> {
                                npc<Bored>("I'm a girlfriend of one of the Void Knights. I come here from Falador to visit him when I get time off work.")
                            }
                            "void_knight_3_pest_control" -> {
                                npc<Neutral>("This is our outpost. From here we send launches out to the nearby islands to beat back the invaders.")
                                choice {
                                    option<Quiz>("What invaders?") {
                                        npc<Neutral>("Recently there have been breaches into our realm from somewhere else, and strange creatures have been pouring through. We can't let that happen, and we'd be very grateful if you'd help us.")
                                        choice("Select an Option") {
                                            howCanIHelp()
                                            option<Neutral>("Sorry, but I can't.")
                                        }
                                    }
                                    howCanIHelp()
                                    option<Neutral>("Good luck with that.")
                                }
                            }
                            else -> {
                                npc<Neutral>("I'm a Squire for the Void Knights.")
                                player<Quiz>("The who?")
                                npc<Happy>("The Void Knights, they are great warriors of balance who do Guthix's work here in Gielinor.")
                                choice {
                                    option<Quiz>("Wow, can I join?") {
                                        npc<Sad>("Entry is strictly invite only, however we do need help continuing Guthix's work.")
                                        choice {
                                            kindOfWork()
                                            option<Neutral>("Good luck with that.")
                                        }
                                    }
                                    kindOfWork()
                                    whatsGielinor()
                                    option<Shifty>("Uh huh, sure.")
                                }
                            }
                        }
                    }
                }
                when (target.id) {
                    "squire_ship_island_pest_control" -> {
                        option<Neutral>("I'd like to go back to Port Sarim please.") {
                            npc<Neutral>("Ok, but please come back soon and help us.")
                            travelFrom()
                        }
                    }
                    "squire_port_sarim" -> {
                        option("Where does this ship go?") {
                            npc<Neutral>("To the Void Knight outpost. It's a small island just off Karamja.")
                            choice {
                                option<Neutral>("I'd like to go to your outpost.") {
                                    npc<Neutral>("Certainly, right this way.")
                                    travelTo()
                                }
                                option("That's nice.")
                            }
                        }
                        option<Neutral>("I'd like to go to your outpost.") {
                            npc<Neutral>("Certainly, right this way.")
                            travelTo()
                        }
                    }
                    "squire_veteran_pest_control", "squire_intermediate_pest_control", "squire_novice_pest_control" -> {
                        option<Quiz>("What's going on here?") {
                            npc<Neutral>("This is where we launch our landers to combat the invasion of the nearby islands. You'll see three landers - one for novice, intermediate and veteran adventurers. Each has a different difficulty, but they therefore offer")
                            npc<Neutral>("varying rewards.")
                            player<Quiz>("And this lander is...?")
                            when (target.id) {
                                "squire_veteran_pest_control" -> npc<Neutral>("The veteran.")
                                "squire_intermediate_pest_control" -> npc<Neutral>("The intermediate.")
                                "squire_novice_pest_control" -> npc<Neutral>("The novice.")
                            }
                            player<Quiz>("So how do they work?")
                            npc<Neutral>("Simple. We send a lander out every three minutes, however we need at least five volunteers or it's a suicide mission. The lander can only hold a maximum of twenty five people though, so we do send them out early if they")
                            npc<Neutral>("get full. If you'd be willing to help us then just wait in the lander and we'll launch it as soon as it's ready. However you will need a combat level of 100 to use this lander.")
                        }
                    }
                    else -> {
                        option<Quiz>("What is this place?") {
                            npc<Happy>("This is is the Void Knight Outpost. The Void Knights keep us all safe from the pests that are trying to invade. You should talk to one of them if you want to know more.")
                        }
                    }
                }
                option<Neutral>("I'm fine thanks.")
            }
        }

        npcOperate("Travel", "squire_port_sarim") {
            travelTo()
        }

        npcOperate("Travel", "squire_ship_island_pest_control") {
            travelFrom()
        }
    }

    private suspend fun Player.travelTo() {
        boatTravel("port_sarim_to_ape_atoll", 10, Tile(2663, 2676, 1))
        statement("The ship arrives at the Void Knight outpost.")
    }

    private suspend fun Player.travelFrom() {
        boatTravel("ape_atoll_to_port_sarim", 10, Tile(3041, 3198, 1))
        statement("The ship arrives at the Port Sarim.")
    }

    private fun ChoiceOption.howCanIHelp() {
        option<Quiz>("How can I help?") {
            npc<Neutral>("We send launchers from our outpost to the nearby islands. If you go and wait in the lander there that'd really help.")
        }
    }

    private fun ChoiceOption.kindOfWork() {
        option<Quiz>("What kind of work?") {
            npc<Neutral>("Ah well you see we try to keep Gielinor as Guthix intended, it's very challenging. Actually we've been having some problems recently, maybe you could help us?")
            choice {
                option<Quiz>("What's the problem?") {
                    npc<Sad>("Well the order has become quite diminished over the years, it's a very long process to learn the skills of a Void Knight. Recently there have been breaches into our realm from somewhere else, and strange creatures have been")
                    npc<Sad>("pouring through. We can't let that happen, and we'd be very grateful if you'd help us.")
                    choice {
                        howCanIHelp()
                        option<Neutral>("Sorry, but I can't.")
                    }
                }
                whatsGielinor()
                option("I'd rather not, sorry.")
            }
        }
    }

    private fun ChoiceOption.whatsGielinor() {
        option<Quiz>("What's 'Gielinor'?") {
            npc<Neutral>("It is the name that Guthix gave to this world, so we honour him with its use.")
        }
    }
}

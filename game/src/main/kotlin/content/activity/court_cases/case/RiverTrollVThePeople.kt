package content.activity.court_cases.case

import content.activity.court_cases.CourtCase
import content.activity.court_cases.CourtCases
import content.activity.court_cases.CourtTrial
import content.activity.court_cases.Verdict
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * River troll v. The People. https://runescape.wiki/w/Transcript:River_troll_v._The_People
 */
class RiverTrollVThePeople :
    Script,
    CourtCase {

    init {
        CourtTrial.cases[CASE] = this

        npcOperate("Talk-to", "court_river_troll") {
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            npc<Neutral>("court_river_troll", "I dunno what the problem is")
        }
    }

    override fun evidence(player: Player) = listOf("Raw fish.", "Spinach rolls.", "Half-key.")

    override fun witnesses(player: Player) = listOf("River troll.", "Arresting officer.")

    override suspend fun Player.opening() {
        player<Neutral>("Thank you, Your Honour. Members of the Jury, I am going to present evidence that decisively proves this river troll is not only a litterbug, but a genuine menace to the Catherby community.")
    }

    override suspend fun Player.present(index: Int) {
        when (index) {
            1 -> rawFish()
            2 -> spinachRolls()
            3 -> halfKey()
        }
    }

    override suspend fun Player.examine(index: Int) {
        val side = if (CourtCases.prosecuting(this)) "Prosecution" else "Defence"
        when (index) {
            1 -> {
                player<Neutral>("The $side calls the river troll.")
                riverTroll()
            }
            2 -> {
                player<Neutral>("The $side calls the arresting officer.")
                arrestingOfficer()
            }
        }
    }

    private suspend fun Player.rawFish() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen, if I could draw your attention to Prosecution Evidence #1: A raw fish.")
            statement("The Prosecution presents a raw fish as evidence.")
            choice("What do you want to say?") {
                option("The accused was found eating this fish.") {
                    player<Neutral>("The accused was found eating this fish. You can imagine what happens next: it finishes the fish, chucks it over its shoulder and then munches on another one.")
                    CourtTrial.juryUnsure(this)
                }
                option("It's a smelly fish.") {
                    player<Neutral>("This is a very smelly fish. I wouldn't eat it, I think it's gone off. Trolls have no sense of smell - that's a fact - so it must be the troll's.")
                    CourtTrial.juryDisagrees(this)
                }
                option("This was one of the several fish found at the scene of the crime.") {
                    player<Neutral>("This was one of several fish found at the scene of the crime. They were strewn about in a messy manner, and the river troll was munching on them and littering the beach with its dinner, with little or no regard for the community.")
                    CourtTrial.juryAgrees(this)
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen, if I could draw your attention to Prosecution Evidence #1: A raw fish.")
        statement("The Prosecution presents a raw fish as evidence.")
        choice("What do you want to say?") {
            option("The accused was found eating this fish.") {
                player<Neutral>("The accused was found eating this fish. It's not entirely surprising, it's a river troll after all, and fish wash up on the shore all the time. Some adventurers even drop fish just to make room in their backpack. Do I see them in the courtroom today? Of course not, and this river troll could just as easily have been disposing of their litter, rather than making its own.")
                CourtTrial.juryAgrees(this)
            }
            option("It's a smelly fish.") {
                player<Neutral>("It's a smelly fish. You'd have to be some kind of monster to eat this. Uh, except the Defendant, who is a monster of the very highest calibre!")
                CourtTrial.juryDisagrees(this)
            }
            option("Oh gosh, a fish found on the beach. What a shocker!") {
                player<Neutral>("Oh gosh! A fish found near the sea? What a shocker!")
                player<Neutral>("Really, can this be used as evidence of littering?")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.spinachRolls() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: Spinach rolls.")
            statement("The Prosecution presents some spinach rolls as evidence.")
            choice("What do you want to say?") {
                option("These were found next to the suspect.") {
                    player<Neutral>("These spinach rolls were found near the suspect when he was arrested. They're soggy and smell of rotting spinach. Would you appreciate getting a whiff of these during a stroll along the beach?")
                    CourtTrial.juryAgrees(this)
                }
                option("These are not a common food for trolls.") {
                    player<Neutral>("Spinach rolls aren't commonly eaten by trolls. What can we assume, then? This is a troll that will eat anything at all, without discrimination. It might even eat your cats or pet rocks.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Ick...spinach.") {
                    player<Neutral>("Ick...spinach. Why would anyone eat this?")
                    CourtTrial.juryUnsure(this)
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: Spinach rolls.")
        statement("The Prosecution presents some spinach rolls as evidence.")
        choice("What do you want to say?") {
            option("This was found next to the troll.") {
                player<Neutral>("The spinach rolls were found next to my client when it was arrested. That doesn't mean he was littering; his troll nostrils may have found the spinach roll-smell quite enticing. Who can tell?")
                CourtTrial.juryDisagrees(this)
            }
            option("This is not a common food for trolls.") {
                player<Neutral>("Spinach rolls aren't eaten by trolls, as they're carnivores. It seems highly unlikely that this was dropped by my client.")
                CourtTrial.juryAgrees(this)
            }
            option("Ick...spinach.") {
                player<Neutral>("Ick...spinach! It makes me nauseous.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.halfKey() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen, if I could draw your attention to Prosecution Evidence #3: A half-key.")
            statement("The Prosecution presents a half-key as evidence.")
            choice("What would you like to say?") {
                option("It's a half of a key.") {
                    player<Neutral>("It's half of a key. This could be the key to even more mess on the beaches of Catherby, and more hassle for its citizens.")
                    CourtTrial.juryDisagrees(this)
                }
                option("This is yet more junk dropped on the beach.") {
                    player<Neutral>("This is an example of yet more junk dropped on the beach. Since it was found near to the troll, it is very likely that it was dropped by it.")
                    CourtTrial.juryAgrees(this)
                }
                option("This was found near the river troll.") {
                    player<Neutral>("The half-key was found near to the river troll when it was arrested. I can't think of a reason for a troll to own a half-key, but that makes me all the more suspicious.")
                    CourtTrial.juryUnsure(this)
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen, if I could draw your attention to Prosecution Evidence #3: A half-key.")
        statement("The Prosecution presents a half-key as evidence.")
        choice("What would you like to say?") {
            option("It's just half of a key.") {
                player<Neutral>("It's just half a key. It's about as useful as half a spade, half an idea or half-told joke. What use could a troll have with it?")
                CourtTrial.juryUnsure(this)
            }
            option("Yet more junk dropped on the beach.") {
                player<Neutral>("This is just an example of junk dropped on the beach. Since the Prosecution has failed to pin any of the other litter on my client, why should this half-key be any different?")
                CourtTrial.juryDisagrees(this)
            }
            option("This was found next to the river troll.") {
                player<Neutral>("The half-key was found next to the river troll when it was arrested. I repeat, the key was NEXT to the river troll, not in the troll's possession. What would a troll want with a key, anyway? River trolls live under bridges and eat goats. This can only have been dropped by the hundreds of adventurers who use Catherby as a thoroughfare.")
                CourtTrial.juryAgrees(this)
            }
        }
    }

    private suspend fun Player.riverTroll() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("Littering.") {
                        player<Quiz>("Do you know why you're on trial?")
                        npc<Neutral>("court_river_troll", "Der hoomans fink I too messy.")
                        player<Quiz>("Do you sometimes leave your belongings behind you?")
                        npc<Neutral>("court_river_troll", "Uh, guess so. I get distracted by fishies an' dem shiny boxes.")
                        player<Neutral>("Aha! The river troll admits to littering!")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Catherby.") {
                        player<Quiz>("Why do you hang around Catherby?")
                        npc<Neutral>("court_river_troll", "Cath'by my home. De nasty hoomans come in wiv der pointy sticks and annoy me.")
                        player<Quiz>("Couldn't you talk to the 'hoomans' and reason with them?")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("The fishes.") {
                        player<Quiz>("Why do you sometimes harass fishermen?")
                        npc<Neutral>("court_river_troll", "De fishmen is stealin' my fishes! Der fishes are in my home and dey are mine.")
                        player<Quiz>("What makes you think that they are yours?")
                        npc<Neutral>("court_river_troll", "What is in my home is mine. When I go in hooman homes, they hit me wiv sticks when I take their food.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("That's all, for now.") {
                        player<Neutral>("That's all, for now. Thank you.")
                        asking = false
                    }
                }
                continue
            }
            choice("Ask about:") {
                option("Littering.") {
                    player<Quiz>("Do you know why you're on trial?")
                    npc<Neutral>("court_river_troll", "Der hoomans fink I too messy.")
                    player<Quiz>("But you aren't messy, are you?")
                    npc<Neutral>("court_river_troll", "Uh, is messy when you leave lots of fish an' stuff about?")
                    player<Neutral>("Yeeees.")
                    npc<Neutral>("court_river_troll", "Then yes, I is very messy.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Catherby.") {
                    player<Quiz>("Why do you hang around Catherby?")
                    npc<Neutral>("court_river_troll", "Cath'by my home. De nasty hoomans come in wiv der pointy sticks and annoy me.")
                    player<Quiz>("Then you are just attempting to defend your home?")
                    npc<Neutral>("court_river_troll", "Dat's right.")
                    player<Neutral>("I think the Members of the Jury would surely agree: if someone came into your home with pointy sticks, you would behave in a similar manner!")
                    CourtTrial.juryAgrees(this)
                }
                option("The fishes.") {
                    player<Quiz>("Why do you sometimes harass fishermen?")
                    npc<Neutral>("court_river_troll", "Dey is stealin my fhishes! Der fishes are in my home and dey are mine.")
                    player<Quiz>("Er, so you believe the fishermen are stealing from you?")
                    npc<Neutral>("court_river_troll", "Dat right! Dey is stealin de fishes I eat. Dey take so much I gets big hungry.")
                    player<Quiz>("Can we blame a starving troll for protecting its only food source?")
                    CourtTrial.juryAgrees(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.arrestingOfficer() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("The arrest.") {
                        player<Quiz>("Could you tell me about the arrest?")
                        npc<Neutral>("court_arresting_officer", "We 'ad some reports of a disturbance on Catherby beach. So, we went on troll patrol and when we got there, no one was around 'cept this one. It was surrounded by junk, and we'd had reports of it harassin' fishermen. We booked it for littering, since that was the best we could do.")
                        player<Quiz>("Because you saw it dropping some of the trash?")
                        npc<Neutral>("court_arresting_officer", "No, the whole beach was covered in junk. It was just sitting near some of it, and it seemed likely that it dropped it.")
                        player<Quiz>("Um, but you didn't see it drop the trash?")
                        npc<Neutral>("court_arresting_officer", "Nah")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("Previous reports.") {
                        player<Quiz>("This isn't the first time you've had complaints about the river troll, is it?")
                        npc<Neutral>("court_arresting_officer", "No, it isn't. We've had numerous complaints of harassment filed by fishermen, but no proof. This is the first time we have 'ad anything concrete enough to bring it into custody.")
                        player<Neutral>("So, a long-time criminal is finally brought to justice!")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Catherby.") {
                        player<Quiz>("Catherby is a very busy beach isn't it?")
                        npc<Neutral>("court_arresting_officer", "The most popular fishing location in the world, so they tell me. So, yes, it is very busy.")
                        player<Neutral>("These disturbances must really affect the town's business.")
                        npc<Neutral>("court_arresting_officer", "Yeah, definitely. That's why the community was keen to bring the case to court.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("That's all, for now.") {
                        player<Neutral>("That's all, for now. Thank you.")
                        asking = false
                    }
                }
                continue
            }
            choice("Ask about:") {
                option("The arrest.") {
                    player<Quiz>("Could you tell me about the arrest?")
                    npc<Neutral>("court_arresting_officer", "We went on patrol on Catherby beach after receiving tips that a troll was being a nuisance in the area. When we got there, no one was around 'cept this one. The troll was surrounded by fish heads and the like, so we booked it for littering. 'Twas the best we could do.")
                    player<Quiz>("But did you see it drop any of the trash?")
                    npc<Neutral>("court_arresting_officer", "Nah, the whole beach was covered with junk, it was just sitting near some of it. It seemed likely that it dropped it.")
                    player<Quiz>("But let me make this clear to the Jury: you didn't see it drop the trash?")
                    npc<Neutral>("court_arresting_officer", "No.")
                    CourtTrial.juryAgrees(this)
                }
                option("Previous reports.") {
                    player<Quiz>("Is this the first time you've had complaints about the river troll?")
                    npc<Neutral>("court_arresting_officer", "No, at all. We've had more complaints than you could shake a fishing rod at. This is the first time we've had enought evidence to bring charges against it, though.")
                    player<Quiz>("So, you're framing my client to meet the needs of some territorial fishermen?")
                    npc<Neutral>("court_arresting_officer", "No, I don't think you quite understand. We've built a genuine case against your client for littering and disturbing the peace. We don't frame nobody.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Catherby.") {
                    player<Quiz>("Catherby is a very busy beach isn't it?")
                    npc<Neutral>("court_arresting_officer", "The most popular fishing location in the world, so they tell me. So, yes, it is very busy.")
                    player<Neutral>("In areas with lots of adventurers, there must be a lot of garbage dropped on the ground.")
                    npc<Neutral>("court_arresting_officer", "Yeah, I suppose so.")
                    player<Neutral>("Then it's highly likely that the litter wasn't the river troll's! Adventurers simply dumped trash all over its home.")
                    CourtTrial.juryAgrees(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    override suspend fun Player.summary(verdict: Verdict) {
        if (CourtCases.prosecuting(this)) {
            if (verdict == Verdict.Won) {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant littered on the beach of Catherby and is a menace to its community. This time he littered in Catherby. What if, next time, it's littering in your schools, your hospitals or your homes?")
            } else {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have tried very hard to link the Defendant to the crime. This time he littered in Catherby. What if, next time, it's littering in your schools, your hospitals or your homes?")
            }
            npc<Neutral>("court_judge", "Very well. Now, the Defence may present their case.")
            return
        }
        if (verdict == Verdict.Won) {
            player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regard to these crimes. This troll's home and food source are being invaded on a daily basis. The Prosecution have provide no proof that it was littering at all! It's time we all stopped trolling the troll.")
        } else {
            player<Neutral>("Ladies and Gentleman of the Jury, I have presented compelling evidence that the Defendant is being framed for these crimes. Just because there was some junk next to him doesn't mean it put it there.")
        }
        npc<Neutral>("court_judge", "I believe we've heard enough.")
    }

    override suspend fun Player.opposition() {
        if (CourtCases.prosecuting(this)) {
            defence()
            return
        }
        prosecution()
    }

    private suspend fun Player.prosecution() {
        npc<Neutral>("court_prosecutor", "Members of the Jury, I am going to present evidence that decisively proves this river troll is a littering menace to the Catherby community.")
        npc<Neutral>("court_prosecutor", "First, I present the spinach rolls. These were found near the suspect when he was arrested. They're soggy and smell of rotting spinach. Would you appreciate getting a whiff of these during a stroll along the beach?")
        statement("The Prosecution presents the spinach rolls as evidence.")
        npc<Neutral>("court_prosecutor", "Second, I present the raw fish. The suspect was munching on this when he was arrested. It's probable he took this from some poor fisherman.")
        statement("The Prosecution presents the raw fish as evidence.")
        npc<Neutral>("court_prosecutor", "The Prosecution calls the arresting officer.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_prosecutor", "You arrested this river troll, did you not?")
        npc<Neutral>("court_arresting_officer", "I did. We had reports of a disturbance on the beach. When we arrived it was deserted, 'cept for him.")
        npc<Quiz>("court_prosecutor", "What was the state of the beach when you arrested the river troll?")
        npc<Neutral>("court_arresting_officer", "It was a litter-al mess. The troll was sat on a pile of junk, as was listed in the report.")
        npc<Neutral>("court_arresting_officer", "It even got fish juice on me uniform! I was fumin'.")
        npc<Neutral>("court_prosecutor", "The Prosecution calls the river troll.")
        CourtTrial.stand(this, 1)
        npc<Quiz>("court_prosecutor", "Do you know why you are on trial?")
        npc<Neutral>("court_river_troll", "Der hoomans fink I too messy.")
        npc<Quiz>("court_prosecutor", "Do you sometimes leave your belongings behind you?")
        npc<Neutral>("court_river_troll", "Uh, guess so. I get distracted by fishies an' dem shiny boxes.")
        npc<Neutral>("court_prosecutor", "Aha! The river troll admits to littering!")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that's enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_prosecutor", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant littered the beaches of Catherby.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_prosecutor", "This time he littered the beaches of Catherby. What if, next time, it's littering in your schools, your hospitals, or your homes?")
    }

    private suspend fun Player.defence() {
        npc<Neutral>("court_defender", "Members of the Jury, I am going to present you with evidence that decisively proves this river troll is innocent. The Prosecution has presented the raw fish as evidence of littering. My client was found eating this fish. It's not entirely surprising - he is a river troll after all - and fish wash up on the shore all the time. Some adventurers even drop fish just to make room in their backpack. Do I see them in the courtroom today? Of course not, and this river troll could just as easily have been disposing of their litter, rather than making its own. To respond to the evidence presented in the form of spinach rolls. Spinach rolls are not commonly eaten by river trolls. As you'd expect from their name, river trolls prefer to scout rivers for fish, eels and other slimy creatures. In short, they are carnivores and hate the taste of spinach. The half-key evidence presented by the Prosecution doesn't stand up to scrutiny. The half-key was found next to the river troll when it was arrested. I repeat, the key was NEXT to the troll, not in the troll's possession. What would a troll want with a key, anyway? River trolls live under bridges and eat goats. This can only have been dropped by the hundreds of adventurers who use Catherby as a thoroughfare. The Defence calls the river troll.")
        CourtTrial.stand(this, 1)
        npc<Quiz>("court_defender", "Why do you hang about Catherby?")
        npc<Neutral>("court_river_troll", "Cath'by my home. De nasty hoomans come in wiv pointy sticks and annoy me.")
        npc<Quiz>("court_defender", "Then you are just defending your home?")
        npc<Neutral>("court_river_troll", "Dat's right.")
        npc<Neutral>("court_defender", "I think you would surely agree: if someone came into your home with pointy sticks, you would behave in a corresponding manner.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_defender", "The Defence calls the arresting officer.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_defender", "Catherby is a very busy beach isn't it?")
        npc<Neutral>("court_arresting_officer", "The most popular fishing location in the world, an' we're proud of it!")
        npc<Neutral>("court_defender", "In areas with lots of adventurers, there must be a lot of garbage dropped on the ground.")
        npc<Neutral>("court_arresting_officer", "Yeah, I suppose so.")
        npc<Neutral>("court_defender", "Then it's highly likely that the litter wasn't the river troll's! Humans just dumped trash all over the troll's home.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that's enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_defender", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regard to these crimes. My client's home is invaded on a daily basis by fishermen and women.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_defender", "This river troll is simply defending its food source and home; if any littering is being done, it's being done by the hundreds of people who visit Catherby. It's time to stop trolling the troll.")
    }

    companion object {
        private const val CASE = 2
    }
}

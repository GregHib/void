package content.activity.court_cases.case

import content.activity.court_cases.CourtCase
import content.activity.court_cases.CourtCases
import content.activity.court_cases.CourtTrial
import content.activity.court_cases.Fingerprints
import content.activity.court_cases.Verdict
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Drunk
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Laugh
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name

/**
 * Drunken Dwarf v. The People.
 * https://runescape.wiki/w/Transcript:Drunken_Dwarf_v._The_People
 */
class DrunkenDwarfVThePeople :
    Script,
    CourtCase {

    init {
        CourtTrial.cases[CASE] = this

        npcOperate("Talk-to", "drunken_dwarf") {
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            npc<Drunk>("drunken_dwarf", "'Allo matey! I di'nt do nuffin'.")
        }
    }

    override fun evidence(player: Player) = listOf("Fingerprint.", "Beer glass.", "Kebab.")

    override fun witnesses(player: Player) = listOf("Drunken Dwarf.", "Victim.", "Kebab seller.")

    override suspend fun Player.opening() {
        player<Neutral>("Thank you, Your Honour. Members of the Jury, I am going to present evidence that decisively proves the Drunken Dwarf behaved indecently in an inebriated state, and that he attacked an innocent citizen.")
    }

    override suspend fun Player.present(index: Int) {
        when (index) {
            1 -> fingerprint()
            2 -> beerGlass()
            3 -> kebab()
        }
    }

    override suspend fun Player.examine(index: Int) {
        when (index) {
            1 -> {
                player<Neutral>("The ${side()} calls the Drunken Dwarf.")
                drunkenDwarf()
            }
            2 -> {
                player<Neutral>("The ${side()} calls the victim.")
                victim()
            }
            3 -> {
                player<Neutral>("The ${side()} calls the kebab seller.")
                kebabSeller()
            }
        }
    }

    private fun Player.side() = if (CourtCases.prosecuting(this)) "Prosecution" else "Defence"

    private suspend fun Player.fingerprint() {
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: A fingerprint found on a rock at the scene of the crime.")
        val prosecuting = CourtCases.prosecuting(this)
        if (!Fingerprints.matched(this)) {
            player<Confused>("You'll, uh, see a fingerprint. It's kind of swirly. It could be ${if (prosecuting) "the dwarf's" else "anyone's fingerprint"}!")
            CourtTrial.juryDisagrees(this)
            return
        }
        if (prosecuting) {
            player<Neutral>("You can see clearly that this fingerprint is none other than the Drunken Dwarf's. He clearly used this rock to harrass Mr. Botros.")
        } else {
            player<Neutral>("It is clearly my client's fingerprint on the rock, but there is nothing linking the rock to anything allegedly thrown at Mr. Botros. My client could have been skimming rocks, juggling or breaking open clams.")
        }
        CourtTrial.juryAgrees(this)
    }

    private suspend fun Player.beerGlass() {
        player<Neutral>("Ladies and Gentlemen, if I could draw your attention to Prosecution Evidence #2: An empty beer glass.")
        if (CourtCases.prosecuting(this)) {
            statement("The Prosecution presents the empty beer glass as evidence.")
            choice("What do you want to say?") {
                option("It's made of glass AND it smells of beer.") {
                    player<Neutral>("This beer glass is clearly made of glass AND it smells of beer. Uh, case closed.")
                    CourtTrial.juryUnsure(this)
                }
                option("It was found on the dwarf at time of arrest.") {
                    player<Neutral>("This beer glass was found on the dwarf's person when he was arrested. The glass was empty, because the beer was swilling about inside the Defendant. He was clearly past a safe threshold of alcoholic consumption, and became prone to aggressive behaviour.")
                    CourtTrial.juryAgrees(this)
                }
                option("Glasses like this are commonly found in pubs.") {
                    player<Quiz>("Glasses like this are commonly found in pubs. Sometimes they are dropped by monsters. Anyone know why that happens? Anyone?")
                    CourtTrial.juryDisagrees(this)
                }
            }
            return
        }
        choice("What do you want to say?") {
            option("It's made of glass AND it smells of beer.") {
                player<Neutral>("This beer glass is made of glass AND it smells of beer. I'd like to hear the Prosecution try to deny that!")
                CourtTrial.juryUnsure(this)
            }
            option("It was found on the dwarf at the time of arrest.") {
                player<Neutral>("The beer glass was found on the dwarf's person when he was arrested. It was empty, implying that he drank it. But, that doesn't mean he's an angry drunk! He might be a sleepy drunk, or one of those drunks given to uncontrollable sneezing fits.")
                CourtTrial.juryDisagrees(this)
            }
            option("Glasses like this are commonly found in pubs.") {
                player<Neutral>("Glasses like this are commonly found in pubs, which means my client recently patronised a pub, and kept the glass for reasons that are unimportant. It does not mean that he was drunk at the time or that he was even at the scene of the crime. It is an empty beer glass, pure and simple.")
                CourtTrial.juryAgrees(this)
            }
        }
    }

    private suspend fun Player.kebab() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen, if I could draw your attention to Prosecution Evidence #3: A kebab.")
            statement("The Prosecution presents a kebab as evidence.")
            choice("What do you want to say?") {
                option("The dwarf likes to hand out kebabs.") {
                    player<Neutral>("The Drunken Dwarf has reportedly given kebabs away to those in need. It's a curious generous streak in an otherwise patchy character.")
                    CourtTrial.juryDisagrees(this)
                }
                option("The dwarf was eating the kebab when arrested.") {
                    player<Neutral>("The dwarf was eating the kebab when he was arrested. It's not something that someone sober would choose to munch on.")
                    CourtTrial.juryUnsure(this)
                }
                option("This kebab was purchased by the dwarf.") {
                    player<Neutral>("The kebab was purchased by the dwarf from the kebab seller in Al Kharid. He was patronising a kebab house, which only encourages the eating and selling of kebabs. Yuck.")
                    CourtTrial.juryDisagrees(this)
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #3: A kebab.")
        choice("What do you want to say?") {
            option("The dwarf likes to hand out kebabs.") {
                player<Neutral>("The Drunken Dwarf is known for giving kebabs away to those in need. He is clearly a giving person who likes to help others: a slightly sozzled Robin Hood, if you will.")
                CourtTrial.juryAgrees(this)
            }
            option("The dwarf was eating the kebab when arrested.") {
                player<Neutral>("The dwarf was eating the kebab when he was arrested. Imagine how difficult it was to understand him while he was stuffing his face with it.")
                CourtTrial.juryUnsure(this)
            }
            option("This kebab was purchased by the dwarf.") {
                player<Neutral>("The kebab was purchased from the kebab seller in Al Kharid. The Defendant was simply patronising a small business, enjoying the seller's company and acting in a manner that we would all consider to be civil.")
                CourtTrial.juryAgrees(this)
            }
        }
    }

    private suspend fun Player.drunkenDwarf() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The attack.") {
                    player<Quiz>("Could you tell us about the alleged attack on Mr. Botros?")
                    npc<Drunk>("drunken_dwarf", "Hey, matey!")
                    player<Quiz>("Uh, hello. Could you please tell us about the incident?")
                    npc<Drunk>("drunken_dwarf", "I'm talkin' to you, matey!")
                    player<Quiz>("So you are. Will you please answer the question?")
                    npc<Sad>("drunken_dwarf", "Awww, I'm so lonely.")
                    set("court_asked", get("court_asked", 0) or 1)
                }
                option("Drunkenness.") {
                    player<Quiz>("You're called the Drunken Dwarf, and no-one has ever seen you sober. Would you agree, then, that you were drunk at the time of the alleged attack?")
                    npc<Angry>("drunken_dwarf", "I hates you, $name.")
                    player<Shock>("Well! That's uncalled for!")
                    npc<Drunk>("drunken_dwarf", "Ish not!")
                    player<Quiz>("Are you drunk now?")
                    npc<Drunk>("drunken_dwarf", "*hick* I hope I'm not sober! If I am, then I got serious problems.")
                    set("court_asked", get("court_asked", 0) or 2)
                }
                option("The rock.") {
                    player<Quiz>("A rock was found at the scene of the crime, and the alleged victim claims you threw it at him. Can you tell us about this rock?")
                    npc<Drunk>("drunken_dwarf", "Hey, matey!")
                    player<Neutral>("Please focus on the question Mr. Dwarf!")
                    npc<Sad>("drunken_dwarf", "I'm all alone!")
                    player<Sad>("I'm getting nowhere with this.")
                    set("court_asked", get("court_asked", 0) or 4)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
            if (get("court_asked", 0) == ALL_ASKED) {
                strike()
                return
            }
        }
    }

    private suspend fun Player.strike() {
        set("court_asked", 0)
        npc<Neutral>("court_judge", "I think it's apparent that this witness is inebriated and cannot coherently answer questions about the case. His testimony should be stricken from the record.")
        if (CourtCases.prosecuting(this)) {
            player<Shock>("But he's a key witness! Can't we sober him up?")
        } else {
            player<Shock>("But my client must have the chance to defend himself! Can't we sober him up?")
        }
        npc<Neutral>("court_judge", "I'm not sure there is a substance in this world that could sober that dwarf up.")
        // Sways nobody, but has to count as heard or the case could never be summarised.
        set("court_witness_1", true)
    }

    private suspend fun Player.victim() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("Can you tell us about the attack?") {
                        player<Quiz>("Can you tell us about the attack?")
                        npc<Neutral>("court_botros", "Teh dwarf tele'd in and kept SHOUTING!!!!1 I had chat turned off so ignored him. Dwarf lost it and agro'd me.")
                        player<Quiz>("Did you notice if the dwarf was drunk at the time?")
                        npc<Laugh>("court_botros", "He's called the Drunken Dwarf, rofl! Dud3 was totally wasted.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Can you tell us about your skilling habits?") {
                        player<Quiz>("Would you tell us about your skilling habits?")
                        npc<Confused>("court_botros", "What?")
                        player<Quiz>("Well, what do you do most of the time?")
                        npc<Happy>("court_botros", "Lolz, I do woodcutting. Somtimes I fish, ftw!")
                        player<Quiz>("Do you do anything else? I hear dungeoneering is quite fun.")
                        npc<Neutral>("court_botros", "Uh, I prefer skills that I can - you know - train AFK.")
                        player<Shock>("Wait, you train AFK?")
                        npc<Neutral>("court_botros", "Lolz so wat? U cant do anything.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("What can you tell us about the rock?") {
                        player<Quiz>("What can you tell us about the rock?")
                        npc<Neutral>("court_botros", "**** threw rock at me b4 I could respond. It redberried me.")
                        player<Neutral>("Indeed.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("That's all, for now.") {
                        player<Neutral>("That's all, for now. Thank you.")
                        asking = false
                    }
                }
                continue
            }
            choice("Ask about:") {
                option("Can you tell us about the attack?") {
                    player<Quiz>("Would you tell us about the attack?")
                    npc<Neutral>("court_botros", "Teh dwarf tele'd in and kept SHOUTING!!!!1 I had chat turned off so ignored him. Dwarf lost it and agro'd me.")
                    player<Quiz>("If you had chat turned off, how could you tell he was drunk?")
                    npc<Laugh>("court_botros", "Noob! He's called the Drunken Dwarf, rofl! Dud3 was totally wasted.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Can you tell us about your skilling habits?") {
                    player<Quiz>("Would you tell us about your skilling habits?")
                    npc<Quiz>("court_botros", "You want 2 no about my mad skillz?")
                    player<Neutral>("Just what you do regularly. That will do.")
                    npc<Happy>("court_botros", "Lolz, I do woodcutting. Somtimes I fish, ftw!")
                    player<Quiz>("Surely, someone saying 'hello' is a welcome relief from the usual grind? Would it have been so difficult to say hello to the dwarf?")
                    npc<Neutral>("court_botros", "...mumble mumble...")
                    player<Quiz>("I'm sorry, what did you say?")
                    npc<Neutral>("court_botros", "I didnt notice him. I wuz...AFK!")
                    player<Shock>("No!")
                    npc<Neutral>("court_botros", "Lolz so wat?")
                    player<Neutral>("Mr. Botros, if you were AFK, you cannot have been paying full attention to your surroundings. What else did you miss while AFK? Did you even see my client at all?")
                    CourtTrial.juryAgrees(this)
                }
                option("What can you tell us about the rock?") {
                    player<Quiz>("What can you tell us about the rock?")
                    npc<Neutral>("court_botros", "**** threw rock at me b4 I could respond. It even redberried me.")
                    player<Confused>("I have no idea what you just said.")
                    CourtTrial.juryUnsure(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.kebabSeller() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("Have you seen the Drunken Dwarf attack anyone?") {
                        player<Quiz>("Have you seen the Drunken Dwarf attack anyone?")
                        npc<Neutral>("karim", "Never! He's usually drunk as a skunk, but he's a nice bloke. I've never seen him hurt anyone, and he likes talking to people. I just think he's lonely.")
                        player<Quiz>("But is he just lonely because he hurts everyone he meets?")
                        npc<Neutral>("karim", "Well, he's never hurt me.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("How well do you know the Drunken Dwarf?") {
                        player<Quiz>("How well do you know the Drunken Dwarf?")
                        npc<Neutral>("karim", "I've known him for years. He's my best customer. He's always completely wasted, but he's polite when buying his kebab. Sometimes he stays and talks, so I think he likes the company. I don't think his home life is a happy one.")
                        player<Quiz>("Do you see him interact with people away from your stand?")
                        npc<Neutral>("karim", "No. As a small business man, I spend almost all of my time at the stand. I've heard customers complaining that he can get too rowdy and often gets thrown out of pubs.")
                        player<Neutral>("That paints an interesting picture. It sounds like he is a very troubled person, who can't control what he does.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Do you serve many like him?") {
                        player<Quiz>("Do you serve many like him?")
                        npc<Neutral>("karim", "No, none of my other customers really compare to him in terms of drunkenness. No one seems to appreciate kebabs as much as he does, either. He understands the fine art that is the making of a kebab.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("That's all, for now.") {
                        player<Neutral>("That's all, for now. Thank you.")
                        asking = false
                    }
                }
                continue
            }
            choice("Ask about:") {
                option("Have you seen the Drunken Dwarf attack anyone?") {
                    player<Quiz>("Have you seen the Drunken Dwarf attack anyone?")
                    npc<Neutral>("karim", "Never! He's drunk as a skunk, but he's a very nice bloke. I've never seen him hurt anyone, and he likes talking to people. I just think he's a little lonely.")
                    player<Neutral>("The dwarf may not be socially capable, but he's got a good heart.")
                    CourtTrial.juryAgrees(this)
                }
                option("How well do you know the Drunken Dwarf?") {
                    player<Quiz>("How well do you know the Drunken Dwarf?")
                    npc<Neutral>("karim", "I've known him for years. He really is my best customer.")
                    player<Quiz>("I take it that he's nice to your other customers?")
                    npc<Neutral>("karim", "I don't pay too much attention to that kind of thing, as I'm generally carving and pulping meat. I'll admit that I've heard some unsavoury comments about him being rowdy and even violent.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Do you serve many like him?") {
                    player<Quiz>("Do you serve many customers like him?")
                    npc<Happy>("karim", "Ah, there's only one Drunken Dwarf. We can sit and extol the virtues of the cold kebab for hours, or compare our favourite sauces. He's even tried my kebab sundae and survived.")
                    CourtTrial.juryUnsure(this)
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
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant attacked the victim while grossly inebriated. Is it too much to ask that a normal, sober human being can walk the paths of Gielinor without being pelted with rocks? While we turn a blind eye to violent drunks like the Defendant, we accept that things cannot improve and that such actions are inevitable. This does not have to be the case! I ask you to find the Defendant guilty, to send a statement to all drunks across Gielinor.")
            } else {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have tried very hard to link the Defendant to the scene of the crime. Who can say who will get pelted with rocks next? It could be any of you: your mum, your bunyip or your mum's bunyip. It's hard to say, really.")
            }
            npc<Neutral>("court_judge", "Very well. Now, the Defence may present their case.")
            return
        }
        if (verdict == Verdict.Won) {
            player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regards to these crimes. Today we have proven one thing: that my client is a drunk. At the risk of stating the obvious, anyone who calls themself the 'Drunken Dwarf' is unlikely to spend their evenings buttering scones and ironing shirts. But look at what remains unproven: not one shred of proof links my client to an example of indecent behaviour, drunk or otherwise.")
        } else {
            player<Neutral>("Ladies and Gentlemen of the Jury, find the Defendant not guilty and I'll buy everyone a drink. Just because the dwarf was drunk as a newt, doesn't mean he was aggressive like one. Okay, he probably couldn't walk in a straight line or remember his name, but we've all been there, right? Right?")
        }
        npc<Neutral>("court_judge", "I believe we've heard enough.")
    }

    override suspend fun Player.opposition() {
        if (CourtCases.prosecuting(this)) {
            defence()
            return
        }
        npc<Neutral>("court_prosecutor", "Members of the Jury, I am going to present evidence that decisively proves the Drunken Dwarf behaved indecently in an inebriated state, and that he attacked an innocent citizen. First, I present the beer glass. The suspect was arrested with this empty beer glass. It was empty because he had drunk it, and had drunk many more that day. He was so drunk that he couldn't even walk straight! That makes him a danger to himself and others.")
        statement("The Prosecution presents the beer glass as evidence.")
        npc<Neutral>("court_prosecutor", "Second, the kebab. The suspect was arrested while buying this item. It's not something that someone sober would choose to munch on.")
        statement("The Prosecution presents the kebab as evidence.")
        npc<Neutral>("court_prosecutor", "Last, but certainly not least, the fingerprint found on the rock thrown at the victim. This is clearly the fingerprint of the Drunken Dwarf. Members of the Jury, this dwarf is guilty. The Prosecution calls the victim.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_prosecutor", "Would you tell us about the attack?")
        npc<Neutral>("court_botros", "Teh dwarf tele'd in and kept SHOUTING!!!!1 I had chat turned off so ignored him.")
        npc<Quiz>("court_prosecutor", "Did you notice if the dwarf was drunk at the time?")
        npc<Laugh>("court_botros", "He's called the Drunken Dwarf, rofl! Dud3 was totally wasted.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_prosecutor", "The Prosecution calls the kebab seller.")
        CourtTrial.stand(this, 3)
        npc<Quiz>("court_prosecutor", "How well do you know the Drunken Dwarf?")
        npc<Neutral>("karim", "I've known him for years! He's my best customer, and he's always completely wasted, but he's very polite when buying his kebab. Sometimes I get to chat to him; I think he likes the company. His home life can't be a happy one.")
        npc<Quiz>("court_prosecutor", "But do you see him interact with anyone away from your stand?")
        npc<Neutral>("karim", "No. As a small business man, I spend almost all my time at my stand. I have heard from some customers that he gets rowdy and often gets thrown out of pubs.")
        npc<Neutral>("court_prosecutor", "That paints an interesting picture. It sounds like he is a troubled dwarf who can't control what he does.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_prosecutor", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant acted violently while drunk, with an intent to hurt.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_prosecutor", "Is it too much to ask that a normal, sober human being can walk the paths of Gielinor without being pelted with rocks? While we turn a blind eye to violent drunks like the Defendant, we accept that things cannot improve and that such actions are inevitable. This does not have to be the case! I ask you to find the Defendant guilty, to send a statement to all drunks across Gielinor.")
    }

    private suspend fun Player.defence() {
        npc<Neutral>("court_defender", "Members of the Jury, I am going to present you with evidence that decisively proves the Drunken Dwarf is innocent. It is clearly my client's fingerprint on the rock, but there is nothing linking the rock to anything allegedly thrown at Mr. Botros. My client could have been skimming rocks, juggling or breaking open clams.")
        if (get("court_evidence_2", false)) {
            npc<Neutral>("court_defender", "The Prosecution presented you with a beer glass. These beer glasses are commonly found in pubs. It only proves my client recently patronised a pub, and kept the glass as a souvenir of some kind. It does not mean he was drunk at the time of the incident, or that it influenced him in any way. It is simply a beer glass.")
        }
        if (get("court_evidence_3", false)) {
            npc<Neutral>("court_defender", "I'd like to point out that Prosecution Evidence #3 - the kebab - is meaningless. The Drunken Dwarf is known for giving kebabs away to those in need. He is clearly a giving person who likes to help others: a slightly sozzled Robin Hood, if you will.")
        }
        npc<Neutral>("court_defender", "The Defence calls the victim.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_defender", "Would you tell us about your skilling habits?")
        npc<Confused>("court_botros", "What?")
        npc<Quiz>("court_defender", "Well, what do you do most of the time?")
        npc<Happy>("court_botros", "Lolz, I do woodcutting. Somtimes I fish, ftw!")
        npc<Quiz>("court_defender", "But, surely, someone saying 'hello' is a welcome relief from the usual grind? Would it have been so difficult to say hello to the dwarf?")
        npc<Neutral>("court_botros", "...mumble mumble...")
        npc<Quiz>("court_defender", "I'm sorry, what did you say?")
        npc<Neutral>("court_botros", "I didnt notice him. I wuz...AFK!")
        npc<Shock>("court_defender", "No!")
        npc<Neutral>("court_botros", "Lolz so wat?")
        npc<Neutral>("court_defender", "Mr. Botros, if you were AFK, you cannot have been paying full attention to your surroundings. What else did you miss while AFK? Did you even see my client at all?")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_defender", "The Defence calls the kebab seller.")
        CourtTrial.stand(this, 3)
        npc<Quiz>("court_defender", "Have you seen the Drunken Dwarf attack anyone?")
        npc<Neutral>("karim", "Never! He's usually drunk as a skunk, but he's a nice bloke. I've never seen him hurt anyone, and he likes talking to people. I just think he's lonely.")
        npc<Neutral>("court_defender", "The dwarf may like his drink, but this character reference does a lot to praise his good nature.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_defender", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regard to these crimes.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_defender", "Today we have proven one thing: that my client is a drunk. At the risk of stating the obvious, anyone who calls themself the 'Drunken Dwarf' is unlikely to spend their evenings buttering scones and ironing shirts. But look at what remains unproven: not one shred of proof links my client to an example of indecent behaviour, drunk or otherwise.")
        npc<Neutral>("court_judge", "I believe we've heard enough.")
    }

    companion object {
        private const val CASE = 3
        private const val ALL_ASKED = 7
    }
}

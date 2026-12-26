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
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Ernest v. Professor Oddenstein.
 * https://runescape.wiki/w/Transcript:Ernest_v._Professor_Oddenstein
 */
class ErnestVProfessorOddenstein :
    Script,
    CourtCase {

    init {
        CourtTrial.cases[CASE] = this

        npcOperate("Talk-to", "professor_oddenstein") { (target) ->
            if (!target.id.startsWith("court_cell") || !CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            set("court_interviewed_1", true)
            professorInterview()
        }

        npcOperate("Talk-to", "court_ernest") { (target) ->
            if (!target.id.startsWith("court_cell") || !CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            set("court_interviewed_2", true)
            ernestInterview()
        }

        npcOperate("Talk-to", "ava_2") {
            if (!CourtCases.onCase(this, CASE) || get("court_interviewed_3", false) || !CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            avaInterview()
        }

        npcOperate("Talk-to", "veronica") {
            if (!CourtCases.onCase(this, CASE) || get("court_interviewed_4", false) || !CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            set("court_interviewed_4", true)
            veronicaInterview()
        }

        itemOnObjectOperate("magnifying_glass_court_cases", "court_scene_machine_*") {
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOnObjectOperate
            }
            set("court_found_3", true)
            statement("You find some grey hair on the machine.")
            player<Neutral>("The hair matches the description of Oddenstein's hair.")
        }

        itemOnObjectOperate("magnifying_glass_court_cases", "court_scene_feather") {
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOnObjectOperate
            }
            set("court_found_2", true)
            player<Neutral>("It's definitely a chicken feather.")
        }

        itemOnObjectOperate("magnifying_glass_court_cases", "court_scene_sack") {
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOnObjectOperate
            }
            statement("You find a fingerprint on the chickenfeed.")
            set("court_scene_print", "sack")
            clear("court_scene_result")
            open("court_fingerprints")
        }

        // Seen in a recording of 17 October 2010 (youtu.be/O5c9kHGeNDM at 81 s); that it is the machine's own option is
        // inferred from https://runescape.wiki/w/Ernest_v._Professor_Oddenstein?oldid=3944495 "On the strange Machine it says"
        objectOperate("Inspect", "court_scene_machine_*") {
            if (!CourtCases.onCase(this, CASE)) {
                return@objectOperate
            }
            player<Neutral>("It has 'Pouletmorph' scribbled on it.")
        }

        objectOperate("Investigate", "court_scene_sack") {
            if (!CourtCases.onCase(this, CASE)) {
                return@objectOperate
            }
            player<Neutral>("The sack says 'chickenfeed'. Odd to have that in a laboratory.")
        }

        variableSet("court_scene_result") { _, _, to ->
            if (to !is Int || !CourtCases.onCase(this, CASE)) {
                return@variableSet
            }
            if (to == 1) {
                set("court_found_1", true)
                message("You have discovered a matching fingerprint.")
            } else {
                message("You fail to identify a matching fingerprint.")
            }
        }
    }

    override fun evidence(player: Player) = buildList {
        if (player["court_found_1", false]) {
            add("Fingerprints.")
        }
        if (player["court_found_2", false]) {
            add("Feather.")
        }
        if (player["court_found_3", false]) {
            add("Pouletmorph Machine.")
        }
    }

    override fun witnesses(player: Player) = listOf("Oddenstein.", "Ernest.", "Veronica.", "Ava.")

    override suspend fun Player.opening() {
        player<Neutral>("Thank you, Your Honour.")
    }

    override suspend fun Player.present(index: Int) {
        when (evidence(this).getOrNull(index - 1)) {
            "Fingerprints." -> fingerprints()
            "Feather." -> feather()
            "Pouletmorph Machine." -> machine()
        }
    }

    override suspend fun Player.examine(index: Int) {
        // The witness stand's order differs from the judge's menu.
        val stand = when (index) {
            1 -> 3
            3 -> 1
            else -> index
        }
        if ((1..4).none { get("court_interviewed_$it", false) }) {
            CourtTrial.stand(this, 0)
            npc<Neutral>("court_judge", "You haven't interviewed anyone. That's going to make it hard for you to ask them pertinent questions, don't you think?")
            return
        }
        CourtTrial.stand(this, stand)
        when (index) {
            1 -> {
                player<Neutral>("The ${side()} calls Oddenstein.")
                if (CourtCases.prosecuting(this)) {
                    prosecuteProfessor()
                } else {
                    defendProfessor()
                }
            }
            2 -> {
                player<Neutral>("The ${side()} calls Ernest.")
                if (CourtCases.prosecuting(this)) {
                    prosecuteErnest()
                } else {
                    defendErnest()
                }
            }
            3 -> {
                player<Neutral>("The ${side()} calls Veronica.")
                if (CourtCases.prosecuting(this)) {
                    prosecuteVeronica()
                } else {
                    defendVeronica()
                }
            }
            4 -> {
                player<Neutral>("The ${side()} calls Ava.")
                if (CourtCases.prosecuting(this)) {
                    prosecuteAva()
                } else {
                    defendAva()
                }
            }
        }
    }

    private fun Player.side() = if (CourtCases.prosecuting(this)) "Prosecution" else "Defence"

    override suspend fun Player.summary(verdict: Verdict) {
        if (CourtCases.prosecuting(this)) {
            if (verdict == Verdict.Won) {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant illegally transmogrified the victim. This man has no consideration for other people's right to remain human. Ernest was lucky that an adventurer saved him from life as a rooster. If they hadn't saved him, he'd still be clucking and pecking in the Draynor Manor attic.")
            } else {
                player<Neutral>("Ladies and Gentlemen of the Jury, there are very few reasons why anyone would want to turn into a rooster - the funky walk, the cockscomb - so we can only assume that the victim was transformed against his will. Think about how humiliating it would be to become a chicken. You'd be harvested for feathers, meat and eggs, and noobs would train their combat on you.")
            }
            npc<Neutral>("court_judge", "Very well. Now, the Defence may present their case.")
            return
        }
        // The defending summary after too few correct choices isn't recorded.
        if (verdict == Verdict.Won) {
            player<Neutral>("Ladies and Gentlemen of the Jury, the Prosecution have presented no evidence that the 'victim' was ever a chicken, or that the professor made him that way. We cannot accuse elderly gentlemen of crimes based on circumstantial evidence. This case should never have gotten this far.")
        }
        npc<Neutral>("court_judge", "I believe we've heard enough.")
    }

    override suspend fun Player.opposition() {
        if (CourtCases.prosecuting(this)) {
            defenceCase()
        } else {
            prosecutionCase()
        }
    }

    private suspend fun Player.professorInterview() {
        player<Neutral>("Hi, I'm investigating allegations that you illegally transmogrified Ernest into a chicken.")
        npc<Neutral>("professor_oddenstein", "Harrumph! You government busybodies, always getting in the way of scientific discovery. Next thing you know, my assistant will be suing me for making her work!")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The chicken incident.") {
                    player<Quiz>("What can you tell me about the alleged chicken incident?")
                    npc<Neutral>("professor_oddenstein", "There's nothing to tell! The lad Ernest agreed to help me test my 'Pouletmorph Machine'. He knew the risks involved, and I explained the experiment to him beforehand.")
                    player<Quiz>("So, you really did turn him into a chicken?")
                    npc<Neutral>("professor_oddenstein", "That's not the point! The point is that he knew, beforehand, that it was going to happen. I listed all of the side effects and he jumped at the chance.")
                    if (CourtCases.prosecuting(this)) {
                        player<Neutral>("Well, you've just made the case easier. You've made a full confession!")
                        npc<Neutral>("professor_oddenstein", "You should study your law better, young one! The issue isn't that I turned him into a chicken, it's that I did it illegally, without his consent. Which I didn't. I explained the experiment to him. In fact, I bet he doesn't even remember BEING a chicken.")
                        return@option
                    }
                    player<Quiz>("You can't ADMIT to turning him into a chicken! We'll lose the case if you do that. Perhaps it never happened? It was only you two in the room: it's his story against yours. Was there anyone else?")
                    npc<Neutral>("professor_oddenstein", "No, it was just the two of us. My assistant Ava was unpacking her things in another room.")
                }
                option("The machine.") {
                    player<Neutral>("Tell me about the machine you allegedly used to transform Ernest.")
                    npc<Neutral>("professor_oddenstein", "Well, it started off as a time machine, and then became a monster generator. I tend to re-use machines, to save money, but that can lead to complications. The machine was supposed to do general transmutations, but I named it the 'Pouletmorph Machine' once it became apparent that only chickens were being produced.")
                }
                option("Science.") {
                    player<Quiz>("Do you often use humans in your experiments?")
                    npc<Neutral>("professor_oddenstein", "They're preferable, but hard to come by. It was fate that brought Ernest into my room at the moment I wanted to test my machine. Once I asked his permission, he said he didn't have any thing better to do. I can't say I really listened, I was making the finishing touches to the machine.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.ernestInterview() {
        player<Quiz>("Wait, you've brought charges against Oddenstein. Why are YOU in jail?")
        npc<Neutral>("court_ernest", "I'm considered a flight risk. The guards laughed after saying it, so I think it's yet another chicken joke. I've been hearing a lot of those recently.")
        // The record of this line has lost its last word; "trial." is a guess.
        player<Neutral>("Okay then, I'm here to cross eggs-amine you before the trial.")
        npc<Neutral>("court_ernest", "Very good. That's a lovely chicken pun you have there. Just ask me your questions and move along.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The chicken incident.") {
                    player<Quiz>("Could you tell me what happened to you?")
                    npc<Neutral>("court_ernest", "Veronica and I were on our way to Falador to get married. We got lost near Draynor Manor, so I said I'd nip in to get directions. After exploring a bit, I found Professor Oddenstein in his laboratory. He was tinkering on a machine and, when I introduced myself and asked for directions, he pulled a lever. The next thing I remember is waking up on the floor, covered in feathers and with a strong craving for chickenfeed.")
                    player<Quiz>("So, you don't actually remember being a chicken?")
                    npc<Neutral>("court_ernest", "Not exactly, no.")
                }
                option("The laboratory.") {
                    player<Quiz>("What can you remember about Professor Oddenstein's laboratory?")
                    npc<Neutral>("court_ernest", "Not much. I remember he was tinkering with a machine when I walked in, and he briefly mentioned that he was working on something strange - a time machine or something. He asked if I'd like to help him, but he'd pulled the lever before I had time to respond.")
                }
                option("Marriage.") {
                    player<Quiz>("I understand you're going to marry Veronica. When's the happy day?")
                    npc<Neutral>("court_ernest", "Soon, I think. We keep moving the date, as unfortunate things happen to us. One time I was ill, another time I got locked into a dungeon, and this time I got turned into a chicken after asking for directions in Draynor Manor. We've had the worst luck.")
                    player<Quiz>("Draynor Manor is pretty uninviting. Why didn't you go to the village just to the south?")
                    npc<Neutral>("court_ernest", "Are you kidding? Draynor Manor looked so exciting! I wanted to explore it all, find out its secrets. Besides, it's not like we couldn't postpone the wedding if something happened to me.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.avaInterview() {
        npc<Quiz>("ava_2", "Hello again; I'm busy with my newest research, so can't gossip too much. Are you after information, an upgrade, another device or would you like to see my goods for sale?")
        choice("Select an option") {
            option("I'd like to speak to you about a court case I'm researching.") {
                set("court_interviewed_3", true)
                player<Neutral>("I'm investigating allegations against Professor Oddenstein that he illegally transmogrified Ernest into a chicken. I'd like to ask you a few questions.")
                npc<Neutral>("ava_2", "Is this really necessary? I have science to do!")
                player<Neutral>("I'm afraid so. Part of court procedure.")
                avaQuestions()
            }
            option("I'll just head off, I think.") {
                player<Neutral>("I'll just head off, I think.")
            }
        }
    }

    private suspend fun Player.avaQuestions() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The chicken incident.") {
                    player<Quiz>("Could you tell me what you know about the chicken incident?")
                    npc<Neutral>("ava_2", "What's there to tell? I was moving in at the time. I never saw Ernest, or anyone else for that matter; there was just a chicken running around the laboratory, and I thought it was the Professor's pet. He'd named it Ernest and was chasing it about.")
                    player<Quiz>("You thought a chicken named Ernest was his pet? It didn't occur to you it was a human in chicken shape?")
                    npc<Neutral>("ava_2", "Perhaps you are a chicken in human shape! Look, as far as I could tell, the chicken was a chicken. When I didn't see the chicken around any more, I just thought the professor had eaten it or something.")
                }
                option("The professor.") {
                    player<Quiz>("What can you tell me about the Professor?")
                    npc<Neutral>("ava_2", "He's eccentric, but that's the sign of a good scientist. I haven't been working here long, but he doesn't seem to need my help often, so I can pursue my own research uninterrupted.")
                    player<Quiz>("What do you and the professor research?")
                    npc<Neutral>("ava_2", "I don't know what he's working on at the minute, but his past research has focused on time and space manipulation. Bread and butter stuff, really. My current line of research involves necroballistics. I recently invented a backpack that accumulates arrows: very much next generation technology.")
                }
                option("Science.") {
                    player<Quiz>("What kind of experiments has the professor done?")
                    npc<Neutral>("ava_2", "The professor can be secretive. His past projects have focused mostly on the manipulation of space and time. That's how he managed to open a portal to another dimension.")
                    player<Quiz>("Do you know of him attempting to transmogrify people?")
                    npc<Neutral>("ava_2", "To be honest, it's a field of science that's slightly below the professor. I saw no equipment in the lab to suggest that he was attempting transmogrification.")
                    player<Quiz>("What kind of experiments do you do?")
                    npc<Neutral>("ava_2", "My current line of research involves improving equipment and weapons with a fusion of magic and science. I recently invented a backpack that accumulates arrows you've shot.")
                    player<Quiz>("Where do you stand on human test subjects?")
                    npc<Neutral>("ava_2", "I heartily encourage it. We've got a pool of gullible adventurers to draw from, so why not use them? They're always willing, as long as there's a reward on the table.")
                    player<Quiz>("Doesn't it strike you as cruel?")
                    npc<Neutral>("ava_2", "Not really.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.veronicaInterview() {
        player<Neutral>("Hello, I'm investigating allegations that Professor Oddenstein illegally transmogrified Ernest into a chicken.")
        npc<Quiz>("veronica", "Transmogra-what?")
        player<Neutral>("Sorry, I can't help talking like a real lawyer sometimes. Ernest says Professor Oddenstein turned him into a chicken. I'd like to ask you a few questions about that.")
        npc<Neutral>("veronica", "Oh, of course! Go ahead.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The chicken incident.") {
                    player<Quiz>("Can you tell me about the chicken incident?")
                    npc<Neutral>("veronica", "Sure! We were heading to Falador, but got lost on the way. Ernest saw lights on at Draynor Manor and went inside to ask for directions. When he came back out, which was quite some time later, he kept going on about being turned into a chicken. I thought he meant he was too 'chicken' to get married, but - silly me - he meant a real chicken!")
                }
                option("Ernest.") {
                    player<Quiz>("What can you tell me about Ernest?")
                    npc<Neutral>("veronica", "Oh, I can tell you loads! Ernest was quite the adventurer before we met but, now we're together, he'll have to settle down. Problem is, he's so kind-hearted and he's always helping out strange people who seem to get him in trouble. This business with Oddenstein was just the final candle on the fruit cake.")
                }
                option("Marriage.") {
                    player<Quiz>("I understand you and Ernest are to be married. When's the happy day?")
                    // The record of this line has lost its last word; "die." is a guess.
                    npc<Neutral>("veronica", "Any day now! We had to delay it AGAIN because of this trial silliness, but Ernest said that we'd get married afterwards. He promised: crossed his heart and hoped to die.")
                    player<Quiz>("The wedding was delayed before?")
                    npc<Neutral>("veronica", "Yeah. Ernest and I have the worst luck. Every time we set a date, something happens and Ernest gets himself into trouble. Just recently, he got trapped in Daemonheim, but it turned out the door key was in his pocket the whole time. Silly Ernest. This time round, we were on our way to get married when he went into Draynor Manor. He was a sweetheart and eager to get directions from someone in there.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.fingerprints() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: Fingerprints found in the laboratory of Professor Oddenstein. These fingerprints were found on a bag of chickenfeed and the 'Pouletmorph Machine' that the professor was working on. Why would a renowned scientist have these things if he didn't plan to turn people into chickens? You can clearly see this fingerprint is the Defendant's!")
            CourtTrial.juryAgrees(this)
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, while the Prosecution has chosen to assume that a fingerprint on a machine means guilt, I'd like to point something out. The fingerprint was found in the Defendant's own laboratory, and it'd be more surprising if his fingerprint was NOT found.")
        CourtTrial.juryAgrees(this)
    }

    private suspend fun Player.feather() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: A feather.")
            statement("The Prosecution presents the feather as evidence.")
            choice("Select an option") {
                option("It's quite soft. I think it's a chicken feather.") {
                    player<Neutral>("This feather is lovely and soft. It could also be used to tickle someone or make a quill. The mind boggles at what else it could be used for.")
                    CourtTrial.juryDisagrees(this)
                }
                option("This feather was found on the Defendant.") {
                    player<Neutral>("This feather was found on the Defendant. What possible reason could Oddenstein have for keeping a feather on him, except that he recently handled a chicken? That chicken was none other than Ernest!")
                    CourtTrial.juryAgrees(this)
                }
                option("This feather was found at the scene of the crime.") {
                    player<Neutral>("This feather was found at the scene of the crime. It could have breezed in through a window, but Professor Oddenstein likes to keep his lab closed and secure - except from wandering strangers, of course.")
                    CourtTrial.juryUnsure(this)
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: A feather.")
        choice("Select an option") {
            option("This feather was found on my client.") {
                player<Neutral>("This feather was indeed found on my client. Now, stop and think about the number of times you use a feather: fletching, fishing, filling your mattresses, writing letters. We cannot assume that the feather is from a living, breathing chicken.")
                // The jury's reaction isn't recorded.
                CourtTrial.juryUnsure(this)
            }
            option("This is clearly a chicken feather.") {
                player<Neutral>("This is clearly a chicken feather, but what does that prove? Maybe he had a chicken dinner. That dinner obviously wasn't Ernest, since he's at court today!")
                // The jury's reaction isn't recorded.
                CourtTrial.juryUnsure(this)
            }
            option("No feathers were found on Ernest.") {
                player<Neutral>("More importantly, no feathers were found on Ernest. Surely, if Ernest had been a chicken, there would have been feathers on him!")
                CourtTrial.juryAgrees(this)
            }
        }
    }

    private suspend fun Player.machine() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #3: The 'Pouletmorph Machine'.")
            statement("The Prosecution presents the 'Pouletmorph Machine' as evidence.")
            choice("What do you want to say?") {
                option("It's a weirdly named machine.") {
                    player<Neutral>("The name's pretty weird, and not easy to say at all. Poo-let-morf? It might have something to do with chickens, but I'm not confident.")
                    CourtTrial.juryUnsure(this)
                }
                option("It's the professor's top-secret project.") {
                    player<Neutral>("his is the professor's top-secret project. He refuses to reveal the details of what it does, mainly because it would reveal a cunning ability to turn humans into chickens!")
                    CourtTrial.juryAgrees(this)
                }
                option("It had the Defendant's hair on it.") {
                    player<Neutral>("The machine had the Defendant's hair on it. That's not entirely surprising, since it's his machine, in his laboratory. All the same, it's clearly his machine!")
                    CourtTrial.juryDisagrees(this)
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #3: The 'Pouletmorph Machine'.")
        choice("Select an option") {
            option("An unfortunate choice of name.") {
                player<Neutral>("My client's machine is unfortunately named, but the professor could never have imagined that he'd be on such a ludicrous charge. The professor has decided to not reveal its function, which is his right as a successful scientist.")
                // The jury's reaction isn't recorded.
                CourtTrial.juryUnsure(this)
            }
            option("Chicken-related, clearly, but not dangerous.") {
                player<Neutral>("The name indicates some chicken-related functionality, but that doesn't prove that the machine was involved. My client's history implies that his inventions tend towards dimensional and portal technology. He has no history of transmogrification.")
                CourtTrial.juryAgrees(this)
            }
            option("A kitchen revolution!") {
                player<Neutral>("My client is clearly creating a machine that will revolutionize your kitchen! It doesn't transform people into chickens, it transforms chickens into tasty meals. My client has invented the chicken nugget!")
                // The jury's reaction isn't recorded.
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.prosecuteProfessor() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The chicken incident.") {
                    choice("Ask about:") {
                        option("Describe the events, as you know them, of the chicken incident.") {
                            player<Neutral>("Describe the events, as you know them, of the chicken incident.")
                            npc<Neutral>("professor_oddenstein", "Well, I was making some final precombobulations and twiddles to my machine in the laboratory. Suddenly, this young man walks in and starts babbling about being lost and a verruca waiting for him. As it happened, I was ready to test out my machine, so I asked him if he'd be interested in helping with a transmutation experiment. I explained the experiment in full, and he said it sounded more exciting than what he was supposed to be doing.")
                            player<Quiz>("What happened next?")
                            npc<Neutral>("professor_oddenstein", "He turned into a chicken.")
                            player<Quiz>("You confess? You turned Ernest into a chicken?")
                            npc<Neutral>("professor_oddenstein", "I never denied it. But, looky here, that isn't the point of this trial. As I explained, in depth, Ernest knew, full-well, the risks before agreeing to the experiment. Any resulting chickenifying is his problem, not mine.")
                            player<Quiz>("We only have your word against his, professor. Who would agree to such a risky experiment?")
                            npc<Quiz>("professor_oddenstein", "Perhaps a young man avoiding a marriage?")
                            CourtTrial.juryUnsure(this)
                        }
                        option("Did you know Ernest previously?") {
                            player<Quiz>("Did you know Ernest previously?")
                            npc<Neutral>("professor_oddenstein", "No, I've never seen him before in my life. I don't get out much, and few people make it all the way up to my laboratory.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("What was Ernest like as a chicken?") {
                            player<Quiz>("What was Ernest like as a chicken?")
                            npc<Neutral>("professor_oddenstein", "Annoying, mostly. He had a habit of pecking wires and clogging transport tubes with his feathers. I suppose it was nice to have something alive, rather than undead, about the mansion.")
                            player<Neutral>("Aha! So, you admit: Ernest was a chicken! Ladies and Gentleman of the Jury, this confession proves the pitch-black depravity of the man. He enjoyed the company of a manchicken! Clearly, he made little attempt to turn him back...")
                            npc<Neutral>("professor_oddenstein", "Now, hold up there...")
                            player<Neutral>("I think we've heard enough from you!")
                            CourtTrial.juryAgrees(this)
                        }
                    }
                }
                option("The machine.") {
                    choice("Ask about:") {
                        option("Could you tell us more about the machine you were working on?") {
                            player<Quiz>("Could you tell us more about the machine you were working on?")
                            npc<Neutral>("professor_oddenstein", "Certainly. It started life as a time machine, and a monster generator before that. They didn't work out so well - abyssal rifts, poltergeists, that sort of thing - so I reused the base materials of the machine to make a transmutational device. Recycling on that scale can lead to issues, but nothing too serious has ever come of it.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("Why is it called the 'Pouletmorph Machine'?") {
                            player<Quiz>("Why is it called the 'Pouletmorph Machine'?")
                            npc<Neutral>("professor_oddenstein", "The machine was originally supposed to do your common, bog-standard transmutations, but I named it the 'Pouletmorph Machine' when it became apparent that only chickens were being produced.")
                            player<Quiz>("When you say 'only chickens were being produced', what do you mean, exactly?")
                            npc<Neutral>("professor_oddenstein", "I mean that when I used the machine on something - or someone - it turned into a chicken.")
                            CourtTrial.juryAgrees(this)
                        }
                        option("Have you continued work on the machine?") {
                            player<Quiz>("Have you continued work on the machine?")
                            npc<Neutral>("professor_oddenstein", "No. Considering the amount of fuss it's caused, I've turned it into a coffee machine. Far less hostile.")
                            CourtTrial.juryUnsure(this)
                        }
                    }
                }
                option("Science.") {
                    choice("Ask about:") {
                        option("What kind of experiments do you normally do?") {
                            player<Quiz>("What kind of experiments do you normally do?")
                            npc<Neutral>("professor_oddenstein", "I tend towards projects that twist time about space, and then tie them in a bow of dimensionality. I also enjoy experimenting in the kitchen.")
                            player<Quiz>("So, transmutation is a new venture for you? It appears fraught with danger; you took greater care than normal with your test subjects, I take it?")
                            npc<Neutral>("professor_oddenstein", "Of course I did! I carefully explained the risks to Ernest beforehand. Transmutation is a delicate process and, before I even conducted the experiment, I made certain that I could undo whatever effect it had on the participant.")
                            CourtTrial.juryDisagrees(this)
                        }
                        option("Where do you stand on human test subjects?") {
                            player<Quiz>("Where do you stand on human test subjects?")
                            npc<Neutral>("professor_oddenstein", "I stand on their toes! Haha, a little scientist humour for you there. Uh, I believe in using human test subjects, when the experiment calls for it. Normally, I use assistants, as they take the job knowing the risks that are involved. It doesn't always work well for them, but that's the hazard of being a mad scientist's assistant. Ava is as tough as the hind quarters of an ogre, for example.")
                            player<Quiz>("In this case, why did you use an innocent civilian against his will?")
                            npc<Neutral>("professor_oddenstein", "Phooey! It wasn't against his will; he jumped at the chance! He's only lying about it to avoid getting married.")
                            CourtTrial.juryDisagrees(this)
                        }
                        option("How much are you willing to sacrifice for scientific progress?") {
                            player<Quiz>("How much are you willing to sacrifice for scientific progress?")
                            npc<Neutral>("professor_oddenstein", "What a silly question. I'm not mindless zealot when it comes to science, I'm simply curious. A better question would be: what wouldn't I sacrifice? I wouldn't sacrifice my right thumb. I'm really rather fond of it. I also like that I can roll my tongue, so I wouldn't sacrifice that.")
                            CourtTrial.juryUnsure(this)
                        }
                    }
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.defendProfessor() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The chicken incident.") {
                    choice("Ask about:") {
                        option("Describe the events, as you know them, of the chicken incident.") {
                            player<Neutral>("Describe the events, as you know them, of the chicken incident.")
                            npc<Neutral>("professor_oddenstein", "Well, I'd just transformed my toenail clippings into chicken drumsticks, and was fiddling with dials to tone down the fat content. That was when Ernest walked in. He mumbled something about directions and then lost interest once he saw the machines. I asked if he wanted to become my test subject, he said yes. I explained what was going to happen, he still said yes.")
                            player<Quiz>("What happened next?")
                            npc<Neutral>("professor_oddenstein", "Well, he turned into a chicken.")
                            player<Neutral>("I'm sorry, I think I misheard you.")
                            npc<Neutral>("professor_oddenstein", "I said he turned into a chicken!")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Did you know Ernest previously?") {
                            player<Quiz>("Did you know Ernest previously?")
                            npc<Neutral>("professor_oddenstein", "Not at all. He's not my usual crowd: a little too dim and gullible for my liking.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Did you explain the experiment in full?") {
                            player<Quiz>("Did you explain the experiment in full?")
                            npc<Neutral>("professor_oddenstein", "That I did. I explained that I was testing a transmutation device, that I could do with a test subject, and that I would - probably - be able to undo any effects.")
                            player<Neutral>("So, Ernest knew exactly what he was getting himself into and disregarded the risk!")
                            // https://runescape.wiki/w/Ernest_v._Professor_Oddenstein?oldid=3651592 gives this as the winning question.
                            CourtTrial.juryAgrees(this)
                        }
                    }
                }
                option("The machine.") {
                    choice("Ask about:") {
                        option("Could you tell us more about the machine you were working on?") {
                            player<Quiz>("Could you tell us more about the machine you were working on?")
                            npc<Neutral>("professor_oddenstein", "Certainly. It's a transfibrous wattleometer, which isn't very catchy, so I've adopted the name 'Pouletmorph Machine'. It's a pun, you see. It began life as a time machine, then a monster creation machine, and occasionally a doorstop. I reuse my materials, which can lead to strange side effects with my experiments.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Why is it called the 'Pouletmorph Machine'?") {
                            player<Quiz>("Why is it called the 'Pouletmorph Machine'?")
                            npc<Neutral>("professor_oddenstein", "The plan was to turn household items into fully cooked meals, so people could recycle their junk and get a decent meal out of it. Unfortunately, only chicken was ever produced, and the chicken was generally very, very raw.")
                            player<Quiz>("When you say 'very, very raw', what do you mean, exactly?")
                            npc<Neutral>("professor_oddenstein", "I mean that, when I used the machine on someone or something, they turned into a live chicken.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Have you continued work on the machine?") {
                            player<Quiz>("Have you continued work on the machine?")
                            npc<Neutral>("professor_oddenstein", "There must be a ghost in the machine: it's the only explanation. I've turned it into a coffee machine until I can figure out what's gone wrong.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                    }
                }
                option("Science.") {
                    choice("Ask about:") {
                        option("What kind of experiments do you normally do?") {
                            player<Quiz>("What kind of experiments do you normally do?")
                            npc<Neutral>("professor_oddenstein", "I like to work with all seven known dimensions, bending them into new and interesting shapes. Occasionally I like to whip up a meal too.")
                            player<Quiz>("So, transmutation was a new venture for you? It appears fraught with danger; I'm guessing that you took precautions?")
                            npc<Neutral>("professor_oddenstein", "Of course I did; I explained the risks to Ernest beforehand, if that's what you are getting at. Aside from getting Ernest to sign a waiver, I did everything in my power to keep him safe.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Where do you stand on human test subjects?") {
                            player<Quiz>("Where do you stand on human test subjects?")
                            npc<Neutral>("professor_oddenstein", "Practicing on humans is akin to getting married: you can put it off again and again, but, ultimately, you will have to do it at some point. All you can do is make sure you are prepared and in the right frame of mind when you do.")
                            player<Quiz>("I take it you were prepared and in the right frame of mind with Ernest, then?")
                            // The record of this line has lost its last word; "wrong." is a guess.
                            npc<Neutral>("professor_oddenstein", "More prepared than he was, it seems. Yes, I was prepared, and I believed that I could turn him back if things went wrong.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Are you careful about the risks of experimentation?") {
                            player<Quiz>("You are very careful about the risks of experimentation?")
                            npc<Neutral>("professor_oddenstein", "I am as careful as I can be. There are certain things I would never risk, for example. I wouldn't risk spilling a well-made cup of coffee, and I wouldn't risk meeting a clown. That's why I never go to the circus; clowns are beyond scary.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                    }
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.prosecuteErnest() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The chicken incident.") {
                    choice("Ask about:") {
                        option("What happened when you entered the house?") {
                            player<Quiz>("What happened when you entered the house?")
                            npc<Neutral>("court_ernest", "What didn't happen? I got kicked by a chair, chased by a witch, poked by a skeleton and lunged at by a vampyre! I managed to make my way to the top of the house, where a scientist was performing experiments in a room full of machinery.")
                            player<Quiz>("What happened then?")
                            npc<Neutral>("court_ernest", "I remember the scientist pulling a lever...and then nothing.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("Tell us about being a chicken.") {
                            player<Neutral>("Tell us about being a chicken.")
                            npc<Neutral>("court_ernest", "I don't remember anything. I just remember the professor pulling a lever and then me waking up on the floor, surrounded by feathers. I had a strong craving for chickenfeed, which I haven't quite gotten rid of since.")
                            player<Neutral>("It's not surprising you can't remember anything. Chicken brains are so much smaller than ours, and they probably don't store memories like we do.")
                            CourtTrial.juryAgrees(this)
                        }
                        option("What happened after you were transformed back into human form?") {
                            player<Quiz>("What happened after you were transformed back into human form?")
                            npc<Neutral>("court_ernest", "I can't remember much. I was dazed and my body ached, as if it had been stretched into hundreds of different shapes. There was someone else in the room, but I could barely make them out, and I made my way out of the manor soon after that.")
                            CourtTrial.juryUnsure(this)
                        }
                    }
                }
                option("The laboratory.") {
                    choice("Ask about:") {
                        option("Who was in the laboratory?") {
                            player<Quiz>("Who was in the laboratory?")
                            npc<Neutral>("court_ernest", "Just Professor Oddenstein. He was working, so I introduced myself and asked for directions.")
                            player<Quiz>("You weren't previously acquainted with the professor?")
                            npc<Neutral>("court_ernest", "No, I wasn't, although I've met my fair share of mad scientists.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("Did you see the 'Pouletmorph Machine'?") {
                            player<Neutral>("Did you see the 'Pouletmorph Machine'")
                            npc<Neutral>("court_ernest", "I saw many machines, but I didn't notice one in particular. I get the feeling that the Polymorphywotsit was the machine that the professor fiddled with when I came into the room. He mentioned something about it being a time machine, or the like.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("Did Professor Oddenstein talk to you about his work?") {
                            player<Quiz>("Did Professor Oddenstein talk to you about his work?")
                            npc<Neutral>("court_ernest", "Yes, he did. He said the machine he was working on had been a time machine, a monster generator and any number of things before. He asked if I'd like to help with his latest experiment.")
                            player<Quiz>("What did you say?")
                            npc<Neutral>("court_ernest", "I was going to say something, but, before I got to finish my sentence, he'd pulled the lever! I was going to say 'I can't leave Veronica for long'.")
                            player<Quiz>("But Oddenstein never asked SPECIFICALLY if you would mind being turned into a chicken?")
                            npc<Neutral>("court_ernest", "No, he never mentioned anything about being turned into a chicken.")
                            CourtTrial.juryAgrees(this)
                        }
                    }
                }
                option("Marriage.") {
                    choice("Ask about:") {
                        option("When are you getting married?") {
                            player<Quiz>("When are you getting married?")
                            npc<Neutral>("court_ernest", "Quite soon. Probably once this trial is finished.")
                            player<Quiz>("Has that always been the date?")
                            npc<Neutral>("court_ernest", "Uh, no. It's moved around a lot. I've had a streak of bad luck lately, what with being turned into a chicken and all. I also got trapped in a dungeon, which cancelled the last wedding.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("Are you excited about the marriage?") {
                            player<Quiz>("Are you excited about the marriage?")
                            npc<Neutral>("court_ernest", "Of course. I'm estatic! I love Veronica, and would do anything to make her happy. I just don't want our marriage to affect my adventuring, that's all. I'm sure I'll still get to go on the odd one once we're married.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("Was your marriage the reason you were walking by Draynor Manor?") {
                            player<Quiz>("Was your marriage the reason you were walking past Draynor Manor?")
                            npc<Neutral>("court_ernest", "We were heading to Falador to get my hair cut for the wedding and we got lost. Draynor Manor was close by, so I went in to get directions.")
                            player<Quiz>("Draynor Manor is a strange place to ask for hospitality. Why not go to the village to the south?")
                            npc<Neutral>("court_ernest", "Are you kidding? Draynor Manor looks way cool! I jumped at the chance to explore it and get into more adventures. Uh, and I went in to get directions, which was my main goal, of course.")
                            CourtTrial.juryDisagrees(this)
                        }
                    }
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.defendErnest() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The chicken incident.") {
                    choice("Ask about:") {
                        option("What happened when you entered the manor?") {
                            player<Quiz>("What happened when you entered the manor?")
                            npc<Neutral>("court_ernest", "I couldn't find anyone living on the bottom floors, but I came across plenty of unliving things! I got kicked by a chair and accosted by a skeleton: the usual haunted house stuff. Then I found the professor's room, up on the top floor.")
                            player<Quiz>("What happened then?")
                            npc<Neutral>("court_ernest", "I remember the Professor pulling a lever...and then nothing.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Tell us about being a chicken.") {
                            player<Neutral>("Tell us about being a chicken.")
                            npc<Neutral>("court_ernest", "I don't really remember. One moment I walked into the professor's room, and the next I was surrounded by feathers, with a craving for chickenfeed. I lost some time inbetween, but I couldn't tell you how much.")
                            player<Quiz>("So, you don't actually know, for a fact, that you were a chicken? You could have just collapsed in a bed of feathers?")
                            npc<Quiz>("court_ernest", "I...I was a chicken! I can't remember being a chicken, but why else would there be feathers around?")
                            player<Quiz>("I've woken up with no memory, surrounded by beer glasses, but that doesn't mean I was transformed into a beer barrel, does it? Were you drinking that night, Mr Ernest?")
                            npc<Neutral>("court_ernest", "I most definitely was not!")
                            CourtTrial.juryAgrees(this)
                        }
                        option("What happened after you claim you were transformed back?") {
                            player<Quiz>("What happened after you claim to have been transformed?")
                            npc<Neutral>("court_ernest", "Not much. My senses were a little dulled, but I got the feeling that someone else was in the room. I can only imagine that they were the ones who saved me from life as a chicken. Then I made my way outside, where my lovely Veronica was waiting.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                    }
                }
                option("The laboratory.") {
                    choice("Ask about:") {
                        option("Who was in the laboratory?") {
                            player<Quiz>("Who was in the laboratory?")
                            npc<Neutral>("court_ernest", "Just Professor Oddenstein. He was working, so I introduced myself and asked for directions.")
                            player<Quiz>("Had you met the professor before?")
                            npc<Neutral>("court_ernest", "Nope, most definitely not.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Did you see the 'Pouletmorph Machine'?") {
                            player<Neutral>("Did you see the 'Pouletmorph Machine'")
                            npc<Neutral>("court_ernest", "There were plenty of machines, but none that really stood out. I think - but I'm not sure - that the machine you're talking about was being worked on by the professor. He mumbled something about it being a time travel machine, a monster generator and a few other things.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Did Professor Oddenstein talk to you about his work?") {
                            player<Quiz>("Did Professor Oddenstein talk to you about his work?")
                            npc<Neutral>("court_ernest", "We didn't talk for long before he chickened me, but he mentioned something about a machine that he'd been working on. He asked if I wanted to be a part of his latest experiment.")
                            player<Quiz>("And what did you say?")
                            npc<Neutral>("court_ernest", "Virtually nothing! I was in the middle of replying when he yanked the lever. He didn't wait for me to reply at all.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                    }
                }
                option("Marriage.") {
                    choice("Ask about:") {
                        option("When are you getting married?") {
                            player<Quiz>("When are you getting married?")
                            npc<Neutral>("court_ernest", "It'll happen. Soon after the trial, I would imagine.")
                            player<Quiz>("That hasn't always been the plan, has it?")
                            npc<Quiz>("court_ernest", "Not really, no. We've been unlucky and got into a number of scrapes that have postponed each of our weddings. We've planned five separate weddings - that's not unusual, right?")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Are you excited about the marriage?") {
                            player<Quiz>("Are you excited about the marriage?")
                            npc<Neutral>("court_ernest", "Of course I am. I can't wait, and it will be lovely seeing Veronica's face at the altar. I just have a few things to do before I get there.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Was your marriage the reason you walked past Draynor Manor?") {
                            player<Quiz>("Was your marriage the reason you walked past Draynor Manor?")
                            npc<Neutral>("court_ernest", "Kinda. You see, we were headed to Falador for last-minute wedding bits and pieces, and we got lost. Draynor Manor was close by, so I took the opportunity to ask for directions.")
                            player<Quiz>("Why would you choose to go to Draynor Manor rather than Draynor Village, Rimmington, or any other smaller settlements on the way?")
                            npc<Neutral>("court_ernest", "You're kidding, right? Draynor Manor is legendary: it's got all sorts of exciting things to check out, and I've never had the opportunity before.")
                            player<Neutral>("But you were on your way to the wedding! Ernest, I don't believe that you are accident-prone or given to bad luck - you're finding trouble on purpose!")
                            npc<Neutral>("court_ernest", "No, it really isn't like that! I mean, I may have been wasting a little time, and I MAY have been deliberately delaying the wedding, but I was a chicken. REALLY!")
                            player<Neutral>("If you lie to your fiance, there's little chance you won't lie to us.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                    }
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.prosecuteVeronica() {
        var asking = true
        while (asking) {
            choice("Select an option") {
                option("The chicken incident.") {
                    choice("Ask about:") {
                        option("Why were you at Draynor Manor?") {
                            player<Quiz>("Why were you at Draynor Manor?")
                            npc<Neutral>("veronica", "We were on our way to Falador to get Ernest's hair cut for the wedding. It seems we got lost, so we stopped for directions at Draynor Manor.")
                            player<Neutral>("Why didn't you go to Draynor Village, to the south? I can think of plenty of people who would have helped you.")
                            npc<Neutral>("veronica", "Ernest loves to get into scrapes and hijinks. He'll get over it soon enough, once he has a wife and a family to look after.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("Where did Ernest go?") {
                            player<Quiz>("Where did Ernest go?")
                            npc<Neutral>("veronica", "My sweetheart went into the scary mansion. He was going to find someone to give us directions.")
                            player<Quiz>("Did he come back immediately?")
                            npc<Neutral>("veronica", "He didn't come back for ages! That's not unusual, though. He has a habit of getting into 'adventures', so I have to drag him back, usually.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("What was Ernest like as a chicken?") {
                            player<Quiz>("What was Ernest like as a chicken?")
                            npc<Neutral>("veronica", "I honestly couldn't tell you. I never saw him as a chicken, although I did have to live with the consequences. He's been getting cravings for chickenfeed, and he's been waking the neighborhood at dawn every day.")
                            player<Quiz>("Wait, you never SAW Ernest as a chicken?")
                            npc<Neutral>("veronica", "Nope!")
                            CourtTrial.juryDisagrees(this)
                        }
                    }
                }
                option("Ernest.") {
                    choice("Ask about:") {
                        option("Is Ernest the adventuring type?") {
                            player<Quiz>("Is Ernest the adventuring type?")
                            npc<Neutral>("veronica", "He has a tendency to wander off and get in trouble: nothing too serious. You can guarantee that it's just a phase - I'll make sure of that. There's no way he'll adventure when he becomes Mr Veronica.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("Does Ernest help strangers often?") {
                            player<Quiz>("Does Ernest help strangers often?")
                            npc<Neutral>("veronica", "Oh yes, although I'd question your use of the word 'help'. He got turned into a frog by a witch earlier this week. You can normally guarantee that 'adventuring' means being threatened, tortured or turned into a new and interesting creature.")
                            CourtTrial.juryDisagrees(this)
                        }
                        option("Did Ernest know Oddenstein before this incident?") {
                            player<Quiz>("Did Ernest know Oddenstein before this incident?")
                            npc<Neutral>("veronica", "Of course not! Do you think I'd let my Ernie associate with anyone so eccentric and dangerous? Ernest's friends have to go through a careful audition process with me.")
                            CourtTrial.juryUnsure(this)
                        }
                    }
                }
                option("Marriage.") {
                    choice("Ask about:") {
                        option("When are you getting married?") {
                            player<Quiz>("When are you getting married?")
                            npc<Neutral>("veronica", "As soon as possible! We keep setting dates, but things keep...coming up. This silly misunderstanding is the latest of them, but I'm starting to make a list: getting locked in a dungeon, being transformed into a frog, arguing with goblin generals, baking a cake for the Duke of Lumbridge...")
                            CourtTrial.juryUnsure(this)
                        }
                        option("Is Ernest excited about the marriage?") {
                            player<Quiz>("Is Ernest excited about the marriage?")
                            npc<Neutral>("veronica", "Of course he is! He's as excited as I am, and we talk about it all the time; he's such a good listener. We're going to get married, settle down in Falador, have seven or eight children, and Ernest will get a job bringing in 50 or 60,000 gold a year.")
                            player<Neutral>("Thank you, that's quite enough.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("Was your marriage the reason you were walking by Draynor Manor?") {
                            player<Quiz>("Was your marriage the reason you walked past Draynor Manor?")
                            npc<Neutral>("veronica", "How did you know? We were headed to Falador so Ernest could get a fabulous haircut for the wedding. Ernest gets lost so easily, though, and he was eager to ask for directions. Such a helpful boy. Of course, we've missed the appointment at the hairdressers and now the church, so we're still not married. I'll cuff him and drag him to a priest if I have to.")
                            CourtTrial.juryUnsure(this)
                        }
                    }
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.defendVeronica() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The chicken incident.") {
                    choice("Select an option") {
                        option("Why were you at Draynor Manor?") {
                            player<Quiz>("Why were you at Draynor Manor?")
                            npc<Neutral>("veronica", "Well, we were travelling and Ernest lost the map in a river. We saw the manor and Ernest thought someone might help with directions.")
                            player<Quiz>("Why didn't you go to Draynor Village, directly south of there. Surely that would have been more inviting?")
                            npc<Neutral>("veronica", "Ernest just loves to travel and explore. He'll change; I'll make sure of that.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Where did Ernest go?") {
                            player<Quiz>("Where did Ernest go?")
                            npc<Neutral>("veronica", "Ernie went in to ask for directions, bless him. He likes to think he is protecting me, but he often gets himself into trouble that I have to sort, or get an adventurer to sort for me.")
                            player<Quiz>("Did he come back immediately?")
                            npc<Neutral>("veronica", "Not at all. He was gone a long, long time. That's not unusual, but it was still irritating.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("What was Ernest like as a chicken?") {
                            player<Quiz>("What was Ernest like as a chicken?")
                            npc<Neutral>("veronica", "I would have loved to see it, but unfortunately I never saw Ernest as a chicken. Instead, I'm left to put up with the curious chicken mannerisms he's got now. He pecks crumbs from my lap: it's embarassing.")
                            player<Quiz>("Wait, you never SAW him as a chicken?")
                            npc<Neutral>("veronica", "Nope!")
                            player<Neutral>("Then you can't be sure he was a chicken at all!")
                            CourtTrial.juryAgrees(this)
                        }
                    }
                }
                option("Ernest.") {
                    choice("Ask about:") {
                        option("Is Ernest the adventuring type?") {
                            player<Quiz>("Is Ernest the adventuring type?")
                            npc<Neutral>("veronica", "He's an adventurer, but not a successful one. I have plans to squeeze every last drop of adventure out of him. Just you wait.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Does Ernest help strangers often?") {
                            player<Quiz>("Does Ernest help strangers often?")
                            npc<Neutral>("veronica", "I wouldn't call it 'helping' but Ernest has a habit of getting involved with other people's disputes, adventures and conversations. It rarely if ever ends well for him, bless his cotton socks.")
                            player<Quiz>("In your experience, does Ernest have a habit of exaggerating what has happened to him?")
                            npc<Neutral>("veronica", "I'm certain that he makes things up to impress me. What can I say? He's an adventurer, and adventurers can't help but exaggerate their achievements. It makes them feel special.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Did Ernest know Oddenstein before this incident?") {
                            player<Quiz>("Did Ernest know Oddenstein before this incident?")
                            npc<Neutral>("veronica", "Not at all! I keep a log of all Ernest's friends and how long he spends with each of them, and I'm certain that Oddenstein's name isn't on there.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                    }
                }
                option("Marriage.") {
                    choice("Ask about:") {
                        option("When are you getting married?") {
                            player<Quiz>("When are you getting married?")
                            npc<Neutral>("veronica", "As soon as possible! We keep setting dates, but things crop up, like this silly misunderstanding. My parents say that Ernest has commitment issues, but I refuse to believe that. I'd kill him if it were true.")
                            player<Quiz>("So, your parents think he could be fabricating these stories to get out of the wedding?")
                            npc<Neutral>("veronica", "Don't you dare say that! He just needs a decent run up before he goes through with the wedding.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Is Ernest excited about the marriage?") {
                            player<Quiz>("Is Ernest excited about the marriage?")
                            npc<Neutral>("veronica", "You cannot believe how excited he is! We've spent hours shopping for the right dress, the right flowers, the most beautiful doilies...")
                            player<Neutral>("Thank you, that's quite enough.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Was your marriage the reason you were walking by Draynor Manor?") {
                            player<Quiz>("Was your marriage the reason you went walking by Draynor Manor?")
                            npc<Neutral>("veronica", "How did you know? We were headed to Falador to get Ernie a haircut before the wedding. We got lost of course, so we stopped off at the mansion for directions. Of course, by the time Ernest came back, we'd missed the appointment at the church, so we're not married just yet. I can guarantee that we will be in the next few months, though. On his head be it.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                    }
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.prosecuteAva() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The chicken incident.") {
                    choice("Ask about:") {
                        option("Why were you at Draynor Manor?") {
                            player<Quiz>("Why were you at Draynor Manor?")
                            npc<Neutral>("ava_2", "I'd recently passed an initiation to become the professor's new assistant. He said I was as tough as an ogre's hind quarters, which I took to be a compliment.")
                            player<Quiz>("So, you haven't been there long? In the time that you've been there, have you noticed anything odd?")
                            npc<Neutral>("ava_2", "It's a haunted mansion; your definition of 'odd' might need some refining. I stayed mostly in my room or in the laboratory. I noticed very little that I would consider 'odd' in those rooms.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("Did you see Ernest?") {
                            player<Quiz>("Did you see Ernest?")
                            npc<Neutral>("ava_2", "I saw no other living humans, only myself and the Professor. Oh, and the witch.")
                            player<Quiz>("Perhaps you heard Ernest's voice? Maybe you came across his personal belongings? A t-shirt filled with feathers?")
                            npc<Neutral>("ava_2", "Nothing of the kind. I stand by my previous comments.")
                            CourtTrial.juryDisagrees(this)
                        }
                        option("Did you see a chicken?") {
                            player<Quiz>("Did you see a chicken?")
                            npc<Neutral>("ava_2", "Yes, I did see a chicken. I assumed it was the professor's pet or something. There was chickenfeed around.")
                            player<Quiz>("Did the chicken have a name?")
                            npc<Neutral>("ava_2", "The professor kept shouting at it. 'Ernest, stop pecking the wires!', that sort of thing.")
                            CourtTrial.juryAgrees(this)
                        }
                    }
                }
                option("The professor.") {
                    choice("Ask about:") {
                        option("How do you like working for the professor?") {
                            player<Quiz>("How do you like working for the Professor?")
                            npc<Neutral>("ava_2", "He's eccentric, like any mad scientist worth his salt. Most scientists will snap their fingers and expect you to come running, while the professor lets me get on with my own things. I prefer it that way.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("Have you known the professor long?") {
                            player<Quiz>("Have you known the Professor long?")
                            npc<Neutral>("ava_2", "No, I saw his advert for an assistant in Draynor Village bank and applied. That was the first time I'd met him. He's made a name for himself in the scientific journals, don't you know.")
                            player<Quiz>("He's well-respected among the scientific community?")
                            npc<Neutral>("ava_2", "As much as any mad scientist can be. His killowatt portal raised a few eyebrows.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("Has the professor tried any experiments on you?") {
                            player<Quiz>("Has the professor tried any experiments on you?")
                            npc<Neutral>("ava_2", "Hardly. I wouldn't abide such an absurd notion. I'm there to assist, not be a guinea pig. That's what passing civilians are for.")
                            CourtTrial.juryAgrees(this)
                        }
                    }
                }
                option("Science.") {
                    choice("Ask about:") {
                        option("What kind of experiments has the professor done?") {
                            player<Quiz>("What kind of experiments has the professor done?")
                            npc<Neutral>("ava_2", "The professor can be secretive. His past projects have focused mostly on the manipulation of space and time. That's how he managed to open a portal to another dimension.")
                            player<Quiz>("Do you know of him attempting to transmogrify people?")
                            npc<Neutral>("ava_2", "To be honest, it's a field of science that's slightly below the professor. I saw no equipment in the lab to suggest that he was attempting transmogrification.")
                            CourtTrial.juryDisagrees(this)
                        }
                        option("What kind of experiments do you do?") {
                            player<Quiz>("What kind of experiments do you do?")
                            npc<Neutral>("ava_2", "My current line of research involves improving equipment and weapons with a fusion of magic and science. I recently invented a backpack that accumulates arrows you've shot.")
                            player<Quiz>("So, you don't have much interest in transforming people?")
                            npc<Neutral>("ava_2", "Of course not. I avoid working with others whenever possible.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("Where do you stand on human test subjects?") {
                            player<Quiz>("Where do you stand on human test subjects?")
                            npc<Neutral>("ava_2", "I heartily encourage it. We've got a pool of gullible adventurers to draw from, so why not use them? They're always willing, as long as there's a reward on the table.")
                            player<Quiz>("Doesn't it strike you as cruel?")
                            npc<Neutral>("ava_2", "Not really. But, clearly, after this fiasco we're going to have to get written consent, and that's just a load of red tape and bureaucratic blather.")
                            CourtTrial.juryUnsure(this)
                        }
                    }
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.defendAva() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The chicken incident.") {
                    choice("Ask about:") {
                        option("Why were you at Draynor Manor?") {
                            player<Quiz>("Why were you at Draynor Manor?")
                            npc<Neutral>("ava_2", "I was unpacking my room after passing my initiation. Professor Oddenstein obviously knows talent when he sees it, and gave me the position of his assistant.")
                            player<Quiz>("In the time you've been there, have you noticed anything odd?")
                            npc<Neutral>("ava_2", "Dancing chairs, skeletons in cupboards, witch neighbours: it depends what you classify as 'odd'. I can't think of anything that seemed odder than what I just mentioned.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Did you see Ernest?") {
                            player<Quiz>("Did you see Ernest?")
                            npc<Neutral>("ava_2", "Not at all. You normally hear adventurers banging about the house, screaming and running. I didn't hear anything when Ernest supposedly came in.")
                            player<Quiz>("Perhaps you heard his voice? Maybe you saw his personal belongings?")
                            npc<Neutral>("ava_2", "I said no. I haven't changed my mind.")
                            player<Neutral>("Interesting! Ernest claimed to have been exploring Draynor Manor before being turned into a chicken; perhaps he was never there to begin with, and was just trying to ditch his fiance!")
                            CourtTrial.juryAgrees(this)
                        }
                        option("Did you see a chicken?") {
                            player<Quiz>("Did you see a chicken?")
                            npc<Neutral>("ava_2", "Yeah, I did. I assumed it was the Evil Chicken, until Oddenstein started talking to it.")
                            player<Quiz>("Did the chicken have a name?")
                            npc<Neutral>("ava_2", "The professor called it by the name of 'Ernest'. It kept pecking at the professor's wires and soiling the floor.")
                            player<Neutral>("Uh, that could have been a coincidence! It could have been a pet chicken, ironically named Ernest.")
                            npc<Neutral>("ava_2", "Yes, and my next experiment will involve putting wings on pigs.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                    }
                }
                option("The professor.") {
                    choice("Ask about:") {
                        option("How do you like working for the Professor?") {
                            player<Quiz>("How do you like working for the professor?")
                            npc<Neutral>("ava_2", "He gets on with his work and rarely needs me, strangely enough. That's how I like it. I get to work on my own stuff and we occasionally share materials and findings.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Have you known the professor long?") {
                            player<Quiz>("Have you known the professor long?")
                            npc<Neutral>("ava_2", "Only as long as I've been employed by him. I answered an ad in the Draynor Village bank and got the job on first interview. He seems eccentric, but that's a badge of merit in mad scientist circles.")
                            player<Quiz>("Is he well-respected among the scientific community?")
                            npc<Neutral>("ava_2", "They did a four-page spread in a scientific journal last month. Seems that portals to the killowatt realm are all the rage nowadays.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Has the professor tried any experiments on you?") {
                            player<Quiz>("Has the professor tried any experiments on you?")
                            npc<Neutral>("ava_2", "He would never try it, if he knows what's good for him. I'm a helper, a muse and a confidant all rolled into one. Adventurers and lost strangers are the ones he should be testing on.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                    }
                }
                option("Science.") {
                    choice("Ask about:") {
                        option("What kind of experiments has the professor done?") {
                            player<Quiz>("What kind of experiments has the professor done?")
                            npc<Neutral>("ava_2", "He's secretive about any current experiments. I'd guess that he's superstitious and doesn't want to curse them. Previously he's been tampering with time and space, dimensionality and phasing. That sort of mumbo jumbo.")
                            player<Quiz>("Do you know if he's ever transmogrified anyone?")
                            npc<Neutral>("ava_2", "Transmogrifying something is a step on the path to being a mad scientist, like dissecting a frog or reanimating a corpse. You have to try it at least once. Has he been doing it recently, though? I don't think so.")
                            CourtTrial.juryAgrees(this)
                        }
                        option("What kind of experiments do you do?") {
                            player<Quiz>("What kind of experiments do you do?")
                            npc<Neutral>("ava_2", "My current line of research involves improving equipment and weapons with a fusion of magic and science. I recently invented a backpack that accumulates arrows you've shot.")
                            player<Quiz>("So, you don't have much interest in transforming people?")
                            npc<Neutral>("ava_2", "I got out of that phase pretty early. I'm more interested in the psychology of adventurers, and the practical applications of an undead feather.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                        option("Where do you stand on human test subjects?") {
                            player<Quiz>("Where do you stand on human test subjects?")
                            npc<Neutral>("ava_2", "If they are willing and gullible, I'd say they are fair game. No-one will miss the odd adventurer.")
                            player<Quiz>("Doesn't it strike you as cruel?")
                            npc<Neutral>("ava_2", "Not really. But, I'm sure that human test subjects will be harder to come by after this fiasco.")
                            // The jury's reaction isn't recorded.
                            CourtTrial.juryUnsure(this)
                        }
                    }
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.prosecutionCase() {
        npc<Quiz>("court_prosecutor", "Members of the Jury, I am going to present you with evidence that decisively proves Professor Oddenstein transmogrified Ernest into a chicken without his consent. First, I submit the chicken feather, found on the person of Professor Oddenstein. Why would a man of science have a chicken feather on him?")
        statement("The Prosecution presents the feather as evidence.")
        npc<Neutral>("court_prosecutor", "Second, the mysterious 'Pouletmorph Machine': the professor refuses to go into the details of the machine's workings, for fear of someone stealing his ideas, or so he says. It is more likely that it will incriminate him!")
        statement("The Prosecution presents the 'Pouletmorph Machine' as evidence.")
        npc<Neutral>("court_prosecutor", "Last, but certainly not least, fingerprints were found on the 'Pouletmorph Machine' and a bag of chickenfeed in the professor's laboratory. Members of the Jury, this man is guilty! The Prosecution calls Ernest.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_prosecutor", "Ernest, could you please describe the events of the case as you know them?")
        npc<Neutral>("court_ernest", "Well, Veronica and I got lost, so I went up to Draynor Manor to ask for directions. After finding the professor, the next thing I remember is waking up with feathers around me and a craving for chickenfeed.")
        npc<Quiz>("court_prosecutor", "Did the Professor ask you if you wanted to be turned into a chicken?")
        npc<Neutral>("court_ernest", "No, he certainly didn't.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_prosecutor", "The Prosecution calls Ava.")
        CourtTrial.stand(this, 4)
        npc<Quiz>("court_prosecutor", "Miss Ava, I believe you observed some of the occurrences described by Ernest?")
        // The record of this line stops at "house,"; "then yes." is a guess.
        npc<Neutral>("ava_2", "If you mean I saw a chicken running around the house, then yes.")
        npc<Quiz>("court_prosecutor", "Did the chicken have a name?")
        npc<Neutral>("ava_2", "Yes, the professor occasionally shouted 'Ernest, stop pecking the wires'!")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_prosecutor", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant performed an illegal transmogrification on an innocent bystander.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_prosecutor", "By stopping to ask for directions, Ernest only got more lost. The professor took advantage of this helpless man and forced him into an existence of pecking, strutting and clucking.")
    }

    private suspend fun Player.defenceCase() {
        npc<Neutral>("court_defender", "Members of the Jury, I am going to present you with evidence that decisively proves Professor Oddenstein is falsely accused. The Prosecution has kindly pointed out that the feather was found on Professor Oddenstein. It could have been from his bed, which, like most beds, is stuffed with feathers. Why must we assume that the doctor transforms people into chickens, when a far more sensible solution is being presented to us? The Prosecution has also brought my client's 'Pouletmorph Machine', into question. The Prosecution has also pointed out several fingerprints belonging to my client. Is it any surprise that items in the professor's OWN laboratory have his fingerprints on them? I would find it more interesting if Ernest's fingerprints were not found. These prints prove nothing. The Defence calls Ava.")
        CourtTrial.stand(this, 4)
        npc<Quiz>("court_defender", "Miss Ava, what can you tell me about the professor's experiments?")
        npc<Neutral>("ava_2", "Not much. I've been working hard on my own.")
        npc<Neutral>("court_defender", "So, you can't tell us about his 'Pouletmorph Machine'.")
        npc<Neutral>("ava_2", "Not really, no.")
        npc<Quiz>("court_defender", "You said you saw a chicken around the house. Did you ever see a man, named Ernest?")
        npc<Neutral>("ava_2", "No, I never did.")
        npc<Quiz>("court_defender", "So, that could have just been a stray chicken?")
        npc<Neutral>("ava_2", "Occam's Razor. It's the most likely answer.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_defender", "The Defence calls Veronica.")
        CourtTrial.stand(this, 1)
        npc<Quiz>("court_defender", "Miss Veronica, can you tell me exactly what happened to you during the events of this 'crime'?")
        npc<Neutral>("veronica", "Well, we got lost. So, Ernest went into Draynor Manor to ask directions. I waited by the gate but he didn't come back.")
        npc<Quiz>("court_defender", "What state was he in when you next saw him?")
        npc<Neutral>("veronica", "He came out of the mansion a bit confused, talking about turning into a chicken. I assumed he was making up stories again to delay the wedding.")
        npc<Quiz>("court_defender", "Does he have a habit of doing that?")
        npc<Neutral>("veronica", "He just gets cold feet. He also has a habit of wandering off with strange people.")
        npc<Quiz>("court_defender", "And you never saw him in the form of a chicken? All you have is his word?")
        npc<Neutral>("veronica", "Yes, that's true.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_defender", "The Defence calls Ernest.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_defender", "Ernest, could you describe the events of the case as you know them?")
        npc<Neutral>("court_ernest", "Well, Veronica and I got lost, so I went up to Draynor Manor to ask for directions. Next thing I remember is waking up to find feathers around me and a craving for chickenfeed.")
        npc<Quiz>("court_defender", "So, you don't remember being a chicken? You just assumed that, because of the feathers and the craving, that you turned into a chicken?")
        npc<Neutral>("court_ernest", "Well, it seemed like a pretty logical leap to me.")
        npc<Neutral>("court_defender", "Assumptions are not facts! You have no proof that you were a chicken and there were no witnesses to the event.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_defender", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regard to these crimes.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_defender", "The Prosecution has built their case on foundations that are circumstantial at best. The professor is an old man who is looking to make the world a better place through invention.")
    }

    companion object {
        private const val CASE = 14
    }
}

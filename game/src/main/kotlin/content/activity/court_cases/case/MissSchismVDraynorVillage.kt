package content.activity.court_cases.case

import content.activity.court_cases.CourtCase
import content.activity.court_cases.CourtCases
import content.activity.court_cases.CourtTrial
import content.activity.court_cases.Fingerprints
import content.activity.court_cases.Verdict
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Miss Schism v. Draynor Village.
 * https://runescape.wiki/w/Transcript:Miss_Schism_v._Draynor_Village
 */
class MissSchismVDraynorVillage :
    Script,
    CourtCase {

    init {
        CourtTrial.cases[CASE] = this

        npcOperate("Talk-to", "miss_schism") { (target) ->
            if (!target.id.startsWith("court_cell")) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            interviewMissSchism()
        }

        npcOperate("Talk-to", "bank_guard_draynor") {
            if (!CourtCases.onCase(this, CASE)) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            interviewBankGuard()
        }

        npcOperate("Talk-to", "morgan") {
            if (!CourtCases.onCase(this, CASE)) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            interviewMorgan()
        }
    }

    override fun evidence(player: Player) = listOf("Fingerprint.", "Leaflet.")

    override fun witnesses(player: Player) = listOf("Miss Schism.", "Bank guard.", "Morgan.")

    override suspend fun Player.opening() {
        player<Neutral>("Members of the Jury, I am going to present you with evidence that decisively proves that Miss Schism spread slanderous rumours and interfered with an ongoing investigation.")
    }

    override suspend fun Player.present(index: Int) {
        when (index) {
            1 -> fingerprint()
            2 -> leaflet()
        }
    }

    override suspend fun Player.examine(index: Int) {
        when (index) {
            1 -> {
                player<Neutral>("The ${side()} calls Miss Schism.")
                missSchism()
            }
            2 -> {
                player<Neutral>("The ${side()} calls the bank guard.")
                bankGuard()
            }
            3 -> {
                player<Neutral>("The ${side()} calls Morgan.")
                morgan()
            }
        }
    }

    private fun Player.side() = if (CourtCases.prosecuting(this)) "Prosecution" else "Defence"

    private suspend fun Player.interviewMissSchism() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("I'm investigating you on charges of slander. It looks like your gossiping days are nearing an end!")
            npc<Angry>("miss_schism", "How dare you! I'll have you know that I just like collecting information on other people. That's all.")
            return
        }
        player<Neutral>("Sorry to bother you, but I've got some bad news. I'm investigating you on charges of slander and I need to ask some questions.")
        npc<Neutral>("miss_schism", "Well, it's all preposterous, but I have nothing to hide. Ask away, my dear.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("What have you said that could be considered slanderous?") {
                    player<Quiz>("What have you said that could be considered slanderous?")
                    npc<Neutral>("miss_schism", "Nothing at all! I would never say a bad word against anyone who didn't deserve it. I enjoy talking to others and bringing everyone up-to-date with local events.")
                }
                option("What do you know about the bank robbery?") {
                    player<Quiz>("What do you know about the bank robbery?")
                    npc<Neutral>("miss_schism", "My dear, the things I could tell you! First, did you know that the Wise Old Man did it? I couldn't believe it at first. Honestly, I don't understand why I'm in jail for telling the truth and he's not! I didn't rob a bank!")
                    player<Neutral>("You're in jail because you interfered with an ongoing investigation by spreading gossip and being nosy. What if they can't convict him because of your interfering?")
                    npc<Neutral>("miss_schism", "Well, if they'd done their job properly, I wouldn't have had to investigate at all. I mean, really, it's a clear-cut case.")
                    player<Quiz>("So you admit to 'investigating' the case on your own? What did you do?")
                    npc<Neutral>("miss_schism", "I watched the security recording. A guard was happy to show it to me, after I gave him some stew. Then, when the old man was out of his house, I decided to have a look around. He has so many expensive things now, but he was poor before the bank robbery!")
                    player<Quiz>("You went in his house? That's breaking and entering!")
                    npc<Neutral>("miss_schism", "It was for the good of the community! We don't need riff-raff like him living there.")
                }
                option("Why do you sit outside all day?") {
                    player<Quiz>("Why do you sit outside on a stool all day?")
                    npc<Neutral>("miss_schism", "It's not because it's comfortable, I can tell you that, my dear. The farmer's market brings so many thieves and pickpockets to the village, so I like to keep an eye out. It also gives me the chance to gather donations for a fund I have been working on; we plan to restore Draynor Manor to former glories, don't you know?")
                    player<Neutral>("So, you care very deeply for your community's safety and the upkeep of historic monuments.")
                    npc<Neutral>("miss_schism", "Well of course, dear. We can't let Draynor go to rack-and-ruin like Rimmington, can we dear?")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.interviewBankGuard() {
        npc<Quiz>("bank_guard_draynor", "Yes?")
        // The guard's answers about the robbery recording aren't part of the case.
        choice("What would you like to say?") {
            option("I need to speak to you about Miss Schism's court case.") {
                questionBankGuard()
            }
            option("Sorry, I don't want anything.") {
                player<Neutral>("Sorry, I don't want anything.")
            }
        }
    }

    private suspend fun Player.questionBankGuard() {
        player<Neutral>("Hello. I'm investigating charges against Miss Schism for slander. Could I ask you a few questions?")
        npc<Angry>("bank_guard_draynor", "That nosey-parker? She doesn't just spread lies, she interfered with ongoing investigations.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("How has she interfered with your investigation?") {
                    player<Quiz>("How has she interfered with your investigation?")
                    npc<Neutral>("bank_guard_draynor", "She went snooping around the old man's house, for starters. We had the joint staked out for months, waiting for his next move, and she strolls in and tampers with the evidence! That's not all, either: she's been telling everyone that the old man robbed the bank, and has been slandering our abilities as policemen and women. You can't perform an undercover investigation if the town gossip is telling everyone about it.")
                }
                option("What slanderous things has Miss Schism said?") {
                    player<Quiz>("What slanderous things has Miss Schism said?")
                    npc<Neutral>("bank_guard_draynor", "What hasn't she said, and who hasn't she annoyed? She's taken a pop at the farmers of the town - the same farmers who bring so much tourism and trade to the village - and she's been chinwagging about the Wise Old Man, a suspect in a recent bank robbery. We can't be covert in investigating him if she's forever telling people that he's the focus of our investigation!")
                }
                option("What do you know about Miss Schism?") {
                    player<Quiz>("What do you know about Miss Schism?")
                    npc<Neutral>("bank_guard_draynor", "You know what? She's only become a nuisance very recently. She genuinely cares about the village, working for the Draynor Manor Restoration Fund, and she's just started a community watch program. For all of her irritating quirks, she really wants Draynor to be the best place to live.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.interviewMorgan() {
        player<Neutral>("Hi, I'm investigating allegation against Miss Schism for saying slanderous things against several individuals. I'd like to ask you a few questions.")
        npc<Neutral>("morgan", "I don't like speaking badly of any one, but I will try to answer as best as I can.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("What slanderous things has Miss Schism said?") {
                    player<Quiz>("What slanderous things has Miss Schism said?")
                    npc<Neutral>("morgan", "I hardly ever hear from her directly; I get the feeling that she's taken a dislike to me and my wife. When we first moved here, she was the first in line to greet us, and brought a casserole over for us to eat. But you could see her eyes glancing at our possessions, and she was already making snap judgments. Lo and behold, the next day, we heard gossip that some poor, untidy folk had moved into Draynor and they were full of foreign ideas.")
                    player<Quiz>("Foreign ideas?")
                    npc<Neutral>("morgan", "I mentioned to Miss Schism that someone should get a vampyre slayer to kill Count Draynor, but she branded the idea as 'outlandish'. Still, it worked, and we're vampyre-free!")
                }
                option("What do you know about Miss Schism?") {
                    player<Quiz>("What do you know about Miss Schism?")
                    npc<Neutral>("morgan", "Not very much. Ever since we moved here, she's kept her distance because we're not 'local'. Happily, she's the exception, as the rest of the village is very friendly.")
                }
                option("What do you know about the bank robbery?") {
                    player<Quiz>("What do you know about the bank robbery?")
                    npc<Neutral>("morgan", "Not very much, as it happened before we moved here. It sounds like a tragedy: some people were killed and their bodies were robbed. I hear rumours that the Wise Old Man did it, but I don't believe them: he's been nothing but kind to us since we moved here, and the gossip has the whiff of Miss Schism about it.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.fingerprint() {
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: A fingerprint found in the Wise Old Man's house.")
        val prosecuting = CourtCases.prosecuting(this)
        if (!Fingerprints.matched(this)) {
            if (prosecuting) {
                player<Neutral>("You'll, uh, see a fingerprint. It could be a maze for fleas.")
            } else {
                player<Neutral>("You'll, uh, see a fingerprint. It could also be a maze for fleas.")
            }
            CourtTrial.juryDisagrees(this)
            return
        }
        if (prosecuting) {
            player<Neutral>("This fingerprint was found in the Wise Old Man's house, a location involved in an ongoing investigation. Miss Schism's fingerprint had no reason to be there, beyond her decision to investigate the scene for herself, thus contaminating it!")
        } else {
            player<Neutral>("The fingerprint may well have been found in the Wise Old Man's house, but I could list off a number of reasons for why it's in there. For one, she's an active member of the community, and could have been in his house to iscuss one.")
        }
        CourtTrial.juryAgrees(this)
    }

    private suspend fun Player.leaflet() {
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: A leaflet.")
        if (CourtCases.prosecuting(this)) {
            statement("The Prosecution presents the leaflet as evidence.")
            choice {
                option("It's a really boring leaflet.") {
                    player<Neutral>("This leaflet was found on Miss Schism when she was arrested. It's incredibly boring, and about saving some old house that virtually no one cares about.")
                    CourtTrial.juryUnsure(this)
                }
                option("This leaflet is in support of a pointless cause.") {
                    player<Neutral>("This leaflet was found on Miss Schism when she was arrested. It's yet another busy-body cause, making hard-working citizens feel guilty that they aren't doing enough for their community.")
                    CourtTrial.juryAgrees(this)
                }
                option("This leaflet is for a worthwhile charity.") {
                    player<Neutral>("This leaflet was found on Miss Schism when she was arrested. It's for a worthwhile charity that she runs, but the people of Draynor Village surely can't afford to contribute to it.")
                    CourtTrial.juryDisagrees(this)
                }
            }
            return
        }
        choice {
            option("It's a well-written leaflet.") {
                player<Neutral>("This leaflet is really professional and well-written. It's convinced me to give as much as I can to the charity.")
                CourtTrial.juryUnsure(this)
            }
            option("This leaflet is in support of a pointless cause.") {
                player<Neutral>("Unfortunately, this is yet another of Miss Schism's leaflets. The leaflets may seem worthless and a nuisance, but we need people like her to champion causes that we wouldn't otherwise hear about.")
                CourtTrial.juryDisagrees(this)
            }
            option("This leaflet is for a worthwhile charity.") {
                player<Neutral>("This leaflet was found on Miss Schism when she was arrested. It's for a worthwhile charity that she is involved in heavily: trying to save Draynor Manor for future generations. You cannot dispute that she has the community's best interests at heart.")
                CourtTrial.juryAgrees(this)
            }
        }
    }

    private suspend fun Player.missSchism() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("Have you said anything that could be considered slanderous?") {
                        player<Quiz>("Have you said anything that could be considered slanderous?")
                        npc<Neutral>("miss_schism", "I most certainly have not, my dear! I'd never say a bad word against anyone, unless they deserved it. I enjoy talking to others, giving them local news and making everyone feel that they are part of one big, happy, well-behaved family!")
                        CourtTrial.juryUnsure(this)
                    }
                    option("What do you know about the bank robbery?") {
                        player<Quiz>("What do you know about the bank robbery?")
                        npc<Neutral>("miss_schism", "I know absolutely everything my dear, because I had the dedication to search the crime scene properly and o a better job than the guards have. To thing I am in here when the bank robber, the Wise Old Man, is still out there.")
                        player<Neutral>("You're in jail because you interfered with the investigation by being nosey and spreading gossip. What if they can't convict him because you interfered?")
                        npc<Neutral>("miss_schism", "They'd be a long way from convicting the suspect if I didn't get involved, trust me. They were a shambles.")
                        player<Quiz>("So, do you admit to 'investigating' the case on your own? What did you do?")
                        npc<Neutral>("miss_schism", "The guard was happy to show the recording of the robbery to me, after I gave him some stew. Then, when the old man was out of this house, I had a look about. He's rolling in money now, but he was poor before.")
                        player<Quiz>("You went in his house? That's Breaking and Entering!")
                        npc<Neutral>("miss_schism", "You mean, that's Being a Good Citizen! Draynor Village would be riddled with crime without me.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Why do you sit outside all day?") {
                        player<Quiz>("Why do you sit outside on a stool all day?")
                        npc<Neutral>("miss_schism", "The farmer's market has brought so many thieves to Draynor, and I'm the only one taking notes and bringing people to the police's attention. Not that they do much about it. I've even started a neighbourhood watch program, though I'm the only member at the moment. It's an opportunity to ask passers-by if they'd like to donate to the Draynor Manor Restoration Fund. I'm one of its leaders and I do what I can to get donations.")
                        player<Quiz>("So, you blackmail people into giving you cash for your 'projects'?")
                        npc<Neutral>("miss_schism", "Of course not, dear. Everyone should contribute to their community, but I certainly can't force them.")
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
                option("Have you said anything that could be considered slanderous?") {
                    player<Quiz>("Have you said anything that could be considered slanderous?")
                    npc<Neutral>("miss_schism", "Nothing at all! I make sure that everything I say is truthful and the opinions of the common man. I don't think it's a crime to enjoy telling people local village news; in fact, I think it make me better at it.")
                    CourtTrial.juryUnsure(this)
                }
                option("What do you know about the bank robbery?") {
                    player<Quiz>("What do you know about the bank robbery?")
                    npc<Neutral>("miss_schism", "I know just about everything, my dear. My investigations led me to the truth: that the old man is the bank robber. Why we can't get him behind bars is beyond me.")
                    player<Quiz>("You believe you helped with the case?")
                    npc<Neutral>("miss_schism", "Of course, my dear! My investigations led to dozens of new leads and the uncovering of some important evidence.")
                    player<Quiz>("You admit to 'investigating' the case on your own. What did you do?")
                    npc<Neutral>("miss_schism", "I watched the security recording, as a guard was happy to exchange a look for some stew. Then, when the old man was out of the house, I has a look around. He has a few things that he couldn't afford before the robbery!")
                    player<Quiz>("You went in his house? I'm not sure you can do that, Miss Schism.")
                    npc<Neutral>("miss_schism", "How else could I prove that he was the bank robber?")
                    CourtTrial.juryDisagrees(this)
                }
                option("Why do you sit outside all day?") {
                    player<Quiz>("Why do you sit outside on a stool all day?")
                    npc<Neutral>("miss_schism", "Somebody has to! Everyone else turns a blind eye to the thieving and pickpocketing, as if Draynor should be the home for bandits and highwaymen. I'm not going to let Draynor Village become Ardougne Market.")
                    player<Neutral>("So, you care very deeply for your community's safety.")
                    npc<Neutral>("miss_schism", "Of course, my dear.")
                    CourtTrial.juryAgrees(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.bankGuard() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("How has Miss Schism interfered with your investigation?") {
                        player<Quiz>("How has Miss Schism interfered with your investigation?")
                        npc<Neutral>("bank_guard_draynor", "She's broken every basic rule of policing. She's contaminated a crime scene, revealed the identity of a suspect and committted crimes in the pursuit of justice. Honestly, she's done more damage than good.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("What slanderous things has Miss Schism said?") {
                        player<Quiz>("What slanderous things has Miss Schism said?")
                        npc<Neutral>("bank_guard_draynor", "Away from the case, Miss Schism has been pretty vocal about the farmers' market. She believes it attracts thieves, and that farmers should keep their valuables in their homes, not their pockets. You know about her and the Wise Old Man: she's forever telling everyone that he's the focus of our investigation, which isn't my definition of 'covert'.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("What do you know about Miss Schism?") {
                        player<Quiz>("What do you know about Miss Schism?")
                        npc<Neutral>("bank_guard_draynor", "She's been here as long as I remember, so she's part of the furniture. I'll admit that, if you ignore the comments, the contempt of court and all that, she has the community's best interests at heart.")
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
                option("How has Miss Schism interfered with your investigation?") {
                    player<Quiz>("How has Miss Schism interfered with your investigation?")
                    npc<Neutral>("bank_guard_draynor", "She's been snooping around the old man's house, which is impressive as we've had the place staked-out for months, and nobody noticed her walking in! Then she tells everyone about her opinion on the case and what she's found out. How can you run a covert investigation if someone is shouting about it from the rooftops?")
                    CourtTrial.juryDisagrees(this)
                }
                option("What slanderous things has Miss Schism said?") {
                    player<Quiz>("What slanderous things has Miss Schism said?")
                    npc<Neutral>("bank_guard_draynor", "The farmers attract thieves, foreigners are bringing their strange ideas to Draynor, the guard aren't doing their job properly, the Wise Old Man is a criminal: everything she says borders on slander.")
                    CourtTrial.juryDisagrees(this)
                }
                option("What do you know about Miss Schism?") {
                    player<Quiz>("What do you know about Miss Schism?")
                    npc<Neutral>("bank_guard_draynor", "She's been here all her life, as far as I can tell. If you ignore the slander and the interference, she's a good-natured lady who is determined to make Draynor Village safe and civilised. She's set up a neighbourhood watch and she collects for several charities. Not bad, that.")
                    CourtTrial.juryAgrees(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.morgan() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("What slanderous things has Miss Schism said?") {
                        player<Quiz>("What slanderous things has Miss Schism said?")
                        npc<Neutral>("morgan", "That's the problem with Miss Schism: you tend to hear her slanderous comments from other people. She's spread gossip about us being 'Rimmington riff-raff' and having 'foreign ideas', all after she came over to our house with a hot casserole. She must have nosed about our house.")
                        player<Quiz>("She said you had foreign ideas?")
                        npc<Neutral>("morgan", "It's because of Count Draynor. I found it remarkable that Draynor Village hadn't staked him, and I recommended that we got an adventurer to do it for us. She called it an 'outlandish' idea, and that was about the last time we talked to her. Still, it worked! I haven had a chance to say 'I told you so', though.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("What do you know about Miss Schism?") {
                        player<Quiz>("What do you know about Miss Schism?")
                        npc<Neutral>("morgan", "Not very much. Ever since we moved here, she's kept her distance from us, because we're not from around here originally. The rest of the village is very friendly.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("What do you know about the bank robbery?") {
                        player<Quiz>("What do you know about the bank robbery?")
                        npc<Neutral>("morgan", "It happened before we got here, so I only know what other people are saying: some people were killed and then their bodies were robbed. There were rumours that the Wise Old Man did it, but I didn't believe that. He's been nothing but kind to us since we moved here, lending me books numerous times.")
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
                option("What slanderous things has Miss Schism said?") {
                    player<Quiz>("What slanderous things has Miss Schism said?")
                    npc<Neutral>("morgan", "Considering Miss Schism has only ever been to our house once before, she has still made up her mind that we are 'Rimmington riff-raff' with 'foreign ideas'. It's hard to figure where she has got those ideas from: we're from Varrock and we've barely said two sentences to her.")
                    player<Quiz>("She said that you had foreign ideas?")
                    npc<Neutral>("morgan", "We wanted to hire a vampyre slayer to get rid of Count Draynor, but Miss Schism didn't like the idea because it was 'outlandish'. Last time I looked, there was no vampyre about. I'd say we were right.")
                    CourtTrial.juryDisagrees(this)
                }
                option("What do you know about Miss Schism?") {
                    player<Quiz>("What do you know about Miss Schism?")
                    npc<Neutral>("morgan", "You probably know more than I do. She's a bit of a busybody, isn't she? She set up the neighbourhood watch and is often asking for money for neighbourhood watch schemes.")
                    CourtTrial.juryUnsure(this)
                }
                option("What do you know about the bank robbery?") {
                    player<Quiz>("What do you know about the bank robbery?")
                    npc<Neutral>("morgan", "Not much at all, and it's hard to unravel the truth from what might be lies. Someone killed a few people in there, didn't they? Then they took cash from their bodies. There's a rumour circulating that it might have been the Wise Old Man, but I take that with a pinch of garlic. He's lent us books and a cup of sugar, and seems a very nice man.")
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
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant spread vicious rumours and interfered with an investigation. She is blinded by the belief that no-one can do a job better than she can, which has caused inestimable damage to an ongoing case. What if, next time, she decides your house needs 'investigating'? We need to put her in her place, and law dictates that the place is jail!")
            } else {
                player<Neutral>("Ladies and Gentlemen of the Jury, Miss Schism puts people off their thieving while watching from her stool. She must be stopped! Normal people aren't likely to be bothered by her, but she really is quite annoying. Putting her in jail would teach her a lesson.")
            }
            npc<Neutral>("court_judge", "Very well. Now, the Defence may present their case.")
            return
        }
        if (verdict == Verdict.Won) {
            player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regard to these crimes. She is a concerned citizen looking out for her community and local traders. She should be applauded for her efforts, not thrown in jail!")
        } else {
            player<Neutral>("Ladies and Gentlemen of the Jury, I have tried very hard to demonstrate the Defendant is innocent. Miss Schism means well. She's annoying, but it's not something to be sent to jail for.")
        }
        npc<Neutral>("court_judge", "I believe we've heard enough.")
    }

    override suspend fun Player.opposition() {
        if (CourtCases.prosecuting(this)) {
            defence()
            return
        }
        npc<Neutral>("court_prosecutor", "Members of the Jury, I am going to present evidence that decisively proves that Miss Schism spread slanderous rumours and interfered with a criminal investigation. First, I would like to present a fingerprint found at the crime scene in Draynor Village. They belong to the suspect, Miss Schism, and it is believed that she went into the Wise Old Man's house to investigate herself, thus contaminating any further investigations. The Prosecution calls Miss Schism.")
        CourtTrial.stand(this, 1)
        npc<Quiz>("court_prosecutor", "What were you doing in the Wise Old Man's house?")
        npc<Neutral>("miss_schism", "It seemed to me that it was a clear-cut case, my dear, but they were taking so long to investigate it! I thought I'd go in and help. I've got an eye for detail, and might see something they missed.")
        npc<Quiz>("court_prosecutor", "So, you admit to 'investigating' the case on your own? What did you do?")
        npc<Neutral>("miss_schism", "Well, I watched the security recording. A bank guard was happy to show it to me, after I made him some stew. Then, when the old man was out of the house, I decided to have a look around. He has so many expensive things now, but he was poor before the bank robbery!")
        npc<Quiz>("court_prosecutor", "So you freely admit that you illegally entered a crime scene?")
        npc<Neutral>("miss_schism", "It was for the good of the community! We don't need riff-raff like him living here.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_prosecutor", "The Prosecution calls the bank guard.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_prosecutor", "What slanderous things has Miss Schism said?")
        npc<Neutral>("bank_guard_draynor", "What hasn't she said? She's accused the farmers of attracting thieves and murdered. She's moaned about new people moving into town, and how they aren't invested in the community. Her favourite subject, though, is the Wise Old Man. How can we covertly investigate him if she's telling everyone that he's the focus of our investigation?")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_prosecutor", "Ladies and gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant compromised an investigation by contaminating a crime scene and spreading rumours about the suspect.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_prosecutor", "While this woman roams freely, doing whatever she wants, we run the risk of letting criminals go free, and persecuting people that she feels are criminals.")
    }

    private suspend fun Player.defence() {
        npc<Neutral>("court_defender", "Members of the Jury, I am going to present you with evidence that decisively proves Miss Schism is innocent. The Prosecution has kindly pointed out that the fingerprint was found in the Wise Old Man's house; what they don't prove is why they were there. I can think of any number of reasons - popping over for a cup of tea, asking for contributions to her charities - and almost none of them are illegal or suspicious.")
        npc<Neutral>("court_defender", "I would like to direct your attention to the leaflet found on Miss Schism when arrested. It is for a charity that is trying to restore Draynor Manor to its former glory. Miss Schism is a member of the board, and works tirelessly to promote this good cause. This leaflet is a testimony to her good character. The Defence calls Miss Schism.")
        CourtTrial.stand(this, 1)
        npc<Quiz>("court_defender", "Why do you sit outside on a stool all day?")
        npc<Neutral>("miss_schism", "Well my dear, it started when they opened the farmers' market. Thieves and murderers started coming to our lovely village, pilfering from the farmers pockets and stalls. I decided to take a stand and keep an eye on things. I've started an neighborhood watch program, although I'm the only member at the moment. It's also a good opportunity to ask passers-by if they'd like to donate to the Dray nor Manor Restoration Fund. I'm, one of the leaders of the fund, and do all I can to get donations.")
        npc<Neutral>("court_defender", "So, you care very deeply for your community's safety and the upkeep of historic monuments.")
        npc<Neutral>("miss_schism", "Well, of course, my dear. You don't think I sit on a stool all day because it's comfortable, do you?")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_defender", "The Defence calls the bank guard.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_defender", "What do you know about Miss Schism?")
        npc<Neutral>("bank_guard_draynor", "I don't know much about her past, but Miss Schism's lived in Draynor Village all her life. She means well, with all her noseying around, and often brings the guards stew or cookies, as she knows how hard we work. There's the neighbourhood watch program too, which she's set up herself.")
        npc<Neutral>("court_defender", "She's a good-natured woman with the well-being of Draynor Village at heart.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_defender", "Ladies and Gentlemen of the Jury. Miss Schism is a good, upstanding citizen.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_defender", "She takes an active role in her community; and should be applauded for her efforts to help, not be thrown in jail!")
    }

    companion object {
        private const val CASE = 12
    }
}

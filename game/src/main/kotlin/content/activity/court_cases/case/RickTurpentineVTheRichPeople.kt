package content.activity.court_cases.case

import content.activity.court_cases.CourtCase
import content.activity.court_cases.CourtCases
import content.activity.court_cases.CourtTrial
import content.activity.court_cases.Fingerprints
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
 * Rick Turpentine v. The (Rich) People.
 * https://runescape.wiki/w/Transcript:Rick_Turpentine_v._The_(Rich)_People
 */
class RickTurpentineVTheRichPeople :
    Script,
    CourtCase {

    init {
        CourtTrial.cases[CASE] = this

        npcOperate("Talk-to", "rick_turpentine") { (target) ->
            if (!target.id.startsWith("court_cell") || !CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            interviewRick()
        }

        npcOperate("Talk-to", "court_richard_maney") { (target) ->
            if (!target.id.startsWith("court_cell") || !CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            interviewManey()
        }

        npcOperate("Talk-to", "court_oliver_bgard") { (target) ->
            if (!target.id.startsWith("court_cell") || !CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            interviewOliver()
        }
    }

    override fun evidence(player: Player) = listOf("Fingerprint.", "Crossbow.", "Face mask.", "Gold watch.")

    override fun witnesses(player: Player) = listOf("Rick Turpentine", "Oliver B'Gard.", "Richard Maney.")

    override suspend fun Player.opening() {
        player<Neutral>("Thank you, Your Honour. Members of the Jury, I am going to present you with evidence that decisively proves Rick Turpentine attacked an innocent traveller in an attempt to steal their belongings.")
    }

    override suspend fun Player.present(index: Int) {
        when (index) {
            1 -> fingerprint()
            2 -> crossbow()
            3 -> faceMask()
            4 -> goldWatch()
        }
    }

    override suspend fun Player.examine(index: Int) {
        val side = if (CourtCases.prosecuting(this)) "Prosecution" else "Defence"
        when (index) {
            1 -> {
                player<Neutral>("The $side calls Rick Turpentine.")
                rick()
            }
            2 -> {
                player<Neutral>("The $side calls Oliver B'Gard.")
                oliver()
            }
            3 -> {
                player<Neutral>("The $side calls Richard Maney.")
                maney()
            }
        }
    }

    private suspend fun Player.interviewRick() {
        player<Neutral>("I need to talk to you about your court case.")
        npc<Neutral>("rick_turpentine", "If you must.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The attack.") {
                    player<Quiz>("I need to discuss the alleged attack with you. Could you describe the events from your perspective?")
                    npc<Neutral>("rick_turpentine", "I merely wanted to speak to the man. I often give small gifts to those poorer than I, to bolster their spirits and bring a little joy to their life. In this case, I wanted to talk to this man about making a donation. But, when I asked him, he dismissed me and questioned the honour of both me and my family. I felt the need to defend myself.")
                    player<Quiz>("What did he say that was so offensive?")
                    npc<Neutral>("rick_turpentine", "That it was no wonder I had to beg for money, considering how I dressed.")
                    player<Neutral>("Ouch. Burn.")
                    npc<Neutral>("rick_turpentine", "Indeed! So, I defended my honour by attacking him, as any gentlemen would. I will admit that, but I did not steal from him! That is a complete fabrication on his part.")
                }
                option("Wealth redistribution.") {
                    player<Quiz>("How did you get into the profession of, um, wealth redistribution?")
                    npc<Neutral>("rick_turpentine", "I've been both affluent and poor, so I know what it is like to be on both sides of the divide. I see it as my duty to help the less-fortunate by encouraging the better-off to give what they can.")
                }
                option("The gold watch.") {
                    player<Quiz>("A gold watch was found on your person at the time of arrest. Is it yours?")
                    npc<Neutral>("rick_turpentine", "Most certainly.")
                    player<Neutral>("You don't seem like a gold watch kind of guy.")
                    npc<Neutral>("rick_turpentine", "This watch was my father's, and is my birthright. For five long years, he carried this watch in his back pocket. Then, before he died of dysentery, he gave me the watch.")
                    player<Quiz>("What's engraved on the inside?")
                    npc<Neutral>("rick_turpentine", "It says: To my dear Rich. Richard is a common name in our family. I'm the fourth!")
                    player<Quiz>("But your name is Rick. It's not quite the same, is it?")
                    npc<Neutral>("rick_turpentine", "That's the alias I have developed for my wealth redistribution scheme. My full name is Richard.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.interviewManey() {
        player<Neutral>("Hi, I need to speak with you about the court case against Rick Turpentine.")
        npc<Quiz>("court_richard_maney", "About time! Do you know how much money I lose every minute I'm locked up in here?")
        player<Quiz>("How much do you lose?")
        npc<Neutral>("court_richard_maney", "More than you are worth! Now, hurry it up: I want that felon convicted and put away so I can get back to business.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The attack.") {
                    player<Quiz>("Could you tell me about the attack?")
                    npc<Neutral>("court_richard_maney", "I had been at my estate agent's, discussing my right to evict tenants. When I left, I came face-to-face with this Turpentine lout. He asked me to deliver and stand, or something similar; I can't really remember, I ignored him at the time, thinking he was a crazy person. Then he attacked me! He shot arrows at me and, once I was wounded, he robbed me.")
                }
                option("Your business.") {
                    player<Quiz>("What line of business are you in?")
                    npc<Neutral>("court_richard_maney", "Ah, I specialise in property investment. I recently bought some rundown buildings in Varrock. I plan to flatten them and develop some luxury buildings in their place.")
                    player<Quiz>("What are the buildings currently being used for?")
                    npc<Neutral>("court_richard_maney", "Oh, theyre filled with beggars and the odd leper.")
                }
                option("The gold watch.") {
                    player<Quiz>("Did he steal a gold watch from you?")
                    npc<Neutral>("court_richard_maney", "A gold watch? Oh, yes! He did steal a gold watch from me. It's a prized possession.")
                    player<Quiz>("Can you remember what was engraved on it?")
                    npc<Neutral>("court_richard_maney", "It, uh, had my favourite fairy ring location engraved in it.")
                }
                option("Why are you in jail?") {
                    player<Neutral>("Why are you in jail? Rick Turpentine's the one accused of a crime.")
                    npc<Neutral>("court_richard_maney", "Tell me about it! I made it clear that I was too busy to appear for the case, and demanded they let me go. Seems this courthouse is above the law, as they forced to me to stay in this jail.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.interviewOliver() {
        player<Neutral>("I'd like to discuss the case against Rick Turpentine.")
        npc<Neutral>("court_oliver_bgard", "'Tis a sad tale, that. Not a sadder tale was told, of Rick Turpentine an' his gold.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Wealth redistribution.") {
                    player<Neutral>("I understand you've been given gifts from Mr Turpentine.")
                    npc<Neutral>("court_oliver_bgard", "Like an angel, he is. Rick would stop by my box an' leave gifts of gold or food so I might survive the night.")
                    player<Quiz>("Did you ever ask him where he got the gold or food from?")
                    npc<Neutral>("court_oliver_bgard", "Society 'as done it's best to forget me, so I'll turn a blind eye to a small indiscretion if it means I get to live another day.")
                }
                option("Your background.") {
                    player<Quiz>("Can you tell me about your past?")
                    npc<Neutral>("court_oliver_bgard", "Believe it or not, I were a successful bank man, back in the day. I made some bad investments and hard choices in my life. When the investments didn't turn out, my customers were going to go bankrupt, so I paid back their investments with everything I had. I didn't want 'em to suffer for my foolishness. Been living in a box ever since.")
                    player<Neutral>("That was a very noble thing to do.")
                    npc<Neutral>("court_oliver_bgard", "It were the right thing to do. I had to take responsibility for my mistakes.")
                }
                option("Rick Turpentine.") {
                    player<Quiz>("How do you know Rick Turpentine?")
                    npc<Neutral>("court_oliver_bgard", "I met 'im shortly after I'd lost my wealth. I were at my lowest point, and he helped me adjust. He pledged to do what he could for me whenever 'e had the means. Ever since then, he's kindly brought me food and money when he has owt to spare.")
                    player<Quiz>("So, he didn't try to steal from you when you met?")
                    npc<Neutral>("court_oliver_bgard", "What on earth would he steal? I live in a box and sleep in a potato sack!")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.fingerprint() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen, if I could draw your attention to Prosecution Evidence #1: A fingerprint found on the gold watch.")
        } else {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: A fingerprint found on the gold watch.")
        }
        if (!Fingerprints.matched(this)) {
            player<Neutral>("You'll, uh, see a fingerprint. I'm not entirely sure who it belongs to.")
            CourtTrial.juryDisagrees(this)
            return
        }
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("You can see that this fingerprint belongs to Rick Turpentine. Clearly, the fingerprint got there when he snatched it from Mr. Maney's pocket.")
        } else {
            player<Quiz>("You can clearly see this fingerprint belongs to Rick Turpentine. What's important to note is that Mr Maney's fingerprints were not found on the watch, although he claims it is his. Wouldn't his fingerprint be on it, if the watch is his, as he claims?")
        }
        CourtTrial.juryAgrees(this)
    }

    private suspend fun Player.crossbow() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: A crossbow.")
            statement("The Prosecution presents a crossbow as evidence.")
            choice {
                option("It's made of wood and quite dangerous.") {
                    player<Neutral>("This crossbow is made of wood and a little bit of string. They're quite dangerous weapons in a fight.")
                    CourtTrial.juryUnsure(this)
                }
                option("Mr. Turpentine was wielding it when arrested.") {
                    player<Neutral>("Mr. Turpentine was wielding it when he was arrested. Mr. Maney claims to have been attacked with a crossbow, which corroborates his story.")
                    CourtTrial.juryAgrees(this)
                }
                option("Crossbows are quite common.") {
                    player<Neutral>("Crossbows are quite common weapons. Assaults by crossbow are quite rare. Finding a court summons and then making a mess of the Prosecution argument is even rarer.")
                    CourtTrial.juryDisagrees(this)
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: A crossbow.")
        choice {
            option("It's made of wood and quite dangerous.") {
                player<Neutral>("This crossbow is made of wood and a little bit of string. They can be dangerous if not used properly, but the Defendant is clearly a dab hand with a crossbow.")
                CourtTrial.juryUnsure(this)
            }
            option("Mr. Turpentine was wielding it when arrested.") {
                player<Neutral>("Mr. Turpentine was wielding it when he was arrested. That doesn't mean he fired it at everyone he passed, though.")
                CourtTrial.juryDisagrees(this)
            }
            option("Crossbows are quite common.") {
                player<Neutral>("Crossbows are quite common weapons. I'm pretty sure I have one somewhere. It's not unusual to find that Mr. Turpentine was wielding one, as any number of people in the area probably had one too.")
                CourtTrial.juryAgrees(this)
            }
        }
    }

    private suspend fun Player.faceMask() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen, if I could draw your attention to Prosecution Evidence #3: A face mask.")
            statement("The Prosecution presents the face mask as evidence.")
            choice {
                option("Face masks are in fashion right now.") {
                    player<Neutral>("Face masks are in fashion right now. That makes the Defendant a criminal and a trendsetter - a dangerous mix.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Face masks conceal identities.") {
                    player<Neutral>("Face masks conceal identities, which is clearly what Mr. Turpentine had in mind by wearing one. He was planning to commit deeds that he didn't want to be identified for; deeds such as attacking an innocent traveller and stealing from them.")
                    CourtTrial.juryAgrees(this)
                }
                option("The accused was wearing this mask when he was arrested.") {
                    player<Neutral>("The accused was wearing this mask when he was arrested, but it doesn't hide his identity. In fact, it has the opposite effect: everyone in the community knows who Rick Turpentine is.")
                    CourtTrial.juryUnsure(this)
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen, if I could draw your attention to Prosecution Evidence #3: A face mask.")
        choice {
            option("Face masks are in fashion right now.") {
                player<Neutral>("Face masks are in fashion right now. You can't walk down the street without seeing someone wearing one. If that street is crime-ridden then you'll admittedly see bucketloads of them; all the same, they're so hot right now.")
                CourtTrial.juryAgrees(this)
            }
            option("Face masks conceal identities.") {
                player<Neutral>("Face masks conceal identities, and my client clearly didn't want to be identified. It doesn't mean that he was doing illicit activities, he just didn't want to be bothered.")
                CourtTrial.juryDisagrees(this)
            }
            option("The accused was wearing this mask when he was arrested.") {
                player<Quiz>("The accused was wearing this mask when he was arrested, but it doesn't mean anything. Since when did wearing a mask mean you were automatically a criminal?")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.goldWatch() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen, if I could draw your attention to Prosecution Evidence #4: A gold watch.")
            statement("The Prosecution presents the watch as evidence.")
            choice {
                option("Mr Maney claims the watch is his.") {
                    player<Neutral>("Mr Maney claims the watch is his. It is clear that the inscription on the watch corroborates his story.")
                    CourtTrial.juryAgrees(this)
                }
                option("Mr Turpentine claims the watch is his.") {
                    player<Neutral>("Mr Turpentine claims the watch is his. He correctly recited the engraving, although he could have memorised it when he stole it. He also says it's his name on the inside, though the engraving says 'To my dear Rich'. He claims it's short for Richard: his full name.")
                    CourtTrial.juryDisagrees(this)
                }
                option("The watch was found on the accused when arrested.") {
                    player<Neutral>("The watch was found on the accused when arrested. It's inconclusive as to who is the proper owner of the item.")
                    CourtTrial.juryUnsure(this)
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #4: A gold watch.")
        choice {
            option("Mr. Maney claims the watch is his.") {
                player<Neutral>("Mr. Maney claims the watch is his. While the inscription on the watch corroborates his story, it doesn't mean it belongs to him.")
                CourtTrial.juryDisagrees(this)
            }
            option("Mr. Turpentine claims the watch is his.") {
                player<Neutral>("Mr. Turpentine claims the watch is his, and the engraving of 'To my dear Rich' could just as easily be short for Richard: Rick's full name.")
                CourtTrial.juryAgrees(this)
            }
            option("The watch was found on the accused when arrested.") {
                player<Neutral>("The watch was found on the accused when arrested. It's inconclusive as to who is the proper owner of the item.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.rick() {
        if (CourtCases.prosecuting(this)) {
            var asking = true
            while (asking) {
                choice("Ask about:") {
                    option("The attack.") {
                        player<Quiz>("Could you describe the attack from your perspective?")
                        npc<Neutral>("rick_turpentine", "I approached the man with a proposal: pay a small donation and receive the gratitude of a poor family in return. But, when I asked him, he dismissed me and questioned the honour of both me and my family. I felt compelled to duel him.")
                        player<Quiz>("What did he say that was so offensive?")
                        npc<Neutral>("rick_turpentine", "That it was no wonder I had to beg for money, considering how I was dressed. So, I defended my honour with the crossbow, as any gentlemen would. The stealing is a complete fabrication on his part.")
                        player<Neutral>("As stinging as that remark was, it really isn't enough provocation to shoot someone!")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Wealth redistribution.") {
                        player<Quiz>("Can you tell me more about this wealth redistribution racket?")
                        npc<Neutral>("rick_turpentine", "Certainly. Having been both wealthy and poor, I know what it is like to be on both sides of the divide. I feel it is my duty to help the less-fortunate by encouraging those better off to give what they can.")
                        player<Quiz>("Or what they have on them?")
                        npc<Neutral>("rick_turpentine", "Anything will do. I've had very generous donations in the past. It's all about how you present your argument.")
                        player<Neutral>("So, you bully or threaten people into giving over their belongings? Doesn't sound like a charity I'd want to be associated with!")
                        CourtTrial.juryAgrees(this)
                    }
                    option("The gold watch.") {
                        player<Quiz>("A gold watch was found on your person at the time of arrest. Is it yours?")
                        npc<Neutral>("rick_turpentine", "Most certainly.")
                        player<Quiz>("Really? Are you trying to tell me that a pauper carries a gold watch?")
                        npc<Neutral>("rick_turpentine", "I get by, dear chap, but I am no pauper. The watch, however, was my father's, and is my birthright. For five long years, he carried this watch in his back pocket. Then, when he died of dysentry, he gave me the watch.")
                        player<Quiz>("If it's yours, what is engraved on the inside?")
                        npc<Neutral>("rick_turpentine", "It says: To my dear Rich. My father used to call me that as a wee nipper.")
                        player<Quiz>("But your name is Rick. It's not quite the same, is it?")
                        npc<Neutral>("rick_turpentine", "Rick is my cunning alias, to protect my identity. My given name is Richard.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("That's all, for now.") {
                        player<Neutral>("That's all, for now. Thank you.")
                        asking = false
                    }
                }
            }
            return
        }
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The attack.") {
                    player<Quiz>("Could you describe the events of the alleged attack from your perspective?")
                    npc<Neutral>("rick_turpentine", "I merely wanted to speak to the man. I often give small gifts to those poorer than I, to bolster their spirits and bring a little joy to their life. In this case, I wanted to talk to this man about making a donation. But, when I asked him, he dismissed me and questioned the honour of both me and my family. I felt the need to defend myself.")
                    player<Quiz>("What did he say that was so offensive?")
                    npc<Neutral>("rick_turpentine", "That it was no wonder I had to beg for money, considering how I was dressed.")
                    player<Neutral>("Ouch. Burn.")
                    npc<Neutral>("rick_turpentine", "Indeed! So, I defended my honour by attacking him, as any gentlemen would. I will admit that, but I did not steal from him! That is a complete fabrication on his part.")
                    player<Neutral>("So, you were provoked into attacking him! In a way, it was self-defence.")
                    CourtTrial.juryAgrees(this)
                }
                option("Wealth redistribution.") {
                    player<Quiz>("Can you tell me more about your plans to redistribute Gielinor's wealth?")
                    npc<Neutral>("rick_turpentine", "I would love to. It's clear to me that the wealthy are getting wealthier and the poor distinctly poorer. A little balance, a redistribution of wealth, and the poor stop getting poorer and the rich stay just as rich as they always have been.")
                    player<Quiz>("It seems a noble cause. What donations do you look for?")
                    npc<Neutral>("rick_turpentine", "Anything will do. I've had very generous donations in the past. It's all about how you present your argument.")
                    player<Neutral>("To devote so much time to charity shows a good and generous nature. This is not the kind of man to attack and steal from people.")
                    CourtTrial.juryAgrees(this)
                }
                option("The gold watch.") {
                    player<Quiz>("A gold watch was found on your person at the time of arrest. Is it yours?")
                    npc<Neutral>("rick_turpentine", "Most certainly. This watch was my father's, and is my birthright. For five long years, he carried this watch in his back pocket. Then, when he died of dysentry, he gave me the watch.")
                    player<Quiz>("What's engraved on the inside?")
                    npc<Neutral>("rick_turpentine", "It says: To my dear Rich. Richard is a common name in our family. I'm the fourth!")
                    player<Neutral>("So, Rick is short for Richard. I think we can all agree that the Defendant has as much claim on the watch as the victim.")
                    CourtTrial.juryUnsure(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.oliver() {
        if (CourtCases.prosecuting(this)) {
            var asking = true
            while (asking) {
                choice("Ask about:") {
                    option("Wealth redistribution.") {
                        player<Neutral>("I understand you have been receiving stolen goods from Mr. Turpentine.")
                        npc<Neutral>("court_oliver_bgard", "He's dropped the odd coin or loaf in my box. 'E is most kind.")
                        player<Quiz>("Did you ever ask him where he got them from?")
                        npc<Neutral>("court_oliver_bgard", "When you 'aven't eaten in days, you don't stop an' ask whether the food fell off the back of a wagon.")
                        player<Quiz>("If you found out that it was illegally obtained, would you still accept it?")
                        npc<Neutral>("court_oliver_bgard", "Yeah, I would. The amounts we're talking 'bout are so small that no one would be too out of pocket.")
                        player<Neutral>("That doesn't make his actions right in the eyes of the law! It's still stealing.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Your background.") {
                        player<Quiz>("Can you tell me about your past?")
                        npc<Neutral>("court_oliver_bgard", "Believe it or not, I were a successful bank man, back in the day. I made some bad investments and hard choices in my life. When the investments didn't turn out, my customers were going to go bankrupt, so I paid back their investments with everything I had. I didn't want 'em to suffer for my foolishness. Been living in a box ever since.")
                        player<Neutral>("Sounds like you've had some bad luck.")
                        npc<Neutral>("court_oliver_bgard", "I'd rather that it were one man's bad luck than many people's. I had to take responsibility for my mistakes.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("Rick Turpentine.") {
                        player<Quiz>("How do you know Rick Turpentine?")
                        npc<Neutral>("court_oliver_bgard", "I met 'im shortly after everything went south. I were at my lowest point, and he pledged to do what he could for me whenever 'e had the means. Ever since then, he's kindly brought me food and money when he has owt to spare.")
                        player<Quiz>("Perhaps he asked for favours in return? Got you stealing for him?")
                        npc<Neutral>("court_oliver_bgard", "Nothin' like! He's been like a brother to me for the best part of five years, 'an he ain't asked for anything in return.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("That's all, for now.") {
                        player<Neutral>("That's all, for now. Thank you.")
                        asking = false
                    }
                }
            }
            return
        }
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Wealth redistribution.") {
                    player<Neutral>("I understand you've been given gifts from Mr Turpentine to help ease your situation.")
                    npc<Neutral>("court_oliver_bgard", "'Tis true, 'tis true. Rick would stop by my box an' leave gifts of gold or food so I might live another day. 'E is most kind.")
                    player<Quiz>("Did you ever ask him where he got the gold or food from?")
                    npc<Neutral>("court_oliver_bgard", "When you 'aven't eaten in days, you don't stop an' ask whether the food fell off the back of a wagon.")
                    player<Quiz>("If you found out that it was illegally obtained, would you still accept it?")
                    npc<Neutral>("court_oliver_bgard", "Yeah, I would. The amounts we're talking 'bout are so small that no one would be too out of pocket.")
                    player<Neutral>("Would we deny Mr B'Gard the money he uses to buy his bread? The Defendant's actions may not be completely right, but in the broader scope, I think justice has been served.")
                    CourtTrial.juryAgrees(this)
                }
                option("Your background.") {
                    player<Quiz>("Can you tell me about your past?")
                    npc<Neutral>("court_oliver_bgard", "Back in the day, I were a successful bank man. I made some bad investments and hard choices in my life. When the investments didn't turn out, my customers were going to go bankrupt, so I paid back their investments with everything I had. I didn't want 'em to suffer for my foolishness.")
                    player<Neutral>("That was a very noble thing to do.")
                    npc<Neutral>("court_oliver_bgard", "It were the right thing to do. I had to take responsibility for my mistakes.")
                    CourtTrial.juryUnsure(this)
                }
                option("Rick Turpentine.") {
                    player<Quiz>("How do you know Rick Turpentine?")
                    npc<Neutral>("court_oliver_bgard", "He's been a friend to me since everything went south. He's given me kind words when I'm at my lowest, an' he drops a coin or two in my palm when I'm getting 'ungry.")
                    player<Quiz>("So, you've never witnessed him committing any crimes?")
                    npc<Neutral>("court_oliver_bgard", "No, I haven't.")
                    CourtTrial.juryAgrees(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.maney() {
        if (CourtCases.prosecuting(this)) {
            var asking = true
            while (asking) {
                choice("Ask about:") {
                    option("The attack.") {
                        player<Quiz>("Could you tell me about the attack?")
                        npc<Neutral>("court_richard_maney", "I had been discussing some business with my estate agent and, when I left, I was accosted by this Turpentine lout. He kept shouting something about delivering and standing. I can't really remember, I just ignored him. I thought he was a crazy person, begging for money. Then he attacked me! He shot volleys of arrows at me and, once I was wounded, he robbed me.")
                        player<Neutral>("A brutal attack on an innocent traveller.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Your business.") {
                        player<Quiz>("What line of business are you in?")
                        npc<Neutral>("court_richard_maney", "Ah, I specialise in property investment. I recently acquired some run-down buildings in Varrock, and I plan to replace them with more luxurious apartments.")
                        player<Neutral>("I suppose that these buildings are empty.")
                        npc<Neutral>("court_richard_maney", "Aside from the odd beggar and leper, sure.")
                        player<Quiz>("And you're finding replacement housing for them, I take it?")
                        npc<Neutral>("court_richard_maney", "I think not! They've freeloaded for long enough! They should find and pay for apartments of their own.")
                        player<Neutral>("Uh, I think we can all agree with that sentiment.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("The gold watch.") {
                        player<Quiz>("Did Rick steal a gold watch from you?")
                        npc<Neutral>("court_richard_maney", "A gold watch? Oh, yes! He did steal a gold watch from me. It's a prized possession.")
                        player<Quiz>("Could you just confirm what the engraving says on your watch?")
                        npc<Neutral>("court_richard_maney", "It, uh, had my favourite fairy ring location engraved in it.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("That's all, for now.") {
                        player<Neutral>("That's all, for now. Thank you.")
                        asking = false
                    }
                }
            }
            return
        }
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The attack.") {
                    player<Quiz>("Could you tell me about the attack?")
                    npc<Neutral>("court_richard_maney", "I had been discussing some business with my estate agent and, once I'd left, I was accosted by this Turpentine lout. He kept shouting something about delivering and standing.")
                    player<Quiz>("Stand and deliver?")
                    npc<Neutral>("court_richard_maney", "Bah, now you are doing it! I suppose you're going to shoot volleys of arrows and rob me while I lie on the floor.")
                    player<Quiz>("Mr. Maney, you're safe in a courtroom. Now, can you be sure that the Defendant was the attacker?")
                    npc<Neutral>("court_richard_maney", "I'm absolutely certain it was him. I got a good look at him while he was SHOOTING ME.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Your business.") {
                    player<Quiz>("What line of business are you in?")
                    npc<Neutral>("court_richard_maney", "Ah, I specialise in property investment. I recently bought some rundown buildings in Varrock. I plan to flatten them and develop some luxury buildings in their place.")
                    player<Quiz>("What are the buildings currently being used for?")
                    npc<Neutral>("court_richard_maney", "Squatting, mostly. I can't wait to see the lepers' and bums' faces when they realise they have to move on.")
                    player<Quiz>("Are you finding other housing for them?")
                    npc<Neutral>("court_richard_maney", "No, why should I? They don't own the property, they're just squatters.")
                    player<Neutral>("You're not making any friends with the Jury, Mr Maney.")
                    CourtTrial.juryAgrees(this)
                }
                option("The gold watch.") {
                    player<Quiz>("Did he steal a gold watch from you?")
                    npc<Neutral>("court_richard_maney", "A gold watch? Oh, yes! He did steal a gold watch from me. It's a prized possession.")
                    player<Quiz>("If it is yours, what is engraved on the inside?")
                    npc<Neutral>("court_richard_maney", "It, uh, had my favourite fairy ring location engraved in it.")
                    player<Neutral>("A lie! The watch is engraved with nothing of the sort!")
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
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant attacked the victim in an attempt to steal his belongings. We cannot send a message to the rest of Gielinor that money can be forcibly taken from the rich and given to the poor. Our society would degenerate into violence and vigilantism. It is a cruel fact of life that the poor want for basic human necessities, but that is an issue for the governors of Gielinor, not a lone man with a crossbow.")
            } else {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant attacked the victim in an attempt to steal his belongings. There is no justification in assaulting someone because they are rich. If you're poor, you should be mining your own pure essence, or killing cows, not accepting money from this dandy highwayman.")
            }
            npc<Neutral>("court_judge", "Very well. Now, the Defence may present their case.")
            return
        }
        if (verdict == Verdict.Won) {
            player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regard to these crimes. This man is working hard to bring his own brand of justice to the world. Yes, he's bashing the limbs of innocent people to do it, but it's for the benefit of the less fortunate.")
        } else {
            player<Neutral>("Ladies and Gentlemen of the Jury, I have tried very hard to demonstrate the Defendant was not conclusively the attacker. This man is working hard to bring his own brand of justice to the world. Yes, he's bashing the limbs of innocent people to do it, but it's for the benefit of the less fortunate.")
        }
        npc<Neutral>("court_judge", "I believe we've heard enough.")
    }

    override suspend fun Player.opposition() {
        if (CourtCases.prosecuting(this)) {
            defence()
            return
        }
        npc<Neutral>("court_prosecutor", "Members of the Jury, I am going to present you with evidence that decisively proves Rick Turpentine attacked an innocent traveller in an attempt to steal their belongings. First, the mask. Face masks conceal identities, which is clearly what Mr. Turpentine had in mind by wearing one. He was planning to commit deeds that he didn't want to be identified for; deeds such as attacking an innocent traveller and stealing from them.")
        statement("The Prosecution presents the mask as evidence.")
        npc<Neutral>("court_prosecutor", "Second, the crossbow. Mr. Turpentine was wielding it when he was arrested. Mr. Maney claims to have been attacked with a crossbow, which corroborates his story.")
        statement("The Prosecution presents the crossbow as evidence.")
        npc<Neutral>("court_prosecutor", "Last, but certainly not least, the fingerprint found on the stolen gold watch is clearly the suspect's. Members of the Jury, this man is nothing less than guilty. The Prosecution calls Rick Turpentine.")
        CourtTrial.stand(this, 1)
        npc<Quiz>("court_prosecutor", "Can you tell me more about this wealth redistribution racket?")
        npc<Neutral>("rick_turpentine", "Certainly. Having been - at different points of my life - wealthy and poor, I know what it is like to be on both sides of the divide. I feel it is my duty to help the less- fortunate by encouraging the better-off to give what they can.")
        npc<Quiz>("court_prosecutor", "Or what they have on them?")
        npc<Neutral>("rick_turpentine", "Anything will do. I've had very generous donations in the past. It's all about how you present your argument.")
        npc<Neutral>("court_prosecutor", "So, you bully or threaten people into giving over their belongings? Doesn't sound like a charity I'd want to be associated with!")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_prosecutor", "The Prosecution calls Richard Maney.")
        CourtTrial.stand(this, 3)
        npc<Quiz>("court_prosecutor", "Could you tell me about the attack?")
        npc<Neutral>("court_richard_maney", "I had been discussing some business with my estate agent and, when I left, I was accosted by this Turpentine lout. He kept shouting something about delivering and standing. I thought he was a crazy person, begging for money. Then he attacked me! He shot volleys of arrows at me and, once I was wounded, he robbed me.")
        npc<Neutral>("court_prosecutor", "A brutal attack on an innocent traveller.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_prosecutor", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant attacked the victim in an attempt to steal his belongings.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_prosecutor", "We cannot send a message to the rest of Gielinor that money can be forcibly taken from the rich and given to the poor. Our society would degenerate into violence and vigilantism. It is a cruel fact of life that the poor want for basic human necessities, but that is an issue for the governors of Gielinor, not a man with a crossbow.")
    }

    private suspend fun Player.defence() {
        npc<Neutral>("court_defender", "Members of the Jury, I am going to present you with evidence that decisively proves Rick Turpentine is innocent. The Prosecution has kindly pointed out that the gold watch had the Defendant's fingerprint on it. Well, of course it did! The Defendant was carrying it at the time. What's important to note is that Mr Maney's fingerprints were not found on the watch, although he claims it is his. The inscription, apply to the Defendant, Richard Turpentine. The Prosecution has presented the crossbow as evidence, but evidence of what? When did it become a crime to carry a crossbow? No evidence has been presented linking the crossbow to the attack on Mr. Maney, except for the victim's word that it was the weapon used. The accused was wearing this mask when he was arrested, but it doesn't hide his identity. In fact, it has the opposite effect: everyone in the community knows who Rick Turpentine is. The Defence calls Richard Maney.")
        CourtTrial.stand(this, 3)
        npc<Quiz>("court_defender", "What line of business are you in?")
        npc<Neutral>("court_richard_maney", "Ah, I specialise in property investment. I recently bought some rundown buildings in Varrock. I plan to flatten them and develop some luxury buildings in their place.")
        npc<Quiz>("court_defender", "What are the buildings currently being used for?")
        npc<Neutral>("court_richard_maney", "Oh, they're filled with beggars and the odd leper.")
        npc<Quiz>("court_defender", "Are you finding other housing for them?")
        npc<Neutral>("court_richard_maney", "No, why should I? They don't own the property, they're just squatters.")
        npc<Neutral>("court_defender", "You're not making any friends with the Jury, Mr Maney.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_defender", "The Defence calls Oliver B'Gard.")
        CourtTrial.stand(this, 2)
        npc<Neutral>("court_defender", "I understand you've been given gifts from Mr Turpentine to help ease your situation.")
        npc<Neutral>("court_oliver_bgard", "'Tis true, 'tis true. Rick would stop by my box an' leave gifts of gold or food so I might live another day. 'E is most kind.")
        npc<Quiz>("court_defender", "Did you ever ask him where he got the gold or food from?")
        npc<Neutral>("court_oliver_bgard", "When you 'aven't eaten in days, you don't stop an' ask whether the food fell off the back of a wagon.")
        npc<Quiz>("court_defender", "If you found out that it was illegally obtained, would you still accept it?")
        npc<Neutral>("court_oliver_bgard", "Yeah, I would. The amounts we're talking 'bout are so small that no one would be too out of pocket.")
        npc<Neutral>("court_defender", "Would we deny Mr B'Gard the money he uses to buy his daily bread? The Defendant's actions may not be completely right, but in the broader scope, I think justice has been served.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_defender", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regard to these crimes.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_defender", "Like Guthix before him, Rick Turpentine is bringing balance back to the world through his work. A greedy, compassionless man has been forced to help those who are less fortunate than himself. Is that so wrong? And is the world a greater or lesser place because of Mr. Richard Turpentine?")
    }

    companion object {
        private const val CASE = 5
    }
}

package content.activity.court_cases.case

import content.activity.court_cases.CourtCase
import content.activity.court_cases.CourtCases
import content.activity.court_cases.CourtTrial
import content.activity.court_cases.Fingerprints
import content.activity.court_cases.Verdict
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.entity.character.player.name

/**
 * Mugger v. Roger Murray, the first case every player is given.
 * https://runescape.wiki/w/Transcript:Mugger_v._Roger_Murray
 */
class MuggerVRogerMurray :
    Script,
    CourtCase {

    init {
        CourtTrial.cases[CASE] = this
    }

    override fun evidence(player: Player) = listOf("Fingerprint.", "Nightstick.", "Face mask.")

    override fun witnesses(player: Player) = listOf("Victim.", "Arresting officer.")

    override suspend fun Player.opening() {
        player<Neutral>("Members of the Jury, I am going to present evidence that decisively proves that this alleged Mugger (level: 6) not only attacked an innocent traveller, but did it with the intention of robbing the victim.")
    }

    override suspend fun Player.present(index: Int) {
        when (index) {
            1 -> fingerprint()
            2 -> nightstick()
            3 -> faceMask()
        }
    }

    override suspend fun Player.examine(index: Int) {
        when (index) {
            1 -> {
                player<Neutral>("The ${side()} calls the victim.")
                victim()
            }
            2 -> {
                player<Neutral>("The ${side()} calls the arresting officer.")
                arrestingOfficer()
            }
        }
    }

    private fun Player.side() = if (CourtCases.prosecuting(this)) "Prosecution" else "Defence"

    private suspend fun Player.fingerprint() {
        // https://runescape.wiki/w/Mugger_v._Roger_Murray?oldid=3942421 "This will only be successful if the print was identified."
        if (CourtCases.prosecuting(this) && !Fingerprints.matched(this)) {
            player<Neutral>("Ladies and gentlemen, if I could draw your attention to Prosecution Evidence #1; a fingerprint found on the nightstick.")
            player<Neutral>("You'll, uh, see a fingerprint. I'm not entirely certain who it belongs to.") // TODO proper message
            CourtTrial.juryDisagrees(this)
            return
        }
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and gentlemen, if I could draw your attention to Prosecution Evidence #1; a fingerprint found on the nightstick.")
            player<Neutral>("You can see that the fingerprint found on the nightstick is clearly the Defendant's.")
        } else {
            player<Neutral>("Ladies and Gentlemen of the Jury, the Prosecution has led us to assume that a fingerprint on a nightstick assumes guilt. I'd like to point out...")
            player<Neutral>("...that it would be entirely unusual if his fingerprint WASN'T there; the nightstick was taken from him on arrest! That neither proves nor disproves that he used the nightstick against the 'alleged' victim. It simply proves what we already knew: that the Defendant was carrying it at the time of the arrest.")
        }
        CourtTrial.juryAgrees(this)
        npc<Happy>("court_judge", "Well done, $name. The Jury seem to agree with your evidence. Please continue with your case.")
    }

    private suspend fun Player.nightstick() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: A nightstick.")
            statement("The Prosecution presents the nightstick as evidence.")
            choice {
                option("This nightstick was found on the accused.") {
                    player<Neutral>("The nightstick was found on the accused at the time of the arrest. What possible motive could an innocent person have for carrying such a brutal weapon. Clearly an innocent person would have no need for it.")
                    CourtTrial.juryAgrees(this)
                    npc<Happy>("court_judge", "A very persuasive argument, $name. Keep this up and the Jury will certainly decide in your favour.")
                }
                option("The accused claims it isn't his.") {
                    player<Neutral>("The accused claims that the nightstick isn't his. Look at his face: it's the face of a cold, hard, skill-cape wearing liar.")
                    CourtTrial.juryUnsure(this)
                    npc<Neutral>("court_judge", "What point are you trying to make? You're boring the Jury to tears! Try presenting the evidence in a sensible manner.")
                }
                option("What's black and sticky.") {
                    player<Happy>("What's black and sticky? A nightstick! Haha! Um, it doesn't look all that harmful, really. Maybe it was a cane that got cut in half?")
                    CourtTrial.juryDisagrees(this)
                    npc<Sad>("court_judge", "You couldn't think of anything better to say? The Jury is not going to side with you on this, I'm afraid.")
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: a nightstick.")
        choice("What do you want to say?") {
            option("This nightstick was found on my client.") {
                player<Neutral>("The nightstick was certainly found on my client, but it's no crime to be armed! The Defendant was travelling through Edgeville, on the borders of the Wilderness: it would have been foolish to do so without protection.")
                CourtTrial.juryAgrees(this)
                npc<Happy>("court_judge", "A very persuasive argument, $name. Keep this up and the Jury will certainly decide in your favour.")
            }
            option("My client is adamant it's not his stick.") {
                player<Neutral>("My client swears that this nightstick doesn't belong to him. He picked it up off the street just before the local authorities unjustly arrested him.")
                CourtTrial.juryUnsure(this)
                npc<Neutral>("court_judge", "If the Jury are as bored as I am, you're not going to win this case. Try presenting that evidence again, but in a different manner.")
            }
            option("What's black and sticky.") {
                player<Happy>("What's black and sticky? A nightstick! Haha! Um, it doesn't look all that harmful, really. Maybe it was a cane that got cut in half?")
                CourtTrial.juryDisagrees(this)
                npc<Sad>("court_judge", "Oh dear, I don't think the Jury understand you at all. Perhaps you shouldn't present such silly arguments.")
            }
        }
    }

    private suspend fun Player.faceMask() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury. If I could draw your attention to Prosecution Evidence #3: a face mask.")
            statement("The Prosecution presents a mask as evidence.")
            choice {
                option("The accused seems to wear a face mask all the time") {
                    player<Neutral>("The accused seems to wear a face mask all the time. He's clearly ashamed to show his face in public.")
                    CourtTrial.juryUnsure(this)
                    npc<Neutral>("court_judge", "What point are you trying to make? You're boring the Jury to tears. Try presenting the evidence in a different manner.")
                }
                option("It's a black face mask, often worn by robbers.") {
                    player<Neutral>("It's a black face mask, often worn during robberies.")
                    CourtTrial.juryDisagrees(this)
                    npc<Sad>("court_judge", "You expect us to believe that? The Jury is not going to side with you on this, I'm afraid.")
                }
                option("The accused was wearing this mask when he was arrested") {
                    player<Neutral>("The accused was wearing this mask when he was arrested. The only reason for him to wear such a mask is to hide his identity. Innocent people do not need to hide their identity.")
                    CourtTrial.juryAgrees(this)
                    npc<Happy>("court_judge", "A very well-made point. I think the Jury agrees with you heartily.")
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #3: a face mask.")
        choice("What do you want to say?") {
            option("My client always wears a mask.") {
                player<Neutral>("My client always wears a face mask. He's a very private person and would rather not reveal his secret identity.")
                CourtTrial.juryUnsure(this)
                npc<Neutral>("court_judge", "What point are you trying to make? You're boring the Jury to tears. Try presenting the evidence in a different manner.")
            }
            option("It's a black face mask. It's in fashion right now") {
                player<Neutral>("It's a black face mask. They're in fashion right now, apparently. Even my mum wears one.")
                CourtTrial.juryDisagrees(this)
                npc<Sad>("court_judge", "You expect us to believe that? The Jury is not going to side with you on this, I'm afraid.")
            }
            option("It isn't a crime to wear a mask.") {
                player<Neutral>("It is not a crime to cover one's face. My client wears a mask, not to hide his identity, but to cover a tragic, disfiguring scar.")
                player<Neutral>("He may be sensitive and self-conscious, but that's no reason to suspect him of a brutal attack!")
                CourtTrial.juryAgrees(this)
                npc<Happy>("court_judge", "A very persuasive argument, $name. Keep this up and the Jury will certainly decide in your favour in no time.")
            }
        }
    }

    private suspend fun Player.victim() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("The attack") {
                        player<Neutral>("Mr. Murray, I'd like to talk to you about the alleged attack.")
                        npc<Neutral>("court_roger_murray", "No problem, guv'nor. I'd just won a pocketful of cash from betting on some ferret racing. As I was counting it, walking down a street in Edgeville, a guy in a mask beat me and took all my cash.")
                        player<Quiz>("So, you reported this terrible attack to the local authorities and identified this man as the attacker?")
                        npc<Neutral>("court_roger_murray", "I sure did. There was no mistaking him.")
                        player<Quiz>("Had you provoked the attacker in any way?")
                        npc<Sad>("court_roger_murray", "Only by holding the cash in my hands, in plain light. That was enough for the Defendant to jump me, it seems. I didn't even get to have a victory beer.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("The nightstick") {
                        player<Quiz>("Mr. Murray, I'd like to talk to you about the nightstick. Can you positively identify this as the weapon used by the Defendant to attack you?")
                        npc<Neutral>("court_roger_murray", "Yes, yes I can. It even matches one of my bruises; the arresting officer checked.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("The facemask") {
                        player<Quiz>("Mr. Murray, I'd like to talk to you about the face mask worn by the defendant. You can positively say that the man in this court is the one that attacked you?")
                        npc<Neutral>("court_roger_murray", "Yes, I can. I mean, the mask makes it hard to say for 100% but I'm definitely 80% sure it's him. Yeah, completely, 80% sure.")
                        player<Quiz>("Er, you mean you have never seen his face?")
                        npc<Neutral>("court_roger_murray", "Well, no, not entirely. But black masks aren't all THAT common. So, I'm definitely, positively, 80% sure it's him.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("That's all, for now.") {
                        player<Neutral>("That's all for now, thank you.")
                        asking = false
                    }
                }
                continue
            }
            choice("Ask about:") {
                option("The attack.") {
                    player<Neutral>("Mr. Murray, I'd like to talk to you about the alleged attack.")
                    npc<Neutral>("court_roger_murray", "Uh, sure. I'd just won a chunk of money from a bet I'd made, and was headed to the bank to deposit my winnings. Just then, this mugger followed me and jumped me! He beat me close to death with that stick.")
                    player<Quiz>("So, when he attacked you, he took your money?")
                    npc<Sad>("court_roger_murray", "Yeah, he did. Was the first time I'd won a bet in months, and all my money was gone.")
                    player<Quiz>("Then why was no money found on the defendant when arrested? Or on you, for that matter? Where did the money go?")
                    npc<Neutral>("court_roger_murray", "Err, um, I don't-")
                    player<Quiz>("Could it be that, like every other time you have placed a bet, you lost all your money? Then, seeing that my client wore a mask, you formed a plan to get a little compensation?")
                    npc<Sad>("court_roger_murray", "No! No.")
                    npc<Neutral>("court_roger_murray", "The money...must have been misplaced. Wouldn't be surprised if the officers kept it for themselves...")
                    player<Neutral>("That is very doubtful, Mr. Murray.")
                    CourtTrial.juryAgrees(this)
                }
                option("The nightstick.") {
                    player<Neutral>("Mr. Murray, I'd like to talk to you about the nightstick.")
                    player<Quiz>("How sure are you that this nightstick was the one used in the attack? There must be hundreds in Edgeville.")
                    npc<Neutral>("court_roger_murray", "The stick matches the bruises on my neck and back perfectly. I wasn't comfortable with the idea, but the arresting officer checked 'em and agrees with me.")
                    player<Quiz>("But that would be hard to prove, surely? A bruise could be caused by any number of things.")
                    npc<Neutral>("court_roger_murray", "The bruises are pretty distinctive. I should know: I've been beaten up outside gambling dens most my life.")
                    CourtTrial.juryDisagrees(this)
                }
                option("The face mask.") {
                    player<Neutral>("Mr. Murray, I'd like to talk to you about the face mask worn by the defendant.")
                    player<Quiz>("You can positively say that the man in this court is the one that attacked you?")
                    npc<Neutral>("court_roger_murray", "Yes, I can positively say it is that man.")
                    player<Quiz>("Even though he's wearing a mask?")
                    npc<Neutral>("court_roger_murray", "There aren't many masked men carrying nightsticks in Edgeville. That man matches the description of the man that attacked me. He's the only one in Edgeville that matched that description.")
                    CourtTrial.juryUnsure(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all for now, thank you.")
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
                    option("The attack.") {
                        player<Quiz>("Could you tell me about the attack?")
                        npc<Neutral>("court_arresting_officer", "The victim, Roger Murray, reported to us that he'd been attacked. He was in a dishevelled state and had strange bruises on his neck and back. He led us back to the site of the attack, where we completed a sweep of the area and found the Defendant nearby. The victim identified him as the mugger and we arrested him there and then.")
                        player<Quiz>("So, you found a weapon on the Defendant, and he was wearing a face mask?")
                        npc<Neutral>("court_arresting_officer", "The weapon weren't exactly an unexpected find. Our village is near the Wilderness, do most people are armed. The face mask was unusual, and made identification tricky.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("The nightstick.") {
                        player<Quiz>("So, you found a weapon on the Defendant?")
                        npc<Neutral>("court_arresting_officer", "Yep, the Defendant had a nightstick on 'im. We confiscated it during the arrest and later tested it for fingerprints.")
                        player<Quiz>("Can you confirm that the fingerprint is indeed the Defendant's?")
                        npc<Neutral>("court_arresting_officer", "Yep, the fingerprint is definitely the mugger's. We also checked the stick against the bruises on the victim, and it's a match.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("The victim.") {
                        player<Quiz>("What can you tell me about the victim?")
                        npc<Neutral>("court_arresting_officer", "Oh, Mr.Murray is well known to us in the force. He's a notorious gambler in Edgeville, known for betting on long odds and losing.")
                        player<Quiz>("But in this case, you believe he was the victim of an attack?")
                        npc<Neutral>("court_arresting_officer", "It's not my place to believe one way or the other- that's the Jury's. I can tell you that Mr. Murray claimed to have money stolen off of him., but we couldn't find it anywhere on the Defendant or the victim. Mr.Murray isn't known for being an upstanding citizen.")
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
                option("The attack.") {
                    player<Quiz>("Could you tell me about the attack?")
                    npc<Neutral>("court_arresting_officer", "Roger Murray reported to us that he'd been mugged outside of the ferret racing track. He was in a dishevelled state and had some strange bruises along his back and neck. He led us back to the site of the attack, where we completed a sweep of the area and found the Defendant nearby. The victim gave an indication that the mugger might have been the assailant, so we arrested him.")
                    player<Quiz>("Had there been reports of other muggings in the area?")
                    npc<Neutral>("court_arresting_officer", "Yep, now you mention it, there had been. Nothing official, but rumours and pub talk of people getting mugged on their way home.")
                    player<Quiz>("Have there been any muggings since my client was taken into custody?")
                    npc<Neutral>("court_arresting_officer", "Nah, not one.")
                    CourtTrial.juryDisagrees(this)
                }
                option("The nightstick.") {
                    player<Quiz>("So, you found a weapon on the Defendant?")
                    npc<Neutral>("court_arresting_officer", "Yep, the Defendant had a nightstick on 'im. We confiscated it during the arrest and later tested it for fingerprints.")
                    player<Neutral>("It's not very surprising that the fingerprints were his, since he was carrying it when you arrested him.")
                    npc<Neutral>("court_arresting_officer", "Just following procedure, ${if (male) "sir" else "ma'am"}.")
                    CourtTrial.juryUnsure(this)
                }
                option("The victim.") {
                    player<Quiz>("What can you tell me about the victim?")
                    npc<Neutral>("court_arresting_officer", "Mr. Murray is a running joke among the Edgeville constabulary. We call him Roger Dodger, as he runs to us whenever he wants to 'dodge' a beating from loan sharks.")
                    player<Quiz>("So, the victim and only witness to this 'crime' isn't the most trustworthy of people?")
                    npc<Neutral>("court_arresting_officer", "You could say that. In my past dealings with him, he's not been all that truthful, and he's always in trouble.")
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
            player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant attacked the victim in an attempt to steal his winnings. This time, his victim came away with bruises. What if, next time, it's an elderly gentleman who can't get away so easily? Or a youth, playing in the street? For the safety of innocent citizens, this man must be put away!")
            npc<Neutral>("court_judge", "Very well. Now, the Defence may present their case.")
            return
        }
        when (verdict) {
            Verdict.Lost -> {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented compelling evidence that the victim was not only untrustworthy, but cannot identify his attacker with 100% confidence.")
                player<Neutral>("Just because someone wears a silly hat or funny facepaint, doesn't make them a criminal. Sure, they look shady, and you might walk on the other side of the street, but - heck - we have all dressed a little weird at some point in our lives.")
            }
            Verdict.Undecided -> {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regards to these crimes.")
                player<Neutral>("Just because someone wears a silly hat or funny facepaint, doesn't make them a criminal. Sure, they look shady, and you might walk on the other side of the street, but - heck - we have all dressed a little weird at some point in our lives.")
            }
            Verdict.Won -> {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regards to these crimes.")
                player<Neutral>("Who are we to judge someone on how they dress? It is not a crime to wear strange head gear - just look at the judge! We must not give in to the stereotype that muggers and brigands wear this kind of clothing. My client is an innocent man carrying a weapon, not to attack others, but to defend himself.")
            }
        }
        npc<Neutral>("court_judge", "I believe we've heard enough.")
    }

    override suspend fun Player.opposition() {
        if (CourtCases.prosecuting(this)) {
            defence()
            return
        }
        npc<Neutral>("court_prosecutor", "Members of the Jury, I am going to present evidence that decisively proves this alleged Mugger (level: 6) attacked Roger Murray in Edgeville.")
        npc<Neutral>("court_prosecutor", "First, I present the face mask. The suspect was arrested while wearing this mask. The only reason for him to wear such a mask was to hide his identity. Innocent people do not need to hide their identity.")
        statement("The Prosecution presents the mask as evidence.")
        npc<Neutral>("court_prosecutor", "Second, the nightstick. The suspect was wielding this stick when he was arrested. What possible motive could an innocent person have for carrying such a brutal weapon? Clearly, an innocent person would have no need for it.")
        statement("The Prosecution presents the nightstick as evidence.")
        npc<Neutral>("court_prosecutor", "Last, but certainly not least, the fingerprint found on the nightstick is clearly the suspect's. Members of the Jury, you are mugging yourselves if you think this man is innocent.")
        npc<Neutral>("court_prosecutor", "Now, I would like to call my first witness.")
        npc<Neutral>("court_prosecutor", "The Prosecution calls the victim.")
        CourtTrial.stand(this, 1)
        npc<Neutral>("court_prosecutor", "Mr. Murray, I'd like to talk to you about the nightstick.")
        npc<Quiz>("court_prosecutor", "Can you positively identify this as the weapon used by the Defendant to attack you?")
        npc<Neutral>("court_roger_murray", "Yes, yes I can. It even matches one of my bruises; the arresting officer checked.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_prosecutor", "The Prosecution calls the arresting officer.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_prosecutor", "So, you found a weapon on the Defendant?")
        npc<Neutral>("court_arresting_officer", "Yep, the Defendant had the nightstick on 'im. We confiscated it during the arrest and later tested it for fingerprints.")
        npc<Quiz>("court_prosecutor", "Can you confirm that the fingerprint is indeed the Defendant's?")
        npc<Neutral>("court_arresting_officer", "Yep, the fingerprint is definitely the mugger's. We also checked the stick against the bruise on the victim, and it's a match.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_prosecutor", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant attacked the victim in an attempt to steal his winnings.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_prosecutor", "This time, his victim came away with only bruises. What if, next time, it's an elderly gentleman who can't get away so easily? Or a youth, innocently playing with a ball in the street? For the sake of the citizens of Edgeville, this man must not be allowed to roam the streets!")
        npc<Neutral>("court_judge", "Thank you, Prosecution. Defence, you may now present your case.")
    }

    private suspend fun Player.defence() {
        npc<Neutral>("court_defender", "Members of the Jury, I am going to present you with the evidence that decisively proves the alleged Mugger (level:6) is innocent. The prosecution has kindly pointed out that the nightstick had the Defendant's fingerprint on it. It would be entirely unusual if his fingerprint WASN'T there. The nightstick was taken from him on his arrest!")
        npc<Neutral>("court_defender", "That neither proves nor disproved that he used the nightstick against the 'alleged' victim. It simply proves what we already knew: the Defendant was carrying it at the time of the arrest. It's far from a crime to carry a weapon in Edgeville. That close to the Wilderness, he would be considered strange if he was NOT carrying a weapon.")
        npc<Neutral>("court_defender", "As for presenting the nightstick itself as evidence, I must say: It's no crime to be armed. The Defendant was a traveller through dangerous lands. It would have been foolish to do so without protection.")
        npc<Neutral>("court_defender", "Ladies and gentlemen of the Jury, it is also not a crime to cover one's face. My client wears a mask, not to hide his identity, but to cover a tragic, disfiguring scar. He may be sensitive and self-conscious, but that's no reason to suspect him of a brutal attack. The defense calls the victim.")
        CourtTrial.stand(this, 1)
        npc<Neutral>("court_defender", "Mr. Murray, I'd like to talk to you about the alleged attack.")
        npc<Neutral>("court_roger_murray", "Uh, sure. I'd just won a chunk of money from a bet I'd made, and was headed to the bank to deposit my winnings. Just then, this mugger followed me and jumped me! He beat me close to death with that stick.")
        npc<Quiz>("court_defender", "So, when he attacked you, he took your money?")
        npc<Sad>("court_roger_murray", "Yeah, he did. Was the first time I'd won a bet in months, and all my money was gone.")
        npc<Quiz>("court_defender", "Then why was no money found on the defendant when arrested? Or on you, for that matter? Where did the money go?")
        npc<Neutral>("court_roger_murray", "Err, um, I don't-")
        npc<Quiz>("court_defender", "Could it be that, like every other time you have placed a bet, you lost all your money? Then, seeing that my client wore a mask, you formed a plan to get a little compensation?")
        npc<Sad>("court_roger_murray", "No! No.")
        npc<Neutral>("court_roger_murray", "The money...must have been misplaced. Wouldn't be surprised if the officers kept it for themselves...")
        npc<Neutral>("court_defender", "That is very doubtful, Mr. Murray. The defence calls the arresting officer.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_defender", "What can you tell me about the victim?")
        npc<Neutral>("court_arresting_officer", "Oh, Mr.Murray is well known to us in the force. He's a notorious gambler in Edgeville, known for betting on long odds and loses.")
        npc<Quiz>("court_defender", "So, you would say that the victim and only this 'crime' isn't the most trustworthy of people?")
        npc<Neutral>("court_arresting_officer", "I guess so. In my past dealings with him, he's not been all that truthful.")
        CourtTrial.stand(this, 0)
        // The defender's own summary isn't recorded.
        npc<Neutral>("court_judge", "I think that will be enough.")
    }

    companion object {
        private const val CASE = 1
    }
}

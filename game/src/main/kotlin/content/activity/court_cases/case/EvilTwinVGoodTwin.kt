package content.activity.court_cases.case

import content.activity.court_cases.CourtCase
import content.activity.court_cases.CourtCases
import content.activity.court_cases.CourtTrial
import content.activity.court_cases.Fingerprints
import content.activity.court_cases.Verdict
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.Scared
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.suspend.pauseInt

/**
 * Evil Twin v. Good Twin.
 * https://runescape.wiki/w/Transcript:Evil_Twin_vs_Good_Twin
 */
class EvilTwinVGoodTwin :
    Script,
    CourtCase {

    init {
        CourtTrial.cases[CASE] = this

        npcOperate("Talk-to", "court_molly") {
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            talkToMolly()
        }

        npcOperate("Talk-to", "court_moira") {
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            talkToMoira()
        }

        npcOperate("Talk-to", "court_arresting_officer") {
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            talkToOfficer()
        }
    }

    override fun evidence(player: Player) = listOf("Fingerprint")

    override fun witnesses(player: Player) = listOf("Molly.", "Moira.", "Arresting officer.")

    override suspend fun Player.opening() {
        player<Neutral>("Thank you, Your Honour. Members of the Jury, I am going to present you with evidence that decisively proves Moira stole Molly's identity and tried to frame her for crimes she did not commit.")
    }

    override suspend fun Player.present(index: Int) {
        fingerprint()
    }

    override suspend fun Player.examine(index: Int) {
        when (index) {
            1 -> {
                player<Neutral>("The ${side()} calls Molly.")
                if (CourtCases.prosecuting(this)) {
                    prosecuteMolly()
                } else {
                    defendMolly()
                }
            }
            2 -> {
                player<Neutral>("The ${side()} calls Moira.")
                if (CourtCases.prosecuting(this)) {
                    prosecuteMoira()
                } else {
                    defendMoira()
                }
            }
            3 -> {
                player<Neutral>("The ${side()} calls the arresting officer.")
                if (CourtCases.prosecuting(this)) {
                    prosecuteOfficer()
                } else {
                    defendOfficer()
                }
            }
        }
    }

    private fun Player.side() = if (CourtCases.prosecuting(this)) "Prosecution" else "Defence"

    private suspend fun Player.talkToMolly() {
        player<Neutral>("I need to talk to you about the case against your sister.")
        npc<Neutral>("court_molly", "I'll do anything to put her permanently behind bars! Ask me anything.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Moira's crimes.") {
                    player<Quiz>("Can you tell me anything about Moira's crimes? Why isn't she being tried for those, rather than stealing your identity?")
                    npc<Neutral>("court_molly", "Everyone knows that my sister is responsible for the burglaries in the area, but we've only managed to find one fingerprint. The authorities had to charge her with identity theft because it's the only thing they have enough evidence to back it up with.")
                }
                option("Evilness.") {
                    player<Quiz>("Why does Moira tend towards evil?")
                    npc<Neutral>("court_molly", "It's not a tendency, it's a genius for evil. She's been planning and executing crimes since we were little. I think she's just very clever and crime is her outlet; everything else seems so mundane to her.")
                }
                option("The arrest.") {
                    player<Quiz>("Can you tell me about the arrest? How did it happen?")
                    npc<Neutral>("court_molly", "Well, Moira is very clever, but I finally got the upperhand. I cornered her in a secure room and enlisted the local authorities to help with the arrest. That's not to say that it was easy: she lured innocent citizens into the room as well! We had to pick her out of the crowd using a claw. Unfortunately, we managed to grab an innocent bystander first, but we got her in the end.")
                    player<Neutral>("What an elaborate way to arrest someone.")
                }
                option("Why are you in jail?") {
                    player<Quiz>("Why are you in jail? You caught Moira; you're not a criminal.")
                    npc<Neutral>("court_molly", "I offered! I've been trying to soothe my sister; she may be evil, but she's been getting increasingly agitated about being caught.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.talkToMoira() {
        npc<Scared>("court_moira", "You have to get me out of here! I'm not Moira, I'm Molly! She's tricking all of you.")
        player<Neutral>("We won't fall for that again, Moira. Just answer these questions, and maybe they'll see pity and give you a reduced sentence.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Twin mix-up.") {
                    player<Quiz>("Can you prove you are not Moira?")
                    npc<Neutral>("court_moira", "I know things about my life that Moira doesn't. I know who my first kiss was with, where my favourite picnic spot is, and what my favourite colour is.")
                    player<Neutral>("Those aren't things I can verify. You could just be making them up, I'm afraid. I'm not convinced you're Molly.")
                    npc<Scared>("court_moira", "No! Please! You have to believe me!")
                }
                option("Evil tendency.") {
                    player<Quiz>("Why do you commit crimes and do evil deeds? Your sister seems well-adjusted, so what happened to you?")
                    npc<Sad>("court_moira", "Nothing happened to me! I'm Molly! I am well-adjusted! Moira hasn't always been evil, but she just never knew how to act in public. That gave her a rebellious streak, I guess.")
                }
                option("The arrest.") {
                    player<Quiz>("Can you tell me what happened at your arrest?")
                    npc<Scared>("court_moira", "I, being Molly, lured Moira into a secure room and had the local authorities help arrest her. Unfortunately, she lured some innocent citizens in with her. I was so worried for them, but we caught her with minimal damage to bystanders. While she was being read her rights, she caused a commotion and slipped to my side. Then she claimed that she had captured me and I got arrested instead! I'm so scared.")
                    player<Neutral>("That's plain implausible. Nice try, Moira.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.talkToOfficer() {
        player<Quiz>("Can I speak to you about the case against Moira?")
        npc<Neutral>("court_arresting_officer", "Sure, it's not like I have any real work to be doing.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The arrest.") {
                    player<Quiz>("Can you describe the arrest to me?")
                    npc<Neutral>("court_arresting_officer", "Molly got in touch with us, saying she had a plan for capturing her sister. When we arrived, Molly had managed to lure her sister, Moira, into a secure room, but some townsfolk had followed her in. Molly had this crazy plan about capturing her sister without hurting the townsfolk by using a big claw on a crane.")
                    player<Neutral>("That's a bit weird.")
                    npc<Neutral>("court_arresting_officer", "Tell me about it. But hey, it worked. My sight's not the best and I caught an innocent bystander, but we got Moira in the end.")
                    player<Quiz>("Once you had her in hand, everything went smoothly?")
                    npc<Neutral>("court_arresting_officer", "Not exactly. We took her fingerprints but, just as we were going to cuff her, she made an escape attempt. She dived into the surrounding crowd, but Molly caught her.")
                }
                option("Twin mix-up.") {
                    player<Quiz>("Any chance you got the twins mixed up? They are identical, so how can you be sure you got the right one?")
                    npc<Neutral>("court_arresting_officer", "It turns out identical twins DON'T have identical fingerprints. And since we fingerprinted Moira right after the arrest, and compared it to a crime we know Molly wasn't anywhere near, we know we got the right one.")
                }
                option("Moira's crimes.") {
                    player<Quiz>("Can you tell me about Moira's crimes? Why is she only being tried for identity theft?")
                    npc<Neutral>("court_arresting_officer", "We've been tracking Moira for years, but she's cleverer than a bag of snakes. We've only ever managed to get one fingerprint from her crime scenes. Molly finally got fed up of being accused, and aided us in the capturing of Moira. She's an upstanding citizen, that one.")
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
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: A fingerprint found at a crime scene. You can clearly see this fingerprint is none other than Moira's!")
            CourtTrial.juryAgrees(this)
            return
        }
        if (!Fingerprints.matched(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: A fingerprint found at a crime scene. You'll, uh, see a fingerprint. I'm not entirely certain who it belongs to.")
            CourtTrial.juryDisagrees(this)
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: A fingerprint found at a crime scene. You can see the fingerprint matches those of Moira, yet local authorities have resorted to accusations of identity theft rather than burglary. Why? Because Moira never burgled anyone! Her fingerprint has no relation to a case of identity theft, and I move to dismiss it from court.")
        CourtTrial.juryAgrees(this)
    }

    private suspend fun Player.prosecuteMolly() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Moira's crimes.") {
                    player<Quiz>("Can you tell me anything about Moira's crimes?")
                    npc<Neutral>("court_molly", "We had to charge Moira with identity theft, as it's the only thing that could be backed up with enough evidence. She's just too clever and experienced to make simple mistakes. We're lucky to even get one fingerprint!")
                    player<Neutral>("As explained by her own sister, Moira is a menace to society and must finally be brought to justice.")
                    CourtTrial.juryUnsure(this)
                }
                option("Evilness.") {
                    player<Quiz>("Why does Moira have a tendency for evil?")
                    npc<Neutral>("court_molly", "She has a hunger and genius for it. It's been that way since we were young, when she would plan elaborate heists to steal cakes from the top of our kitchen cupboards. It would have been fine if she hadn't used minor explosives.")
                    player<Neutral>("Evil from the start. It's too bad it's taken us this long to bring her to justice.")
                    CourtTrial.juryAgrees(this)
                }
                option("The arrest.") {
                    player<Quiz>("Can you tell me about the arrest? How did it happen?")
                    npc<Neutral>("court_molly", "Well Moira is very clever, but I finally got the upperhand. I cornered her in a secure room and enlisted local authorities to help with the arrest. That's not to say that it was easy: she lured innocent citizens into the room as well! We had to pick her out of the crowd using a claw. Unfortunately, we managed to grab an innocent bystander first, but we got her in the end.")
                    player<Neutral>("What an elaborate way to arrest someone.")
                    CourtTrial.juryUnsure(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.defendMolly() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Moira's crimes.") {
                    player<Quiz>("Can you tell me anything about Moira's crimes? Why isn't she being tried for those, rather than stealing your identity?")
                    npc<Neutral>("court_molly", "Moira only gets caught when she wants to get caught. We're lucky to even get one fingerprint! We believe we have a chance of convicting her of identity theft.")
                    player<Neutral>("As you have heard, the local authorities are so desperate to convict my client that they are resorting to petty felonies.")
                    CourtTrial.juryUnsure(this)
                }
                option("Evilness.") {
                    player<Quiz>("Why does Moira have a tendency for evil?")
                    npc<Neutral>("court_molly", "I don't think it's anything that has been taught or gained over time. She's been evil and corrupt for as long as I can possibly remember, and it's not something I remember fondly.")
                    player<Quiz>("Isn't there anything just a teensy-weensy bit redeeming about her?")
                    npc<Neutral>("court_molly", "I suppose she has nice hair. But, then again, so do I! Heehee.")
                    CourtTrial.juryDisagrees(this)
                }
                option("The arrest.") {
                    player<Quiz>("Can you tell me about the arrest? How did it happen?")
                    // The transcript cuts off before "end."
                    npc<Neutral>("court_molly", "Well, Moira is very clever, but I finally got the upperhand. I cornered her in a secure room and enlisted the local authorities to help with the arrest. That's not to say that it was easy: she lured innocent citizens into the room as well! We had to pick her out of the crowd using a claw. Unfortunately, we managed to grab an innocent bystander first, but we got her in the end.")
                    player<Neutral>("I'm sure you could have gone about it in a more conventional manner.")
                    CourtTrial.juryUnsure(this)
                    if (suspect()) {
                        asking = false
                    }
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.prosecuteMoira() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Twin mix-up.") {
                    player<Quiz>("You claim not to be Moira. Can you prove it?")
                    npc<Neutral>("court_moira", "I know things about my life that Moira doesn't. I know who my first kiss was with, where my favourite picnic spot is, and what my favourite colour is.")
                    player<Neutral>("Those don't really stand up in court. We need substantial evidence that you are not Moira.")
                    npc<Neutral>("court_moira", "My fingerprint! That will prove who I am!")
                    player<Neutral>("They took your fingerprint. I did a proper comparison and it matched Moira's.")
                    CourtTrial.juryAgrees(this)
                }
                option("Evil tendency.") {
                    player<Quiz>("Why do you commit crimes and do evil deeds? Your sister seems well-adjusted, what happened to you?")
                    npc<Sad>("court_moira", "Nothing happened to me! I'm Molly! I am well-adjusted! Moira hasn't always been evil, but she just never knew how to act in public. That gave her a rebellious streak, I guess.")
                    player<Neutral>("And so she continues to steal Molly's identity. This woman is a perpetual criminal.")
                    // The jury's reaction isn't recorded.
                }
                option("The arrest.") {
                    player<Quiz>("Can you tell me what happened at your arrest?")
                    npc<Scared>("court_moira", "I, being Molly, lured Moira into a secure room and had the local authorities help arrest her. Unfortunately, she lured some innocent citizens in with her. I was so worried for them, but we caught her with minimal damage to bystanders. While she was being read her rights, she caused a commotion and slipped to my side. Then she claimed that she had captured me and I got arrested instead! I'm so scared.")
                    player<Quiz>("So, you're claiming there was a space of time when Moira - you - was not in custody and switched places with her - your - sister?")
                    npc<Scared>("court_moira", "Yes! Yes, I am. You have to believe me!")
                    player<Neutral>("And so you continue to steal Molly's identity. You are a perpetual criminal.")
                    // The jury's reaction isn't recorded.
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.defendMoira() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Twin mix-up.") {
                    player<Quiz>("You claim not to be Moira. Can you prove it?")
                    npc<Neutral>("court_moira", "I know things about my life that Moira doesn't. I know who my first kiss was with, where my favourite picnic spot is, and what my favourite colour is.")
                    player<Neutral>("Those aren't things that can stand up in court. I need substantial evidence that you are not Moira.")
                    npc<Neutral>("court_moira", "My fingerprint! That will prove who I am!")
                    if (Fingerprints.matched(this)) {
                        player<Neutral>("They took your fingerprint. I did a proper comparison, and it matched Moira's.")
                    } else {
                        player<Neutral>("The arresting officer took your fingerprint. I'm sure he would have noticed if you were Molly.")
                    }
                    CourtTrial.juryDisagrees(this)
                }
                option("Evil tendency.") {
                    player<Quiz>("Do you feel that you have evil tendencies?")
                    npc<Sad>("court_moira", "I most certainly do not! I'm Molly! I'm as far away from evil as you can get! Now, Moira: she definitely has evil tendencies.")
                    player<Neutral>("I'm not sure your claims to being Molly are helping your case, Moira.")
                    CourtTrial.juryDisagrees(this)
                }
                option("The arrest.") {
                    player<Quiz>("Can you tell me what happened at your arrest?")
                    npc<Scared>("court_moira", "I, being Molly, lured Moira into a secure room and had the local authorities help me arrest her. Unfortunately, she lured some innocent citizens in with her. I was so worried for them, but we caught her with minimal damage to bystanders. While she was being read her rights, she caused a commotion and slipped to my side. Then she claimed that she captured me and I was arrested instead! I'm so scared.")
                    player<Quiz>("So, you're claiming that you are not, in fact, Moira, and your sister switched places with you in the commotion?")
                    npc<Neutral>("court_moira", "Finally! Yes, that is exactly what happened. Now can you please remove my restraints?")
                    player<Neutral>("I'm sorry. We just can't be sure that you won't run away, or even hurt someone.")
                    CourtTrial.juryDisagrees(this)
                    if (suspect()) {
                        asking = false
                    }
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.prosecuteOfficer() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The arrest.") {
                    player<Quiz>("Can you describe the arrest to me?")
                    npc<Neutral>("court_arresting_officer", "Molly dropped into our offices, saying she had a plan for capturing her sister. We planned it out carefully and, the next day, Molly had managed to lure her sister, Moira, into a secure room. Typically, some wandering townsfolk followed her in. We had to come up with an idea for grabbing Molly's sister without harming anyone, and Molly had the idea of using a nearby claw.")
                    player<Neutral>("That's a bit weird.")
                    npc<Neutral>("court_arresting_officer", "It wouldn't have been my first choice. But hey, it worked. Being a little rubbish at claw games, I caught an innocent bystander, but we got Moira in the end.")
                    player<Quiz>("Once you had her in hand, everything went smoothly?")
                    npc<Neutral>("court_arresting_officer", "Not exactly. We took Moira's fingerprints but, just as we were going to cuff her, she dived into the surrounding crowd. Molly managed to catch her and everything was back on track.")
                    CourtTrial.juryUnsure(this)
                }
                option("Twin mix-up.") {
                    player<Quiz>("Is there any chance at all that Moira could be Molly, and vice versa?")
                    npc<Neutral>("court_arresting_officer", "No chance at all. Identical twins DON'T have identical fingerprints. And since we fingerprinted Moira right after the arrest, and compared it to the crime scene, we know we got the right sister.")
                    CourtTrial.juryAgrees(this)
                }
                option("Moira's crimes.") {
                    player<Quiz>("Can you tell me about Moira's crimes?")
                    npc<Neutral>("court_arresting_officer", "We've been tracking Moira for years, but she's cleverer than a bag of snakes. Each of her burglaries are swift, clinical and without a shred of evidence left behind.")
                    CourtTrial.juryUnsure(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.defendOfficer() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The arrest.") {
                    player<Quiz>("Can you describe the arrest to me?")
                    npc<Neutral>("court_arresting_officer", "Molly got in touch with a plan to capture her sister. We wanted her to be careful, but she went ahead and did it anyway, luring her sister, Moira, into a secure room. Some townsfolk had followed her in, of course, which made it more difficult, but Molly came up with this crazy plan to capture her sister with a big claw on a crane.")
                    player<Neutral>("That's kind of unusual.")
                    npc<Neutral>("court_arresting_officer", "Tell me about it. But hey, it worked.")
                    player<Quiz>("Once you clawed her, everything went smoothly?")
                    npc<Neutral>("court_arresting_officer", "Not exactly. We took her fingerprints but, just as we were going to cuff her, she made an escape attempt. She dived into the surrounding crowd, and Molly caught her.")
                    set("court_asked", get("court_asked", 0) or ASKED_ARREST)
                    CourtTrial.juryUnsure(this)
                }
                option("Twin mix-up.") {
                    player<Quiz>("Any chance you got the twins mixed up? They are identical, so how can you be sure you got the right one?")
                    npc<Neutral>("court_arresting_officer", "It turns out that identical twins DON'T have identical fingerprints. And, since we fingerprinted Moira right after the arrest, and compared it to a crime we know Molly wasn't anywhere near, we know we got the right one.")
                    set("court_asked", get("court_asked", 0) or ASKED_MIX_UP)
                    CourtTrial.juryDisagrees(this)
                }
                option("Moira's crimes.") {
                    player<Quiz>("Can you tell me about Moira's crimes? Why is she being tried for identity theft if you're so sure she's a serial burglar?")
                    npc<Neutral>("court_arresting_officer", "We've been tracking Moira for years, but she's too clever for us. We're not ashamed of saying that, you know! We've only managed to get one fingerprint from a crime scene. Molly got so fed up with being accused of being Moira that she aided us in capturing Moira. She's an upstanding citizen, that one.")
                    CourtTrial.juryUnsure(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    /**
     * Offered after a twin's account of the arrest once the officer has given both of his; true if it ends the trial.
     */
    private suspend fun Player.suspect(): Boolean {
        if (get("court_asked", 0) != ASKED_ARREST or ASKED_MIX_UP) {
            return false
        }
        var won = false
        choice("Are you suspicious that Moira might actually be Molly?") {
            option("No. Continue with your case as it is.") {
                player<Neutral>("It's too absurd. Molly can't possibly be Moira. Or Moira can't be Molly. Whatever.")
                npc<Quiz>("court_judge", "Did you have something to add, Defence?")
                player<Neutral>("Uh, no, Your Honour. Just thinking out loud.")
                npc<Neutral>("court_judge", "Please try to refrain from that in the future.")
            }
            option("Yes. Demand a new examination of the fingerprints.") {
                won = rematch()
            }
        }
        return won
    }

    private suspend fun Player.rematch(): Boolean {
        player<Neutral>("Your Honour, there are discrepancies in the accounts present today, and I call for a new comparison of the Defendant's fingerprints with the one found at the crime scene.")
        npc<Quiz>("court_judge", "What makes you believe this, Defence?")
        player<Neutral>("Moira was fingerprinted, but escaped briefly before she was arrested. There may be a chance, no matter how small, that she switched places with her sister in the commotion. By taking fresh fingerprints and comparing them to the one found at the old crime scene, we can be absolutely certain of who is who.")
        npc<Neutral>("court_judge", "If what you say is true, we will ask for an immediate verdict from the Jury. If Moira is in fact pretending to be Molly, I don't think anyone can disagree with a guilty verdict for identity theft.")
        // The comparison and its names as in a recording of 27 December 2010 (youtu.be/SD_Qzqvhk9o at 159 s). Failing it
        // isn't recorded; the trial carries on.
        clear("court_scene_result")
        set("court_scene_print", "twins")
        open("court_fingerprints")
        if (pauseInt() != 1) {
            return false
        }
        statement("You identify Moira's fingerprint as belonging to the woman using the alias 'Molly'.")
        npc<Neutral>("court_judge", "Well, I'll be. I've seen many things in this court, but nothing like this. Court Officer, please arrest the woman - previously called Molly - now to be called Moira. I declare a verdict against this Moira as:")
        statement("GUILTY")
        npc<Neutral>("court_judge", "Moira, you will be arrested, here and now, and put away for a to-be-determined length of time. Now as to the woman on trial, I think we can safely say that the she - actual name Molly - is innocent. The verdict is hereby:")
        statement("NOT GUILTY")
        npc<Neutral>("court_judge", "You are free to go, and I would advise you to dress differently from your sister in the future.")
        CourtTrial.win(this)
        return true
    }

    override suspend fun Player.summary(verdict: Verdict) {
        if (CourtCases.prosecuting(this)) {
            if (verdict == Verdict.Lost) {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is a long-term criminal that needs to be put away, for the safety of the community. It's an unsettling thought: you think you've known for years, but it's their evil twin instead! We should be putting them all away, for the sake of everyone's sanity.")
            } else {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is a long-term criminal that needs to be put away, for the safety of the community. This woman shows no hesitation in implicating her own sister in her crimes. Although we acknowledge that Moira is slightly unhinged, it cannot be disputed that she is both dangerous and likely to offend again.")
            }
            npc<Neutral>("court_judge", "Very well. Now, the Defence may present their case.")
            return
        }
        // Only the losing defence speech is recorded.
        player<Neutral>("Ladies and Gentlemen of the Jury, I have tried very hard to demonstrate that the Defendant is not mentally stable. Being a bit loopy doesn't excuse her crimes, but we need to show Moira compassion, not punishment.")
        npc<Neutral>("court_judge", "I believe we've heard enough.")
    }

    override suspend fun Player.opposition() {
        if (CourtCases.prosecuting(this)) {
            defence()
            return
        }
        npc<Neutral>("court_prosecutor", "Members of the Jury, I am going to present you with evidence that decisively proves Moira stole Molly's identity and tried to frame her for crimes she did not commit. The physical evidence: A fingerprint. This fingerprint matches Moira's fingerprints, taken at the time of arrest. The Prosecution calls Molly.")
        CourtTrial.stand(this, 1)
        npc<Quiz>("court_prosecutor", "Can you tell me anything about Moira's crimes? Why isn't she being tried for those, rather than stealing your identity?")
        npc<Neutral>("court_molly", "Moira is far too clever to leave evidence at the scene of her crimes. You're lucky to even get one fingerprint! They had to charge her with identity theft, as it's the only thing that they could back up with enough evidence.")
        npc<Neutral>("court_prosecutor", "As explained by her own sister, Moira is a menace to society and must finally be brought to justice.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_prosecutor", "The Prosecution calls the arresting officer.")
        CourtTrial.stand(this, 3)
        npc<Quiz>("court_prosecutor", "Can you tell me about Moira's crimes? Why is she only being tried for identity theft?")
        npc<Neutral>("court_arresting_officer", "We've been tracking Moira for years, but she's cleverer than a bag of snakes. We've only ever managed to get one fingerprint from her crime scenes. Molly finally got fed up of being accused, and aided us in the capturing of Moira. She's an upstanding citizen, that one.")
        npc<Neutral>("court_prosecutor", "As you have heard, the local authorities have spent countless man-hours attempting to bring this miscreant to justice.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_prosecutor", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is a long- standing criminal, finally being brought to justice.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_prosecutor", "It cannot be disputed that she is both dangerous and likely to offend again.")
    }

    private suspend fun Player.defence() {
        npc<Neutral>("court_defender", "Members of the Jury, I am going to present you with evidence that decisively proves Moira is innocent. The Prosecution has kindly brought the crime scene fingerprint to our attention. The burglary was ALLEGEDLY committed by my client, yet local authorities have resorted to accusations of identity theft rather than burglary. Why? Because Moira never burglaried anyone! Her fingerprint has no relation to a case of identity theft, and I move to dismiss it from court. The Defence calls Richard Moira.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_defender", "Why do you commit crimes and do evil deeds? Your sister seems well-adjusted, so what happened to you?")
        npc<Sad>("court_moira", "Nothing happened to me! I'm Molly! I am well-adjusted! Moira hasn't always been evil, but she just never knew how to act in public. That gave her a rebellious streak, I guess.")
        npc<Sad>("court_defender", "What a tragic thing for you all to see! Such a confused and mentally imbalanced lady. How can we possibly prosecute her, rather than pity her?")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_defender", "Ladies and Gentlemen of the Jury, I have not only highlighted a distinct lack of Prosecution evidence in this case, but I have also displayed how my client is mentally unstable and should be given help rather than punished.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_defender", "Besides, I ask you this: how can you steal someone's identity when you are confused about your own?")
    }

    companion object {
        private const val CASE = 4
        private const val ASKED_ARREST = 1
        private const val ASKED_MIX_UP = 2
    }
}

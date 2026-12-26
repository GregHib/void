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
import content.quest.instanceOffset
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.Tile

/**
 * The Mime v. The People, where the Mime only answers in emotes.
 * https://runescape.wiki/w/Transcript:The_Mime_v._The_People
 */
class TheMimeVThePeople :
    Script,
    CourtCase {

    init {
        CourtTrial.cases[CASE] = this

        npcOperate("Talk-to", "court_mime") { (target) ->
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            interview(target)
        }
    }

    override val actedSummary = true

    override fun evidence(player: Player) = emptyList<String>()

    override fun witnesses(player: Player) = listOf("The Mime.", "Arresting officer.", "Party Pete.")

    override suspend fun Player.opening() {
        player<Neutral>("Members of the Jury, I am going to present you with evidence that decisively proves this Mime was illegally mimicking and loitering in a public place. In this case, we have only witness testimony, Your Honour. I'd like to call a witness.")
    }

    // There is no physical evidence in this case.
    override suspend fun Player.present(index: Int) {
    }

    override suspend fun Player.examine(index: Int) {
        when (index) {
            1 -> {
                player<Neutral>("The ${side()} calls The Mime.")
                theMime()
            }
            2 -> {
                player<Neutral>("The ${side()} calls the arresting officer.")
                arrestingOfficer()
            }
            3 -> {
                player<Neutral>("The ${side()} calls Party Pete.")
                partyPete()
            }
        }
    }

    private fun Player.side() = if (CourtCases.prosecuting(this)) "Prosecution" else "Defence"

    private suspend fun Player.interview(target: NPC) {
        perform(target, "emote_wave")
        player<Quiz>("Can't you talk to me?")
        perform(target, "emote_no")
        player<Quiz>("How are you going to tell me what happened?")
        perform(target, "emote_think")
        player<Quiz>("You're going to mime it to me, aren't you?")
        perform(target, "emote_yes")
        player<Neutral>("Okay, well, get started. I don't have all day.")
        puzzle(target)
    }

    // The sextant, scolding and taunting emotes aren't named; explore, angry and laugh are guesses.
    private suspend fun Player.puzzle(target: NPC) {
        perform(target, "emote_explore", "emote_dance")
        choice("Select an option") {
            option("You went looking for a party?") {
                player<Quiz>("You went looking for a party?")
                perform(target, "emote_bow", "emote_beckon", "emote_dance", "emote_jig", "emote_curtsy", "emote_bow", "emote_dance")
                choice("Select an option") {
                    option("You leant on a wall?") {
                        player<Quiz>("You leant on a wall?")
                        perform(target, "emote_no")
                        startAgain(target)
                    }
                    option("You went to the party and saw a pretty girl?") {
                        player<Quiz>("You went to the party and saw a pretty girl?")
                        perform(target, "emote_bow", "emote_beckon", "emote_dance", "emote_jig", "emote_curtsy", "emote_bow", "emote_dance")
                        choice("Select an option") {
                            option("You asked her to dance, and she agreed?") {
                                player<Quiz>("You asked her to dance, and she agreed?")
                                perform(target, "emote_angry")
                                choice("Select an option") {
                                    option("A soldier threatened you?") {
                                        player<Quiz>("A soldier threatened you?")
                                        perform(target, "emote_no")
                                        startAgain(target)
                                    }
                                    option("You joined the army?") {
                                        player<Quiz>("You joined the army?")
                                        perform(target, "emote_no")
                                        startAgain(target)
                                    }
                                    option("Her boyfriend showed up?") {
                                        player<Quiz>("Her boyfriend showed up? He was less than happy with you dancing together?")
                                        perform(target, "emote_bow", "emote_raspberry", "emote_laugh", "emote_angry", "emote_scared")
                                        choice("Select an option") {
                                            option("You taunted the boyfriend and he got REALLY angry?") {
                                                player<Quiz>("You taunted the boyfriend and he got REALLY angry?")
                                                perform(target, "emote_yes")
                                                player<Quiz>("Wait, what happened next? Did you fight him?")
                                                perform(target, "emote_faint")
                                                choice("Select an option") {
                                                    option("You fell asleep?") {
                                                        player<Quiz>("You fell asleep?")
                                                        perform(target, "emote_no")
                                                        player<Quiz>("Oh, you mean you got knocked out. So, you don't know what happened?")
                                                        perform(target, "emote_no")
                                                        player<Neutral>("Well, that's going to complicate things.")
                                                        perform(target, "emote_cry")
                                                    }
                                                    option("You got knocked out and don't remember?") {
                                                        player<Quiz>("You got knocked out and don't remember?")
                                                        perform(target, "emote_yes")
                                                        player<Quiz>("So, you don't know what happened?")
                                                        perform(target, "emote_no")
                                                        player<Neutral>("Well, that's going to complicate things.")
                                                        perform(target, "emote_cry")
                                                    }
                                                    option("Hey, I'm talking to you! Don't fall asleep!") {
                                                        player<Quiz>("Hey, I'm talking to you! Don't fall asleep!")
                                                        perform(target, "emote_no")
                                                        player<Quiz>("Oh, you mean you got knocked out. So, you don't know what happened?")
                                                        perform(target, "emote_no")
                                                        player<Neutral>("Well, that's going to complicate things.")
                                                        perform(target, "emote_cry")
                                                    }
                                                }
                                            }
                                            option("You had a hissy fit and a little dry and now you feel better?") {
                                                player<Quiz>("You had a hissy fit and a little dry and now you feel better?")
                                                perform(target, "emote_no")
                                                startAgain(target)
                                            }
                                            option("You didn't like other people's dances, so you got upset?") {
                                                player<Quiz>("You didn't like other people's dances, so you got upset?")
                                                perform(target, "emote_no")
                                                startAgain(target)
                                            }
                                        }
                                    }
                                }
                            }
                            option("You went to a dance recital?") {
                                player<Quiz>("You went to a dance recital?")
                                perform(target, "emote_no")
                                startAgain(target)
                            }
                            option("You danced at the passing women?") {
                                player<Quiz>("You danced at the passing women?")
                                perform(target, "emote_no")
                                startAgain(target)
                            }
                        }
                    }
                    option("You made rude gestures at passing women?") {
                        player<Quiz>("You made rude gestures at passing women?")
                        perform(target, "emote_no")
                        startAgain(target)
                    }
                }
            }
            option("You were exploring new dance moves?") {
                player<Quiz>("You were exploring new dance moves?")
                perform(target, "emote_no")
                startAgain(target)
            }
            option("Ants went in your pants?") {
                player<Quiz>("Ants went in your pants?")
                perform(target, "emote_no")
                startAgain(target)
            }
        }
    }

    private suspend fun Player.startAgain(target: NPC) {
        player<Neutral>("We better start again.")
        puzzle(target)
    }

    private suspend fun Player.perform(target: NPC, vararg emotes: String) {
        for (emote in emotes) {
            delay(target.anim(emote))
        }
    }

    // The Mime on the stand; which emotes tell his story isn't recorded, so they're guesses.
    private suspend fun Player.mime(vararg emotes: String) {
        val target = NPCs.at(Tile(1822, 4245).add(instanceOffset())).firstOrNull { it.id == "court_stand_6" } ?: return
        perform(target, *emotes)
    }

    private suspend fun Player.theMime() {
        if (CourtCases.prosecuting(this)) {
            player<Quiz>("To start with, could you take us through the events that led to your arrest?")
            mime("emote_think")
            player<Neutral>("You went to a dance party.")
            mime("emote_wave")
            player<Neutral>("You met a girl.")
            mime("emote_dance")
            player<Neutral>("You danced with her.")
            mime("emote_angry")
            player<Neutral>("A man showed up and was angry. He was probably dating the girl.")
            mime("emote_raspberry")
            player<Neutral>("You teased the boyfriend, and he became angry with you.")
            mime("emote_yes")
        }
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("The boyfriend.") {
                        player<Quiz>("The boyfriend, according to you, seemed only mildly annoyed that you were dancing with his girlfriend. That is, until you provoked him by 'raspberrying' at him. Can you deny this?")
                        mime("emote_shrug")
                        player<Neutral>("So you went, uninvited, to a party. Then you danced with a girl you didn't know and purposefully provoked her boyfriend into knocking you unconscious. I think we can add troublemaking to your list of crimes!")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Dancing.") {
                        player<Quiz>("Do you often go to parties?")
                        mime("emote_yes")
                        player<Quiz>("Are you usually well-received when you arrive?")
                        mime("emote_shrug")
                        player<Quiz>("I see. Yet, you persist in attending these parties and forcing your mimicry upon innocent patrons?")
                        CourtTrial.juryUnsure(this)
                    }
                    option("The girl.") {
                        player<Quiz>("Did you know the girl previously?")
                        mime("emote_shrug")
                        player<Quiz>("Did you think to ask her if she had a boyfriend?")
                        mime("emote_shrug")
                        player<Neutral>("Hmm, I suppose that would be difficult to mime out.")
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
                option("The girl.") {
                    player<Quiz>("Was the girl a mime as well?")
                    mime("emote_no")
                    player<Neutral>("So, she could have mentioned her boyfriend before flirting and dancing with you, but she failed to do so. How were you to know that she was taken? You were innocently asking for a dance.")
                    CourtTrial.juryAgrees(this)
                }
                option("Dancing.") {
                    player<Quiz>("Do you often go to parties?")
                    mime("emote_yes")
                    player<Quiz>("Are you usually well-received when you arrive?")
                    mime("emote_no")
                    player<Neutral>("I suppose mimes aren't well-received in many places. It must be difficult to fit in.")
                    CourtTrial.juryUnsure(this)
                }
                option("The mime mask.") {
                    player<Quiz>("Do you always wear that mask?")
                    mime("emote_yes")
                    player<Neutral>("I suppose it's to hide your identity, since there is so much aggression towards mimes.")
                    mime("emote_yes")
                    player<Neutral>("If you had done something wrong, you could easily have removed your mask and blended into the crowd. Clearly you didn't do anything wrong.")
                    mime("emote_no")
                    player<Neutral>("Err, no. I suppose you couldn't have removed your mask if you were unconscious.")
                    CourtTrial.juryDisagrees(this)
                }
                // The transcript gives this menu no way out; matches the others.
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
                    option("The tip.") {
                        player<Quiz>("You received a tip that the Mime was acting inappropriately in public, correct?")
                        npc<Neutral>("court_arresting_officer", "Yes, the tip said the Mime was loitering near the Party Room and mimicking people, which was causing irritation.")
                        player<Quiz>("And this tipster was on the scene? Did you speak to them?")
                        npc<Neutral>("court_arresting_officer", "No, it was anonymous. When we arrived on scene no one was around, so we had no proof the mime had done anything wrong. Still, he resisted arrest and was uncooperative during questioning, so we held him. We then discovered that Party Pete had witnessed events similar to what the tipster had said and felt it was enough to pursue charges against the Defendant.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("The incident.") {
                        player<Quiz>("What do you believe happened at the party, based on the witness statements?")
                        npc<Neutral>("court_arresting_officer", "I believe the Mime danced with a girl, who's boyfriend became angry. The Mime then mocked the boyfriend by mimicking him. The boyfriend reacted in an unknown manner and the Mime left the party by other means. We looked for the boyfriend, but gave up once it was clear that he had been provoked.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("The Mime.") {
                        player<Neutral>("Tell us about the mime.")
                        npc<Neutral>("court_arresting_officer", "There's not much to tell. He resisted arrest, refused to answer questions - except by acting them out - and neglected to identify himself by removing his mask. What little we do understand of his story, he admits to harassing a man at the Party Room, but doesn't remember what happened after that.")
                        player<Neutral>("Rather CONVENIENTLY, he doesn't remember.")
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
                option("The tip.") {
                    player<Quiz>("You received a tip that the mime was acting inappropriately in public, correct?")
                    npc<Neutral>("court_arresting_officer", "Yes, the tip said the mime was loitering near the party room and mimicking people, which was causing irritation.")
                    player<Quiz>("And this tipster was on the scene? Did you speak to them?")
                    npc<Neutral>("court_arresting_officer", "No, the tip was anonymous. When we arrived on the scene, no one was around, so we had no proof that the mime had done anything wrong. Still, he resisted arrest and was uncooperative during questioning, so we held him. We then discovered that Party Pete had witnessed events similar to what the tipster had said, and felt it was enough to pursue charges against the Defendant.")
                    player<Neutral>("That's a pretty weak reason to detain my client! No proof of any crime being committed, no witnesses, and an anonymous tip, which may or may not have been a prank.")
                    CourtTrial.juryAgrees(this)
                }
                option("The incident") {
                    player<Quiz>("What do you believe happened at the party, based on the witness statements?")
                    npc<Neutral>("court_arresting_officer", "I believe the Mime danced with a girl, who's boyfriend became angry. The Mime then mocked the boyfriend by mimicking him. The boyfriend reacted in an unknown manner and the mime left the party by other means. We looked for the boyfriend, but gave up once it was clear that he had been provoked.")
                    player<Quiz>("Well, that's not very thorough investigation work, is it?")
                    CourtTrial.juryUnsure(this)
                }
                option("The Mime.") {
                    player<Neutral>("Tell us about the Mime.")
                    npc<Neutral>("court_arresting_officer", "There's not much to tell. He resisted arrest, refused to answer questions - except by acting them out - and neglected to identify himself by removing his mask. What little we do understand of his story, he admits to harassing a man at the Party Room, but doesn't remember what happened after that.")
                    player<Neutral>("He may have confessed to that, but clearly something happened to render him unconscious.")
                    npc<Neutral>("court_arresting_officer", "He had no injuries, and no one passing by was witness to an attack. It's possible he did it to himself. Maybe he mimed being underwater for too long.")
                    CourtTrial.juryDisagrees(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.partyPete() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("The party.") {
                        player<Quiz>("I believe you were hosting the party at the Party Room. Is that correct? What was the party like?")
                        npc<Neutral>("court_party_pete", "Yup, I'm Mayor of Partytown and everyone gets a key to the city. This particular party was ramping up nicely, as I decided to roll out the dancing knights.")
                        player<Quiz>("Do your parties often get rowdy? Do fights break out?")
                        npc<Neutral>("court_party_pete", "Aw, no man. Everybody has a whale of a time. As my bouncers like to say: check your bad karma at the door.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("The Mime.") {
                        player<Quiz>("You saw the mime at your party?")
                        npc<Neutral>("court_party_pete", "Correctomundo. He was throwing some pretty righteous shapes on the dance floor.")
                        player<Quiz>("Did you see whom he was dancing with?")
                        npc<Neutral>("court_party_pete", "Nu-uh. I'm pretty sure it was a girl, but I didn't get a good look at her. I was too busy being bounced around the dancefloor by the beats.")
                        player<Quiz>("Did you see the altercation between the mime and the alleged boyfriend?")
                        npc<Neutral>("court_party_pete", "I think I caught a glance of a dude nearby. I dunno if they were talking to each other or not.")
                        player<Quiz>("Did this 'dude' look angry?")
                        npc<Neutral>("court_party_pete", "I told you, we check our bad karma at the door! He was red in the face, probably from the dancing and Molly's cocktails.")
                        player<Neutral>("Or the mime was provoking him with mimicry, and he was getting angry!")
                        CourtTrial.juryAgrees(this)
                    }
                    option("After the party.") {
                        player<Quiz>("What happened after the party? Did you see the Mime again?")
                        npc<Neutral>("court_party_pete", "I had my mop-shoes on and was doing the usual tidy up, but I didn't see the Mime. He must have left earlier and I hadn't noticed.")
                        player<Quiz>("He was found hardly past your front door, unconscious! How did you not find him?")
                        npc<Neutral>("court_party_pete", "I went straight to bed after tidying, man. Once the party shuts down, so do I. It's like the party and I are spirit-linked.")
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
                option("The Party.") {
                    player<Quiz>("I believe you were hosting the party at the Party Room. Is that correct? What was the party like?")
                    npc<Neutral>("court_party_pete", "Yup, I'm Mayor of Partytown and everyone gets a key to the city. This particular party was ramping up nicely, so I decided to roll out the dancing knights.")
                    player<Quiz>("Do your parties often get rowdy? Do fights break out?")
                    npc<Neutral>("court_party_pete", "Aw, no man. Everybody has a whale of a time. As my bouncers like to say: check your bad karma at the door.")
                    CourtTrial.juryUnsure(this)
                }
                option("The Mime.") {
                    player<Quiz>("You saw the mime at your party?")
                    npc<Neutral>("court_party_pete", "Correctomundo. He was throwing some pretty righteous shapes on the dance floor.")
                    player<Quiz>("Did you see whom he was dancing with?")
                    npc<Neutral>("court_party_pete", "Nu-uh. I'm pretty sure it was a girl, but I didn't get a good look at her. I was too busy being bounced around the dancefloor by the beats.")
                    player<Quiz>("Did you see the altercation between the mime and the boyfriend?")
                    npc<Neutral>("court_party_pete", "I think I caught a glance of a dude nearby. I dunno if they were talking to each other or not.")
                    player<Quiz>("So the didn't look like they were having a fight? The Mime wasn't provoking him or making rude gestures?")
                    npc<Neutral>("court_party_pete", "No way, homey, he was dancing like he was possessed by the Demon of Funk. Dude has killer moves. I gotta get me an invisible box!")
                    CourtTrial.juryAgrees(this)
                }
                option("After the party.") {
                    player<Quiz>("After the party, did anyone talk about a Mime annoying them or complain of a Mime commiting acts of mimicry?")
                    npc<Neutral>("court_party_pete", "No way! People said it was a Top 5 party. Everyone I saw left with a smile on their face, funk in their hearts, and memories in their back pocket. I didn't see everyone who left, though.")
                    CourtTrial.juryUnsure(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    override suspend fun Player.act(): Boolean {
        npc<Neutral>("court_judge", "We've had a request from the Mime's interpreter that you do it using emotes, so that he can better understand what is going on.")
        val mime = emote("Choose an emote to represent the Mime:", listOf("Bow.", "Curtsey.", "Salute."), listOf("emote_bow", "emote_curtsy", "emote_salute"))
        val party = emote("Choose an emote to represent the party:", listOf("Laugh.", "Clap.", "Dance."), listOf("emote_laugh", "emote_clap", "emote_dance"))
        val gesture = emote("Choose an emote to represent the rude gesture:", listOf("Yawn.", "Raspberry.", "Blow kiss."), listOf("emote_yawn", "emote_raspberry", "emote_blow_kiss"))
        val reaction = emote("Choose an emote to for a happy ending:", listOf("Cheer.", "Laugh.", "Angry."), listOf("emote_cheer", "emote_laugh", "emote_angry"))
        val ending = if (CourtCases.prosecuting(this)) "emote_angry" else "emote_cheer"
        // Titles as shown in a recording of 14 November 2010 (youtu.be/EeGei5WHxKQ at 202 s), where bow, dance, blow kiss and
        // cheer won; https://runescape.wiki/w/The_Mime_v._The_People?oldid=3842278 gives raspberry, so either gesture passes.
        return mime == "emote_bow" && party == "emote_dance" && (gesture == "emote_raspberry" || gesture == "emote_blow_kiss") && reaction == ending
    }

    private suspend fun Player.emote(title: String, options: List<String>, emotes: List<String>): String? {
        val emote = emotes.getOrNull(choice(options, title) - 1) ?: return null
        anim(emote)
        delay(2)
        return emote
    }

    override suspend fun Player.summary(verdict: Verdict) {
        if (CourtCases.prosecuting(this)) {
            npc<Neutral>("court_judge", "Very well. Now, the Defence may present their case.")
        }
    }

    override suspend fun Player.opposition() {
        if (CourtCases.prosecuting(this)) {
            defence()
            return
        }
        npc<Neutral>("court_prosecutor", "Members of the Jury, I am going to present you with evidence that decisively proves this Mime was illegally mimicking and loitering in a public place.")
        npc<Neutral>("court_prosecutor", "The Prosecution calls the Mime.")
        CourtTrial.stand(this, 1)
        npc<Neutral>("court_prosecutor", "Please state for the Jury what happened to you before your arrest.")
        mime("emote_think")
        npc<Neutral>("court_prosecutor", "You went to a dance party.")
        mime("emote_wave")
        npc<Neutral>("court_prosecutor", "You met a girl.")
        mime("emote_dance")
        npc<Neutral>("court_prosecutor", "You danced with her.")
        mime("emote_angry")
        npc<Neutral>("court_prosecutor", "A man showed up and was angry. He was probably dating the girl.")
        mime("emote_raspberry")
        npc<Neutral>("court_prosecutor", "You teased the boyfriend, and he became angry with you.")
        npc<Neutral>("court_prosecutor", "Well, clearly, you shouldn't have danced with the girl. You then proceeded to taunt the boyfriend with mimicry and he called in the constabulary. I think that's pretty cut and dry.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_prosecutor", "The Prosecution calls the arresting officer.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_prosecutor", "So, you found the Defendant unconscious near the Party Room in Falador, correct?")
        npc<Neutral>("court_arresting_officer", "Yes, the Defendant was exactly where the anonymous tip said he would be. He didn't look injured, so we brought him in for further questioning, which he resisted. Further questioning of witnesses led us to believe the tipster had been correct.")
        npc<Quiz>("court_prosecutor", "That the Mime had been annoying people with mimicry and loitering?")
        npc<Neutral>("court_arresting_officer", "Yes. At least one other person spotted him in the vicinity, loitering.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_prosecutor", "The Prosecution calls Party Pete.")
        CourtTrial.stand(this, 3)
        npc<Quiz>("court_prosecutor", "Party Pete, is it? In the case report, it says you saw the Defendant in the Party Room shortly before the tip was called in. Could you tell us what he was doing?")
        npc<Neutral>("court_party_pete", "He was throwing some pretty righteous shapes on the dance floor!")
        npc<Quiz>("court_prosecutor", "Was he bothering anyone?")
        npc<Neutral>("court_party_pete", "Hardly, dude. I mean, he was getting down with some gnarly mime moves. I can only guesstimate that someone thought he was making fun of them, but I dug it. I gotta get myself an invisible box. He rocked that box.")
        message("The jury disagrees with the prosecutor's argument.")
        delay(2)
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_judge", "I think that's enough. It's time for you to summarise your case to the Jury. We've had a request from the Mime's interpreter that you do it using emotes, so that he can better understand what is going on.")
        statement("The prosecutor mimes his summary.")
        npc<Neutral>("court_prosecutor", "Thank you, Ladies and Gentlemen of the Jury.")
    }

    private suspend fun Player.defence() {
        npc<Neutral>("court_defender", "Members of the jury, I am going to present you with evidence that decisively proves the Mime is innocent. The Defence calls the Mime.")
        CourtTrial.stand(this, 1)
        npc<Neutral>("court_defender", "Based on what you said happened to you at the party, it appears that you lightly taunted that man, as I'm sure many people would, and he brutally assaulted you afterward. It's atrocious that he was not caught by the authorities!")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_defender", "The Defence calls the arresting officer.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_defender", "You received a tip that the mime was acting inappropriately in public, correct?")
        npc<Neutral>("court_arresting_officer", "Yes, the tip said the mime was loitering near the party room and mimicking people, which was causing irritation.")
        npc<Quiz>("court_defender", "And this tipster was on the scene? Did you speak to them?")
        npc<Neutral>("court_arresting_officer", "No, the tip was anonymous. When we arrived on scene, no one was around, so we had no proof that the mime had done anything wrong. Still, he resisted arrest and was uncooperative during questioning, so we held him. We then discovered that Party Pete had witnessed events similar to the tipster and felt it was enough to pursue charges against the defendant.")
        npc<Neutral>("court_defender", "That's a pretty weak reason to detain my client! No proof of any crime being committed, no witnesses, and an anonymous tip, which may or may not have been a prank.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_defender", "The Defence calls Party Pete.")
        CourtTrial.stand(this, 3)
        npc<Quiz>("court_defender", "You saw the mime at your party?")
        npc<Neutral>("court_party_pete", "Correctomundo. He was throwing some pretty righteous shapes on the dance floor.")
        npc<Quiz>("court_defender", "Did you see whom he was dancing with?")
        npc<Neutral>("court_party_pete", "Nu-uh. I'm pretty sure it was a girl, but I didn't get a good look at her. I was too busy being bounced around the dancefloor by the beats.")
        npc<Quiz>("court_defender", "Did you see the altercation between the mime and the boyfriend?")
        npc<Neutral>("court_party_pete", "I think I caught a glance of a dude nearby. I dunno if they were talking to each other or not.")
        npc<Quiz>("court_defender", "So, they didn't look like they were having a fight? The mime wasn't provoking him or making rude gestures?")
        npc<Neutral>("court_party_pete", "No way, homey, he was dancing like he was possessed with the Demon of Funk. Dude has killer moves. I gotta get me an invisible box!")
        CourtTrial.juryNods(this)
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury. We've had a request from the Mime's interpreter that you do it using emotes, so that he can better understand what is going on.")
        statement("The defender mimes her summary.")
        npc<Neutral>("court_defender", "Thank you, Ladies and Gentlemen of the Jury.")
    }

    companion object {
        private const val CASE = 6
    }
}

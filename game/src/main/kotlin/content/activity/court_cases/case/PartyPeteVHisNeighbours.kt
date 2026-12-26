package content.activity.court_cases.case

import content.activity.court_cases.CourtCase
import content.activity.court_cases.CourtCases
import content.activity.court_cases.CourtTrial
import content.activity.court_cases.Verdict
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.quest.instanceOffset
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male

/**
 * Party Pete v. His Neighbours, a noise complaint against the Falador Party Room.
 * https://runescape.wiki/w/Transcript:Party_Pete_v._His_Neighbours
 */
class PartyPeteVHisNeighbours :
    Script,
    CourtCase {

    init {
        CourtTrial.cases[CASE] = this

        npcOperate("Talk-to", "court_party_pete") { (target) ->
            if (!target.id.startsWith("court_cell")) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            set("court_interviewed_1", true)
            interviewPete()
        }

        npcOperate("Talk-to", "court_ikis_krum") { (target) ->
            if (!target.id.startsWith("court_cell")) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            set("court_interviewed_2", true)
            interviewKrum()
        }

        npcOperate("Talk-to", "megan_falador") { (target) ->
            if (!target.id.startsWith("court_cell")) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            set("court_interviewed_3", true)
            interviewMegan()
        }

        itemOption("Get-reading", "bat_in_a_box") {
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOption
            }
            // An item box in a recording of 10 January 2011 (youtu.be/ipHPp2-5IB8 at 70 s)
            if (inIkisKrumsHouse()) {
                item("bat_in_a_box", "The bat hardly squeaks at all. The music is very quiet.")
            } else {
                item("bat_in_a_box", "The bat squeaks a great deal. The music is quite loud.")
            }
        }

        itemOnObjectOperate("magnifying_glass_court_cases", "court_scene_frozen_*") {
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOnObjectOperate
            }
            player<Neutral>("Hmm, there is nothing relevant to the case here.")
        }

        itemOnObjectOperate("magnifying_glass_court_cases", "court_scene_amplifier") {
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOnObjectOperate
            }
            player<Neutral>("Hmm, the dial is turned up quite high. There's a fingerprint on the dial!")
            clear("court_scene_result")
            set("court_scene_print", "amplifier")
            open("court_fingerprints")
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

    // The fingerprint is only evidence once it has been matched at the crime scene.
    override fun evidence(player: Player): List<String> {
        val evidence = listOf("Amplifier.", "Bat-in-a-box.")
        if (player["court_found_1", false]) {
            return listOf("Fingerprint.") + evidence
        }
        return evidence
    }

    override fun witnesses(player: Player) = listOf("Party Pete", "Ikis Krum", "Megan, the barmaid")

    override suspend fun Player.opening() {
        player<Neutral>("Members of the Jury, I am going to present you with evidence that decisively proves the Party Room is a public disturbance and breaks noise-level regulations.")
    }

    override suspend fun Player.opposition() {
        if (CourtCases.prosecuting(this)) {
            defenceCase()
        } else {
            prosecutionCase()
        }
    }

    override suspend fun Player.present(index: Int) {
        when (evidence(this)[index - 1]) {
            "Fingerprint." -> fingerprint()
            "Amplifier." -> amplifier()
            "Bat-in-a-box." -> batInABox()
        }
    }

    override suspend fun Player.examine(index: Int) {
        if ((1..3).none { get("court_interviewed_$it", false) }) {
            CourtTrial.stand(this, 0)
            npc<Neutral>("court_judge", "You haven't interviewed anyone. That's going to make it hard for you to ask them pertinent questions, don't you think?")
            return
        }
        when (index) {
            1 -> {
                player<Neutral>("The ${side()} calls Party Pete.")
                partyPete()
            }
            2 -> {
                player<Neutral>("The ${side()} calls Ikis Krum.")
                ikisKrum()
            }
            3 -> {
                player<Neutral>("The ${side()} calls Megan, the barmaid.")
                megan()
            }
        }
    }

    override suspend fun Player.summary(verdict: Verdict) {
        if (CourtCases.prosecuting(this)) {
            if (verdict == Verdict.Lost) {
                player<Neutral>("Ladies and Gentlemen of the Jury, Party Pete may bring joy to a lot of people's lives, but that comes at the cost of a good night's sleep and some earplugs. Besides, a place like the Party Room could attract all sorts of troublemakers.")
            } else {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant runs a reckless and illegal establishment. This is a risk to the eardrums of our children! Fun will often cause unhappiness for others, particular if that fun is loud, unruly and unsupervised. In this case, fun has brought unhappiness into the life of a neighbour, and we must defend that neighbour's basic human rights.")
            }
            npc<Neutral>("court_judge", "Very well. Now, the Defence may present their case.")
            return
        }
        if (verdict == Verdict.Lost) {
            player<Neutral>("Ladies and Gentlemen of the Jury, I have tried very hard to demonstrate that the Defendant did nothing particularly wrong. Not knowingly, anyway. Party Pete selflessly brings fun and music to people's lives. That should be lauded, not punished.")
        } else {
            player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regard to these crimes. Party Pete is a well- loved local businessman. Party Pete selflessly brings fun and music to people's lives. That should be lauded, not punished.")
        }
        npc<Neutral>("court_judge", "I believe we've heard enough.")
    }

    private suspend fun Player.interviewPete() {
        player<Neutral>("I'm investigating allegations against you for noise violations.")
        npc<Neutral>("court_party_pete", "That is so bogus, man. You can't legislate the party spirit!")
        player<Neutral>("I just need to ask you a few questions.")
        npc<Neutral>("court_party_pete", "Go for it, man.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The party.") {
                    player<Quiz>("What can you tell me about the party in question?")
                    npc<Neutral>("court_party_pete", "Dude, the party rocked my socks clear off and back into my sock drawer! You could taste the vibe, and it tasted goooood. Like toffee dipped in joy sprinkles.")
                    player<Quiz>("So, this party was bigger than your other parties?")
                    npc<Neutral>("court_party_pete", "All my parties are big, ${if (male) "dude" else "dudette"}. It's party's natural habitat.")
                }
                option("The noise.") {
                    player<Quiz>("Was the party louder than normal?")
                    npc<Neutral>("court_party_pete", "Not that I was aware of, man. The amp wasn't past 11 and nobody hollered a word of complaint. But when you're putting the 'art' into 'party' with your bootylicious dance moves, you're concentrating on the cowbells and not the decibels.")
                    player<Quiz>("So, it could have been louder, but you didn't notice because you were dancing?")
                    npc<Neutral>("court_party_pete", "When I dance, the outside world disappears and there's just me and the groove, making out.")
                }
                option("Your neighbour.") {
                    player<Quiz>("Do you know the neighbour who brought these charges against you?")
                    npc<Neutral>("court_party_pete", "Sure do. We used to call him The Krummerman, and he'd bring the house down with his bodypopping. Even I had to lean back, cross the arms and nod the 'fro. But then the bodypopping became partypooping, and he kept trying to shut us down. We call him 'The Man', or 'Mr. Krum' now.")
                    player<Quiz>("So, you believe he may have a grudge against you, which is why he filed charges?")
                    npc<Neutral>("court_party_pete", "I dunno, duderino. I guess? No other explanation for wishing the party away.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.interviewKrum() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The parties.") {
                    player<Quiz>("This was your first recorded complaint against the Party Room. Was there something about this particular party that prompted you to file, or were the parties pretty much the same?")
                    npc<Neutral>("court_ikis_krum", "I'd just had enough! This party was particularly noisy and I was sick of the rowdiness and the...the snubbery.")
                    player<Quiz>("Snubbery?")
                    npc<Neutral>("court_ikis_krum", "Uh, yes. Some of those partygoers can be snobbish, rude and tend to...snub you.")
                    player<Quiz>("How would you know? Have you been to any of the parties?")
                    npc<Neutral>("court_ikis_krum", "No! Why would I go to any, when I can clearly hear them from my house? I've just seen people going to and fro, and I can tell they're snobs.")
                }
                option("The noise.") {
                    player<Quiz>("Can you describe the noise level for me?")
                    npc<Neutral>("court_ikis_krum", "It was very, very loud. I couldn't hear myself talking or thinking.")
                    player<Quiz>("Was that louder than normal, or was the level of noise common for the Party Room?")
                    npc<Neutral>("court_ikis_krum", "Louder than usual, I suppose.")
                }
                option("Party Pete.") {
                    player<Quiz>("Do you know Party Pete personally?")
                    npc<Neutral>("court_ikis_krum", "I may have met him, but I'd barely call him an acquaintance.")
                    player<Quiz>("How did you meet him?")
                    npc<Neutral>("court_ikis_krum", "I was at one of his parties... ...just to complain about the noise. I didn't do a single other thing there.")
                }
                option("Why are you in jail?") {
                    player<Neutral>("Why are you in jail? Party Pete is the one accused of a crime.")
                    npc<Neutral>("court_ikis_krum", "It's this absurd legal system! It seems that, since I'm a witness in the case, it'd be easier for the likes of you if I remained here until the court date. It's injustice! It's an infringement of my basic human rights!")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.interviewMegan() {
        player<Neutral>("Hi, I'm investigating allegations against Party Pete for noise violations.")
        npc<Neutral>("megan_falador", "It's so sad that someone would take Mr. Pete to court. He would never hurt anyone!")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The party.") {
                    player<Quiz>("Can you tell me what the party was like that night?")
                    npc<Neutral>("megan_falador", "Oh, it was a cracker! Mr Pete was dancing wonderfully and all the customers were really enjoying themselves. It was busier than usual, but there was barely anything different from most nights.")
                }
                option("The noise.") {
                    player<Quiz>("Was it particularly noisy on the night the complaint was filed?")
                    npc<Neutral>("megan_falador", "I'll admit it was very busy, but noisier? I can't agree with that. I should know, the magical amplifier was right behind where I was dancing.")
                    player<Quiz>("And you checked it throughout the night?")
                    npc<Neutral>("megan_falador", "Throughout the night? You try to serve, dance and check a complicated magical amplifier all night! I will say this: no one could have tampered with it while I was there, and our customers are too nice to do anything like that.")
                    player<Quiz>("Did you leave your position that night?")
                    // The record of this line has lost its last word; "all." is a guess.
                    npc<Neutral>("megan_falador", "Well, I left a few times for a boogey, but not for long at all.")
                }
                option("Your neighbour.") {
                    player<Quiz>("What can you tell me about your neighbour, Mr. Krum?")
                    npc<Neutral>("megan_falador", "So, that's who filed the complaint! Psssh, that man is...is...barely a man. I know why he's doing it, and it's certainly not because of the noise.")
                    player<Quiz>("What?")
                    npc<Neutral>("megan_falador", "He's doing it because of me. He would come to the Party Room for the parties, but he soon started coming to gawp at me. I told him I wasn't interested, that I was in love with someone else, but that just gave him the furies. Once he found out I loved Mr. Pete - that's when he must have taken Mr. Pete to court.")
                    player<Quiz>("Does Pete know?")
                    npc<Neutral>("megan_falador", "No! And please don't tell him. Mr. Pete loves the party with all his heart. That's why I love him, and it's also why he'll never be mine. If he found out then he might change - become someone else - and that would be an utter tragedy.")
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
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: A fingerprint found on the magical amplifier.")
            player<Neutral>("Unfortunately, you can see that the fingerprint belongs to Ikis Krum. I feel that everyone should know, even though it damages my case.")
            CourtTrial.juryDisagrees(this)
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: A fingerprint found on the magical amplifier.")
        player<Neutral>("You can clearly see that this fingerprint belongs to Ikis Krum. At best, this means that Mr. Krum was trespassing into the Party Room to tamper with things that do not belong to him; at worst, Mr. Krum was trying to frame the Defendant. This doesn't look good for Mr. Krum at all.")
        CourtTrial.juryAgrees(this)
    }

    private suspend fun Player.amplifier() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: The magical amplifier.")
            statement("The Prosecution presents the amplifier as evidence.")
            choice("Select an option") {
                option("It amplifies sound.") {
                    player<Neutral>("This piece of equipment amplifies sound. It doesn't reduce the volume of the sound, it only increases it.")
                    CourtTrial.juryUnsure(this)
                }
                option("Ikis Krum's fingerprint is on it.") {
                    player<Quiz>("Ikis Krum's fingerprints are all over it, which is quite confusing, since he complained about the noise level. Maybe he was attempting to turn the amplification down?")
                    CourtTrial.juryDisagrees(this)
                }
                option("The volume was turned up to maximum.") {
                    player<Neutral>("On close examination, one can see that the volume was turned up to its maximum. The maximum volume produced by this item is well above national noise limits.")
                    CourtTrial.juryAgrees(this)
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: The magical amplifier.")
        choice("Select an option") {
            option("It amplifies sound.") {
                player<Neutral>("This piece of equipment amplifies sound. It shows that Party Pete is determined to increase the volume of the noise coming from his Party Room.")
                CourtTrial.juryUnsure(this)
            }
            option("Ikis Krum's fingerprint was on it.") {
                player<Neutral>("Not only was Krum's fingerprint found on the amplifier, but the amplifier was turned up to maximum. He can't have been turning the volume down, so we can only assume that Mr. Krum planned to frame Mr. Pete!")
                CourtTrial.juryAgrees(this)
            }
            option("The volume was turned up to maximum.") {
                player<Neutral>("On close examination, one can see that the volume was turned to its maximum. Anyone could have done that, though: it could have been knocked by the barmaid, or it might be a technical fault.")
                CourtTrial.juryDisagrees(this)
            }
        }
    }

    private suspend fun Player.batInABox() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #3: A bat-in-a-box.")
            statement("The Prosecution presents the bat-in-a-box as evidence.")
            choice("Select an option") {
                option("This tool showed sound levels to be at a normal level.") {
                    player<Neutral>("Using the bat-in-a-box at the crime scene, I determined the sound levels to be of a normal, legal level inside Krum's house.")
                    // The jury's reaction isn't recorded.
                }
                option("This tool showed sound levels to be too high.") {
                    player<Neutral>("Using the bat-in-a-box at the crime scene, I determined the sound levels to be of an abnormally high level inside the Party Room.")
                    CourtTrial.juryAgrees(this)
                }
                option("This tool is a bat...in a box.") {
                    player<Neutral>("This tool is a bat...in a box. C-r-a-z-y! I can't think of a single use for it.")
                    CourtTrial.juryUnsure(this)
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #3: A-bat-in-a-box.")
        choice("Select an option") {
            option("This shows the sound levels to be at a normal level.") {
                player<Neutral>("Using it at the crime scene, I determined the sound levels to be of a normal, legal level inside Krum's house. He had no grounds for complaint, according to current legislation.")
                CourtTrial.juryAgrees(this)
            }
            option("This shows the sound levels to be too high.") {
                player<Neutral>("Using this tool at the crime scene, I determined the sound levels to be of an abnormally high level inside the Party Room.")
                CourtTrial.juryDisagrees(this)
            }
            option("This tool is a bat...in a box.") {
                player<Neutral>("This tool is a bat...in a box! Woah, I think my mind just blew.")
                CourtTrial.juryDisagrees(this)
            }
        }
    }

    private suspend fun Player.partyPete() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("The party.") {
                        player<Quiz>("What can you tell me about the party in question?")
                        npc<Neutral>("court_party_pete", "Dude, the party was tubular! The dancefloor was as packed as a can of beans, except the sauce was funk and the beans were people.")
                        player<Quiz>("Human beans? So, this party was bigger than most of your other parties?")
                        npc<Neutral>("court_party_pete", "It was an 8 on the Party-Richter scale, dude! They're normally a 7.8, maybe a 7.9, and it shook the worries and cares right out of my head.")
                        player<Neutral>("Then you admit that your parties are raucous and turbulent on a regular basis.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("The noise.") {
                        player<Quiz>("Was the party louder than normal?")
                        npc<Neutral>("court_party_pete", "I'm gonna say no. The amp wasn't past 11 and nobody complained to me. But when you're at one with the party, the vibe is all that matters.")
                        player<Quiz>("So, it could have been louder, but you didn't notice because you were dancing?")
                        npc<Neutral>("court_party_pete", "Like I said, man: when the party calls, you must answer.")
                        player<Quiz>("That's not very responsible, Mr. Pete. You are affecting the well-being of your customers and neighbours. If you're unaware of the volume level, how can you deny that it was too loud?")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Your neighbour.") {
                        player<Quiz>("Do you know the neighbour who brought these charges against you?")
                        npc<Neutral>("court_party_pete", "That I do, dude. Mr. Krum used to be superfly, a real hotstepper. That was till his smile got turned upside down and he began making plans against the Party Room. I can't figure what made the dude change.")
                        player<Neutral>("Perhaps he got tired of the loud noise. That would irritate anyone and force them to file a complaint.")
                        npc<Neutral>("court_party_pete", "I dunno, maybe you're right. But why would you want to shut the Party Room down, dude? It's the place to go where people know, and people are all the same. It's where everybody knows your name.")
                        // The jury's reaction isn't recorded.
                    }
                    option("That's all, for now.") {
                        player<Neutral>("That's all, for now. Thank you.")
                        asking = false
                    }
                }
                continue
            }
            choice("Ask about:") {
                option("The party.") {
                    player<Quiz>("What can you tell me about the party in question?")
                    npc<Neutral>("court_party_pete", "Dude, the party was tubular! The dancefloor was as packed as a can of beans, except the sauce was funk and the beans were people.")
                    player<Quiz>("Human beans? So, this party was bigger than most your parties?")
                    npc<Neutral>("court_party_pete", "From my perspective, the parties are alway big, but this one was B-I-G in three capital, flashing letters.")
                    player<Quiz>("But the party wasn't any more noisy than your other parties?")
                    npc<Neutral>("court_party_pete", "Not that I know of, dude. It's hard to tell: I was riding into the dangerzone, pulling off some life-threatening dance moves all night.")
                    CourtTrial.juryDisagrees(this)
                }
                option("The noise.") {
                    player<Quiz>("Was the party louder than normal?")
                    npc<Neutral>("court_party_pete", "I'm gonna say no. The amp wasn't past 11 and nobody complained to me. But when you're at one with the party, the vibe is all that matters.")
                    player<Quiz>("Surely you would have noticed if the party was too loud?")
                    npc<Neutral>("court_party_pete", "I wish I could agree with you, dude, but I can't. Fill the Party Room with jelly and I'd only notice the next morning, when it comes to tidying up.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Your neighbour.") {
                    player<Quiz>("Do you know the neighbour who brought these charges against you?")
                    npc<Neutral>("court_party_pete", "That I do, dude! I first noticed Krum when he jumped from the top floor to the dancefloor and landed in a split! Dude was a legend. That didn't last, though: he got the hump with the Party Room and began trying to shut it down. Couldn't tell you why.")
                    player<Quiz>("So, you believe he may have a grudge against you, which is why he filed charges?")
                    npc<Neutral>("court_party_pete", "Dude, I can't think of anything else. El Krummo must think that me and him are at war, but I'm as harmless as they come.")
                    player<Neutral>("Indeed. Why would a party-goer suddenly try to get the Party Room shut down? It seems to me that Mr Krum's motives are questionable.")
                    CourtTrial.juryAgrees(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.ikisKrum() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("The parties.") {
                        player<Quiz>("This is your first recorded complaint about the noise at the Party Room, but parties take place there every week. What made you file a complaint this time round?")
                        npc<Neutral>("court_ikis_krum", "Aside from the incredible noise and the rowdiness of everyone involved? Let's say that I reached the end of my tether, and had to take matters into my own hands.")
                        player<Quiz>("You say that the party-goers became rowdy?")
                        npc<Neutral>("court_ikis_krum", "Yes, some of the party people can be rude.")
                        player<Quiz>("But you haven't been to the parties, right?")
                        npc<Neutral>("court_ikis_krum", "Why would I go to them? I can hear the snobs clearly from my house!")
                        CourtTrial.juryUnsure(this)
                    }
                    option("The noise.") {
                        player<Quiz>("Can you describe the noise level for me?")
                        npc<Neutral>("court_ikis_krum", "Very, very loud! Like an argument between banshees.")
                        player<Quiz>("Was that louder than normal, or was that level of noise common for the Party Room?")
                        npc<Neutral>("court_ikis_krum", "It was louder than usual, I suppose.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Party Pete.") {
                        player<Quiz>("Do you know Party Pete personally?")
                        npc<Neutral>("court_ikis_krum", "I might have met him in passing.")
                        player<Quiz>("How did you meet him?")
                        npc<Neutral>("court_ikis_krum", "One time, in the Party Room... ...I complained about the noise. I complained fairly and calmly.")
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
                option("The parties.") {
                    player<Quiz>("The parties have been going on for years. Don't you think it's strange that you are only complaining now?")
                    npc<Neutral>("court_ikis_krum", "I'd just had enough! Everyone has their breaking point, and I finally reached mine. I was tired of all that noise, rowdiness and snubbery.")
                    player<Quiz>("Snubbery?")
                    npc<Neutral>("court_ikis_krum", "Yeah, that's a word, right? Those party people can be very snobbish and rude. Some will even snub you if you approach them.")
                    player<Quiz>("How would you know? Have you been to any of the parties?")
                    npc<Neutral>("court_ikis_krum", "Haha! Uh, no. Why would I go to them when I can hear them clearly from my house? I've just seen them and they look like they're top-drawer snobs.")
                    CourtTrial.juryUnsure(this)
                }
                option("The noise.") {
                    player<Quiz>("Can you describe the noise level for me?")
                    npc<Neutral>("court_ikis_krum", "Imagine fifty or sixty people all screaming at the top of their lungs, and music played at a volume that drowns them out. That's how loud it was.")
                    player<Quiz>("Was that louder than normal, or was it common for the Party Room?")
                    npc<Neutral>("court_ikis_krum", "Louder than usual, I suppose.")
                    CourtTrial.juryAgrees(this)
                }
                option("Party Pete.") {
                    player<Quiz>("Do you know Party Pete personally?")
                    npc<Neutral>("court_ikis_krum", "I've complained to his face plenty of times, but I would barely call him an acquaintance.")
                    player<Quiz>("How did you first meet him?")
                    npc<Neutral>("court_ikis_krum", "I was at one of his parties... ...to complain about the noise.")
                    CourtTrial.juryUnsure(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.megan() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("The party.") {
                        player<Quiz>("Can you tell me what the party was like that night?")
                        npc<Neutral>("megan_falador", "It was a wonderful party! Pete was on top form and could barely put a foot wrong. He had the crowd all attempting to spin on their heads. Such a sight!")
                        CourtTrial.juryUnsure(this)
                    }
                    option("The noise.") {
                        player<Quiz>("Was it particularly noisy on the night that the complaint was filed?")
                        npc<Neutral>("megan_falador", "It was a little busier than usual, I'd say. I had fewer chances to take a break or pop to the loo, so I'd say that there was a good ten or twenty more people than usual.")
                        player<Quiz>("Did anyone have a chance to change the volume controls behind the bar?")
                        npc<Neutral>("megan_falador", "Not without my knowing. Besides, our customers are too busy boogeying and having fun to attempt something so wicked.")
                        player<Neutral>("So, the volume of the party was set by Party Pete and couldn't have been changed by anyone else: therefore, Mr Pete was culpable.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Your neighbour.") {
                        player<Quiz>("What can you tell me about your neighbour, Mr. Krum?")
                        npc<Neutral>("megan_falador", "Ooh, that man! Mr. Krum is possibly the most self-centred man you could ever meet. He's not after justice, he's after something else entirely.")
                        player<Quiz>("How can you possibly say that?")
                        npc<Neutral>("megan_falador", "Trust me, he's far more interested in getting back at me. He ogled me every evening, and finally plucked up the courage to ask me out. I told him I wasn't interested, that I was already in love with someone, but he got mad and swore he'd get back at me. Once he found out that I love Mr. Pete, we got a court summons in the post. It doesn't take a genius to work out what happened.")
                        // The jury's reaction isn't recorded.
                    }
                    option("That's all, for now.") {
                        player<Neutral>("That's all, for now. Thank you.")
                        asking = false
                    }
                }
                continue
            }
            choice("Ask about:") {
                option("The party.") {
                    player<Quiz>("Can you tell me what the party was like that night?")
                    npc<Neutral>("megan_falador", "Oh, you should have been there, you would have loved it! Pete got everyone attempting to spin on their heads, and people were falling over themselves and giggling. It was one of the best parties I've seen at the Party Room.")
                    CourtTrial.juryUnsure(this)
                }
                option("The noise.") {
                    player<Quiz>("Was it particularly noisy on the night the complaint was filed?")
                    npc<Neutral>("megan_falador", "It was certainly very busy, and there was a fair amount of chatter, but the music wasn't any louder; I should know, the magical amplifier is behind the counter where I work.")
                    player<Quiz>("And you checked it throughout the night?")
                    npc<Neutral>("megan_falador", "Well, I wouldn't go that far. I had an eye on the bar, to make sure no one jumped over to help themselves to anything, but, really, the crowd are too good-natured to steal anything or tamper with the volume.")
                    player<Quiz>("Did you leave your position at all that night?")
                    npc<Neutral>("megan_falador", "A few times to dance with customers and once to go to the loo.")
                    player<Quiz>("Long enough that someone could have turned up the music unnoticed and then claimed the music was over the legal levels?")
                    npc<Neutral>("megan_falador", "I suppose so! It's not hard to do.")
                    CourtTrial.juryAgrees(this)
                }
                option("Your neighbour.") {
                    player<Quiz>("What can you tell me about your neighbour, Mr. Krum?")
                    npc<Neutral>("megan_falador", "He's a self-obsessed, bitter, angry little man. He's created this circus just to get back at me. You see, he used to be a regular at our parties. We thought he was there to have a good time, but it turns out that he was just after me. He asked me out, I said no, and he didn't react well that I loved someone else. Once he found out it was Mr. Pete, he made it his life's mission to be a thorn in Mr. Pete's side.")
                    player<Neutral>("Mr. Krum holds a grudge against Party Pete and attempts to get his Party Room shut down through false allegations. A tragedy!")
                    CourtTrial.juryAgrees(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.prosecutionCase() {
        npc<Neutral>("court_prosecutor", "Members of the Jury, I am going to present you with evidence that decisively proves the Party Room is a public disturbance and breaks noise-level regulations. First, the magical amplifier. At the crime scene, a magical sound amplifier was found with its volume level turned up to maximum.")
        statement("The Prosecution presents the amplifier as evidence.")
        npc<Neutral>("court_prosecutor", "Next, the bat-in-a-box sound detector. Using this tool to test sound levels, I determined that the sound levels inside the Party Room were above regulation levels.")
        statement("The Prosecution presents the bat-in-a-box as evidence.")
        npc<Neutral>("court_prosecutor", "The Prosecution calls Party Pete.")
        CourtTrial.stand(this, 1)
        npc<Quiz>("court_prosecutor", "What can you tell me about the party in question?")
        npc<Neutral>("court_party_pete", "Dude, it was tubular! The vibe in the room was almost spiritual, like I was shaking my tail feather with Saradomin.")
        npc<Quiz>("court_prosecutor", "So, this party was bigger and more active than most of your parties?")
        npc<Neutral>("court_party_pete", "All my parties are 'active', dude. Once you let the party off the leash, it's liable to bark, knock over furniture and lick your face.")
        npc<Neutral>("court_prosecutor", "So, you freely admit that your parties are raucous and turbulent on a regular basis.")
        npc<Neutral>("court_party_pete", "That's a party guarantee, or your money back!")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_prosecutor", "The Prosecution calls Megan, the barmaid.")
        CourtTrial.stand(this, 3)
        npc<Quiz>("court_prosecutor", "Was it particularly noisy on the night the complaint was filed?")
        npc<Neutral>("megan_falador", "It was busy, but no noisier than usual. I should know, the magical amplifier sits behind the counter where I work.")
        npc<Quiz>("court_prosecutor", "And you checked it throughout the night?")
        npc<Neutral>("megan_falador", "Sorry, what did you say?")
        npc<Quiz>("court_prosecutor", "AND YOU CHECKED IT THROUGHOUT THE NIGHT?")
        npc<Neutral>("megan_falador", "Not really, but no one could have changed it without my knowing. Our customers are too nice to do anything like that.")
        npc<Neutral>("court_prosecutor", "Then the noise level was the same all night, and couldn't have been tampered with easily. Mr. Pete must be responsible for it being too loud.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_prosecutor", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Party Room had noise levels above the legal limit and that Mr Krum was correct to report Party Pete.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_prosecutor", "Parties are meant to be fun, not disruptive to the rest of the community! It's time to put an end to this reckless behaviour.")
    }

    private suspend fun Player.defenceCase() {
        npc<Neutral>("court_defender", "Members of the Jury, I am going to present you with evidence that decisively proves Party Pete is innocent. I would first like to point out that the fingerprint of Ikis Krum was found on the amplifier! The Prosecution would like to hide that from you, since it proves my client did not alter the volume level. The noise levels inside Mr Krum's house were in fact within legal regulations. So, his complaint about the party being too noisy becomes questionable: unless he was at the party, in which case he has lied about his location. The Defence calls Megan, the barmaid.")
        CourtTrial.stand(this, 3)
        npc<Quiz>("court_defender", "What can you tell me about Mr. Krum, your neighbour?")
        npc<Neutral>("megan_falador", "Ooh, Mr. Krum is a nasty, twisted man, and he'd make anything up to get back at me. *Sigh* You see, he used to come to the Room for parties. He'd ask to dance with me, and would send the odd compliment my way. I told him I wasn't interested, that I was already in love with someone else, so he got mad and swore he'd get back at me. When he found out that the 'other man' was Party Pete, he wound up taking him to court.")
        npc<Neutral>("court_defender", "Mr Krum holds a grudge against Party Pete and attempts to get his Party Room shut down through false allegations. How tragic!")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_defender", "The Defence calls Party Pete.")
        CourtTrial.stand(this, 1)
        npc<Quiz>("court_defender", "Do you know the neighbour who brought these charges against you?")
        npc<Neutral>("court_party_pete", "Affirmative, duderino. Mr. Krum used to be totally happenin', and you couldn't pry him from the dancefloor with a chisel. Since then, he's become a Grade-A party pooper. I dunno what happened, man.")
        npc<Quiz>("court_defender", "So, you believe he may have a grudge against you, which is why he filed charges?")
        npc<Neutral>("court_party_pete", "I dunno! Why would anyone want to stop the party? That's like banning smiles, or taxing winks. Dude, it's immoral.")
        npc<Neutral>("court_defender", "Indeed. Why would someone who once enjoyed the parties suddenly try to shut them down? It seems to me that Mr Krum's motives are questionable.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_defender", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regard to these crimes.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_defender", "Party Pete is a local businessman, bringing light to the lives of people in Falador. These accusations against him are unfounded and are clearly the product of a malicious agenda.")
    }

    private fun Player.side() = if (CourtCases.prosecuting(this)) "Prosecution" else "Defence"

    // Taken to be the house beside where the orb sets the player down, south-west of the Party Room
    // (youtu.be/ipHPp2-5IB8 at 57 s, 10 January 2011); nothing names it.
    private fun Player.inIkisKrumsHouse(): Boolean {
        val real = tile.minus(instanceOffset())
        return real.x in 3034..3041 && real.y in 3362..3367
    }

    companion object {
        private const val CASE = 11
    }
}

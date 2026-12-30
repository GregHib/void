package content.activity.court_cases.case

import content.activity.court_cases.CourtCase
import content.activity.court_cases.CourtCases
import content.activity.court_cases.CourtTrial
import content.activity.court_cases.Verdict
import content.entity.npc.shop.openShop
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * EVIL DAVE v. The People.
 * https://runescape.wiki/w/Transcript:EVIL_DAVE_v._The_People
 */
class EvilDaveVThePeople :
    Script,
    CourtCase {

    init {
        CourtTrial.cases[CASE] = this

        npcOperate("Talk-to", "evil_dave_edgeville_dungeon") { (target) ->
            if (!target.id.startsWith("court_cell") || !CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            set("court_interviewed_1", true)
            interviewDave()
        }

        npcOperate("Talk-to", "doris_edgeville") {
            if (!CourtCases.onCase(this, CASE) || get("court_interviewed_2", false) || !CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            set("court_interviewed_2", true)
            interviewDoris()
        }

        npcOperate("Talk-to", "gypsy_aris") {
            if (!CourtCases.onCase(this, CASE) || get("court_interviewed_3", false) || !CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            set("court_interviewed_3", true)
            interviewAris()
        }

        npcOperate("Talk-to", "oziach") { (target) ->
            if (!CourtCases.onCase(this, CASE) || get("court_interviewed_4", false) || !CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            player<Neutral>("Good day to you.")
            npc<Happy>("oziach", "Aye, 'tis a fair day, my mighty dragon-slaying friend.")
            choice("Select an option") {
                option("Can I see your wares?") {
                    npc<Happy>("oziach", "Of course.")
                    openShop(target.def["shop"])
                }
                option("I need to talk to you about Evil Dave.") {
                    set("court_interviewed_4", true)
                    interviewOziach()
                }
            }
        }

        npcOperate("Talk-to", "court_arresting_officer") { (target) ->
            if (!target.id.startsWith("court_cell") || !CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            set("court_interviewed_5", true)
            interviewOfficer()
        }
    }

    override fun evidence(player: Player) = listOf("Hellrats.", "BASEMENT OF DOOM.", "Evil stew.", "Fluffy pants.")

    override fun witnesses(player: Player) = listOf("Evil Dave", "Dave's mum", "Aris", "Oziach", "Arresting officer")

    override suspend fun Player.opening() {
        player<Neutral>("Thank you, Your Honour. Members of the Jury, I am going to present you with evidence that decisively proves Evil Dave is in fact evil and a menace to society.")
    }

    override suspend fun Player.present(index: Int) {
        when (index) {
            1 -> hellrats()
            2 -> basement()
            3 -> evilStew()
            4 -> fluffyPants()
        }
    }

    override suspend fun Player.examine(index: Int) {
        if ((1..5).none { get("court_interviewed_$it", false) }) {
            CourtTrial.stand(this, 0)
            npc<Neutral>("court_judge", "You haven't interviewed anyone. That's going to make it hard for you to ask them pertinent questions, don't you think?")
            return
        }
        when (index) {
            1 -> {
                if (incriminated()) {
                    npc<Neutral>("court_judge", "It has become apparent that this witness is a liability to himself and his case. All testimony by this witness is to be stricken from the record and the Jury is to disregard it.")
                    return
                }
                player<Neutral>("The ${side()} calls Evil Dave.")
                dave()
            }
            2 -> {
                player<Neutral>("The ${side()} calls Dave's mum.")
                doris()
            }
            3 -> {
                player<Neutral>("The ${side()} calls Aris.")
                aris()
            }
            4 -> {
                player<Neutral>("The ${side()} calls Oziach.")
                oziach()
            }
            5 -> {
                player<Neutral>("The ${side()} calls Arresting officer.")
                officer()
            }
        }
    }

    private fun Player.side() = if (CourtCases.prosecuting(this)) "Prosecution" else "Defence"

    private suspend fun Player.interviewDave() {
        player<Neutral>("I need to talk to you about your court case.")
        npc<Neutral>("evil_dave_edgeville_dungeon", "You may have caught me, but you can't put a cork in this SHAKEN BOTTLE OF FROTHING EVILNESS.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Evil.") {
                    player<Quiz>("Why did you confess to being evil?")
                    npc<Happy>("evil_dave_edgeville_dungeon", "Can you imagine how DOWNRIGHT DEVILISH I will seem if I'm convicted? I'll be front page of EVIL-DOERS MONTHLY.")
                    if (CourtCases.prosecuting(this)) {
                        player<Neutral>("You're making my job very easy! I won't need to do anything to win this case.")
                        npc<Happy>("evil_dave_edgeville_dungeon", "I know, isn't it AWFULLY WONDERFUL? I've got a one-way ticket to EVIL INFAMY. Toot toot!")
                    } else {
                        player<Neutral>("But you're making my job extremely difficult! I can't convince a Jury you're innocent if you keep confessing to being evil!")
                        npc<Neutral>("evil_dave_edgeville_dungeon", "But I am TOTALLY EVIL! Lying doesn't sit well with me: my head itches and I get a nasty rash.")
                        player<Neutral>("I don't want to know! Sheesh. I'm going to need another witnesses to defend your character.")
                    }
                }
                option("Hell-rats.") {
                    player<Quiz>("Why is your basement filled with hellrats?")
                    npc<Neutral>("evil_dave_edgeville_dungeon", "My BASEMENT OF DOOM? Oh, it's where I summon my FOUR-LEGGED DEMONRATS to do my bidding.")
                    player<Quiz>("And what do you plan to do with these demons?")
                    npc<Happy>("evil_dave_edgeville_dungeon", "Well, first they do my chores, because Mummy complains. Then they TAKE OVER THE WORLD! Mwahaha! Ha.")
                }
                option("Fluffy pants.") {
                    player<Quiz>("Why were fluffy pants found in your basement?")
                    npc<Neutral>("evil_dave_edgeville_dungeon", "My fluffieduffies... WAIT! THEY'RE NOT MINE! I've never seen them before. I'm being framed! That's it, this is a HIDEOUS PANT- BASED CONSPIRACY.")
                    player<Quiz>("Is that a rash breaking out across your face?")
                    npc<Neutral>("evil_dave_edgeville_dungeon", "I'm also allergic to blatant attempts at ruining my reputation!")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.interviewDoris() {
        npc<Happy>("doris_edgeville", "Hello again dearie. How are you doing?")
        player<Neutral>("I'm okay, but Dave's in trouble. I need to talk to you about his court case.")
        npc<Neutral>("doris_edgeville", "My little Davey is going to court? Oh dear me! Please, I'll tell you whatever you need to win the case.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Dave's childhood.") {
                    player<Quiz>("What was Dave like as a kid?")
                    npc<Neutral>("doris_edgeville", "Oh, he's always been a little...different. It's because we live so close to the Wilderness; he's always been fascinated by it. Each birthday, he'd asked to go into Edgeville Dungeon. You know how kids are, always wanting to be dungeoneers! Thing is, he didn't want to be the hero, he wanted to be a monster! Then he spent one summer building a treehouse, which he claimed was his INSANOTOWER. I'm not saying I'm disappointed, but I was hoping he'd have grown out of it by now.")
                }
                option("Opinion of Dave.") {
                    player<Quiz>("What's your opinion of Dave and all his evil ways?")
                    npc<Neutral>("doris_edgeville", "Oh, he's not really evil. He just has some odd ways. He couldn't intentionally harm anyone - violence makes him faint - and he definitely can't stand vandalism: he screamed when I filled in a crossword for him. He saw that as extreme vandalism.")
                }
                option("Fluffy pants.") {
                    player<Quiz>("Why were fluffy pants found in Dave's BASEMENT OF DOOM?")
                    npc<Happy>("doris_edgeville", "Oh, Dave celebrates Fridays by wearing fluffy pants. He likes the feel of the fabric, and the way the elastic snaps when he pings it. He's such a dear, isn't he?")
                    player<Neutral>("Err, yes. Yes he is.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.interviewAris() {
        player<Neutral>("I need to speak to you about Evil Dave. He's being taken to court for being evil.")
        npc<Neutral>("gypsy_aris", "You didn't need a crystal ball to see that one coming.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Culinaromancer.") {
                    player<Quiz>("Can you tell me about Dave's part in defeating the Culinaromancer?")
                    npc<Neutral>("gypsy_aris", "Well, young one, Evil Dave didn't play a huge role, but he assisted. His Evil Stew certainly helped.")
                    player<Quiz>("Why was he involved in the first place?")
                    npc<Neutral>("gypsy_aris", "As is tradition, the gathering required an evil wizard. We invited Evil Dave because he professed to be evil but was, in fact, quite harmless.")
                }
                option("Evil Stew.") {
                    player<Quiz>("Why is it called Evil Stew? What's evil about it?")
                    npc<Neutral>("gypsy_aris", "Evil Dave seems to name everything EVIL, HORRIBLE, HIDEOUSLY TERRIBLE, or something along those lines. There can be great power in names, so maybe he knows something that we do not.")
                }
                option("Opinion of Dave.") {
                    player<Quiz>("What's your opinion of Evil Dave?")
                    npc<Neutral>("gypsy_aris", "I don't know, his future is clouded. He could go either way, really.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.interviewOziach() {
        player<Neutral>("I need to talk to you about Evil Dave. He's being taken to court for being evil.")
        npc<Quiz>("oziach", "Really? Little David? Well, I'm good friends with the lad, so ask me what you will.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Evil acts.") {
                    player<Quiz>("What can you tell me about these alleged acts of 'evil'?")
                    npc<Neutral>("oziach", "It's no secret that Dave has tried to summon demons. That's why those pesky hellrats are about. He was also part of that plot to summon the demon Agrith Naar. Fortunately, that plot was foiled, and Dave didn't really do any harm to anyone.")
                    player<Neutral>("Still, it's not a great resume for someone facing trial for being evil.")
                }
                option("Opinion of Dave.") {
                    player<Quiz>("What's your opinion of Dave?")
                    npc<Neutral>("oziach", "I think Evil Dave is a real good kid. We chat about my adventures sometimes, and we joke about conspiracy theories - giant black knights, dragon dragons, that sort of thing. On occasion, he's even helped me with some house repairs. Everyone in Edgeville thinks the EVIL thing is just a phase.")
                }
                option("Relatives.") {
                    player<Quiz>("Has Dave got any relatives or friends besides yourself that I could talk to?")
                    npc<Neutral>("oziach", "I've heard him mention an Uncle Nigel, although I've never met him. There's always the possibility that he doesn't exist, of course. Dave has had imaginary friends before.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.interviewOfficer() {
        player<Neutral>("I'd like to talk to you about the arrest of Evil Dave.")
        npc<Neutral>("court_arresting_officer", "Well, get on with it. I'm a busy man, I have a lot of arrests to make.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The arrest.") {
                    player<Quiz>("Can you tell me about the arrest?")
                    npc<Neutral>("court_arresting_officer", "Sure. It was the easiest arrest we have ever made. We entered Evil Dave's BASEMENT OF DOOM-")
                    player<Quiz>("He lives in a basement of doom?")
                    npc<Neutral>("court_arresting_officer", "No, a BASEMENT OF DOOM. It was quite creepy-looking. There were all these little hellrats running around weird pipes and machines.")
                    player<Neutral>("Okay, one BASEMENT OF DOOM. Got it. What happened next?")
                    npc<Neutral>("court_arresting_officer", "Well, we told him that we were there to arrest him for alleged acts of evil, and that he'd have to stand before a court to prove his innocence. He got overly excited and requested that we put him in handcuffs, so that he could look SUITABLY DEMONIC as we walked him out. Those were his words.")
                }
                option("Confession.") {
                    player<Quiz>("So, Dave admitted that he was evil?")
                    npc<Neutral>("court_arresting_officer", "EVIL. Apparently there's a difference. He stated very clearly, and made sure we wrote it down correctly, that he was UTTERLY EVIL and CONNIVING. Also, he wanted me to state in my testimony that he lives in a BASEMENT OF DOOM and regularly summons SHUDDERINGLY EVIL demons to do his bidding.${if (CourtCases.prosecuting(this)) " This is all too easy!" else ""}")
                    if (!CourtCases.prosecuting(this)) {
                        player<Neutral>("Oh boy. This is going to be a tough case to crack.")
                    }
                }
                option("Opinion of Dave.") {
                    player<Quiz>("What is your opinion of Dave?")
                    npc<Neutral>("court_arresting_officer", "He seems like a quality bloke, if a little...weird, you know? Sure, he sticks the word EVIL in front of everything, but he's been very polite in jail and even shared his recipe for EVIL STEW. The nightshift have found it really tasty, and we've even had a few stew parties.")
                    player<Quiz>("Would you say he's a threat to others?")
                    npc<Neutral>("court_arresting_officer", "Heck no! He's only a threat to the dictionary definition of 'evil'. It's a shame he's so eager to be convicted, since I'm pretty sure he's innocent. He just likes to have an evil persona, you know?")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.hellrats() {
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: Hellrats.")
        if (CourtCases.prosecuting(this)) {
            statement("The Prosecution presents the hellrats as evidence.")
            choice("Select an option") {
                option("Dave summoned them to do his evil bidding.") {
                    player<Neutral>("Dave admitted to summoning the hellrats to do his bidding. He even confessed that he planned to take over the world with the demons he summoned. This time, the demons turned out to be harmless rats, but what if they're something bigger next time?")
                    CourtTrial.juryAgrees(this)
                }
                option("Aren't they cute?") {
                    player<Happy>("Look how cute they are! Look at their iddy-bitty red ears! Aww, how you doing there silly-face? You want some milky?")
                    CourtTrial.juryDisagrees(this)
                }
                option("They're just an infestation.") {
                    player<Neutral>("They're nothing more than an infestation. Once Dave cleans out his basement, they'll go away.")
                    CourtTrial.juryUnsure(this)
                }
            }
            return
        }
        choice("Select an option") {
            option("Dave summoned them to do his evil bidding.") {
                player<Neutral>("Sure, Dave admitted to summoning the rats. But we've all dabbled with summoning, right? I'm pretty sure you can summon evil turnips, but does that make you evil?")
                CourtTrial.juryUnsure(this)
            }
            option("Aren't they cute?") {
                player<Happy>("Look how cute they are! Look at their iddy-bitty red ears! Aww, how you doing there silly catface? You want some milky?")
                CourtTrial.juryDisagrees(this)
            }
            option("They're just an infestation.") {
                player<Neutral>("Dave is as responsible for the hellrats as a homeowner is for the cockroaches under their floorboards. They are an infestation, and have nothing to do with summoning, demons or bringing evil into this world.")
                CourtTrial.juryAgrees(this)
            }
        }
    }

    private suspend fun Player.basement() {
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: The BASEMENT OF DOOM.")
        if (CourtCases.prosecuting(this)) {
            statement("The Prosecution presents the BASEMENT OF DOOM as evidence.")
            choice("Select an option") {
                option("It's creepy, but no DOOM was found.") {
                    player<Neutral>("Dave's basement is reportedly quite creepy-looking. It has strange machines, pipes and hellrats. That being said, no DOOM was found on the premises, unless you count the words 'DOOM' written over and over again in crayon on the walls.")
                    CourtTrial.juryDisagrees(this)
                }
                option("He lives in his mum's basement.") {
                    player<Neutral>("Dave lives in his mum's basement. Evil doesn't want to be found, so it often hides in the most unconventional of places. Who would look for a summoner of demons in a housewife's basement?")
                    CourtTrial.juryUnsure(this)
                }
                option("Dave's den of iniquity.") {
                    player<Neutral>("The BASEMENT OF DOOM is a den of iniquity, where evil lurks around every corner. Dave practices dark magic down there, and tries to conjure the hosts of hell to do his bidding. You wouldn't want to live within a demon-arm's length of it.")
                    CourtTrial.juryAgrees(this)
                }
            }
            return
        }
        choice("Select an option") {
            option("It's creepy, but no DOOM was found.") {
                player<Neutral>("So, the basement looks a bit creepy. What basement doesn't? Yeah, yeah, it's filled with demon hellrats, strange machinery and it's called the BASEMENT OF DOOM, but really it's all good, honest fun.")
                CourtTrial.juryDisagrees(this)
            }
            option("He lives in his mum's basement.") {
                player<Neutral>("Dave lives in his mum's basement. It's a bit sad, but not uncommon. Naming it the BASEMENT OF DOOM is an attempt, by Dave, to distance himself from the society that misunderstands him. There is nothing evil or illicit about giving your home a name that puts people off from visiting.")
                CourtTrial.juryAgrees(this)
            }
            option("It's a musty old basement.") {
                player<Neutral>("Dave lives in his mum's musty old basement, hiding from the awkward social interactions of the world above him.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.evilStew() {
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #3: Evil Stew.")
        if (CourtCases.prosecuting(this)) {
            statement("The Prosecution presents Evil Stew as evidence.")
            choice("Select an option") {
                option("The stew was created to help stop the Culinaromancer.") {
                    player<Neutral>("The stew was made as part of an effort to defeat the Culinaromancer. Dave's assistance was crucial in his defeat. Wait, am I prosecuting or defending this case? I've forgotten.")
                    CourtTrial.juryDisagrees(this)
                }
                option("It's tasty, tasty, very very tasty.") {
                    player<Happy>("It's really tasty stew. Have you tried it? Because you should. Deeeeelish.")
                    CourtTrial.juryUnsure(this)
                }
                option("Calling it Evil Stew could give it unknown powers.") {
                    player<Neutral>("Aris claims that there is power in names and, since Dave calls this EVIL Stew, it's possible that he's creating something both tasty and fizzing with dark magic.")
                    CourtTrial.juryAgrees(this)
                }
            }
            return
        }
        choice("Select an option") {
            option("The stew was created to help stop the Culinaromancer.") {
                player<Neutral>("The stew was made as part of an effort to defeat the Culinaromancer. The twist in this tale is that Evil Dave may in fact be GOOD.")
                CourtTrial.juryAgrees(this)
            }
            option("It's tasty, tasty, very very tasty.") {
                player<Happy>("Have you actually tried this stew? It's amazing! If you all contact me after the hearing, I can give you an information pack detailing how you can make it at home.")
                CourtTrial.juryUnsure(this)
            }
            option("Calling it Evil Stew could give it unknown powers.") {
                player<Neutral>("Aris claims that there is power in names and, since Dave calls this EVIL stew, it's possible he's creating something particularly powerful. It could just mean it's so evil it's good - something like that.")
                CourtTrial.juryDisagrees(this)
            }
        }
    }

    private suspend fun Player.fluffyPants() {
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #4: Fluffy pants.")
        if (CourtCases.prosecuting(this)) {
            statement("The Prosecution presents fluffy pants as evidence.")
            choice("Select an option") {
                option("Dave's fluffy pants show a softer side to him.") {
                    player<Neutral>("Dave's wearing of fluffy pants shows a softer side of his character, but it's certainly not normal. I don't wear fluffy pants...not on Fridays, anyway.")
                    CourtTrial.juryUnsure(this)
                }
                option("Dave's fluffy pants are just another aspect of his degenerative lifestyle.") {
                    player<Neutral>("Dave's fluffy pants are just another aspect of his degenerative lifestyle. He admitted to wearing fluffy pants on Fridays to prepare himself for truly evil weekends. This kind of sick person could live next door to you!")
                    CourtTrial.juryAgrees(this)
                }
                option("Fluffy Pants Friday is a new national holiday!") {
                    fluffyFriday()
                }
            }
            return
        }
        choice("Select an option") {
            option("Dave's fluffy pants show a softer side to him.") {
                player<Neutral>("Dave's fluffy pants shows a softer side. A backside! Anyway, I think we can all agree that no villain in history has had a taste for fleecy underwear.")
                CourtTrial.juryUnsure(this)
            }
            option("A man who wears fluffy pants can't take over the world.") {
                player<Neutral>("Dave's fluffy pants are just another aspect of his misunderstood lifestyle. He goes to great lengths to make excuses for wearing fluffy pants. Does this sound like the inner workings of a mind that could take over the world? I think not.")
                CourtTrial.juryAgrees(this)
            }
            option("Fluffy Pants Friday is a new national holiday!") {
                fluffyFriday()
            }
        }
    }

    private suspend fun Player.fluffyFriday() {
        player<Happy>("Now, don't shoot the idea down immediately, but how about making Fluffy Pants Friday a new national holiday? What better way to inspire world peace than enjoying the fluffyness of pants on a Friday? How can you war when your mid-section is in complete comfort?")
        CourtTrial.juryDisagrees(this)
    }

    private fun Player.incriminated(): Boolean {
        val needed = if (CourtCases.prosecuting(this)) EVIL or HELLRATS or PANTS else EVIL or HELLRATS
        return get("court_asked", 0) and needed == needed
    }

    /** Takes back whatever the jury made of Evil Dave; the witness still counts as heard. */
    private suspend fun Player.strike() {
        val bit = 1 shl get("court_topic", 0)
        val agreed = get("court_topics_agreed", 0)
        if (agreed and bit != 0) {
            set("court_topics_agreed", agreed and bit.inv())
            set("court_jury_agreed", get("court_jury_agreed", 0) - 1)
        } else {
            set("court_jury_disagreed", get("court_jury_disagreed", 0) - 1)
        }
        npc<Neutral>("court_judge", "It has become apparent that this witness is a liability to himself and his case. All testimony by this witness is to be stricken from the record and the Jury is to disregard it.")
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("But that's not fair: he confessed!")
            npc<Neutral>("court_judge", "Well, you'll have to prove his guilt by other means. I'm sure that, if he is guilty, there is enough physical evidence and witness testimonies to back it up.")
        } else {
            player<Happy>("Thank Guthix. I should never have had him testify.")
            npc<Neutral>("court_judge", "I would recommend following other leads to prove his innocence.")
        }
    }

    private suspend fun Player.dave() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("Evil.") {
                        set("court_asked", get("court_asked", 0) or EVIL)
                        player<Quiz>("Did you or did you not confess to being evil?")
                        npc<Neutral>("evil_dave_edgeville_dungeon", "I did more than just confess: I explained, at length, how I became so evil, like all good villains should.")
                        player<Quiz>("And you refer to yourself as 'Evil' Dave?")
                        npc<Neutral>("evil_dave_edgeville_dungeon", "Refer to myself? It is my name! I am EVIL DAVE, TAUNTER OF THE GOOD, EATER OF STEW, and SON OF DORIS.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Hellrats.") {
                        set("court_asked", get("court_asked", 0) or HELLRATS)
                        player<Quiz>("Why is your basement filled with hellrats?")
                        npc<Neutral>("evil_dave_edgeville_dungeon", "My BASEMENT OF DOOM is where I perform TOTALLY EVIL MAGICKS to summon DEMONS to do my bidding.")
                        player<Quiz>("And what do you plan to do with these demons?")
                        npc<Happy>("evil_dave_edgeville_dungeon", "First, clean my room. Second, TAKE OVER THE WORLD!")
                        player<Neutral>("Is that so? That is clearly a very evil plan.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Fluffy pants.") {
                        set("court_asked", get("court_asked", 0) or PANTS)
                        player<Quiz>("Why were fluffy pants found in your basement?")
                        npc<Neutral>("evil_dave_edgeville_dungeon", "I knew you would bring these up again. I have a better answer this time: you are referring to my PANTS OF EVIL GENIUS. I wear them on Fridays to prepare for WEEKENDS OF SPLEENMELTING MISCHIEVOUSNESS. They are magical and help me brainstorm evil tasks for the coming week.")
                        player<Quiz>("Why are you suddenly admitting these pants are yours?")
                        npc<Neutral>("evil_dave_edgeville_dungeon", "Because I realised I didn't need to be ashamed. These pants are undeniably EVIL.")
                        player<Quiz>("And are your other pants evil?")
                        npc<Neutral>("evil_dave_edgeville_dungeon", "On Fridays my fluffy pants are simply EVIL. On other days, my pants are EVIL to the power of INFINITY!")
                        player<Quiz>("But you admit that the rest of the week - the majority of the week - your pants are evil?")
                        npc<Happy>("evil_dave_edgeville_dungeon", "By Zammy, you better believe it! I've given them different names for each day. Right now, I'm wearing THREATENING THURSDAY pants.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("That's all, for now.") {
                        player<Neutral>("That's all, for now.")
                        asking = false
                    }
                }
            } else {
                choice("Ask about:") {
                    option("Evil.") {
                        set("court_asked", get("court_asked", 0) or EVIL)
                        player<Neutral>("You didn't really confess to being evil. You must have just misunderstood the question.")
                        npc<Neutral>("evil_dave_edgeville_dungeon", "No, no. I'm totally EVIL. Small creatures - those that are smaller than an average-sized dog - cower at my presence and insects FEAR me.")
                        player<Quiz>("Dave did you really just confess in front of the whole court?")
                        npc<Happy>("evil_dave_edgeville_dungeon", "I confess! I confess, I confess, I confess! Otherwise, I would be lying and lying is BAD. So, I admit openly that I am FIENDISHLY EVIL.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("Hellrats.") {
                        set("court_asked", get("court_asked", 0) or HELLRATS)
                        player<Quiz>("Why is your basement filled with hellrats?")
                        npc<Neutral>("evil_dave_edgeville_dungeon", "My BASEMENT OF DOOM is where I perform TOTALLY EVIL MAGICKS to summon DEMONS to do my bidding.")
                        player<Neutral>("You mean you summoned them to be your friends because you're lonely.")
                        npc<Neutral>("evil_dave_edgeville_dungeon", "EVIL OVERLORDS don't get lonely. They just get even!")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("Fluffy pants.") {
                        set("court_asked", get("court_asked", 0) or PANTS)
                        player<Quiz>("Why were fluffy pants found in your basement?")
                        npc<Neutral>("evil_dave_edgeville_dungeon", "I knew you would bring these up again. I have a better answer this time; you are referring to my PANTS OF EVIL GENIUS. I wear them on Fridays to prepare for WEEKENDS OF SPLEENMELTING MISCHIEVOUSNESS. They are magical and help me brainstorm evil tasks for the coming week.")
                        player<Quiz>("Why are you suddenly admitting these pants are yours?")
                        npc<Neutral>("evil_dave_edgeville_dungeon", "Because I realised I didn't need to be ashamed. These pants are undeniably EVIL.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("That's all, for now.") {
                        player<Neutral>("That's all, for now. Thank you.")
                        asking = false
                    }
                }
            }
            if (incriminated()) {
                strike()
                asking = false
            }
        }
    }

    private suspend fun Player.doris() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("Dave's childhood.") {
                        player<Quiz>("What was Dave like as a kid?")
                        dorisChildhood()
                        player<Neutral>("Clearly, Dave has been corrupted since childhood. It's unfortunate that no action has been taken until now to curb his evil ways.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Opinion of Dave.") {
                        player<Quiz>("What's your opinion of Dave and his evil ways?")
                        npc<Neutral>("doris_edgeville", "Oh, his ways aren't evil. You need to get to know him. Come over and have tea with us sometime; I could make chicken hotpot.")
                        player<Neutral>("A mother's hotpot can't save a criminal from their misdeeds.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("Fluffy pants.") {
                        player<Quiz>("Why were fluffy pants found in Dave's basement?")
                        dorisPants()
                        player<Neutral>("Not exactly normal behaviour. There must be something evil about it!")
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
                option("Dave's childhood.") {
                    player<Quiz>("What was Dave like as a kid?")
                    dorisChildhood()
                    player<Neutral>("Well...uh...it sounds like he's grown out of all that INSANOTOWER business. No tower, insane or otherwise, was found at the premises.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Opinion of Dave.") {
                    player<Quiz>("What's your opinion of Dave and his evil ways?")
                    npc<Neutral>("doris_edgeville", "Evil? Davey? Oh, no no no. Davey's about as evil as a suet dumpling.")
                    player<Neutral>("There you, Ladies and Gentlemen of the Jury: Evil Dave is equivalent to a dumpling.")
                    CourtTrial.juryUnsure(this)
                }
                option("Fluffy pants.") {
                    player<Quiz>("Why were fluffy pants found in Dave's basement?")
                    dorisPants()
                    player<Neutral>("That shows a softer side to Dave: his backside! There's nothing even remotely evil about fluffy pants.")
                    CourtTrial.juryAgrees(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.dorisChildhood() {
        npc<Neutral>("doris_edgeville", "Oh, my Davey's special; everyone in Edgeville knows that. I remember Christmas, when he'd write letters to Santa, asking if he could become a monster and live in Edgeville Dungeon. Oh yes! There was that summer when he built a treehouse. It wasn't a treehouse as we'd imagine in it, of course: it was his INSANOTOWER. *sigh* I hoped he'd have grown out of it by now, but it keeps him happy.")
    }

    private suspend fun Player.dorisPants() {
        npc<Happy>("doris_edgeville", "Oh, Dave likes to celebrate Fridays by wearing his fluffy pants. He likes the feel of the fabric; the ping of the elastic on his skin. Little Davey loves his creature comforts.")
    }

    private suspend fun Player.aris() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("Culinaromancer.") {
                        player<Quiz>("Can you tell me about Dave's role in defeating the Culinaromancer?")
                        npc<Neutral>("court_aris", "Well, young one, Evil Dave didn't play a pivotal role, but he helped us to make Evil Stew.")
                        player<Quiz>("Why was he involved in the first place?")
                        npc<Neutral>("court_aris", "As the ancient rites state, the gathering requires an evil wizard. We invited Evil Dave because he proclaims himself to be evil but is, in fact, quite harmless.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("Evil Stew.") {
                        arisStew()
                        player<Neutral>("Only one kind of magic can come from 'Evil' Stew, and that's dark magic! Yet more proof that Dave is in fact evil!")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Opinion of Dave.") {
                        arisOpinion()
                    }
                    option("That's all, for now.") {
                        player<Neutral>("That's all, for now. Thank you.")
                        asking = false
                    }
                }
                continue
            }
            choice("Ask about:") {
                option("Culinaromancer.") {
                    player<Quiz>("Can you tell me about Dave's role in defeating the Culinaromancer?")
                    npc<Neutral>("court_aris", "Well, as you know, Evil Dave's role in the whole debacle was pretty small. He helped though, and taught us how to make Evil Stew.")
                    player<Quiz>("Why was he involved in the first place?")
                    npc<Neutral>("court_aris", "Ancient rites dictate that the gathering requires an evil wizard. We invited Evil Dave because he proclaimed himself to be evil but was, in fact, quite harmless.")
                    player<Neutral>("Not only did he help defeat a fearful foe, but a fortuneteller of great renown thinks he's harmless!")
                    CourtTrial.juryAgrees(this)
                }
                option("Evil Stew.") {
                    arisStew()
                    player<Quiz>("That's hardly likely, is it? Don't you think he calls it 'EVIL' because he finds it really tasty?")
                    npc<Neutral>("court_aris", "In my experience, evil can come from any direction. Even from basements.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Opinion of Dave.") {
                    arisOpinion()
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.arisStew() {
        player<Quiz>("Why is it called Evil Stew? What's evil about it?")
        npc<Neutral>("court_aris", "Evil Dave has a habit of naming everything 'EVIL' this, or 'EVIL' that. You never know, I suppose: there is a great deal of magic in names, and Dave may know something we do not.")
    }

    private suspend fun Player.arisOpinion() {
        player<Quiz>("What's your opinion of Evil Dave?")
        npc<Neutral>("court_aris", "I don't know, his future is clouded. He could go either way, really.")
        CourtTrial.juryUnsure(this)
    }

    private suspend fun Player.oziach() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("Evil acts.") {
                        player<Quiz>("What can you tell me about the alleged acts of 'evil' that Dave may or may not have committed?")
                        npc<Neutral>("oziach", "There's no denying that Dave has tried to summon demons from his basement. That's why those pesky hellrats are about. He was also part of a plot to summon the demon Agrith Naar. His involvement was pretty half-hearted, and the plot was foiled; he didn't really do any harm to anyone.")
                        player<Neutral>("He did no harm, but he had every intention. Our justice system doesn't make exceptions if a criminal is incompetent. A criminal is a criminal.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Opinion of Dave.") {
                        player<Quiz>("What's your opinion of Dave?")
                        npc<Neutral>("oziach", "Evil Dave is a great kid. We chat and come up with wacky conspiracy theories about giant black knights and dragon dragons. On occasion, he's even helped me with some house repairs.")
                        player<Quiz>("But, you do think he's evil?")
                        npc<Neutral>("oziach", "Not at all. He likes calling himself that, but I don't think he actually is.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("Relatives.") {
                        player<Quiz>("Has Dave got any relatives or friends, besides yourself, that may have influenced him?")
                        npc<Neutral>("oziach", "He's got an Uncle Nigel, although I've never met him. Dave might just have made him up, as he's had imaginary friends before.")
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
                option("Evil acts.") {
                    player<Quiz>("What can you tell me about alleged acts of 'evil' that Dave may or may not have committed?")
                    npc<Neutral>("oziach", "What you have to understand is that Dave was never close to summoning demons in his basement. That's why those pesky hellrats are all around. Although he was part of a plot to summon the demon Agrith Naar, he was some way from being successful. He never means to harm anyone and I can't recall a time when he has.")
                    player<Neutral>("Still, that can't be good for my case.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Opinion of Dave.") {
                    player<Quiz>("What's your opinion of Dave?")
                    npc<Neutral>("oziach", "There's no doubting that he is a good kid. I chat to him about my adventures sometimes and we joke about harmless stuff, conspiracy theories and the like. On occasion he's even helped me with some house repairs. The EVIL thing is just a phase.")
                    player<Quiz>("So, you don't think Dave is evil?")
                    npc<Neutral>("oziach", "No, I don't. It's just something he likes to call himself.")
                    CourtTrial.juryAgrees(this)
                }
                option("Relatives.") {
                    player<Quiz>("Has Dave got any relatives or friends, besides yourself, that may have influenced him?")
                    npc<Neutral>("oziach", "He's got an Uncle Nigel, who wants Dave to follow him into his line of work. That's what Dave tells me, anyway; he has had imaginary friends before.")
                    CourtTrial.juryUnsure(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.officer() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("The arrest.") {
                        player<Quiz>("Can you tell me about the arrest?")
                        npc<Neutral>("court_arresting_officer", "Sure. It was the easiest arrest we ever made. We entered Evil Dave's BASEMENT OF DOOM-")
                        player<Quiz>("He lives in a basement of doom?")
                        npc<Neutral>("court_arresting_officer", "No, it's a BASEMENT OF DOOM. It was quite creepy- looking. There were all these weird pipes and machines, and hellrats running about them.")
                        player<Quiz>("What happened next?")
                        npc<Neutral>("court_arresting_officer", "He went a bit hyperactive and requested that we put him in handcuffs, so that he could look SUITABLY DEMONIC as we walked him out. Those were his words, not mine.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Confession.") {
                        player<Quiz>("So, Dave admitted that he was evil?")
                        npc<Neutral>("court_arresting_officer", "EVIL. He wanted to make it clear that there is a difference. He also made sure we wrote it down correctly, that he was UTTERLY EVIL and CONNIVING. Also, he wanted me to make it state in my testimony that he lives in a BASEMENT OF DOOM and regularly summons SHUDDERINGLY EVIL demons to do his bidding.")
                        player<Neutral>("The Defendant is evil - sorry, EVIL - and has no intention of turning from his nefarious path!")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Opinion of Dave.") {
                        officerOpinion()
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
                option("The arrest.") {
                    player<Quiz>("Can you tell me about the arrest?")
                    npc<Neutral>("court_arresting_officer", "Sure. It was the easiest arrest we ever made. We entered Evil Dave's BASEMENT OF DOOM-")
                    player<Quiz>("Oh dear. Did you just say basement of doom?")
                    npc<Neutral>("court_arresting_officer", "No, BASEMENT OF DOOM. It was quite creepy-looking. There were all these weird pipes and machines, and hellrats running about them.")
                    player<Quiz>("What happened next?")
                    npc<Neutral>("court_arresting_officer", "He went a bit hyperactive and requested that we put him in handcuffs, so that he could look SUITABLY DEMONIC as we walked him out. Those were his words, not mine.")
                    player<Quiz>("Could it be that he just likes the feel of handcuffs?")
                    npc<Neutral>("court_arresting_officer", "Uh, I don't think so. The boy loves the idea of being arrested.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Confession.") {
                    player<Quiz>("So, Dave admitted that he was evil?")
                    npc<Neutral>("court_arresting_officer", "EVIL. He wanted to make it clear that there is a difference. He also made sure we wrote it down correctly, that he was UTTERLY EVIL and CONNIVING. Finally, he wanted me to make it state in my testimony that he lives in a BASEMENT OF DOOM and regularly summons SHUDDERINGLY EVIL demons to do his bidding.")
                    player<Neutral>("Oh my. That's not going to be good for my case.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Opinion of Dave.") {
                    officerOpinion()
                    CourtTrial.juryAgrees(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.officerOpinion() {
        player<Quiz>("What is your opinion of Dave?")
        npc<Neutral>("court_arresting_officer", "I really like the bloke. Sure, it's irritating the way he sticks EVIL in front of everything and shouts all the time, but he has a knack for a very tasty stew.")
        player<Quiz>("Would you say he's a threat to others?")
        npc<Neutral>("court_arresting_officer", "Oh heck, no. He's barely a threat to himself. It's a shame he's so eager to be convicted, otherwise I would have just thrown him back out onto the streets.")
    }

    override suspend fun Player.summary(verdict: Verdict) {
        // Evil Dave's outburst after the verdict isn't played: the framework pronounces it after the summary.
        if (CourtCases.prosecuting(this)) {
            if (verdict == Verdict.Won) {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is evil, has confessed to being evil, and plans to do evil things. The men and women of Edgeville have seen enough misery and destruction, so we must act pre-emptively now. Today, he lives in a dingy basement and summons irritating pests. Tomorrow, he could well be summoning a large demon to plunder your home.")
            } else {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is evil, has confessed to being evil, and plans to do evil things. The men and women of Edgeville have seen enough misery and destruction, so we must act pre-emptively now. Today, he is a small-scale dark wizard. Tomorrow, he's riding on top of dragons, shooting lightning bolts out of his eyes and turning your first-born children inside-out.")
            }
            npc<Neutral>("court_judge", "Very well. Now, the Defence may present their case.")
            return
        }
        if (verdict == Verdict.Won) {
            player<Neutral>("Ladies and Gentlemen of the Jury, just as a child wishes to be seen as an adult, and an ugly duckling wishes itself to be pretty, Evil Dave wishes to be evil, but is not. Any number of facts have proven this to be correct. The Prosecution's case rests on the confession of a misguided young man who believes that evil equates to red rats, fluffy pants and strong-flavoured stew. Dave's evilness just manifests itself in his vocabulary. He doesn't want to do evil, he just likes thinking he is evil.")
        } else {
            player<Neutral>("Ladies and Gentlemen of the Jury, I ask you to look at the definition of 'Evil' in the dictionary: 'a small beetle with a long snout; pests of crops or foodstuffs'. Oh, wait, that's a weevil... Dave's evilness just manifests itself in his vocabulary. He doesn't want to do evil, he just likes thinking he is evil.")
        }
        npc<Neutral>("court_judge", "I believe we've heard enough.")
    }

    override suspend fun Player.aftermath(verdict: Verdict) {
        val line = when {
            !CourtCases.prosecuting(this) -> if (verdict == Verdict.Won) "NO! I want to appeal! I AM TERRIFYINGLY EVIL!" else "Alright! I'm TOTALLY EVIL!"
            verdict == Verdict.Won -> "Alright! I'm TOTALLY EVIL."
            else -> "How could they not see how TOTALLY EVIL I am?"
        }
        npc<Neutral>("evil_dave_edgeville_dungeon", line)
    }

    override suspend fun Player.opposition() {
        if (CourtCases.prosecuting(this)) {
            defence()
            return
        }
        npc<Neutral>("court_prosecutor", "Members of the Jury, I am going to present you with evidence that decisively proves Evil Dave is in fact evil and a menace to society. First, I present the hellrats. Dave has admitted to summoning these hellrats to do his bidding. He has even confessed that he was trying to take over the world with an army of demons.")
        statement("The Prosecution presents the hellrats as evidence.")
        npc<Neutral>("court_prosecutor", "Second, the BASEMENT OF DOOM. The BASEMENT OF DOOM is a place of horrors, where evil lurks around every corner. Dave practices dark magic down there, and attempts to conjure the hosts of hell to do his bidding. Not a place you'd want to live next-door to.")
        statement("The Prosecution presents the BASEMENT OF DOOM as evidence.")
        npc<Neutral>("court_prosecutor", "Finally, the Evil Stew. Aris claims that there is power in names and, since Dave calls this EVIL stew, it's more than likely that he's creating something saturated with dark magic.")
        statement("The Prosecution presents Evil Stew as evidence.")
        npc<Neutral>("court_prosecutor", "The Prosecution calls Dave's Mum.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_prosecutor", "What was Dave like as a child?")
        npc<Neutral>("doris_edgeville", "Oh, Davey's always been a little...different. Growing up so close to the Wilderness has made my little dearie unusual - in a good way of course. When he was little, he wanted to go into Edgeville Dungeon. You know how kids are, always wanting to be dungeoneers. Thing is, he didn't want to be a hero, he wanted to be a monster!")
        npc<Neutral>("court_prosecutor", "Clearly, Evil Dave has been corrupted from childhood. It's unfortunate that no action was taken until now to curb his evil ways.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_prosecutor", "The Prosecution calls the arresting officer.")
        CourtTrial.stand(this, 5)
        npc<Quiz>("court_prosecutor", "So, Dave admitted that he was evil?")
        npc<Neutral>("court_arresting_officer", "He certainly did. He stated very clearly, and made sure we wrote it down correctly, that he was UTTERLY EVIL and CONNIVING. Also, he wanted me to make it clear in my testimony that he lives in a BASEMENT OF DOOM and regularly summons SHUDDERINGLY EVIL demons to do his bidding.")
        npc<Neutral>("court_prosecutor", "Well, I think that's pretty clear-cut. A complete confession from the Defendant!")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_prosecutor", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is intent on doing evil deeds and should be put behind bars.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_prosecutor", "By some miracle, no one has been hurt yet, but we can all agree that it is a matter of time before the screaming, running and rivers of blood start. I shudder to think of what will happen to Edgeville when he finally summons his demon army.")
    }

    private suspend fun Player.defence() {
        npc<Neutral>("court_defender", "Members of the Jury, I am going to present you with evidence that, rather than being evil, Dave is simply misunderstood and misguided. Jury members, please refer to Prosecution Evidence #1: the hellrats. Dave didn't summon these rats! They're just an infestation from his messy housekeeping. They look odd because he lives so close to the Wilderness, where magic corrupts even the most normal things.")
        npc<Neutral>("court_defender", "Jury members, please refer to Prosecution Evidence #2: the BASEMENT OF DOOM. Rather than a hellish dungeon, Dave lives in his mum's basement; it's a bit sad, but not uncommon. Naming it the BASEMENT OF DOOM is an attempt, by Dave, to distance himself from the society that misunderstands him. There is nothing evil or illicit about giving your home a name that puts people off from visiting.")
        npc<Neutral>("court_defender", "Jury members, please refer to Prosecution Evidence #3: the Evil Stew. The stew was made in an effort to defeat the Culinaromancer. Dave's assistance was crucial in the Culinaromancer's defeat, clearly demonstrating that Evil Dave is in fact GOOD.")
        npc<Neutral>("court_defender", "Jury members, please refer to Prosecution Evidence #4: Fluffy pants. Dave's fluffy pants are emblematic of his lifestyle: underneath it all - the stew, the demons, the basement - Dave desires comfort and happiness. To achieve that happiness, he pushes people away with a thin veil of evilness. A man who wears frilly underwear is not a threat, people. The Defence calls Aris.")
        CourtTrial.stand(this, 3)
        npc<Quiz>("court_defender", "Can you tell me about Dave's part in defeating the Culinaromancer?")
        npc<Neutral>("court_aris", "Well, young one, Evil Dave did not play a huge role, but he did assist in the making of Evil Stew. It certainly helped.")
        npc<Quiz>("court_defender", "Why was he involved in the first place?")
        npc<Neutral>("court_aris", "The gathering of a council required, by ancient law, an evil wizard. We invited Evil Dave because he proclaimed himself evil, but was, in fact, quite harmless.")
        npc<Neutral>("court_defender", "So, not only did he help defeat a fearful foe, but a fortuneteller of great renown thinks he's harmless.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_defender", "The Defence calls Dave's mum.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_defender", "Why were fluffy pants found in Dave's basement?")
        npc<Neutral>("doris_edgeville", "Oh, Dave likes to celebrate Fluffy Pants Fridays. It's the feel of the fabric. You can tell that he worries about people finding out, so he doesn't wear them all the time. Oh, poor Davey: he must hate that his dirty laundry is being aired in public!")
        npc<Neutral>("court_defender", "That shows a softer side of Dave. There's nothing evil about fluffy pants.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_defender", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regards to these charges.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_defender", "Evil Dave has delusions of evilness. He may think he is evil, and he may talk like he is EVIL, but underneath is a good- natured boy in fluffy pants. Dave is far from harmful, and has even proven to be helpful in the past.")
    }

    companion object {
        private const val CASE = 9
        private const val EVIL = 1
        private const val HELLRATS = 2
        private const val PANTS = 4
    }
}

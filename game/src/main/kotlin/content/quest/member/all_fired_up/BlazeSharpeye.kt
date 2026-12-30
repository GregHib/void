package content.quest.member.all_fired_up

import content.activity.beacon_network.BeaconKeepers.Companion.beaconKeeper
import content.entity.player.dialogue.Amazed
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.EvilLaugh
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.quest.quest
import content.quest.refreshQuestJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has

/**
 * https://runescape.wiki/w/Transcript:All_Fired_Up
 * https://runescape.wiki/w/Transcript:Blaze_Sharpeye
 */
class BlazeSharpeye : Script {

    init {
        npcOperate("Talk-to", "blaze_sharpeye_paterdomus_temple_2") {
            when (quest("all_fired_up")) {
                "unstarted" -> topSecret()
                "started" -> explainBeacons()
                "first_beacon" -> firstBeaconUnlit()
                "first_beacon_lit" -> firstBeaconLit()
                "second_beacon" -> secondBeaconUnlit()
                "second_beacon_lit" -> fireDyingDown()
                "restoke_beacon" -> stillDyingDown()
                "beacon_restoked" -> blazingAway()
                "report_back" -> {
                    player<Happy>("Hi there. How are things going?")
                    npc<Happy>("Pretty spectacular, thanks.")
                    whatNow()
                }
            }
        }

        npcOperate("Talk-to", "blaze_sharpeye_paterdomus_temple_3") { (target) ->
            val introduced = get("beacon_blaze_introduction", false)
            if (!introduced) {
                introduction()
                set("beacon_blaze_introduction", true)
            }
            beaconKeeper(target, greet = introduced) {
                option<Neutral>("I have some other questions for you.") {
                    npc<Happy>("Fire at will!")
                    questions()
                }
            }
        }
    }

    private suspend fun Player.topSecret() {
        player<Quiz>("Hi there! Would you mind my asking what exactly it is you're doing... and what's that big contraption over there?")
        npc<Neutral>("Oh I'm afraid it's top secret, really hush-hush important stuff. I can't tell you what it's all about, but if I could...")
        npc<Happy>("I'd tell you all about this amazing new network of beacons we're creating to guard against the mounting threats in Morytania and the Wilderness. Oops, did I say that out loud?")
        player<Neutral>("Yes. Yes, you did.")
        if (has(Skill.Firemaking, 43)) {
            npc<Quiz>("You know, you look like you're pretty skilled with the old tinderbox yourself. Tell me, do you have a burning desire to set things alight?")
            player<Confused>("Uh...maybe?")
            npc<Happy>("Well then, 'maybe' you're the ${if (male) "man" else "woman"} for us!")
            player<Neutral>("Um, okay...")
            npc<Happy>("If you're ever looking for a job, why don't you have a chat with King Roald in Varrock. Tell 'im I sent you, and he might just sort you out with something.")
            player<Happy>("Thanks for that; I'll keep it in mind.")
            return
        }
        npc<Neutral>("Well, pretend you heard nothing, eh? As a favour to your old friend Blaze. Meanwhile, if you meet anyone with a particular knack for Firemaking, would you send 'em my way? I could use a hand, hehe.")
        choice {
            option<Quiz>("Could I help?") {
                npc<Neutral>("Not until you have a bit more of the pyromanical look in your eye. Go rub some sticks together and get a bit more practice. If you still want to help after that, talk to King Roald.")
                statement("You need a Firemaking level of at least 43 to start All Fired Up.")
            }
            option<Neutral>("Okay, sure.")
        }
    }

    private suspend fun Player.explainBeacons() {
        player<Happy>("Hi there! King Roald sent me - he said you could use a bit of help testing out this network of beacons.")
        npc<Happy>("Indeed? This is excellent news! We desperately need someone to help us out!")
        player<Quiz>("So, what exactly is going on?")
        npc<Happy>("Well, King Roald has commissioned these lovely beacons to serve as an early warning system. We'll be able to see their huge, majestic flames from great distances.")
        npc<Neutral>("There are fourteen beacons in total, spanning the south and west borders of the Wilderness.")
        player<Quiz>("It sounds like you've already got everything figured out. How do I fit into this?")
        npc<Neutral>("Well, to test these beacons, we need someone to light a couple of them for us, so that we can determine whether or not they'll actually be visible.")
        player<Confused>("You mean, you went out and built these huge things without knowing that they'd work?")
        npc<Angry>("Don't interrupt. Now, yours truly has recruited some of the sharpest eyes this side of the River Salve to look after these beacons and to watch the horizon for signs of danger.")
        npc<Neutral>("In case of emergency, we've got a supply of logs and can start a fire faster than a cat can sneeze.")
        npc<Neutral>("As soon as we spot a threat from the Wilderness or the glow from another beacon, we can light our own beacons and send a warning right across Misthalin, faster than any courier could even run.")
        npc<Neutral>("We've agreed to use gnomish firelighters to colour the flames of our beacons' fires in an actual emergency, so it's safe to test the network with normal fires.")
        player<Quiz>("So, what do you want me to actually do?")
        npc<Neutral>("I need you to light a couple of beacons for me to make sure we can see the glow from the flames over the horizon.")
        npc<Neutral>("So! First of all, you need to know how to light a beacon.")
        npc<Neutral>("Our technique is super-secret, but quite effective. All you do is put twenty logs of the same type on a beacon and...")
        npc<EvilLaugh>("SET IT ON FIRE WITH A TINDERBOX!")
        player<Neutral>("You really enjoy your job, don't you?")
        set("all_fired_up", "first_beacon")
        refreshQuestJournal()
        npc<Happy>("Yes. Yes I do. Now, why don't you go over there and try lighting that beacon. Show us what you've got.")
        logQuestions()
    }

    private suspend fun Player.logQuestions() {
        choice {
            option("Does it matter what type of logs I use?") {
                whichLogs()
            }
            option<Neutral>("Okay.")
        }
    }

    private suspend fun Player.whichLogs() {
        player<Quiz>("Does it matter what type of log I use?")
        npc<Happy>("Good question! Once you become more experienced at tending the beacons, you'll find that higher-level logs burn for a longer time.")
        npc<Neutral>("However for the purpose of this training, it doesn't make any difference at all - you might as well use normal logs.")
    }

    private suspend fun Player.firstBeaconUnlit() {
        npc<Confused>("Hmm. You're talking to me, and yet, the beacon remains unlit. Odd...")
        choice {
            option<Sad>("I haven't got around to it yet.") {
                hurry()
            }
            option<Quiz>("Where is this beacon?") {
                npc<Angry>("Right in front of you, ${if (male) "man" else "woman"}! Can you not see that big structure right next to me?")
                player<Neutral>("Oh, *that* beacon!")
            }
            option<Quiz>("Could you remind me how to light the beacon?") {
                howToLight()
            }
        }
    }

    private suspend fun Player.hurry() {
        npc<Happy>("Well, hurry, $name. Let the fire of inspiration ignite your soul!")
        player<Neutral>("Uh, right. Will do.")
    }

    private suspend fun Player.howToLight() {
        npc<Neutral>("But of course. All you need to do is load up the beacon with twenty logs. It doesn't matter which you use, any standard log will do.")
        npc<Happy>("Then comes the best part - you take your tinderbox and...and..and...")
        player<Quiz>("And?")
        npc<EvilLaugh>("...AND YOU SET IT ON FIRE! Mwahahahaha!")
        player<Neutral>("Okay, okay, already! Calm down.")
        npc<EvilLaugh>("FIRE!")
        player<Angry>("Yes, yes! I get the point.")
        whichLogs()
    }

    private suspend fun Player.firstBeaconLit() {
        npc<Happy>("Ah, I see you've managed to successfully light the beacon and have mastered our super-secret beacon lighting technique. Well done!")
        player<Neutral>("Well, it's not like it was all that complicated.")
        npc<Neutral>("Well, apparently, not for someone of your Firemaking caliber and expertise. Now that you've got the hang of things, we can get this show on the road.")
        npc<Neutral>("If you'd be so kind as to light the beacon to the west and report back to me, I can make sure I can clearly see its glow on the horizon.")
        player<Quiz>("Where can I find this beacon?")
        npc<Neutral>("It's near the limestone quarry, north-east of Varrock, west of the Rag and Bone Man's hovel.")
        set("all_fired_up", "second_beacon")
        refreshQuestJournal()
        npc<Happy>("My colleague, Squire Fyre, is tending that beacon. She'll help you out if you run into any trouble.")
        logQuestions()
    }

    private suspend fun Player.secondBeaconUnlit() {
        npc<Quiz>("You're back, but I don't see a beacon blazing on the horizon! Did you light it?")
        player<Sad>("Um, not exactly.")
        choice {
            option<Sad>("I haven't got around to it yet.") {
                hurry()
            }
            option<Quiz>("Where is this second beacon?") {
                npc<Neutral>("It's just west of here, on the mountain near the Rag and Bone Man's encampment.")
                player<Happy>("Thanks!")
            }
            option<Quiz>("Could you remind me how to light the beacon?") {
                howToLight()
            }
        }
    }

    private suspend fun Player.fireDyingDown() {
        npc<Happy>("Ah, $name, you're back! Great news - I can see you've managed to light the beacon over yonder. Many thanks!")
        player<Quiz>("Can you really see it from this far away?")
        npc<Happy>("Absolutely! I can see a warm, delicious glow on the horizon. If you have sharp eyes and know what to look for, it's trivial.")
        npc<Sad>("This beacon, however, is struggling at the moment. Do you see how the fire has died down?")
        player<Neutral>("Hmm, yes. The fire is a bit smaller and the logs look rather charred.")
        set("all_fired_up", "restoke_beacon")
        refreshQuestJournal()
        npc<Neutral>("If a beacon fire starts to die down, you can restore it to its blazing glory by adding five logs.")
        npc<Happy>("You wouldn't mind topping this one up for me, would you? Oh, how I would love to see things burn!")
        choice {
            option<Neutral>("Oh, alright, then.") {
                moreFire()
            }
            option<Quiz>("Don't you have logs of your own you can use?") {
                npc<Sad>("Sadly, I need to keep these reserved for emergency use.")
                choice {
                    option<Neutral>("Oh, alright, then.") {
                        moreFire()
                    }
                    option<Sad>("Sorry, maybe later.")
                }
            }
        }
    }

    private suspend fun Player.moreFire() {
        npc<EvilLaugh>("More FIRE for ME!")
        player<Neutral>("Backing away now...")
    }

    private suspend fun Player.stillDyingDown() {
        npc<Confused>("You're talking to me, and yet, that beacon is still dying down! What gives?")
        choice {
            option<Sad>("I haven't got around to it yet.") {
                hurry()
            }
            option<Quiz>("Could you remind me how to tend a beacon?") {
                npc<Neutral>("Of course! You can restore a beacon's fire to its full, blazing glory by adding five logs. You can use any type of standard log, but you must use five logs of the same type.")
                whichLogs()
            }
        }
    }

    private suspend fun Player.blazingAway() {
        player<Happy>("I've added some logs to the beacon; it's now blazing away.")
        npc<Amazed>("Beautiful...mesmerising...")
        player<Quiz>("Uh..Blaze?")
        set("all_fired_up", "report_back")
        refreshQuestJournal()
        npc<Happy>("Ah, yes, it's you again. Brilliant work; an incandescent effort.")
        whatNow()
    }

    private suspend fun Player.whatNow() {
        player<Quiz>("So, what now?")
        npc<Neutral>("We're all pretty pleased with the results of the trial run and are gearing up for the more serious testing. There's a lot at stake, so we'll need to test out the entire network as soon as possible.")
        choice {
            option<Quiz>("When's all this to take place?") {
                npc<Neutral>("Imminently, I'm sure - we're just waiting for the word from King Roald. Speaking of which, have you reported back to him about the progress we've made?")
                player<Sad>("Not yet, I'm afraid.")
                npc<Angry>("Well, what are you waiting for? This is a serious matter! I'm sure King Roald is on the edge of his throne, waiting for the news.")
                player<Neutral>("I'll get right on that.")
            }
            option<Quiz>("More serious testing?") {
                npc<Happy>("But, of course! We now know that the beacons can be clearly seen from afar, but we still need to test the entire network to see if it works.")
                player<Quiz>("What does that involve?")
                npc<Neutral>("Well, it's quite simple. We'll need someone who's motivated, capable and quick-thinking to light each of the fourteen beacons.")
                npc<Neutral>("Only when we've seen all fourteen beacons burning simultaneously will we know that we've succeeded.")
                player<Neutral>("That sounds like quite a challenge!")
                npc<Happy>("Oh, it is! Many of the other beacons are harder to light than these, and some are in some rather dangerous locations.")
                npc<Happy>("The rewards, however, are great. King Roald is prepared to give generously in return for help and, of course, the most amazing award is...")
                player<Quiz>("Yes?")
                npc<EvilLaugh>("YOU GET TO SET MORE FIRES!")
                player<Neutral>("Ah, but of course.")
                npc<Neutral>("What are you waiting for? Hurry back to King Roald and tell him that we've completed this first test of the beacon network! Then come back to me and we can talk about...")
                npc<EvilLaugh>("SETTING SOME MORE FIRES! For the safety and security of Misthalin and Asgarnia, of course - it's a noble and selfless cause.")
                player<Neutral>("Of course.")
            }
        }
    }

    private suspend fun Player.introduction() {
        npc<Happy>("Hello, $name! Back for more, are you?")
        player<Neutral>("Well, King Roald did say that you could use some help giving the entire beacon network some serious testing.")
        seriousTesting()
        npc<Neutral>("So, yes. Do you have any burning questions for me?")
    }

    private suspend fun Player.seriousTesting() {
        npc<Happy>("Could we ever! There are fourteen beacons in all, spanning the south and west borders of the Wilderness. What we really need is for someone to try to keep alight as many beacons as possible, all at the same time.")
        warnings()
    }

    private suspend fun Player.warnings() {
        npc<Neutral>("I should warn you: it's not as easy as it sounds - some beacons are harder to light than others and there may be burning issues you have to resolve before you can access each beacon.")
        npc<Neutral>("The more testing we do, however, the more prepared we'll be in case of adversity.")
        npc<Neutral>("If you're interested in helping, I suggest you plan a route and then give it a trial run or two, just to make sure that you can get where you need to go and you have everything you need.")
        npc<Neutral>("It requires some specialist skills, but you'll be well rewarded. Not to mention the job satisfaction. You are not only doing a great service for the southern kingdoms, but...")
        player<Quiz>("But?")
        npc<EvilLaugh>("But what could be better than spending every moment of one's life starting BIG, LONG LINES OF FIRE!")
        player<Neutral>("Uh, Blaze?")
        npc<Sad>("Ahem. Sorry.")
    }

    private suspend fun Player.questions() {
        choice {
            option<Quiz>("Can you explain what I'm meant to be doing again?") {
                npc<Neutral>("But of course! Essentially, King Roald would really like to give the entire beacon network some serious testing.")
                npc<Neutral>("There are fourteen beacons in all, spanning the south and west borders of the Wilderness. What we really need is for someone to try to keep alight as many beacons as possible, all at the same time.")
                warnings()
            }
            option<Quiz>("Does it make a difference what type of logs I use?") {
                npc<Happy>("Of course it does! A beacon's fire will stay lit for a certain amount of time, depending on the type of log you use on it.")
                npc<Neutral>("In general, the harder a log is to light, the longer it will burn on the beacon.")
                player<Quiz>("How long are we talking about, here?")
                npc<Neutral>("Well, a beacon loaded with normal logs will burn for roughly ten minutes, but a beacon loaded with magic logs will burn for about twenty minutes.")
                npc<Neutral>("So, if you want a beacon to burn for a long time, you're better off using logs that are more difficult to light.")
                player<Quiz>("What about when I give logs to a fire tender to burn for me - does the log type matter then?")
                npc<Neutral>("Yes, to some extent. If you tend the fire yourself, I suspect you'll get a slightly better result, no matter what type of log you use.")
                npc<Neutral>("If you leave your logs with us, however, we'll do our best for you. All of us are pretty experienced at looking after fires, but there's only so much we can do.")
            }
            option<Quiz>("Can you tell me about rewards?") {
                npc<Neutral>("I believe King Roald is offering rewards for keeping six, ten and all fourteen beacons alight simultaneously.")
                npc<Neutral>("A beacon counts as lit if it's in its blazing state or if it's dying down. If you manage to keep six, ten or fourteen beacons in either of those two states at the same time, talk to King Roald to claim your reward.")
                rewards()
            }
            option("Can we talk about warnings?") {
                confirmations()
            }
            option<Quiz>("Why does your voice go all gooey when you talk about Squire Fyre?") {
                npc<Happy>("Oh, just the thought of her brilliance and spark lights up my life. She takes her firemaking so seriously - she's a shining example to us all.")
                npc<Sad>("You won't say a word to anyone, will you? It's a little...*ember*-rassing.")
                player<Neutral>("That was awful.")
                npc<Sad>("I know, I know. I just can't help myself sometimes.")
                player<Neutral>("No, seriously, that was really, really bad.")
                npc<Sad>("I'm so sorry.")
            }
        }
    }

    private suspend fun Player.rewards() {
        var asking = true
        while (asking) {
            asking = false
            choice {
                option<Quiz>("What kinds of rewards is he offering?") {
                    npc<Happy>("Why, yes, in fact!")
                    if (get("ring_of_fire_claimed", false)) {
                        item("ring_of_fire", "You've already claimed the Ring of Fire for keeping six beacons alight simultaneously. This ring can aid you when Firemaking.")
                    } else {
                        item("ring_of_fire", "When you keep six beacons alight simultaneously, King Roald will give you a ring that will aid you when Firemaking.")
                    }
                    if (get("flame_gloves_claimed", false)) {
                        item("flame_gloves", "You've already claimed the Flame Gloves for keeping ten beacons alight simultaneously. These are also of assistance when Firemaking and they work well in combination with the Ring of Fire.")
                    } else {
                        item("flame_gloves", "When you keep ten beacons alight simultaneously, King Roald will give you a pair of gloves. These are also of assistance when Firemaking and they work nicely in combination with the Ring of Fire.")
                    }
                    if (get("inferno_adze_claimed", false)) {
                        item("inferno_adze", "You've already managed to keep all fourteen beacons alight simultaneously and have received the Inferno Adze as a result. This item can be of incredible use when Woodcutting, Firemaking or Mining.")
                    } else {
                        item("inferno_adze", "When you keep all fourteen beacons alight simultaneously, King Roald will give you the Inferno Adze. This item can be of incredible use when Woodcutting, Firemaking or Mining.")
                    }
                    player<Quiz>("Can I claim more than one of each of these items?")
                    npc<Neutral>("Why would you need to? You can't wear, say, two pairs of gloves at the same time.")
                    npc<EvilLaugh>("Any more would just weigh you down when you're trying to...SET THINGS ON FIRE!")
                    player<Neutral>("So the answer is 'no', then?")
                    npc<EvilLaugh>("FIRE!")
                    player<Neutral>("Right.")
                    asking = true
                }
                option<Quiz>("How do I claim my reward?") {
                    npc<Neutral>("Just talk to King Roald in Varrock Palace once you've kept the right number of beacons alight - he'll sort you right out.")
                    asking = true
                }
                option<Quiz>("What if I were to lose a reward item?") {
                    npc<Neutral>("I suspect you'll have to repeat the trial. King Roald isn't the sort to give away freebies.")
                    asking = true
                }
                option<Neutral>("That's all I need to know, thanks.") {
                    npc<Happy>("Any time!")
                }
            }
            if (asking) {
                npc<Quiz>("Any more questions about rewards?")
            }
        }
    }

    private suspend fun Player.confirmations() {
        npc<Neutral>("We fire tenders like to be useful, but we don't want to bother you with unnecessary chat when you're busy with urgent business.")
        npc<Neutral>("If you'd like, we can warn you before you use logs on the beacons or give us a stack of logs for beacon tending, or we can just keep quiet.")
        npc<Quiz>("What do you prefer?")
        choice("Warn me about...") {
            option("Everything!") {
                player<Neutral>("Warn me about everything!")
                warn(beacons = true, keepers = true)
            }
            option("Using logs on beacons, but not about giving logs to fire tenders.") {
                player<Neutral>("Warn me about using logs on beacons, but not about giving logs to fire tenders.")
                warn(beacons = true, keepers = false)
            }
            option("Giving logs to fire tenders, but not about using logs on beacons.") {
                player<Neutral>("Warn me about giving logs to fire tenders, but not about using logs on beacons.")
                warn(beacons = false, keepers = true)
            }
            option("Nothing!") {
                player<Neutral>("Warn me about nothing!")
                warn(beacons = false, keepers = false)
            }
        }
    }

    private suspend fun Player.warn(beacons: Boolean, keepers: Boolean) {
        set("beacon_skip_log_warning", !beacons)
        set("beacon_skip_keeper_warning", !keepers)
        npc<Happy>("Will do! If you change your mind, just let me know.")
    }
}

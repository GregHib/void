package content.area.misthalin.varrock.palace

import content.entity.player.AdventurersLogs
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.type.ChoiceOption
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.entity.player.inv.item.addOrDrop
import content.quest.quest
import content.quest.questComplete
import content.quest.questCompleted
import content.quest.questStage
import content.quest.refreshQuestJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.queue.longQueue

class KingRoald : Script {
    init {
        npcOperate("Talk-to", "king_roald") {
            // Defender of Varrock zombie palace region
            if (tile.region.id == 7511) {
                npc<Angry>("I'm rather busy right now. In case you hadn't noticed, there are zombies all over the palace.")
                zombiePalaceChoice()
                return@npcOperate
            }

            // What Lies Below — Surok letter delivery
            val whatLiesBelow = get("what_lies_below", 0)
            if (whatLiesBelow == 60 || whatLiesBelow == 61) {
                surokOrSomethingElseChoice()
                return@npcOperate
            }

            if (questCompleted("priest_in_peril") && quest("all_fired_up") != "unstarted") {
                val beacons = questCompleted("all_fired_up")
                choice("What do you want to do?") {
                    option(if (beacons) "Talk about the beacons." else "Talk about All Fired Up.") {
                        if (beacons) beaconQuestions() else beaconNews()
                    }
                    option("Greet the king.") {
                        player<Happy>("Greetings, your majesty.")
                        routeByItems()
                    }
                }
                return@npcOperate
            }

            // Default greeting
            player<Happy>("Greetings, your majesty.")
            routeByItems()
        }
    }

    private suspend fun Player.routeByItems() {
        when {
            inventory.contains("intact_shield_arrav") || inventory.contains("broken_shield_arrav") -> shieldOfArravRecovered()
            inventory.contains("certificate_full") -> claimReward("certificate_full")
            inventory.contains("certificate_phoenix") -> claimReward("certificate_phoenix")
            inventory.contains("certificate_black_arm") -> claimReward("certificate_black_arm")
            else -> {
                priestInPerilGreeting()
            }
        }
    }

    private suspend fun Player.priestInPerilGreeting() {
        if (questCompleted("priest_in_peril") && quest("all_fired_up") == "unstarted") {
            offerBeacons()
            return
        }
        npc<Quiz>("Well hello there. What do you want?")
        when (quest("priest_in_peril")) {
            "unstarted" -> startQuestRequest()
            "find_drezel" -> {
                npc<Neutral>("You have news of Drezel for me?")
                questQuestionsChoice()
            }
            "dog_dead" -> killedGuardDog()
            "go_back" -> shoutBorderSecure()
            else -> when (questStage("priest_in_peril")) {
                5 -> drezelImprisonedReport()
                6 -> drezelVampireReport()
                in 7..59 -> borderSecuredCheck()
                else -> postQuestSmalltalk()
            }
        }
    }

    private suspend fun Player.startQuestRequest() {
        player<Neutral>("I am looking for a quest!")
        npc<Neutral>("A quest you say? Hmm, what an odd request to make of the king. It's funny you should mention it though, as there is something you can do for me.")
        npc<Confused>("Are you aware of the temple east of here? It stands on the river Salve and guards the entrance to the lands of Morytania?")
        player<Confused>("No, I don't think I know it...")
        npc<Neutral>("Hmm, how strange that you don't. Well anyway, it has been some days since last I heard from Drezel, the priest who lives there.")
        npc<Neutral>("Be a sport and make sure that nothing untoward has happened to the silly old codger for me, would you?")
        choice {
            sureAccept()
            soundsBoring()
        }
    }

    fun ChoiceOption.sureAccept(): Unit = option("Sure.") {
        set("priest_in_peril", "find_drezel")
        player<Neutral>("Sure, I don't have anything better to do right now.")
        npc<Happy>("Many thanks adventurer! I would have sent one of my squires but they wanted payment for it!")
    }

    fun ChoiceOption.soundsBoring(): Unit = option<Neutral>("No, that sounds boring.") {
        npc<Neutral>("Yes, I dare say it does. I wouldn't even have mentioned it had you not seemed to be looking for something to do anyway.")
    }

    suspend fun Player.questQuestionsChoice() {
        choice {
            whosDrezel()
            whereGoAgain()
            whyCareAboutDrezel()
            doIGetReward()
        }
    }

    fun ChoiceOption.whosDrezel(): Unit = option<Quiz>("Who's Drezel?") {
        npc<Confused>("Drezel is the priest who lives in the Temple to the east of here. You're supposed to go make sure nothing's happened to him. Remember?")
        player<Neutral>("Oooooooooh, THAT Drezel. Yup, I'll go do that then.")
    }

    fun ChoiceOption.whereGoAgain(): Unit = option<Quiz>("Where am I supposed to go again?") {
        npc<Neutral>("The temple where Drezel lives is but a short journey east from here. It lies south of the cliffs, on the mouth of the river Salve.")
        npc<Neutral>("Don't worry, you can't miss it.")
    }

    fun ChoiceOption.whyCareAboutDrezel(): Unit = option<Quiz>("Why do you care about Drezel anyway?") {
        npc<Neutral>("Well, that is a slightly impertinent question to ask of your King, but I shall overlook it this time.")
        npc<Neutral>("As you are no doubt aware, this kingdom worships Saradomin, and is a peaceful place to live and prosper. The temple where Drezel lives stands")
        npc<Neutral>("on the Eastern border of Misthalin, and further East lie the evil lands of Morytania, a fearful land of undead monsters and Zamorakians.")
        npc<Neutral>("The sacred river Salve marks a natural border between our kingdoms, and the temple prevents any invasions to this land from Morytania.")
        npc<Neutral>("By keeping the water of the river blessed, our defences remain strong, as the fiends that inhabit Morytania cannot cross such a holy barrier.")
        npc<Neutral>("Drezel is the descendant of one of the original Saradominist priests who first blessed the river, and built the temple there.")
        npc<Neutral>("His job is to ensure nothing happens to the river at the source that might allow the evil Morytanians to invade this land. This is the reason")
        npc<Neutral>("why the lack of communication from him bothers me somewhat, although I am sure nobody would dare to try and attack our kingdom!")
    }

    fun ChoiceOption.doIGetReward(): Unit = option<Quiz>("Do I get a reward for this?") {
        npc<Neutral>("You will be rewarded in the knowledge that you have done the right thing and assisted the King of Misthalin.")
        player<Angry>("Soooooo...... that would be a 'no' then?")
        npc<Neutral>("That is correct.")
    }

    private suspend fun Player.killedGuardDog() {
        npc<Neutral>("You have news of Drezel for me?")
        player<Happy>("Yeah, I spoke to the guys at the temple and they said they were being bothered by that dog in the crypt, so I went and killed it for them. No problem.")
        npc<Shock>("YOU DID WHAT???")
        npc<Angry>("Are you mentally deficient??? That guard dog was protecting the route to Morytania! Without it we could be in severe peril of attack!")
        player<Sad>("Did I make a mistake?")
        npc<Angry>("YES YOU DID!!!!! You need to get there right now and find out what is happening! Before it is too late for us all!")
        player<Sad>("B-but Drezel TOLD me to...!")
        npc<Angry>("No, you absolute cretin! Obviously some fiend has done something to Drezel and tricked your feeble intellect into helping them kill that guard dog!")
        npc<Angry>("You get back there and do whatever is necessary to safeguard my kingdom from attack, or I will see you beheaded for high treason!")
        set("priest_in_peril", "go_back")
        player<Sad>("Y-yes your Highness.")
    }

    private suspend fun Player.shoutBorderSecure() {
        npc<Angry>("AND MORE IMPORTANTLY, WHY HAVEN'T YOU ENSURED THE BORDER TO MORYTANIA IS SECURE YET?")
        player<Sad>("Okay, okay, I'm going, I'm going... There's no need to shout...")
        npc<Angry>("NO NEED TO SHOUT???")
        npc<Neutral>("Listen, and listen well, and see if your puny mind can comprehend this: if the border is not protected, then we are at the mercy of the evil beings")
        npc<Neutral>("that live in Morytania. Given that most of the inhabitants consider humans to be nothing more than over talkative snack food, I would")
        npc<Angry>("say that me shouting at you for your incompetence is the LEAST of your worries right now. NOW GO!")
    }

    private suspend fun Player.drezelImprisonedReport() {
        npc<Neutral>("You have news of Drezel for me?")
        player<Neutral>("I do indeed, sire. He has been imprisoned by some Zamorakian monks.")
        npc<Angry>("What? This is wholly unacceptable! I order you to do all that you can to free Drezel immediately!")
        player<Neutral>("I was doing that anyway.")
        npc<Neutral>("Ah, I see. In that case keep up the good work.")
    }

    private suspend fun Player.drezelVampireReport() {
        npc<Neutral>("Have you freed Drezel yet?")
        player<Neutral>("Well, I found the key to his cell and unlocked it, but there's a vampire in there stopping him leaving.")
        npc<Neutral>("A vampire eh? Nasty pieces of work. Well, I order you to do something about it at once!")
        player<Confused>("Yeah, I was planning on doing that anyway.")
        npc<Neutral>("Good work! Always a place for quick thinkers in my kingdom!")
    }

    private suspend fun Player.borderSecuredCheck() {
        npc<Neutral>("Have you ensured Misthalin's border is fully secured to the East?")
        player<Neutral>("Not yet. I'm working on it though.")
        npc<Neutral>("Good, good.")
    }

    private suspend fun Player.postQuestSmalltalk() {
        npc<Neutral>("Ah, it's you again. Hello there.")
        npc<Confused>("Do you have anything of importance to say?")
        player<Sad>("...Not really.")
        npc<Neutral>("You will have to excuse me, then. I am very busy as I have a kingdom to run!")
    }

    // https://runescape.wiki/w/Transcript:All_Fired_Up

    private suspend fun Player.offerBeacons() {
        player<Happy>("Hello, Your Majesty. I am happy to report that the situation at the Temple of Paterdomus has been sorted. Misthalin's borders should once again be fully protected against the threats from Morytania.")
        npc<Happy>("Excellent, excellent. The Kingdom of Misthalin is in your debt.")
        player<Quiz>("In my debt? Does that mean you're going to give me fabulous rewards for my efforts?")
        npc<Neutral>("Of course not; however, if it's rewards you're after, it occurs to me that you could be of even more service to the kingdom.")
        if (!has(Skill.Firemaking, 43)) {
            npc<Neutral>("Although, you might need a little more experience tending fires, first. If you're interested, come talk to me when you've had a bit more practice.")
            statement("You need to have at least 43 Firemaking to start All Fired Up.")
            return
        }
        choice {
            option("Oh? Tell me more!") {
                player<Quiz>("Oh? Tell me more.")
                npc<Neutral>("Well, you see, because of the mounting threats from Morytania and the Wilderness, the southern kingdoms have banded together to take action.")
                npc<Neutral>("We have constructed a network of beacons that stretch all the way from the source of the River Salve to the northwestern-most edge of the Wilderness.")
                npc<Neutral>("Should there be any threat from these uncivilized lands, we'll be able to spread the word as fast as the light of the flames can travel.")
                player<Quiz>("So, how could I be of help?")
                npc<Neutral>("The task itself should be rather straightforward: I need you to help us test the network of beacons to make sure everything is in order, in case the worst should occur.")
                choice("Start the All Fired Up quest?") {
                    option<Happy>("I'd be happy to help.") {
                        set("all_fired_up", "started")
                        refreshQuestJournal()
                        npc<Happy>("Excellent! The kingdom of Misthalin is eternally grateful.")
                        player<Quiz>("So, what do I need to do?")
                        npc<Neutral>("Talk to the head fire tender, Blaze Sharpeye - he'll explain everything. He is stationed just south of the Temple of Paterdomus, on the cliffs by the River Salve.")
                        player<Happy>("Thank you, Your Majesty, I'll seek out Blaze straight away.")
                        npc<Happy>("With speed, $name. The security of Misthalin is in your hands.")
                    }
                    option<Neutral>("Actually, I'm a bit busy right now.") {
                        npc<Angry>("Then why are you wasting my time? Can you not appreciate that I have a kingdom to run?")
                    }
                }
            }
            option("Sorry, not interested.") {
                player<Neutral>("Sorry, not interested. I'm much more interested in receiving rewards than I am in working for them.")
                npc<Angry>("Then why are you wasting my time? Can you not appreciate that I have a kingdom to run?")
            }
        }
    }

    private suspend fun Player.beaconNews() {
        npc<Neutral>("Ah, it's you again. Hello there.")
        when (quest("all_fired_up")) {
            "started" -> {
                npc<Quiz>("So? Are you here to bring me news of the beacons?")
                player<Confused>("Yes, about that: could you remind me where to go and what I need to do?")
                npc<Neutral>("Just talk to Blaze Sharpeye, the finest fire tender this side of the River Salve. You'll find him near the Temple of Paterdomus. He'll tell you everything you need to know.")
                player<Neutral>("Okay, thanks.")
            }
            "report_back" -> {
                player<Happy>("I'm happy to report that the beacon network seems to be working as expected.")
                npc<Happy>("Excellent! I'm delighted to hear it.")
                player<Quiz>("So, about that reward you promised?")
                npc<Neutral>("What happened to the days when adventurers felt rewarded in full by the knowledge of a job well done?")
                player<Neutral>("Well, before my time, I'm afraid.")
                npc<Neutral>("Hmph. Well, I suppose a king must stick to his word. Mind you, let me stress how grateful we are - and how grateful we'd be if you could continue helping us test the beacons.")
                npc<Happy>("There is much more to be done and this is but a pittance compared to what I'm willing to offer for further assistance!")
                completeAllFiredUp()
            }
            else -> {
                npc<Quiz>("So? Are you here to bring me news of the beacons?")
                player<Neutral>("Well, I've met with Blaze, but we've not finished testing the system.")
                npc<Angry>("Then what are you doing talking to me? Don't you realise the security of Misthalin is at stake?")
                player<Sad>("Sorry; I'll get right back to it.")
                npc<Angry>("See that you do, and be quick about it!")
            }
        }
    }

    private fun Player.completeAllFiredUp() {
        AuditLog.event(this, "quest_completed", "all_fired_up")
        AdventurersLogs.questCompleted(this, "all_fired_up", points = 1)
        set("all_fired_up", "completed")
        jingle("quest_complete_1")
        exp(Skill.Firemaking, 5500.0)
        addOrDrop("coins", 20_000)
        refreshQuestJournal()
        inc("quest_points")
        longQueue("quest_complete", 1) {
            questComplete(
                "All Fired Up",
                "1 Quest Point",
                "20,000 coins",
                "5,500 Firemaking XP",
                "Access to the beacon network",
                item = "inferno_adze",
            )
        }
    }

    private suspend fun Player.beaconQuestions() {
        player<Neutral>("I was wondering if you could tell me more about the beacons.")
        npc<Neutral>("Of course. What would you like to know?")
        var asking = true
        while (asking) {
            asking = false
            choice {
                val rewards = Tables.get("beacon_rewards").rows().map { it.rowId }.filter { get("${it}_earned", false) }
                if (rewards.isNotEmpty()) {
                    option<Happy>("I'm here to claim my reward!") {
                        claimBeaconRewards(rewards)
                        asking = true
                    }
                }
                option<Quiz>("What else needs to be done to test the beacon network?") {
                    npc<Neutral>("What *doesn't* need to be done is more like it! We need to make sure the entire beacon network is as robust as possible.")
                    npc<Neutral>("I'd be extremely grateful if you'd help us by trying to keep as many beacons alight simultaneously as you possibly can.")
                    player<Quiz>("How does that help?")
                    npc<Neutral>("Well, obviously, it helps us verify that all the beacons are in good working order, of course.")
                    npc<Happy>("The more testing, the better, $name. I have generous rewards for you if you manage to keep six, ten and all fourteen beacons alight simultaneously.")
                    npc<Happy>("However, I'd be positively delighted if you continued on testing them day and night, over and over, relentlessly and without ceasing!")
                    player<Neutral>("I see this means a great deal to you.")
                    npc<Neutral>("Oh, it does. The safety of one's kingdom is of paramount importance, you know.")
                    npc<Quiz>("Do you have any other questions for me, $name?")
                    asking = true
                }
                if (rewards.isEmpty()) {
                    option("Tell me about rewards.") {
                        beaconRewards()
                        asking = true
                    }
                }
                option<Neutral>("I'd like a few more details, please.") {
                    asking = beaconDetails()
                }
                option("I don't have anything more to talk about, actually.") {
                    dismissed()
                }
            }
        }
    }

    private suspend fun Player.dismissed() {
        player<Neutral>("I don't have anything more to talk about, actually.")
        npc<Angry>("Then begone; I am a busy man.")
    }

    private suspend fun Player.beaconRewards() {
        player<Quiz>("Talk to me about rewards.")
        npc<Neutral>("Ahem, well, it's all well and good having a network of beacons, but it's important to make sure it works properly...and remains working.")
        npc<Neutral>("Thus, I'm willing to offer various rewards if you are willing to help me out.")
        npc<Neutral>("There are rewards available for keeping six, ten and all fourteen beacons alight simultaneously.")
        if (get("ring_of_fire_claimed", false)) {
            npc<Neutral>("I've granted you the Ring of Fire for keeping six beacons alight.")
        } else {
            npc<Neutral>("For keeping six beacons alight, I'm prepared to grant you a ring that will aid you in Firemaking.")
        }
        if (get("flame_gloves_claimed", false)) {
            npc<Neutral>("You've already claimed the Flame Gloves for keeping ten beacons alight.")
        } else {
            npc<Neutral>("For keeping ten beacons alight, I will grant you a pair of gloves that will work in combination with the ring.")
        }
        if (get("inferno_adze_claimed", false)) {
            npc<Neutral>("For keeping all fourteen beacons alight simultaneously, you've been granted the Inferno Adze.")
        } else {
            npc<Neutral>("For keeping all fourteen beacons alight, well, I have the magnificent Inferno Adze - a fire-enchanting tool for both Woodcutting and Mining - that I'm prepared to part with. I think you'll find it of great use.")
        }
        player<Quiz>("How do I claim these rewards?")
        npc<Neutral>("Just light the beacons! If you manage to keep the requisite number alight simultaneously, return to me and I'll have your reward waiting.")
        player<Quiz>("But how will you know I've kept them lit?")
        npc<Neutral>("Oh, don't you worry about that. I have my eyes and ears. Is there anything else?")
    }

    /**
     * https://runescape.wiki/w/Transcript:King_Roald
     */
    private suspend fun Player.claimBeaconRewards(rewards: List<String>) {
        for (reward in rewards) {
            if (!inventory.add(reward)) {
                inventoryFull()
                return
            }
            set("${reward}_earned", false)
            set("${reward}_claimed", true)
            when (reward) {
                "ring_of_fire" -> npc<Happy>("For keeping six beacons alight simultaneously, I present you with the Ring of Fire.")
                // TODO proper messages, only the line for the ring is recorded
                "flame_gloves" -> npc<Happy>("For keeping ten beacons alight simultaneously, I present you with the Flame Gloves.")
                "inferno_adze" -> npc<Happy>("For keeping all fourteen beacons alight simultaneously, I present you with the Inferno Adze.")
            }
            player<Happy>("Thank you very much!")
        }
        npc<Happy>("Thank you again, $name. Misthalin is truly in your debt.")
        npc<Quiz>("Is there anything else you'd like to ask me?")
    }

    /**
     * @return whether to go back to the other beacon questions
     */
    private suspend fun Player.beaconDetails(): Boolean {
        var more = true
        choice {
            option<Quiz>("Why have you created all these beacons?") {
                npc<Neutral>("You've already had a glimpse of the dangers we face from Morytania. Further dangers threaten from the wilderness in the north.")
                npc<Neutral>("Because of these mounting threats, the southern kingdoms have banded together to take action. We have constructed a network of beacons that stretch all the way from the source of the River Salve to the northwestern-most edge of the Wilderness.")
                npc<Neutral>("Should there be any threat from these uncivilized lands, we'll be able to spread the word as fast as the light of the flames can travel.")
            }
            option<Quiz>("How will these beacons work in an emergency?") {
                npc<Neutral>("Simple. I've equipped each fire tender with a stockpile of gnomish firelighters. In case of a real emergency, the beacons will burn with coloured flame.")
                player<Quiz>("I see. I don't suppose you have any extra firelighters lying around that you want to get rid of, do you?")
                npc<Angry>("Don't bother me with idle chatter. Is there anything else?")
            }
            option<Quiz>("Who are these fire tenders?") {
                npc<Neutral>("These are special recruits from all around the civilized world. They've been carefully selected for their sharp eyes and long-distance vision.")
                npc<Neutral>("Not to mention their dedication and reliability. We couldn't entrust such an important job to anyone, you know?")
            }
            option("I don't have anything more to talk about, actually.") {
                dismissed()
                more = false
            }
        }
        return more
    }

    private suspend fun Player.shieldOfArravRecovered() {
        player<Happy>("Your majesty, I have recovered the Shield Of Arrav; I would like to claim the reward.")
        npc<Quiz>("The Shield of Arrav, eh? Yes, I do recall my father, King Roald, put a reward out for that.")
        npc<Neutral>("Very well.")
        npc<Neutral>("If you get the authenticity of the shield verified by the curator at the museum and then return here with authentication, I will grant you your reward.")
    }

    private suspend fun Player.claimReward(certificate: String) {
        player<Happy>("Your majesty, I have come to claim the reward for the return of the Shield Of Arrav.")
        item("certificate", "You show the certificate to the king.")
        if (certificate == "certificate_full") {
            npc<Happy>("My goodness! This claim is for the reward offered by my father many years ago!")
            npc<Happy>("I never thought I would live to see the day when someone came forward to claim this reward!")
            npc<Happy>("I heard that you found half the shield, so I will give you half of the bounty. That comes to exactly 600gp!")
            item("coins", "You hand over a certificate. The king gives you 600gp.") // TODO check amount
            // grantShieldOfArravReward(certificate) TODO
        } else {
            npc<Sad>("I'm afraid that's only half the reward certificate. You'll have to get the other half and join them together if you want to claim the reward.")
        }
    }

    suspend fun Player.surokOrSomethingElseChoice() {
        choice {
            talkAboutSurok()
            talkAboutSomethingElse()
        }
    }

    fun ChoiceOption.talkAboutSurok(): Unit = option("Talk about Surok.") {
        player<Neutral>("Your majesty, I think that you should see this letter.")
        npc<Neutral>("Letter? Let me see. Where's Postie Pete? He usually deals with the mail around here.")
        player<Neutral>("This letter was delivered to me by hand, your majesty. I think you may be in some danger.")
        npc<Neutral>("Hmmm. I see. I appreciate your concern. However, I assure you, I am quite safe here. My guards are on full alert at all times.")
        player<Neutral>("I don't think you understand...")
        npc<Neutral>("I understand perfectly. Now, for all I know, that letter could be a fake ruse. We get a lot of that sort of thing and it causes a lot of hassle.")
        player<Angry>("I'm trying to save your life!")
        npc<Angry>("And you are shouting at your king! People who yell at their monarchs often find their heads become...loose!")
        player<Neutral>("I'm just saying that the letter is real.")
        npc<Quiz>("Then why do you have it?")
        player<Sad>("Because I'm supposed to deliv...oh.")
        npc<Neutral>("It seems to me that if that letter were genuine, I would be forced to arrest its bearer for treason. You understand.")
        npc<Quiz>("So what do you say?")
        player<Sad>("I...er...I reckon it's a fake! ...I guess...")
        npc<Happy>("Just as I thought! Now off you go!")
    }

    fun ChoiceOption.talkAboutSomethingElse(): Unit = option<Neutral>("Talk about something else.") {
        player<Neutral>("Greetings, your majesty.")
        routeByItems()
    }

    suspend fun Player.zombiePalaceChoice() {
        choice {
            talkAboutZombies()
            talkAboutPriestInPeril()
            talkAboutBeacons()
            moreOptions()
        }
    }

    fun ChoiceOption.talkAboutZombies(): Unit = option("Talk about Zombies.") {
        val defenderProgress = get("defender_of_varrock", 0)
        if (defenderProgress in 220..225) {
            player<Neutral>("So I can see. We might have a solution with this shield, though.")
            shieldSolution()
        } else {
            player<Neutral>("I'm sorry, Your Majesty. I'm trying to get rid of them.")
            npc<Angry>("Well, help get rid of them, rather than standing there yapping at me.")
        }
    }

    fun ChoiceOption.talkAboutPriestInPeril(): Unit = option<Neutral>("Talk about Priest in Peril") {
        // TODO: Priest in Peril branch from zombie palace
    }

    fun ChoiceOption.talkAboutBeacons(): Unit = option("Talk about the beacons.") {
        beaconQuestions()
    }

    fun ChoiceOption.moreOptions(): Unit = option<Neutral>("More...") {
        // TODO: more options branch
    }

    private suspend fun Player.shieldSolution() {
        if (inventory.contains("restored_shield_of_arrav")) {
            npc<Confused>("No one has figured out how to unlock the powers of the shield in hundreds of years - are we so desperate that we are relying on legends?")
            player<Happy>("I have a reason to believe that you are descended from an original elder of Varrock.")
            npc<Neutral>("That's right. Would you expect anything less of the man who is king?")
            player<Neutral>("No, Your Majesty, but it might mean that you can use the shield to defeat the zombies. Here, hold the shield and see if anything happens.")
            npc<Neutral>("Well, I have held the shield before, but I'll give it a go.")
            item(item = "restored_shield_of_arrav", "You pass the shield to King Roald.")
            npc<Neutral>("It doesn't seem to be doing anything special.")
            player<Neutral>("It must be someone else who is descended from the correct elder, then. Ah, well, thank you for your time.")
        } else {
            npc<Confused>("What shield?")
            player<Neutral>("Actually, no, I don't have it. How embarrassing. I'll be back in a bit.")
        }
    }

    // ===== Helpers =====

    private fun grantShieldOfArravReward(player: Player, certificate: String) {
        // TODO: hook into your engine's quest reward system
        // - Delete the certificate item
        // - Increment the appropriate gang counter (Phoenix vs Black Arm)
        // - Give 600gp
        // - Mark Shield of Arrav as completed
        // - Award quest points
    }
}

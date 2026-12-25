package content.activity.court_cases.case

import content.activity.court_cases.CourtCase
import content.activity.court_cases.CourtCases
import content.activity.court_cases.CourtTrial
import content.activity.court_cases.Verdict
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Laugh
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * H.A.M. v. Dorgeshuun.
 * https://runescape.wiki/w/Transcript:H.A.M._v._Dorgeshuun
 */
class HamVDorgeshuun :
    Script,
    CourtCase {

    init {
        CourtTrial.cases[CASE] = this

        npcOperate("Talk-to", "court_gamdin") { (target) ->
            if (!target.id.startsWith("court_cell")) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            set("court_interviewed_1", true)
            player<Neutral>("I need to ask you some question about the court case.")
            npc<Neutral>("court_gamdin", "Certainly. I'll do anything to convict those nasty H.A.M. members.")
            interviewGamdin()
        }

        npcOperate("Talk-to", "court_vidar_ilknot") { (target) ->
            if (get("court_viewing_scene", false)) {
                player<Confused>("Hello? I don't think I can talk to him, as he's just a reflection of reality.")
                return@npcOperate
            }
            if (!target.id.startsWith("court_cell")) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            set("court_interviewed_2", true)
            player<Neutral>("I need to ask you some question about the court case.")
            npc<Neutral>("court_vidar_ilknot", "If you must.")
            interviewVidar()
        }

        itemOnObjectOperate("magnifying_glass_court_cases", "court_scene_receipt") {
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOnObjectOperate
            }
            set("court_found_3", true)
            player<Neutral>("It says: Bob's Axes purchase receipt for one bronze hatchet. Cost: 15gp.")
        }

        // Gamdin is behind the cell's bars.
        itemOnNPCApproach("magnifying_glass_court_cases", "court_gamdin_scene") {
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOnNPCApproach
            }
            set("court_found_1", true)
            player<Neutral>("I can see what he's carrying: 1 opal, 1 raw chicken, logs, buttons, thread, 1 bronze hatchet, 1 pair of H.A.M. gloves, 1 steel pickaxe. That is an odd assortment of things to be carrying. The gloves have the initials 'V.I.' embroidered on the edge.")
        }

        itemOnNPCOperate("magnifying_glass_court_cases", "court_vidar_ilknot") {
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOnNPCOperate
            }
            player<Neutral>("I can see what he's carrying. He has a piece of jade in his pocket and there's a fingerprint on it!")
            clear("court_scene_result")
            set("court_scene_print", "jade")
            open("court_fingerprints")
        }

        variableSet("court_scene_result") { _, _, to ->
            if (to !is Int || !CourtCases.onCase(this, CASE)) {
                return@variableSet
            }
            if (to == 1) {
                set("court_found_2", true)
                message("You have discovered a matching fingerprint.")
            } else {
                message("You fail to identify a matching fingerprint.") // TODO proper message
            }
        }

        itemOnNPCOperate("magnifying_glass_court_cases", "court_ham_member,court_ham_member_female") {
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOnNPCOperate
            }
            player<Neutral>("She's not doing anything relevant to the case.")
        }

        itemOnNPCOperate("magnifying_glass_court_cases", "court_ham_guard") {
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOnNPCOperate
            }
            player<Neutral>("Nope, no clues here.")
        }

        itemOnObjectOperate("magnifying_glass_court_cases", "court_scene_door,court_scene_prison_door") {
            if (!CourtCases.onCase(this, CASE)) {
                return@itemOnObjectOperate
            }
            message("Nothing interesting happens.")
        }
    }

    override fun evidence(player: Player): List<String> = buildList {
        if (player["court_found_1", false]) {
            add("H.A.M gloves.")
        }
        if (player["court_found_2", false]) {
            add("Jade.")
        }
        if (player["court_found_3", false]) {
            add("Receipt.")
        }
    }

    // Stand order: Gamdin, Vidar Ilknot.
    override fun witnesses(player: Player): List<String> {
        if (!player["court_interviewed_1", false] && !player["court_interviewed_2", false]) {
            return emptyList()
        }
        return listOf("Gamdin.", "Vidar.")
    }

    override suspend fun Player.opening() {
        player<Neutral>("Thank you, Your Honour. Members of the Jury, I am going to present you with evidence that decisively proves the H.A.M. Group attacked an innocent traveller, simply because he was a 'monster'.")
    }

    override suspend fun Player.present(index: Int) {
        when (evidence(this).getOrNull(index - 1)) {
            "H.A.M gloves." -> gloves()
            "Jade." -> jade()
            "Receipt." -> receipt()
        }
    }

    override suspend fun Player.examine(index: Int) {
        when (index) {
            1 -> {
                player<Neutral>("The ${side()} calls Gamdin.")
                if (CourtCases.prosecuting(this)) {
                    prosecuteGamdin()
                } else {
                    defendGamdin()
                }
            }
            2 -> {
                player<Neutral>("The ${side()} calls Vidar.")
                if (CourtCases.prosecuting(this)) {
                    prosecuteVidar()
                } else {
                    defendVidar()
                }
            }
        }
    }

    override suspend fun Player.opposition() {
        if (CourtCases.prosecuting(this)) {
            defenceCase()
        } else {
            prosecutionCase()
        }
    }

    override suspend fun Player.summary(verdict: Verdict) {
        if (CourtCases.prosecuting(this)) {
            if (verdict == Verdict.Won) {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have conclusively proved that the H.A.M. attacked an innocent traveller simply because he was a goblin. Guthix was right, in a sense: happiness comes from balance. If every race stands equally, then we can feel more secure from persecution and fear. The H.A.M. Group deal exclusively in this persecution and fear, upsetting that balance.")
            } else {
                player<Neutral>("Ladies and Gentlemen of the Jury, the H.A.M. have no fashion sense and no sense of humour. We can add the tendency towards senseless violence, too. The H.A.M. Group want to attack monsters, but look at what monsters have done for us: they have improved our combat skills, dropped some fantastic items, and we occasionally get to fight side-by-side with them.")
            }
            npc<Neutral>("court_judge", "Very well. Now, the Defence may present their case.")
            return
        }
        if (verdict == Verdict.Won) {
            player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the H.A.M. Group is innocent and that Gamdin was found to be stealing from them. Theft is a serious crime and affects businesses on a daily basis. We may not agree with their beliefs, but the H.A.M. Group are protected by the same freedoms and laws that we all enjoy. They are justified in protecting their belongings.")
        } else {
            player<Neutral>("Ladies and Gentlemen of the Jury, this goblin was deservedly beaten up. He had the audacity to steal from H.A.M. members! He knows that the H.A.M. Group are just waiting for an opportunity to lynch a goblin. It was wrong of Gamdin to steal from the H.A.M. Group, but, at least he wasn't stealing from you!")
        }
        npc<Neutral>("court_judge", "I believe we've heard enough.")
    }

    private fun Player.side() = if (CourtCases.prosecuting(this)) "Prosecution" else "Defence"

    private suspend fun Player.interviewGamdin() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The H.A.M. Group") {
                    gamdinGroup()
                }
                option("The incident") {
                    gamdinIncident()
                }
                option("The stolen items") {
                    gamdinItems()
                }
                option("Why are both of you in jail?") {
                    player<Quiz>("Why are you both in jail? Surely only one of you needs to be.")
                    npc<Neutral>("court_gamdin", "Well I accused the H.A.M. of crimes against me, and they brought a countersuit! The judge decided that we should both be held until the court date, since either of us could be found guilty. You humans have strange laws.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.gamdinGroup() {
        choice("Ask about:") {
            option("Do you know who the H.A.M. are?") {
                player<Quiz>("Do you know who the H.A.M. are?")
                npc<Angry>("court_gamdin", "Yes, we are well aware of who they are and what they did to Zanik. We hate the H.A.M. and everything they stand for.")
            }
            option("What were you doing at their base of operations?") {
                player<Quiz>("What were you doing at their base of operations?")
                npc<Sad>("court_gamdin", "I didn't mean to end up there. I was just exploring Lumbridge and found an interesting mine-shaft. Suddenly, I was grabbed by people in pink, beaten and thrown in their jail cells.")
            }
            option("How do you feel about humans?") {
                player<Quiz>("How do you feel about humans?")
                npc<Neutral>("court_gamdin", "So far, everyone I've met on the surface has been very nice. I visited some tradesmen who were happy to sell me things, and the citizens were very polite. It's just the H.A.M. who are cruel and horrible.")
            }
        }
    }

    private suspend fun Player.gamdinIncident() {
        choice("Ask about:") {
            option("Would you describe the incident to me?") {
                player<Quiz>("Would you describe the incident to me?")
                npc<Sad>("court_gamdin", "I was exploring the river running through Lumbridge. I saw an interesting-looking mine-shaft, so went for a closer look. As I got near, a trapdoor opened and I was grabbed by someone in pink. Suddenly, I was underground and thrown into a jail cell. They interrogated me, beat me, and wanted to know why I was spying on them. Iwasn'T spying! I was just exploring the surface, getting souvernirs for my family.")
            }
            option("You must have known that H.A.M. were in the area. Why'd you go there?") {
                player<Quiz>("You must have known that H.A.M. were in the area, based on what Zanik told everyone. Why'd you go there?")
                npc<Neutral>("court_gamdin", "I was curious to follow Zanik's trail, and I didn't think I'd be openly attacked!")
            }
            option("Did anyone else see you exploring?") {
                player<Quiz>("Did anyone else see you exploring?")
                npc<Neutral>("court_gamdin", "I only think some surface goblins saw me, since I travel mostly at night.")
                player<Quiz>("Why?")
                npc<Neutral>("court_gamdin", "I'm not used to the sun, and it hurt my eyes. It's nicer to travelling at night.")
            }
        }
    }

    private suspend fun Player.gamdinItems() {
        choice("Ask about:") {
            option("Where did you get the items found on you?") {
                player<Quiz>("Where did you get the items found on you?")
                npc<Neutral>("court_gamdin", "I bought them in Lumbridge. They're all for sale there, and I obtained them all legally!")
            }
            option("Where did the H.A.M. gloves comes from?") {
                player<Quiz>("Where did the H.A.M. gloves comes from?")
                npc<Confused>("court_gamdin", "I don't remember! I must have picked up from the floor when I was escaping, or found them in the cell.")
            }
            option("Why did you want surface items?") {
                player<Quiz>("Why did you want surface items?")
                npc<Neutral>("court_gamdin", "Surface items are still quite rare in Dorgesh-Kaan. They are worth a lot and make wonderful gifts. I was getting things to take back to my family.")
            }
        }
    }

    private suspend fun Player.interviewVidar() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Goblins.") {
                    vidarGoblins()
                }
                option("The incident.") {
                    vidarIncident()
                }
                option("The stolen items.") {
                    vidarItems()
                }
                option("Why are both of you in jail?") {
                    player<Quiz>("Why are you both in jail? Surely, only one of you needs to be?")
                    npc<Angry>("court_vidar_ilknot", "We countersued, of course, as the crime was clearly against us. The judge decided that we should all remain in the courthouse until the court date, but they only have these jail cells to stay in. It's not right! We'll sue them for improper accomodation!")
                    player<Neutral>("Good luck with that.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.vidarGoblins() {
        choice("Ask about:") {
            option("How do you feel about goblins?") {
                player<Quiz>("How do you feel about goblins?")
                npc<Angry>("court_vidar_ilknot", "Goblins are monsters, and monsters are evil. We can't go on treating monsters as if they are equal to us, and have the same rights to live here. Monsters have no idea of right and wrong, they're not civilised, and they don't contribute anything to society, if they even know what the word means. They need to be put down or moved on, pure and simple.")
            }
            option("Do you know any goblins personally?") {
                player<Quiz>("Do you know any goblins personally?")
                npc<Neutral>("court_vidar_ilknot", "How can you socialise with a lesser species?")
                player<Neutral>("So, that's a 'no', then.")
                npc<Angry>("court_vidar_ilknot", "How can you possibly get to know them? You can't even hold a conversation with them. They are put here for us to kill: you can't deny that.")
            }
            option("How do you feel about cats?") {
                player<Quiz>("How do you feel about cats?")
                npc<Neutral>("court_vidar_ilknot", "I don't mind them. I prefer dogs, but cats are okay.")
                player<Neutral>("Well, cats can talk and have their own culture. By your reasoning, they would also be a target for H.A.M. hatred.")
                npc<Neutral>("court_vidar_ilknot", "Show me a talking cat and I'll show you a monstrosity. Besides, cats are fuzzy and cute.")
            }
        }
    }

    private suspend fun Player.vidarIncident() {
        choice("Ask about:") {
            option("Would you describe the incident to me?") {
                player<Quiz>("Would you describe the incident to me?")
                npc<Neutral>("court_vidar_ilknot", "We were holding a rally, and the speaker was whipping the crowd into a frenzy. I was keeping an eye on the crowd, being on guard rotation, and heard a call of 'Thief!' from someone in the back row. I grabbed the thief and threw him in one of our jails. We release criminals back to the surface after they've had some time to stew.")
            }
            option("What can you tell me about the allegations that the goblin was beaten?") {
                player<Quiz>("What can you tell me about the allegations that the goblin was beaten?")
                npc<Neutral>("court_vidar_ilknot", "We don't beat anyone, and certainly not a goblin. It wouldn't be...wise, after the recent events with Sigmund. I handled him no more roughly than I would any other low-life thief.")
            }
            option("Was this an unusual occurrence?") {
                player<Quiz>("Was this an unusual occurrence?")
                npc<Neutral>("court_vidar_ilknot", "It was unusual that it was a goblin, but not unusual that someone would steal from us. Somehow the location of our base has been leaked, and any worthless adventurer can infiltrate and steal from us. We take great pleasure in throwing them into jail.")
            }
        }
    }

    private suspend fun Player.vidarItems() {
        choice("Ask about:") {
            option("What items were missing?") {
                player<Quiz>("What items were missing?")
                npc<Neutral>("court_vidar_ilknot", "My fellow H.A.M. members reported the following missing: 1 hatchet, 1 pair of H.A.M. gloves, 1 steel pickaxe, and 1")
                player<Neutral>("That list doesn't exactly match what was found at the scene of the crime.")
                npc<Angry>("court_vidar_ilknot", "He still stole from us! Hundreds of others attempt to steal from us, so they could have made off with the items.")
            }
            option("Was anything of yours missing?") {
                player<Quiz>("Was anything of yours missing?")
                npc<Sad>("court_vidar_ilknot", "Yes, my gloves. They have my initials embroidered on the edges.")
            }
            option("Has anything like this happened before?") {
                player<Quiz>("Has anything like this happened before?")
                npc<Neutral>("court_vidar_ilknot", "You cannot begin to imagine. As soon as I put on the pink robe and bottoms, it feels like there are hands already in my pockets. It's that common.")
            }
        }
    }

    private suspend fun Player.gloves() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: H.A.M. gloves.")
            statement("The Prosecution presents the gloves as evidence.")
            choice("What do you want to say?") {
                option("These gloves were found on Gamdin.") {
                    player<Neutral>("These gloves were found on Gamdin at the crime scene, but don't you think it's convenient that they 'happened' to have been found on him? They would have been worn on the hands of Vidar, and it would have been impossible to steal them without anyone knowing.")
                    CourtTrial.juryDisagrees(this)
                }
                option("They're pink and quite soft.") {
                    player<Neutral>("They're pink and quite soft. A pair of gloves fit for a king - aside from them being pink, of course.")
                    CourtTrial.juryUnsure(this)
                }
                option("All the H.A.M. members have these, as do many of the public.") {
                    player<Neutral>("All the H.A.M. members have these, and the public do as well. They're pink gloves and not exactly hard to come by, particularly as so many people steal from the H.A.M. hideout.")
                    CourtTrial.juryAgrees(this)
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: H.A.M. gloves.")
        choice("What do you want to say?") {
            option("These gloves were found on Gamdin.") {
                player<Neutral>("These gloves were found on Gamdin at the crime scene. You will note that Vidar's initials are embroidered into them, and it's not as if the initials are common. There is no other explanation: these gloves were stolen by Gamdin.")
                CourtTrial.juryAgrees(this)
            }
            option("They're pink and quite soft.") {
                player<Neutral>("They're pink and quite soft. You can see why Gamdin stole these: they make my hands feel like a million gp.")
                CourtTrial.juryUnsure(this)
            }
            option("All the H.A.M. members have these, as do many of the public.") {
                player<Neutral>("All the H.A.M. members have these, goblins have you seen sporting pink gloves? I couldn't name one.")
                CourtTrial.juryDisagrees(this)
            }
        }
    }

    private suspend fun Player.jade() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: A piece of jade.")
            statement("The Prosecution presents the jade as evidence.")
            choice("What do you want to say?") {
                option("Vidar claims this jade was stolen.") {
                    player<Neutral>("Vidar claims this jade was stolen, but it was found on his person at the scene of the crime. This was after Gamdin had already been locked up, so you have to wonder: was the jade really found on Gamdin? Vidar could well have taken the jade himself!")
                    CourtTrial.juryAgrees(this)
                }
                option("There is a fingerprint on this jade.") {
                    player<Neutral>("There is a fingerprint on the jade, and it matches those of Gamdin. Perhaps he was trying to return it to Vidar, after it had been dropped on the ground?")
                    CourtTrial.juryDisagrees(this)
                }
                option("It's a lovely shade of green.") {
                    player<Neutral>("It's a lovely shade of green. It would go for quite a bit on the Grand Exchange, I reckon.")
                    CourtTrial.juryUnsure(this)
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: A piece of jade.")
        choice("What do you want to say?") {
            option("Vidar claims this jade was stolen.") {
                player<Neutral>("Vidar claims the jade was stolen. It may have been found on Vidar, but he's certainly not the culprit; he confiscated it from the thieving cave goblin.")
                CourtTrial.juryDisagrees(this)
            }
            option("There is a fingerprint on this piece of jade.") {
                player<Neutral>("There is a fingerprint on this piece of jade, and it matches those of Gamdin. There is no other explanation for how the goblin's fingerprints could get on an item in a H.A.M. members pocket: he was practising a little pickpocketing.")
                CourtTrial.juryAgrees(this)
            }
            option("It's a lovely shade of green.") {
                player<Neutral>("It's a lovely shade of green. You can see why the cave goblin was so interested in it.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.receipt() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #3: A receipt.")
            statement("The Prosecution presents the receipt as evidence.")
            choice("What do you want to say?") {
                option("The receipt is for an item in Gamdin's possession.") {
                    player<Neutral>("The receipt is for an item in Gamdin's possession: a bronze hatchet. This is proof that he bought at least one of the items. It's logical, then, that he would have bought the others.")
                    CourtTrial.juryAgrees(this)
                }
                option("It's just a bit of trash.") {
                    player<Neutral>("It's a bit of trash I found on the ground. It shows that you can find any item strewn on the floor of the H.A.M. hideout.")
                    CourtTrial.juryUnsure(this)
                }
                option("This could be anyone's receipt.") {
                    player<Neutral>("This could be anyone's receipt for a bronze hatchet. Gamdin likely picked it up as a souvenir for his family, so they could read some surface-human writing.")
                    CourtTrial.juryDisagrees(this)
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #3: A receipt.")
        choice("What do you want to say?") {
            option("The receipt is for an item in Gamdin's possession.") {
                player<Neutral>("The receipt is for an item in Gamdin's possession, a bronze hatchet. It may seem to prove his story, but it's more than likely that he bought it with stolen gp.")
                CourtTrial.juryDisagrees(this)
            }
            option("It's just a bit of trash.") {
                player<Neutral>("It's a bit of trash I found on the ground. It shows that Gamdin litters, as well as steals.")
                CourtTrial.juryUnsure(this)
            }
            option("This could be anyone's receipt.") {
                player<Neutral>("This could be anyone's receipt for a bronze hatchet. It wasn't found on Gamdin, so how can we assume that it is his? Importantly, hundreds of hatchets are bought every hour, so the receipt could be from any of those purchases.")
                CourtTrial.juryAgrees(this)
            }
        }
    }

    private suspend fun Player.prosecuteGamdin() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The H.A.M. Group.") {
                    prosecuteGamdinGroup()
                }
                option("The incident.") {
                    prosecuteGamdinIncident()
                }
                option("The stolen items.") {
                    prosecuteGamdinItems()
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.prosecuteGamdinGroup() {
        choice("Ask about:") {
            option("Do you know who the H.A.M. are?") {
                player<Quiz>("Do you know who the H.A.M. are?")
                npc<Neutral>("court_gamdin", "We know about the H.A.M. in Dorgesh-Kaan. We are taught that they're hideous pink monsters who will not rest until all cave goblins are wiped out.")
                player<Quiz>("But you didn't know that they lived beneath Lumbridge, right?")
                npc<Sad>("court_gamdin", "Not exactly...")
                CourtTrial.juryDisagrees(this)
            }
            option("What were you doing at their base of operations?") {
                player<Quiz>("What were you doing at their base of operations?")
                npc<Neutral>("court_gamdin", "Look, I didn't mean to end up there. I was just exploring Lumbridge and wound up travelling further than I intended when I rested by some stones. That was when I was jumped by the H.A.M.")
                CourtTrial.juryAgrees(this)
            }
            option("How do you feel about humans?") {
                player<Quiz>("How do you feel about humans?")
                npc<Neutral>("court_gamdin", "People seem so friendly, and they get friendlier when you have something of worth to trade with them. It's just the H.A.M. who have a problem with us.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.prosecuteGamdinIncident() {
        choice("Ask about:") {
            option("Would you describe the incident to me?") {
                player<Quiz>("Would you describe the incident to me?")
                npc<Sad>("court_gamdin", "I was in Lumbridge when I strayed a little too near the river. I rested by a pile of stones, I heard a noise behind me and I was dragged into a deep tunnel by someone in pink. They searched my pockets and threw me into a jail Needless to say, the savages interrogated me and beat They thought I was spying, but I really wasn't. What would I have to gain by spying?")
                CourtTrial.juryAgrees(this)
            }
            option("You must have known H.A.M. were in the area. Why'd you go there?") {
                player<Quiz>("You must have known H.A.M. were in the area, from Zanik's stories. Why'd you go there?")
                npc<Neutral>("court_gamdin", "Zanik is my role model, and an idol to so many in Dorgesh- Kaan. We want to follow her path, to find a fraction of the adventure that she found on the surface. I certainly didn't intend to stray that far into H.A.M. territory, but I couldn't resist getting close.")
                CourtTrial.juryUnsure(this)
            }
            option("Did anyone else see you exploring?") {
                player<Quiz>("Did anyone else see you exploring?")
                npc<Neutral>("court_gamdin", "Some of the surface goblins may have seen me, but they were squabbling about the colour of their boots. I tend to travel at night, so you won't find many witnesses.")
                player<Quiz>("Why?")
                npc<Neutral>("court_gamdin", "The sun is so bright up here. Zanik mentions it, but you can never quite prepare yourself. So, I travel at night, to protect my eyes.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.prosecuteGamdinItems() {
        choice("Ask about:") {
            option("Where did you get the items found on you?") {
                player<Quiz>("Where did you get the items found on you?")
                npc<Neutral>("court_gamdin", "I bought them all from the stores in Lumbridge. You can check: they're all for sale there. I obtained them all legally!")
                player<Quiz>("I believe you, but do you have anything to back it up?")
                npc<Neutral>("court_gamdin", "I'm sure I had receipts on me! We cave goblins like to keep precise business records. I can only imagine that they got lost when I was searched and thrown in the H.A.M. jails.")
                CourtTrial.juryUnsure(this)
            }
            option("Where did the H.A.M. gloves come from?") {
                player<Quiz>("Where did the H.A.M. gloves come from?")
                npc<Confused>("court_gamdin", "I don't remember, and I can't imagine how they got in there. I might have found them on the floor of the cells, I guess.")
                player<Quiz>("It seems a little unlikely that you would just pick up Vidar's gloves, Gamdin. Can you think of a better reasons why they would be in your pockets?")
                npc<Quiz>("court_gamdin", "How do you know they're Vidar's?")
                player<Neutral>("His initials are on them, I'rr. afraid, Gamdin. We can't really explain the reason for them being in Gamdin's pockets")
                CourtTrial.juryDisagrees(this)
            }
            option("Why did you want surface items?") {
                player<Quiz>("Why did you want surface items?")
                npc<Neutral>("court_gamdin", "We're still in the early days of the truce between us and you surface dwellers. A few items are beginning to trickle down to Dorgesh-Kaan, mostly from over-priced human traders, but the city is hungry for low-price and high-quality items.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.defendGamdin() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("The H.A.M. Group.") {
                    defendGamdinGroup()
                }
                option("The incident.") {
                    defendGamdinIncident()
                }
                option("The stolen items.") {
                    defendGamdinItems()
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.defendGamdinGroup() {
        choice("Ask about:") {
            option("Do you know who the H.A.M. are?") {
                player<Quiz>("Do you know who the H.A.M. are?")
                npc<Angry>("court_gamdin", "They're despicable people, monsters really. Zanik was too kind on them - she should have led Duke Horacio and the other surface dwellers on a mission to expel them.")
                player<Quiz>("Not exactly objective, are you? It stands to reason that you would want to finish off what Zanik started.")
                CourtTrial.juryAgrees(this)
            }
            option("What were you doing at their base of operations?") {
                player<Quiz>("What were you doing at their base of operations?")
                npc<Neutral>("court_gamdin", "I didn't mean to end up there! It was just a pile of stones. I mean, I knew the H.A.M. had a hideout there or thereabouts, but I didn't think they'd blend in so well.")
                CourtTrial.juryDisagrees(this)
            }
            option("How do you feel about humans?") {
                player<Quiz>("How do you feel about humans?")
                npc<Neutral>("court_gamdin", "It's been a real pleasure to be up here and exploring. Sure, people are initially wary of me, but they soon warm to the idea of talking and trading. It's just the H.A.M. who can't handle me being here.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.defendGamdinIncident() {
        choice("Ask about:") {
            option("Would you describe the incident to me?") {
                player<Quiz>("Would you describe the incident to me?")
                npc<Sad>("court_gamdin", "I was a little off the beaten track, taking rest by a pile of stones. As soon as I got comfortable, my legs were grabbed from beneath me and I was thrown into jail by the pink H.A.M. monsters. They interrogated me and beat me, of course. They thought I was spying on them. It's just like Zanik said in her stories; they are a spiteful and barbaric group.")
                CourtTrial.juryDisagrees(this)
            }
            option("You must have known H.A.M. were in the area. Why'd you go there?") {
                player<Quiz>("You must have known H.A.M. were in the area, based on what Zanik told everyone. Why'd you go there?")
                npc<Neutral>("court_gamdin", "Zanik is worshipped by everyone in Dorgesh-Kaan, so I wanted to walk in her footsteps, see the surface like she saw it. That meant getting close to the H.A.M. hideout, but I had no intention of going in there.")
                player<Neutral>("But you knew they'd attacked her! You were asking for trouble by going anywhere near the place. We can only assume that you wanted the trouble!")
                CourtTrial.juryAgrees(this)
            }
            option("Did anyone else see you exploring?") {
                player<Quiz>("Did anyone else see you exploring?")
                npc<Neutral>("court_gamdin", "Aside from arguing surface goblins and the odd spider, no one would have paid attention to me. I tend to explore at night, you see.")
                player<Quiz>("Why?")
                npc<Neutral>("court_gamdin", "Having eyes suited to the dark means they are particularly unsuited to the light. It stings to be out in the sun, and looking straight at it would render us blind.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.defendGamdinItems() {
        choice("Ask about:") {
            option("Where did you get the items found on you?") {
                player<Quiz>("Where did you get the items found on you?")
                npc<Neutral>("court_gamdin", "Various traders, all in Lumbridge. There's no need to stray to the other towns in Asgarnia and Misthalin, as they're less used to seeing us about the streets. There's no need to risk it.")
                player<Quiz>("Hmm, I found a receipt at the crime scene. Do you recognise it?")
                npc<Happy>("court_gamdin", "That's it! That's the receipt I got when buying the hatchet!")
                player<Neutral>("It could be anyone's receipt! You may claim that it's yours, but the receipt was found on the floor without anything indicating that it was yours.")
                CourtTrial.juryAgrees(this)
            }
            option("Where did the H.A.M. gloves come from?") {
                player<Quiz>("Where did the H.A.M. gloves come from?")
                npc<Confused>("court_gamdin", "The moments before being placed in jail are just a blur. I can only imagine that they were put there, or I picked them up somewhere along the way.")
                player<Neutral>("Hmm, quite a coincidence that you managed to pick up Vidar's gloves.")
                npc<Quiz>("court_gamdin", "Wait, how do you know they're his?")
                player<Neutral>("It doesn't take a genius to figure it out. They have his initials on them.")
                CourtTrial.juryAgrees(this)
            }
            option("Why did you want surface items?") {
                player<Quiz>("Why did you want surface items?")
                npc<Neutral>("court_gamdin", "Surface items are only trickling down to Dorgesh-Kaan, and they are almost universally expensive. I couldn't resist the opportunity to pick up a few souvenirs while I was here.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.prosecuteVidar() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Goblins.") {
                    prosecuteVidarGoblins()
                }
                option("The incident.") {
                    prosecuteVidarIncident()
                }
                option("The stolen items.") {
                    prosecuteVidarItems()
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.prosecuteVidarGoblins() {
        choice("Ask about:") {
            option("How do you feel about goblins?") {
                player<Quiz>("How do you feel about goblins?")
                npc<Angry>("court_vidar_ilknot", "Feel? Aside from feeling that they shouldn't be on this planet, nothing much. We're told that other races have societies, cultures and independent thoughts that we should recognise and respect; but why do I feel disgust and revulsion whenever I'm near them?")
                player<Quiz>("You're not exactly unbiased are you? How can you say that in a court room?")
                CourtTrial.juryAgrees(this)
            }
            option("Do you know any goblins, personally?") {
                player<Quiz>("Do you know any goblins personally?")
                npc<Neutral>("court_vidar_ilknot", "This goblin's the closest I'd ever let myself get to one.")
                player<Quiz>("So, that's a 'no', then. How can you have such strong opinions on goblins when you haven't ever met one?")
                npc<Angry>("court_vidar_ilknot", "Look at them! They are abominations.")
                player<Neutral>("I think that's an opinion shared by only you and your group.")
                CourtTrial.juryAgrees(this)
            }
            option("How do you feel about cats?") {
                player<Quiz>("How do you feel about cats?")
                npc<Neutral>("court_vidar_ilknot", "I'm more of a dog man, but cats are okay, I suppose.")
                player<Neutral>("Well, cats are non-humans that can speak, have their own society and generally fit all your criteria for being a 'monster'.")
                npc<Neutral>("court_vidar_ilknot", "I wouldn't let a monster curl up in my lap, thank-you-very-much.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.prosecuteVidarIncident() {
        choice("Ask about:") {
            option("Would you describe the incident to me?") {
                player<Quiz>("Would you describe the incident to me?")
                npc<Neutral>("court_vidar_ilknot", "We were holding a lecture - 'How Monsters Started the God Wars' - and things were getting animated. I spotted someone unusual moving about the crowd and, sure enough, there was a shout of 'Thief!'. I cuffed the goblin and threw him into the cells, as I was on guard rotation for the day. We released him soon after.")
                player<Quiz>("Are you sure that's all that happened?")
                npc<Angry>("court_vidar_ilknot", "Yes!")
                CourtTrial.juryDisagrees(this)
            }
            option("What can you tell me about the allegations that the goblin was beaten?") {
                player<Quiz>("What can you tell me about the allegations that the goblin was beaten?")
                npc<Neutral>("court_vidar_ilknot", "I wouldn't beat anyone, not even a goblin. We're attracting fewer recruits thanks to the Sigmund incident, so I wouldn't want to contribute to the belief that we're violent.")
                CourtTrial.juryUnsure(this)
            }
            option("Was this an unusual occurrence?") {
                player<Quiz>("Was this an unusual occurrence?")
                npc<Neutral>("court_vidar_ilknot", "What, a goblin entering the H.A.M. hideout? It's the first time I've heard of it, that's for sure. We get wave after wave of thieves down there, but they're almost always human.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.prosecuteVidarItems() {
        choice("Ask about:") {
            option("What items were missing?") {
                player<Quiz>("What items were missing?")
                npc<Neutral>("court_vidar_ilknot", "My fellow H.A.M. members reported the following missing: 1 piece.")
                player<Neutral>("That list doesn't exactly match what was found at the scene of the crime.")
                npc<Neutral>("court_vidar_ilknot", "He still likely stole from us! We get thieved from regularly, so others may have made off with the other items.")
                player<Quiz>("If thieving is rife in the H.A.M. hideout, how can you be sure that Gamdin was the culprit?")
                CourtTrial.juryAgrees(this)
            }
            option("Was anything of yours missing?") {
                player<Quiz>("Was anything of yours missing?")
                npc<Sad>("court_vidar_ilknot", "Yes, my gloves. They have my initials embroidered on the edges. My mother made them for me before she moved on. To Varrock, I mean.")
                player<Quiz>("You mean these gloves?")
                statement("You show the gloves to Vidar.")
                npc<Shock>("court_vidar_ilknot", "Mummy! Those are my gloves!")
                player<Sad>("Ah. I kind of hoped they weren't.")
                CourtTrial.juryDisagrees(this)
            }
            option("Has anything like this happened before?") {
                player<Quiz>("Has anything like this happened before?")
                npc<Neutral>("court_vidar_ilknot", "Thieving yes, goblins no. No matter how hard we try, thieves seem to see us as fair game for stealing, thieving, pickpocketing - that sort of thing. It's hard to know why. Perhaps they feel the courts will be lenient on them if they steal from the 'dreaded' H.A.M.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.defendVidar() {
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Goblins.") {
                    defendVidarGoblins()
                }
                option("The incident.") {
                    defendVidarIncident()
                }
                option("The stolen items.") {
                    defendVidarItems()
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.defendVidarGoblins() {
        choice("Ask about:") {
            option("How do you feel about goblins?") {
                player<Quiz>("How do you feel about goblins?")
                npc<Angry>("court_vidar_ilknot", "What is there to say? I feel anger, irritation and repulsion. We're meant to treat them as equals, as if their society, culture and behaviour is in any way comparable to humans. We are Saradomin's beloved children! How can we possibly see them as anything but the base monsters of Bandos?")
                player<Neutral>("Could you tone it down a little? You are not helping your case.")
                npc<Angry>("court_vidar_ilknot", "I will be heard!")
                CourtTrial.juryDisagrees(this)
            }
            option("Do you know any goblins, personally?") {
                player<Quiz>("Do you know any goblins, personally?")
                npc<Laugh>("court_vidar_ilknot", "Ha! Would you have tea with a dragon? Make small chat with a demon?")
                player<Neutral>("So, that's a 'no', then. Some people might see your opinions as...um...baseless.")
                npc<Angry>("court_vidar_ilknot", "Baseless? We have years of history, all pointing to the warmongering of goblins. They are a disgusting race who will war with themselves if no one else is around.")
                player<Neutral>("You have a right to your opinions, of course.")
                CourtTrial.juryDisagrees(this)
            }
            option("How do you feel about cats?") {
                player<Quiz>("How do you feel about cats?")
                npc<Neutral>("court_vidar_ilknot", "I prefer dogs, but cats are okay.")
                player<Happy>("Fantastic. Members of the Jury, this man has the ability to care for other races.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.defendVidarIncident() {
        choice("Ask about:") {
            option("Would you describe the incident to me?") {
                player<Quiz>("Would you describe the incident to me?")
                npc<Neutral>("court_vidar_ilknot", "We were holding a rally-lecture-thing. It was on the subject of the God Wars, and a few people mentioned that monsters were behind it. Everything got heated, and I saw someone put a hand into another person's pocket. Needless to say, a cry of 'Thief!' soon went up, and I managed to grab him. After a quick search he was thrown into jail, where he was released hours later.")
                player<Neutral>("That seems like a reasonable way to deal with a thief.")
                CourtTrial.juryAgrees(this)
            }
            option("What can you tell me about the allegations that the goblin was beaten?") {
                player<Quiz>("What can you tell me about the allegations that the goblin was beaten?")
                npc<Neutral>("court_vidar_ilknot", "Listen here: it's easy to blame H.A.M. for anything you want. H.A.M. killed my cattle. H.A.M. ruined my harvest. We are scapegoats, because of Sigmund's actions, and the truth is that we have learned from the events and are more realistic in our ambitions. Beating a goblin would be foolish.")
                CourtTrial.juryUnsure(this)
            }
            option("Was this an unusual occurrence?") {
                player<Quiz>("Was this an unusual occurrence?")
                npc<Neutral>("court_vidar_ilknot", "What was unusual? A goblin thieving from us? Sure, that's unusual, mainly as I didn't think they were capable of stealth. Thieving from H.A.M., alas, is not unusual. Any tearaway can have a go at pickpocketing us, as the location of our hideout has become public knowledge.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.defendVidarItems() {
        choice("Ask about:") {
            option("What items were missing?") {
                player<Quiz>("What items were missing?")
                npc<Neutral>("court_vidar_ilknot", "My fellow H.A.M. members reported the following missing: 1 hatchet, 1 pair of H.A.M. gloves, 1 steel pickaxe, and 1 jade piece.")
                player<Neutral>("That list doesn't exactly match what was found at the scene of the crime.")
                npc<Neutral>("court_vidar_ilknot", "There's no surprise there. The floor tends to get strewn with stuff, thanks to the other pickpocketers that are around and about.")
                player<Neutral>("But, of course, the only pickpocketer that matters right now is Gamdin.")
                CourtTrial.juryDisagrees(this)
            }
            option("Was anything of yours missing?") {
                player<Quiz>("Was anything of yours missing?")
                npc<Sad>("court_vidar_ilknot", "Yes, my gloves. They have my initials embroidered on the edges. Mummy did it before she moved on. To Varrock, I mean.")
                player<Quiz>("You mean these gloves?")
                statement("You show the gloves to Vidar.")
                npc<Happy>("court_vidar_ilknot", "Mummy! Yes, yes! Those are my gloves, I am certain of it.")
                player<Neutral>("These were found on Gamdin at the scene of the crime. Why else would they be in his possession? Thievery, I say.")
                CourtTrial.juryAgrees(this)
            }
            option("Has anything like this happened before?") {
                player<Quiz>("Has anything like this happened before?")
                npc<Neutral>("court_vidar_ilknot", "Since Sigmund's...adventures...our hideout's location has been pretty much public knowledge. So, adventurers seem to think that thieving from the H.A.M. is funny, easy or just a way to pass the time.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.prosecutionCase() {
        npc<Neutral>("court_prosecutor", "Members of the Jury, I am going to present you with evidence that decisively proves the H.A.M. Group attacked an innocent traveller because he was a 'monster'. The goblin, Gamdin, was exploring Lumbridge when he was suddenly attacked. The H.A.M. claim that items found on Gamdin were stolen; however, a receipt found at the scene of the crime suggests otherwise.")
        statement("The Prosecution presents the receipt as evidence.")
        npc<Neutral>("court_prosecutor", "It is true that the listed items on the receipt do not match those found on Gamdin. Although Vidar claims a jade was stolen, it was found on his person after Gamdin had been locked up!")
        statement("The Prosecution presents the jade as evidence.")
        npc<Neutral>("court_prosecutor", "The Prosecution calls Vidar.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_prosecutor", "How do you feel about goblins?")
        npc<Angry>("court_vidar_ilknot", "Goblins are nothing but monsters, and monsters are evil. Our 'government' argues that these monsters have a culture, societies and a capability for intelligent thought, so they deserve basic rights. Humans, not monsters, are Saradomin's chosen species! Everything else is an abomination that should be exterminated. Goblins are as good a place to start as any.")
        npc<Quiz>("court_prosecutor", "You're not exactly unbiased, are you? It seems likely that you would persecute and even frame a goblin.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_prosecutor", "The Prosecution calls Gamdin.")
        CourtTrial.stand(this, 1)
        npc<Quiz>("court_prosecutor", "Would you describe the incident to me?")
        npc<Sad>("court_gamdin", "I was exploring near the river in Lumbridge. I rested on some stones, and a trapdoor opened and I was lynched by someone in pink. Suddenly, I was dragged underground and thrown into a jail cell. They interrogated me, beat me, and accused me of spying on them. I wasn't spying! I was just exploring the surface, getting souvenirs for my family and friends.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that's enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_prosecutor", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the H.A.M. Group viciously attacked Gamdin, simply because he was a goblin who strayed into their territory.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_prosecutor", "We can't idly stand by while this group persecutes whomever it deems to be 'evil'. The H.A.M. Group feels that it is not only above the law, but can mete out its own form of justice. We need to send a clear and damning message to them.")
    }

    private suspend fun Player.defenceCase() {
        npc<Neutral>("court_defender", "Members of the Jury, I am going to present you with evidence that decisively proves the H.A.M. Group did no more than protect their private property. The Prosecution has stated that these gloves are quite generic and can be found easily; however, if they had looked more closely, they would have seen that these are not generic gloves, but have Vidar's initials embroidered on them. These were stolen! The Prosecution has mentioned that the stolen jade was found on Vidar's person; however, they fail to mention that Gamdin's fingerprint was also found on the jade! His fingerprint could only have gotten there if he was trying to steal it. The Defence calls Vidar.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_defender", "Would you describe the incident to me?")
        npc<Neutral>("court_vidar_ilknot", "We were holding a rally, which was really quite exciting; the speaker was very eloquent. At any rate, one of the members shouted 'Thief!' and, as I was acting as sanctum head security that day, I grabbed the intruder and locked him in the sanctum cells. We tend to release these criminals after they've had some time to stew. That was all that happened.")
        npc<Neutral>("court_defender", "That seems a reasonable manner of dealing with someone who is stealing from you.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_defender", "The Defence calls Gamdin.")
        CourtTrial.stand(this, 1)
        npc<Quiz>("court_defender", "You must have known the H.A.M. group were in the area, based on what Zanik told your people. Why did you go there?")
        npc<Neutral>("court_gamdin", "I was taking the Zanik pilgrimage, following her trail. I certainly didn't think I'd be openly attacked!")
        npc<Neutral>("court_defender", "But you knew they had attacked Zanik, so it seems plausible that they would do it again. You were seeking out danger.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_defender", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the H.A.M. legally protected their land and belongings.")
        CourtTrial.stand(this, 0)
        npc<Quiz>("court_defender", "We may not agree with their beliefs, but we must treat them as fairly as any others. Someone invaded their home and attempted to steal their belongings: would you have acted any differently?")
    }

    companion object {
        private const val CASE = 15
    }
}

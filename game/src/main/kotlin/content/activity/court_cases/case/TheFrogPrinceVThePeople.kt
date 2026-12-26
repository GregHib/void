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
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * The Frog Prince v. The People. https://runescape.wiki/w/Transcript:The_Frog_Prince_v._The_People
 */
class TheFrogPrinceVThePeople :
    Script,
    CourtCase {

    init {
        CourtTrial.cases[CASE] = this

        npcOperate("Talk-to", "frog_10_frogland") { (target) ->
            if (!target.id.startsWith("court_cell")) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            set("court_interviewed_1", true)
            player<Neutral>("Hello. I'm investigating an allegation that you impersonate royalty in order to get kisses.")
            npc<Neutral>("frog_10_frogland", "It beggars belief how royalty is treated here; however, I shall bend to your customs. You may proceed.")
            var asking = true
            while (asking) {
                choice("Ask about:") {
                    option("The kissing incident.") {
                        player<Quiz>("Can you tell me about the kissing incident?")
                        npc<Neutral>("frog_10_frogland", "Once upon a time, I was cursed to be a frog forever. The only way to undo it was to find a girl and gain her kiss. Being of royal birth in my homeland, I would find a wandering girl and explain who I was, and that I needed a kiss to return to my natural form. Unfortunately, this Flora girl thought a kiss meant we were to get married and she would become a princess. But how can I? I am forbidden from marrying anyone on this plane, and she is but a commoner.")
                        player<Quiz>("If she kissed you, why are you still a frog?")
                        npc<Neutral>("frog_10_frogland", "That is the worst part of it. A kiss only removes the curse for a short while. I do not know how I'll be rid of it for good.")
                    }
                    option("Lineage.") {
                        player<Quiz>("Do you have any proof that you are a prince?")
                        npc<Neutral>("frog_10_frogland", "I have my crown, do I not? Anyway, royalty does not need to prove itself, it is in the blood.")
                    }
                    option("Dress.") {
                        player<Quiz>("You gave the dress to Flora, after the kissing incident, didn't you? I believe you referred to it as a 'princess dress'?")
                        npc<Neutral>("frog_10_frogland", "It is customary in my country to give a gift to those who help you. I never referred to it as a 'princess dress'. I simply sent one of my minions to get a gift for Flora.")
                        player<Quiz>("So, where did the princess dress come from?")
                        npc<Neutral>("frog_10_frogland", "I believe it was one of your 'fancy dress' shops.")
                        player<Quiz>("So you didn't intend it to mean you were getting married?")
                        npc<Neutral>("frog_10_frogland", "Of course not!")
                    }
                    option("I don't have any more questions.") {
                        player<Neutral>("I don't have any more questions.")
                        asking = false
                    }
                }
            }
        }

        npcOperate("Talk-to", "court_flora") { (target) ->
            if (!target.id.startsWith("court_cell")) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            set("court_interviewed_2", true)
            npc<Quiz>("court_flora", "What do you want?")
            player<Neutral>("I need to ask you some questions about your case against the Frog Prince.")
            npc<Neutral>("court_flora", "Prince? Ha!")
            var asking = true
            while (asking) {
                choice("Ask about:") {
                    option("The kissing incident.") {
                        player<Quiz>("Can you tell me about the kissing incident?")
                        npc<Neutral>("court_flora", "I was minding my own business, doing my chores, when frogs started hopping out of my mop bucket! They were ribbiting that the Frog Prince wanted to speak with me. So, I went with 'em and this frog in a crown told me he was a prince, that he'd marry me and take me away from this dreary life, if only I'd give him a kiss.")
                        player<Quiz>("Did he really say all that?")
                        npc<Neutral>("court_flora", "I may not have it word-for-word, but that's what he meant.")
                        player<Quiz>("If you did kiss him, why is he still a frog?")
                        npc<Neutral>("court_flora", "Exactly! He must scam kisses from every unsuspecting girl. He can't really be a human; that prince thing is just a chat-up line.")
                    }
                    option("Royalty.") {
                        player<Quiz>("What gave you the idea that he was a prince and that he'd marry you?")
                        npc<Quiz>("court_flora", "Well, he said he was a prince, and there's that crown on his head. Also, after I kissed him, he gave me this princess dress! It doesn't get much clearer than that does it?")
                        player<Neutral>("Well, actually it does. A proper proposal would have made it a whole lot clearer.")
                    }
                    option("Marriage.") {
                        player<Quiz>("Why are you so bent on marrying him?")
                        npc<Quiz>("court_flora", "I spend all day weeding: weeding the farm patches, weeding my garden, weeding my house of all the weeds I accidentally dragged in when weeding. It's a dull life. Who wouldn't want to be a princess?")
                        player<Quiz>("But he's a frog! You don't really want to marry a frog, do you?")
                        npc<Neutral>("court_flora", "If he's a prince, I don't care! It can't be worse than weeding.")
                    }
                    option("Why are you in jail?") {
                        player<Neutral>("I know why the frog is in jail, but why are you? You're the one accusing him of a crime.")
                        npc<Neutral>("court_flora", "The Judge felt if I was foolish enough to want to marry a frog, I might wander off with any old fool that came along. So he said I needed to stay here until the court date.")
                        player<Neutral>("That's not the nicest thing to say, but I see what he means.")
                    }
                    option("I don't have any more questions.") {
                        player<Neutral>("I don't have any more questions.")
                        asking = false
                    }
                }
            }
        }

        npcOperate("Talk-to", "court_arresting_officer") { (target) ->
            if (!target.id.startsWith("court_cell")) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            set("court_interviewed_3", true)
            player<Neutral>("Hi, I need to ask some questions about the Frog Prince case.")
            npc<Neutral>("court_arresting_officer", "Well, I was the arresting officer, so I'd be a good person to ask.")
            var asking = true
            while (asking) {
                choice("Ask about:") {
                    option("The kissing incident.") {
                        player<Quiz>("What do you know about the kissing incident that led to the frog's arrest?")
                        npc<Neutral>("court_arresting_officer", "Only what's in the case report. I had heard other reports of frogs appearing and asking for kisses, though.")
                        player<Quiz>("Do you think there's any truth to these stories?")
                        npc<Neutral>("court_arresting_officer", "I think so. The Mysterious Old Man mentioned that he wasn't surprised the frog was being arrested.")
                    }
                    option("The arrest.") {
                        player<Quiz>("Could you tell me about the arrest?")
                        npc<Neutral>("court_arresting_officer", "Certainly. The frog was living in a cave, inaccessible from normal routes.")
                        player<Quiz>("How did you manage to arrest him?")
                        npc<Neutral>("court_arresting_officer", "The Mysterious Old Man lent us a hand. He was able to locate the frog, and got a few of us in there to arrest him.")
                        player<Quiz>("So, the frog lives on another plane of reality?")
                        npc<Neutral>("court_arresting_officer", "It would appear so, yes.")
                        player<Quiz>("Would you consider where he lives to be a kingdom and him to be the ruler?")
                        npc<Neutral>("court_arresting_officer", "Yes, I would actually. All the frogs in the cavern treat him as their leader. They also call him 'Prince', and 'Your Highness'.")
                    }
                    option("I don't have any more questions.") {
                        player<Neutral>("I don't have any more questions.")
                        asking = false
                    }
                }
            }
        }
    }

    override fun evidence(player: Player) = listOf("Princess dress.")

    // Only interviewed witnesses can be called; with none, all are listed so the judge can say why they can't be heard.
    override fun witnesses(player: Player): List<String> {
        val all = listOf("Frog Prince", "Flora", "Arresting officer")
        return all.filterIndexed { index, _ -> player["court_interviewed_${index + 1}", false] }.ifEmpty { all }
    }

    override suspend fun Player.opening() {
        player<Neutral>("Members of the Jury, I am going to present you with evidence that decisively proves the alleged 'Prince' is in fact a devious frog, with no royal lineage, who lied to the victim in order to get a kiss.")
    }

    override suspend fun Player.present(index: Int) {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen, if I could draw your attention to the Prosecution Evidence #1: A princess dress.")
            statement("The Prosecution presents the dress as evidence.")
            player<Neutral>("I present the so-called 'princess' dress, given to Flora for services rendered. What was the poor girl to think, except that, by kissing the frog, she would become a princess? Clearly the frog was trying to misdirect her with false promises.")
        } else {
            player<Neutral>("Ladies and Gentlemen, I believe the Prosecution has misconstrued the intention of the dress. My client was only trying to be generous, offering Flora a gift in exchange for her help. The misinterpretation is all on her side. It is not my client's fault that she mistook a simple gift for a marriage proposal.")
        }
        CourtTrial.juryAgrees(this)
    }

    override suspend fun Player.examine(index: Int) {
        if ((1..3).none { get("court_interviewed_$it", false) }) {
            CourtTrial.stand(this, 0)
            npc<Quiz>("court_judge", "You haven't interviewed anyone. That's going to make it hard for you to ask them pertinent questions, don't you think?")
            return
        }
        val side = if (CourtCases.prosecuting(this)) "Prosecution" else "Defence"
        when (witnesses(this)[index - 1]) {
            "Frog Prince" -> {
                CourtTrial.stand(this, 1)
                player<Neutral>("The $side calls the Frog Prince.")
                frogPrince()
            }
            "Flora" -> {
                CourtTrial.stand(this, 2)
                player<Neutral>("The $side calls Flora.")
                flora()
            }
            else -> {
                CourtTrial.stand(this, 3)
                player<Neutral>("The $side calls Arresting officer.")
                arrestingOfficer()
            }
        }
    }

    private suspend fun Player.frogPrince() {
        if (CourtCases.prosecuting(this)) {
            var asking = true
            while (asking) {
                choice("Ask about:") {
                    option("The kissing incident.") {
                        player<Quiz>("Can you tell us about the kissing incident?")
                        npc<Neutral>("court_frog", "Once upon a time, I was cursed to be a frog forever. The only way to undo it was to find a girl and gain her kiss. Being of royal birth in my homeland, I would find a wandering firl and explain who I was, and that I needed a kiss to return to my natural form. Unfortunately, this Flora girl thought a kiss meant we were to get married and she would become a princess. But how can I? I am forbidden from marying anyone on this plane, and she is but a commoner.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("Royal lineage") {
                        player<Quiz>("Do you have any proof that you are a prince?")
                        npc<Neutral>("court_frog", "I have my crown, do I not? Anyway, royalty does not need to prove itself, it is in the blood.")
                        player<Neutral>("Well, I might put on a crown too. That way I can be royal as well.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("The dress.") {
                        player<Quiz>("You gave the dress to Flora, after the kissing incident, didn't you? I believe you referred to it as a 'princess dress'?")
                        npc<Neutral>("court_frog", "It is customary in my country to give a gift to those who help you. I never referred to it as a 'princess dress'. I simply sent one of my minions to get a gift for Flora.")
                        player<Quiz>("So, where did the princess dress come from?")
                        npc<Neutral>("court_frog", "I believe it was one of your 'fancy dress' shops.")
                        player<Quiz>("So you didn't intend it to mean you were getting married?")
                        npc<Neutral>("court_frog", "Of course not!")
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
                option("The kissing incident.") {
                    player<Quiz>("Can you tell us about the kissing incident?")
                    npc<Neutral>("court_frog", "Once upon a time, I was cursed to be a frog forever. The only way to undo it was to find a girl and gain her kiss. Being of royal birth in my homeland, I would find a wandering girl and explain who I was, and that I needed a kiss to return to my natural form. Unfortunately, this Flora girl thought a kiss meant we were to get married and she would become a princess. But how can I? I am forbidden from marrying anyone on this plane, and she is but a commoner.")
                    CourtTrial.juryUnsure(this)
                }
                option("Royal lineage.") {
                    player<Quiz>("Do you have any proof you are a prince?")
                    npc<Neutral>("court_frog", "I have my crown, don't I? Anyway, royalty doesn't need to prove itself, it's in the blood!")
                    player<Neutral>("Hmm, that's not how it works in this plane of existence.")
                    CourtTrial.juryDisagrees(this)
                }
                option("The dress.") {
                    player<Quiz>("You gave a dress to Flora, after the kissing incident, didn't you? I believe you referred to it as a 'princess dress'?")
                    npc<Neutral>("court_frog", "It is customary in my country to give a gift to those who help you. I never referred to it as a 'princess dress'. I simply sent one of my minions to get a gift for Flora.")
                    player<Quiz>("So, where did the Princess Dress come from?")
                    npc<Neutral>("court_frog", "I believe it was one of your 'fancy dress' shops.")
                    player<Quiz>("So, you didn't intend it to mean you were getting married?")
                    npc<Neutral>("court_frog", "Of course not!")
                    CourtTrial.juryAgrees(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.flora() {
        if (CourtCases.prosecuting(this)) {
            var asking = true
            while (asking) {
                choice("Ask about:") {
                    option("The kissing incident.") {
                        player<Quiz>("Could you tell us about the kissing incident?")
                        npc<Neutral>("court_flora", "I was minding my own business, doing my chores, when frogs started hopping out of my mop bucket! They were ribbiting that the Frog Prince wanted to speak with me. So, I went with 'em and this frog in a crown told me he was a prince, that he'd marry me and take me away from this dreary life, if only I'd give him a kiss.")
                        player<Quiz>("Did he really say all that?")
                        npc<Neutral>("court_flora", "I may not have it word-for-word, but that's what he meant.")
                        player<Neutral>("You don't seem too sure about your story, Flora.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("Princess dress.") {
                        player<Quiz>("I believe the frog gave you something after kissing him. Can you tell us what it was?")
                        npc<Quiz>("court_flora", "He gave me this white gown and called it a 'princess dress'. It doesn't get much clearer that we were going to get married, does it?")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Marriage.") {
                        player<Quiz>("Why are you so bent on marrying him?")
                        npc<Quiz>("court_flora", "I spend all day weeding: weeding the farm patches, weeding my garden, weeding my house of all the weeds I accidentally dragged in when weeding. It's a dull life. Who wouldn't want to be a princess?")
                        player<Quiz>("But he's a frog! You don't really want to marry a frog, do you?")
                        npc<Neutral>("court_flora", "If he's a prince, I don't care! It can't be worse than weeding.")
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
                option("The kissing incident.") {
                    player<Quiz>("Could you tell us about the kissing incident?")
                    npc<Neutral>("court_flora", "I was minding my own business, doing my chores, when frogs started hopping out of my mop bucket! They were ribbiting that the Frog Prince wanted to speak with me. So, I went with 'em and this frog in a crown told me he was a prince, that he'd marry me and take me away from this dreary life, if only I'd give him a kiss.")
                    player<Quiz>("Did he really say all that?")
                    npc<Neutral>("court_flora", "I may not have it word-for-word, but that's what he meant.")
                    player<Quiz>("So, you're admitting that he didn't say all of that?")
                    npc<Neutral>("court_flora", "I said I didn't get it word-for-word. He really did imply that he'd take me away, though.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Princess dress.") {
                    player<Quiz>("I believe the frog gave you something after kissing him. Can you tell us what it was?")
                    npc<Quiz>("court_flora", "He gave me this white gown and called it a 'princess dress'. It doesn't get much clearer that we were going to get married, does it?")
                    player<Neutral>("Actually, it does. A verbal or written proposal would have made it very clear, but, as of yet, there is no proof he said that anything of the sort.")
                    CourtTrial.juryAgrees(this)
                }
                option("Marriage.") {
                    player<Quiz>("Why are you so bent on marrying him?")
                    npc<Quiz>("court_flora", "I spend all day weeding: weeding the farm patches, weeding my garden, weeding my house of all the weeds I accidentally dragged in when weeding. It's a dull life. Who wouldn't want to be a princess?")
                    player<Quiz>("But he's a frog! You don't really want to marry a frog, do you?")
                    npc<Neutral>("court_flora", "If he's a prince, I don't care! It can't be worse than weeding.")
                    CourtTrial.juryUnsure(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.arrestingOfficer() {
        if (CourtCases.prosecuting(this)) {
            var asking = true
            while (asking) {
                choice("Ask about:") {
                    option("The kissing incident.") {
                        player<Quiz>("What do you know about the kissing incident that led to the frog's arrest?")
                        npc<Neutral>("court_arresting_officer", "Only what's in the case report. I had head other reports of frogs appearing and asking for kisses, though.")
                        player<Quiz>("Do you think there's any truth to these stories?")
                        npc<Neutral>("court_arresting_officer", "I think so. The Mysterious Old Man mentioned that he wasn't surprised the frog was being arrested.")
                        player<Neutral>("That certainly confirms Flora's suspicion of the frog being a scammer.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("The Arrest.") {
                        player<Quiz>("Could you tell us about the arrest, please?")
                        npc<Neutral>("court_arresting_officer", "Certainly. He was living in a cave, inaccessible from normal routes.")
                        player<Quiz>("How did you manage to arrest him?")
                        npc<Neutral>("court_arresting_officer", "The Mysterious Old Man lent us a hand and got a few of us in there to arrest him.")
                        player<Quiz>("So, the frog does in fact live on another plane of reality?")
                        npc<Neutral>("court_arresting_officer", "It would appear so, yes.")
                        player<Quiz>("Would you consider where he lives to be a kingdom and him to be the ruler?")
                        npc<Neutral>("court_arresting_officer", "Yes, I would actually. All the frogs in the cavern treat him as their leader. They also call him 'Prince', and 'Your Highness'.")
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
                option("The kissing incident.") {
                    player<Quiz>("What do you know about the kissing incident that led to the frog's arrest?")
                    npc<Neutral>("court_arresting_officer", "Only what's in the case report. I had heard other reports of frogs appearing and asking for kisses, though.")
                    player<Quiz>("Do you think there's any truth to these stories?")
                    npc<Neutral>("court_arresting_officer", "I think so. The Mysterious Old Man mentioned that he wasn't surprised the frog was being arrested.")
                    CourtTrial.juryDisagrees(this)
                }
                option("The Arrest.") {
                    player<Quiz>("Could you tell me about the arrest?")
                    npc<Neutral>("court_arresting_officer", "Certainly. He was living in a cave, inaccessible from normal routes.")
                    player<Quiz>("How did you manage to arrest him?")
                    npc<Neutral>("court_arresting_officer", "The Mysterious Old Man lent us a hand and got a few of us in there to arrest him.")
                    player<Quiz>("So, the frog does in fact live on another plane of reality?")
                    npc<Neutral>("court_arresting_officer", "It would appear so, yes.")
                    player<Quiz>("Would you consider where he lives to be a kingdom and him to be the ruler?")
                    npc<Neutral>("court_arresting_officer", "Yes, I would actually. All the frogs in the cavern treat him as their leader. They also call him 'Prince' and 'Your Highness'.")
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
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is a fraud whose aim in life is to mislead and scam others. Flora was promised royalty, but she only became princess of her own disappointment. Whenever I'm promised land, wealth and power in exchange for a kiss from an animal, I expect that promise to be kept.")
            } else {
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that the Defendant lies about his past and uses it to scam others. Poor Flora was scammed into giving the Frog Prince a kiss. She could have got any number of frog-based diseases, like gooey green-eye.")
            }
            npc<Neutral>("court_judge", "Very well. Now, the Defence may present their case.")
            return
        }
        if (verdict == Verdict.Won) {
            player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regard to these crimes. It's hard to recall a case where an act of such generosity has led to someone being taken to court. My client is a stranger from a strange land. He does not understand our customs and made something that we consider to be a mistake. Still, he meant no harm! Surely we can all sympathise with his situation.")
        } else {
            player<Neutral>("Ladies and Gentlemen of the Jury, I have shown that my client is, er, a friend to gullible women everywhere. My client didn't take the time to understand our customs. That makes him a little lazy, but not a criminal.")
        }
        npc<Neutral>("court_judge", "I believe we've heard enough.")
    }

    override suspend fun Player.opposition() {
        if (CourtCases.prosecuting(this)) {
            defence()
            return
        }
        npc<Neutral>("court_prosecutor", "Members of the Jury, I am going to present you with evidence that decisively proves the alleged 'Prince' is in fact a devious frog, with no royal lineage, who lied to the victim in order to get a kiss. First, I present the so-called 'princess' dress given to Flora for services rendered. What was the poor girl to think, except that, by kissing the frog, she would become a princess? Clearly the frog was trying to misdirect her with false promises.")
        statement("The Prosecution presents the dress as evidence.")
        npc<Neutral>("court_prosecutor", "I would now like to call a witness. The Prosecution calls Flora.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_prosecutor", "I believe the frog gave you something after kissing him. Can you tell us what it was?")
        npc<Quiz>("court_flora", "He gave me this white gown and called it a 'princess dress'. It doesn't get much clearer that we were going to get married, does it?")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_prosecutor", "The Prosecution calls the arresting officer.")
        CourtTrial.stand(this, 3)
        npc<Quiz>("court_prosecutor", "You arrested the alleged prince. Could you tell us about the arrest, please?")
        npc<Neutral>("court_arresting_officer", "Certainly. He was living in a cave, inaccessible from normal routes. Fortunately, the Mysterious Old Man helped us to locate him.")
        npc<Quiz>("court_prosecutor", "So, he does in fact live on another plane of reality?")
        npc<Neutral>("court_arresting_officer", "It would appear so, yes.")
        npc<Quiz>("court_prosecutor", "Would you consider where he lives to be a kingdom and him to be the ruler?")
        npc<Neutral>("court_arresting_officer", "Yes, I would actually. All the frogs in the cavern treat him as their leader. They also call him 'Prince' and 'Your Highness'.")
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_prosecutor", "Ladies and Gentlemen of the Jury, I have presented evidence that proves that the Defendant is a fraud, whose aim in life is to mislead and scam others.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_prosecutor", "Flora was promised royalty, but she only became princess of her own disappointment. Personally, when I'm promised land, wealth and power in exchange for a kiss from an animal, I expect that promise to be kept.")
    }

    private suspend fun Player.defence() {
        npc<Neutral>("court_defender", "Members of the Jury, I am going to present you with evidence that decisively proves the Frog Prince is innocent. If I could refer you to the Prosecution's evidence, the princess dress. It seems that my client was only trying to be generous, offering Flora a gift in exchange for her help. The misinterpretation is all on her side. It is not my client's fault that she mistook a simple gift for a marriage propsal. The Defence calls the arresting officer.")
        CourtTrial.stand(this, 3)
        npc<Quiz>("court_defender", "You arrested the Frog Prince. Could you tell us about it, please?")
        npc<Neutral>("court_arresting_officer", "Certainly. He was living in a cave, inaccessible from normal routes. Fortunately, the Mysterious Old Man helped us to locate him.")
        npc<Quiz>("court_defender", "So, he does in fact live on another plane of reality?")
        npc<Neutral>("court_arresting_officer", "It would appear that way, yes.")
        npc<Quiz>("court_defender", "Would you consider where he lives to be a kingdom and him to be the ruler?")
        npc<Neutral>("court_arresting_officer", "Yes, I would actually. All the frogs in the cavern treat him as their leader. They also call him 'Prince' and 'Your Highness'.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_defender", "The Defence calls Flora.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_defender", "I believe the frog gave you something after kissing him. Can you tell us what it was?")
        npc<Quiz>("court_flora", "He gave me this white gown and called it a 'princess dress'. It doesn't get much clearer that we were going to get married, does it?")
        npc<Neutral>("court_defender", "Actually, it does. A verbal or written proposal would have made it very clear but, as of yet, there is no proof he said anything of the sort.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_defender", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regard to these crimes.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_defender", "My client has the misfortune of living with a curse. He asked for a little sympathy and help, and in return he got a lawsuit! If anyone is guilty here, it is Flora for attempting to slur the good name of my client.")
    }

    companion object {
        private const val CASE = 7
    }
}

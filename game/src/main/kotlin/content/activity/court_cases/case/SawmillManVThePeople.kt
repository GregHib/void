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
 * Sawmill Man v. The People.
 * https://runescape.wiki/w/Transcript:Sawmill_Man_v._The_People
 */
class SawmillManVThePeople :
    Script,
    CourtCase {

    init {
        CourtTrial.cases[CASE] = this

        npcOperate("Talk-to", "court_sawmill_operator") {
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            interviewBill()
        }

        npcOperate("Talk-to", "court_will") {
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            interviewWill()
        }

        npcOperate("Talk-to", "estate_agent") { (target) ->
            if (!target.id.startsWith("court_cell")) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            interviewEstateAgent()
        }
    }

    override fun evidence(player: Player) = listOf("File 1.", "File 2.")

    override fun witnesses(player: Player) = listOf("Bill - sawmill owner.", "Will - sawmill worker.", "Estate agent.")

    override suspend fun Player.opening() {
        player<Neutral>("Thank you, Your Honour. Members of the Jury, I am going to present you with evidence that decisively proves that Bill, the sawmill owner, monopolised the lumber industry and actively prevented any competition.")
    }

    override suspend fun Player.present(index: Int) {
        when (index) {
            1 -> patent()
            2 -> letter()
        }
    }

    override suspend fun Player.examine(index: Int) {
        when (index) {
            1 -> {
                player<Neutral>("The ${side()} calls Bill.")
                examineBill()
            }
            2 -> {
                player<Neutral>("The ${side()} calls Will.")
                examineWill()
            }
            3 -> {
                player<Neutral>("The ${side()} calls the Estate Agent.")
                examineEstateAgent()
            }
        }
    }

    private fun Player.side() = if (CourtCases.prosecuting(this)) "Prosecution" else "Defence"

    private suspend fun Player.interviewBill() {
        player<Neutral>("I need to ask some questions about the charges against you for unfair trade.")
        npc<Neutral>("court_sawmill_operator", "Okay, okay, get on with it.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Can you tell me about your sawmill business?") {
                    player<Quiz>("Can you tell me about your sawmill business?")
                    npc<Neutral>("court_sawmill_operator", "I started it up about three years ago. I saw that there was an opportunity to provide the people of Gielinor with quality building supplies. My mill's lot was in an empty and derelict area south of the Wilderness, so I managed to get it at a low price. Since then it's expanded, and I have three full-time workers and some work experience kids that come and go.")
                    player<Quiz>("You're the only lumber mill in all of Gielinor, is that correct?")
                    npc<Neutral>("court_sawmill_operator", "That's right! No one can compete with my prices or efficiency. I was a bit worried when the Grand Exchange opened, but sales haven't slowed down one jot.")
                }
                option("What can you tell me about Will, your worker?") {
                    player<Quiz>("What can you tell me about Will, your worker?")
                    npc<Quiz>("court_sawmill_operator", "I took Will in as a young lad and trained him up. He's been a good worker, until he got it in his head that he'd learned all he could, and wanted to go off to start his own business. I just don't understand it. Whatever happened to loyalty?")
                    player<Quiz>("Did you try talking to him about it?")
                    npc<Neutral>("court_sawmill_operator", "I did, but he didn't want to hear a word. He made me so angry that I wanted to do anything to stop him.")
                }
                option("Did you try to stop Will from opening his own business?") {
                    player<Quiz>("Did you try to stop Will from opening his own business?")
                    npc<Neutral>("court_sawmill_operator", "Look, I know what you're getting at, but I was just preventing him from stealing the trade secrets that I worked hard to develop. He learned everything he knows from me and my mill, and now he wants to use that knowledge to undercut me and put me out of business. It's not right.")
                }
                option("Why are you both in jail?") {
                    player<Quiz>("Why are you both in jail?")
                    npc<Neutral>("court_sawmill_operator", "When Will brought suit against me, I counter-sued. So, both of us are accused of crimes and have to remain here until our day in court. This is a horrible time for a small business man, like myself, as I lose money every day I'm in here.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.interviewWill() {
        player<Neutral>("I need to ask you some questions about the monopoly case.")
        npc<Neutral>("court_will", "Fine, let's get it over with.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("Did you help Bill build his Supersteady Plankmaking machine?") {
                    player<Quiz>("Did you help Bill to build his Supersteady Plankmaking machine?")
                    npc<Neutral>("court_will", "Help him? I designed it! I'm a natural with machines.")
                    player<Quiz>("Were you planning on using the same machine when you started your own business?")
                    npc<Quiz>("court_will", "Well, yeah. It was my idea, so why shouldn't I?")
                }
                option("What was it like working at the mill?") {
                    player<Quiz>("What was it like working at the mill?")
                    npc<Neutral>("court_will", "It was great at first, working with the machines and learning new skills, but I got tired of just being a 'worker'. I wanted to be my own boss.")
                    player<Quiz>("What about your co-workers? Do you get on with them?")
                    npc<Neutral>("court_will", "Oh, Phil and Jill are okay. We've seen some good times, although Jill is quite aloof. She thinks we shouldn't hang out, as she's the overseer.")
                }
                option("Could you tell me about trying to start your own business?") {
                    player<Quiz>("Could you tell me about trying to start your own business?")
                    npc<Neutral>("court_will", "Well, the management structure is pretty flat at the sawmill, so I was never going to get promoted. That made me think: 'why can't I have my own mill?'. So, I saved up money and started looking for locations. I wanted to take it far from Bill's mill, so I wasn't stealing his business, and Taverley seemed a decent distance away. But, everytime I tried to buy land, 'someone' had already put in a greater bid. The estate agent finally admitted that it was Bill. That's when I decided to bring in the law to sort it out.")
                }
                option("Why are you both in jail?") {
                    player<Quiz>("Why are you both in jail?")
                    npc<Neutral>("court_will", "When I brought suit against Bill, he counter-sued. So, we're both here, waiting for the issue to get resolved.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.interviewEstateAgent() {
        player<Quiz>("What are you here for?")
        npc<Neutral>("estate_agent", "I'm a witness in this case, so I have to remain here for questioning. They ran out of jail cells, so I'm just admiring the architecture of the courthouse. I could do wonders with this place.")
        player<Neutral>("I have some question for you.")
        var asking = true
        while (asking) {
            choice("Ask about:") {
                option("You were finding land for Will, right?") {
                    player<Quiz>("You were finding land for Will, right?")
                    npc<Neutral>("estate_agent", "Yes, Will commissioned me to find somewhere cheap and away from the sawmill.")
                    player<Quiz>("What happened?")
                    npc<Neutral>("estate_agent", "Well, Bill and I go a long way back. He started up his business when I did and we keep in touch; so I may have mentioned to him that Will was looking for land, which sent Bill into a rage! He insisted that I inform him of any  offers that Will made, so he could outbid him.")
                    player<Quiz>("You agreed to that?")
                    npc<Neutral>("estate_agent", "I had to! Bill could put me out of business if he cuts off my customers' supply of planks.")
                }
                option("What can you tell me about Bill's business?") {
                    player<Quiz>("What can you tell me about Bill's business?")
                    npc<Neutral>("estate_agent", "Bill started his business shortly after I started mine; it was a good match, since I was selling plots of land and he was selling the tools to improve them. We've made a great deal of money in the last few years.")
                    player<Neutral>("You both certainly know how to make a profit.")
                }
                option("What can you tell me about Bill and Will?") {
                    player<Quiz>("What can you tell me about Bill and Will?")
                    npc<Neutral>("estate_agent", "They were like father and son. I'm sure Bill would have been more reasonable if Will had talked to him about it. Nobody needed to get dragged to court.")
                    npc<Neutral>("estate_agent", "It's very bad for business.")
                }
                option("I don't have any more questions.") {
                    player<Neutral>("I don't have any more questions.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.patent() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: A patent filed by Bill for his Supersteady Plankmaker machine.")
            statement("The Prosecution presents the patent as evidence.")
            choice {
                option("This patent demonstrates Bill's obsessive control.") {
                    player<Neutral>("This patent demonstrates Bill's need to control his company and employees. I can't imagine working somewhere where I was so distrusted.")
                    CourtTrial.juryAgrees(this)
                }
                option("This patent demonstrates Bill's caution in protecting his ideas.") {
                    player<Neutral>("This patent demonstrates Bill's caution in protecting his ideas and his business. It shows that he wants to keep a tight, iron grip on his profits.")
                    CourtTrial.juryDisagrees(this)
                }
                option("What is a patent?") {
                    player<Neutral>("Does anyone here know what a patent is? I've heard of patent leather, but that can't be the same thing.")
                    CourtTrial.juryUnsure(this)
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: A patent filed by Bill for his Supersteady Plankmaker machine.")
        choice {
            option("This patent demonstrates Bill's obsessive control.") {
                player<Neutral>("This patent demonstrates Bill's obsessive control, but he was proven absolutely right by Will's actions! If Bill hadn't put a patent down for the machine, Will would have been free to steal it.")
                CourtTrial.juryDisagrees(this)
            }
            option("This patent demonstrates Bill's caution in protecting his ideas.") {
                player<Neutral>("This patent demonstrates Bill's caution in protecting his ideas and his business secrets. Any prudent business owner would do the same, or face ruin from industrial spies.")
                CourtTrial.juryAgrees(this)
            }
            option("What is a patent?") {
                player<Quiz>("I have absolutely no idea what a patent is. Are they patients with no eyes?")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.letter() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: A letter from Bill to the estate agent.")
            statement("The Prosecution presents the letter as evidence.")
            choice {
                option("This is a letter from one friend to another.") {
                    player<Neutral>("This is a letter from one friend to another. We really shouldn't read it, since that would be a breach of privacy.")
                    CourtTrial.juryUnsure(this)
                }
                option("This letter doesn't prove any underhanded dealings.") {
                    player<Quiz>("This letter doesn't prove any underhanded dealings. But it does show is that both the estate agent and Bill will do anything for a profit, right?")
                    CourtTrial.juryDisagrees(this)
                }
                option("This letter proves that there were underhanded dealings.") {
                    player<Neutral>("This letter proves that Bill and the estate agent conspired to prevent Will from competing. The concern about trade secrets covers up a blatant disregard for fair-trade laws. Bill doesn't seem too bothered about forcing the estate agent to sharing HIS trade secrets.")
                    CourtTrial.juryAgrees(this)
                }
            }
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: A letter from Bill to the estate agent.")
        choice {
            option("This is a letter from one friend to another.") {
                player<Neutral>("This is a letter from one friend to another. It's private and reveals nothing that contributes to the Prosecution or Defence's case. We should really ignore it.")
                CourtTrial.juryUnsure(this)
            }
            option("This letter doesn't prove any underhanded dealings.") {
                player<Neutral>("This letter doesn't disclose any underhanded dealings at all. It's vague about the kind of action that Bill plans to take, and shows, if anything, that Bill was right to be concerned about his apprentice.")
                CourtTrial.juryAgrees(this)
            }
            option("This letter proves that there were underhanded dealings.") {
                player<Neutral>("This letter may look underhand and unfair, but it doesn't contain anything illegal. It's just two friends organising the downfall of a young businessman, that's all.")
                CourtTrial.juryDisagrees(this)
            }
        }
    }

    private suspend fun Player.examineBill() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("Can you tell me about your sawmill business?") {
                        player<Quiz>("Can you tell me about your sawmill business?")
                        npc<Neutral>("court_sawmill_operator", "I started it about three years ago. There was a gap in the market for high quality building supplies and the like, so I bought up some cheap, barren land and built the only lumberyard in RuneScape. At the start it was just me, but we've already upsized to three workers and the odd work placement.")
                        player<Quiz>("Are you making a decent profit?")
                        npc<Neutral>("court_sawmill_operator", "We keep expanding! We opened one sawmill to the public recently, and plan to add to our workforce in the future. There was a time when I would worry about the Grand Exchange, but that time's gone.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("What can you tell me about Will, your worker?") {
                        player<Quiz>("What can you tell me about Will, your worker?")
                        npc<Quiz>("court_sawmill_operator", "I took Will on as a favour to a friend, as I'd heard word that he was a bit of a troublemaker. Over the years, he's calmed down and become the best sawmill worker in the mill, no doubt about that. But I trained him, and I invested in him. Whatever happened to loyalty?")
                        player<Quiz>("Did you try talking to him about it?")
                        npc<Neutral>("court_sawmill_operator", "I did, but he'd already made his mind up. I got so angry that I could barely speak. I've tried to speak to him since then, but he's refused to communicate.")
                        player<Neutral>("Oh. Well, that's actually quite...diplomatic of you.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("Did you try to stop Will from opening his own business?") {
                        player<Quiz>("Did you try to stop Will from opening his own business?")
                        npc<Neutral>("court_sawmill_operator", "Looky here, I know what you are trying to get me to say! I tried to stop him from opening his own business, but for good reason. He knew everything about the lumberyard: our wholesale contacts, the workings of our machinery, even our profit margins. He could undercut the lumberyard with very little effort.")
                        player<Neutral>("That doesn't give you the right to push him out of the business altogether!")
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
                option("Can you tell me about your sawmill business?") {
                    player<Quiz>("Can you tell me about your sawmill business?")
                    npc<Neutral>("court_sawmill_operator", "The sawmill opened three years ago, after I invested my savings in a plot of land just outside Varrock. I'd had trouble building my own house, as there didn't seem to be anywhere to buy the materials, so I decided to plug the gap in the market myself. Now we've got three workers and the occasional work placement.")
                    player<Neutral>("I imagine you're making a tidy profit from being the only lumberyard in the area.")
                    npc<Neutral>("court_sawmill_operator", "That's right! No one can compete with my prices or efficiency. I was a bit worried when the Grand Exchange opened, but sales haven't slowed down one bit!")
                    CourtTrial.juryUnsure(this)
                }
                option("What can you tell me about Will, your worker?") {
                    player<Quiz>("What can you tell me about Will, your worker?")
                    npc<Quiz>("court_sawmill_operator", "Will was in and out of jail when I took him on, but I saw potential in him. Having trained him up, invested so much time in him, he's setting himself up in direct competition and even taking me to court. I just don't understand it. Whatever happened to loyalty?")
                    player<Quiz>("Did you try talking to him about it?")
                    npc<Neutral>("court_sawmill_operator", "I did, but he didn't want to hear a word. He just casually informed me that he was setting himself up in direct competition. That's when I decided to act!")
                    CourtTrial.juryDisagrees(this)
                }
                option("Did you try to stop Will from opening his own business?") {
                    player<Quiz>("Did you try to stop Will from opening his own business?")
                    npc<Neutral>("court_sawmill_operator", "I did. I know how that sounds - and I do welcome the competition - but I have invested so much time and money in Will, and let him in on so many company secrets. He would create unfair competition.")
                    CourtTrial.juryAgrees(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.examineWill() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("Did you help Bill build his Supersteady Plankmaking machine?") {
                        player<Quiz>("Did you help Bill build his Supersteady Plankmaking machine?")
                        npc<Neutral>("court_will", "Help him? I designed it! He invested in the materials and I constructed it.")
                        player<Quiz>("Were you planning to use the same machine in your own business?")
                        npc<Neutral>("court_will", "That was the plan. It's my baby, right? I can do what I want with it.")
                        player<Neutral>("That's not how it works, Will. I want you to win this case, but you can't go breaking the law.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("What was it like working at the mill?") {
                        player<Quiz>("What was it like working at the mill?")
                        npc<Neutral>("court_will", "It was great at first. Bill knew about my past, but saw through it and trained me up anyway. The problems came about once I'd outgrown the lumberyard. They would rely on me to come up with new technology and finish the custom jobs.")
                        player<Quiz>("What about your co-workers? How do you like them?")
                        npc<Neutral>("court_will", "Oh, Phil and Jill are okay. We've had some good times, but they're happy where they are. I need to move onward and upward.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("Could you tell me about trying to start your own business?") {
                        player<Quiz>("Could you tell me about trying to start your own business?")
                        npc<Neutral>("court_will", "It soon became clear that the business was relying on me more and more. I created the prototypes for all our machines, I came up with the idea to get adventurers in to make custom planks, and I was doing the majority of work. It was time for me to move on, and use that expertise for myself. As soon as I'd bid on a plot of land, though, I'd find that I was quickly outbid. It didn't take a genius to figure out that Bill was sabotaging my attempts, so I had no choice but to take him to court.")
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
                option("Did you help Bill build his Supersteady Plankmaking machine?") {
                    player<Quiz>("Did you help Bill build his Supersteady Plankmaker machine?")
                    npc<Neutral>("court_will", "I did more than help him: I designed and built the thing!")
                    player<Quiz>("Were you planning on using the same or similar machine in your own business?")
                    npc<Quiz>("court_will", "Uh, yeah. Why?")
                    player<Neutral>("You'd be breaking the law, Will. Bill owns the patent to it, and if you used the machine, you'd be liable for prosecution.")
                    CourtTrial.juryAgrees(this)
                }
                option("What was it like working at the mill?") {
                    player<Quiz>("What was it like working at the mill?")
                    npc<Neutral>("court_will", "At first, it was great. Credit should go to Bill for sticking with me, but I soon outgrew the lumberyard and wanted to make money for myself.")
                    player<Quiz>("What about your co-workers? How do you like them?")
                    npc<Neutral>("court_will", "Oh, Phil and Jill are okay. They don't have the grand dreams that I have, and they're happy to work for a pittance.")
                    CourtTrial.juryUnsure(this)
                }
                option("Could you tell me about trying to start your own business?") {
                    player<Quiz>("Could you tell me about trying to start your own business?")
                    npc<Neutral>("court_will", "A year ago, I approached Bill about a wage increase. We both knew that I was keeping the yard together and increasing profits, so I felt I should get a portion of that. When he didn't even offer me a penny, I decided that the time had come to set my own business up. The rest you know: I would place a bid for a suitable plot of land and get quickly outbid. When the estate agent revealed that Bill was behind it, I took him to court. So here we are.")
                    CourtTrial.juryDisagrees(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.examineEstateAgent() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("You were finding land for Will, right?") {
                        player<Quiz>("You were finding land for Will, weren't you?")
                        npc<Neutral>("estate_agent", "Yes, Will was using my services to find a good location for his new business.")
                        player<Quiz>("So, what happened?")
                        npc<Neutral>("estate_agent", "Well, Bill happens to be a good friend of mine, so I let him know his worker was planning to set up in direct competition. Bill flew into a fury, and demanded that I let him know about any plot of land that Will bid on.")
                        player<Neutral>("How could you agree to that? That's underhanded business tactics.")
                        npc<Neutral>("estate_agent", "As I said, Bill's a good friend. Plus, my business relies on him being successful, so it's best to keep on good terms with each other.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("What can you tell me about Bill's business?") {
                        player<Quiz>("What can you tell me about Bill's business?")
                        npc<Neutral>("estate_agent", "The lumberyard was built on one of the first plots that I ever sold, and Bill and I have been firm friends since. It was a good match, since I was selling plots of land and he was selling the tools to improve them. He is a solid, dependable man who believes strongly in loyalty.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("What can you tell me about Bill and Will?") {
                        player<Quiz>("What can you tell me about Bill and Will?")
                        npc<Neutral>("estate_agent", "They were like father and son. That's why Bill felt so betrayed by Will's actions; it felt like his own child had stabbed him in the back.")
                        CourtTrial.juryUnsure(this)
                    }
                    // The prosecution's way out of this menu isn't recorded.
                    option("That's all, for now.") {
                        player<Neutral>("That's all, for now. Thank you.")
                        asking = false
                    }
                }
                continue
            }
            choice("Ask about:") {
                option("You were finding land for Will, right?") {
                    player<Quiz>("You were finding land for Will, weren't you?")
                    npc<Neutral>("estate_agent", "Yes, Will came to me with money and details of the kind of land he was looking for.")
                    player<Quiz>("So, what happened?")
                    npc<Neutral>("estate_agent", "Being friends with Bill, I had to let him know that Will was setting up in direct competition. Bill got angry and demanded that I inform him of any bids that were made.")
                    player<Quiz>("You didn't agree to that, did you?")
                    npc<Neutral>("estate_agent", "I had to! Bill is the only source of planks and building materials in the area.")
                    CourtTrial.juryDisagrees(this)
                }
                option("What can you tell me about Bill's business?") {
                    player<Quiz>("What can you tell me about Bill's business?")
                    npc<Neutral>("estate_agent", "Bill started out around the same time as me, and we've been firm friends since then. We look out for each other, and let each other know if there's anything that could damage our businesses. I can't think of anyone more reliable and loyal.")
                    CourtTrial.juryAgrees(this)
                }
                option("What can you tell me about Bill and Will?") {
                    player<Quiz>("What can you tell me about Bill and Will?")
                    npc<Neutral>("estate_agent", "They were like family, and it was great to see them work together. What surprised me was that Will didn't talk to Bill about the separation: he just went ahead and did it. That's very bad for business.")
                    CourtTrial.juryUnsure(this)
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
                player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant prevented a genuine attempt to provide some competition. We can't allow corporations of this size to choose who they compete against. It's not fair to the people of Gielinor that they can only receive planks from one man and his inflated prices. Competition must be allowed to grow and prosper.")
            } else {
                player<Neutral>("Ladies and Gentlemen of the Jury, the Defendant has made it impossible for a competitor to become successful. Without competition, the Defendant could raise the price of planks exponentially. It's not fair to the people of RuneScape that they can only receive planks from one man and his inflated prices. Competition must be allowed to grow and prosper.")
            }
            npc<Neutral>("court_judge", "Very well. Now, the Defence may present their case.")
            return
        }
        if (verdict == Verdict.Won) {
            player<Neutral>("Ladies and Gentlemen of the Jury, the Defendant has acted in an appropriate and legal manner in an effort to protect his business. Businesses become successful by having an edge over their competition. If we allow the theft of trade secrets, then companies will always be at risk of losing that 'edge' to their opponents.")
        } else {
            player<Neutral>("Ladies and Gentlemen of the Jury, Will was threatening to sell cheaper planks. Bill had to stop this kind of practice before it started costing him money. It's hard for a citizen to relate to, but this man's business was in danger. He should be able to do everything in his power to end that danger.")
        }
        npc<Neutral>("court_judge", "I believe we've heard enough.")
    }

    override suspend fun Player.opposition() {
        if (CourtCases.prosecuting(this)) {
            defence()
            return
        }
        npc<Neutral>("court_prosecutor", "Members of the Jury, I am going to present you with evidence that decisively proves that Bill, the sawmill owner, monopolised the lumber industry and actively prevented any competition.")
        npc<Neutral>("court_prosecutor", "Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: A patent filed by Bill for his Supersteady Plankmaker machine.")
        statement("The Prosecution presents the patent as evidence.")
        npc<Neutral>("court_prosecutor", "This patent demonstrates Bill's obsessive control over his company and employees. He was clearly distrustful, even before Will considered leaving.")
        npc<Neutral>("court_prosecutor", "Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: A letter from Bill to the estate agent.")
        statement("The Prosecution presents the letter as evidence.")
        npc<Neutral>("court_prosecutor", "This letter proves that Bill and the estate agent conspired against Will, preventing him from opening a rival business. This highlights a blatant disregard for fair-trade laws.")
        npc<Neutral>("court_prosecutor", "The Prosecution calls Bill.")
        CourtTrial.stand(this, 1)
        npc<Quiz>("court_prosecutor", "Did you try to stop Will from opening his own business?")
        npc<Neutral>("court_sawmill_operator", "Yes, I did. Not to prevent competition, I'll have you know; I welcome a challenge. I prevented him because he's stealing trade secrets. He learned everything he knows from me and my mill and, now, he's taking those secrets to start his own business. That's not competition: it's theft!")
        npc<Neutral>("court_prosecutor", "But, rather than discuss it with him, you went behind his back and prevented him from buying land.")
        npc<Neutral>("court_sawmill_operator", "It's the only way to get through to him. He won't listen to reason.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_prosecutor", "The Prosecution calls the estate agent.")
        CourtTrial.stand(this, 3)
        npc<Quiz>("court_prosecutor", "You were finding land for Will, weren't you?")
        npc<Neutral>("estate_agent", "Yes, Will was using my services to find the optimum location for his new business.")
        npc<Quiz>("court_prosecutor", "So, what happened?")
        npc<Neutral>("estate_agent", "Well, Bill is a good friend of mine. I thought it was odd that Will was looking for land, and I mentioned it to Bill, who went berserk! He insisted that I tell him about Will's purchase and let Bill have first bid on the land.")
        npc<Quiz>("court_prosecutor", "You agreed to that?")
        npc<Neutral>("estate_agent", "Of course! Not only is Bill a friend, but he could put me out of business if he cuts his supply of planks.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_prosecutor", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant has acted illegally by trying to create a monopoly within the plank trade.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_prosecutor", "Will has a right to offer consumers a choice of plank supplier, so they can benefit from competitive prices.")
    }

    private suspend fun Player.defence() {
        npc<Neutral>("court_defender", "Members of the Jury, I am going to present evidence that decisively proves that Bill was protecting company's secrets by denying Will the chance to open another mill.")
        npc<Neutral>("court_defender", "Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: A patent filed by Bill for his Supersteady Plankmaker machine. This patent demonstrates Bill's caution when protecting his ideas and business. Any prudent businessman would do the same, or face ruin from industrial espionage.")
        npc<Neutral>("court_defender", "Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: A letter from Bill to the estate agent. This letter doesn't disclose any underhanded dealings at all. It's vague about the kind of action that Bill plans to take, and shows, if anything, that Bill was right to be concerned about his apprentice.")
        npc<Neutral>("court_defender", "The Defence calls Bill.")
        CourtTrial.stand(this, 1)
        npc<Quiz>("court_defender", "Did you try to stop Will from opening his own business?")
        npc<Neutral>("court_sawmill_operator", "Yes, I did! Not to prevent competition, though. I simply prevented him from stealing trade secrets. Will learned everything he knows from me and my mill, and now he's taking those secrets to start his own business. That's not competition: that's theft!")
        npc<Neutral>("court_defender", "You were just trying to protect the trade secrets that your business relies on to function.")
        npc<Neutral>("court_sawmill_operator", "Yes. Without those trade secrets, my business wouldn't be able to stand up to new competition. We need them to survive.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_defender", "The Defence calls Will.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_defender", "What can you tell me about Bill?")
        npc<Neutral>("court_will", "Bill was great. He took me in when I was a kid and trained me up. I'd been a bit of a troublemaker before that, and he straightened me out.")
        npc<Quiz>("court_defender", "So, you have a history of making trouble?")
        npc<Neutral>("court_will", "That's not what I meant. I made trouble as a kid, but now I just want to start my own business.")
        npc<Neutral>("court_defender", "But that makes trouble for Bill!")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_defender", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regard to these crimes.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_defender", "For businesses to succeed, we have to protect our ideas and trade secrets. Without doing that, we encourage employees to steal and ruin their employers.")
    }

    companion object {
        private const val CASE = 13
    }
}

package content.activity.court_cases.case

import content.activity.court_cases.CourtCase
import content.activity.court_cases.CourtCases
import content.activity.court_cases.CourtTrial
import content.activity.court_cases.Fingerprints
import content.activity.court_cases.Verdict
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * The Sandwich Lady v. The People.
 * https://runescape.wiki/w/Transcript:The_Sandwich_Lady_v._The_People
 */
class TheSandwichLadyVThePeople :
    Script,
    CourtCase {

    init {
        CourtTrial.cases[CASE] = this

        npcOperate("Talk-to", "sandwich_lady") { (target) ->
            if (!target.id.startsWith("court_cell")) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            npc<Sad>("sandwich_lady", "I didn't do it!")
        }
    }

    override fun evidence(player: Player): List<String> {
        val evidence = listOf("Baguette.", "Coin purse.", "Cake.")
        if (Fingerprints.matched(player)) {
            return listOf("Fingerprint.") + evidence
        }
        return evidence
    }

    override fun witnesses(player: Player) = listOf("Sandwich Lady.", "Simon Sez (victim).")

    override suspend fun Player.opening() {
        player<Neutral>("Members of the Jury, I am going to present you with evidence that decisively proves the Sandwich Lady attacked an innocent customer.")
    }

    override suspend fun Player.present(index: Int) {
        when (evidence(this)[index - 1]) {
            "Fingerprint." -> fingerprint()
            "Baguette." -> baguette()
            "Coin purse." -> coinPurse()
            "Cake." -> cake()
        }
    }

    override suspend fun Player.examine(index: Int) {
        when (index) {
            1 -> {
                player<Neutral>("The ${side()} calls the Sandwich Lady.")
                sandwichLady()
            }
            2 -> {
                player<Neutral>("The ${side()} calls Simon Sez.")
                simonSez()
            }
        }
    }

    private fun Player.side() = if (CourtCases.prosecuting(this)) "Prosecution" else "Defence"

    private suspend fun Player.fingerprint() {
        if (CourtCases.prosecuting(this)) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: A fingerprint found on the baguette.")
            statement("The Prosecution presents the fingerprints as evidence.")
            player<Quiz>("You can clearly see that this fingerprint is none other than the Sandwich Lady's. That may not seem remarkable, but you have to consider the fingerprints that are NOT on the baguette. Where are the victim's fingerprints, if he was supposedly stealing the baguette?")
            CourtTrial.juryAgrees(this)
            return
        }
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #1: A fingerprint found on the baguette.")
        player<Neutral>("Any self-respecting thief - and, as a lawyer, I've come across a few - uses gloves of silence, leaving no fingerprint evidence behind. The 'victim' is no different.")
        CourtTrial.juryAgrees(this)
    }

    private suspend fun Player.baguette() {
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #2: A baguette.")
        statement("The Prosecution presents the baguette as evidence.")
        if (CourtCases.prosecuting(this)) {
            choice("Select an option") {
                option("It has been identified as the weapon.") {
                    player<Neutral>("The victim identified the baguette as the object used to strike him repeatedly. It's hard to imagine anyone making up that kind of story.")
                    CourtTrial.juryAgrees(this)
                }
                option("It's a tasty sandwich.") {
                    player<Happy>("It's a tasty sandwich. I tried a bit of it, but I'm more of a jubbly and mayonnaise person myself.")
                    CourtTrial.juryDisagrees(this)
                }
                option("This baguette was found on the accused.") {
                    player<Neutral>("This baguette was found on the accused. Alongside the coin purse and other pastries and breads, we can deduce that she is in fact a sandwich lady! Ha! There's no getting past me.")
                    CourtTrial.juryUnsure(this)
                }
            }
            return
        }
        choice("Select an option") {
            option("It's just a piece of bread, not a weapon.") {
                player<Neutral>("The Sandwich Lady states clearly that this is just a piece of bread, not a weapon. As it is barely marked, broken or crumbling, I find it hard to believe that it has been used to hit anyone. Look - the filling's even still in there.")
                CourtTrial.juryAgrees(this)
            }
            option("It's a tasty baguette.") {
                player<Happy>("It's a tasty baguette, I will not lie to you, I tried a bit of it. The cream cheese is dreamy.")
                CourtTrial.juryDisagrees(this)
            }
            option("This baguette was found on the defendant.") {
                player<Quiz>("This baguette was found on the accused: a sandwich lady. Are we meant to be surprised about this? Am I missing something?")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.coinPurse() {
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #3: A coin purse.")
        statement("The Prosecution presents the coin purse as evidence.")
        if (CourtCases.prosecuting(this)) {
            choice("Select an option") {
                option("The coin purse is full of money.") {
                    player<Quiz>("This coin purse is full of money. Now, if the victim attempted to steal from the Sandwich Lady, as she said on record, why would he leave a full coin purse behind?")
                    CourtTrial.juryAgrees(this)
                }
                option("The coin purse is quite heavy. It'd make a good weapon.") {
                    player<Neutral>("The coin purse is quite heavy - far heavier than a baguette. Seems odd that she would attack someone with the sandwich.")
                    CourtTrial.juryDisagrees(this)
                }
                option("The money inside is a mixture of coins from all over the world.") {
                    player<Neutral>("The coin purse is full of coins from all over the world. Look, here's a coin from ScapeRune! It says 'You owe Evil Bob 5gp' around the edge.")
                    CourtTrial.juryUnsure(this)
                }
            }
            return
        }
        choice("Select an option") {
            option("The coin purse is full of money.") {
                player<Neutral>("The coin purse is full of money, which would imply that the Sandwich Lady is a shrewd businesswoman. I we can agree that this is true, then where is the profit in hitting customers with sticks of bread? It's hardly building a loyal customer-base.")
                CourtTrial.juryAgrees(this)
            }
            option("The coin purse is quite heavy. It'd make a good weapon.") {
                player<Neutral>("The coin purse is quite heavy. It would have made a much better weapon than the baguette. Seems odd that she would attack someone with a sandwich. Not that she did attack anyone, of course.")
                CourtTrial.juryDisagrees(this)
            }
            option("The money inside is a mixture of coins from all over the world.") {
                player<Neutral>("Can you believe some of the coins in there? There's some TokKul, some Dungeoneering tokens and an amulet of catspeak. It seems her baguettes are internationally renowned.")
                CourtTrial.juryUnsure(this)
            }
        }
    }

    private suspend fun Player.cake() {
        player<Neutral>("Ladies and Gentlemen of the Jury, if I could draw your attention to Prosecution Evidence #4: A cake.")
        statement("The Prosecution presents the cake as evidence.")
        if (CourtCases.prosecuting(this)) {
            choice("Select an option") {
                option("The cake was found on the victim.") {
                    player<Neutral>("The cake was found on the victim, and was likely going to be his dessert. Baguette and cake: the Meal of Kings.")
                    CourtTrial.juryUnsure(this)
                }
                option("The cake is sold in the Ardougne market.") {
                    player<Neutral>("The cake is sold in Ardougne market at the baker's stall. It's also regularly stolen from that stall, now I come to think of it, but that's beside the point.")
                    CourtTrial.juryDisagrees(this)
                }
                option("The cake is very tasty!") {
                    player<Happy>("Mm-hmm! That's one tasty cake! You all don't mind if I tuck into this, do you?")
                    CourtTrial.juryDisagrees(this)
                }
            }
            return
        }
        choice("Select an option") {
            option("The cake was found on the victim.") {
                player<Neutral>("The cake was found on the victim. If we are to believe that he was on the breadline, and only browsing, then how could he afford this expensive cake? Like so many people in Ardougne market, the victim was clearly thieving and attempted to steal from the Sandwich Lady.")
                CourtTrial.juryAgrees(this)
            }
            option("The cake is sold in the Ardougne market.") {
                player<Neutral>("The cake is sold in Ardougne marked at the baker's stall. It's also regularly stolen from that stall, so I've heard.")
                CourtTrial.juryUnsure(this)
            }
            option("The cake is very tasty!") {
                player<Happy>("Is it professional to eat the evidence you are presenting? Bah, but it's so tasty. Maybe I'll give it a lick.")
                CourtTrial.juryDisagrees(this)
            }
        }
    }

    private suspend fun Player.sandwichLady() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("The incident.") {
                        player<Quiz>("Could you please describe the incident to us?")
                        npc<Neutral>("sandwich_lady", "Of course, dearie. I was in Ardougne market, making deliveries to the baker's stall and selling a few of my own wares. As I was selling a doughnut to one of the market guards, this little oik tried to steal a baguette from me, so I clipped him across the ear with it.")
                        player<Quiz>("So, you did strike Simon Sez with a baguette?")
                        npc<Angry>("sandwich_lady", "Yes, but it was provoked!")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("The coin purse.") {
                        player<Quiz>("In your statement, you said that Simon Sez was stealing a sandwich from you, which provoked your attack. At the time of your arrest, a hefty coin purse was found on your person. If Mr Sez was trying to steal from you, why didn't he take the coin purse?")
                        npc<Neutral>("sandwich_lady", "He got the sandwichlust! I could see the tell-tale baguette shapes in his eyes.")
                        player<Neutral>("It's far more likely that he wasn't really stealing!")
                        CourtTrial.juryAgrees(this)
                    }
                    option("The baguette.") {
                        player<Quiz>("Why did you use a baguette to attack the victim?")
                        npc<Neutral>("sandwich_lady", "Oh, dearie, I was provoked and panicked. I wrested it from the lad and clipped him round the ear to teach him a lesson.")
                        player<Neutral>("So, it was an attack of opportunity. You didn't agree with the sandwich he was trying to buy, so you hit him with it.")
                        npc<Angry>("sandwich_lady", "He wasn't trying to buy it, he was stealing!")
                        player<Neutral>("That, madam, is what this trial will determine.")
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
                option("The incident.") {
                    player<Quiz>("Could you please describe the incident to us?")
                    npc<Neutral>("sandwich_lady", "Of course, dearie. I was in Ardougne market, making deliveries to the baker's stall and selling a few of my own wares. As I was selling a doughnut to one of the market guards, this little oik tried to steal a baguette from me, so I clipped him across the ear with it.")
                    player<Neutral>("It sounds like you were just protecting your livelihood.")
                    npc<Happy>("sandwich_lady", "That's right, dearie. You are very good at this, aren't you?")
                    CourtTrial.juryAgrees(this)
                }
                option("The coin purse.") {
                    player<Neutral>("At the time of your arrest, a hefty coin purse was found on your person. You must be doing very good business to have that much money on you.")
                    npc<Neutral>("sandwich_lady", "When the apocalypse comes, dearie, and the world is a scarred wasteland, there will still be a need for cake and croissants.")
                    CourtTrial.juryUnsure(this)
                }
                option("The baguette.") {
                    player<Quiz>("Why do you think the alleged victim identified the baguette as the weapon used to attack him?")
                    npc<Neutral>("sandwich_lady", "Because I hit him with it, dearie.")
                    player<Confused>("Err, you hit him with it?")
                    npc<Angry>("sandwich_lady", "Oh, yes, and I'd do it again if I had half a chance. He's a nasty little thief and he thoroughly deserved it.")
                    CourtTrial.juryDisagrees(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.simonSez() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("The incident.") {
                        player<Quiz>("Could you please describe the incident for us?")
                        npc<Neutral>("court_simon_sez", "Me and a few friends were having a laugh in Ardougne market, when the Sandwich Lady came out of nowhere. She offered me a sandwich, but, when I tried to take the baguette, she attacked me with it!")
                        player<Quiz>("Why do you think she attacked you?")
                        npc<Neutral>("court_simon_sez", "Pfft, who knows? She screamed 'Not that one', so maybe I didn't pick the food that she wanted. The rest is a blur of baguette and filling.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("The cake.") {
                        player<Quiz>("What were you doing in Ardougne market?")
                        npc<Neutral>("court_simon_sez", "Oh, me and my friends like to hang about and browse what's on sale, you know? We don't have much in the way of cash, so it's more window shopping.")
                        player<Quiz>("The cake that you had in your possession: it was bought with your last few coins, then?")
                        npc<Neutral>("court_simon_sez", "Uh...the baker gave it to me for free. He said I looked like I was wasting away.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("The Sandwich Lady.") {
                        player<Quiz>("Were you acquainted with the Sandwich Lady before the incident?")
                        npc<Neutral>("court_simon_sez", "No. I'd heard of her but never seen her. Nothing was said about her swiping people with baguettes though; I would have remembered that.")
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
                option("The incident.") {
                    player<Quiz>("Could you please describe the incident for us?")
                    npc<Neutral>("court_simon_sez", "Me and the lads were handing about Ardougne market, chatting and browsing the stuff on sale. Then, out of nowhere, the Sandwich Lady appeared. The rest you know: she offered me a sandwich but I wanted a baguette, and she ended up hitting me round the face.")
                    player<Quiz>("Why do you think she attacked you after offering a free sandwich?")
                    npc<Neutral>("court_simon_sez", "I'd hazard a guess that she wanted me to buy the sandwich, not the baguette. Crazy woman.")
                    CourtTrial.juryAgrees(this)
                }
                option("The cake.") {
                    player<Quiz>("What were you doing in Ardougne market?")
                    npc<Neutral>("court_simon_sez", "Soaking up the atmosphere, chatting to my friends, browsing the way-too-expensive stuffs for sale. I'm surprised they sell anything there, the prices are hiked too high.")
                    player<Neutral>("How unfortunate that you couldn't afford anything on sale. I understand that the baker's stall has exceptional cake.")
                    npc<Happy>("court_simon_sez", "Don't you know it! The cake blows my little mind!")
                    player<Quiz>("Yet it is possibly the most expensive thing on the baker's stall. Mr. Sez, did you steal the cake?")
                    npc<Shock>("court_simon_sez", "Woah, woah, there! Let's back up a little. I got that cake for free. He said that I needed fattening up.")
                    CourtTrial.juryAgrees(this)
                }
                option("The Sandwich Lady.") {
                    player<Quiz>("Were you acquainted with the Sandwich Lady before the incident?")
                    npc<Angry>("court_simon_sez", "Not at all. But you can guarantee that, when I'm out of here, I'm going to tell everyone about how vicious she is.")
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
            if (verdict == Verdict.Lost) {
                player<Neutral>("Ladies and Gentlemen of the Jury, I can't tell the difference between a ciabatta and a panini. Does that mean that I should get hit in the face with a baguette? We shouldn't have to worry about being attacked when buying our daily bread. For this alone, I ask you to convict.")
            } else {
                player<Neutral>("Ladies and Gentlemen of the Jury, random attacks like this make Gielinor a fearful place to live. But we can make a change, and that change can start here in this courtroom. We shouldn't have to worry about being attacked when buying our daily bread. For this alone, I ask you to convict.")
            }
            npc<Neutral>("court_judge", "Very well. Now, the Defence may present their case.")
            return
        }
        if (verdict == Verdict.Lost) {
            player<Neutral>("Ladies and Gentlemen of the Jury, if someone tried to steal my sandwich, I'd clip them round the ear too. If the Sandwich Lady goes out of business because of this, we won't have any breads or pastries any more. We'll be putting ham between slices of potato, or dunking carrots in our eggs. It'll be madness!")
        } else {
            player<Neutral>("Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regard to these crimes. We cannot let Ardougne market become a free-for-all where anything on display is a target for thieves. We must protect small businesses like the Sandwich Lady's.")
        }
        npc<Neutral>("court_judge", "I believe we've heard enough.")
    }

    override suspend fun Player.opposition() {
        if (CourtCases.prosecuting(this)) {
            defence()
            return
        }
        npc<Neutral>("court_prosecutor", "Members of the Jury, I am going to present you with evidence that decisively proves the Sandwich Lady attacked an innocent customer. First, the fingerprint. If the sandwich lady's story is to be believed, the victim's fingerprint should be on the baguette as he tried to steal it. It is not. But, if the victim's story is to be believed, the Sandwich Lady struck him with it, so only her fingerprint should be on it. Lo and behold, her fingerprint is on the baguette.")
        npc<Neutral>("court_prosecutor", "Second, the baguette. The Sandwich Lady may claim it's just a piece of bread, not a weapon, but the victim identified it as the object used to strike him repeatedly.")
        statement("The prosecution presents the baguette as evidence.")
        npc<Neutral>("court_prosecutor", "Last, but certainly not least, I present the coin purse found on the suspect's person at the time of the arrest. The coin purse is full of money. Now, if the victim were stealing from the Defendant, as noted in the Sandwich Lady's statement, why would he leave a full coin purse but try to take a baguette?")
        statement("The prosecution presents the coin purse as evidence.")
        npc<Neutral>("court_prosecutor", "The prosecution calls Simon Sez.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_prosecutor", "Could you please describe the incident for us?")
        npc<Neutral>("court_simon_sez", "I was enjoying myself in Ardougne market when the Sandwich Lady appeared out of nowhere. She offered me a free sandwich, but, when I tried to take the baguette, she attacked me with it!")
        npc<Quiz>("court_prosecutor", "Why do you think she attacked you after having offered a free sandwich?")
        npc<Neutral>("court_simon_sez", "She screeched 'Not that one!' and proceeded to hit me with it. I can only guess that I didn't pick the correct loaf according to her mad logic.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_prosecutor", "The prosecution calls the Sandwich Lady.")
        CourtTrial.stand(this, 1)
        npc<Quiz>("court_prosecutor", "Your statement to the court was that Simon Sez was stealing a sandwich from you, which provoked you to attack. At the time of your arrest, a hefty coin purse was found on your person. If Mr. Sez was trying to steal from you, why didn't he take the coin purse?")
        npc<Neutral>("sandwich_lady", "He must have had a craving for one of my tasty 'wiches and money just didn't interest him any more. It happens more than you'd know, dearie.")
        npc<Neutral>("court_prosecutor", "It's more likely that he wasn't stealing at all!")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_prosecutor", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant attacked the victim unprovoked, and with an intent to harm. The Defence will tell you that the victim stole from the Sandwich Lady. But look at the evidence: a vicious attack, no provocation, and no evidence of theft or even an attempt at theft. I would underline it three or four times if I could: the Defendant is GUILTY.")
    }

    private suspend fun Player.defence() {
        npc<Neutral>("court_defender", "Members of the Jury, I am going to present you with evidence that decisively proves the Sandwich Lady is innocent. If I could draw your attention to Prosecution Evidence #1: the fingerprint. It's true, the Sandwich Lady's fingerprint is on the baguette. Is this really surprising? If the victim was stealing it, which I plan to prove today, then his fingerprints wouldn't appear on it if he wore gloves of silence.")
        npc<Neutral>("court_defender", "If I could now draw your attention to Prosecution Evidence #2: the baguette. The Sandwich Lady states clearly that this is just a piece of bread, not a weapon. Since the baguette is still in one piece, it's hard to believe it was used to hit the victim hard. Baguettes break quite easily under normal circumstances, let alone hitting some one with it.")
        npc<Neutral>("court_defender", "If I could draw your attention to Prosecution Evidence #3: the coin purse. The coin purse is full of money, so she clearly does very good business. Any good business woman would know that attacking customers would be counter- productive to profits. The Defence calls Simon Sez.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_defender", "What were you doing in Ardougne market?")
        npc<Neutral>("court_simon_sez", "I enjoy browsing. I can't afford any of it, but I like the atmosphere.")
        npc<Neutral>("court_defender", "How unfortunate that you can't afford anything there. I understand the baker's stall has exceptional cake.")
        npc<Happy>("court_simon_sez", "Oh yes, I love the cake there!")
        npc<Quiz>("court_defender", "Is that why a cake was in your possession at the time of arrest - even though you couldn't afford to buy one? Mr. Sez, did you steal that cake?")
        npc<Shock>("court_simon_sez", "Uh, no, that's not what I meant. That cake isn't mine. I'm being framed! The cake is a lie!")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_defender", "The Defence calls the Sandwich Lady.")
        CourtTrial.stand(this, 1)
        npc<Quiz>("court_defender", "Could you please describe the incident to us?")
        npc<Neutral>("sandwich_lady", "Of course, dearie. I was in Ardougne market, selling my sandwiches to hungry adventurers. While I was taking payment from a loyal customer, I noticed someone trying to steal a sandwich. I cried out 'Thief!' to get the attention of a nearby market guard and gave the thief a swipe with my baguette.")
        npc<Neutral>("court_defender", "Then you were just defending your livelihood from a market low-life.")
        npc<Happy>("sandwich_lady", "That's right, dearie.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that's enough. It's time for you to summarise your case to the Jury.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_defender", "Ladies and Gentlemen of the Jury, I have presented evidence that conclusively proves the Defendant is innocent with regard to these crimes. This woman provides some of the freshest, tastiest bread and pastry products in the land. To be stolen from by a petty thief is one thing, but to be brought to court for a half-hearted swipe with a soft baguette is beyond ludicrous.")
    }

    companion object {
        private const val CASE = 10
    }
}

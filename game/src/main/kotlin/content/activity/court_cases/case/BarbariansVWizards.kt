package content.activity.court_cases.case

import content.activity.court_cases.CourtCase
import content.activity.court_cases.CourtCases
import content.activity.court_cases.CourtTrial
import content.activity.court_cases.Verdict
import content.entity.player.dialogue.Laugh
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name

/**
 * Barbarians v. Wizards, over the destruction of the first Mage Training Arena.
 * https://runescape.wiki/w/Transcript:Barbarians_v._Wizards
 */
class BarbariansVWizards :
    Script,
    CourtCase {

    init {
        CourtTrial.cases[CASE] = this

        npcOperate("Talk-to", "court_barbarian") {
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            npc<Neutral>("court_barbarian", "I do not like being locked in this cage!")
            player<Neutral>("It's just until the trial is over. If you answer my questions, the time will go faster.")
            npc<Neutral>("court_barbarian", "Very well.")
            set("court_interviewed_1", true)
            var asking = true
            while (asking) {
                choice("Ask about:") {
                    option("Why did the Fremennik invade the mainland?") {
                        player<Quiz>("Why did the Fremennik invade the mainland?")
                        npc<Neutral>("court_barbarian", "Ah, that's an easy one. The weak city dwellers were making runes and using them to do magic!")
                        player<Quiz>("What's so wrong with that?")
                        npc<Neutral>("court_barbarian", "You are talking of heresy. Magic is reserved for the gods! Humans have no right to steal the power of the gods by making runes, so our brothers and sisters punished them.")
                    }
                    option("What was the result of the invasion?") {
                        player<Quiz>("What was the result of the invasion?")
                        npc<Neutral>("court_barbarian", "People died, on all sides. Our epic poems and sagas sang of glorious battles and honourable deaths. Once the dust cleared, we had gained the land that I grew up on: the Barbarian Village, as you outsiders call it.")
                    }
                    option("Why do you still live on the mainland?") {
                        player<Quiz>("Why do you still live on the mainland?")
                        npc<Quiz>("court_barbarian", "Because it is my home. I was born there and, even when I travel far, it is the place I always wish to return to. Is that not the definition of home?")
                        player<Quiz>("Don't you want to live with your people in Rellekka?")
                        npc<Neutral>("court_barbarian", "They may be my people, but the village is my home and the villagers are my family; and, though the city dwellers may be weak, they are not a terrible people.")
                    }
                    option("I don't have any more questions.") {
                        player<Neutral>("I don't have any more questions.")
                        asking = false
                    }
                }
            }
        }

        npcOperate("Talk-to", "court_wizard") {
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            npc<Quiz>("court_wizard", "What do you want?")
            player<Neutral>("I need to ask you some questions about the case.")
            npc<Neutral>("court_wizard", "Fine. Anything to get this over with.")
            set("court_interviewed_2", true)
            var asking = true
            while (asking) {
                choice("Ask about:") {
                    option("The history of magic.") {
                        choice("Ask about:") {
                            option("What is magic?") {
                                player<Quiz>("What is magic?")
                                npc<Neutral>("court_wizard", "What do you mean, 'What is magic?'? Magic is...magic! It has always been and always will be. It's the glue that binds the probable and the improbable in this world together.")
                            }
                            option("How did wizards learn to cast spells?") {
                                player<Quiz>("How did wizards learn to cast spells?")
                                npc<Neutral>("court_wizard", "Spells don't just invent themselves, you know? The spells we master are the results of generations of wizards researching and refining their efforts to be added to a tome or spellbook. The physical business of 'casting' comes naturally, as long as you have runes in your hand. You can feel the magic surging through your body, focusing on the runes in your palm.")
                            }
                            option("How did wizards learn to make runes?") {
                                player<Quiz>("How did wizards learn to make runes?")
                                npc<Neutral>("court_wizard", "Much of the history has been lost, thanks to the destruction of the Mage Training Arena and the Wizards' Tower. Wizards agree that a people – we are not sure what people – discovered the rune altars and the method of runecrafting, and spread the knowledge to willing students.")
                                player<Quiz>("How did you learn to runecraft?")
                                npc<Neutral>("court_wizard", "Anyone can learn to runecraft. The barbarians damaged the outer parts of the rune temples but failed to destroy them, so the magic areas they lead to can still be used to create runes.")
                            }
                        }
                    }
                    option("What was the result of the invasion?") {
                        player<Quiz>("What was the result of the invasion?")
                        npc<Neutral>("court_wizard", "Magic was nearly lost to the world! Few wizards were left, making it difficult to train apprentices. Sincerely, the invasion nearly wiped us out.")
                    }
                    option("Do you know any Fremennik?") {
                        player<Quiz>("Do you know any Fremennik?")
                        npc<Neutral>("court_wizard", "No! Why would I associate with those barbarians? They'd likely bully me, call me a heretic for using magic.")
                    }
                    option("Why are you in jail if you brought the case to court?") {
                        player<Quiz>("Why are you in jail if you brought the case to court?")
                        npc<Neutral>("court_wizard", "I'm acting as a witness in the case, but the seers don't offer any accommodation except these cells! It's almost barbaric.")
                    }
                    option("I don't have any more questions.") {
                        player<Neutral>("I don't have any more questions.")
                        asking = false
                    }
                }
            }
        }

        npcOperate("Talk-to", "baba_yaga") {
            if (!CourtCases.onCase(this, CASE)) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            set("court_interviewed_3", true)
            var asking = true
            while (asking) {
                choice("Ask about:") {
                    option("Can you tell me about the early history of the Fremennik?") {
                        player<Quiz>("Can you tell me about the early history of the Fremennik?")
                        npc<Neutral>("baba_yaga", "Our history is similar to that of any other people. It fluctuates from peace, to war, and then peace again.")
                        player<Quiz>("Can't you tell me more than that?")
                        npc<Neutral>("baba_yaga", "I could, but I will not.")
                    }
                    option("Why did the clans split up?") {
                        player<Quiz>("Why did the clans split up? I mean, the Lunar Clan was once Fremennik wasn't it?")
                        npc<Neutral>("baba_yaga", "That's true, we were. Do you not remember why we feel animosity towards the Fremennik? You, the great diplomat, should be able to recall.")
                        player<Neutral>("Err, it's because you practiced magic, and the Fremennik were against the use of it. They persecuted your clan and you left to settle here.")
                        npc<Neutral>("baba_yaga", "Close, but not quite! It was not because we practiced magic: the Fremennik did that as well. We split because our clan founder discovered runecrafting.")
                        player<Quiz>("The Fremennik discovered runecrafting?")
                        npc<Neutral>("baba_yaga", "Ironic, isn't it? Before that moment, runes were believed to be gifts from the gods and precious commodities. Then, the founder of our clan happened upon the essence mine and discovered that we didn't need gods to make runes. It was an empowering but devastating moment. The clan leaders of the Fremennik felt it was an affront to the gods, and runecrafting was deemed blasphemous. Infighting began, and, to save us all from self-destruction, the Lunar Clan left for the Lunar Isle.")
                        player<Quiz>("Why do the Fremennik avoid all kinds of magic now?")
                        npc<Neutral>("baba_yaga", "Time smudges the truth. Magic became associated with runecrafting, and it was easier to dismiss the whole than untangle what was right and wrong. So, they've denied a part of themselves and have suffered the consequences.")
                    }
                    option("Why did the Fremennik invade the mainland?") {
                        player<Quiz>("Why did the Fremennik invade the mainland?")
                        npc<Neutral>("baba_yaga", "I don't really know. We'd split by that point and all communication was cut off. They were certainly headed on that path by the time we left.")
                        player<Neutral>("You must know something about it.")
                        npc<Neutral>("baba_yaga", "Before we split from the Fremennik, we spent a deal of time locating the altars and building temples to protect them. When the Lunar Clan left, others will have found our work and begun runecrafting as well. It must have spread a great deal, as the Fremennik decided to stop it, but that's only one theory. There could be many other reasons.")
                    }
                    option("I don't have any more questions.") {
                        player<Neutral>("I don't have any more questions.")
                        asking = false
                    }
                }
            }
        }

        npcOperate("Talk-to", "entrance_guardian") {
            if (!CourtCases.onCase(this, CASE) || get("court_interviewed_4", false)) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            player<Neutral>("Hi.")
            npc<Quiz>("entrance_guardian", "Greetings. What wisdom do you seek?")
            player<Neutral>("I need to know about the barbarian invasion.")
            set("court_interviewed_4", true)
            var asking = true
            while (asking) {
                choice("Ask about:") {
                    option("What do you know of the history of magic?") {
                        player<Quiz>("What do you know of the history of magic?")
                        npc<Neutral>("entrance_guardian", "Hmm...I know that, long ago, runes were given to men so they could protect themselves when the gods left. Once man discovered he could make runes himself, the real study of magic began, so rune guardians were created from rune essence to guard them as they practised magic. Then, the invasion came, and everything was destroyed. Only recently has that knowledge been regained and wizards have been able to resurrect the guardians. We can guard once again.")
                    }
                    option("Can you tell me about the Mage Training Arena's history?") {
                        player<Quiz>("Can you tell me about the Mage Training Arena's history?")
                        npc<Neutral>("entrance_guardian", "This is actually the second Mage Training Arena. The first was destroyed in the invasion.")
                        player<Quiz>("Who invaded?")
                        npc<Neutral>("entrance_guardian", "I do not remember; my memory from that time is impaired. The wizards tell me the barbarians invaded.")
                        player<Quiz>("So, why was the first arena built?")
                        npc<Neutral>("entrance_guardian", "Magic is a dangerous study, so the arenas were built to provide safe haven for those learning magic. We were created to guard the arena and assist those learning magic.")
                    }
                    option("What do you remember of the invasion?") {
                        player<Quiz>("What do you remember of the invasion?")
                        npc<Neutral>("entrance_guardian", "Nothing.")
                        player<Quiz>("Not even a little?")
                        npc<Neutral>("entrance_guardian", "No. My memory, from before my resurrection, is impaired.")
                    }
                    option("I don't have any more questions.") {
                        player<Neutral>("I don't have any more questions.")
                        asking = false
                    }
                }
            }
        }

        npcOperate("Talk-to", "olaf_the_bard") {
            if (!CourtCases.onCase(this, CASE)) {
                return@npcOperate
            }
            if (!CourtCases.interviewing(this, CASE)) {
                return@npcOperate
            }
            npc<Quiz>("olaf_the_bard", "Hello again to you, $name. Us bards should stick together, what?")
            player<Neutral>("I have some questions about a court case involving Fremennik history.")
            npc<Neutral>("olaf_the_bard", "Well, I am the one to ask, since I am the keeper of our history.")
            set("court_interviewed_5", true)
            var asking = true
            while (asking) {
                choice("Ask about:") {
                    option("What do you know about the splitting of the Fremennik tribes?") {
                        player<Quiz>("What do you know about the splitting of the Fremennik tribes?")
                        npc<Neutral>("olaf_the_bard", "Little is written or sung about that part of our history. It was a dark time, when our sisters and brothers came to believe in things that our clan does not believe.")
                        player<Quiz>("What sort of things?")
                        npc<Neutral>("olaf_the_bard", "They wanted to pursue the study of magic and the making of runes. Our clan believes these are blasphemous acts, so, to prevent a civil war, the clan split.")
                    }
                    option("Can you tell me about the invasion?") {
                        player<Quiz>("Can you tell me about the invasion?")
                        npc<Neutral>("olaf_the_bard", "The Great Invasion! A stirring tale! It is all recounted in an epic ballad...")
                        player<Neutral>("The highlights would be fine.")
                        npc<Neutral>("olaf_the_bard", "Of course. The council of the time was led by clever and powerful men. They recognised our strength and looked to increase our holdings by invading others. So, they told our people that the Gods were angry at the use of magic and the heretics must be wiped out for their blasphemous practices.")
                        player<Quiz>("So it wasn't about magic? It was about increasing land holdings?")
                        npc<Neutral>("olaf_the_bard", "It wasn't quite that simple. Very rarely are wars started by one single thing. The hunger for land and the killing of heretics were two of many reasons.")
                    }
                    option("What was the result of the invasion?") {
                        player<Quiz>("What was the result of the invasion?")
                        npc<Neutral>("olaf_the_bard", "The invasion brought great destruction and loss of life. Good things came as a result, too. There was the exchange of ideas and goods, and the opening of communication between different peoples. Many of our people thrived in the lands of the outerlanders.")
                    }
                    option("I don't have any more questions.") {
                        player<Neutral>("I don't have any more questions.")
                        asking = false
                    }
                }
            }
        }
    }

    override fun evidence(player: Player) = emptyList<String>()

    override fun witnesses(player: Player) = interviewed(player).map { WITNESSES[it - 1] }

    override suspend fun Player.opening() {
        player<Neutral>("Thank you, Your Honour. Members of the Jury, I plan to persuade you that the wizards deserve compensation for the damage and distress caused by the barbarians. I will demonstrate that time does not heal wounds, but reparations will help ease the pain.")
    }

    override suspend fun Player.present(index: Int) {
        // There is no physical evidence in this case.
    }

    override suspend fun Player.examine(index: Int) {
        val witness = interviewed(this).getOrNull(index - 1) ?: return
        CourtTrial.stand(this, witness)
        player<Neutral>("The ${side()} calls ${WITNESSES[witness - 1]}")
        when (witness) {
            1 -> barbarian()
            2 -> wizard()
            3 -> babaYaga()
            4 -> entranceGuardian()
            5 -> olaf()
        }
    }

    /** The witnesses the player has spoken to, by their number on the witness stand. */
    private fun interviewed(player: Player) = (1..WITNESSES.size).filter { player["court_interviewed_$it", false] }

    private fun Player.side() = if (CourtCases.prosecuting(this)) "Prosecution" else "Defence"

    private suspend fun Player.barbarian() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("Why did the Fremennik invade the mainland?") {
                        player<Quiz>("Why did the Fremennik invade the mainland?")
                        npc<Laugh>("court_barbarian", "To get to the other side! Haha!")
                        player<Neutral>("This is hardly the time for jokes.")
                        npc<Neutral>("court_barbarian", "Bah! You take this too seriously! Our ancestors invaded because city dwellers were making runes to practise magic.")
                        player<Quiz>("What's so wrong with that?")
                        npc<Neutral>("court_barbarian", "Magic is reserved for the gods! We are not immortal, we are not all-knowing, and we should not attempt to be all- powerful. Magic is a power for gods.")
                        player<Neutral>("Your people nearly wiped out the wizards because their beliefs conflicted with yours? That's completely unjust.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("What was the result of the invasion?") {
                        player<Quiz>("What was the result of the invasion?")
                        npc<Neutral>("court_barbarian", "Thousands died, but only the weaker barbarians were among them. The strongest took the land from the dead outerlanders and claimed it as their right. I come from the land they fairly won.")
                        player<Neutral>("Fairly won? You killed thousands and kept the spoils, profiting from them to this day! The wizards deserve compensation for that.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Why do you still live on the mainland?") {
                        player<Quiz>("Why do you still live on the mainland?")
                        npc<Neutral>("court_barbarian", "It's my home. I was born there, my people are there, and I know the lands about the village like the blade of my axe.")
                        player<Quiz>("Don't you ever get an urge to return to the Fremennik lands to the west?")
                        npc<Neutral>("court_barbarian", "I have visited them, of course, and they are good people, but they are not my people. They are still brothers and sisters, in a distant way, but the village is where my true family makes home.")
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
                option("Why did the Fremennik invade the mainland?") {
                    player<Quiz>("Why did the Fremennik invade the mainland?")
                    npc<Neutral>("court_barbarian", "City dwellers, outerlanders, were practising magic and trading runes.")
                    player<Quiz>("I take it they were doing evil things with them?")
                    npc<Neutral>("court_barbarian", "That is right. They were practising magic that was reserved for the gods. They hoped to become godlike by stealing the runes that were not rightfully theirs. So we killed them all; it was our only choice.")
                    CourtTrial.juryDisagrees(this)
                }
                option("What was the result of the invasion?") {
                    player<Quiz>("What was the result of the invasion?")
                    npc<Neutral>("court_barbarian", "A hard-fought victory for the Fremennik, and the death of almost all rune users. Their land was scorched or handed to the most successful chieftains for their tribes to settle on.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Why do you still live on the mainland?") {
                    player<Quiz>("Why do you still live on the mainland?")
                    npc<Neutral>("court_barbarian", "It is where my heart is. I have friends there, I have the respect of my other clansmen. It seems strange to call it home, but that's what it is.")
                    player<Quiz>("Don't you ever get tempted to return to Rellekka?")
                    npc<Neutral>("court_barbarian", "It's not my home, so why would I? I feel comfortable there, sure, and the people are welcoming and great drinkers, but it is not where I grew up and faced my trials.")
                    CourtTrial.juryUnsure(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.wizard() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("The history of magic.") {
                        choice("Ask about:") {
                            option("What is magic?") {
                                player<Quiz>("What is magic?")
                                npc<Neutral>("court_wizard", "How can you answer that? Magic is anything you want it to be, which is its beauty! It is limitless, if you take the time to learn how to control it and use it.")
                                CourtTrial.juryUnsure(this)
                            }
                            option("How did wizards learn to cast spells?") {
                                player<Quiz>("How did wizards learn to cast spells?")
                                npc<Neutral>("court_wizard", "Casting spells is as natural as drinking or breathing, as long as you hold runes in your palm. The magic flows through you like a river, its course winding to the runes. Knowing what spells to use is a different matter: you need to spend years in study to have complete control over the rune energies.")
                                CourtTrial.juryUnsure(this)
                            }
                            option("How did wizards learn to make runes?") {
                                player<Quiz>("How did wizards learn to make runes?")
                                npc<Neutral>("court_wizard", "With the death of the wizards went a lot of knowledge, passed down through generations. All we know is that the rune altars were found by a people who were generous enough to spread the knowledge, rather than keep it secret.")
                                player<Quiz>("How did you learn to runecraft?")
                                npc<Neutral>("court_wizard", "Anyone can learn to runecraft. The barbarians damaged the outer parts of the rune temples but failed to destroy them, so the magic areas they lead to can still be used to create runes.")
                                player<Neutral>("What you said about a 'generous people' fits neatly with something Baba Yaga said. Before they became the Lunar Clan, her people travelled the world and taught others how to make runes.")
                                npc<Quiz>("court_wizard", "You mean, the barbarians taught us how to make runes?")
                                player<Neutral>("Um, yes. It seems that they did.")
                                CourtTrial.juryDisagrees(this)
                            }
                        }
                    }
                    option("What was the result of the invasion?") {
                        player<Quiz>("What was the result of the invasion?")
                        npc<Neutral>("court_wizard", "There was a time when magic was considered lost, as the armies of wizards were thought to be destroyed. Some wizards retreated and lived lives as hermits until they felt it safe to take apprentices. Without them, magic would be a myth, a forgotten rumour.")
                        player<Neutral>("Think of the world without magic! We can thank it for fast communication, fast travel, alchemy and the enchantment of our tools and weapons.")
                        CourtTrial.juryAgrees(this)
                    }
                    option("Do you know any Fremennik?") {
                        player<Quiz>("Do you know any Fremennik?")
                        npc<Neutral>("court_wizard", "I can't bring myself to. I see blood and death on their faces. They'd rather kill me than talk to me, anyway.")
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
                option("The history of magic.") {
                    choice("Ask about:") {
                        option("What is magic?") {
                            player<Quiz>("What is magic?")
                            npc<Neutral>("court_wizard", "Psssh, that's not an easy question to answer. Some thinkers believe that magic can do anything, yet we are limited by our imaginations and ability to control the effects. We've barely begun to understand it.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("How did wizards learn to cast spells?") {
                            player<Quiz>("How did wizards learn to cast spells?")
                            npc<Neutral>("court_wizard", "Learning to cast a spell takes little or no expertise. As soon as you have a rune in your grip, you can feel energies sparkig and coursing through you. What takes time - years of training and lifetimes of study, in fact - is controlling the effect of that energy and focusing it into something purposeful and intended. That's what we lost when the wizards were killed by the barbarians.")
                            CourtTrial.juryUnsure(this)
                        }
                        option("How did wizards learn to make runes?") {
                            player<Quiz>("How did wizards learn to make runes?")
                            npc<Neutral>("court_wizard", "There are stories, but that's exactly what they are - just stories. The real facts and histories were lost with the Mage Training Arena and Wizards' Tower, lost to fires. All we know is that a race or people found the altars and, rather than keep the knowledge to themselves, spread the knowledge to the world.")
                            player<Quiz>("How did you learn to runecraft?")
                            npc<Neutral>("court_wizard", "The knowledge was lost with the barbarian invasion, as s much else was. Who knows how we first learned to runecraft: your guess is as good as any other wizard's. We've all thought about it at some point in our lives.")
                            player<Neutral>("Hmm, the mysterious people you mention - the ones who spread news of the altars - fits with something Baba Yaga said. Before they became the Lunar Clan, Yaga's people travelled the world and taught others how to make runes.")
                            npc<Quiz>("court_wizard", "You mean the barbarians taught us runecrafting?")
                            player<Neutral>("Yes! Without the Fremennik, no runecrafting would ever have been possible. They even made the effort to share their knowledge.")
                            CourtTrial.juryAgrees(this)
                        }
                    }
                }
                option("What was the result of the invasion?") {
                    player<Quiz>("What was the result of the invasion?")
                    npc<Neutral>("court_wizard", "We almost lost magic forever! Wizards died, spellbooks were burned, and runes were crushed into the soil. I could have been a farm boy, a street urchin or worse. Magic has defined me, and I cannot imagine life without it.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Do you know any Fremennik?") {
                    player<Quiz>("Do you know any Fremennik?")
                    npc<Neutral>("court_wizard", "I do not. There's any number of reasons for that, but the main one is that I can see the violence still in them. They could try it again: anyone can see that.")
                    CourtTrial.juryUnsure(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.babaYaga() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("Can you tell me about the early history of the Fremennik?") {
                        player<Quiz>("Can you tell me about the early history of the Fremennik?")
                        npc<Neutral>("baba_yaga", "We're defined by our violent nature and our simplicity, so our history should read something like: we were at peace, we fought, and now we're at peace again.")
                        player<Quiz>("Can't you tell me a bit more than that?")
                        npc<Neutral>("baba_yaga", "I could, but it wouldn't be any use to you.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("Why did the clan split up?") {
                        player<Quiz>("Why did the clan split up? I mean, the Lunar Clan was once Fremennik wasn't it?")
                        npc<Quiz>("baba_yaga", "That's true. I'm interested to see if you remember: why did the Fremennik have issue with the Lunar Clan?")
                        player<Neutral>("Because you practise magic? The Fremennik are against the use of it, right? They exiled your clan and you made your way to the Lunar Isle.")
                        npc<Neutral>("baba_yaga", "So close! People forget that the Fremennik were keen on magic, like any other race. They had their seers and alchemists, but what they found disgusting - religiously abhorrent in fact - was that the Lunar Clan discovered the altars and were making runes that only gods should make.")
                        player<Quiz>("The Fremennik discovered runecrafting?")
                        npc<Neutral>("baba_yaga", "Ironic, isn't it? Before then, runes were gifts from the gods and precious commodities. Once our founder happened upon the essence mine, discovering that we didn't need gods to make runes, we all felt truly empowered. The leaders of the Fremennik weren't quite as open- minded: they threatened and cajoled, and we felt that our lives were in danger.")
                        player<Quiz>("So, why do the Fremennik not do magic at all?")
                        npc<Neutral>("baba_yaga", "Their anger and rage against the use of runes spread to their use of magic. It's got to the point where they believe they've always been against it.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("Why did the Fremennik invade the mainland?") {
                        player<Quiz>("Why did the Fremennik invade the mainland?")
                        npc<Neutral>("baba_yaga", "I couldn't tell you. The Lunar Clan were ostracised by that point.")
                        player<Quiz>("They invaded because of magic, right?")
                        npc<Neutral>("baba_yaga", "I have a theory, but you cannot and should not see it as fact. Before the Lunar Clan split from the Fremennik, a great deal of time was spent on locating the altars and building temples around them. For that reason, others found them and began runecrafting as well. News may have spread of the runes, and the Fremennik looked to kill anyone using them.")
                        player<Neutral>("So, the Fremennik could be the cause of the invasion! The reason for the genocide - the runes - were found and spread by the Fremennik themselves!")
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
                option("Can you tell me about the early history of the Fremennik?") {
                    player<Quiz>("Can you tell me about the early history of the Fremennik?")
                    npc<Neutral>("baba_yaga", "We came, we fought, we conquered, we fought some more, and now we are at peace. There is no telling if it will stay that way.")
                    player<Quiz>("Can't you tell me a bit more than that?")
                    npc<Neutral>("baba_yaga", "I could, but it wouldn't help your case.")
                    CourtTrial.juryUnsure(this)
                }
                option("Why did the clan split up?") {
                    player<Quiz>("Why did the Fremennik clans split up? I mean, the Lunar Clan was once Fremennik, wasn't it?")
                    npc<Neutral>("baba_yaga", "That's true, you could say that we were the scholars of the Fremennik. Can you remember why the Lunar Clan split from the Fremennik? As a diplomat, you should remember.")
                    player<Neutral>("Was it because you practised magic, and the Fremennik were against the use of it? I remember that they persecuted your clan and you had to move to the Lunar Isle.")
                    npc<Neutral>("baba_yaga", "Close, but not quite! Other clans practised magic for various reasons, from fireworks to augury, but we were the clan to discover runecrafting.")
                    player<Quiz>("The Fremennik discovered runecrafting?")
                    npc<Neutral>("baba_yaga", "It does seem ironic, doesn't it? Runes had always been seen as gifts from the gods, a finite stock of riches. Then, the founder of our clan happened upon the essence mine and discovered that we didn't need gods to make runes. It was an empowering and revolutionary moment. We felt no need to hide their existence, but the other Fremennik saw that the essence mine and their ideology couldn't coexist, so they pushed us out of the clans and forced us to live on Lunar Isle.")
                    player<Neutral>("We have the Fremennik clan to thank for knowing how to make runes at all! Without your discovery, the wizards would have made no progress before or after the invasion.")
                    CourtTrial.juryAgrees(this)
                }
                option("Why did the Fremennik invade the mainland?") {
                    player<Quiz>("Why did the Fremennik invade the mainland?")
                    npc<Neutral>("baba_yaga", "We were cut off by that point, and certainly not unhappy about the fact.")
                    player<Neutral>("But it was to do with magic, wasn't it? You must know something about it.")
                    npc<Neutral>("baba_yaga", "I can certainly guess, but that's not the sort of talk for a courtroom. Before we left for the isle, we built temples about the runecrafting altars, which can only have attracted more attention to them. Other races likely found them and began mining for their own essence, which cannot have pleased the Fremennik. If they were so cruel to one of their own runecrafting tribes, think what they would do to outerlanders.")
                    player<Quiz>("But you don't know for certain why the invasion happened or what happened during the invasion?")
                    npc<Neutral>("baba_yaga", "No.")
                    CourtTrial.juryUnsure(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.entranceGuardian() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("What do you know of the history of magic?") {
                        player<Quiz>("What do you know of the history of magic?")
                        npc<Neutral>("entrance_guardian", "I know that, long ago, runes were given to men so they could protect themselves when the gods left this plane. Man discovered that he could make runes himself and, thus, the real study of magic began. Rune guardians were created from rune essence to guard practitioners of magic. When the invasion happened, we were all destroyed, and only now are the places we guarded being rebuilt. I am happy to guard once again.")
                        player<Neutral>("You lost your life defending the Mage Training Arena, and much of its knowledge was lost forever. That is a grievous crime.")
                        CourtTrial.juryDisagrees(this)
                    }
                    option("Can you tell me about the Mage Training Arena's history?") {
                        player<Quiz>("Can you tell me about the Mage Training Arena's history?")
                        npc<Neutral>("entrance_guardian", "This is actually the second Mage Training Arena. The first was destroyed during an invasion, so I am told.")
                        player<Quiz>("Weren't you there? Why can't you remember it?")
                        npc<Neutral>("entrance_guardian", "I was destroyed in the attack, and the trauma irredeemably damaged my memory. I'm told that we were invaded by barbarians.")
                        player<Quiz>("So, why was the first arena built?")
                        npc<Neutral>("entrance_guardian", "To some, magic is an abomination and should be wiped from existence. Others covet its powers. As you can imagine, this makes life as a wizard a dangerous one. We provide a safe haven for those who wish to practise magic.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("What do you remember of the invasion?") {
                        player<Quiz>("What do you remember of the invasion?")
                        npc<Neutral>("entrance_guardian", "Nothing at all.")
                        player<Quiz>("Not even a little?")
                        npc<Neutral>("entrance_guardian", "No. My memory from before my resurrection is impaired, and I am happy for that fact.")
                        player<Quiz>("Then there are no eye witnesses of the invasion left?")
                        npc<Neutral>("entrance_guardian", "None that I am aware of.")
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
                option("What do you know of the history of magic?") {
                    player<Quiz>("What do you know of the history of magic?")
                    npc<Neutral>("entrance_guardian", "The history stretches back before to the gods, who left humanity with a stock of runes when they left this plane. Man came to depend on the runes, and eventually found their source: the essence mine. With that essence they created rune guardians, charged with defending magic, and built the Mage Training Arena. When the invasion came, the guardians couldn't protect the wizards; all rune guardians perished, alongside so many wizards.")
                    player<Neutral>("Members of the Jury, that may seem sad, but the rune guardians are lumps of stone made into warriors, so we shouldn't feel too sorry for them.")
                    CourtTrial.juryDisagrees(this)
                }
                option("Can you tell me about the Mage Training Arena's history?") {
                    player<Quiz>("Can you tell me about the Mage Training Arena's history?")
                    npc<Neutral>("entrance_guardian", "This is the second Mage Training Arena, as the first was destroyed during the invasion.")
                    player<Quiz>("Who invaded?")
                    npc<Neutral>("entrance_guardian", "I only know what the wizards have told me: the barbarians swarmed over Asgarnia and Misthalin and killed most wizards and all rune guardians.")
                    player<Quiz>("So, why was the first Arena built?")
                    npc<Neutral>("entrance_guardian", "Wizards need safe haven to practise their magic, and not only to keep them safe from their own spells and experiments. Whether to steal or destroy, a wizard is often the target of violence.")
                    CourtTrial.juryUnsure(this)
                }
                option("What do you remember of the invasion?") {
                    player<Quiz>("What do you remember of the invasion?")
                    npc<Neutral>("entrance_guardian", "Nothing.")
                    player<Quiz>("Not even a little?")
                    npc<Neutral>("entrance_guardian", "No. Our minds are fragile, and the trauma wiped any memories we had.")
                    player<Quiz>("Then there are no eye witnesses of the invasion?")
                    npc<Neutral>("entrance_guardian", "That is true.")
                    player<Neutral>("Why do we simply assume that the Mage Training Arena was destroyed during the invasion? No-one knows for sure, and we're relying on centuries-old gossip!")
                    CourtTrial.juryAgrees(this)
                }
                option("That's all, for now.") {
                    player<Neutral>("That's all, for now. Thank you.")
                    asking = false
                }
            }
        }
    }

    private suspend fun Player.olaf() {
        var asking = true
        while (asking) {
            if (CourtCases.prosecuting(this)) {
                choice("Ask about:") {
                    option("What do you know about the splitting of the Fremennik tribe?") {
                        player<Quiz>("What do you know about the splitting of the Fremennik tribe?")
                        npc<Neutral>("olaf_the_bard", "The sagas tend to avoid that section of our history. It was a dark time for our tribe, when many of our sisters and brothers came to believe things that a clan shouldn't.")
                        player<Quiz>("What sort of things?")
                        npc<Neutral>("olaf_the_bard", "The practising of magic and the making of runes, as if they were gods themselves. These are hugely blasphemous acts.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("Can you tell me about the invasion?") {
                        player<Quiz>("Can you tell me about the invasion?")
                        npc<Neutral>("olaf_the_bard", "I'm sure I have a lyre somewhere; there's an epic poem that goes into it in some detail...")
                        player<Neutral>("Err, the highlights would be fine.")
                        npc<Neutral>("olaf_the_bard", "Fair enough. It's thought that the leaders of the Fremennik, at that time, were keen on getting hold of more fertile land after some hard winters. They persuaded the Fremennik people that the land was owned by heretics, and the invasion began.")
                        player<Quiz>("So, it wasn't about magic? It was about increasing land holdings?")
                        npc<Neutral>("olaf_the_bard", "It was about many things. I really do have several enchanting sagas and poems that would help you to understand.")
                        CourtTrial.juryUnsure(this)
                    }
                    option("What was the result of the invasion?") {
                        player<Quiz>("What was the result of the invasion?")
                        npc<Neutral>("olaf_the_bard", "The invasion was devastating, so was a success in that sense. Good things came from it, though: the exchange of ideas and of goods; the opening of communication between different peoples; the creation of new nations and new towns and villages.")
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
                option("What do you know about the splitting of the Fremennik tribe?") {
                    player<Quiz>("What do you know about the splitting of the Fremennik tribe?")
                    npc<Neutral>("olaf_the_bard", "The sagas and poems tend to avoid that period, as there's little in the way of blood, dagannoth or mead in it. All I know is that some clans came to believe things that no right-minded Fremennik would believe.")
                    player<Quiz>("What sort of things?")
                    npc<Neutral>("olaf_the_bard", "Blasphemy, heresy, hypocrisy. They wanted to make runes and practise the use of magic; something that no Fremennik would allow. They were exiled, and now live on the Lunar Isle.")
                    CourtTrial.juryUnsure(this)
                }
                option("Can you tell me about the invasion?") {
                    player<Quiz>("Can you tell me about the invasion?")
                    npc<Neutral>("olaf_the_bard", "We call it the Great Invasion! There are few finer and bloodier wars in our history.")
                    player<Quiz>("Could you give us all the details?")
                    npc<Neutral>("olaf_the_bard", "Of course. It was a hard time, as the land was barren and there were so many mouths to feed. Many of the common folk believed the droughts to be a punishment for runecrafting, so the clan leaders played on this belief and incited an attack on all the runecrafters on the mainland, hoping to gain the land they so desperately needed.")
                    player<Quiz>("So, it wasn't about magic? It was about increasing land holdings?")
                    npc<Neutral>("olaf_the_bard", "It was about many things. Very rarely are wars started by one thing.")
                    CourtTrial.juryUnsure(this)
                }
                option("What was the result of the invasion?") {
                    player<Quiz>("What was the result of the invasion?")
                    npc<Neutral>("olaf_the_bard", "There were the negative results of an invasion - death, the pillaging of the land - but there were a great number of positives, too. Trade routes opened, knowledge was shared and families moved from a drought-ravaged land to fertile ground on the mainland.")
                    player<Neutral>("Although the initial invasion was a tragedy, much good has come from it!")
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
                player<Neutral>("Ladies and Gentlemen of the Jury, the barbarians' past is a bloody one, and it is time that they atone for their aggression. The wizards were all but wiped out by the actions of one nation. Compensation will do nothing for those who fell in the wars, but it will help their families and apprentices.")
            } else {
                player<Neutral>("Ladies and Gentlemen of the Jury, the barbarians have given the wizards a hard time of it. It's time that everyone puts down their axes and magic wands and has a group-hug. The wizards were all but wiped out by the actions of one nation. Compensation will do nothing for those who fell in the wars, but it will help their families and apprentices.")
            }
            npc<Neutral>("court_judge", "Very well. Now, the Defence may present their case.")
            return
        }
        if (verdict == Verdict.Won) {
            player<Neutral>("Ladies and Gentlemen of the Jury, this generation of Fremennik owe nothing for the actions of their elders. An entire generation cannot be held accountable for the actions of those who lived hundreds of years ago. There is no doubt at all that the events were tragic - abominable, even - but no amount of compensation can change the past.")
        } else {
            player<Neutral>("Ladies and Gentlemen of the Jury, the Fremennik live in wooden huts and the wizards live in towers, guilds and expensive mansions. I think the wizards have done well for themselves. You could say that the barbarians today are still aggressive and likely to get violent, but they're not pillaging and committing genocide. They've turned over a new and bloody leaf.")
        }
        npc<Neutral>("court_judge", "I believe we've heard enough.")
    }

    override suspend fun Player.opposition() {
        if (CourtCases.prosecuting(this)) {
            defence()
            return
        }
        npc<Neutral>("court_prosecutor", "Members of the Jury, I plan to persuade you that the wizards deserve compensation for the damage and distress caused by the barbarians. I will demonstrate that time does not heal wounds, but reparations will help ease the pain. The Prosecution calls Barbarian.")
        CourtTrial.stand(this, 1)
        npc<Quiz>("court_prosecutor", "What was the result of the invasion?")
        npc<Neutral>("court_barbarian", "Many people died, on both sides, filling our tales with noble, honourable deaths. We gained land and settled there, forming the Barbarian Village, as outsiders call it.")
        npc<Neutral>("court_prosecutor", "You and your people have gained considerably from the invasion, building on land that is soaked with the blood of wizards! Compensation is their right.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_prosecutor", "The Prosecution calls Wizard.")
        CourtTrial.stand(this, 2)
        npc<Quiz>("court_prosecutor", "What was the result of the invasion?")
        npc<Neutral>("court_wizard", "The use of magic was almost lost to us! Runes were scarce and few wizards remained to pass their knowledge on to apprentices. The invasion nearly wiped us out.")
        npc<Neutral>("court_prosecutor", "Which would have been an utter tragedy! Magic has brought us so much, and the wizards should be thanked for it.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_prosecutor", "Ladies and Gentlemen of the Jury, I have presented conclusive evidence that the wizards should be given reparations for past losses.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_prosecutor", "The wizards were nearly wiped out by the actions of these people. Compensation is not only deserved, but will help to get them back on their feet.")
    }

    private suspend fun Player.defence() {
        npc<Neutral>("court_defender", "Members of the Jury, I plan to persuade you that the current generation of Fremennik can't be held responsible for the actions of the past. The Defence calls Baba Yaga.")
        CourtTrial.stand(this, 3)
        npc<Quiz>("court_defender", "Why did the Lunar Clan split up? I mean, the Lunar Clan was once Fremennik, wasn't it?")
        npc<Neutral>("baba_yaga", "We split once the founder of our clan discovered runecrafting.")
        npc<Quiz>("court_defender", "The Fremennik discovered runecrafting?")
        npc<Neutral>("baba_yaga", "Runes were thought to be gifts from the gods and precious commodities. The founder of our clan then happened upon the essence mine, and discovered that we didn't need gods to make runes. The leaders of the Fremennik felt this was a religious affront, and that runecrafting was heresy. Infighting sparked in the tribes and, to save us all from self- destruction, the Lunar Clan removed themselves to the Lunar Isle.")
        npc<Neutral>("court_defender", "So, we have the Fremennik to thank for knowing how to make runes! Without their discovery, the wizards would have made little or no progress.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_defender", "The Defence calls Olaf the Bard.")
        CourtTrial.stand(this, 5)
        npc<Quiz>("court_defender", "What was the result of the invasion?")
        npc<Neutral>("olaf_the_bard", "The invasion accomplished what all invasions do: destruction and loss of life. Good things did come as a result, too. There was the exchange of ideas and goods, and the opening of communication between different peoples. Many brothers and sisters settled in the far lands and led good lives there, getting on well with their neighbours.")
        npc<Neutral>("court_defender", "Although the initial invasion was a tragedy, much good has come from it.")
        CourtTrial.juryNods(this)
        npc<Neutral>("court_judge", "I think that will be enough. It's time for you to summarise your case to the Jury.")
        npc<Neutral>("court_defender", "Ladies and Gentlemen of the Jury, I have attempted to persuade you that the Fremennik, as a people, are not responsible for the actions of previous generations.")
        CourtTrial.stand(this, 0)
        npc<Neutral>("court_defender", "What happened was tragic, but no amount of compensation will change the past.")
    }

    companion object {
        private const val CASE = 16
        private val WITNESSES = listOf("Barbarian.", "Wizard.", "Baba Yaga.", "Entrance guardian.", "Olaf the Bard.")
    }
}

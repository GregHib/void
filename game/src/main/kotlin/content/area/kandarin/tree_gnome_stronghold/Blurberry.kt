package content.area.kandarin.tree_gnome_stronghold

import content.entity.combat.hit.damage
import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.*
import content.entity.player.inv.item.addOrDrop
import content.quest.miniquest.alfred_grimhands_barcrawl.barCrawlDrink
import content.quest.miniquest.alfred_grimhands_barcrawl.onBarCrawl
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * https://oldschool.runescape.wiki/w/Transcript:Blurberry
 */
class Blurberry : Script {

    init {
        npcOperate("Talk-to", "blurberry") { (target) ->
            val stage = get("blurberry_training", "unstarted")
            if (stage == "unstarted") {
                introduction(target)
            } else if (onBarCrawl(target)) {
                choice {
                    option("I'm doing Alfred Grimhand's barcrawl.") {
                        barCrawl(target)
                    }
                    option("I'm here about the cocktail making.") {
                        // TODO proper message
                        training(stage)
                    }
                }
            } else {
                training(stage)
            }
        }

        itemOnNPCOperate("barcrawl_card", "blurberry") { (target) ->
            if (containsVarbit("barcrawl_signatures", "fire_toad_blast")) {
                return@itemOnNPCOperate
            }
            barCrawl(target)
        }
    }

    private suspend fun Player.introduction(target: NPC) {
        player<Neutral>("Hello.")
        npc<Idle>("Well hello there traveller. If you're looking for a cocktail the barman will happily make you one.")
        npc<Idle>("Or if you're looking for some training in cocktail making, then I'm your gnome! Aluft Gianne jnr. is looking for gnome cooks, barmen and barwomen to help in his new venture, so it's a useful skill to have. I'm sure the human ${if (male) "girls" else "boys"} will like it as well.")
        choice {
            option<Neutral>("No thanks, I prefer to stay this side of the bar.")
            if (onBarCrawl(target)) {
                option("I'm doing Alfred Grimhand's barcrawl.") {
                    barCrawl(target)
                }
            }
            option<Happy>("Ok then I'll give it a go.") {
                npc<Happy>("Excellent. It's not an easy job, I'll have to try you out first. I'm sure you'll be great though.")
                npc<Neutral>("Here, take this cocktail guide. The book tells you how to make all the cocktails we serve. I'll tell you what I need and you can make them.")
                addOrDrop("cocktail_guide")
                set("blurberry_training", "started")
                player<Happy>("Sounds easy enough.")
                npc<Neutral>("Take a look at the book then come and talk to me.")
            }
        }
    }

    private suspend fun Player.training(stage: String) {
        when (stage) {
            "started" -> firstCocktail()
            "fruit_blast" -> fruitBlast()
            "pineapple_punch" -> pineapplePunch()
            "wizard_blizzard" -> wizardBlizzard()
            "short_green_guy" -> shortGreenGuy()
            else -> work()
        }
    }

    private suspend fun Player.firstCocktail() {
        player<Neutral>("Hello Blurberry.")
        npc<Quiz>("Hi, are you ready to make your first cocktail?")
        player<Happy>("Absolutely.")
        npc<Neutral>("Ok then, to start with make a Fruit Blast. Here, you'll need these ingredients, but I'm afraid I can't give you any more if you mess up.")
        set("blurberry_training", "fruit_blast")
        give("lemon" to 2, "orange" to 1, "pineapple" to 1, "cocktail_shaker" to 1, "cocktail_glass" to 1, "knife" to 1)
        statement("Blurberry gives you two lemons, one orange, one pineapple, a cocktail shaker, a glass and a knife.")
    }

    private suspend fun Player.fruitBlast() {
        npc<Quiz>("So where's my Fruit Blast?")
        if (!inventory.contains("fruit_blast")) {
            unfinished("fruit_blast", "Fruit Blast") {
                npc<Neutral>("I don't know what you have there but it's no Fruit Blast!")
            }
            return
        }
        player<Happy>("Here you go.")
        if (!taste("fruit_blast", "Fruit Blast", "pineapple" to 3, "orange" to 2, "lemon" to 1, "lime" to 1)) {
            return
        }
        npc<Happy>("Hmmm... not bad, not bad at all.")
        npc<Quiz>("Now can you make me a Pineapple Punch? I can give you what you need, but again I won't be able to give you any more if you make a mistake.")
        statement("Blurberry gives you three pineapples, a pair of oranges, a lemon and a lime.")
        npc<Neutral>("Let me know when it's done.")
    }

    private suspend fun Player.pineapplePunch() {
        player<Neutral>("Hello Blurberry.")
        npc<Quiz>("How are you faring with the Pineapple Punch?")
        if (!inventory.contains("pineapple_punch")) {
            unfinished("pineapple_punch", "Pineapple Punch") {
                player<Neutral>("I haven't managed to make it yet.") // TODO proper message
                npc<Neutral>("Ok, it's one Pineapple Punch I need. Let me know when it's done.") // TODO proper message
            }
            return
        }
        player<Happy>("Here you go.")
        if (!taste("pineapple_punch", "Pineapple Punch", "vodka" to 2, "gin" to 1, "lemon" to 1, "pineapple" to 1, "lime" to 2, "orange" to 1)) {
            return
        }
        npc<Happy>("Not bad, not bad at all.... I can certainly sell drinks of that quality.")
        npc<Happy>("Okay then let's try something with some real booze in it! Make me a Wizard Blizzard.")
        statement("Blurberry gives you some vodka, gin, a lemon, a pineapple, a pair of limes and an orange.")
    }

    private suspend fun Player.wizardBlizzard() {
        player<Neutral>("Hello Blurberry.")
        npc<Quiz>("Hello, how did it go with the Wizard Blizzard.")
        if (!inventory.contains("wizard_blizzard")) {
            unfinished("wizard_blizzard", "Wizard Blizzard") {
                player<Neutral>("I haven't managed to make it yet.")
                npc<Neutral>("Ok, it's one Wizard Blizzard I need. Let me know when it's done.")
            }
            return
        }
        player<Happy>("Here, try some.")
        if (!taste("wizard_blizzard", "Wizard Blizzard", "vodka" to 1, "lime" to 4, "equa_leaves" to 1)) {
            return
        }
        npc<Happy>("Well that is both Wizardy and Blizzardy. You're quite a bartender.")
        npc<Neutral>("Okay, let's test you once more. Make me a SGG, then we'll see if you have what it takes.")
        player<Quiz>("A what?")
        npc<Neutral>("A Short Green Guy, and don't bring me a gnome. Here's all you need.")
        player<Neutral>("Ok, I'll try my best.")
        npc<Happy>("I'm sure you'll make a great barman.")
    }

    private suspend fun Player.shortGreenGuy() {
        player<Neutral>("Hi Blurberry.")
        npc<Quiz>("So, have you got my Short Green Guy?")
        if (!inventory.contains("short_green_guy")) {
            unfinished("short_green_guy", "SGG") {
                npc<Neutral>("I don't know what you have there but it's no Short Green Guy!") // TODO proper message
            }
            return
        }
        player<Happy>("Here you go.")
        if (!taste("short_green_guy", "SGG")) {
            return
        }
        npc<Happy>("Ooh, that's a frisky little number. Very tart, how it should be. Excellent. Well I'm happy to recommend you to the Giannes. You truly are a gnomish bartender now..")
        work()
    }

    private suspend fun Player.work() {
        npc<Quiz>("Well your training is over $name. Are you interested in some work?")
        player<Neutral>("I may be...")
        npc<Neutral>("I think you're almost ready to do some work for Aluft Gianne Jnr. He is in charge of a new family venture: Gnome Food Delivery. There are good tips to be made if you make and deliver gnome foods - though you may have to travel all over Gielinor to fulfil some of the other orders...")
        npc<Neutral>("However, you'll need some basic gnome cooking training if you want to work for Lufty. Go and have a chat with his Dad, Aluft Gianne Snr. He'll tell you what you need to do.")
        player<Happy>("Thanks for your help!")
    }

    private suspend fun Player.unfinished(drink: String, name: String, excuse: suspend Player.() -> Unit) {
        if (inventory.contains("premade_$drink")) {
            player<Neutral>("I think I've got one.")
            npc<Neutral>("No, I need you to make the $name yourself. I'm afraid it doesn't really work if you try to sell the bar its own drinks.")
            return
        }
        if (inventory.contains("cocktail_shaker")) {
            excuse()
            return
        }
        choice {
            option("I'm afraid I lost the cocktail shaker you gave to me.") {
                npc<Neutral>("I can see how that would make it hard to mix cocktails. I'll give you another one, but please try not lose any more.")
                addOrDrop("cocktail_shaker")
            }
            option<Neutral>("I've not finished yet.") {
                npc<Neutral>("Ok, well let me know when you're done.")
            }
        }
    }

    /**
     * Hands over the ingredients for the next cocktail straight away, so they aren't lost by leaving the conversation.
     */
    private suspend fun Player.taste(drink: String, name: String, vararg next: Pair<String, Int>): Boolean {
        if (!inventory.remove(drink)) {
            return false
        }
        set(
            "blurberry_training",
            when (drink) {
                "fruit_blast" -> "pineapple_punch"
                "pineapple_punch" -> "wizard_blizzard"
                "wizard_blizzard" -> "short_green_guy"
                else -> "completed"
            },
        )
        give(*next)
        statement("You give Blurberry the $name. He takes a sip...")
        return true
    }

    private fun Player.give(vararg items: Pair<String, Int>) {
        for ((item, amount) in items) {
            addOrDrop(item, amount)
        }
    }

    private suspend fun Player.barCrawl(target: NPC) = barCrawlDrink(
        target,
        start = { npc<Happy>("Ah, you've come to the best stop on your list! I'll give you my famous Fire Toad Blast! It'll cost you 10 coins.") },
        effects = { damage(10) },
    )
}

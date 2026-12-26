package content.minigame.champions_challenge

import content.entity.player.bank.bank
import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.skill.summoning.follower
import content.skill.summoning.pet.pet
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile

/**
 * https://runescape.wiki/w/Transcript:Larxus
 * Lines about reward lamps, weekly rematches and unlocking champions are from 2015 and later so aren't included.
 */
class Larxus : Script {

    init {
        npcOperate("Talk-to", "larxus_champions_challenge") {
            val lesser = ChampionFight.lesserDefeated(this)
            val human = get("champion_defeated_human", false)
            when {
                lesser >= ChampionFight.HUMAN_CHALLENGE && !human -> if (offer(Rows.get("champions.human"))) {
                    return@npcOperate
                }
                lesser >= ChampionFight.GNOME_CHALLENGE && human && !get("champion_defeated_gnome", false) -> if (offer(Rows.get("champions.gnome"))) {
                    return@npcOperate
                }
                !get("champion_defeated_leprechaun", false) -> if (offerTraining()) {
                    return@npcOperate
                }
            }
            giveBeads()
            giveRewards()
            npc<Quiz>("Is there something I can help you with?")
            menu(questions = true)
        }

        itemOnNPCOperate("*_champions_scroll", "larxus_champions_challenge") { (target, item) ->
            talkWith(target)
            val champion = Tables.get("champions").rows().first { it.item("scroll") == item.id }
            if (get("champion_defeated_${champion.rowId}", false)) {
                inventory.remove(item.id)
                // https://runescape.wiki/w/Champion%27s_scroll?oldid=3661170
                npc<Neutral>("You've already defeated this champion, the challenge is void.")
                return@itemOnNPCOperate
            }
            npc<Neutral>("So, you want to accept the challenge, huh? Well, there are some specific rules for these champion fights. For this fight ${champion.string("rule")} Do you still want to proceed?")
            accept(champion)
        }

        // https://runescape.wiki/w/Larxus?oldid=3745162
        itemOnNPCOperate("court_summons", "larxus_champions_challenge") { (target) ->
            talkWith(target)
            npc<Neutral>("That's great, now go show someone who's interested.")
        }
    }

    /**
     * @return whether the challenge was accepted
     */
    private suspend fun Player.offer(champion: RowDefinition): Boolean {
        npc<Neutral>("${champion.string("rule")} Do you want to accept the challenge?")
        return accept(champion)
    }

    private suspend fun Player.accept(champion: RowDefinition): Boolean {
        var accepted = false
        choice {
            option("Yes, let me at him!") {
                accepted = true
                if (follower != null || pet != null) {
                    npc<Neutral>("Sorry, but I'm not going to let you down there with that follower.")
                    npc<Neutral>("This is a challenge between you and the champion, not some multi-way brawl with everyone allowed!")
                    return@option
                }
                set("champion_challenge", champion.rowId)
                open(statue, "champions_statue_closed", "champions_statue_opened")
                npc<Neutral>("Your challenger is ready. Please go down through the trapdoor when you're ready.")
            }
            option<Neutral>("No thanks, I'll pass.")
        }
        return accepted
    }

    private suspend fun Player.offerTraining(): Boolean {
        if (get("completed_champions_challenges", 0) == 0) {
            npc<Happy>("Welcome to the Champions' Arena! If you ever find a champion's scroll during your adventures, here's where the duel will take place.")
            npc<Neutral>("If you want to experience what it is like to fight a champion, I have an informal challenge issued to you by the Leprechaun Champion.")
            npc<Neutral>("The rules of this fight are: No items allowed. Do you want to accept the challenge?")
        } else {
            npc<Neutral>("The Leprechaun Champion has issued an informal challenge. He has stated that there will be no items allowed for this fight. Do you want to accept the challenge?")
        }
        var accepted = false
        choice {
            option("Yes, let me at him!") {
                accepted = true
                if (!ChampionRules.allowsItems(this, Rows.get("champions.leprechaun"))) {
                    npc<Neutral>("I believe I mentioned that you can't have any items with you for this fight.")
                    return@option
                }
                if (follower != null || pet != null) {
                    npc<Neutral>("Sorry, but I'm not going to let you face the Leprechaun Champion with that follower.")
                    npc<Neutral>("This is a challenge between you and the champion, not some multi-way brawl with everyone allowed!")
                    return@option
                }
                set("champion_challenge", "leprechaun")
                open(trapdoor, "champions_training_trapdoor_closed", "champions_training_trapdoor_opened")
                npc<Neutral>("Due to the informal nature of this challenge, it will take place in the training room. Your challenger is waiting for you there. Please go down through the trapdoor when you're ready.")
            }
            option<Neutral>("No thanks, I'll pass.")
        }
        return accepted
    }

    private fun open(tile: Tile, closed: String, opened: String) {
        GameObjects.findOrNull(tile, closed)?.replace(opened, ticks = OPEN_TICKS)
    }

    private suspend fun Player.giveBeads() {
        if (get("completed_champions_challenges", 0) == 0 || get("champions_calling_beads_claimed", false)) {
            return
        }
        npc<Happy>("The champions would like to congratulate you for your accomplishments in this arena.")
        if (inventory.isFull()) {
            npc<Neutral>("Sadly, though, you seem to have no inventory space to receive the reward they have for you. I'll keep it here until you have space for it.")
            return
        }
        npc<Neutral>("They would like you to have these calling beads. When used, they will call a banner carrier to you, and it will display your accomplishments in this arena.")
        npc<Neutral>("The banner will display the total number of champions' scrolls and Champion of Champions you have defeated, or will proudly bear a picture of their individual race.")
        npc<Neutral>("The banner carrier will be more than happy to change the banner on demand.")
        if (inventory.add("calling_beads")) {
            set("champions_calling_beads_claimed", true)
            item("calling_beads", "Larxus hands you a bag of calling beads.")
        }
    }

    private suspend fun Player.giveRewards() {
        if (!get("champion_defeated_gnome", false)) {
            return
        }
        val remaining = unclaimedScrolls(this)
        val coins = !get("champions_coins_claimed", false)
        if (remaining <= 0 && !coins) {
            return
        }
        val scrolls = remaining.coerceAtMost(inventory.spaces)
        if (scrolls > 0 && inventory.add("scroll_of_knowledge", scrolls)) {
            if (scrolls < remaining) {
                npc<Neutral>("Here are some of the rewards you earned for defeating the Gnome Champions of Champions, Glophren. I'll give you the rest when you have some free space in your inventory for it.")
            } else {
                npc<Happy>("Greetings. Here are the rewards you earned for defeating the Gnome Champions of Champions, Glophren.")
            }
        }
        if (coins && inventory.add("coins", COINS)) {
            set("champions_coins_claimed", true)
            npc<Happy>("Here is also a cash reward of 50,000 coins for defeating the Gnome Champions of Champions, Glophren.")
        } else if (scrolls <= 0) {
            npc<Neutral>("Greetings. I have some rewards for you for defeating the Gnome Champions of Champions, Glophren. However, you'll need some space in your inventory.")
        }
    }

    private suspend fun Player.menu(questions: Boolean) {
        val challenged = Tables.get("champions").rows().any { it.int("index") > 0 && inventory.contains(it.item("scroll")) && !get("champion_defeated_${it.rowId}", false) }
        choice {
            if (challenged) {
                option<Quiz>("I was given a challenge. What now?") {
                    npc<Neutral>("Well, pass it here and we'll get you started.")
                }
            }
            if (get("champion_defeated_gnome", false)) {
                option<Quiz>("I've defeated all the champions. What now?") {
                    npc<Neutral>("Keep a watch out. More champions may rise to test your mettle in the future.")
                }
            }
            if (questions) {
                if (get("champions_calling_beads_claimed", false) && !ownsItem("calling_beads")) {
                    option<Neutral>("I have lost my calling beads.") {
                        replaceBeads()
                    }
                }
                option<Quiz>("What is this place?") {
                    npc<Neutral>("This is the Champions' Arena. The champions of various races use it to duel those they deem worthy of the honour. Anything else?")
                    menu(questions = false)
                }
            }
            option<Neutral>("Nothing, thanks.")
        }
    }

    private suspend fun Player.replaceBeads() {
        if (!inventory.add("calling_beads")) {
            npc<Neutral>("That's alright. I'll give you some more when you have some space in your inventory for them.")
            return
        }
        npc<Happy>("That's alright. Please take these as replacements.")
        item("calling_beads", "Larxus hands you a bag of calling beads.")
        player<Happy>("Thank you.")
    }

    companion object {
        private const val KNOWLEDGE_SCROLLS = 4
        private const val COINS = 50_000
        private const val OPEN_TICKS = 100 // TODO unverified
        private val statue = Tile(3184, 9766)
        private val trapdoor = Tile(3189, 9764)

        /**
         * Scrolls of knowledge which haven't been used and aren't owned, as Larxus replaces those which are lost
         * https://runescape.wiki/w/Scroll_of_knowledge
         */
        fun unclaimedScrolls(player: Player): Int {
            val owned = listOf(player.inventory, player.bank, player.beastOfBurden).sumOf { it.count("scroll_of_knowledge") }
            return (KNOWLEDGE_SCROLLS - player["champions_knowledge_scrolls_used", 0] - owned).coerceAtLeast(0)
        }
    }
}

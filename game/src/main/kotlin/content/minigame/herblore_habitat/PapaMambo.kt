package content.minigame.herblore_habitat

import content.entity.npc.shop.openShop
import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Cackle
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Laugh
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.ChoiceOption
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.intEntry
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import net.pearx.kasechange.toLowerSpaceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

/**
 * https://runescape.wiki/w/Transcript:Papa_Mambo
 */
class PapaMambo : Script {

    init {
        npcOperate("Talk-to", "papa_mambo_kharazi_jungle") {
            updateJadinkoWeek()
            when {
                claimable(god = false) -> normalReward()
                claimable(god = true) -> godReward()
                get("habitat_talked_to_mambo", false) -> {
                    npc<Laugh>("Heh heh heh. What can I do for you, my friend?")
                    menu()
                }
                else -> {
                    set("habitat_talked_to_mambo", true)
                    npc<Laugh>("Heh heh heh.")
                    chat()
                }
            }
        }

        npcOperate("Build", "papa_mambo_kharazi_jungle") {
            build()
        }

        npcOperate("Ward-off", "papa_mambo_kharazi_jungle") {
            ward()
        }

        interfaceOption("Ward", "jadinko_ward:*") {
            closeMenu()
            ward(it.component)
        }

        playerSpawn {
            if (contains("jadinko_ward")) {
                timers.restart("jadinko_ward")
            }
        }

        timerStart("jadinko_ward") { TimeUnit.MINUTES.toTicks(1) }

        timerTick("jadinko_ward") {
            if (dec("jadinko_ward_minutes") <= 0) Timer.CANCEL else Timer.CONTINUE
        }

        timerStop("jadinko_ward") { logout ->
            if (!logout) {
                message("Papa Mambo is no longer warding off ${get("jadinko_ward", "")} jadinkos.") // TODO proper message
                clear("jadinko_ward")
            }
        }
    }

    private suspend fun Player.menu() {
        choice("Choose an option:") {
            option("I just came to chat.") {
                chat()
            }
            option("Can I see what's in your shop?") {
                openShop("papa_mambos_shop")
            }
            option("I'd like you to build something for me.") {
                build()
            }
            option("Can you ward off certain jadinkos for me?") {
                ward()
            }
            if (!get("habitat_free_seeds", false)) {
                option("Do you have any free seeds?") {
                    freeSeeds()
                }
            }
        }
    }

    private suspend fun Player.chat() {
        choice {
            option<Quiz>("Why are you laughing?") {
                npc<Laugh>("Heh heh heh. Can you not hear her joke? It not one of her best, but it's still a good one.")
                choice {
                    whoseJoke()
                    whatIsThisPlace()
                    whoAreYou()
                    talkedEnough()
                }
            }
            whatIsThisPlace()
            whoAreYou()
            talkedEnough()
        }
    }

    private fun ChoiceOption.whoseJoke(): Unit = option("Whose joke?") {
        player<Quiz>("Whose joke are you talking about?")
        npc<Laugh>("Why, the vine's joke, of course. Can you hear someone else round here? Perhaps you're going crazy?")
        choice {
            option("She?") {
                player<Quiz>("Why do you refer to the vine as 'she'?")
                npc<Neutral>("Because she is female.")
                player<Quiz>("How do you know? I mean...she's a plant.")
                npc<Laugh>("Heh heh heh, she told me that she's a lady. She's telling you now, can you not hear her?")
                choice {
                    option<Neutral>("Yes I can hear her.") {
                        npc<Happy>("Oh good, ah am so glad you can hear her. She has been nagging me since you arrived. Between you an' me, she can be quite annoying at times.")
                        choice {
                            option<Neutral>("She's telling me that you should give up all your gold coins.") {
                                npc<Sad>("Ah. You sadden me. I had hoped you could hear her beautiful singing, but you clearly cannot. I pay you no ill will, the loss is yours my friend.")
                                whoOrWhat()
                            }
                            option<Neutral>("I thought her joke wasn't that bad.") {
                                npc<Laugh>("Heh heh heh, you should hear her on a full moon. She's always on top form in the moonlight.")
                                whoOrWhat()
                            }
                        }
                    }
                    option<Neutral>("Obviously not. You're clearly mad.") {
                        npc<Neutral>("Oh, she talks, my friend. If only you could listen.")
                        whoOrWhat()
                    }
                }
            }
            whatIsThisPlace()
            whoAreYou()
            talkedEnough()
        }
    }

    private suspend fun Player.whoOrWhat() {
        choice {
            whoAreYou("Tell me about yourself.")
            whatIsThisPlace()
            talkedEnough("I'll leave you be for now.")
        }
    }

    private fun ChoiceOption.whatIsThisPlace(): Unit = option<Quiz>("What is this place?") {
        npc<Neutral>("Oh, I see you have taken an interest in this little vine. I grew this vine from a root cutting of the Jade Vine to the north. She was a little clumsy and cut me while I took it.")
        npc<Neutral>("I have since imbued the cutting with my own magic, to help make her what she is today. She grows food for her jadinkos and extends her arms so that they can find home in her shade.")
        npc<Neutral>("And she grows different tings; each ting is nectar to one type of jadinko... but poison to another. Encourage her to grow different combinations of plants and watch as different jadinkos are drawn into her embrace.")
        player<Quiz>("What would be the point of attracting different jadinkos?")
        npc<Neutral>("Aside from the joy of seeing nature's majesty? Ah suppose you could hunt the jadinkos you attract. They have special properties you could use. I have some special marasamaw traps that will catch them, if you have the skill.")
        npc<Neutral>("The jadinkos here are part of the vine herself. They are infused with her magic. Once hunted, they could provide ingredients for powerful new potions, if you have the know-how.")
        if (get("habitat_free_seeds", false)) {
            npc<Neutral>("Ah, but you are skilled with this knowledge. No longer do you need my gifts.")
        } else {
            freeSeeds()
        }
        aboutJadinkos()
    }

    private suspend fun Player.freeSeeds() {
        npc<Happy>("'Ere, as you are new to this vine, take this little gift from me.")
        val added = inventory.transaction {
            add("red_blossom_seed")
            add("green_blossom_seed")
            add("blue_blossom_seed")
        }
        if (!added) {
            npc<Sad>("Alas, you not 'ave room for this gift.")
            return
        }
        set("habitat_free_seeds", true)
        item("red_blossom_seed", "Papa Mambo hands you a red vine blossom seed, a green vine blossom seed and a blue vine blossom seed.")
        npc<Happy>("Use them to make this vine bloom an' blossom, so many jadinkos will come. If you run out, you can buy more from me.")
    }

    private suspend fun Player.aboutJadinkos() {
        choice {
            option<Quiz>("What are jadinkos?") {
                npc<Laugh>("Heh heh, that is the name I's given to the strange creatures that live here. It has a nice ring to it, I's thinking.")
                choice {
                    differentPlants("So, you say that different plants attract different creatures?")
                    potions()
                    whoAreYou()
                    talkedEnough("I'll leave you be.")
                }
            }
            differentPlants("So, you say that different plants attract different jadinkos?")
            potions()
            whoAreYou()
            talkedEnough("I'll leave you be.")
        }
    }

    private fun ChoiceOption.differentPlants(text: String): Unit = option(text) {
        player<Quiz>("So, you say that different plants attract different creatures?")
        npc<Neutral>("Oh yes. The vine is home to many variations of the strange jadinkos that wander here. Each one is attracted by different combinations of plants and environmental features.")
        npc<Neutral>("And some can only be attracted by those who have used a special juju potion on the flowers. Drawn to the magic like a moth to a flame, they are.")
        npc<Neutral>("Most jadinkos, they like the same ting and will always be attracted by that combination. But there are jadinkos whose tastes are fickle and their requirements change every week or so.")
        npc<Neutral>("These fickle creatures, when captured, give you ingredients that can enhance your mastery of this strange habitat. They can be used to make your experience here...more rewarding...")
        npc<Neutral>("...if you can attract 'em and catch 'em, that is.")
        player<Quiz>("Is there any reason to catch them all?")
        npc<Laugh>("Heh heh heh, of course! If you are skilled enough to catch one of each jadinko type that wander 'ere, come and speak to me. I will have a reward for you.")
        choice {
            potions()
            whoAreYou()
            talkedEnough("I'll leave you be.")
        }
    }

    private fun ChoiceOption.potions(): Unit = option<Neutral>("Tell me about the potions I can make.") {
        npc<Neutral>("These potions are different from others you can create. First, they be uniquely tied to you, your essence. No other can benefit from them.")
        npc<Neutral>("Second, they open up new ways of seeing the world and finding new rewards. Each is different and provides a special benefit.")
        npc<Neutral>("Perhaps, most important, is the juju hunter potion you can create, for this potion will attract new creatures to this vine.")
        npc<Neutral>("These juju potions cannot be made in a normal potion vial. They must be made in a specially created juju vial, for only they can hold the power.")
        player<Quiz>("Where can I get a juju vial from?")
        npc<Laugh>("Heh heh heh. I's only one that sells them, strangely enough. Heh heh heh.")
        choice {
            differentPlants("So, you say that different plants attract different jadinkos?")
            whoAreYou()
            talkedEnough("I'll leave you be.")
        }
    }

    private fun ChoiceOption.whoAreYou(text: String = "Who are you?"): Unit = option<Quiz>(text) {
        npc<Neutral>("I am Papa Mambo, shaman and protector of this vine. Once, I was the shaman of Shilo Village, and now I's a keeper of this vine.")
        choice {
            option<Quiz>("Why did you leave the village?") {
                npc<Cackle>("Heh heh heh heh heh. We did not see eye to eye on all tings. Heh heh. Some thought my studies were...unnerving. But it always seemed such a shame leaving the dead buried, when there was such good work they could do.")
            }
            whatIsThisPlace()
            talkedEnough()
        }
    }

    private fun ChoiceOption.talkedEnough(text: String = "I've talked enough for now."): Unit = option(text) {
        player<Neutral>("I'll leave you be for now.")
        npc<Neutral>("You may be wanting to visit the druid. He's learning about this habitat, like you, and may be able to share the knowledge he has gained. Goodbye, ma friend.")
    }

    private suspend fun Player.build() {
        npc<Quiz>("What would you like me to build?")
        buildFirst()
    }

    private suspend fun Player.buildFirst() {
        choice {
            option("Nothing.") {
                demolish()
            }
            option("Pond.") {
                build("pond")
            }
            option("Tall grass.") {
                build("tall_grass")
            }
            option("Abandoned house.") {
                build("abandoned_house")
            }
            option("More choices.") {
                buildSecond()
            }
        }
    }

    private suspend fun Player.buildSecond() {
        choice {
            option("Thermal vent.") {
                build("thermal_vent")
            }
            option("Standing stones.") {
                build("standing_stones")
            }
            option("Dark pit.") {
                build("dark_pit")
            }
            option("Boneyard.") {
                build("boneyard")
            }
            option("Back.") {
                buildFirst()
            }
        }
    }

    private suspend fun Player.demolish() {
        npc<Quiz>("Oh, starting from scratch, are we?")
        choice {
            option("Yes, tear it all down.") {
                set("habitat_feature", "none")
                npc<Neutral>("You no longer have an environmental feature in place.")
            }
            option("No, leave it as it is!") {
                npc<Neutral>("Not to worry. Come back to me if you change your mind.")
            }
        }
    }

    private suspend fun Player.build(feature: String) {
        if (get("habitat_feature", "none") == feature) {
            statement("You already have that feature in place. No need to build it again.")
            return
        }
        val cost = Tables.int("habitat_features.$feature.cost")
        val article = when (feature) {
            "tall_grass", "standing_stones" -> ""
            "abandoned_house" -> "an "
            else -> "a "
        }
        npc<Neutral>("Building $article${feature.toLowerSpaceCase()} will cost you ${cost.toDigitGroupString()} gold.")
        choice {
            option("Pay Papa Mambo to build the feature.") {
                if (!inventory.remove("coins", cost)) {
                    player<Sad>("I don't have enough coins.") // TODO proper message
                    return@option
                }
                set("habitat_feature", feature)
                npc<Laugh>("Heh heh heh. Good, my friend, I'll start work on your environmental feature. It'll be ready in a heartbeat.")
            }
            option("Don't pay Papa Mambo to build the feature.") {
                npc<Neutral>("Oh well, perhaps 'nother time.")
            }
        }
    }

    /**
     * Only jadinkos which have been attracted before can be warded away, those which are tracked or named after gods never can
     * https://runescape.wiki/w/Striped_vine?oldid=4452399
     * https://runescape.wiki/w/File:Jadinko_warding_interface.png
     */
    private suspend fun Player.ward() {
        val known = Tables.get("jadinkos").rows().map { it.rowId }.filter { get("jadinko_known_$it", 0) == 1 }
        if (known.isEmpty()) {
            npc<Laugh>("Heh heh heh, I's can. Heh heh heh. But you best be attracting a jadinko before I's warding them away. I don't believe you've ever even seen one.")
            return
        }
        // TODO proper messages
        val current: String? = get("jadinko_ward")
        if (current != null) {
            npc<Neutral>("I's already warding off the $current jadinkos for you.")
            return
        }
        open("jadinko_ward")
        for (jadinko in Tables.get("jadinkos").rows()) {
            if (jadinko.bool("tracked") || jadinko.bool("god")) {
                continue
            }
            interfaces.sendVisibility("jadinko_ward", "${jadinko.rowId}_model", jadinko.rowId in known)
            interfaces.sendVisibility("jadinko_ward", "${jadinko.rowId}_unknown", jadinko.rowId !in known)
        }
    }

    private suspend fun Player.ward(species: String) {
        if (get("jadinko_known_$species", 0) == 0) {
            return
        }
        // TODO proper messages
        val vines = intEntry("How many striped vines will you give? (15 minutes each)").coerceAtMost(inventory.count("striped_vine"))
        if (vines <= 0 || !inventory.remove("striped_vine", vines)) {
            npc<Neutral>("papa_mambo_kharazi_jungle", "I's be needing striped vines to do that, ma friend.")
            return
        }
        set("jadinko_ward_minutes", vines * 15)
        set("jadinko_ward", species)
        timers.start("jadinko_ward")
        npc<Laugh>("papa_mambo_kharazi_jungle", "Heh heh heh. The $species jadinkos won't be bothering you for ${vines * 15} minutes.")
    }

    private fun Player.claimable(god: Boolean): Boolean {
        if (get(if (god) "god_jadinko_gift_owed" else "jadinko_gift_owed", false)) {
            return true
        }
        return !get(if (god) "god_jadinko_reward_claimed" else "jadinko_reward_claimed", false) && caughtJadinkos(god = false) && (!god || caughtJadinkos(god = true))
    }

    private suspend fun Player.normalReward() {
        if (!get("jadinko_gift_owed", false)) {
            npc<Laugh>("Heh heh heh. You have hunted at least one of each creature that comes 'ere. I am impressed. For your efforts, I offer a gift of knowledge. But, tell me, what would you like knowledge of?")
            val skill = pickSkill("As you wish, but do not take too long.") ?: return
            set("jadinko_reward_claimed", true)
            set("jadinko_gift_owed", true)
            reward(skill, experience(skill))
        }
        val clothes = listOf("witchdoctor_robes", "witchdoctor_legs").filter { !ownsItem(it) }
        if (clothes.isEmpty()) {
            clear("jadinko_gift_owed")
            return
        }
        if (inventory.isFull()) {
            npc<Sad>("Ah, you not have room for my gift. Come back when you have space in your inventory.")
            return
        }
        npc<Happy>("Here, have a little gift from me.")
        val gift = clothes.random(random)
        if (!inventory.add(gift)) {
            return
        }
        clear("jadinko_gift_owed")
        item(gift, "Papa Mambo gives you some ${gift.toLowerSpaceCase()}.")
    }

    private suspend fun Player.godReward() {
        if (!get("god_jadinko_gift_owed", false)) {
            npc<Laugh>("Heh heh heh. As you have caught all the special jadinkos, I's be giving you this extra special gift.")
            val skill = pickSkill("As you wish, but do not take long.") ?: return
            set("god_jadinko_reward_claimed", true)
            set("god_jadinko_gift_owed", true)
            reward(skill, experience(skill) / 2)
        }
        if (!ownsItem("witchdoctor_mask")) {
            if (!inventory.add("witchdoctor_mask")) {
                npc<Sad>("You have no room for the mask. Come back to me when you have room for one item. Then I's be finishing your reward.")
                return
            }
            item("witchdoctor_mask", "Papa Mambo gives you a witchdoctor mask.")
        }
        clear("god_jadinko_gift_owed")
        start("witchdoctor_boost", TimeUnit.MINUTES.toTicks(30))
        npc<Neutral>("You be finding that the shaman clothes give you greater...experience, shall we say, for growing plants, finding jadinkos and making juju potions. This gift will only last for half an hour, though.")
    }

    // https://runescape.wiki/w/Herblore_Habitat?oldid=3875073#Weekly_experience
    private fun Player.experience(skill: Skill): Int {
        val level = levels.getMax(skill)
        return 2 * level * level - 4 * level + 200
    }

    private suspend fun Player.reward(skill: Skill, experience: Int) {
        player<Neutral>("I'd like to improve my ${skill.name}.")
        set("habitat_bonus", true)
        exp(skill, experience.toDouble())
        clear("habitat_bonus")
        // https://youtu.be/Irw3C73U6OQ?t=578
        statement("You receive $experience ${skill.name} experience.")
    }

    private suspend fun Player.pickSkill(declined: String): Skill? {
        val skills = listOf(Skill.Farming, Skill.Hunter, Skill.Herblore)
        val selected = choice(skills.map { "I'd like to improve my ${it.name}." } + "I'll need to think about it for a moment.", "Which skill would you like to improve?")
        if (selected <= skills.size) {
            return skills[selected - 1]
        }
        player<Neutral>("I'll need to think about it for a moment. I'll come back when I've chosen.")
        npc<Neutral>(declined)
        return null
    }
}

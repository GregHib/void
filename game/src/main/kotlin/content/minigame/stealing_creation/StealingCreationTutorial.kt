package content.minigame.stealing_creation

import content.entity.combat.Combat
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.clearHints
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.moveCamera
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

/**
 * The head mystic's training game. One player is walked through gathering, the kiln, the base tables, barriers, fog
 * and pickpocketing in an arena of their own, then shown the score screen and the camp.
 * Each step waits on what the player has done, the head mystic in the base keeps count and holds the arena like any other game.
 */
class StealingCreationTutorial : Script {

    init {
        npcTimerStart("stealing_creation_tutorial") { 1 }

        npcTimerTick("stealing_creation_tutorial") {
            val player = StealingCreation.players(this, "blue").firstOrNull() ?: return@npcTimerTick Timer.CANCEL
            // A lesson that's cut short starts again, so nothing is waited on while one is being given
            if (player.dialogue != null || !player.queue.isEmpty()) {
                return@npcTimerTick Timer.CONTINUE
            }
            if (player.remove<Boolean>("stealing_creation_tutorial_view") == true) {
                player.clearCamera()
                player.interfaces.sendVisibility("stealing_creation_tutorial", "title_layer", false)
            }
            val step = player["stealing_creation_tutorial", INTRODUCTION]
            // Assumed: the lesson's tree is class 2, which nobody under level 20 could chop. Kept up as a boost drains away
            if (step == CHOP && player.levels.get(Skill.Woodcutting) < TREE_LEVEL) {
                player.levels.set(Skill.Woodcutting, TREE_LEVEL)
            }
            if (step == WAIT && !player["stealing_creation_fog", false]) {
                player["stealing_creation_tutorial"] = HIDE
                player.queue("stealing_creation_tutorial") {
                    refuses(player, "leave")
                }
            } else if (done(this, player, step)) {
                val npc = this
                player.queue("stealing_creation_tutorial") {
                    lesson(npc, step)
                }
            }
            Timer.CONTINUE
        }

        npcOperate("Talk-to", "head_mystic_tutorial") { (target) ->
            val step = get("stealing_creation_tutorial", INTRODUCTION)
            choice("What would you like to say?") {
                option<Neutral>("Please, continue with the training.") {
                    npc<Quiz>("head_mystic_tutorial", "Now, where was I...")
                    npc<Neutral>("head_mystic_tutorial", requests.getOrElse(step) { requests[GATHER] })
                }
                option<Sad>("I've lost some of the items I need.") {
                    npc<Neutral>("head_mystic_tutorial", "I will replace any missing items if you need them.")
                    replace(target, step)
                }
                option<Neutral>("I'd like to leave, please.") {
                    npc<Quiz>("head_mystic_tutorial", "Certainly, you may speak to me again later to return here and train. Let us depart.")
                    depart()
                }
            }
        }

        npcOperate("Attack", "grindxplox_unarmed") {
            refuses(this, "attack")
        }

        // He is healed by each blow, so can't be worn down however long the player stands and fights
        npcCombatDamage("grindxplox") {
            levels.set(Skill.Constitution, levels.getMax(Skill.Constitution))
        }

        npcOperate("Pickpocket", "grindxplox_unarmed") { (target) ->
            if (get("stealing_creation_tutorial", INTRODUCTION) != PICKPOCKET) {
                npc<Neutral>("head_mystic_tutorial", "I did not tell you to do that yet.")
                return@npcOperate
            }
            anim("pick_pocket")
            message("You pick ${target.def.name}'s pocket.")
            inventory.add("pickaxe_class_3")
            target.say("Thief!")
            set("stealing_creation_tutorial", RETURN)
            point(StealingCreation.controller(this) ?: return@npcOperate, RETURN)
            npc<Neutral>("head_mystic_tutorial", requests[RETURN])
        }
    }

    /**
     * Whether [player] has done what [step] asked of them
     */
    private fun done(npc: NPC, player: Player, step: Int): Boolean = when (step) {
        INTRODUCTION -> true
        GATHER -> player.inventory.count("sacred_clay_class_1") >= 1
        GATHER_MORE -> player.inventory.count("sacred_clay_class_1") >= FRAGMENTS
        KILN -> StealingCreation.plot(npc, player.tile) == plot(KILN_PLOT)
        HATCHET -> player.inventory.contains("hatchet_class_1")
        BARRIERS -> player.inventory.count("barrier_class_1") >= BARRIERS_MADE
        ESCAPE, RETURN -> StealingCreation.plot(npc, player.tile) == 0
        DEPOSIT -> !player.inventory.contains("barrier_class_1") && player["stealing_creation_deposited", 0] > 0
        TAKE -> player.inventory.contains("barrier_class_1")
        TAKE_ALL -> player.inventory.count("barrier_class_1") >= BARRIERS_MADE
        CHOP -> player.inventory.contains("sacred_clay_class_2")
        PROTECT -> npc.get<IntArray>("stealing_creation_barrier_hp")!![plot(TREE_PLOT)] > 0
        HIDE -> player["stealing_creation_fog", false]
        WAIT -> npc.get<NPC>("stealing_creation_tutorial_enemy")?.tile?.within(tile(npc, TREE_PLOT, 7, 5), 1) == true
        else -> false
    }

    /**
     * What the head mystic says once [step] is done, ending with what to do next
     */
    private suspend fun Player.lesson(npc: NPC, step: Int) {
        when (step) {
            INTRODUCTION -> {
                open("stealing_creation_tutorial")
                tell("This is your base, one of our outposts in the primordial realm. You will be safe in here.")
                look(npc, "Sacred Clay Fragments", 11, 19, 200, 9, 14, 400, 7, 4)
                tell("Outside of these four walls lies sacred clay, which can be formed into many useful items.")
                tell("Your goal is to collect as much clay as possible...")
                look(npc, "Enchanted Storage Table", 15, 15, 200, 3, 3, 350, 1, 10)
                tell("...and return it to the tables within your base.")
                look(npc, "Sacred clay fragments", 11, 19, 200, 9, 14, 400)
            }
            GATHER -> tell("You will also notice that your score increased when you collected the clay. The Holy Ones are pleased with your work!")
            GATHER_MORE -> {
                tell("Excellent. Now you have the clay needed to proceed.")
                tell("Notice that the clay is now exhausted. Usually, there is a lot more clay in each resource point. We'll seek out another clay source later.")
                tell("The clay you have is of very low quality. There are higher quality forms of clay. They are more difficult to collect, but items made out of them will be more powerful.")
                tell("Your team mystic will keep a record of the remaining clay, so you'll quickly be able to see what you are able to collect.")
                tell("Speak to your team mystic to see this information. I will now show you the clay remaining here, and you will see that there is a class 2 tree remaining.")
                StealingCreation.showClay(this)
            }
            KILN -> tell("Good. You can now use the creation kiln to make a hatchet, which you can later use to get higher quality clay from the nearby tree.")
            HATCHET -> {
                tell("Excellent. Notice that your score has increased as a result of your work.")
                tell("Your team's skill-focused players should collect clay and process it into items. The combat-focused players use these items to defend their team and harass the enemy.")
                tell("You must remember this: fighters depend on skillers for equipment, and skillers depend on fighters for safety.")
            }
            BARRIERS -> {
                tell("Good. You will use these barriers later.")
                // He's seen coming, but holds off until the head mystic has finished: a hit would cut the lesson short
                enemy(npc, "grindxplox", tile(npc, ALTAR_PLOT, 2, 5))
                look(npc, "Enemy!", 18, 25, 250, 20, 32, 300, 10, 15)
                tell("An enemy is approaching! He has armour and a weapon made from the sacred clay, so you will not be able to defeat him.")
            }
            ESCAPE -> {
                NPCs.remove(npc.get<NPC>("stealing_creation_tutorial_enemy"))
                npc.clear("stealing_creation_tutorial_enemy")
                tell("Good. You escaped a well-equipped enemy. Any items you bring back to the base will be safe here.")
                tell("If you die during Stealing Creation, you will return to whichever is nearer: your team base or a resource point controlled by your team.")
                tell("You will lose all carried items when you die, unless you have the Protect Item prayer enabled.")
                tell("You will be able to recover your life points, either by eating food made at the creation kilns, or by speaking to the mystic in your base. You'll find that food made from higher quality clay heals more.")
                look(npc, "Altar", 19, 27, 200, 17, 23, 500, 208, 208)
                tell("Also, special altars such as this one will allow you to recover your run energy, Prayer points and Summoning points all at once.")
            }
            DEPOSIT -> tell("Good. Notice that your score has increased. Your objective when you return here will be to bring as much sacred clay to the base as you can.")
            TAKE -> tell("You will notice that when you take an item, your score decreases. If you only take items but do not bring any to the base, you will not do very well!")
            TAKE_ALL -> {
                tell("Good. As you see, this will allow you to select which item you want even when the table is cluttered with many different things.")
                tell("The tools you need to collect clay can be made at a creation kiln.")
                tell("The class of clay used to make a tool will affect its performance. For example, class 3 clay will make a class 3 pickaxe.")
                look(npc, "Tree - class 2", 25, 13, 400, 14, 9, 500, 10, 5)
            }
            CHOP -> {
                tell("You will notice that your score increases more from chopping clay from the tree than when collecting the basic clay earlier. This is because tree clay is of a higher quality.")
                tell("It would be wise to protect this valuable resource against the enemy. You can do this using the barriers you made earlier.")
            }
            PROTECT -> {
                tell("Good. The other team would have to break that barrier down before they could get inside.")
                tell("Now that the tree is protected, let's observe what the enemy makes of your barrier from the safety of a hiding spot.")
            }
            HIDE -> {
                tell("Good. The fog is thick, and when you leave it you may find yourself disoriented, but you will soon find your feet again. Now, wait until the enemy returns.")
                enemy(npc, "grindxplox_unarmed", tile(npc, ALTAR_PLOT, 7, 1)).walkTo(tile(npc, TREE_PLOT, 7, 5))
                clearHints()
                set("stealing_creation_tutorial", WAIT)
                return
            }
            WAIT -> {
                npc.get<NPC>("stealing_creation_tutorial_enemy")?.anim("emote_angry")
                tell("Excellent, the enemy is displeased. Let us add insult to injury by picking his pocket!")
            }
            RETURN -> {
                graduate()
                return
            }
        }
        val next = step + 1
        tell(requests[next])
        set("stealing_creation_tutorial", next)
        point(npc, next)
        if (step == BARRIERS) {
            npc.get<NPC>("stealing_creation_tutorial_enemy")?.let { Combat.combat(it, this) }
        }
    }

    /**
     * The end of the lessons: back to the camp to be shown the score screen, the rewards and the way in
     */
    private suspend fun Player.graduate() {
        tell("Before we return to RuneScape, listen carefully. As with so much in life, your skills will determine what you can do and the equipment you can use.")
        tell("For class 1 items, there is no skill requirement. Class 2 items require level 20 in the related skill; class 3 items require level 40; class 4 items require level 60; and class 5 items require level 80.")
        tell("As an example, to mine clay from a class 3 rock, you'd need level 40 Mining. You would ideally want a class 2 pickaxe or better. After mining, you would end up with some class 3 clay.")
        tell("You could then use that class 3 clay at the creation kiln to make a class 3 dagger, but you would need level 40 Smithing to make it, and level 40 Attack to wield it.")
        tell("It is time for us to return to RuneScape, where you will learn about scores, rewards and setting up a challenge.")
        StealingCreation.exampleScores(this)
        depart()
        tell("You will be scored based on your personal performance in the conflict. This score becomes points, which you can use to purchase reward items.")
        tell("If you take more items from the base than you deposit, you may end up with a negative score, but this will not decrease your reward points from previous battles.")
        tell("Your team is also given a score, and if your team wins you receive a 10% bonus to your personal score.")
        tell("Your team score is based on the amount of clay stored in your base, clay carried at the end of the battle, and any Summoning creatures and items in their inventories.")
        tell("Look at this example scoreboard now, and close it when you are ready to continue.")
        open("stealing_creation_victory")
        while (interfaces.contains("stealing_creation_victory")) {
            delay(1)
        }
        // The camp isn't the one this was recorded in, so the views are of the same things from the same side
        turnCamera(REWARDS, 150, 10, 10)
        moveCamera(REWARDS.add(-3, -7), 450, 10, 10)
        tell("The rewards mystic in the north-east tent will exchange your points for special items. You can ask him for details about these items.")
        tell("Finally, I will show you how to enter the primordial realm. There are two ways you can do this: either as a clan or as part of an all-comer team.")
        turnCamera(PENS.add(-7, 0), 50, 10, 10)
        moveCamera(PENS.add(0, -14), 450, 10, 10)
        tell("This is the all-comer area. You may enter one of the starting areas and, when enough adventurers are gathered, the countdown to conflict will start.")
        turnCamera(PENS.add(7, 0), 50, 10, 10)
        tell("This is the clan area. If you are of sufficient rank within your clan, you can challenge other clans. You can also ally with up to two other clans to help you in the conflict.")
        message("You have completed the Stealing Creation tutorial.")
        clearCamera()
        tell("Now your training is complete. Go forth, and serve the Holy Ones well!")
    }

    private fun Player.depart() {
        clearCamera()
        clearHints()
        StealingCreation.leave(this, deserter = false)
    }

    private suspend fun Player.tell(text: String) = npc<Neutral>("head_mystic_tutorial", text)

    /**
     * Moves the camera to [x], [y] looking at [lookX], [lookY], both counted in tiles from the corner of the base, under a [title]
     */
    private fun Player.look(npc: NPC, title: String, lookX: Int, lookY: Int, lookHeight: Int, x: Int, y: Int, height: Int, turn: Int = 232, speed: Int = 232) {
        val origin = StealingCreation.origin(npc)
        interfaces.sendText("stealing_creation_tutorial", "title", title)
        interfaces.sendVisibility("stealing_creation_tutorial", "title_layer", true)
        turnCamera(origin.add(lookX, lookY), lookHeight, turn, turn)
        moveCamera(origin.add(x, y), height, speed, speed)
        // Put back by the head mystic once the lesson is over, however it ends
        set("stealing_creation_tutorial_view", true)
    }

    /**
     * Points the hint arrow at wherever [step] is done
     */
    private fun Player.point(npc: NPC, step: Int) {
        clearHints()
        val (plot, x, y) = hints[step] ?: return
        markHint(tile(npc, plot, x, y), direction = Direction.WEST, height = 60)
    }

    /**
     * Brings the lesson's enemy into the arena, or returns the one already there
     */
    private fun enemy(npc: NPC, id: String, tile: Tile): NPC {
        val current: NPC? = npc["stealing_creation_tutorial_enemy"]
        if (current != null && current.id == id && current.index != -1) {
            return current
        }
        NPCs.remove(current)
        val enemy = NPCs.add(id, tile)
        npc["stealing_creation_tutorial_enemy"] = enemy
        return enemy
    }

    /**
     * Hands back whatever [step] can't be done without
     */
    private fun Player.replace(npc: NPC, step: Int) {
        val made = inventory.count("barrier_class_1") + if (inventory.contains("hatchet_class_1")) 1 else 0
        if (step in KILN..BARRIERS && inventory.count("sacred_clay_class_1") + made < FRAGMENTS) {
            inventory.add("sacred_clay_class_1", FRAGMENTS - made - inventory.count("sacred_clay_class_1"))
        }
        if (step > BARRIERS && !inventory.contains("hatchet_class_1")) {
            inventory.add("hatchet_class_1")
        }
        val built = npc.get<IntArray>("stealing_creation_barrier_hp")!![plot(TREE_PLOT)] > 0
        if (step in listOf(ESCAPE, DEPOSIT, CHOP, PROTECT) && !built && inventory.count("barrier_class_1") < BARRIERS_MADE) {
            inventory.add("barrier_class_1", BARRIERS_MADE - inventory.count("barrier_class_1"))
        }
    }

    private fun plot(at: Pair<Int, Int>) = at.first + at.second * StealingCreation.GRID

    private fun tile(npc: NPC, at: Pair<Int, Int>, x: Int, y: Int) = StealingCreation.plotTile(npc, plot(at)).add(x, y)

    companion object {
        /**
         * Whether the head mystic stops [player] [doing] something the lesson they are on hasn't asked for, telling them so.
         * Outside the training game nothing is stopped.
         */
        suspend fun refuses(player: Player, doing: String): Boolean {
            val npc = StealingCreation.controller(player) ?: return false
            if (!npc["stealing_creation_tutorial", false]) {
                return false
            }
            val step = player["stealing_creation_tutorial", INTRODUCTION]
            if (doing in allowed.getOrDefault(step, emptySet())) {
                return false
            }
            val making = doing.startsWith("make:")
            when {
                step == BARRIERS && making -> player.npc<Neutral>("head_mystic_tutorial", "No, I told you to make four barriers.")
                step == PROTECT && doing.startsWith("wall:") -> player.npc<Angry>("head_mystic_tutorial", "No. It is the tree that you should build a barrier around.")
                step == WAIT -> {
                    player.message("The head mystic wishes you to remain in the fog until the enemy is at the tree resource you protected with barriers.")
                    player.npc<Angry>("head_mystic_tutorial", "No! Remain in the fog until the enemy is at the tree resource you protected with barriers.")
                }
                step == PICKPOCKET && doing == "attack" -> player.npc<Angry>("head_mystic_tutorial", "No! You should pick the enemy's pocket to see what you can steal.")
                step in corrections -> player.npc<Neutral>("head_mystic_tutorial", corrections.getValue(step))
                doing == "kiln" || making -> player.npc<Neutral>("head_mystic_tutorial", "I did not tell you to do that yet.")
                else -> return false
            }
            return true
        }

        private const val FRAGMENTS = 5
        private const val BARRIERS_MADE = 4
        private const val TREE_LEVEL = 20

        private const val INTRODUCTION = 0
        private const val GATHER = 1
        private const val GATHER_MORE = 2
        private const val KILN = 3
        private const val HATCHET = 4
        private const val BARRIERS = 5
        private const val ESCAPE = 6
        private const val DEPOSIT = 7
        private const val TAKE = 8
        private const val TAKE_ALL = 9
        private const val CHOP = 10
        private const val PROTECT = 11
        private const val HIDE = 12
        private const val WAIT = 13
        private const val PICKPOCKET = 14
        private const val RETURN = 15

        private val BASE_PLOT = 0 to 0
        private val FRAGMENTS_PLOT = 1 to 2
        private val TREE_PLOT = 2 to 1
        private val KILN_PLOT = 2 to 2
        private val ALTAR_PLOT = 2 to 3
        private val FOG_PLOT = 3 to 2

        private val REWARDS = Tile(3142, 3636)
        private val PENS = Tile(3134, 3624)

        /**
         * What the head mystic asks for at each step, said again when asked to continue
         */
        private val requests = listOf(
            "Go out and collect some sacred clay now.",
            "Go out and collect some sacred clay now.",
            "Now collect another four pieces of sacred clay, so that you have five.",
            "Now make your way to the creation kiln, where you will use the clay you have gathered to make some useful items.",
            "Interact with the kiln, and you will find 'Hatchet' listed in the 'Equipment' section.",
            "While you are at the creation kiln, I need you to make something else. Interact with the kiln again and this time make four barriers. They are listed under 'Equipment'.",
            "Bring the items you have made back to the base.",
            "You can store clay and items by using the central deposit table. Try it now to store the barriers you have made, either by choosing the table's 'Deposit' option, or by using a barrier on table.",
            "The barriers seek out their own table at the side of this room. The tables here are enchanted so that each one stores its own type of item.",
            "Now try the other method of taking an item. Right-click on the barrier table and choose 'Take-barrier'. Then choose to take all the class 1 barriers.",
            "Now that the enemy has left, it is safe for you to gather more clay, this time from the tree. Head there now and use your hatchet to chop clay from it.",
            "To set up the barriers, interact with the barrier hotspot around a resource.",
            "Walk into the fog now. The enemy will not be able to see or attack you while you are concealed.",
            "Now, wait until the enemy returns.",
            "You can pickpocket enemies by choosing that option on them. Leave the fog now, then try to pickpocket the enemy.",
            "Good. You have gained a splendid pickaxe. Now, return to the base and speak to me; we will then travel back to RuneScape.",
        )

        /**
         * What can be done at each step without the head mystic objecting
         */
        private val allowed = mapOf(
            GATHER to setOf("fragments"),
            GATHER_MORE to setOf("fragments"),
            KILN to setOf("kiln"),
            HATCHET to setOf("kiln", "make:hatchet"),
            BARRIERS to setOf("kiln", "make:barrier"),
            CHOP to setOf("tree"),
            PROTECT to setOf("tree", "wall:tree_2"),
        )

        /**
         * What the head mystic says to anything else at the steps he is known to object at
         */
        private val corrections = mapOf(
            GATHER to "No. You should collect the clay fragments from the ground.",
            GATHER_MORE to "No. You should collect the clay fragments from the ground.",
            BARRIERS to "No. You should make four barriers at the creation kiln.",
            CHOP to "No. You should chop clay from the tree using your hatchet.",
        )

        /**
         * The plot and the tile on it that the hint arrow marks at each step
         */
        private val hints = mapOf(
            GATHER to Triple(FRAGMENTS_PLOT, 4, 4),
            GATHER_MORE to Triple(FRAGMENTS_PLOT, 4, 4),
            KILN to Triple(KILN_PLOT, 4, 4),
            HATCHET to Triple(KILN_PLOT, 4, 4),
            BARRIERS to Triple(KILN_PLOT, 4, 4),
            ESCAPE to Triple(BASE_PLOT, 2, 2),
            DEPOSIT to Triple(BASE_PLOT, 4, 4),
            TAKE to Triple(BASE_PLOT, 3, 0),
            TAKE_ALL to Triple(BASE_PLOT, 3, 0),
            CHOP to Triple(TREE_PLOT, 4, 3),
            PROTECT to Triple(TREE_PLOT, 2, 1),
            HIDE to Triple(FOG_PLOT, 4, 4),
            RETURN to Triple(BASE_PLOT, 2, 2),
        )
    }
}

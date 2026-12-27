package content.skill.summoning

import content.entity.gfx.areaGfx
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.skill.summoning.pet.pet
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

/**
 * Charlie takes the player's follower slot, so anything which blocks or dismisses a familiar applies to him,
 * and Fluffy is tied to Charlie: following him and leaving when he does.
 * https://runescape.wiki/w/Squirrel_ears
 * https://runescape.wiki/w/Charlie_the_squirrel
 * https://runescape.wiki/w/Fluffy
 * https://www.youtube.com/watch?v=VVnvXsu0zW4 (0:44)
 * https://www.youtube.com/watch?v=9zF7f42rsPo
 * https://www.youtube.com/watch?v=YFh4ya9RTQM (0:52)
 * https://www.youtube.com/watch?v=GrhszbEusb8 (8:48)
 * https://www.youtube.com/watch?v=NiozuWjtLsM (4:30)
 */
class SquirrelEars : Script {

    private companion object {
        const val CHARLIE = "charlie_the_squirrel_pet_easter_2010"
        const val FLUFFY = "fluffy_pet_easter_2010"

        // Guessed, no source gives how long the squirrels stay
        const val LIFETIME_MINUTES = 3

        // "they can only be summoned once every 30 minutes" https://runescape.wiki/w/Squirrel_ears
        const val COOLDOWN_MINUTES = 30

        // Guessed
        const val OVERHEAD_MIN_SECONDS = 30
        const val OVERHEAD_MAX_SECONDS = 60
    }

    private val Player.charlie: NPC?
        get() = follower?.takeIf { it.id == CHARLIE && it.ownerIndex == index }

    private val Player.fluffy: NPC?
        get() = NPCs.indexed(get("squirrel_fluffy_index", -1))?.takeIf { it.id == FLUFFY && it.ownerIndex == index }

    init {
        itemOption("Summon Minion", "squirrel_ears", "worn_equipment") {
            summonSquirrels()
        }

        npcOperate("Dismiss", "$CHARLIE,$FLUFFY") { (target) ->
            if (target.ownerIndex != index) {
                message("This isn't your minion.") // TODO proper message
                return@npcOperate
            }
            dismissFamiliar()
        }

        npcOperate("Talk-to", "$CHARLIE,$FLUFFY") { (target) ->
            // The npc id is passed so the squirrel isn't made to face the player, which would stop it following
            when {
                target.ownerIndex != index -> talkToStranger(target.id)
                target.id == FLUFFY -> talkToFluffy(target.id)
                else -> talkToCharlie(target.id)
            }
        }

        timerStart("squirrel_minions") { TimeUnit.MINUTES.toTicks(LIFETIME_MINUTES) }

        timerTick("squirrel_minions") { Timer.CANCEL }

        // Every way of leaving (expiry, dismissal, death, logout) starts the cooldown; skipping it by
        // relogging was a bug https://runescape.wiki/w/Squirrel_ears#Trivia
        timerStop("squirrel_minions") {
            removeSquirrels()
            start("squirrel_minion_cooldown", TimeUnit.MINUTES.toSeconds(COOLDOWN_MINUTES.toLong()).toInt(), epochSeconds())
        }

        timerStart("squirrel_charlie_overhead") { overheadDelay() }

        timerTick("squirrel_charlie_overhead") { sayOverhead(charlie, "charlie_easter_2010") }

        timerStart("squirrel_fluffy_overhead") { overheadDelay() }

        timerTick("squirrel_fluffy_overhead") { sayOverhead(fluffy, "fluffy_easter_2010") }
    }

    private suspend fun Player.talkToCharlie(id: String) {
        npc<Happy>(id, "Hullo pal! I had an awfy nice hazelnut yesterday.")
        player<Happy>("So you like hazelnuts, then?")
        npc<Happy>(id, "Aye. Peanuts, bread nuts, hazelnuts I'm awfy partial tae them.")
        player<Happy>("Is that normal for squirrels.")
        npc<Happy>(id, "More sae than hangin about wi' a nut like you!")
    }

    private suspend fun Player.talkToFluffy(id: String) {
        when (random.nextInt(3)) {
            0 -> {
                player<Happy>("So, what do you do?")
                npc<Happy>(id, "I count eggs for the Easter Bunny.")
                player<Happy>("How many have you counted: a thousand?")
                npc<Happy>(id, "I lost my count. I LOST MY COUNT!")
                player<Happy>("I'm sorry. I guess you'll have to start from 1 again.")
                npc<Happy>(id, "No, wait! I was ON 1. I remembered.")
            }
            1 -> {
                player<Happy>("You seem a little distracted.")
                npc<Happy>(id, "I was thinking what red would smell like.")
                player<Happy>("Colours don't have a smell.")
                npc<Happy>(id, "But if they did, what would it smell like?")
                player<Happy>("I don't know.")
                npc<Happy>(id, "Thoughts like these keep me up at night.")
            }
            else -> {
                player<Happy>("Hello there.")
                npc<Happy>(id, "Hello to you too. Isn't it a wonderful day?")
                player<Happy>("It seems very nice, yes.")
                npc<Happy>(id, "Not nice! It is wonderful!")
                player<Happy>("If you say so...")
                npc<Happy>(id, "NO! I'LL GNAW YOU GOOD! SAY THAT IT'S WONDERFUL! NOW!")
                player<Happy>("Okay, okay! It's a wonderful day.")
                npc<Happy>(id, "Yah! Wonderful days are nice!")
            }
        }
    }

    // Said by either squirrel to anyone but their owner
    private suspend fun Player.talkToStranger(id: String) {
        player<Happy>("Hello there.")
        npc<Happy>(id, "Hello. You smell nice.")
        player<Happy>("How strange.")
        npc<Happy>(id, "Goodbye.")
    }

    private fun Player.summonSquirrels() {
        if (follower != null || pet != null) {
            message("You already have a follower.")
            return
        }
        if (hasClock("squirrel_minion_cooldown", epochSeconds())) {
            message("You have to wait 30 minutes before summoning your squirrels again.") // TODO proper message
            return
        }
        val charlie = NPCs.add(CHARLIE, tile)
        charlie.ownerIndex = index
        charlie.mode = Follow(charlie, this)
        follower = charlie
        val fluffy = NPCs.add(FLUFFY, tile)
        fluffy.ownerIndex = index
        fluffy.mode = Follow(fluffy, charlie)
        set("squirrel_fluffy_index", fluffy.index)
        timers.start("squirrel_minions")
        timers.start("squirrel_charlie_overhead")
        timers.start("squirrel_fluffy_overhead")
    }

    private fun Player.removeSquirrels() {
        for (squirrel in listOfNotNull(charlie, fluffy)) {
            areaGfx("squirrel_minion_dismiss", squirrel.tile)
            NPCs.remove(squirrel)
        }
        clear("squirrel_fluffy_index")
        timers.stop("squirrel_charlie_overhead")
        timers.stop("squirrel_fluffy_overhead")
    }

    private fun sayOverhead(squirrel: NPC?, row: String): Int {
        squirrel ?: return Timer.CANCEL
        squirrel.say(Rows.get("squirrel_overhead.$row").stringList("lines").random(random))
        return overheadDelay()
    }

    private fun overheadDelay(): Int = TimeUnit.SECONDS.toTicks(random.nextInt(OVERHEAD_MIN_SECONDS, OVERHEAD_MAX_SECONDS + 1))
}

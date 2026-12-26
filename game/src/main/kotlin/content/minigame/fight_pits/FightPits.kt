package content.minigame.fight_pits

import content.area.karamja.tzhaar_city.TzHaar
import content.entity.combat.Combat
import content.entity.combat.hit.directHit
import content.entity.combat.target
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.entity.player.inv.item.drop
import org.rsmod.game.pathfinder.collision.CollisionStrategies
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.engine.queue.weakQueue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import java.util.concurrent.TimeUnit

/**
 * Last player standing in the TzHaar Fight Pit wins. TzHaar-Mej-Kah keeps the round clock.
 *
 * Rules follow the February 2011 wiki page. It gives no timings, wave sizes or dialogue, so the
 * minute each wave arrives, ten creatures a wave and what TzHaar-Mej-Kah says in the pit are guesses.
 */
class FightPits : Script {

    private val lobby = Tile(2399, 5171)

    init {
        npcSpawn("tzhaar_mej_kah") {
            softTimers.start("fight_pits_round")
        }

        npcTimerStart("fight_pits_round") { TimeUnit.MINUTES.toTicks(1) }

        npcTimerTick("fight_pits_round") {
            roundTick()
            Timer.CONTINUE
        }

        objectOperate("Pass", "hot_vent_door_fight_pits_entrance") { (target) ->
            target.anim("hot_vent_door_pass")
            walkOverDelay(target.tile.addY(if (tile.y > target.tile.y) -1 else 1))
        }

        objectOperate("Pass", "hot_vent_door_fight_pits_arena") { (target) ->
            if (tile.y > target.tile.y) {
                message("The heat prevents you passing through.")
                return@objectOperate
            }
            // Leaving the area is what takes a fighter out of the fight, so a walk that is cut short changes nothing
            target.anim("hot_vent_door_pass")
            walkOverDelay(target.tile.addY(1))
        }

        exited("fight_pits_arena") {
            leave(defeated = false)
        }

        playerDespawn {
            if (fighter) {
                leave(defeated = false)
                tele(lobby)
            }
        }

        playerDeath {
            if (!fighter) {
                return@playerDeath
            }
            it.dropItems = false
            it.teleport = lobby
            message("You have been defeated!")
            leave(defeated = true)
        }

        timerStart("fight_pits_damage") { 1 }

        timerTick("fight_pits_damage") {
            if (!fighter) {
                return@timerTick Timer.CANCEL
            }
            directHit(10)
            Timer.CONTINUE
        }

        // The last fighter is only champion once the hits still on their way from the fight have landed;
        // one of them could kill, and any of them would close the dialogue.
        timerStart("fight_pits_champion") { HIT_DELAY }

        timerTick("fight_pits_champion") {
            crown()
            Timer.CANCEL
        }

        huntPlayer("tz_kih_fight_pits,tz_kek_fight_pits,tok_xil_fight_pits", "fight_pits") { target ->
            if (target.fighter) {
                Combat.combat(this, target)
            }
        }
    }

    private val Player.fighter: Boolean
        get() = get("fight_pits_fighter", false)

    private fun fighters() = Players.filter { it.fighter }

    private fun mejKah(): NPC = NPCs.findBySpawn(Tile(2401, 5173), "tzhaar_mej_kah")

    private fun NPC.roundTick() {
        val minute = get("fight_pits_minute", -1)
        if (minute == -1) {
            startRound()
            return
        }
        set("fight_pits_minute", minute + 1)
        when (minute + 1) {
            1 -> for (player in fighters()) {
                player.clear("fight_pits_waiting")
                player.announce("FIGHT!")
            }
            KIH_MINUTE -> spawn("tz_kih_fight_pits")
            KEK_MINUTE -> spawn("tz_kek_fight_pits")
            XIL_MINUTE -> spawn("tok_xil_fight_pits")
            DAMAGE_MINUTE -> for (player in fighters()) {
                player.softTimers.start("fight_pits_damage")
            }
        }
    }

    private fun NPC.startRound() {
        FightPitsViewingOrb.stopAll()
        val waiting = Players.filter { it.tile in Areas["fight_pits_lobby"] }
        if (waiting.size + fighters().size < 2) {
            return
        }
        set("fight_pits_minute", 0)
        set("fight_pits_pot", 0)
        val champion: String? = get("fight_pits_champion")
        for (player in waiting) {
            player["fight_pits_fighter"] = true
            player["in_pvp"] = true
            player.options.set(1, "Attack")
            player.tele(spawnTile(1))
            player.open("fight_pits")
            if (champion != null) {
                player.interfaces.sendText("fight_pits", "champion", "Current Champion: $champion")
            }
        }
        refreshFoes()
        for (player in fighters()) {
            player["fight_pits_waiting"] = true
            player.announce("Please wait for the signal before fight.")
        }
    }

    private fun NPC.endRound() {
        set("fight_pits_minute", -1)
        for (npc in NPCs.at(Tile(2368, 5120).regionLevel)) {
            if (npc.id.endsWith("_fight_pits")) {
                NPCs.remove(npc)
            }
        }
        val survivor = fighters().firstOrNull() ?: return
        survivor.softTimers.stop("fight_pits_damage")
        val pot = get("fight_pits_pot", 0)
        survivor["fight_pits_winnings"] = if (survivor.equipped(EquipSlot.Cape).id == "fire_cape") pot * 2 else pot
        survivor.softTimers.start("fight_pits_champion")
    }

    private fun Player.crown() {
        val winnings = remove<Int>("fight_pits_winnings") ?: 0
        if (!fighter || dead) {
            return
        }
        val title = "JalYt-${TzHaar.caste(this)}-$name"
        mejKah()["fight_pits_champion"] = title
        set("fight_pits_champion", true)
        appearance.skull = RED_SKULL
        flagAppearance()
        inc("fight_pits_reward", winnings)
        interfaces.sendText("fight_pits", "champion", "Current Champion: $title")
        jingle("fight_pits_champion")
        announce("Well done, you were the last person in the pit and won that fight! The next round will start soon, wait for my signal before fighting.")
    }

    /**
     * Takes a player out of the fight; only a [defeated] player's combat level is added to the winner's TokKul
     */
    private fun Player.leave(defeated: Boolean) {
        if (!fighter) {
            return
        }
        clear("fight_pits_fighter")
        clear("fight_pits_waiting")
        clear("fight_pits_winnings")
        clear("in_pvp")
        options.remove("Attack")
        softTimers.stop("fight_pits_damage")
        softTimers.stop("fight_pits_champion")
        close("fight_pits")
        loseCreatures()
        if (remove<Boolean>("fight_pits_champion") == true) {
            appearance.skull = -1
            flagAppearance()
        }
        val reward = remove<Int>("fight_pits_reward") ?: 0
        if (reward > 0) {
            // Left in the waiting room when there's no space, as nobody can go back into the pit for it
            if (!inventory.add("tokkul", reward)) {
                drop(lobby, "tokkul", reward)
            }
            announce("Well done in the pit, here take TokKul as reward.")
        }
        val mejKah = mejKah()
        if (mejKah["fight_pits_minute", -1] == -1) {
            return
        }
        if (defeated) {
            mejKah.inc("fight_pits_pot", combatLevel)
        }
        refreshFoes()
        if (fighters().size <= 1) {
            mejKah.endRound()
        }
    }

    /**
     * Creatures only fight those still in the fight
     */
    private fun Player.loseCreatures() {
        for (npc in NPCs.at(Tile(2368, 5120).regionLevel)) {
            if (npc.id.endsWith("_fight_pits") && npc.target == this) {
                npc.mode = EmptyMode
            }
        }
    }

    private fun refreshFoes() {
        val fighters = fighters()
        for (player in fighters) {
            player["fight_pits_foes_remaining"] = fighters.size - 1
        }
    }

    private fun spawn(id: String) {
        val size = NPCDefinitions.get(id).size
        repeat(WAVE_SIZE) {
            val npc = NPCs.add(id, spawnTile(size))
            npc["in_multi_combat"] = true
        }
    }

    private fun spawnTile(size: Int): Tile {
        val area = Areas["fight_pits_spawn"]
        return area.random(CollisionStrategies.Normal, size) ?: area.random()
    }

    /**
     * TzHaar-Mej-Kah speaks to everyone in the pit through the chat box
     */
    private fun Player.announce(text: String) {
        // An unanswered earlier line would hold this one back
        queue.clear("fight_pits_announcement")
        closeDialogue()
        weakQueue("fight_pits_announcement") {
            npc<Neutral>("tzhaar_mej_kah", text)
        }
    }

    companion object {
        private const val KIH_MINUTE = 5
        private const val KEK_MINUTE = 6
        private const val XIL_MINUTE = 7
        private const val DAMAGE_MINUTE = 10
        private const val WAVE_SIZE = 10
        private const val RED_SKULL = 1
        private const val HIT_DELAY = 4
    }
}

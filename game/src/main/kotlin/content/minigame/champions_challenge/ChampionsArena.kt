package content.minigame.champions_challenge

import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.quest.clearInstance
import content.quest.exitInstance
import content.quest.instanceOffset
import content.quest.questJournal
import content.quest.setInstanceLogout
import content.quest.smallInstance
import content.skill.summoning.follower
import content.skill.summoning.pet.pet
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile

/**
 * Getting in and out of the arena and the training room, each player duels in a private copy.
 * The seats of defeated champions of champions are empty, so the arena depends on who is in it.
 * https://runescape.wiki/w/Leon_d%27Cour?oldid=3766848
 */
class ChampionsArena : Script {

    private val region = Region(12696)
    private val arenaEntrance = Tile(3182, 9766)
    private val arenaExit = Tile(3185, 9766)
    private val trainingEntrance = Tile(3145, 9741, 1)
    private val trainingExit = Tile(3188, 9764)

    // By the trapdoor on the ground floor of the guild: https://runescape.wiki/w/Champion%27s_Challenge?oldid=3831115
    private val grave = Tile(3191, 3355)

    init {
        objectOperate("Open", "champions_statue_closed") { (target) ->
            if (get("champion_challenge", "leprechaun") == "leprechaun") {
                npc<Neutral>("larxus_champions_challenge", "You need to arrange a challenge with me before you enter the arena.")
                return@objectOperate
            }
            target.replace("champions_statue_opened", ticks = OPEN_TICKS)
        }

        objectOperate("Climb-down", "champions_statue_opened") {
            if (get("champion_challenge", "leprechaun") == "leprechaun") {
                npc<Neutral>("larxus_champions_challenge", "You need to arrange a challenge with me before you enter the arena.")
                return@objectOperate
            }
            enter(arenaEntrance, arenaExit)
        }

        objectOperate("Open", "champions_training_trapdoor_closed") { (target) ->
            if (get("champion_challenge", "") == "leprechaun") {
                target.replace("champions_training_trapdoor_opened", ticks = OPEN_TICKS)
            } else {
                trainingLocked()
            }
        }

        objectOperate("Climb-down", "champions_training_trapdoor_opened") {
            if (get("champion_challenge", "") == "leprechaun") {
                enter(trainingEntrance, trainingExit)
            } else {
                trainingLocked()
            }
        }

        objectOperate("Close", "champions_training_trapdoor_opened") { (target) ->
            anim("close_chest")
            target.replace("champions_training_trapdoor_closed")
        }

        objectOperate("Climb-up", "champions_arena_ladder,champions_training_ladder") {
            if (!contains("champions_arena")) {
                return@objectOperate
            }
            anim("climb_up")
            delay(2)
            leave(this)
            exitInstance()
        }

        objectOperate("Read", "champions_board") {
            questJournal("Champions' board", board())
        }

        exited("champions_arena") {
            leaveArena()
        }

        exited("champions_training_room") {
            leaveArena()
        }

        playerDeath {
            if (contains("champions_arena")) {
                setInstanceLogout(grave)
            }
        }
    }

    private suspend fun Player.trainingLocked() {
        if (get("champion_defeated_leprechaun", false)) {
            message("The trapdoor is locked. All is quiet on the other side.")
            npc<Neutral>("larxus_champions_challenge", "That was the champions' training room - until you defeated all of them.")
            return
        }
        message("The trapdoor is locked from the inside. You can hear the muffled sounds of things being hit.")
        npc<Neutral>("larxus_champions_challenge", "That's the champions' training room. I can't let you down there while they are training.")
    }

    private suspend fun Player.enter(entrance: Tile, exit: Tile) {
        val champion = Rows.get("champions.${get("champion_challenge", "")}")
        val beads = inventory.contains("calling_beads")
        if (follower != null || pet != null || beads) {
            npc<Neutral>("larxus_champions_challenge", "Sorry, but I'm not going to let you down there with that follower.")
            npc<Neutral>("larxus_champions_challenge", "This is a challenge between you and the champion, not some multi-way brawl with everyone allowed!")
            if (beads) {
                npc<Neutral>("larxus_champions_challenge", "That also includes this item: Calling beads.")
            }
            return
        }
        if (!ChampionRules.allowsItems(this, champion)) {
            npc<Neutral>("larxus_champions_challenge", champion.string("refusal"))
            return
        }
        anim("climb_down")
        delay(1)
        smallInstance(region)
        setInstanceLogout(exit)
        set("champions_arena", true)
        ChampionRules.start(this, champion)
        val offset = instanceOffset()
        tele(entrance.add(offset))
        if (champion.rowId == "leprechaun") {
            ChampionFight.start(this)
            return
        }
        for (seat in Tables.get("champions_seats").rows()) {
            val tile = seat.tile("tile").add(offset)
            val defeated = seat.stringOrNull("champion")
            if (defeated != null && get("champion_defeated_$defeated", false)) {
                GameObjects.add(seat.obj("throne"), tile)
            } else {
                NPCs.add(seat.npc("npc"), tile)
            }
        }
    }

    /**
     * Anything other than the ladders, such as dying or logging out which leaves the player where they were
     */
    private fun Player.leaveArena() {
        if (!contains("champions_arena")) {
            return
        }
        leave(this)
        if (Instances.reserved(tile.region)) {
            exitInstance()
        } else {
            clearInstance()
        }
    }

    // https://youtu.be/6NzA5xHZ01s?t=389
    private fun Player.board(): List<String> {
        val defeated = Tables.get("champions").rows().filter { it.int("index") > 0 && get("champion_defeated_${it.rowId}", false) }
        val lines = mutableListOf<String>()
        val scrolls = defeated.filter { it.rowId != "human" && it.rowId != "gnome" }
        if (scrolls.isEmpty()) {
            lines.add("I haven't defeated any champions yet.") // TODO proper message
            return lines
        }
        lines.add("I have defeated the following champions' scrolls:")
        for (champion in scrolls) {
            lines.add("<blue>${champion.string("name").lowercase().replaceFirstChar { it.uppercase() }}")
        }
        if (defeated.size > scrolls.size) {
            lines.add("")
            lines.add("I have also defeated the following Champions of")
            lines.add("Champions:")
            for (champion in defeated - scrolls.toSet()) {
                lines.add(if (champion.rowId == "human") "<dark_red>Leon d'Cour, human." else "<dark_red>Glophren, gnome.")
            }
        }
        return lines
    }

    companion object {
        private const val OPEN_TICKS = 100 // TODO unverified

        /**
         * Clears the current challenge, duels have to be arranged again after leaving
         */
        private fun leave(player: Player) {
            ChampionFight.stop(player)
            ChampionRules.stop(player)
            player.clear("champions_arena")
            player.clear("champion_challenge")
        }
    }
}

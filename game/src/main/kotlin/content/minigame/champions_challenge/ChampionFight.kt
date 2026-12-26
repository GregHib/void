package content.minigame.champions_challenge

import content.entity.combat.Combat
import content.entity.combat.attacker
import content.entity.combat.underAttack
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.entity.world.music.MusicApi
import content.entity.world.music.playTrack
import content.entity.world.music.unlockTrack
import content.quest.instanceOffset
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHinted
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile

class ChampionFight :
    Script,
    MusicApi {

    init {
        // https://youtu.be/6NzA5xHZ01s?t=120
        objectOperate("Open", "champions_portcullis") { (target) ->
            val entering = tile.x > target.tile.x
            target.anim("champions_portcullis_open")
            sound("portcullis_open")
            delay(1)
            walkOverDelay(if (entering) target.tile else target.tile.addX(1))
            if (entering && contains("champion_challenge") && champion(this) == null) {
                start(this)
            } else if (!entering && get("champion_challenge", "") != "gnome") {
                // TODO unverified whether the champion recovers when the player steps back out
                removeChampion(this)
            }
        }

        nextSong {
            if (contains("champions_arena") && contains("champion_index") && get("champion_challenge", "") != "leprechaun") "victory_is_mine" else null
        }

        npcDeath(Tables.get("champions").rows().joinToString(",") { it.npc("npc") }) {
            val player = owner ?: return@npcDeath
            if (player["champion_index", -1] == index) {
                defeat(player)
            }
        }

        npcTimerStart("leprechaun_training") { 4 }

        // "When you go down the trapdoor, he is seen hitting attack dummies"
        npcTimerTick("leprechaun_training") {
            val challenger = owner
            if (challenger == null || underAttack || challenger.tile.within(tile, TRAINING_RANGE)) {
                if (challenger != null && !underAttack) {
                    challenger.attacker = this
                    Combat.combat(this, challenger)
                }
                return@npcTimerTick Timer.CANCEL
            }
            anim("leprechaun_champion_attack")
            Timer.CONTINUE
        }

        interfaceClosed("champions_reward") {
            queue("champion_congratulations", 1) {
                congratulate()
            }
        }
    }

    private fun defeat(player: Player) {
        val champion = Rows.get("champions.${player["champion_challenge", ""]}")
        player.clear("champion_challenge")
        player.clear("champion_index")
        player.clearHinted()
        Glophren.removeIllusions(player)
        if (player["champion_defeated_${champion.rowId}", false]) {
            return
        }
        player["champion_defeated_${champion.rowId}"] = true
        if (champion.int("index") > 0) {
            player.inventory.remove(champion.item("scroll"))
            player.inc("completed_champions_challenges")
        }
        val lesser = lesserDefeated(player)
        if (lesser > 0) {
            // TODO unverified which banner is hung first
            player["champions_wall_banner_$lesser"] = true
        }
        val experience = champion.int("experience")
        player["champions_constitution_experience"] = experience
        player["champions_slayer_experience"] = experience
        player.exp(Skill.Constitution, experience.toDouble())
        player.exp(Skill.Slayer, experience.toDouble())
        player.strongQueue("champion_reward", REWARD_DELAY) {
            showReward(champion)
        }
    }

    private fun Player.showReward(champion: RowDefinition) {
        jingle("champions_challenge_victory")
        if (!open("champions_reward")) {
            return
        }
        sendVariable("champions_constitution_experience")
        sendVariable("champions_slayer_experience")
        interfaces.sendText("champions_reward", "text", "Well done, you defeated the ${champion.string("name")} Champion!")
        interfaces.sendItem("champions_reward", "item", Item(champion.item("scroll")))
    }

    private suspend fun Player.congratulate() {
        val lesser = lesserDefeated(this)
        val human = get("champion_defeated_human", false)
        if (lesser >= HUMAN_CHALLENGE && !human) {
            npc<Neutral>("leon_d_cour", "You have done well, brave adventurer, but I would test your mettle now. You may arrange the fight with Larxus at your leisure.")
        } else if (lesser >= GNOME_CHALLENGE && human && !get("champion_defeated_gnome", false)) {
            npc<Neutral>("glophren", "Your skills are admirable, human. I would like to test your mettle now. You may arrange the fight with Larxus at your leisure.")
        }
        if (get("completed_champions_challenges", 0) > 0 && !get("champions_calling_beads_claimed", false)) {
            npc<Happy>("larxus_champions_challenge", "Congratulations! The champions and I have a reward for you. Come and talk to me to collect it.")
        }
        if (get("champion_defeated_gnome", false) && (!get("champions_coins_claimed", false) || Larxus.unclaimedScrolls(this) > 0)) {
            // https://youtu.be/6NzA5xHZ01s?t=287
            npc<Happy>("larxus_champions_challenge", "Congratulations! I have some extra rewards for your victory over the Gnome Champion. Come and talk to me to collect them.")
        }
    }

    companion object {
        const val HUMAN_CHALLENGE = 10
        const val GNOME_CHALLENGE = 13
        private const val REWARD_DELAY = 6
        private const val TRAINING_RANGE = 5 // TODO unverified how close the leprechaun lets players get
        private val centre = Tile(3169, 9766)
        private val dummy = Tile(3154, 9737, 1)

        /**
         * Champions with a scroll which have been defeated
         */
        fun lesserDefeated(player: Player): Int = Tables.get("champions").rows().count {
            it.int("index") > 0 && it.rowId != "human" && it.rowId != "gnome" && player["champion_defeated_${it.rowId}", false]
        }

        private fun champion(player: Player): NPC? {
            val npc = NPCs.indexed(player["champion_index", -1]) ?: return null
            return if (npc.owner == player) npc else null
        }

        fun start(player: Player) {
            val champion = Rows.get("champions.${player["champion_challenge", ""]}")
            val offset = player.instanceOffset()
            val training = champion.rowId == "leprechaun"
            val npc = NPCs.add(champion.npc("npc"), (if (training) dummy else centre).add(offset), ticks = -1, owner = player)
            player["champion_index"] = npc.index
            // Glophren has no arrow, it would tell him apart from his illusions: https://youtu.be/6NzA5xHZ01s?t=152
            if (champion.rowId != "gnome") {
                player.markHint(npc)
            }
            if (training) {
                npc.face(npc.tile.addX(1))
                npc.softTimers.start("leprechaun_training")
                return
            }
            if (player.unlockTrack("victory_is_mine")) {
                player.message("<red>You have unlocked a new music track: Victory is Mine.")
            }
            player.playTrack("victory_is_mine")
            if (champion.rowId == "gnome") {
                Glophren.start(player, npc)
            }
            // Otherwise the last champion defeated still counts as attacking the player, which puts others off
            player.attacker = npc
            Combat.combat(npc, player)
        }

        fun stop(player: Player) {
            removeChampion(player)
            Glophren.removeIllusions(player)
            player.clear("in_multi_combat")
        }

        private fun removeChampion(player: Player) {
            NPCs.remove(champion(player))
            player.clear("champion_index")
            player.clearHinted()
        }
    }
}

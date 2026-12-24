package content.skill.dungeoneering.puzzle

import content.entity.effect.transform
import content.entity.player.dialogue.type.choice
import content.entity.proj.shoot
import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import content.skill.dungeoneering.puzzleDamage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.random

/**
 * Copy the emotes of the lead statue while standing on the pressure pads
 */
class FollowTheLeader : Script {

    init {
        moved {
            val dungeon = dungeonMap ?: return@moved
            val room = dungeon.room(tile) ?: return@moved
            if (room.puzzle != "follow_the_leader" || room.solved) {
                return@moved
            }
            val leader = leader(dungeon, room) ?: return@moved
            if (!ready(dungeon, room)) {
                leader.clear("leader_emote")
                return@moved
            }
            if (!leader.contains("leader_emote")) {
                lead(dungeon, room, leader)
            }
        }
    }

    private fun leader(dungeon: DungeonMap, room: DungeonRoom) = room.npcs(dungeon, "rand_follow_the_leader_statue_${dungeon.theme}").firstOrNull()

    /**
     * Everyone in the party has to be standing on their own pressure pad
     */
    private fun ready(dungeon: DungeonMap, room: DungeonRoom) = participants(dungeon, room).map { it.tile }.distinct().size >= dungeon.members.size.coerceAtMost(pads.size)

    private fun participants(dungeon: DungeonMap, room: DungeonRoom): List<Player> {
        val tiles = pads.map { (x, y) -> dungeon.tile(room, x, y) }
        return dungeon.members.filter { it.tile in tiles }
    }

    private fun lead(dungeon: DungeonMap, room: DungeonRoom, leader: NPC) {
        val emote = emotes.random(random)
        leader["leader_emote"] = emote
        leader.anim(emote)
        for (player in participants(dungeon, room)) {
            player.clear("follower_emote")
            player.queue("follow_the_leader") {
                // TODO proper options, only the order of yes, no and cry are known
                val index = player.choice(listOf("Think.", "Yes.", "No.", "Laugh.", "Cry."), "Which emote would you like to perform?")
                val answer = emotes.getOrNull(index - 1) ?: return@queue
                player.anim(answer)
                player["follower_emote"] = answer
                if (participants(dungeon, room).all { it.contains("follower_emote") }) {
                    dungeon.queue(room, "follow_the_leader", 2) {
                        judge(dungeon, room, leader)
                    }
                }
            }
        }
    }

    private fun judge(dungeon: DungeonMap, room: DungeonRoom, leader: NPC) {
        val emote: String = leader["leader_emote"] ?: return
        if (!ready(dungeon, room)) {
            leader.clear("leader_emote")
            return
        }
        val participants = participants(dungeon, room)
        if (participants.any { it.get<String>("follower_emote") != emote }) {
            leader.say("Wrong!")
            leader.anim("follow_the_leader_zap")
            room.message(dungeon, "One of your party angers the statues, and they zap you with magic!")
            for (player in participants) {
                leader.shoot("follow_the_leader_zap", player, delay = 28, height = 128, endHeight = 96)
                player.anim("puzzle_shock", delay = 60)
                player.puzzleDamage(40..45, delay = 2)
            }
            next(dungeon, room, leader, 7)
            return
        }
        if (++room.state == 3) {
            leader.say("You may pass.")
            leader.anim("emote_bow")
            leader.transform("rand_follow_the_leader_statue_dormant_${dungeon.theme}")
            room.solve(dungeon)
            return
        }
        leader.say("Correct!")
        next(dungeon, room, leader, 2)
    }

    private fun next(dungeon: DungeonMap, room: DungeonRoom, leader: NPC, ticks: Int) {
        dungeon.queue(room, "follow_the_leader", ticks) {
            leader.clear("leader_emote")
            if (ready(dungeon, room)) {
                lead(dungeon, room, leader)
            }
        }
    }

    private val emotes = listOf("emote_think", "emote_yes", "emote_no", "emote_laugh", "emote_cry")

    // TODO only the first has been recorded in use
    private val pads = listOf(7 to 8, 6 to 7, 8 to 7, 6 to 4, 8 to 4)

    companion object {
        fun spawn(dungeon: DungeonMap, room: DungeonRoom) {
            add(dungeon, room, "rand_follow_the_leader_statue_${dungeon.theme}", 7, 11, Direction.SOUTH)
            add(dungeon, room, "rand_follow_the_leader_statue_broken_${dungeon.theme}", 3, 4, Direction.EAST)
            add(dungeon, room, "rand_follow_the_leader_statue_broken_${dungeon.theme}", 3, 7, Direction.EAST)
            add(dungeon, room, "rand_follow_the_leader_statue_broken_${dungeon.theme}", 11, 4, Direction.WEST)
            add(dungeon, room, "rand_follow_the_leader_statue_broken_${dungeon.theme}", 11, 7, Direction.WEST)
        }

        private fun add(dungeon: DungeonMap, room: DungeonRoom, id: String, x: Int, y: Int, direction: Direction) {
            NPCs.add(id, dungeon.tile(room, x, y), dungeon.direction(room, direction))
        }
    }
}

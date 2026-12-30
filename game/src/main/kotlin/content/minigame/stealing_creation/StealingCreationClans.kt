package content.minigame.stealing_creation

import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.social.clan.clan
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.clan.Clan
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.req.hasRequest
import world.gregs.voidps.engine.entity.character.player.req.request
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory

/**
 * Clan games. Members of a clan chat wait together in the clan area, where the highest rank among them leads.
 * A leader challenges another clan's and the game starts when that leader challenges back; ranked members can ally
 * their clan with up to two others, who then fight on the same side. Sides don't have to be even.
 * https://runescape.wiki/w/Stealing_Creation?oldid=5087110#Clan_Stealing_Creation
 */
class StealingCreationClans : Script {

    init {
        objectOperate("Climb-over", "stealing_creation_clan_stile") { (target) ->
            if (tile in Areas["stealing_creation_clan_lobby"]) {
                StealingCreationLobby.climb(this, target, inside = false)
                return@objectOperate
            }
            if (!inventory.isEmpty() || !equipment.isEmpty()) {
                npc<Neutral>("head_mystic", "You must free yourself of all wordly attachments before you can walk the path between worlds.")
                return@objectOperate
            }
            if (!StealingCreationLobby.allowed(this)) {
                return@objectOperate
            }
            if (clan == null) {
                message("You need to be in a clan chat channel to enter the clan area.") // TODO proper message
                return@objectOperate
            }
            StealingCreationLobby.climb(this, target, inside = true)
        }

        entered("stealing_creation_clan_lobby") {
            waiting().add(this)
            set("no_emote_message", StealingCreationLobby.EMOTE_REFUSAL)
            set("stealing_creation_clan_arrived", GameLoop.tick)
            open("stealing_creation_clan_lobby")
            options.remove("Trade with")
            options.remove("Req Assist")
            val clan = clan
            if (clan != null && leader(clan) == null) {
                message("None of the present clan members have a high enough rank to ally or challenge.  You can still play in the all-comers game, though.")
            }
            refresh()
            // Assumed to be for a challenge the leader has sent or been sent and which is still open
            val lead = clan?.let { leader(it) }
            if (lead != null && lead != this && waiting().any { it != lead && (lead.hasRequest(it, "stealing_creation_challenge") || it.hasRequest(lead, "stealing_creation_challenge")) }) {
                message("You notice that your clan is already making preparations.")
            }
        }

        exited("stealing_creation_clan_lobby") {
            leave()
        }

        playerDespawn {
            if (tile in Areas["stealing_creation_clan_lobby"]) {
                tele(Areas["stealing_creation_exit"].random())
                leave()
            }
        }

        playerOperate("Challenge") { (target) ->
            if (tile in Areas["stealing_creation_clan_lobby"] && target.tile in Areas["stealing_creation_clan_lobby"]) {
                challenge(target)
            }
        }

        playerOperate("Ally") { (target) ->
            if (tile in Areas["stealing_creation_clan_lobby"] && target.tile in Areas["stealing_creation_clan_lobby"]) {
                ally(target)
            }
        }
    }

    private fun Player.leave() {
        clear("no_emote_message")
        if (!waiting().remove(this)) {
            return
        }
        close("stealing_creation_clan_lobby")
        // The overlay starts over each time it opens, so what it's told has to be sent again
        clear("stealing_creation_clan_leader")
        clear("stealing_creation_clan_ally")
        clear("stealing_creation_clan_ally_2")
        clear("stealing_creation_clan_leading")
        options.remove("Challenge")
        options.remove("Ally")
        // A game sets its own options as it starts
        if (StealingCreation.controller(this) == null) {
            options.set(TRADE_SLOT, "Trade with")
            options.set(ASSIST_SLOT, "Req Assist")
        }
        // A clan with nobody left waiting is no longer anyone's ally
        val present = waiting().mapNotNull { it.clan?.owner }.toSet()
        alliances().forEach { it.retainAll(present) }
        alliances().removeIf { it.size < 2 }
        refresh()
    }

    /**
     * It's the other clan's leader who is asked, and only between two leaders that a game is agreed
     */
    private fun Player.challenge(target: Player) {
        val clan = clan ?: return
        val other = target.clan
        if (other == null || other.owner in side(clan)) {
            message("You can only challenge a member of another clan.") // TODO proper message
            return
        }
        if (!clan.hasRank(this, ClanRank.Recruit)) {
            message("Only your clan's leader can challenge another clan.") // TODO proper message
            return
        }
        val opponent = leader(other)
        if (opponent == null) {
            message("None of their clan members present have a high enough rank to accept.") // TODO proper message
            return
        }
        val minimum = Settings["stealingCreation.clanMinTeamSize", 5].coerceAtLeast(1)
        if (players(clan).size < minimum || players(other).size < minimum) {
            message("Both sides need at least $minimum players in the clan area.") // TODO proper message
            return
        }
        // Another ranked member can ask, but it's their own leader the other clan's answer is put to
        if (leader(clan) != this) {
            message("Challenging enemy.")
            opponent.message("wishes to challenge your clan to a game of Stealing Creation.", ChatType.ChallengeClanWar, name = name) // TODO proper message
            return
        }
        val sent = request(opponent, "stealing_creation_challenge") { requester, acceptor ->
            val blue = requester.clan?.let { players(it) } ?: return@request
            val red = acceptor.clan?.let { players(it) } ?: return@request
            StealingCreation.start(blue, red)
        }
        if (sent) {
            message("Challenging enemy.")
            opponent.message("wishes to challenge your clan to a game of Stealing Creation.", ChatType.ChallengeClanWar, name = name) // TODO proper message
        }
    }

    /**
     * Any ranked member can offer or agree to an alliance, up to three clans can be allied together
     */
    private fun Player.ally(target: Player) {
        val clan = clan ?: return
        val other = target.clan
        if (other == null || other.owner in side(clan)) {
            message("You can only ally with a member of another clan.") // TODO proper message
            return
        }
        if (!clan.hasRank(this, ClanRank.Recruit) || !other.hasRank(target, ClanRank.Recruit)) {
            message("Only ranked clan members can agree to an alliance.") // TODO proper message
            return
        }
        if (side(clan).size + side(other).size > ALLIES) {
            message("No more than $ALLIES clans can be allied together.") // TODO proper message
            return
        }
        val sent = request(target, "stealing_creation_ally") { requester, acceptor ->
            val first = requester.clan ?: return@request
            val second = acceptor.clan ?: return@request
            val joined = (side(first) + side(second)).toMutableSet()
            if (joined.size > ALLIES) {
                return@request
            }
            alliances().removeIf { set -> set.any { it in joined } }
            alliances().add(joined)
            for (player in waiting()) {
                when (player.clan?.owner) {
                    first.owner -> player.message("Your clan is now allied with ${acceptor.name}'s.") // TODO proper message
                    second.owner -> player.message("Your clan is now allied with ${requester.name}'s.") // TODO proper message
                }
            }
            refresh()
        }
        if (sent) {
            message("Sending alliance request...") // TODO proper message
            target.message("wishes to form an alliance with your clan.", ChatType.Alliance, name = name) // TODO proper message
        }
    }

    /**
     * Shows everyone waiting who leads them and their allies, and gives those who can use them the options to challenge and ally
     */
    private fun refresh() {
        for (player in waiting()) {
            val clan = player.clan ?: continue
            val leader = leader(clan)
            val allies = side(clan).filter { it != clan.owner }.mapNotNull { owner -> waiting().firstNotNullOfOrNull { it.clan?.takeIf { other -> other.owner == owner } }?.let { leader(it) } }
            // An empty name would blank the line, the overlay's own wording is sent in its place
            player["stealing_creation_clan_leader"] = leader?.let { named(it) } ?: "You have no clan leader."
            player["stealing_creation_clan_ally"] = allies.getOrNull(0)?.let { named(it) } ?: "You have no allied clans."
            player["stealing_creation_clan_ally_2"] = allies.getOrNull(1)?.let { named(it) } ?: ""
            // Told once each time who leads changes: the new leader, and the rest when they gain one
            val state = when (leader) {
                null -> "none"
                player -> "leading"
                else -> "led"
            }
            if (player["stealing_creation_clan_leading", "none"] != state) {
                player["stealing_creation_clan_leading"] = state
                when (state) {
                    "leading" -> player.message("You are now your clan's leader and may ally and challenge other clans.")
                    "led" -> player.message("You now have a clan leader who can ally and challenge other clans.")
                }
            }
            player.options.remove("Challenge")
            player.options.remove("Ally")
            if (clan.hasRank(player, ClanRank.Recruit)) {
                player.options.set(CHALLENGE_SLOT, "Challenge")
                player.options.set(ALLY_SLOT, "Ally")
            }
        }
    }

    /**
     * A leader as the overlay names them, with how many of their clan are waiting
     */
    private fun named(leader: Player): String = "${leader.name} (${waiting().count { it.clan?.owner == leader.clan?.owner }})"

    /**
     * The highest rank of [clan] waiting, whoever arrived first when two are the same
     */
    private fun leader(clan: Clan): Player? = waiting()
        .filter { it.clan?.owner == clan.owner && clan.hasRank(it, ClanRank.Recruit) }
        .maxWithOrNull(compareBy<Player> { clan.getRank(it).value }.thenByDescending { it["stealing_creation_clan_arrived", 0] })

    /**
     * The owners of [clan] and every clan allied with it
     */
    private fun side(clan: Clan): Set<String> = alliances().firstOrNull { clan.owner in it } ?: setOf(clan.owner)

    /**
     * Everyone waiting who would fight alongside [clan]
     */
    private fun players(clan: Clan): List<Player> {
        val side = side(clan)
        return waiting().filter { it.clan?.owner in side }
    }

    private fun waiting(): MutableList<Player> = StealingCreationLobby.headMystic().getOrPut("stealing_creation_clan_waiting") { mutableListOf() }

    private fun alliances(): MutableList<MutableSet<String>> = StealingCreationLobby.headMystic().getOrPut("stealing_creation_clan_alliances") { mutableListOf() }

    companion object {
        private const val ALLIES = 3

        private const val CHALLENGE_SLOT = 1
        private const val ALLY_SLOT = 3
        private const val TRADE_SLOT = 4
        private const val ASSIST_SLOT = 7
    }
}

package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.combat.killer
import content.entity.obj.door.enterDoor
import content.entity.obj.door.openDoor
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.skill.prayer.isCurses
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

/**
 * Time with the cyclopes is paid for with one type of token (200 to enter, 20 a minute) or all five (30 of each, 3 of each a minute).
 * Kamfreena releases cyclopes that drop the defender after the best one shown to her on the way in.
 * https://runescape.wiki/w/Warriors%27_Guild?oldid=3293371
 */
class CyclopsRoom : Script {

    private var slain = 0

    init {
        objectOperate("Open", "door_334_closed,door_335_closed") { (target) ->
            val entrance = target.tile
            if (entrance.level == 0 && entrance.x in 2854..2855 && entrance.y == 3546) {
                // Armour animator room
                enterDoor(target)
                return@objectOperate
            }
            if (entrance.level != 2 || entrance.x != 2847 || entrance.y !in 3540..3541) {
                openDoor(target)
                return@objectOperate
            }
            if (tile in Areas[ROOM]) {
                tele(OUTSIDE)
                return@objectOperate
            }
            if (isCurses()) {
                npc<Neutral>("kamfreena", "Harrallak frowns upon using curses in the Warriors' Guild.")
                return@objectOperate
            }
            val best = bestDefender(this)
            set(TIER, best + 1)
            if (best == -1) {
                npc<Neutral>("kamfreena", "Well, since you haven't shown me a defender to prove your prowess as a warrior,")
                npc<Neutral>("kamfreena", "I'll release some cyclopes which might drop bronze defenders for you to start off with, unless you show me another. Have fun in there.")
            } else {
                npc<Happy>("kamfreena", "Ahh I see that you have one of the defenders already! Well done.")
                npc<Happy>("kamfreena", "I'll release some cyclopes which might drop the next defender for you. Have fun in there.")
            }
            if (best >= RUNE) {
                npc<Neutral>("kamfreena", "Oh, and be careful; the cyclopes will occasionally summon a cyclossus. They are rather mean and can only be hurt with a rune or dragon defender.")
            }
            set("warriors_guild_all_tokens", get("warriors_guild_token_type", "all") == "all")
            open("warriors_guild_token_options")
        }

        interfaceOption("Select", "warriors_guild_token_options:single") {
            set("warriors_guild_all_tokens", false)
            val single = get("warriors_guild_single_token_type", "none")
            set("warriors_guild_token_type", if (single == "none") "attack" else single)
        }

        interfaceOption("Select", "warriors_guild_token_options:all") {
            set("warriors_guild_all_tokens", true)
            set("warriors_guild_token_type", "all")
        }

        for (type in TYPES) {
            interfaceOption("Select", "warriors_guild_token_options:$type") {
                set("warriors_guild_all_tokens", false)
                set("warriors_guild_single_token_type", type)
                set("warriors_guild_token_type", type)
            }
        }

        interfaceOption("Ok", "warriors_guild_token_options:accept") {
            val types = paying(this)
            val required = if (types.size > 1) ALL_REQUIREMENT else SINGLE_REQUIREMENT
            if (types.any { tokens(this, it) < required }) {
                message("You don't have enough tokens to complete this option.")
                return@interfaceOption
            }
            closeMenu()
            set(PAID, true)
            tele(Tile(2848, tile.y.coerceIn(3540, 3541), 2))
        }

        entered(ROOM) {
            if (!get(PAID, false) || !charge(this)) {
                eject(this)
                return@entered
            }
            softTimers.start(TIMER)
        }
        exited(ROOM) { endSession(this) }
        playerDespawn { endSession(this) }
        playerDeath { endSession(this) }
        playerSpawn {
            // Logging out inside leaves the player at the door
            if (tile in Areas[ROOM]) {
                tele(OUTSIDE)
            }
        }

        timerStart(TIMER) { MINUTE }
        timerTick(TIMER) {
            if (!eligible(this)) {
                endSession(this)
                Timer.CANCEL
            } else if (!charge(this)) {
                eject(this)
                Timer.CANCEL
            } else {
                Timer.CONTINUE
            }
        }

        canAttack(CYCLOPES) { target ->
            if (target.tile !in Areas[ROOM] || !eligible(this)) {
                message("You must enter the cyclops room and pay with your tokens first.")
                false
            } else {
                true
            }
        }

        canAttack("cyclossus") { target ->
            val defender = equipped(EquipSlot.Shield).id
            if (target.owner != null && target.owner != this) {
                message("The Cyclossus isn't after you at the moment.")
                false
            } else if (defender != "rune_defender" && defender != "dragon_defender") {
                message("You need to be wielding a rune or dragon defender to harm the cyclossus.")
                false
            } else {
                true
            }
        }

        npcDeath(CYCLOPES) {
            if (tile !in Areas[ROOM]) {
                return@npcDeath
            }
            slain++
            val player = killer as? Player ?: return@npcDeath
            // Only summoned for players who showed Kamfreena a rune or dragon defender; the chance is a guess
            if (!eligible(player) || player[TIER, 0] <= RUNE) {
                return@npcDeath
            }
            if (random.nextInt(if (player["warriors_guild_all_tokens", false]) 30 else 50) == 0) {
                val cyclossus = NPCs.add("cyclossus", tile, ticks = TimeUnit.MINUTES.toTicks(5), owner = player)
                cyclossus.interactPlayer(player, "Attack")
            }
        }
        npcDeath("cyclossus") { it.respawn = false }

        objectOperate("Read", "warriors_guild_signpost") {
            statement("Kamfreena reports that $slain cyclopes have been slain in the guild today. She hopes that warriors will step up and kill more!")
        }

        npcOperate("Talk-to", "kamfreena") {
            npc<Happy>("Why hello there! I'm Kamfreena. Like the look of my pets? I think they're eyeing you up.")
            player<Neutral>("That was a really bad pun.")
            npc<Neutral>("Sorry...I don't get to see the rest of the guild much stuck up here. The cyclopes don't talk much you see.")
            player<Quiz>("Shouldn't that be cyclopses?")
            npc<Happy>("Nope! Cyclopes is the plural of cyclops. One cyclops, many cyclopes.")
            player<Neutral>("Oh, right, thanks.")
            kamfreenaMenu()
        }
    }

    private suspend fun Player.kamfreenaMenu() {
        choice {
            option<Quiz>("Where are they from?") {
                npc<Neutral>("They're from the far east lands.")
                kamfreenaMenu()
            }
            option<Quiz>("How did they get here?") {
                npc<Neutral>("Ahh.. our guildmaster, Harrallak, went on an expedition there. He brought them back with him.")
                kamfreenaMenu()
            }
            option<Quiz>("Why are they here?") {
                npc<Happy>("For the warriors to train on of course! They also drop a rather nice blade.")
                player<Quiz>("Oh? What would that be?")
                npc<Neutral>("Defenders.")
                player<Quiz>("Err what are they?")
                npc<Neutral>("It's a blade you can defend with using your shield hand, like I have.")
                player<Happy>("Wow!")
                npc<Neutral>("The tokens you earn around the guild pay for your time in with my pets. Pay with one type of token and it's 20 a minute, or with all five types and it's just 3 of each. As you get defenders you can show them to me to earn even")
                npc<Neutral>("better ones... but remember if you lose them you'll have to start at bronze again. I'd advise keeping a spare in your bank.")
                player<Neutral>("Ok!")
                npc<Neutral>("Oh, by the way, you'll need 200 tokens of one type, or 30 of every type, before I'll let you in!")
                player<Neutral>("Right, I'd better go play some games then!")
                kamfreenaMenu()
            }
            option<Neutral>("Bye!") {
                npc<Happy>("See you back here soon I hope!")
            }
        }
    }

    private fun bestDefender(player: Player) = DEFENDERS.indexOfLast { player.inventory.contains(it) || player.equipped(EquipSlot.Shield).id == it }

    private fun tokens(player: Player, type: String): Int = player["warriors_guild_${type}_tokens", 0]

    private fun paying(player: Player): List<String> {
        val type = player["warriors_guild_token_type", "all"]
        return if (type == "all") TYPES else listOf(type)
    }

    private fun charge(player: Player): Boolean {
        val types = paying(player)
        val cost = if (types.size > 1) ALL_COST else SINGLE_COST
        if (types.any { tokens(player, it) < cost }) {
            return false
        }
        for (type in types) {
            player.dec("warriors_guild_${type}_tokens", cost)
        }
        return true
    }

    private fun eject(player: Player) {
        endSession(player)
        player.tele(OUTSIDE)
        player.message("You have run out of tokens and Kamfreena sends you back to the door.")
    }

    private fun endSession(player: Player) {
        player.clear(PAID)
        player.softTimers.stop(TIMER)
    }

    companion object {
        const val ROOM = "warriors_guild_cyclops_room"
        const val PAID = "warriors_guild_cyclops_paid"
        const val TIER = "warriors_guild_defender_tier"
        const val TIMER = "warriors_guild_token_drain"
        const val SINGLE_REQUIREMENT = 200
        const val ALL_REQUIREMENT = 30
        const val SINGLE_COST = 20
        const val ALL_COST = 3
        const val RUNE = 6
        val MINUTE = TimeUnit.MINUTES.toTicks(1)
        val OUTSIDE = Tile(2846, 3540, 2)
        val TYPES = listOf("attack", "defence", "strength", "combat", "balance")
        val DEFENDERS = listOf("bronze", "iron", "steel", "black", "mithril", "adamant", "rune", "dragon").map { "${it}_defender" }
        const val CYCLOPES = "cyclopse_hammer,cyclopse_hammer_steel,cyclopse_club_lepard,cyclopse_club,cyclopse_club_mohawk,cyclopse_knife"

        fun eligible(player: Player) = player[PAID, false] && player.tile in Areas[ROOM]
    }
}

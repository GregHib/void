package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.obj.door.enterDoor
import content.entity.obj.door.openDoor
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.Tile

/**
 * Tokens are earned per activity and kept in five counters shown on the guild's overlay (7 December 2010 update).
 * Activities only increase their own counter; the overlay flash is sent from here.
 */
class WarriorsGuild : Script {

    private val heavyDoorStrength = 50

    // Component of each counter's flash sprite on the overlay
    private val flash = mapOf("balance" to 12, "strength" to 15, "combat" to 18, "defence" to 21, "attack" to 24)

    init {
        playerSpawn { refreshOverlay(this) }
        for (area in listOf("warriors_guild_building", "warriors_guild_cyclops_room")) {
            entered(area) { refreshOverlay(this) }
            exited(area) { refreshOverlay(this) }
        }

        variableSet("warriors_guild_*_tokens") { key, from, to ->
            val component = flash[key.removePrefix("warriors_guild_").removeSuffix("_tokens")] ?: return@variableSet
            val before = from as? Int ?: 0
            val after = to as? Int ?: 0
            if (before != after) {
                sendScript("warriors_guild_token_flash", (1057 shl 16) or component, if (after > before) 1 else 0)
            }
        }

        objectOperate("Open", "door_338_closed") { (target) ->
            if (target.tile != Tile(2877, 3546)) {
                openDoor(target)
            } else if (tile.x < target.tile.x || canEnter(this)) {
                enterDoor(target)
            } else {
                npc<Neutral>("ghommal", "You not pass. You too weedy.")
            }
        }

        objectOperate("Open", "door_14_closed") { (target) ->
            if (target.tile != Tile(2837, 3549)) {
                openDoor(target)
            } else if (tile.x > target.tile.x || canEnter(this)) {
                enterDoor(target)
            } else {
                npc<Neutral>("ghommal", "You not pass. You too weedy.")
            }
        }

        // Shield defence room
        objectOperate("Open", "door_336_closed") { (target) ->
            if (target.tile == Tile(2842, 3542, 1)) {
                enterDoor(target)
            } else {
                openDoor(target)
            }
        }

        // Into the shot put and keg rooms: https://oldschool.runescape.wiki/w/Heavy_door
        // Approached rather than operated as the floor is blocked on one side of each door
        objectApproach("Open", "heavy_door_closed,heavy_door_2_closed") { (target) ->
            approachRange(1)
            val leaving = tile.x > target.tile.x
            if (!leaving && levels.getMax(Skill.Strength) < heavyDoorStrength) {
                message("You need a Strength level of $heavyDoorStrength to open this door.") // TODO proper message
                return@objectApproach
            }
            // Line up with the door first, approaching at an angle would otherwise walk back to the same side
            walkOverDelay(if (leaving) target.tile.addX(1) else target.tile)
            enterDoor(target)
        }

        objectOperate("View", "warriors_guild_dummy_scroll") {
            open("warriors_guild_dummy_key")
        }

        objectOperate("View", "warriors_guild_catapult_scroll") {
            open("warriors_guild_catapult_key")
        }

        npcOperate("Talk-to", "ghommal") {
            if (canEnter(this)) {
                npc<Happy>("Ghommal welcome you to Warrior Guild!")
                player<Neutral>("Umm...thank you, I think.")
                return@npcOperate
            }
            npc<Neutral>("You not pass. You too weedy.")
            player<Quiz>("What? But I'm a warrior!")
            npc<Happy>("Heehee... he say he warrior... I not heard that one for... at leas' 5 minutes!")
            player<Neutral>("Go on, let me in, you know you want to. I could... make it worth your while...")
            npc<Neutral>("No! You is not a strong warrior, you not enter till you bigger. Ghommal does not takes bribes.")
            npc<Neutral>("Ghommal stick to Warrior's Code of Honour. When you a bigger, stronger warrior, you come back.")
        }

        npcOperate("Talk-to", "harrallak_menarous*") {
            npc<Happy>("Welcome to my humble guild, $name.")
            choice {
                option<Neutral>("Quite a place you've got here. Tell me more about it.") {
                    npc<Happy>("Yes indeed. What would you like to know?")
                    harrallakMenu()
                }
                option<Quiz>("You any good with a sword?") {
                    npc<Quiz>("Am I any good with a sword? Have you any clue who I am?")
                    player<Neutral>("Not really, no.")
                    npc<Happy>("Why, I could best any person alive in a rapier duel!")
                    player<Neutral>("Try me, then!")
                    npc<Neutral>("My dear ${if (male) "man" else "lady"}, I couldn't possibly duel you, I might hurt you and then what would happen to my reputation! Besides, I have this wonderful guild to run. Why don't you take a look at the various activities we have.")
                    npc<Neutral>("You might even collect enough tokens to be allowed in to kill the strange beasts from the east!")
                    harrallakMenu()
                }
                option<Neutral>("Bye!") {
                    npc<Happy>("Farewell, brave warrior, I do hope you enjoy my guild.")
                }
            }
        }
    }

    private fun refreshOverlay(player: Player) {
        if (player.tile in Areas["warriors_guild_building"] || player.tile in Areas["warriors_guild_cyclops_room"]) {
            player.open("warriors_guild")
            // "Using ... tokens" is only relevant whilst paying for time with the cyclopes
            player.interfaces.sendVisibility("warriors_guild", "token_type", player.tile in Areas["warriors_guild_cyclops_room"])
        } else {
            player.close("warriors_guild")
        }
    }

    /**
     * Boosts don't count: https://runescape.wiki/w/Warriors%27_Guild?oldid=3293371
     */
    private fun canEnter(player: Player): Boolean {
        val attack = player.levels.getMax(Skill.Attack)
        val strength = player.levels.getMax(Skill.Strength)
        return attack + strength >= 130 || attack == 99 || strength == 99
    }

    private suspend fun Player.harrallakMenu() {
        choice {
            option<Neutral>("Tell me about the Strength training area.") {
                npc<Happy>("Ahh, the mighty warrior, Sloane, guards the Strength training area. This intriguing little area consists of two shotput lanes for different weights of shot. It's fairly simple, the referee or Sloane can explain more. There's")
                npc<Happy>("also the store room next door where Jimmy might share his talents with you, but don't tell him that I know he's not on guard duty!")
                player<Quiz>("Oh? Why?")
                npc<Neutral>("Well, he's doing no harm and let's face it, with all these warriors around, the guild is hardly unguarded. You can find the strength area just up the stairs behind the bank.")
                harrallakMenu()
            }
            option<Neutral>("Tell me about the Attack training area.") {
                npc<Happy>("Ahhh, dummies.")
                player<Neutral>("I'm no dummy, I just want to know what is there!")
                npc<Neutral>("Oh no, my dear ${if (male) "man" else "lady"}, I did not mean you at all! The training area has mechanical dummies that pop up out of holes in the floor. The noble dwarf, Gamfred, invented the mechanism and Ajjat can explain more about what to do")
                npc<Neutral>("there.")
                player<Neutral>("Oh, okay, I'll have to try it out.")
                npc<Neutral>("You can find it just down the corridor and on your right.")
                harrallakMenu()
            }
            option<Neutral>("Tell me about the Defence training area.") {
                npc<Happy>("To polish your defensive skills to the very highest level, we've employed a most inventive dwarf and a catapult.")
                player<Quiz>("You're going to throw dwarves at me?")
                npc<Neutral>("Oh my, no! I think Gamfred would object to that most strongly.")
                npc<Neutral>("He's an inventor, you see, and has built a marvellous contraption that can throw all sorts of things at you. Things such as magic missiles...")
                player<Neutral>("Mmmm?")
                npc<Neutral>("...spiked iron balls...")
                player<Neutral>("Er...")
                npc<Neutral>("...spinning, slashing blades...")
                player<Neutral>("Ummm...")
                npc<Neutral>("...and anvils.")
                player<Quiz>("ANVILS?")
                npc<Neutral>("No need to be afraid, it's all under very controlled conditions! You can find it just up the stairs and behind the bank.")
                harrallakMenu()
            }
            option<Neutral>("Tell me about the Combat training area.") {
                npc<Happy>("Ahh, yes, our resident magician from foreign lands created a most amazing gadget that can turn your own armour against you! It's really quite intriguing.")
                player<Quiz>("That sounds dangerous. What if I'm wearing it at the time?")
                npc<Neutral>("So far, that's not happened. You need to speak to Shanomi about the specifics of the process, but as I understand it, putting a suit of armour in one of these devices will make it come to life somehow. The better the")
                npc<Neutral>("armour, the harder it is to defeat.")
                player<Neutral>("Fighting my own armour sounds weird. I could be killed by it...")
                npc<Neutral>("Indeed, we have had a few fatalities from warriors overstretching themselves and not knowing their limits. Start small and work up, is my motto! That and go see Lidio for some food if you need it.")
                player<Neutral>("Okay, thanks for the warning.")
                harrallakMenu()
            }
            option<Neutral>("Tell me about tokens.") {
                npc<Happy>("Ahh, yes! The tokens allow you to spend an amount of time with my 'discovery', located on the top floor of the guild. Now, the amount of tokens you collect from the five activities around the guild will dictate how long Kamfreena")
                npc<Happy>("will allow in the enclosure on the very top floor. More tokens equals more time. There are also some bonuses available should you take part in all of the activities around the guild.")
                player<Quiz>("Okay, okay. So, how do I earn these tokens?")
                npc<Neutral>("You can earn them by simply using the training exercises around the guild. The staff will enter your token earning into a ledger as you play.")
                player<Neutral>("Sounds easy enough.")
                npc<Neutral>("Should you take part in all five activities around the guild you can choose to pay for your time on the top floor with tokens of all types. Should you do this then you'll find you spend less tokens overall and have a better chance of")
                npc<Neutral>("getting the dragon defender, amongst other things.")
            }
        }
    }
}

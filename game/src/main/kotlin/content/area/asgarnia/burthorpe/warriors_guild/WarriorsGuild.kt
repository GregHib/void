package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.obj.door.enterDoor
import content.entity.obj.door.openDoor
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

/**
 * Tokens are earned per activity and kept in five counters shown on the guild's overlay (7 December 2010 update).
 * Activities only increase their own counter; the overlay flash is sent from here.
 */
class WarriorsGuild : Script {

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

        // The floor is blocked on one side of each door so they're approached from there and operated from the other
        objectOperate("Open", "heavy_door_closed,heavy_door_2_closed") { (target) ->
            enterHeavyDoor(target)
        }

        objectApproach("Open", "heavy_door_closed,heavy_door_2_closed") { (target) ->
            approachRange(1)
            enterHeavyDoor(target)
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
    }

    /**
     * Into the shot put and keg rooms, neither has a requirement: https://runescape.wiki/w/Warriors%27_Guild?oldid=3754794
     */
    private suspend fun Player.enterHeavyDoor(door: GameObject) {
        // Line up with the door first, approaching at an angle would otherwise walk back to the same side
        walkOverDelay(if (tile.x > door.tile.x) door.tile.addX(1) else door.tile)
        // One person at a time, wait for it to shut behind whoever is already going through
        while (GameObjects.findOrNull(door.tile, door.id) == null) {
            delay()
        }
        enterDoor(door)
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
     * Boosts don't count: https://runescape.wiki/w/Warriors%27_Guild?oldid=3754794
     */
    private fun canEnter(player: Player): Boolean {
        val attack = player.levels.getMax(Skill.Attack)
        val strength = player.levels.getMax(Skill.Strength)
        return attack + strength >= 130 || attack == 99 || strength == 99
    }
}

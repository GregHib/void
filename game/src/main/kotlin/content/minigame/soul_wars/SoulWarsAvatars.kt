package content.minigame.soul_wars

import content.entity.combat.damageDealers
import content.entity.player.logEvent
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.random

/**
 * The two avatars, which can only be fought by players whose Slayer level is at least the avatar's level.
 * Soul fragments offered at the obelisk lower the enemy avatar's level, buried bones raise a team's own back up
 * https://runescape.wiki/w/Soul_Wars?oldid=4447092
 */
class SoulWarsAvatars : Script {
    init {
        npcSpawn("avatar_of_*_soul_wars") {
            set("soul_wars_level", 100)
        }

        canAttack("avatar_of_creation_soul_wars") { target ->
            canAttack("blue", target)
        }

        canAttack("avatar_of_destruction_soul_wars") { target ->
            canAttack("red", target)
        }

        npcCombatAttack("avatar_of_*_soul_wars") { (target, damage) ->
            // "The avatar can also drain a player's Prayer", by as much as it hits for in the 2021 version
            if (damage > 0) {
                target.levels.drain(Skill.Prayer, damage / 10)
            }
        }

        npcDeath("avatar_of_creation_soul_wars") {
            killed("blue", "I killed the Avatar of Creation, a being of unsurpassed vitality.")
        }

        npcDeath("avatar_of_destruction_soul_wars") {
            killed("red", "I killed the Avatar of Destruction, the essence of ruination.")
        }

        itemOnObjectOperate("soul_fragment", "soul_obelisk*") { (target, item, slot) ->
            offer(target, item, slot)
        }

        itemOption("Bury", "bones_soul_wars") { (item, slot) ->
            bury(item, slot)
        }
    }

    private fun Player.offer(obelisk: GameObject, item: Item, slot: Int) {
        val team = SoulWars.team(this) ?: return
        if (obelisk.id != "soul_obelisk_$team") {
            message("The obelisk is unresponsive as your team is not in control of it.") // TODO proper message
            return
        }
        val avatar = SoulWars.avatar(SoulWars.enemy(team))
        val amount = minOf(item.amount, avatar["soul_wars_level", 100])
        if (avatar.dead || amount <= 0) {
            message("Your opponent's avatar cannot be weakened any further.") // TODO proper message
            return
        }
        if (!inventory.remove(slot, item.id, amount)) {
            return
        }
        // "Each shard sacrificed to the Soul Obelisk will lower the Avatar's level by one."
        avatar.dec("soul_wars_level", amount)
        // https://youtu.be/mdsn253mGv4?t=134
        message("You charge the soul obelisk and weaken the enemy avatar.")
        SoulWarsActivity.add(this, OFFER_ACTIVITY)
    }

    private fun Player.bury(item: Item, slot: Int) {
        val team = SoulWars.team(this) ?: return
        if (hasClock("bone_delay")) {
            return
        }
        if (!canBury(team)) {
            // https://youtu.be/_xTzOuqy3so?t=151
            message("You can only bury these bones in a graveyard that your team controls.")
            return
        }
        if (!inventory.remove(slot, item.id)) {
            return
        }
        start("bone_delay", 1)
        anim("climb_down")
        sound("bury_bones")
        // https://runescape.wiki/w/Bones_(Soul_Wars)?oldid=4361749
        levels.restore(Skill.Prayer, multiplier = 0.5)
        val avatar = SoulWars.avatar(team)
        // Players put the chance at about a half, the wording is from https://youtu.be/orB2hiynjN0
        if (!avatar.dead && avatar["soul_wars_level", 100] < 100 && random.nextBoolean()) {
            avatar.inc("soul_wars_level")
            message("You bury the bones and slightly restore your avatar's Slayer level.")
        } else {
            message("You bury the bones, but they fail to restore your avatar's Slayer level.")
        }
        SoulWarsActivity.add(this, BURY_ACTIVITY)
    }

    private fun Player.canAttack(team: String, avatar: NPC): Boolean {
        if (SoulWars.team(this) != SoulWars.enemy(team)) {
            // https://youtu.be/gvcoS03RI6M?t=424
            message("You cannot attack your own team's avatar.")
            return false
        }
        val level = avatar["soul_wars_level", 100]
        if (levels.getMax(Skill.Slayer) < level) {
            // https://youtu.be/F9-63V-ltpk?t=142
            message("Your Slayer level is not high enough to attack this avatar.")
            return false
        }
        return true
    }

    private fun NPC.killed(team: String, log: String) {
        SoulWars.nomad().inc("soul_wars_${team}_avatar_deaths")
        // Back to level 100 and full health whatever it was before: https://youtu.be/_Voy58Z3B8k?t=121
        set("soul_wars_level", 100)
        val killer = damageDealers.maxByOrNull { it.value }?.key as? Player ?: return
        killer.inc("soul_wars_avatar_kills")
        killer.logEvent("I killed an avatar.", log)
    }

    private fun Player.canBury(team: String): Boolean {
        if (tile in Areas["soul_wars_${team}_base"]) {
            return true
        }
        return listOf("east_graveyard", "west_graveyard").any { SoulWars.owner(it) == team && tile in Areas["soul_wars_${it}_control"] }
    }

    companion object {
        private const val OFFER_ACTIVITY = 100 // Guessed
        private const val BURY_ACTIVITY = 200 // "One bone = 20-25%" https://youtu.be/5Urq-xGkBs8?t=103
    }
}

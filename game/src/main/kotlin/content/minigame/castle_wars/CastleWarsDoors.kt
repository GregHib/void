package content.minigame.castle_wars

import content.entity.obj.door.DoubleDoor
import content.entity.obj.door.closeDoor
import content.entity.obj.door.openDoor
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.ObjectDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import content.entity.combat.hit.Damage
import content.skill.melee.weapon.Weapon
import content.skill.melee.weapon.combatStyle
import world.gregs.voidps.engine.entity.item.Item
import kotlin.math.roundToInt
import kotlin.random.Random

class CastleWarsDoors : Script {
    init {
        // Tracked by object as the side doors also close by themselves
        objectSpawn("castle_wars_saradomin_side_door_opened") {
            CastleWars.updateStatus("castle_wars_saradomin_side_door_open", true)
        }

        objectDespawn("castle_wars_saradomin_side_door_opened") {
            CastleWars.updateStatus("castle_wars_saradomin_side_door_open", false)
        }

        objectSpawn("castle_wars_zamorak_side_door_opened") {
            CastleWars.updateStatus("castle_wars_zamorak_side_door_open", true)
        }

        objectDespawn("castle_wars_zamorak_side_door_opened") {
            CastleWars.updateStatus("castle_wars_zamorak_side_door_open", false)
        }

        objectOperate("Open", "castle_wars_zamorak_main_door_*_closed") { (target) ->
            if (tile.y <= 3118 && equipped(EquipSlot.Cape).id == "saradomin_cloak_castle_wars") {
                // https://youtu.be/yWkyD0WOJK8?t=346
                message("It's shut. You'll have to break it down.")
                return@objectOperate
            }
            openDoor(target)
        }

        objectOperate("Open", "castle_wars_saradomin_main_door_*_closed") { (target) ->
            if (tile.y >= 3089 && equipped(EquipSlot.Cape).id == "zamorak_cloak_castle_wars") {
                // https://youtu.be/yWkyD0WOJK8?t=346
                message("It's shut. You'll have to break it down.")
                return@objectOperate
            }
            openDoor(target)
        }

        objectOperate("Attack", "castle_wars_zamorak_main_door_*_closed") { (target) ->
            if (tile.y >= 3119) {
                message("You can't break down the door from the inside.")
                return@objectOperate
            }
            if (equipped(EquipSlot.Cape).id != "saradomin_cloak_castle_wars") {
                message("You don't want to damage your own doors.")
                return@objectOperate
            }
            attack(target)
        }

        objectOperate("Attack", "castle_wars_saradomin_main_door_*_closed") { (target) ->
            if (tile.y <= 3088) {
                message("You can't break down the door from the inside.")
                return@objectOperate
            }
            if (equipped(EquipSlot.Cape).id != "zamorak_cloak_castle_wars") {
                message("You don't want to damage your own doors.")
                return@objectOperate
            }
            attack(target)
        }

        // Judged by where the player is standing, both doors can be opened freely from inside their castle
        objectOperate("Unlock", "castle_wars_zamorak_side_door_closed") { (target) ->
            unlock(target, "zamorak", inside = tile.x <= 2384)
        }

        objectOperate("Unlock", "castle_wars_saradomin_side_door_closed") { (target) ->
            unlock(target, "saradomin", inside = tile.x >= 2415)
        }

        objectOperate("Lock", "castle_wars_zamorak_side_door_opened") { (target) ->
            closeDoor(target)
        }

        objectOperate("Lock", "castle_wars_saradomin_side_door_opened") { (target) ->
            closeDoor(target)
        }

        objectOperate("Repair", "castle_wars_saradomin_broken_door_*") { (target) ->
            if (!inventory.contains("toolkit_castle_wars")) {
                message("You need a toolkit to repair the doors.")
                return@objectOperate
            }
            repair(target, "saradomin")
        }

        objectOperate("Repair", "castle_wars_zamorak_broken_door_*") { (target) ->
            if (!inventory.contains("toolkit_castle_wars")) {
                message("You need a toolkit to repair the doors.")
                return@objectOperate
            }
            repair(target, "zamorak")
        }

        itemOnObjectOperate("toolkit_castle_wars", "castle_wars_zamorak_broken_door_*") { (target) ->
            repair(target, "zamorak")
        }

        itemOnObjectOperate("toolkit_castle_wars", "castle_wars_saradomin_broken_door_*") { (target) ->
            repair(target, "saradomin")
        }
    }

    private suspend fun Player.unlock(target: GameObject, team: String, inside: Boolean) {
        if (inside || equipped(EquipSlot.Cape).id == "${team}_cloak_castle_wars") {
            openDoor(target)
            return
        }
        if (!Level.success(levels.get(Skill.Thieving), PICK_LOCK_CHANCE)) {
            message("You fail to pick the lock.")
            return
        }
        message("You manage to pick the lock!")
        openDoor(target)
    }

    private fun Player.repair(target: GameObject, team: String) {
        if (equipped(EquipSlot.Cape).id == "${team}_cloak_castle_wars") {
            // TODO anim
            val double = DoubleDoor.get(this, target, target.def, 1) ?: return
            DoubleDoor.close(this, target, target.def, double, -1) { "${it.stringId.replace("_broken", "_main")}_closed" }
            CastleWars.updateStatus("castle_wars_${team}_door_health_percent", 100)
        } else {
            message("You don't want to repair your opponents door.")
        }
    }

    private suspend fun Player.attack(obj: GameObject) {
        val team = if (obj.id.startsWith("castle_wars_saradomin")) "saradomin" else "zamorak"
        val key = "castle_wars_${team}_door_health_percent"
        while (true) {
            if (!GameObjects.contains(obj)) {
                return
            }
            if (hasClock(ATTACK_CLOCK)) {
                // Clicking again waits for the next swing
                pause(remaining(ATTACK_CLOCK).coerceAtLeast(1))
                continue
            }
            anim("castle_wars_attack_door")
            start(ATTACK_CLOCK, ATTACK_DELAY)
            val damage = calculateDoorDamage()
            val currentHp = (CastleWars.status(key) as Int) * 10
            val newHp = (currentHp - damage).coerceAtLeast(0)
            val percent = (newHp * 100) / 1000
            CastleWars.updateStatus(key, percent)
            if (percent == 0) {
                val double = DoubleDoor.get(this, obj, obj.def, 0) ?: return
                val def = ObjectDefinitions.get(obj.id.replace("_main", "_broken").removeSuffix("_closed"))
                DoubleDoor.open(this, obj, def, double, -1, convert = {
                    it.stringId.replace("_main", "_broken").removeSuffix("_closed")
                })
                return
            }
            pause(ATTACK_DELAY)
        }
    }

    private fun Player.calculateDoorDamage(): Int {
        val weapon = equipped(EquipSlot.Weapon)
        val style = combatStyle.ifEmpty { "crush" }
        val baseMax = Damage.maximum(this, this, style, if (weapon.isEmpty()) Item.EMPTY else weapon)
        val modifier = when (style) {
            "crush" -> 1.20
            "slash" -> 0.85
            "stab" -> 0.60
            else -> 1.0
        }
        val modifiedMax = (baseMax * modifier).roundToInt().coerceAtLeast(1)
        return Random.nextInt(0, modifiedMax + 1)
    }

    companion object {
        private const val ATTACK_CLOCK = "castle_wars_door_attack"
        private const val ATTACK_DELAY = 3

        // Made up rates, roughly 1 in 10 at level 1 and 9 in 10 at level 99
        private val PICK_LOCK_CHANCE = 25..230
    }
}

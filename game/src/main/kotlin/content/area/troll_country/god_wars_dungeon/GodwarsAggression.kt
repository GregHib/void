package content.area.troll_country.god_wars_dungeon

import content.entity.combat.killer
import content.skill.melee.weapon.fightStyle
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactNpc
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

class GodwarsAggression : Script {

    init {
        npcSpawn(handler = ::randomHuntMode)

        entered("godwars_dungeon_multi_area") {
            enter(this)
        }

        entered("ancient_prison") {
            enter(this)
            sendScript("godwars_overlay_ancient_prison")
        }

        exited("godwars_dungeon_multi_area") {
            exit(this)
        }

        exited("ancient_prison") {
            exit(this)
        }

        itemAdded(inventory = "worn_equipment") { (item) ->
            val god = item.def.getOrNull<String>("god") ?: return@itemAdded
            if (inDungeon(tile)) {
                get<MutableSet<String>>("gods")!!.add(god)
            }
        }

        itemRemoved(inventory = "worn_equipment") {
            if (inDungeon(tile)) {
                set("gods", equipment.items.mapNotNull { it.def.getOrNull<String>("god") }.toMutableSet())
            }
        }

        huntPlayer(mode = "godwars_aggressive") { target ->
            interactPlayer(target, "Attack")
        }

        huntNPC(mode = "zamorak_aggressive") { target ->
            interactNpc(target, "Attack")
        }

        huntNPC(mode = "anti_zamorak_aggressive") { target ->
            interactNpc(target, "Attack")
        }

        npcDeath {
            val killer = killer
            if (killer is NPC) {
                randomHuntMode(this)
            } else if (killer is Player) {
                val god = def["god", ""]
                if (god != "") {
                    killer.inc("${god}_killcount")
                }
            }
        }

        canAttack("aviansie*,kree_arra,flight_kilisa,wingman_skree,flockleader_geerin") {
            if (fightStyle == "melee") {
                message("The Aviansie is flying too high for you to attack using melee.")
                false
            } else {
                true
            }
        }
    }

    private fun enter(player: Player) {
        player.open("godwars_overlay")
        player["gods"] = player.equipment.items.mapNotNull { it.def.getOrNull<String>("god") }.toMutableSet()
    }

    private fun exit(player: Player) {
        player.close("godwars_overlay")
        if (player["logged_out", false] || inDungeon(player.tile)) {
            return
        }
        player["godwars_brightness"] = 255
        for (god in listOf("armadyl", "bandos", "saradomin", "zamorak", "zaros")) {
            player.clear("${god}_killcount")
        }
        // Even without any kills: https://youtu.be/Kq5Gg7ZFqs8?t=237
        player.message("The power of all those you slew in the dungeon drains from your body.")
    }

    /**
     * The Ancient Prison is part of the dungeon but on another part of the map
     */
    private fun inDungeon(tile: Tile) = tile in Areas["godwars_dungeon_multi_area"] || tile in Areas["ancient_prison"]

    fun randomHuntMode(npc: NPC) {
        if (npc.tile in Areas["godwars_dungeon_multi_area"] && (npc.def.huntMode == "zamorak_aggressive" || npc.def.huntMode == "anti_zamorak_aggressive")) {
            npc.huntMode = if (random.nextBoolean()) npc.def.huntMode else "godwars_aggressive"
        }
    }
}

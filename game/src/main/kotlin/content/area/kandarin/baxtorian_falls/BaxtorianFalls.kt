package content.area.kandarin.baxtorian_falls

import content.entity.combat.hit.damage
import content.entity.gfx.areaGfx
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.entity.player.inv.item.addOrDrop
import content.quest.quest
import content.quest.questStage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.clearRenderEmote
import world.gregs.voidps.engine.entity.character.player.renderEmote
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.carriesItem
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.equals

class BaxtorianFalls : Script {
    init {
        objectOperate("Board", "waterfall_raft") {
            if (quest("waterfall_quest") == "unstarted") {
                message("The raft is not yet sea worthy.")
                return@objectOperate
            }
            message("You board the small raft.")
            delay(2)
            message("and push off down stream.")
            delay(3)
            message("The raft is pulled down stream by strong currents.")
            tele(2512, 3481)
            delay(2)
            message("You crash into a small land mound.")
        }

        objectApproach("Swim", "waterfall_river") { (target) ->
            if (target.tile.x in 2511..2513 && target.tile.y in 3475..3476) {
                swimDownstream()
            }
        }

        itemOnObjectApproach("rope", "waterfall_rock*") { (target) ->
            walkOverDelay(Tile(2512, 3476))
            face(target.tile)
            anim("waterfall_rope_throw")
            // The throw holds a rope during the wind-up; its flying effect starts at release.
            gfx("waterfall_rope_throw", delay = 3, height = 0)
            delay(3)
            val ropedRock = GameObjects.replace(target, "waterfall_rock_rope")
            for (y in 3469..3475) {
                GameObjects.add("waterfall_crossing_rope", Tile(2512, y), collision = false)
            }
            delay()
            message("You throw the rope around the rock and pull yourself across.")
            anim("waterfall_rope_pull", override = true)
            for (y in 3475 downTo 3469) {
                walkOverDelay(Tile(2512, y))
                GameObjects.findOrNull(Tile(2512, y), "waterfall_crossing_rope")?.let {
                    GameObjects.remove(it, collision = false)
                }
            }
            walkOverDelay(Tile(2513, 3468))
            GameObjects.replace(ropedRock, "waterfall_rock")
            clearAnim()
        }

        objectApproach("Swim to", "waterfall_rock*") { swimDownstream() }

        itemOnObjectApproach("rope", "dead_tree_13") {
            message("You tie the rope to the tree")
            delay(2)
            message("and let your self down on to the ledge.")
            tele(2511, 3463)
        }

        objectApproach("Climb", "dead_tree_13") {
            message("You slip and tumble over the water fall.")
            tele(2527, 3415)
            say("Ouch!")
            message("You are washed up by the river side.")
            damage(80)
        }

        objectOperate("Get in", "waterfall_barrel") {
            message("You climb in the barrel and start rocking.")
            delay()
            message("The barrel falls off the ledge.")
            tele(2527, 3413)
        }

        objectOperate("Enter", "waterfall_entrance*") {
            val missingUrn = quest("waterfall_quest") == "entered_tomb" && !inventory.contains("glarials_urn")
            if (questStage("waterfall_quest") < 4 || !carriesItem("glarials_amulet") || missingUrn) {
                message("You peer through the door into a corridor.")
                delay(2)
                message("Suddenly the corridor floods...")
                delay(2)
                message("flushing you back into the river.")
                message("You tumble over the waterfall...")
                tele(2527, 3413)
                say("Ouch!")
                message("and are washed up by the riverside.")
                damage(80)
            } else {
                message("You peer through the door into a corridor.")
                delay(2)
                message("You walk through the door.")
                if (quest("waterfall_quest") == "entered_tomb") {
                    set("waterfall_quest", "entered_dungeon")
                }
                tele(2575, 9861)
            }
        }

        objectOperate("Open", "waterfall_exit") { (target) ->
            if (target.tile.equals(2574, 9860)) {
                tele(2511, 3463)
                message("You open the door and walk through.")
            }
        }

        objectOperate("Search", "crate_10") { (target) ->
            message("You search the crate...")
            delay(2)
            if (!target.tile.equals(2548, 9565)) {
                message("You search the crate but find nothing.")
            } else if (inventory.contains("a_key")) {
                message("You find nothing of interest.")
            } else {
                addOrDrop("a_key")
                message("and find a large key.")
            }
        }
    }

    private suspend fun Player.swimDownstream() {
        walkOverDelay(Tile(2512, 3472))
        sound("water_splash") // TODO 950.1 uses watersplash 6382.
        areaGfx("big_splash", Tile(2512, 3475))
        renderEmote("drowning") // TODO 950.1 uses human_drowning animation 765.
        player<Shock>("Aargh!", clickToContinue = false)
        tele(2527, 3413)
        clearRenderEmote()
        statement("The current was too strong, and you were washed downstream.")
    }
}

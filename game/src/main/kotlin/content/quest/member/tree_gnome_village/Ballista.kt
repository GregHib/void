package content.quest.member.tree_gnome_village

import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.entity.proj.shoot
import content.quest.quest
import content.quest.refreshQuestJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.type.Tile

class Ballista : Script {

    init {
        objectOperate("Fire", "tree_gnome_village_ballista") { (target) ->
            when (quest("tree_gnome_village")) {
                "unstarted", "started" -> statement("The ballista is damaged. It cannot be used until the gnomes have finished their repairs.")
                "logs_delivered" -> guess(target)
                "coordinates_obtained" -> aim(target)
                else -> statement("The Khazard stronghold has already been breached.")
            }
        }

        variableSet("tree_gnome_village_trackers") { _, _, to ->
            if (to == 7 && quest("tree_gnome_village") == "logs_delivered") {
                set("tree_gnome_village", "coordinates_obtained")
                refreshQuestJournal()
            }
        }
    }

    private suspend fun Player.guess(target: GameObject) {
        // TODO only no coordinates, and y with height, were seen in recordings
        val missingOnlyX = get("tree_gnome_village_trackers", 0) == 3
        statement(if (missingOnlyX) "You enter the height and y-coordinates you got from the tracker gnomes." else "You enter some random coordinates.")
        target.anim("tree_gnome_village_ballista_fire")
        statement("The huge spear completely misses the Khazard stronghold!")
        if (missingOnlyX) {
            player<Neutral>("Maybe I should ask the other tracker gnome for the x-coordinate.")
            return
        }
        player<Neutral>("I've got no hope of hitting the stronghold without knowing any of the coordinates.")
        player<Neutral>("Maybe I should ask Montai's tracker gnomes for more coordinates.")
    }

    private suspend fun Player.aim(target: GameObject) {
        player<Neutral>("That tracker gnome was a bit vague about the x-coordinate! What could it be?")
        choice("Enter the x-coordinate of the stronghold") {
            option("0001") {
                fire(target, 1)
            }
            option("0002") {
                fire(target, 2)
            }
            option("0003") {
                fire(target, 3)
            }
            option("0004") {
                fire(target, 4)
            }
        }
    }

    private suspend fun Player.fire(target: GameObject, coordinate: Int) {
        statement("You enter the height and y-coordinates you got from the tracker gnomes.")
        target.anim("tree_gnome_village_ballista_fire")
        // TODO camera + projectile
        if (coordinate != get("tree_gnome_village_coordinate", 0)) {
            statement("The huge spear completely misses the Khazard stronghold!")
            player<Neutral>("Evidently that wasn't the right x-coordinate.")
            return
        }
        set("tree_gnome_village", "stronghold_open")
        refreshQuestJournal()
        statement("The huge spear flies through the air and screams down directly into the Khazard stronghold. A deafening crash echoes over the battlefield as the front entrance is reduced to rubble.")
    }
}

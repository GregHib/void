package content.minigame.fishing_trawler

import content.entity.player.dialogue.type.statement
import content.skill.summoning.follower
import content.skill.summoning.pet.isCatLike
import content.skill.summoning.pet.petRowForItem
import content.skill.summoning.pet.petRowForNpc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

/**
 * Getting on, off and around Murphy's trawler
 */
class TrawlerBoarding : Script {

    init {
        objectOperate("Cross", "fishing_trawler_gangplank_enter") {
            if (!canBoard()) {
                return@objectOperate
            }
            walkOverDelay(Tile(2674, 3170))
            tele(2672, 3170, 1)
        }

        objectOperate("Cross", "fishing_trawler_gangplank_exit") {
            walkOverDelay(Tile(2673, 3170, 1))
            tele(2675, 3170, 0)
        }

        objectOperate("Climb-up", "fishing_trawler_ladder") { (target) ->
            climb("climb_up", beside(target).addLevel(1))
        }

        objectOperate("Climb-down", "fishing_trawler_ladder_top") { (target) ->
            // Down on the other side to the one climbed up onto
            climb("climb_down", target.tile.add(target.tile.delta(beside(target))).addLevel(-1))
        }
    }

    private suspend fun Player.canBoard(): Boolean {
        // https://runescape.wiki/w/Fishing_Trawler?oldid=3802035
        if (levels.getMax(Skill.Fishing) < 15) {
            statement("You need at least 15 fishing to be able to go out on the ship with Murphy.")
            return false
        }
        val pet = follower?.let { petRowForNpc(it.id) } ?: inventory.items.firstNotNullOfOrNull { petRowForItem(it.id) }
        val companion = when {
            pet != null -> if (pet.isCatLike()) "cat" else "pet"
            follower != null -> "familiar"
            else -> return true
        }
        // https://oldschool.runescape.wiki/w/Fishing_Trawler?oldid=15438764#Trivia
        statement("You cannot take a $companion out on the trawler. What if it were to fall in the sea?")
        return false
    }

    private suspend fun Player.climb(anim: String, tile: Tile) {
        anim(anim)
        delay(1)
        // The crew could have been moved over to the other ship since the ladder was clicked
        val offset = when {
            this.tile.region == tile.region -> 0
            this.tile.x > tile.x -> FishingTrawler.FLOODED_OFFSET
            else -> -FishingTrawler.FLOODED_OFFSET
        }
        tele(tile.addX(offset))
    }

    /**
     * Where the top of a ladder leads, one tile from it depending on which way it faces
     */
    private fun beside(ladder: GameObject): Tile = when (ladder.rotation) {
        0 -> ladder.tile.addY(1)
        1 -> ladder.tile.addX(1)
        2 -> ladder.tile.addY(-1)
        else -> ladder.tile.addX(-1)
    }
}

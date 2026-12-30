package content.area.kandarin.yanille

import content.entity.obj.door.enterDoor
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.type.Tile

class MagicGuild : Script {
    init {
        objectOperate("Open", "magic_guild_door_closed,magic_guild_door_2_closed") { (target) ->
            if (!has(Skill.Magic, 66)) {
                npc<Neutral>("zavistic_rarve", "You need a magic level of 66 for admittance to the guild. The magical energy inside the guild is unsafe for anyone below that level. For any other business please ring for attention.")
                return@objectOperate
            }
            val entering = tile.distanceTo(CENTRE) > target.tile.distanceTo(CENTRE)
            enterDoor(target)
            if (entering) {
                set("just_like_that_task", true)
            }
        }
    }

    private companion object {
        val CENTRE = Tile(2590, 3087)
    }
}

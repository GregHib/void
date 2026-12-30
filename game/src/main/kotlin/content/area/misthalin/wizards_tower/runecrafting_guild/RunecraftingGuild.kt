package content.area.misthalin.wizards_tower.runecrafting_guild

import content.entity.obj.ObjectTeleports
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.statement
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasMax
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.equals

class RunecraftingGuild(val teleports: ObjectTeleports) : Script {
    init {
        objTeleportTakeOff("Enter", "portal_runecrafting_guild") { target, _ ->
            enter(target)
        }

        objTeleportLand("Enter", "portal_runecrafting_guild*") { target, _ ->
            anim("teleport_land_rc_guild")
            gfx("teleport_land_rc_guild")
            if (target.tile.equals(1696, 5460, 2)) {
                face(Direction.WEST)
            } else {
                face(Direction.NORTH)
                welcome()
            }
        }

        objectOperate("Search", "rcguild_guild_bookcase*") {
            message("You search the books...")
            delay(2)
            message("None of them look very interesting.")
        }
    }

    private suspend fun Player.enter(portal: GameObject): Int {
        if (get("gop_team", "") != "") {
            leaveTeam(portal)
            return Teleport.CANCEL
        }
        if (!hasMax(Skill.Runecrafting, 50)) {
            statement("You must have level 50 Runecrafting to go through this portal.")
            return Teleport.CANCEL
        }
        if (!questCompleted("rune_mysteries")) {
            statement("You need to have completed Rune Mysteries to go through this portal.") // TODO proper message
            return Teleport.CANCEL
        }
        anim("teleport_rc_guild")
        gfx("teleport_rc_guild")
        return Teleport.CONTINUE
    }

    private suspend fun Player.leaveTeam(portal: GameObject) {
        statement("If you return to the Wizards' Tower you will be removed from your Great Orb Project team.")
        choice("Leave your team?") {
            option("Leave") {
                clear("gop_team")
                anim("teleport_rc_guild")
                gfx("teleport_rc_guild")
                val definition = teleports.get("Enter")[portal.tile.id]!!
                teleports.teleportContinue(this, definition, portal, delay = Teleport.CONTINUE)
            }
            option("Stay")
        }
    }

    private fun Player.welcome() {
        if (get("runecrafting_guild_welcomed", false)) {
            return
        }
        set("runecrafting_guild_welcomed", true)
        strongQueue("runecrafting_guild_welcome", 4) {
            npc<Happy>("wizard_elriss", "Welcome to the Runecrafting Guild!")
        }
    }
}

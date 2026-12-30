package content.area.misthalin.wizards_tower.runecrafting_guild

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.minigame.great_orb_project.GreatOrbProject
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

class WizardRunecraftingGuild : Script {
    init {
        npcOperate("Talk-to", "wizard_runecrafting_guild*") {
            talk()
        }

        npcOperate("Join-game", "wizard_runecrafting_guild*") {
            join()
        }
    }

    private suspend fun Player.talk() {
        npc<Happy>("Hello!")
        if (get("gop_team", "") != "") {
            choice {
                option("I want to quit the team.") {
                    clear("gop_team")
                }
                option("Never mind.")
            }
            return
        }
        choice {
            option<Happy>("I want to join the orb project!") {
                npc<Neutral>("You can speak to Wizard Acantha or Wizard Vief if you want to join a particular team. Or if you like I could assign you to whichever team has fewer members.")
                choice {
                    option<Neutral>("Please assign me to a team.") {
                        join()
                    }
                    option<Neutral>("I'll talk to one of the wizards.") {
                        npc<Happy>("Okay!")
                    }
                }
            }
            option<Neutral>("Never mind.")
        }
    }

    private suspend fun Player.join() {
        if (get("gop_team", "") != "") {
            npc<Neutral>("You're already on a team. Wait for the portal to open and then go through.")
            return
        }
        if (!get("gop_rules_explained", false)) {
            npc<Neutral>("You need to have the rules explained before you can join the project. Speak to one of the senior wizards.")
            return
        }
        if (GreatOrbProject.penalised(this)) {
            return
        }
        if (GreatOrbProject.cantJoin(this)) {
            npc<Neutral>("You need your head, right hand and two free inventory slots, or you won't be able to hold the necessary equipment.")
            return
        }
        val team = GreatOrbProject.lobby.smallestTeam()
        if (!GreatOrbProject.join(this, team)) {
            npc<Neutral>("Both teams have enough helpers for the moment.") // TODO proper message
            return
        }
        if (team == "yellow") {
            npc<Neutral>("I've put you on Wizard Vief's team. You'll need to attract the yellow orbs into the altar.")
        } else {
            npc<Neutral>("I've put you on Wizard Acantha's team. You'll need to attract the green orbs into the altar.")
        }
    }
}

package content.area.asgarnia.white_wolf_mountain

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.items
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Tile

/**
 * https://runescape.wiki/w/Transcript:Rohak
 */
class Rohak : Script {

    init {
        npcOperate("Talk-to", "rohak_2,rohak_3") { (target) ->
            if (!questCompleted("rfd_freeing_the_mountain_dwarf")) {
                npc<Neutral>("Hello there, youngster.")
                player<Quiz>("Who are you calling youngster??")
                npc<Neutral>("Why you. Unless you have seen the small village of Falador grow into a heaving city like I have of course!")
                player<Neutral>("Err... no...")
                npc<Happy>("Well then! Enjoy your stay in our mountain home.")
                return@npcOperate
            }
            npc<Happy>("Hello again, youngster.")
            choice {
                option("About your son...") {
                    player<Quiz>("How's your son getting on, now that I've rescued him from the time bubble and the culinaromancer?")
                    npc<Neutral>("My son's fine. I'm not so sure about you, though. Maybe you should lay down in a dark room until the babbling stops.")
                }
                // TODO confirm he already sold replacements in 2011, the wiki only recorded it later
                option("Can I have another rock cake?") {
                    npc<Neutral>("Aye, I've still got enough ingredients from before, but I'll want 100 coins.")
                    choice {
                        option("Okay, 100 coins will be fine.") {
                            buyRockCake(target)
                        }
                        option("No thanks.") {
                            npc<Neutral>("I'm not doing it for less, even for a mate.")
                        }
                    }
                }
            }
        }
    }

    private suspend fun Player.buyRockCake(rohak: NPC) {
        if (!inventory.remove("coins", 100)) {
            message("You can not afford that.")
            return
        }
        bake(rohak, this)
        items("dwarven_rock_cake", "coins", "You hand over 100 gold and Rohak bakes you a rock cake.")
    }

    /**
     * https://oldschool.runescape.wiki/w/File:Rohak_making_a_dwarven_rock_cake.gif
     */
    private fun bake(rohak: NPC, player: Player) {
        rohak.queue("bake_rock_cake") {
            rohak.walkToDelay(cookTile)
            rohak.mode = PauseMode
            rohak.face(fireTile)
            rohak.animDelay("rohak_cook")
            rohak.face(tableTile)
            FloorItems.add(tableTile, "dwarven_rock_cake", disappearTicks = 300, owner = player)
            player.sound("rock_cake_drop")
            rohak.mode = EmptyMode
        }
    }

    private val fireTile = Tile(2865, 9875)
    private val cookTile = Tile(2866, 9875)
    private val tableTile = Tile(2867, 9875)
}

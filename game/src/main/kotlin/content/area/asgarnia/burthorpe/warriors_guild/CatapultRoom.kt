package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.combat.hit.damage
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import content.entity.proj.shoot
import content.skill.magic.spell.spellBook
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.move
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * The catapult fires one of four missiles at the target spot, which has to be met with the matching defence style.
 * Gamfred is the room's controller: his timer fires the catapult and resolves each shot.
 */
class CatapultRoom : Script {

    private val missiles = mapOf(
        "stab" to "spiked ball",
        "blunt" to "anvil",
        "slash" to "slashing blades",
        "magic" to "magic missile",
    )
    private var incoming: String? = null

    // Attack, stats, equipment, friends, ignore, clan and music stay usable whilst holding the shield
    private val disabledTabs = listOf("task_system", "quest_journals", "inventory", "prayer_list", "options", "emotes", "notes")

    init {
        npcSpawn("gamfred") {
            softTimers.start("warriors_guild_catapult")
        }

        npcTimerStart("warriors_guild_catapult") { RELOAD_TICKS }

        npcTimerTick("warriors_guild_catapult") {
            val missile = incoming
            if (missile != null) {
                incoming = null
                for (player in Players.filter { it.tile == TARGET }) {
                    land(player, missile)
                }
                return@npcTimerTick RELOAD_TICKS
            }
            if (Players.none { it.tile in Areas["warriors_guild_catapult_room"] }) {
                return@npcTimerTick Timer.CONTINUE
            }
            val next = missiles.keys.random(random)
            incoming = next
            GameObjects.findOrNull(CATAPULT, "warriors_guild_catapult")?.replace("warriors_guild_catapult_$next", ticks = 4)
            CATAPULT.add(2, 1).shoot("warriors_guild_$next", TARGET, delay = 80, flightTime = 140, height = 70, endHeight = 32, curve = 20)
            FLIGHT_TICKS
        }

        itemAdded("defensive_shield", "worn_equipment") {
            set("blocked_equip_slots", setOf(EquipSlot.Weapon))
            set("blocked_equip_message", "You need both hands to hold the shield.")
            open("warriors_guild_defence_style")
            set("spell_book", spellBook)
            for (tab in disabledTabs) {
                close(tab)
            }
            close(spellBook)
            tab(Tab.WornEquipment)
        }

        itemRemoved("defensive_shield", "worn_equipment") {
            clear("blocked_equip_slots")
            clear("blocked_equip_message")
            close("warriors_guild_defence_style")
            open("worn_equipment")
            for (tab in disabledTabs) {
                open(tab)
            }
            open(get("spell_book", "modern_spellbook"))
        }

        // Interfaces are all reopened on login, so hand the shield back rather than disable the tabs again
        playerSpawn { removeShield(this) }

        exited("warriors_guild_catapult_room") { removeShield(this) }

        for (style in missiles.keys) {
            interfaceOption("Select", "warriors_guild_defence_style:$style") {
                set("warriors_guild_defence_style", style)
            }
        }

        npcOperate("Claim-Shield", "gamfred") {
            player<Quiz>("May I have a shield please?")
            claimShield()
        }

        npcOperate("Talk-to", "gamfred") {
            npc<Happy>("Ello there. I'm Gamfred, the engineer in this here guild. Have you seen my catapult?")
            choice {
                option<Neutral>("That's not a catapult, it's a large crossbow.") {
                    npc<Angry>("WHAT!? I'll have you know that is the finest piece of dwarven engineering for miles around! How DARE you insult my work!")
                }
                option<Happy>("Yes, beautiful piece of engineering.") {
                    npc<Happy>("Nice to meet someone who appreciates fine work, have you tried it out yet?")
                    choice {
                        option<Neutral>("Yes.") {
                            npc<Quiz>("What did you think?")
                            choice {
                                option<Neutral>("It was ok I guess.") {
                                    npc<Neutral>("Well I guess not everyone will like it.")
                                }
                                option<Happy>("It was fun!") {
                                    npc<Happy>("Glad to hear it. Try it again sometime. We have more tests to run.")
                                }
                                option<Neutral>("I didn't like it.") {
                                    npc<Neutral>("Well I guess not everyone will like it. But give it another chance before you go.")
                                }
                                option<Quiz>("May I have a shield please?") {
                                    claimShield()
                                }
                            }
                        }
                        option<Quiz>("No, how do I do that?") {
                            npc<Neutral>("Well ye take the big defence shield in both hands and watch the catapult. My assistant will fire different things at you and you need to defend against them. To see what might be coming your way and which defensive")
                            npc<Neutral>("mode to choose, see the poster on the wall.")
                            choice {
                                option<Quiz>("May I have a shield please?") {
                                    claimShield()
                                }
                                option<Neutral>("Sounds boring.") {
                                    npc<Neutral>("Your loss...")
                                }
                            }
                        }
                    }
                }
                option<Quiz>("No, where is it?") {
                    npc<Neutral>("Are ye blind lad? Tis over there in the next room with me assistant working it!")
                }
                option<Neutral>("Bye!") {
                    npc<Happy>("Come back soon! My catapult needs more test subjects.")
                }
            }
        }
    }

    private fun removeShield(player: Player) {
        if (player.equipped(EquipSlot.Shield).id == "defensive_shield" && !player.equipment.move(EquipSlot.Shield.index, player.inventory)) {
            // Gamfred hands out replacements
            player.equipment.clear(EquipSlot.Shield.index)
        }
    }

    private fun land(player: Player, missile: String) {
        if (player.equipped(EquipSlot.Shield).id != "defensive_shield") {
            player.queue("warriors_guild_catapult_warning") {
                walkTo(TARGET.addX(1))
                npc<Neutral>("gamfred", "Watch out! You'll need to equip the shield as soon as you're on the target spot else you could get hit! Speak to me to get one, and make sure both your hands are free to equip it.")
            }
            return
        }
        player.face(CATAPULT.add(2, 1))
        if (player["warriors_guild_defence_style", "magic"] == missile) {
            player.anim("warriors_guild_defend_$missile")
            player.exp(Skill.Defence, 10.0)
            player.inc("warriors_guild_defence_tokens", 4, max = 65535)
            player.message("You successfully defend against the ${missiles[missile]}.")
        } else {
            player.anim("warriors_guild_fail_$missile")
            player.damage(random.nextInt(1, 41))
            player.message("You fail to defend against the ${missiles[missile]}.")
        }
    }

    private suspend fun Player.claimShield() {
        if (inventory.contains("defensive_shield") || equipped(EquipSlot.Shield).id == "defensive_shield") {
            npc<Happy>("gamfred", "Silly muffin, you have one already!")
            return
        }
        npc<Happy>("gamfred", "Of course!")
        if (!inventory.add("defensive_shield")) {
            npc<Neutral>("gamfred", "Muffin, make some room in your inventory first!")
            return
        }
        item("defensive_shield", "The dwarf hands you a large shield.")
    }

    companion object {
        private const val FLIGHT_TICKS = 7
        private const val RELOAD_TICKS = 3
        private val TARGET = Tile(2842, 3545, 1)
        private val CATAPULT = Tile(2840, 3552, 1)
    }
}

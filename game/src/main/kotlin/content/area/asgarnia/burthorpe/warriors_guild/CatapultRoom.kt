package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.combat.hit.damage
import content.entity.player.dialogue.Shock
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
import world.gregs.voidps.engine.entity.character.areaSound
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
        "stab" to "spiky ball",
        "blunt" to "flung anvil",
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
            // Each shot lands just as the next one is fired
            val missile = incoming
            if (missile != null) {
                incoming = null
                for (player in Players.filter { it.tile == TARGET }) {
                    land(player, missile)
                }
            }
            if (Players.none { it.tile in Areas["warriors_guild_catapult_room"] }) {
                return@npcTimerTick Timer.CONTINUE
            }
            val next = missiles.keys.random(random)
            incoming = next
            GameObjects.findOrNull(CATAPULT, "warriors_guild_catapult")?.replace("warriors_guild_catapult_$next", ticks = 6)
            areaSound("warguild_catapult", CATAPULT)
            CATAPULT.add(2, 2).shoot("warriors_guild_$next", TARGET, delay = 80, flightTime = 190, height = 63, endHeight = 30, curve = 10)
            Timer.CONTINUE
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
                message("You dodge out of the way of the missile.")
                walkTo(TARGET.addY(-1))
                npc<Shock>("gamfred", "Watch out! You'll need to equip the shield as soon as you're on the target spot or somewhere else in the room, else you could get hit! Speak to me to get one, and make sure both of your hands are free to equip it.")
            }
            return
        }
        player.face(CATAPULT.add(2, 1))
        if (player["warriors_guild_defence_style", "magic"] == missile) {
            player.anim("warriors_guild_defend_$missile")
            // Synth 1976, better known as brassclash2
            areaSound("magic_axe_death", player.tile, delay = 15)
            player.exp(Skill.Defence, 10.0)
            player.inc("warriors_guild_defence_tokens", 4, max = 65535)
            player.message("You successfully defend against the ${missiles[missile]}.")
        } else {
            player.anim("warriors_guild_fail_$missile")
            areaSound("warguild_catapult_defend_$missile", player.tile)
            player.damage(random.nextInt(1, 41))
            player.message("You fail defending against the ${missiles[missile]}.")
        }
    }

    companion object {
        private const val RELOAD_TICKS = 8
        private val TARGET = Tile(2842, 3545, 1)
        private val CATAPULT = Tile(2840, 3552, 1)
    }
}

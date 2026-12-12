package content.minigame.conquest

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Knight Dorian's recruitment blackboard: choose the troop in each of the squad's ten slots and the four Commands it takes into battle.
 * The client draws the slots from the squad varbits, the selected slot's panels are shown here.
 */
class ConquestRecruitment : Script {

    init {
        playerSpawn {
            ensureSquad()
        }

        objectOperate("Recruit", "conquest_recruitment_blackboard") {
            open("conquest_recruitment")
        }

        npcOperate("Recruit", "knight_dorian_pest_control") {
            open("conquest_recruitment")
        }

        interfaceOpened("conquest_recruitment") {
            set("conquest_recruit_slot", 0)
            set("conquest_recruit_command_slot", 0)
            showPage(commands = false)
            interfaces.sendVisibility("conquest_recruitment", "no_troop_layer", true)
            interfaces.sendVisibility("conquest_recruitment", "troop_list", false)
            interfaces.sendVisibility("conquest_recruitment", "troop_details", false)
            interfaces.sendVisibility("conquest_recruitment", "no_command_layer", true)
            interfaces.sendVisibility("conquest_recruitment", "command_list", false)
            interfaces.sendVisibility("conquest_recruitment", "command_details", false)
        }

        interfaceOption("Select Slot", "conquest_recruitment:slot_*") {
            selectSlot(it.component.removePrefix("slot_").toInt())
        }

        interfaceOption(id = "conquest_recruitment:scout,conquest_recruitment:footman,conquest_recruitment:halberdier,conquest_recruitment:archer,conquest_recruitment:mage,conquest_recruitment:knight,conquest_recruitment:champion,conquest_recruitment:no_troop") {
            recruit(if (it.component == "no_troop") "none" else it.component)
        }

        interfaceOption("Select Slot", "conquest_recruitment:command_slot_*") {
            selectCommandSlot(it.component.removePrefix("command_slot_").toInt())
        }

        interfaceOption(id = "conquest_recruitment:battle_cry,conquest_recruitment:stoicism,conquest_recruitment:regenerate,conquest_recruitment:bombard,conquest_recruitment:charge,conquest_recruitment:chastise,conquest_recruitment:vigilance,conquest_recruitment:shield_wall,conquest_recruitment:winds_of_fate,conquest_recruitment:no_command") {
            pickCommand(if (it.component == "no_command") "none" else it.component)
        }

        interfaceOption("Select Commands", "conquest_recruitment:select_commands") {
            showPage(commands = true)
        }

        interfaceOption("Select Troops", "conquest_recruitment:select_troops") {
            showPage(commands = false)
        }

        interfaceOption("Reset Troops", "conquest_recruitment:reset_troops") {
            for (slot in 1..10) {
                set("conquest_troop_$slot", "none")
                set("conquest_position_$slot", 0)
            }
            updateResources()
            selectSlot(get("conquest_recruit_slot", 0))
        }

        interfaceOption("Reset Commands", "conquest_recruitment:reset_commands") {
            for (slot in 1..4) {
                set("conquest_command_$slot", "none")
            }
            updateResources()
            selectCommandSlot(get("conquest_recruit_command_slot", 0))
        }
    }

    /**
     * Gives players who have never recruited anything the default squad so there is always a setup.
     */
    private fun Player.ensureSquad() {
        val empty = (1..10).all { get("conquest_troop_$it", "none") == "none" } && (1..4).all { get("conquest_command_$it", "none") == "none" }
        if (empty) {
            defaultSquad()
        }
    }

    private fun Player.showPage(commands: Boolean) {
        interfaces.sendVisibility("conquest_recruitment", "troops_page", !commands)
        interfaces.sendVisibility("conquest_recruitment", "commands_page", commands)
    }

    private fun Player.selectSlot(slot: Int) {
        if (slot !in 1..10) {
            return
        }
        set("conquest_recruit_slot", slot)
        interfaces.sendVisibility("conquest_recruitment", "no_troop_layer", false)
        interfaces.sendVisibility("conquest_recruitment", "troop_list", true)
        val troop: String = get("conquest_troop_$slot", "none")
        tick(listOf("scout", "footman", "halberdier", "archer", "mage", "knight", "champion", "no_troop"), if (troop == "none") "no_troop" else troop)
        interfaces.sendVisibility("conquest_recruitment", "troop_details", troop != "none")
        if (troop == "none") {
            return
        }
        val row = Rows.get("conquest_troops.conq_${troop}_dark")
        interfaces.sendText("conquest_recruitment", "troop_name", row.string("name"))
        interfaces.sendText("conquest_recruitment", "movement", "Movement: ${row.int("movement")}")
        interfaces.sendText("conquest_recruitment", "damage", "Damage: ${row.int("damage")}")
        interfaces.sendText("conquest_recruitment", "health", "Health: ${row.int("health")}")
        interfaces.sendText("conquest_recruitment", "range", "Range: ${row.int("range")}")
        interfaces.sendText("conquest_recruitment", "cost", "Cost: ${row.int("cost")}")
    }

    private fun Player.recruit(troop: String) {
        val slot = get("conquest_recruit_slot", 0)
        if (slot == 0) {
            return
        }
        val current: String = get("conquest_troop_$slot", "none")
        if (current == troop) {
            return
        }
        if (troopCost(troop) - troopCost(current) > get("conquest_squad_resources", 1000)) {
            message("You do not have enough resources to recruit that troop.") // TODO proper message
            return
        }
        set("conquest_troop_$slot", troop)
        if (troop == "none") {
            set("conquest_position_$slot", 0)
        }
        updateResources()
        selectSlot(slot)
    }

    private fun Player.selectCommandSlot(slot: Int) {
        if (slot !in 1..4) {
            return
        }
        set("conquest_recruit_command_slot", slot)
        interfaces.sendVisibility("conquest_recruitment", "no_command_layer", false)
        interfaces.sendVisibility("conquest_recruitment", "command_list", true)
        val command: String = get("conquest_command_$slot", "none")
        tick(Tables.get("conquest_commands").rows().map { it.stringId.substringAfterLast(".") } + "no_command", if (command == "none") "no_command" else command)
        interfaces.sendVisibility("conquest_recruitment", "command_details", command != "none")
        if (command == "none") {
            return
        }
        val row = Rows.get("conquest_commands.$command")
        interfaces.sendText("conquest_recruitment", "command_name", row.string("name"))
        interfaces.sendText("conquest_recruitment", "command_description", row.string("description"))
        interfaces.sendText("conquest_recruitment", "command_cooldown", "Cooldown: ${row.int("cooldown")} turns")
        interfaces.sendText("conquest_recruitment", "command_cost", "Cost: ${row.int("cost")}")
    }

    private fun Player.pickCommand(command: String) {
        val slot = get("conquest_recruit_command_slot", 0)
        if (slot == 0) {
            return
        }
        val current: String = get("conquest_command_$slot", "none")
        if (current == command) {
            return
        }
        if (command != "none" && (1..4).any { get("conquest_command_$it", "none") == command }) {
            message("That Command is already in your squad.") // TODO proper message
            return
        }
        if (commandCost(command) - commandCost(current) > get("conquest_squad_resources", 1000)) {
            message("You do not have enough resources to take that Command.") // TODO proper message
            return
        }
        set("conquest_command_$slot", command)
        updateResources()
        selectCommandSlot(slot)
    }

    /**
     * Tick the box of the [selected] option, the client doesn't draw them itself
     */
    private fun Player.tick(options: List<String>, selected: String) {
        for (option in options) {
            interfaces.sendSprite("conquest_recruitment", "${option}_tick", if (option == selected) TICKED else UNTICKED)
        }
    }

    companion object {
        private const val RESOURCES = 1000
        private const val TICKED = 3302
        private const val UNTICKED = 3303

        private fun troopCost(troop: String) = if (troop == "none") 0 else Tables.int("conquest_troops.conq_${troop}_dark.cost")

        private fun commandCost(command: String) = if (command == "none") 0 else Tables.int("conquest_commands.$command.cost")

        private fun Player.updateResources() {
            val troops = (1..10).sumOf { troopCost(get("conquest_troop_$it", "none")) }
            val commands = (1..4).sumOf { commandCost(get("conquest_command_$it", "none")) }
            set("conquest_squad_resources", RESOURCES - troops - commands)
        }

        /**
         * Knight Dorian's default squad and formation.
         */
        fun Player.defaultSquad() {
            for (row in Tables.get("conquest_default_squad").rows()) {
                val slot = row.stringId.substringAfterLast("_")
                set("conquest_troop_$slot", row.string("troop"))
                set("conquest_position_$slot", row.int("position"))
            }
            for (row in Tables.get("conquest_default_commands").rows()) {
                set("conquest_${row.stringId.substringAfterLast(".")}", row.string("command"))
            }
            updateResources()
        }
    }
}

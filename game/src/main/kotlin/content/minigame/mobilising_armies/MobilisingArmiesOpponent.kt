package content.minigame.mobilising_armies

import world.gregs.voidps.engine.entity.character.npc.NPC

/**
 * Stand-in commander for a team nobody is playing, so a battle can be played alone.
 * TODO replace with bot players: seat them in [MobilisingArmiesGame.start] like any other player and delete this
 */
internal object MobilisingArmiesOpponent {

    /**
     * The ten squads the team fields, rows of the mobilising_armies_squads table
     * TODO estimate: an even mix of heavy squads
     */
    fun squads(): List<String> = listOf("dwarf_heavy", "dwarf_heavy", "dwarf_heavy", "dwarf_heavy", "goblin_heavy", "goblin_heavy", "goblin_heavy", "elf_heavy", "elf_heavy", "elf_heavy")

    /**
     * Orders for [colour]'s squads at the start of a round: every idle squad the scenario has no use for attacks the
     * nearest enemy squad
     */
    fun round(game: NPC, colour: String) {
        val enemies = Squads.squads(game).filter { it["mobilising_armies_team", ""] != colour }
        for (squad in Squads.squads(game, colour)) {
            if (squad["mobilising_armies_order", "idle"] != "idle" || SpecialUnits.distracted(squad)) {
                continue
            }
            if (MobilisingArmiesGame.scenarios[game["mobilising_armies_scenario", ""]]?.opponent(game, colour, squad) == true) {
                continue
            }
            val target = enemies.minByOrNull { it.tile.distanceTo(squad.tile) } ?: return
            Squads.attack(squad, target)
        }
    }
}

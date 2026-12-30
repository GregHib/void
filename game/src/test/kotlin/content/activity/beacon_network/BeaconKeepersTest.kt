package content.activity.beacon_network

import WorldTest
import npcOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.Tile
import kotlin.test.assertNotNull

class BeaconKeepersTest : WorldTest() {
    override var loadNpcs: Boolean = true

    @Test
    fun `Every keeper can be spoken to from their beacon`() {
        for ((beacon, tile) in mapOf(
            "beacon_river_salve" to Tile(3395, 3467),
            "beacon_rag_and_bone_man" to Tile(3344, 3509),
            "beacon_jolly_boar_inn" to Tile(3279, 3524),
            "beacon_varrock_palace" to Tile(3237, 3526),
            "beacon_grand_exchange" to Tile(3171, 3535),
            "beacon_edgeville" to Tile(3088, 3515),
            "beacon_monastery" to Tile(3035, 3517),
            "beacon_goblin_village" to Tile(2969, 3515),
            "beacon_burthorpe" to Tile(2941, 3564),
            "beacon_death_plateau" to Tile(2947, 3623),
            "beacon_trollheim" to Tile(2939, 3679),
            "beacon_god_wars" to Tile(2938, 3772),
        )) {
            val npc: NPC = NPCs.find(tile.regionLevel, Tables.npc("beacons.$beacon.keeper"))
            val player = createPlayer(tile)
            player.levels.set(Skill.Summoning, 99)
            player["all_fired_up"] = "completed"
            player.npcOption(npc, if (npc.id == "squire_fyre_silvarea") "Talk-To" else "Talk-to")
            var ticks = 0
            while (player.dialogue == null && ticks++ < 20) {
                tick()
            }
            assertNotNull(player.dialogue, "$beacon ${npc.tile} ${player.tile}")
        }
    }
}

package content.area.fremennik_province.miscellania

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.random

/**
 * Helping subjects with their work raises approval. Anything gathered on the islands goes straight to the subject
 * doing that job, so doesn't need any inventory space.
 *
 * https://runescape.wiki/w/Throne_of_Miscellania?oldid=3770621#Gaining_the_public's_support
 */
class KingdomHelp : Script {

    companion object {
        /**
         * Given in place of the usual amount.
         * TODO the wiki only says it's "negligible" and "a fraction of an experience point"
         */
        const val EXPERIENCE = 0.1

        /**
         * Whether [item] would be given to a subject if gathered where the player is
         */
        fun donates(player: Player, item: String): Boolean = resource(player, item) != null

        /**
         * Whether the subject who'd be given [item] stops the player from gathering it
         */
        fun refused(player: Player, item: String): Boolean {
            return refused(player, resource(player, item) ?: return false)
        }

        fun refused(player: Player, work: RowDefinition): Boolean {
            val subject = work.npc("subject")
            Kingdom.update(player)
            if (!(if (work.bool("etceteria")) Kingdom.etceteria(player) else Kingdom.regent(player))) {
                player.queue("kingdom_refusal") {
                    npc<Angry>(subject, work.string("refusal"))
                }
                return true
            }
            if (Kingdom.approval(player) >= Kingdom.MAX_APPROVAL) {
                player.queue("kingdom_refusal") {
                    npc<Happy>(subject, "Don't trouble yourself further, Your Highness, you've already done so much!")
                }
                return true
            }
            if (player["kingdom_points", 0] >= Kingdom.MAX_POINTS) {
                player.queue("kingdom_refusal") {
                    npc<Neutral>(subject, "The storerooms are full, your Highness. You should talk to Advisor Ghrim to collect what we've gathered for you.")
                }
                return true
            }
            return false
        }

        fun donate(player: Player, item: String): Boolean {
            val resource = resource(player, item) ?: return false
            player.message(resource.string("message"))
            if (random.nextInt(100) < resource.int("chance")) {
                thank(player, resource, resource.int("points"))
            }
            return true
        }

        fun thank(player: Player, work: RowDefinition, points: Int) {
            Kingdom.changeApproval(player, points)
            NPCs.findOrNull(player.tile.regionLevel, work.npc("subject"))?.say("Thanks!")
        }

        private fun resource(player: Player, item: String): RowDefinition? {
            if (player.tile !in Areas["miscellania"]) {
                return null
            }
            return Rows.getOrNull("kingdom_help.$item")
        }
    }
}

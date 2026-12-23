package content.area.troll_country.god_wars_dungeon.zaros

import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.busy
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.cast
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.players
import content.area.troll_country.god_wars_dungeon.zaros.Nex.Companion.voice
import content.area.troll_country.god_wars_dungeon.zaros.NexSmoke.Companion.STUN_TICKS
import content.area.troll_country.god_wars_dungeon.zaros.NexSmoke.Companion.disablePrayers
import content.entity.combat.hit.directHit
import content.entity.combat.hit.hit
import content.entity.effect.freeze
import content.entity.effect.stun
import content.entity.effect.stunned
import content.skill.prayer.protectMagic
import org.rsmod.game.pathfinder.StepValidator
import org.rsmod.game.pathfinder.collision.CollisionStrategies
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.map.collision.canFit
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

class NexIce(val steps: StepValidator) : Script {

    init {
        npcAttack("nex", "ice") { target ->
            // e.g. 30, 7 and 1: https://youtu.be/K4wxNdm3NK8?t=374
            cast(this, target, "nex_ice", "nex_ice_travel", "ice_burst_impact", falloff = 0.5)
        }

        npcCombatAttack("nex") { (target, damage, _, _, spell) ->
            if (spell != "nex_ice" || damage <= 0) {
                return@npcCombatAttack
            }
            // https://runescape.wiki/w/Nex?oldid=4463733
            target.levels.drain(Skill.Prayer, damage / 50)
            // Protecting from magic stops it, otherwise it lasts for "over 15 seconds"
            // https://web.archive.org/web/20121213005540/http://www.tip.it/runescape/pages/view/ancient_prison.htm
            if (!target.protectMagic()) {
                target.gfx("ice_barrage_impact", 60)
                freeze(target, 26)
            }
        }

        npcAttack("nex", "containment") {
            voice("nex_contain_this")
            contain(this)
        }

        npcAttack("nex", "ice_prison") {
            voice("nex_die_now_in_prison")
            imprison(this, players().random(random))
        }

        objectOperate("Attack", "nex_prison_stalagmite") { (target) ->
            if (stunned) {
                return@objectOperate
            }
            // One is enough to free whoever is trapped, they still have to leave before the rest shatter
            // https://web.archive.org/web/20121213005540/http://www.tip.it/runescape/pages/view/ancient_prison.htm
            anim("human_punch")
            delay(1)
            target.remove()
            // https://youtu.be/jR3ADttmSwM?t=188
            message("You managed to destroy the icicle!")
            for (player in players()) {
                if (player.tile.within(target.tile, 1) && player["nex_imprisoned", false]) {
                    release(player)
                    // There's no way past a corner by itself, so the ones beside it go too
                    // TODO only a side was seen being broken, how corners were handled isn't known
                    for (tile in listOf(Tile(target.tile.x, player.tile.y), Tile(player.tile.x, target.tile.y))) {
                        GameObjects.findOrNull(tile, "nex_prison_stalagmite")?.remove()
                    }
                }
            }
        }
    }

    /**
     * Stalagmites all around her five ticks later, one tile thick with only her in the middle
     * https://youtu.be/K4wxNdm3NK8?t=352
     */
    private fun contain(nex: NPC) {
        busy(nex, 8)
        val ring = nex.tile.add(-1, -1).toCuboid(5, 5).filter { it !in nex.tile.toCuboid(3, 3) }
        nex.queue("nex_containment", 5) {
            for (player in players()) {
                if (player.tile !in ring) {
                    continue
                }
                // Not a regular hit as the client won't play this over a block
                // e.g. 28, 158 and 342: https://youtu.be/vpDWORQvtDE?t=231
                // https://runescape.wiki/w/Nex?oldid=4463733
                player.directHit(nex, random.nextInt(351))
                player.anim("nex_spiked", override = true)
                player.steps.clear()
                player.message("The icicles spike you to the spot!")
                nex.stun(player, STUN_TICKS, delay = false, message = false)
                disablePrayers(player, 8)
            }
            for (tile in ring) {
                grow("nex_containment_stalagmite", tile, 8)
            }
        }
    }

    /**
     * Surrounds the target for nine ticks, hurting them badly if nobody has broken them out by the end
     * https://youtu.be/K4wxNdm3NK8?t=327
     */
    private fun imprison(nex: NPC, target: Player) {
        nex.queue("nex_ice_prison", 3) {
            if (target.dead || target.tile !in Areas["nex_chamber"]) {
                return@queue
            }
            val centre = target.tile
            target.steps.clear()
            // Anyone else standing where they form is hurt
            // https://runescape.wiki/w/Nex?oldid=3832207
            for (player in players()) {
                if (player.tile != centre && player.tile.within(centre, 1)) {
                    player.directHit(nex, random.nextInt(351)) // TODO amount isn't known, this is the same as containment
                }
            }
            for (tile in centre.toCuboid(1)) {
                if (tile != centre) {
                    grow("nex_prison_stalagmite", tile, 9)
                }
            }
            // https://web.archive.org/web/20121213005540/http://www.tip.it/runescape/pages/view/ancient_prison.htm
            nex.stun(target, 8, delay = false, message = false)
            disablePrayers(target, 8)
            target["nex_imprisoned"] = true
            nex.queue("nex_ice_prison_end", 8) {
                target.clear("nex_imprisoned")
                if (target.tile == centre) {
                    // e.g. 620 and 624: https://youtu.be/vpDWORQvtDE?t=233
                    // https://runescape.wiki/w/Nex?oldid=3832207
                    target.message("The centre of the ice prison freezes you to the bone!")
                    nex.hit(target, offensiveType = "damage", delay = 0, damage = random.nextInt(500, 851))
                }
            }
        }
    }

    private fun release(player: Player) {
        player.clear("nex_imprisoned")
        player.stop("stunned")
        player.stop("frozen")
        player.stop("movement_delay")
    }

    private fun grow(id: String, tile: Tile, ticks: Int) {
        if (tile in Areas["nex_chamber"] && steps.canFit(tile, CollisionStrategies.Normal, 1, 0)) {
            GameObjects.add(id, tile, ticks = ticks)
        }
    }
}

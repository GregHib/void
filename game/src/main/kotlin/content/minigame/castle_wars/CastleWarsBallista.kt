package content.minigame.castle_wars

import content.entity.combat.Combat
import content.entity.combat.hit.directHit
import content.entity.gfx.areaGfx
import content.entity.player.bank.bank
import content.skill.melee.weapon.attackRange
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.math.abs

/**
 * Ballistas are set up on the "Ballista platform" objects dotted around the arena using the parts bought from Lanthus.
 * Operators load ammo, rotate the ballista and fire it at the first enemy in its line of fire,
 * enemies can attack and destroy it.
 */
class CastleWarsBallista : Script {

    init {
        objectOperate("Setup", "castle_wars_ballista_dummy") { (target) ->
            val team = capeTeam()
            if (team == null) {
                message("You can only set up a ballista during a game of Castle Wars.")
                return@objectOperate
            }
            if (NPCs.at(target.tile).any { it.id.startsWith("castle_wars_ballista_") }) {
                message("There is already a ballista set up here.") // TODO proper message
                return@objectOperate
            }
            if (parts.any { !inventory.contains(it) }) {
                // https://youtu.be/sbSTrMo0EPA?t=147
                message("You need all four parts to the ballista to assemble it (base, bolt stack, bow, chamber), plus some ballista ammo.")
                return@objectOperate
            }
            for (part in parts) {
                inventory.remove(part)
            }
            anim("castle_wars_player_place_ballista")
            val ballista = NPCs.add("castle_wars_ballista_$team", target.tile)
            ballista["ballista_owner"] = accountName
            ballista.anim("castle_wars_ballista_setup")
            ballista.face(Direction.NORTH)
        }

        // Attacking your own team's ballista fires it, the other team's is attacked as normal
        npcOperate("Attack", "castle_wars_ballista_*") {
            if (!fire(this, it.target)) {
                it.replace { Combat.combat(this, it.target) }
            }
        }

        npcApproach("Attack", "castle_wars_ballista_*") {
            if (fire(this, it.target)) {
                return@npcApproach
            }
            if (attackRange != 1) {
                approachRange(attackRange, update = false)
            } else {
                approachRange(null, update = true)
            }
            it.replace { Combat.combat(this, it.target) }
        }

        npcOperate("Rotate", "castle_wars_ballista_*") { (target) ->
            if (!sameTeam(target)) {
                message("You can't operate the other team's ballista.")
                return@npcOperate
            }

            val next = (target["ballista_direction", 0] + 1) % Direction.clockwise.size
            target["ballista_direction"] = next
            target.face(Direction.clockwise[next])
        }

        npcOperate("Load", "castle_wars_ballista_*") { (target) ->
            load(target)
        }

        itemOnNPCOperate("ballista_ammo", "castle_wars_ballista_*") { (target) ->
            load(target)
        }

        npcOperate("Check-ammo", "castle_wars_ballista_*") { (target) ->
            message("The ballista has ${target["ballista_ammo", 0]} ammo loaded.")
        }

        npcOperate("Remove", "castle_wars_ballista_*") { (target) ->
            if (!sameTeam(target)) {
                message("You can't remove the other team's ballista.")
                return@npcOperate
            }
            val ammo: Int = target["ballista_ammo", 0]
            if (inventory.spaces < parts.size + if (ammo > 0) 1 else 0) {
                message("You don't have enough inventory space.")
                return@npcOperate
            }
            for (part in parts) {
                inventory.add(part)
            }
            if (ammo > 0) {
                inventory.add("ballista_ammo", ammo)
            }
            NPCs.remove(target)
        }
    }

    private fun Player.load(target: NPC) {
        if (!sameTeam(target)) {
            message("You can't operate the other team's ballista.")
            return
        }
        val loaded: Int = target["ballista_ammo", 0]
        val amount = minOf(inventory.count("ballista_ammo"), MAX_AMMO - loaded)
        if (inventory.count("ballista_ammo") == 0) {
            message("You don't have any ballista ammo to load.")
            return
        }
        if (amount <= 0) {
            message("The ballista is already full.")
            return
        }
        if (inventory.remove("ballista_ammo", amount)) {
            target["ballista_ammo"] = loaded + amount
            message("You load $amount ammo into the ballista.")
        }
    }

    private fun Player.capeTeam(): String? = equipped(EquipSlot.Cape).id.removeSuffix("_cloak_castle_wars").takeIf { it == "saradomin" || it == "zamorak" }

    private fun Player.sameTeam(ballista: NPC) = capeTeam() == ballista.id.removePrefix("castle_wars_ballista_")

    /**
     * Used by the generic attack option, a player attacking their own team's ballista fires it instead
     * @return true if [ballista] belongs to [player]'s team and the attack has been handled
     * https://youtu.be/azq3rwvrSGs?t=1069
     */
    fun fire(player: Player, ballista: NPC): Boolean {
        if (!ballista.id.startsWith("castle_wars_ballista_") || !player.sameTeam(ballista)) {
            return false
        }
        if (ballista.get<String>("ballista_owner") != player.accountName) {
            player.message("Only the owner of the ballista can fire it.") // TODO proper message
            return true
        }
        val ammo: Int = ballista["ballista_ammo", 0]
        if (ammo <= 0) {
            player.message("The ballista has no ammo loaded.")
            return true
        }
        if (GameLoop.tick < ballista["ballista_ready", 0]) {
            player.message("The ballista is still reloading.")
            return true
        }
        ballista["ballista_ammo"] = ammo - 1
        ballista["ballista_ready"] = GameLoop.tick + RELOAD_TICKS
        ballista.anim("castle_wars_ballista_fire")
        val team = ballista.id.removePrefix("castle_wars_ballista_")
        val direction = Direction.clockwise[ballista["ballista_direction", 0]]
        val hit = findTarget(ballista, team, direction)
        if (hit == null) {
            player.message("The ballista fires and misses everything.")
            return true
        }
        areaGfx("castle_wars_catapult_impact", hit.tile) // TODO projectile + hit gfx
        when (hit) {
            is Player -> hit.directHit(random.nextInt(MAX_DAMAGE + 1), source = player)
            is NPC -> if (hit.id.startsWith("castle_wars_ballista_")) {
                hit.directHit(random.nextInt(MAX_DAMAGE + 1), source = player)
            } else {
                NPCs.remove(hit)
            }
            else -> {}
        }
        return true
    }

    /**
     * The closest enemy player, barricade or ballista in the cone in front of [ballista], which widens with distance.
     */
    private fun findTarget(ballista: NPC, team: String, direction: Direction): Character? {
        val dx = direction.delta.x
        val dy = direction.delta.y
        val origin = ballista.tile.add(if (dx > 0) 1 else 0, if (dy > 0) 1 else 0)
        return if (dx == 0 || dy == 0) {
            findInCone(origin, team, dx, dy)
        } else {
            findInDiagonalCone(origin, team, dx, dy)
        }
    }

    private fun findInCone(origin: Tile, team: String, dx: Int, dy: Int): Character? {
        for (step in 1..RANGE) {
            val spread = step / 2 + 1
            // Sideways offsets sorted from the centre of the ballista outwards
            val offsets = (-spread..spread + 1).sortedBy { abs(it * 2 - 1) }
            for (offset in offsets) {
                val target = targetAt(origin.add(dx * step - dy * offset, dy * step + dx * offset), team)
                if (target != null) {
                    return target
                }
            }
        }
        return null
    }

    private fun findInDiagonalCone(origin: Tile, team: String, dx: Int, dy: Int): Character? {
        val offsets = (1..RANGE).flatMap { x -> (1..RANGE).map { y -> x to y } }
            .filter { (x, y) -> abs(x - y) <= maxOf(x, y) / 2 + 1 }
            .sortedWith(compareBy({ maxOf(it.first, it.second) }, { abs(it.first - it.second) }))
        for ((x, y) in offsets) {
            val target = targetAt(origin.add(dx * x, dy * y), team)
            if (target != null) {
                return target
            }
        }
        return null
    }

    private fun targetAt(tile: Tile, team: String): Character? {
        val player = Players.at(tile).firstOrNull { !it.dead && CastleWars.playingTeam(it).let { side -> side != null && side != team } }
        return player ?: enemyNpc(tile, team)
    }

    private fun enemyNpc(tile: Tile, team: String) = NPCs.at(tile).firstOrNull {
        (it.id.startsWith("castle_wars_barricade_") || it.id.startsWith("castle_wars_ballista_")) && !it.id.contains(team) && !it.dead
    }

    companion object {
        /**
         * Gives every ballista set up in the arena, along with its loaded ammo, back to the player who set it up
         * Items go to the bank when the inventory is full, and are lost if the owner is offline
         */
        fun returnAll() {
            for (ballista in NPCs.filter { it.id.startsWith("castle_wars_ballista_") }.toList()) {
                val owner: String? = ballista["ballista_owner"]
                val player = Players.firstOrNull { it.accountName == owner }
                NPCs.remove(ballista)
                if (player == null) {
                    continue
                }
                val ammo: Int = ballista["ballista_ammo", 0]
                for (part in parts) {
                    player.give(part, 1)
                }
                if (ammo > 0) {
                    player.give("ballista_ammo", ammo)
                }
            }
        }

        private fun Player.give(item: String, amount: Int) {
            if (!inventory.add(item, amount)) {
                bank.add(item, amount)
            }
        }

        private const val MAX_AMMO = 100
        private const val RANGE = 12
        private const val MAX_DAMAGE = 250
        private const val RELOAD_TICKS = 4
        private val parts = listOf("ballista_base", "ballista_bolt_stack", "ballista_bow", "ballista_chamber")
    }
}

package content.minigame.fist_of_guthix

import content.entity.combat.hit.directHit
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHint
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.encode.HintType
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

/**
 * Stone dispensers, tele-orbs and the four houses only the hunted can hide in
 */
class FogArena : Script {

    init {
        objectOperate("Take-stone", "fist_of_guthix_stone_dispenser") {
            val match = fogMatch ?: return@objectOperate
            if (!match.isHunted(this)) {
                message("Only the hunted can take a stone.") // TODO proper message
                return@objectOperate
            }
            if (FogSupplies.hasStone(this)) {
                message("You already have a stone.") // TODO proper message
                return@objectOperate
            }
            if (!inventory.add(FogSupplies.stone(match.hunted.charges))) {
                message("You don't have enough inventory space to take a stone.") // TODO proper message
                return@objectOperate
            }
            anim("take")
            message("You take a magical stone from the dispenser.")
        }

        objectOperate("Pass", "fist_of_guthix_barrier") { (target) ->
            pass(target)
        }

        objectOperate("Enter", "fist_of_guthix_portal") {
            enterPortal()
        }

        itemOption("Teleport", "tele_orb") {
            breakOrb(it.slot)
        }
    }

    private suspend fun Player.pass(barrier: GameObject) {
        val match = fogMatch ?: return
        val round = match.round
        val side = match.side(this)
        // Barriers are on the outside of the doorway
        val outside = barrier.tile
        val inside = INSIDE.map { outside.add(it.first, it.second) }.first { house(it) != null }
        if (side.house != null) {
            barrier.anim("fist_of_guthix_barrier_pass")
            walkOverDelay(outside)
            if (match.round == round && match.stage == FogStage.Hunt) {
                leaveHouse(match, side)
            }
            return
        }
        if (!match.isHunted(this)) {
            message("Only the hunted can enter the houses.") // TODO proper message
            return
        }
        if (match.stage != FogStage.Hunt) {
            return
        }
        if (hasClock("fist_of_guthix_house_delay")) {
            // https://youtu.be/suDefmvoGrI?t=457
            message("You have recently left a portal house and have to wait a while before going through the barrier again.")
            return
        }
        if (tile != outside) {
            walkOverDelay(outside)
            if (match.round != round || match.stage != FogStage.Hunt || dead) {
                return
            }
        }
        barrier.anim("fist_of_guthix_barrier_pass")
        walkOverDelay(inside)
        if (match.round != round || match.stage != FogStage.Hunt || dead) {
            return
        }
        enterHouse(match, side, house(inside))
        message("You feel some of your life drain as you enter through the barrier.")
        directHit(ENTRY_DAMAGE.random(random))
    }

    private suspend fun Player.enterPortal() {
        val match = fogMatch ?: return
        val round = match.round
        val side = match.side(this)
        val house = side.house ?: return
        if (side.charges < PORTAL_COST) {
            message("You don't have enough charges to use the portal.") // TODO proper message
            return
        }
        side.charges -= PORTAL_COST
        match.refreshCharges()
        anim("fist_of_guthix_portal_enter")
        gfx("fist_of_guthix_portal_enter")
        delay(3)
        if (match.round != round || match.stage != FogStage.Hunt || dead) {
            return
        }
        if (random.nextDouble() < PORTAL_SUCCESS) {
            val destination = Areas.tagged("fist_of_guthix_house").filter { it.name != house }.random(random)
            side.house = destination.name
            tele(destination.area.random(this) ?: return)
        } else {
            leaveHouse(match, side)
            tele(outdoors())
            // https://youtu.be/R5FhT4vKgHY?t=337
            message("The ancient teleport fails and you find yourself back out in the arena.")
        }
        anim("fist_of_guthix_portal_exit")
        gfx("fist_of_guthix_portal_exit")
    }

    /**
     * Somewhere between the houses
     */
    private fun Player.outdoors(): Tile {
        repeat(20) {
            val tile = Areas["fist_of_guthix_charge_21"].random(this)
            if (tile != null && house(tile) == null) {
                return tile
            }
        }
        return Areas["fist_of_guthix_centre"].random()
    }

    private suspend fun Player.breakOrb(slot: Int) {
        val match = fogMatch
        if (match == null || match.stage == FogStage.Countdown) {
            message("You should save it for when you really need it.")
            return
        }
        if (match.stage != FogStage.Hunt) {
            message("The round is ending, so there is no point in using that now.")
            return
        }
        val round = match.round
        if (!inventory.remove(slot, "tele_orb")) {
            return
        }
        mode = EmptyMode
        steps.clear()
        anim("tele_orb_break")
        gfx("tele_orb_break")
        delay(3)
        if (match.round != round || match.stage != FogStage.Hunt || dead) {
            return
        }
        val side = match.side(this)
        if (side.house != null) {
            leaveHouse(match, side)
        }
        tele(Areas["fist_of_guthix_centre"].random(this) ?: return)
        anim("tele_orb_arrive")
        gfx("tele_orb_arrive")
        message("You teleport to the centre of the arena.")
    }

    /**
     * Those inside can't be seen or attacked by anyone
     */
    private fun Player.enterHouse(match: FogMatch, side: FogSide, house: String?) {
        side.house = house
        side.houseTicks = 0
        unseen = true
        val hunter = match.opponent(this)
        hunter.clearHint(HintType.PLAYER)
        if (hunter.mode is CombatMovement || hunter.mode is Follow) {
            hunter.mode = EmptyMode
        }
    }

    private fun Player.leaveHouse(match: FogMatch, side: FogSide) {
        side.house = null
        unseen = false
        start("fist_of_guthix_house_delay", REENTRY_TICKS)
        match.opponent(this).markHint(this)
    }

    private fun house(tile: Tile): String? = Areas.tagged("fist_of_guthix_house").firstOrNull { tile in it.area }?.name

    private companion object {
        val INSIDE = listOf(0 to 1, 1 to 0, 0 to -1, -1 to 0)
        val REENTRY_TICKS = TimeUnit.SECONDS.toTicks(20)

        // https://youtu.be/suDefmvoGrI?t=408
        val ENTRY_DAMAGE = listOf(40, 50)
        const val PORTAL_COST = 20

        // https://runescape.wiki/w/Fist_of_Guthix?oldid=5080457
        const val PORTAL_SUCCESS = 0.9
    }
}

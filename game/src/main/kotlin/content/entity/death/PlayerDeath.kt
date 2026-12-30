package content.entity.death

import content.area.misthalin.lumbridge.church.Gravestone
import content.area.wilderness.inFullPvp
import content.area.wilderness.inMultiCombat
import content.bot.isBot
import content.entity.combat.*
import content.entity.combat.Target
import content.entity.combat.hit.directHit
import content.entity.gfx.areaGfx
import content.entity.player.combat.special.MAX_SPECIAL_ATTACK
import content.entity.player.combat.special.specialAttackEnergy
import content.entity.player.effect.energy.MAX_RUN_ENERGY
import content.entity.player.effect.energy.runEnergy
import content.entity.player.equip.DragonfireShield
import content.entity.player.inv.item.tradeable
import content.entity.player.kept.ItemsKeptOnDeath
import content.entity.player.logEvent
import content.entity.proj.shoot
import content.minigame.clan_wars.ClanWarStage
import content.minigame.clan_wars.clanWar
import content.minigame.clan_wars.losesItemsInWar
import content.quest.instance
import content.quest.instanceLogout
import content.skill.prayer.getActivePrayerVarKey
import content.skill.prayer.praying
import content.skill.summoning.dismissFamiliar
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHinted
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.Death
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.isAdmin
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.inv.*
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.SetCharge.setCharge
import world.gregs.voidps.engine.map.Spiral
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

class PlayerDeath : Script {

    val respawnTile: Tile
        get() = Tile(Settings["world.home.x", 0], Settings["world.home.y", 0], Settings["world.home.level", 0])

    init {
        levelChanged(Skill.Constitution) { _, _, to ->
            if (to > 0 || queue.contains("death")) {
                return@levelChanged
            }
            dead = true
            val onDeath = Death.killed(this@levelChanged)
            strongQueue("death") {
                steps.clear()
                val killer = killer(this)
                AuditLog.event(this, "died", tile, killer)
                if (killer is Player) {
                    killer.logEvent("I killed $name.", "I killed the player $name.")
                }
                while (true) {
                    instructions.tryReceive().getOrNull() ?: break
                }
                val tile = tile.copy()
                set("death_tile", tile)
                deathPrayers(this)
                message("Oh dear, you are dead!")
                anim("human_death")
                queue.clear()
                clearHinted()
                delay(5)
                clearAnim()
                attackers.clear()
                damageDealers.clear()
                jingle("death")
                // Before its timer stops, which would remove it without dropping what it's carrying where it stands
                dismissFamiliar()
                timers.stopAll()
                softTimers.stopAll()
                clear(getActivePrayerVarKey())
                if (onDeath.dropItems) {
                    dropItems(this, killer, dropTile(this, killer, onDeath, tile))
                }
                levels.clear()
                runEnergy = MAX_RUN_ENERGY
                specialAttackEnergy = MAX_SPECIAL_ATTACK
                if (onDeath.teleport != null) {
                    tele(onDeath.teleport!!)
                } else {
                    tele(respawnTile)
                }
                face(Direction.SOUTH, update = false)
                dead = false
            }
        }
    }

    // TODO get correct graphic heights, delays and curves

    /**
     * The player is already flagged as dead by the time these go off, which stops them from attacking or damaging anyone
     */
    fun deathPrayers(source: Player) {
        if (!source.praying("retribution") && !source.praying("wrath")) {
            return
        }
        source.dead = false
        try {
            retribution(source)
            wrath(source)
        } finally {
            source.dead = true
        }
    }

    fun retribution(source: Player) {
        if (!source.praying("retribution")) {
            return
        }
        source.gfx("retribution")
        val maxHit = (source.levels.get(Skill.Prayer) * 2.5).toInt()
        val target = source.target
        for (direction in Direction.all) {
            val tile = source.tile.add(direction)
            if (source.inMultiCombat) {
                hitCharacters(tile, source, maxHit)
            } else if (target?.tile == tile) {
                target.directHit(source, random.nextInt(maxHit))
            }
            source.shoot("retribution_splash", tile, height = 30, endHeight = 30)
        }
    }

    fun wrath(source: Player) {
        if (!source.praying("wrath")) {
            return
        }
        source.gfx("wrath")
        for (direction in Direction.all) {
            val inner = source.tile.add(direction)
            val outer = inner.add(direction)
            source.shoot("wrath_shoot", outer, height = 10, endHeight = 0)
            if (direction.isDiagonal()) {
                areaGfx("wrath_splash", inner, delay = 30)
            }
            areaGfx("wrath_splash", outer, delay = 10)
        }
        val maxHit = (source.levels.getMax(Skill.Prayer) * 2.5).toInt()
        if (source.inMultiCombat) {
            for (tile in Spiral.spiral(source.tile, 5)) {
                hitCharacters(tile, source, maxHit)
            }
        } else {
            val target = source.target ?: return
            if (source.tile.distanceTo(target.tile) <= 2) {
                target.directHit(source, random.nextInt(maxHit))
            }
        }
    }

    fun hitCharacters(tile: Tile, source: Player, maxHit: Int) {
        for (player in Players.at(tile)) {
            if (Target.attackable(source, player)) {
                player.directHit(source, random.nextInt(maxHit))
            }
        }
        for (npc in NPCs.at(tile)) {
            if (Target.attackable(source, npc)) {
                npc.directHit(source, random.nextInt(maxHit))
            }
        }
    }

    companion object {
        /**
         * Who killed [player], a familiar's kill is credited to its owner so they get the loot
         */
        fun killer(player: Player): Character? {
            val killer = player.killer
            if (killer is NPC && killer.ownerIndex != -1) {
                return Players.indexed(killer.ownerIndex)
            }
            return killer
        }

        /**
         * Where the items of [player] are dropped after dying at [tile]
         */
        fun dropTile(player: Player, killer: Character?, death: Death.OnDeath, tile: Tile): Tile = when {
            // Instance exit tile only applies while actually inside one; a leftover
            // value would send the grave and every dropped item to that old tile.
            player.instance() != null -> player.instanceLogout() ?: tile
            // TODO unverified, nobody can get back to the arena once the last kill has ended the war
            killer is Player && player.clanWar?.stage == ClanWarStage.Finished -> death.teleport ?: tile
            else -> tile
        }

        fun dropItems(player: Player, killer: Character?, tile: Tile) {
            if (player.isAdmin()) {
                return
            }
            if (!Settings["combat.dropItemsOnDeath", true]) {
                return
            }
            val items = ItemsKeptOnDeath.getAllOrdered(player)
            val kept = ItemsKeptOnDeath.kept(player, items)

            // Remove kept so they aren't dropped
            for (item in kept) {
                if (player.inventory.remove(item.id, item.amount) || player.equipment.remove(item.id, item.amount)) {
                    continue
                }
            }

            // Only the shields being dropped lose their charges, a protected one stays charged
            DragonfireShield.releaseCharges(player)

            // inFullPvp covers wilderness + the Clan Wars FFA dangerous arena: no grave, drops go to the killer.
            val pvpDrop = player.inFullPvp
            // Spawn grave
            val time = when {
                pvpDrop && killer is Player -> 0
                // Clan wars never have gravestones
                player.losesItemsInWar -> 0
                tile in Areas["corporeal_beasts_lair"] -> TimeUnit.SECONDS.toTicks(210)
                else -> Gravestone.spawn(player, tile)
            }
            // Drop everything
            drop(player, Item("bones"), tile, pvpDrop, killer, time)
            drop(player, player.inventory, tile, pvpDrop, killer, time)
            drop(player, player.equipment, tile, pvpDrop, killer, time)
            // Clear everything
            player.inventory.clear()
            player.equipment.clear()

            // Return kept items
            for (item in kept) {
                AuditLog.event(player, "kept", item)
                val charges = charges(item)
                player.inventory.transaction {
                    val index = add(item.id, item.amount)
                    if (charges != null && index != -1 && !inventory.stackable(item.id)) {
                        setCharge(index, charges)
                    }
                }
            }
        }

        fun drop(player: Player, inventory: Inventory, tile: Tile, inWilderness: Boolean, killer: Character?, time: Int) {
            for (item in inventory.items) {
                if (item.isEmpty()) {
                    continue
                }
                drop(player, item, tile, inWilderness, killer, time)
            }
        }

        fun drop(
            player: Player,
            item: Item,
            tile: Tile,
            inWilderness: Boolean,
            killer: Character?,
            time: Int,
        ) {
            AuditLog.event(player, "lost", item)
            if (inWilderness && killer is Player) {
                // PvP bot kills: drops stay private to the killer until despawn — never revealed to others.
                // Real players keep the standard 180-tick private window before becoming public loot.
                val reveal = if (player.isBot) FloorItems.NEVER else 180
                if (item.tradeable) {
                    FloorItems.add(tile, item.id, item.amount, charges = charges(item) ?: 0, revealTicks = reveal, disappearTicks = 240, owner = killer)
                } else {
                    FloorItems.add(tile, "coins", item.amount * item.def.cost, revealTicks = reveal, disappearTicks = 240, owner = killer)
                }
            } else {
                FloorItems.add(tile, item.id, item.amount, charges = charges(item) ?: 0, revealTicks = time, disappearTicks = time + 60, owner = player)
            }
        }

        /**
         * The charges [item] holds in its amount, which would be lost if only its id and amount were carried over
         */
        private fun charges(item: Item): Int? = if (ItemDefinitions.chargeable(item.def)) item.charges() else null
    }
}

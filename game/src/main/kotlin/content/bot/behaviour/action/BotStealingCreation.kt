package content.bot.behaviour.action

import content.bot.Bot
import content.bot.BotManager
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.bot
import content.bot.isBot
import content.entity.combat.Target
import content.entity.combat.attacker
import content.entity.combat.inCombat
import content.entity.combat.target
import content.entity.combat.underAttack
import content.minigame.stealing_creation.StealingCreation
import content.minigame.stealing_creation.StealingCreationBarriers
import content.minigame.stealing_creation.StealingCreationLobby
import content.skill.magic.spell.SpellRunes
import content.skill.prayer.PrayerConfigs
import content.skill.prayer.getActivePrayerVarKey
import content.skill.prayer.isCurses
import content.skill.prayer.protectMagic
import content.skill.prayer.protectMelee
import content.skill.prayer.protectRange
import content.skill.summoning.beastOfBurdenCapacity
import content.skill.summoning.follower
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.menu
import world.gregs.voidps.engine.client.variable.PlayerVariables
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.AccountManager
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.PrayerDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasMax
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasRequirements
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.item.slot
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.client.instruction.InteractDialogue
import world.gregs.voidps.network.client.instruction.InteractFloorItem
import world.gregs.voidps.network.client.instruction.InteractInterface
import world.gregs.voidps.network.client.instruction.InteractInterfaceObject
import world.gregs.voidps.network.client.instruction.InteractInterfacePlayer
import world.gregs.voidps.network.client.instruction.InteractNPC
import world.gregs.voidps.network.client.instruction.InteractObject
import world.gregs.voidps.network.client.instruction.InteractPlayer
import world.gregs.voidps.network.client.instruction.InterfaceClosedInstruction
import world.gregs.voidps.network.client.instruction.Walk
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

/**
 * Plays a whole game of Stealing Creation, joining the waiting area with the fewest players and going back to it once it's over.
 *
 * Skillers gather the highest class of clay they can, upgrade their tools at the kiln, process the rest and deposit it at their base,
 * building a barrier around where they gather to keep the other team away from it and mending it with any barriers they carry.
 * Player-killers make a weapon and armour for their [style] of melee, ranged or magic first, then hunt the other team's gatherers,
 * picking the pockets of those carrying clay, and break down enemy barriers when there's nobody to fight.
 * A game is played in three parts. For the first half everyone builds up: clay, tools, gear and barriers, fighting only over the best clay.
 * Then player-killers raid together, breaking down one enemy barrier at a time, and in the last minutes everyone hands in what they carry.
 * How much else a bot does depends on the stealingCreation.botDifficulty setting, easy bots only ever fight with melee.
 * https://runescape.wiki/w/Stealing_Creation/Guide?oldid=4623181
 */
data class BotStealingCreation(val role: String, val style: String = "melee") : BotAction {

    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState? {
        val player = bot.player
        // Anything queued waits for the scores to be closed, which would leave the bot standing by the portal for good
        if (player.menu == "stealing_creation_victory") {
            player.closeMenu()
        }
        if (player.delayed || !player.queue.isEmpty()) {
            return BehaviourState.Running
        }
        if (!player.contains("stealing_creation_bot_difficulty")) {
            // Kept on the bot so its reactive actions can check it
            player["stealing_creation_bot_difficulty"] = difficulties.indexOf(Settings["stealingCreation.botDifficulty", "normal"]).coerceAtLeast(0)
        }
        val npc = StealingCreation.controller(player)
        if (npc == null) {
            return outside(bot, world, frame)
        }
        if (!player["stealing_creation_bot_played", false]) {
            player["stealing_creation_bot_played"] = true
            // Simulations pit one team's difficulty against the other's, normal games never set this
            val team = StealingCreation.team(player)
            npc.get<Int>("stealing_creation_bot_difficulty_$team")?.let { player["stealing_creation_bot_difficulty"] = it }
            // The prayer from the waiting pen is switched off on arrival
            player.removeVarbit(player.getActivePrayerVarKey(), "redemption")
            player.removeVarbit(player.getActivePrayerVarKey(), "retribution")
            // Bots with the level for all three deflect curses pray from the ancient book
            val curses = difficulty(player) > 0 && player.hasMax(Skill.Prayer, CURSES_LEVEL)
            player["stealing_creation_bot_curses"] = if (curses) 1 else 0
            player[PrayerConfigs.PRAYERS] = if (curses) "curses" else "normal"
        }
        if (player.hasOpen("stealing_creation_kiln")) {
            return kiln(bot, world)
        }
        // Kept up to date through a fight, so a hurt bot swaps to a blood spell
        if (role == "pk" && style(player) == "magic") {
            // A spell would still be cast with the second weapon in hand
            if (switched(player)) {
                player.clear("autocast")
                player.clear("autocast_spell")
            } else {
                spell(player)?.let { (spell, book) -> ensureAutocast(player, spell, book) }
            }
        }
        if (player["stealing_creation_bot_healing", false]) {
            // Talking to the mystic keeps the bot busy, so the conversation is seen through here
            StealingCreation.team(player)?.let { team -> heal(world, player, npc, team)?.let { return it } }
        }
        // A wall can go up across the way somewhere, which would otherwise be waited on until it falls
        if (player.steps.blocked && player.steps.isNotEmpty()) {
            player.mode = EmptyMode
            player.steps.clear()
        }
        // A barrier is attacked until it falls, which is reconsidered between swings
        if (player.hasClock("stealing_creation_barrier_attack")) {
            player.mode = EmptyMode
        }
        if (bot.mode !is EmptyMode) {
            // Whoever was clicked on has been reached
            player.clear("stealing_creation_bot_target")
            // Collecting carries on until the inventory is full, unless something more pressing comes up
            if (!player["stealing_creation_bot_collecting", false] || !pressing(player, npc)) {
                return BehaviourState.Running
            }
            player.mode = EmptyMode
        }
        player.clear("stealing_creation_bot_collecting")
        // Bots rob once and then fight, so two teams don't stand picking each other's pockets. Counted from the attempt, not the walk to it
        if (player["stealing_creation_bot_robbing", false]) {
            player.clear("stealing_creation_bot_robbing")
            player.start("stealing_creation_bot_stole", STEAL_DELAY)
        }
        equip(bot, world)?.let { return it }
        escape(world, player, npc)?.let { return it }
        // Keeps the best thing carried through a death. Not a reactive row: the pray action can't tell this prayer from the curse of the same name
        if (difficulty(player) > 0 && role == "pk" && player.hasMax(Skill.Prayer, if (player.isCurses()) PROTECT_ITEM_CURSE_LEVEL else PROTECT_ITEM_LEVEL) && player.has(Skill.Prayer, 1)) {
            player.addVarbit(player.getActivePrayerVarKey(), "protect_item")
        }
        wrath(player)
        if (difficulty(player) > 0) {
            loot(world, player, npc)?.let { return it }
        }
        // A familiar that's been given part of a haul is loaded up and sent before anything else
        if (player.follower != null && !player.beastOfBurden.isEmpty()) {
            send(world, player)?.let { return it }
        }
        return if (role == "pk") hunt(bot, world, npc) else gather(bot, world, npc)
    }

    /**
     * Joins a waiting area and stays until a game starts. Bots no longer needed after a game leave the world
     */
    private fun outside(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        val player = bot.player
        // However long it takes for somebody to come
        frame.timeout = 0
        if (player["stealing_creation_bot_played", false]) {
            if (StealingCreationLobby.surplus(bot)) {
                logout(bot)
                return BehaviourState.Success
            }
            forget(player)
        }
        if (bot.mode !is EmptyMode) {
            return BehaviourState.Running
        }
        for (team in listOf("blue", "red")) {
            val index = StealingCreationLobby.waiting(team).indexOf(player)
            if (index == -1) {
                continue
            }
            // Spread out over every other tile, furthest from the stile first, rather than crowding where they climbed in
            if (!player["stealing_creation_bot_spread", false]) {
                player["stealing_creation_bot_spread"] = true
                val slots = Areas["stealing_creation_${team}_lobby"].toList().filter { it.x < PEN_FENCE_X && (it.x + it.y) % 2 == 0 }.sortedBy { it.x }
                val slot = slots[index % slots.size]
                world.execute(player, Walk(slot.x, slot.y))
                // Players of the time lit up the pens with their team's overhead prayer
                val prayer = if (team == "blue") "redemption" else "retribution"
                val level = get<PrayerDefinitions>().getOrNull(prayer)?.level
                if (level != null && player.hasMax(Skill.Prayer, level) && player.has(Skill.Prayer, 1) && !player.isCurses()) {
                    player.addVarbit(player.getActivePrayerVarKey(), prayer)
                }
            }
            return BehaviourState.Running
        }
        // The camp's mystic is asked for a team: whichever is smaller, so nobody is turned away at a stile. He puts bots on one without a word
        val mystic = NPCs.findOrNull(CAMP.regionLevel, "mystic") ?: return BehaviourState.Running
        world.execute(player, InteractNPC(mystic.index, mystic.def(player).options.indexOf("Talk-to") + 1))
        return BehaviourState.Wait(2, BehaviourState.Running)
    }

    /**
     * Clears everything kept from the last game so the next one is played afresh
     */
    private fun forget(player: Player) {
        for (key in (player.variables as PlayerVariables).temp.keys.filter { it.startsWith("stealing_creation_bot_") }) {
            player.clear(key)
        }
        player.clear("autocast")
        player.clear("autocast_spell")
        player[PrayerConfigs.PRAYERS] = "normal"
        // They may have been sent somewhere in the arena just as the game ended
        player.mode = EmptyMode
        player.steps.clear()
    }

    private fun logout(bot: Bot) {
        val player = bot.player
        World.queue("stealing_creation_bot_${player.accountName}") {
            get<BotManager>().remove(bot)
            Script.launch {
                get<AccountManager>().logout(player, true)
            }
        }
    }

    /**
     * Gathers clay, processes it when the inventory fills up and deposits the products in the base
     */
    private fun gather(bot: Bot, world: BotWorld, npc: NPC): BehaviourState {
        val player = bot.player
        val team = StealingCreation.team(player) ?: return BehaviourState.Running
        heal(world, player, npc, team)?.let { return it }
        val clay = clayCount(player)
        if (role != "pk" && threatened(player, npc, team)) {
            if (StealingCreation.safe(player)) {
                val here = StealingCreation.plot(npc, player.tile)
                // Sheltering in the base is a chance to hand in
                if (here == StealingCreation.baseIndex(npc, team) && (clay > 0 || products(player) > 0)) {
                    return deposit(world, player, npc, team)
                }
                // Behind a barrier there's still clay to collect while the attacker waits outside
                val source = GameObjects.at(StealingCreation.plotTile(npc, here).add(3, 3)).firstOrNull { it.def(player).options?.contains("Collect") == true }
                if (source != null && !player.inventory.isFull()) {
                    operate(world, player, source, "Collect")
                    return BehaviourState.Wait(2, BehaviourState.Running)
                }
                return BehaviourState.Wait(5, BehaviourState.Running)
            }
            val shelter = if (difficulty(player) > 0) shelter(player, npc, team) else null
            if (shelter != null) {
                return if (player.tile == shelter || (player["stealing_creation_fog", false] && StealingCreation.plot(npc, shelter) == StealingCreation.plot(npc, player.tile))) BehaviourState.Wait(3, BehaviourState.Running) else goTo(world, player, npc, shelter)
            }
            return if (player.inventory.isEmpty()) goTo(world, player, npc, StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, team)).add(4, 4)) else deposit(world, player, npc, team)
        }
        if (player["stealing_creation_bot_deposit_clay", false]) {
            if (clay == 0) {
                player.clear("stealing_creation_bot_deposit_clay")
            } else {
                return deposit(world, player, npc, team)
            }
        }
        val resource = bestResource(player, npc, team)
        // Barriers go up before anything is taken home, depositing would hand them in too
        if (resource != null && shouldBarrier(player, npc, resource, team)) {
            return buildBarrier(world, player, npc, resource)
        }
        if (role != "pk" && difficulty(player) > 0) {
            val enemy = if (team == "blue") "red" else "blue"
            // Stolen clay scores nothing for gathering, so only better clay than the bot can collect itself is worth it
            val worth = (resource?.let { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) } ?: 0) + 1
            steal(world, player, StealingCreation.players(npc, enemy).filter { it.tile.within(player.tile, STEAL_RADIUS) && Target.attackable(player, it, false) }, worth)?.let { return it }
            if (difficulty(player) == HARD) {
                give(world, player, npc, team)?.let { return it }
            }
        }
        // Nothing carried counts for much once the game ends, so hard bots hand it all in at the last minute
        if (cashIn(player, npc, team)) {
            return deposit(world, player, npc, team)
        }
        // Clay is worth more handed in than spent on barriers once the game is nearly over
        val damaged = if (phase(npc) == END) null else damagedBarrier(player, npc, team)
        if (damaged != null) {
            if (!reach(npc, player, damaged.tile)) {
                return goTo(world, player, npc, damaged.tile)
            }
            operate(world, player, damaged, "Repair")
            return BehaviourState.Wait(2, BehaviourState.Running)
        }
        val products = products(player)
        // Nothing more can be gathered with a full inventory, even one of only supplies
        if ((products > 0 && (clay == 0 || player.inventory.isFull())) || (clay == 0 && player.inventory.isFull())) {
            return deposit(world, player, npc, team)
        }
        if (clay >= CLAY_TO_PROCESS || (clay > 0 && player.inventory.isFull())) {
            return useKiln(world, player, npc)
        }
        // With nothing left in the open, a source the other team has walled off is broken into
        var index = resource ?: return when {
            clay > 0 -> useKiln(world, player, npc)
            else -> walledSource(player, npc, team)?.let { breakIn(world, player, npc, it) } ?: BehaviourState.Wait(10, BehaviourState.Running)
        }
        if ((role != "pk" || builds(npc)) && needsBarrier(player, npc, index)) {
            // Barriers take Construction, so the clay for them is often a lower class than what's being gathered
            val best = (5 downTo 1).first { player.levels.get(Skill.Construction) >= (it - 1) * 20 }
            if ((1..best).any { player.inventory.count("sacred_clay_class_$it") >= BARRIER_COST }) {
                return useKiln(world, player, npc)
            }
            if (StealingCreation.resourceClass(StealingCreation.plotType(npc, index)) > best) {
                index = bestResource(player, npc, team, best) ?: index
            }
        }
        val spot = StealingCreation.plotTile(npc, index).add(3, 3)
        val obj = GameObjects.at(spot).firstOrNull { it.id.startsWith("stealing_creation_") } ?: return BehaviourState.Running
        // A tool first, with the wrong one clay comes a quarter as fast
        if (wantsTool(player, npc, team)) {
            return useKiln(world, player, npc)
        }
        if (!reach(npc, player, spot)) {
            return goTo(world, player, npc, spot)
        }
        operate(world, player, obj, "Collect")
        player["stealing_creation_bot_collecting"] = true
        return BehaviourState.Wait(2, BehaviourState.Running)
    }

    /**
     * Something worth stopping collecting for: time to take the haul home, clay for a tool that would speed it up,
     * or for a player-killer enough clay for a weapon or somebody to fight
     */
    private fun pressing(player: Player, npc: NPC): Boolean {
        val team = StealingCreation.team(player) ?: return false
        if (cashIn(player, npc, team) || wantsTool(player, npc, team)) {
            return true
        }
        if (role != "pk") {
            return false
        }
        // Easy bots too, bare-handed it can take the whole game to fill an inventory
        if (!armed(player)) {
            return clayCount(player) >= PK_CLAY
        }
        val enemy = if (team == "blue") "red" else "blue"
        return StealingCreation.players(npc, enemy).any { it.tile.within(player.tile, HUNT_RADIUS) && (!it["stealing_creation_fog", false] || player["stealing_creation_fog", false]) && Target.attackable(player, it, false) }
    }

    /**
     * Carrying clay that would make a better tool for the source being collected from, with the wrong tool clay comes a quarter as fast
     */
    private fun wantsTool(player: Player, npc: NPC, team: String): Boolean {
        if (difficulty(player) == 0 || (role == "pk" && !armed(player))) {
            return false
        }
        val index = bestResource(player, npc, team) ?: return false
        val type = StealingCreation.plotType(npc, index)
        val skill = resourceSkills[type.substringBeforeLast('_')] ?: return false
        val tool = tools.getValue(skill)
        val held = (5 downTo 1).firstOrNull { player.inventory.contains("${tool}_class_$it") } ?: 0
        return (held + 1..StealingCreation.resourceClass(type)).any {
            player.inventory.contains("sacred_clay_class_$it") && player.levels.get(skill) >= (it - 1) * 20 && canMake(player, tool, (it - 1) * 20)
        }
    }

    /**
     * Class of the tool carried for collecting from a [type] of source, bots stay with the kind they have a tool for
     */
    private fun toolFor(player: Player, type: String): Int {
        val tool = tools[resourceSkills[type.substringBeforeLast('_')]] ?: return 0
        return (5 downTo 1).firstOrNull { player.inventory.contains("${tool}_class_$it") } ?: 0
    }

    /**
     * Gets armed and armoured first, then attacks or pickpockets the nearest enemy, or attacks their barriers when there's nobody to fight
     */
    private fun hunt(bot: Bot, world: BotWorld, npc: NPC): BehaviourState {
        val player = bot.player
        val team = StealingCreation.team(player) ?: return BehaviourState.Running
        // Clay there's nothing to make from is handed in as it is
        if (player["stealing_creation_bot_deposit_clay", false]) {
            if (clayCount(player) == 0) {
                player.clear("stealing_creation_bot_deposit_clay")
            } else {
                return deposit(world, player, npc, team)
            }
        }
        if (!armed(player)) {
            return if (clayCount(player) >= PK_CLAY) useKiln(world, player, npc) else gather(bot, world, npc)
        }
        heal(world, player, npc, team)?.let { return it }
        val phase = phase(npc)
        if (cashIn(player, npc, team)) {
            return deposit(world, player, npc, team, everything = true)
        }
        // A good haul is taken home before it can be lost in the next fight
        if (products(player) >= LOAD) {
            return deposit(world, player, npc, team)
        }
        if (clayCount(player) >= CLAY_TO_PROCESS) {
            return useKiln(world, player, npc)
        }
        if (player.inventory.isFull()) {
            return deposit(world, player, npc, team)
        }
        val enemy = if (team == "blue") "red" else "blue"
        // Players hidden in fog can't be seen from outside it
        val targets = StealingCreation.players(npc, enemy)
            .filter { it.tile.within(player.tile, HUNT_RADIUS) && (!it["stealing_creation_fog", false] || player["stealing_creation_fog", false]) && Target.attackable(player, it, false) && !player.hasClock("stealing_creation_bot_ignore_${it.index}") }
            // Outside the fighting phase only the best clay is worth a fight, and anyone who starts one
            .filter { phase == FIGHT || it.target == player || (phase == BUILD && contested(npc, it.tile)) }
        // Enemies can't be reached from behind the team's own walls
        if (targets.isNotEmpty() && walled(npc, player.tile, team) != -1) {
            return goTo(world, player, npc, targets.minBy { it.tile.distanceTo(player.tile) }.tile)
        }
        // Anyone attacking the bot is fought back before anything else
        val attacker = targets.firstOrNull { it.target == player }
        if (attacker != null) {
            return attack(world, player, attacker)
        }
        // Gatherers carrying clay are worth more robbed than fought
        steal(world, player, targets)?.let { return it }
        // Hard bots gang up: whoever a team-mate is already fighting, weakest first
        val focused = if (difficulty(player) < HARD) emptySet() else StealingCreation.players(npc, team).filter { it != player && it.tile.within(player.tile, HUNT_RADIUS) }.mapNotNull { it.target }.toSet()
        // Whoever carries the most is worth the most, a kill drops it all for the killer
        val target = targets.filter { it.inventory.count >= LOAD }.maxByOrNull { it.inventory.count }
            ?: targets.filter { it in focused }.minByOrNull { it.levels.get(Skill.Constitution) } ?: targets.minByOrNull { it.tile.distanceTo(player.tile) + it.combatLevel() }
        if (target != null) {
            return attack(world, player, target)
        }
        val barrier = if (phase == FIGHT) raid(npc, team, enemy, player) else null
        if (barrier != null) {
            if (!reach(npc, player, barrier.tile)) {
                return goTo(world, player, npc, barrier.tile)
            }
            operate(world, player, barrier, "Attack")
            return BehaviourState.Wait(4, BehaviourState.Running)
        }
        // With nobody to fight there are more points in clay than in wandering
        if (bestResource(player, npc, team) != null || clayCount(player) > 0) {
            return gather(bot, world, npc)
        }
        // Wander between the resources the other team gathers from, one at a time so the way there doesn't keep changing
        var index = player["stealing_creation_bot_wander", -1]
        if (index == -1 || player.tile.within(StealingCreation.plotTile(npc, index).add(4, 4), 4)) {
            index = (0 until StealingCreation.PLOTS).filter { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) > 1 }.randomOrNull(random) ?: return BehaviourState.Running
            player["stealing_creation_bot_wander"] = index
        }
        return goTo(world, player, npc, StealingCreation.plotTile(npc, index).add(1, 1))
    }

    /**
     * Picks the pocket of an enemy in [targets] who isn't fighting and is carrying clay of at least class [worth]
     */
    private fun steal(world: BotWorld, player: Player, targets: List<Player>, worth: Int = 1): BehaviourState? {
        if (player.inCombat || player.inventory.isFull() || player.hasClock("stealing_creation_bot_stole")) {
            return null
        }
        val carrier = targets.firstOrNull { !it.inCombat && !it["stealing_creation_fog", false] && it.inventory.items.any { item -> item.id.startsWith("sacred_clay_class_") && classOf(item.id) >= worth } && player.levels.get(Skill.Thieving) + 20 > it.levels.get(Skill.Thieving) } ?: return null
        player["stealing_creation_bot_robbing"] = true
        return interact(world, player, carrier, "Pickpocket")
    }

    /**
     * Hands a piece of food to a nearby player-killer on the team who has run out
     */
    private fun give(world: BotWorld, player: Player, npc: NPC, team: String): BehaviourState? {
        val slot = player.inventory.items.indexOfFirst { it.id.startsWith("food_class_") }
        if (slot == -1) {
            return null
        }
        val hungry = StealingCreation.players(npc, team).firstOrNull {
            it != player && it.isBot && it.bot.role?.startsWith("stealing_creation_pk") == true && it.tile.within(player.tile, GIVE_RADIUS) && !hasFood(it) && !it.inventory.isFull()
        } ?: return null
        val def = InterfaceDefinitions.getOrNull("inventory") ?: return null
        val componentId = InterfaceDefinitions.getComponentId("inventory", "inventory") ?: return null
        world.execute(player, InteractInterfacePlayer(hungry.index, def.id, componentId, player.inventory[slot].def.id, slot))
        return BehaviourState.Wait(2, BehaviourState.Running)
    }

    /**
     * About to die, a bot swaps its protection for wrath, or retribution from the normal book, to take its killer down with it.
     * The protection rows hold off while it's on, and it comes off again if the bot recovers.
     */
    private fun wrath(player: Player) {
        val key = player.getActivePrayerVarKey()
        val curses = player.isCurses()
        val prayer = if (curses) "wrath" else "retribution"
        val dying = difficulty(player) > 0 &&
            player.hasMax(Skill.Prayer, if (curses) WRATH_LEVEL else RETRIBUTION_LEVEL) &&
            player.has(Skill.Prayer, 1) &&
            player.levels.get(Skill.Constitution) * 100 / player.levels.getMax(Skill.Constitution).coerceAtLeast(1) < WRATH_HEALTH_PERCENT
        if (dying) {
            player["stealing_creation_bot_wrath"] = 1
            for (protection in if (curses) listOf("deflect_melee", "deflect_missiles", "deflect_magic", "soul_split") else listOf("protect_from_melee", "protect_from_missiles", "protect_from_magic")) {
                player.removeVarbit(key, protection)
            }
            player.addVarbit(key, prayer)
        } else if (player["stealing_creation_bot_wrath", 0] == 1) {
            player.clear("stealing_creation_bot_wrath")
            player.removeVarbit(key, prayer)
        }
    }

    private fun difficulty(player: Player) = player["stealing_creation_bot_difficulty", 1]

    /**
     * Easy bots only ever fight with melee
     */
    private fun style(player: Player) = if (difficulty(player) == 0) "melee" else style

    /**
     * Wielding its style's weapon with arrows to shoot or runes to cast
     */
    private fun armed(player: Player): Boolean {
        if (switched(player)) {
            val second = second(player)
            if (second != null && player.equipped(EquipSlot.Weapon).id.startsWith("${gear.getValue(second).first()}_class_") && (second != "ranged" || loaded(player))) {
                return true
            }
            player.clear("stealing_creation_bot_switched")
        }
        val style = style(player)
        if (!player.equipped(EquipSlot.Weapon).id.startsWith("${gear.getValue(style).first()}_class_")) {
            return false
        }
        return when (style) {
            // A bow can't shoot arrows of a higher class than itself
            "ranged" -> loaded(player)
            "magic" -> runes.all { player.inventory.contains(it) }
            else -> true
        }
    }

    // A bow can't shoot arrows of a higher class than itself
    private fun loaded(player: Player) = classOf(player.equipped(EquipSlot.Ammo).id) in 1..bow(player)

    /**
     * The other style a hard player-killer keeps a weapon for, if it has the level to make use of one
     */
    private fun second(player: Player): String? {
        if (role != "pk" || difficulty(player) < HARD) {
            return null
        }
        val second = seconds.getValue(style(player))
        return second.takeIf { player.levels.getMax(styleSkills.getValue(it)) >= SECOND_WEAPON_LEVEL }
    }

    private fun switched(player: Player) = player["stealing_creation_bot_switched", false]

    private fun blocks(target: Player, style: String) = when (style) {
        "melee" -> target.protectMelee()
        "ranged" -> target.protectRange()
        else -> target.protectMagic()
    }

    /**
     * Attacks [target], first changing to the other weapon when they're praying against the one in hand and not against that,
     * and back to its own once they stop
     */
    private fun attack(world: BotWorld, player: Player, target: Player): BehaviourState {
        val second = second(player) ?: return interact(world, player, target, "Attack")
        val main = style(player)
        val wanted = when {
            !switched(player) && blocks(target, main) && !blocks(target, second) -> second
            switched(player) && !blocks(target, main) -> main
            else -> return interact(world, player, target, "Attack")
        }
        val weapon = gear.getValue(wanted).first()
        val index = player.inventory.items.indexOfFirst { it.id.startsWith("${weapon}_class_") && player.hasRequirements(it) }
        if (index == -1 || (wanted == "ranged" && !loaded(player))) {
            return interact(world, player, target, "Attack")
        }
        val def = InterfaceDefinitions.getOrNull("inventory") ?: return BehaviourState.Running
        val componentId = InterfaceDefinitions.getComponentId("inventory", "inventory") ?: return BehaviourState.Running
        player["stealing_creation_bot_switched"] = wanted == second
        world.execute(player, InteractInterface(def.id, componentId, player.inventory[index].def.id, index, EQUIP_OPTION))
        return BehaviourState.Wait(1, BehaviourState.Running)
    }

    /**
     * The spell to autocast and its book, clay runes stand in for any others. Ancient ice spells hold a target where it stands
     * and blood spells heal once the bot is hurt, with the strongest modern spell for those without the level for either
     */
    private fun spell(player: Player): Pair<String, String>? {
        val level = player.levels.get(Skill.Magic)
        val hurt = player.levels.get(Skill.Constitution) * 100 / player.levels.getMax(Skill.Constitution).coerceAtLeast(1) < BLOOD_HEALTH_PERCENT
        // Every blood spell comes a couple of levels before its ice spell, so a bot with one never has to swap books mid-fight
        val ice = iceSpells.firstOrNull { level >= (SpellRunes.magicLevel(ANCIENT_SPELLBOOK, it) ?: Int.MAX_VALUE) }
        if (ice != null) {
            val blood = bloodSpells.firstOrNull { level >= (SpellRunes.magicLevel(ANCIENT_SPELLBOOK, it) ?: Int.MAX_VALUE) }
            return (if (hurt && blood != null) blood else ice) to ANCIENT_SPELLBOOK
        }
        val modern = MODERN_ATTACKS.firstOrNull { level >= (SpellRunes.magicLevel(MODERN_SPELLBOOK, it) ?: Int.MAX_VALUE) } ?: return null
        return modern to MODERN_SPELLBOOK
    }

    private fun Player.combatLevel() = levels.get(Skill.Attack) + levels.get(Skill.Strength) + levels.get(Skill.Defence)

    /**
     * Picks what to make with the selected clay, a better gathering tool when needed, then weapon and armour for player-killers
     * and food, barriers or arrows for skillers
     */
    private fun kiln(bot: Bot, world: BotWorld): BehaviourState {
        val player = bot.player
        for (tier in 5 downTo 1) {
            if (!player.inventory.contains("sacred_clay_class_$tier")) {
                continue
            }
            val (product, option) = product(player, tier) ?: continue
            if (player["stealing_creation_kiln_class", 0] != tier) {
                clickKiln(world, player, "class_$tier", 0)
                return BehaviourState.Wait(1, BehaviourState.Running)
            }
            clickKiln(world, player, product, option)
            return BehaviourState.Wait(1, BehaviourState.Running)
        }
        // Nothing it can make, the clay still scores when deposited
        player["stealing_creation_bot_deposit_clay"] = true
        player.close("stealing_creation_kiln")
        return BehaviourState.Running
    }

    private fun product(player: Player, tier: Int): Pair<String, Int>? {
        val skill = toolSkill(player)
        val tool = tools.getValue(skill)
        val bestTool = (5 downTo 1).firstOrNull { player.inventory.contains("${tool}_class_$it") || player.equipped(EquipSlot.Weapon).id == "${tool}_class_$it" } ?: 0
        val usable = (tier - 1) * 20
        // A wall around a source the bot has claimed comes before anything else is made
        if (player["stealing_creation_bot_claim", -1] != -1 && builds(StealingCreation.controller(player)) && canMake(player, "barrier", usable) && wantsBarriers(player, tier)) {
            return "barrier" to MAKE_ONE
        }
        if ((role != "pk" || (armed(player) && difficulty(player) > 0)) && bestTool < tier && player.levels.get(skill) >= usable && canMake(player, tool, usable)) {
            return tool to MAKE_ONE
        }
        if (role == "pk") {
            // Hard bots make a weapon of a second style as well, with arrows if it's a bow
            val second = second(player)?.let { gear.getValue(it).take(if (it == "ranged") 2 else 1) } ?: emptyList()
            for (item in gear.getValue(style(player)) + second) {
                val made = Rows.getOrNull("stealing_creation_kiln_products.$item")?.itemList("items")?.get(tier - 1) ?: continue
                if (!canMake(player, item, usable) || !player.hasRequirements(Item(made))) {
                    continue
                }
                // Arrows and runes are used up, everything else is only made once
                val wanted = when {
                    item in runes -> player.inventory.count(item) < LOW_SUPPLIES
                    item == "arrows" -> tier <= bow(player) && player.inventory.items.plus(player.equipped(EquipSlot.Ammo)).filter { it.id.startsWith("arrows_class_") && classOf(it.id) <= bow(player) }.sumOf { it.amount } < LOW_SUPPLIES
                    else -> !player.inventory.items.any { it.id.startsWith("${item}_class_") } && !player.equipment.items.any { it.id.startsWith("${item}_class_") }
                }
                if (wanted) {
                    return item to if (item == "arrows" || item in runes) MAKE_FIVE else MAKE_ONE
                }
            }
        }
        // Food to fight on with
        if (role == "pk" && canMake(player, "food", usable) && player.inventory.items.count { it.id.startsWith("food_class_") } < FOOD) {
            return "food" to MAKE_FIVE
        }
        if (difficulty(player) > 0) {
            extras(player, tier, usable)?.let { return it to MAKE_ONE }
        }
        if ((role != "pk" || builds(StealingCreation.controller(player))) && canMake(player, "barrier", usable) && wantsBarriers(player, tier)) {
            return "barrier" to MAKE_ONE
        }
        val options = staples.filter { canMake(player, it, usable) }
        if (options.isEmpty()) {
            return null
        }
        return options[player["stealing_creation_bot_made", 0] % options.size].also { player.inc("stealing_creation_bot_made") } to MAKE_ALL
    }

    /**
     * A clay familiar pouch when the bot has no familiar, then for player-killers a potion of each kind that helps their style
     */
    private fun extras(player: Player, tier: Int, usable: Int): String? {
        val pouch = Rows.getOrNull("stealing_creation_kiln_products.sacred_clay_pouch")?.itemList("items")?.get(tier - 1)
        val level = if (pouch == null) null else EnumDefinitions.intOrNull("summoning_pouch_levels", Item(pouch).def.id)
        val carried = player.inventory.items.any { it.id.startsWith("sacred_clay_pouch_class_") }
        if (level != null && player.follower == null && !carried && canMake(player, "sacred_clay_pouch", usable) && player.hasMax(Skill.Summoning, level) && player.has(Skill.Summoning, 1)) {
            return "sacred_clay_pouch"
        }
        // A scroll to send the familiar's load home with
        if (difficulty(player) > 0 && player.follower != null && player.beastOfBurdenCapacity >= SCROLL_CAPACITY && !player.inventory.contains("clay_deposit_scroll") && canMake(player, "clay_deposit_scroll", usable)) {
            return "clay_deposit_scroll"
        }
        if (role != "pk") {
            // A piece to mend one of the team's barriers with
            val npc = StealingCreation.controller(player)
            val team = StealingCreation.team(player)
            val needed = npc != null && team != null && canMake(player, "barrier", usable) && player.inventory.count("barrier_class_$tier") == 0 && repairable(npc, team, tier)
            return if (needed) "barrier" else null
        }
        val prayer = if (player.hasMax(Skill.Prayer, PROTECTION_PRAYER_LEVEL)) listOf("prayer") else emptyList()
        return (potions.getValue(style(player)) + prayer)
            .map { "${it}_potion" }
            .firstOrNull { potion -> canMake(player, potion, usable) && player.inventory.items.none { it.id.startsWith("${potion}_stealing_creation_") } }
    }

    /**
     * Enough barriers of one class to wall off the resource the bot gathers from, when nobody has yet
     */
    private fun wantsBarriers(player: Player, tier: Int): Boolean {
        val held = player.inventory.count("barrier_class_$tier")
        if (held + player.inventory.count("sacred_clay_class_$tier") < BARRIER_COST) {
            return false
        }
        val npc = StealingCreation.controller(player) ?: return false
        val team = StealingCreation.team(player) ?: return false
        val index = bestResource(player, npc, team) ?: return false
        return needsBarrier(player, npc, index)
    }

    private fun needsBarrier(player: Player, npc: NPC, index: Int) = StealingCreation.plotOwner(npc, index) == "none" && (1..5).none { player.inventory.count("barrier_class_$it") >= BARRIER_COST }

    private fun canMake(player: Player, product: String, level: Int): Boolean {
        val skill = Rows.getOrNull("stealing_creation_kiln_products.$product")?.skill("skill") ?: return false
        return player.levels.get(skill) >= level
    }

    private fun clickKiln(world: BotWorld, player: Player, component: String, option: Int) {
        val def = InterfaceDefinitions.getOrNull("stealing_creation_kiln") ?: return
        val componentId = InterfaceDefinitions.getComponentId("stealing_creation_kiln", component) ?: return
        world.execute(player, InteractInterface(def.id, componentId, -1, -1, option))
    }

    /**
     * Wields or wears any class weapon, tool or armour carried which is better than what's equipped
     */
    private fun equip(bot: Bot, world: BotWorld): BehaviourState? {
        val player = bot.player
        for ((index, item) in player.inventory.items.withIndex()) {
            if (item.isEmpty() || !wearable(player, item.id)) {
                continue
            }
            val slot = item.def.slot
            if (slot == EquipSlot.None || classOf(player.equipped(slot).id) >= classOf(item.id)) {
                continue
            }
            // The weapon in hand was chosen for who it's fighting
            if (slot == EquipSlot.Weapon && switched(player)) {
                continue
            }
            if (slot == EquipSlot.Ammo && classOf(item.id) > bow(player)) {
                continue
            }
            val def = InterfaceDefinitions.getOrNull("inventory") ?: return null
            val componentId = InterfaceDefinitions.getComponentId("inventory", "inventory") ?: return null
            world.execute(player, InteractInterface(def.id, componentId, item.def.id, index, EQUIP_OPTION))
            return BehaviourState.Wait(1, BehaviourState.Running)
        }
        return null
    }

    /**
     * How many things the bot is carrying that it made or took to hand in
     */
    private fun products(player: Player): Int {
        // Whichever of a hard bot's two weapons isn't in hand is no more a product than the one that is
        val weapons = second(player)?.let { listOf(it, style(player)) }?.map { "${gear.getValue(it).first()}_class_" } ?: emptyList()
        return player.inventory.items.count { item -> item.isNotEmpty() && !item.id.startsWith("sacred_clay") && !isTool(item.id) && !wearable(player, item.id) && !kept(item.id) && weapons.none { item.id.startsWith(it) } }
    }

    /**
     * Supplies a bot holds on to rather than handing in
     */
    private fun kept(id: String) = id == "clay_deposit_scroll" || id.startsWith("sacred_clay_pouch_class_") || (role == "pk" && (id.startsWith("food_class_") || id in runes || id.contains("_potion_stealing_creation_")))

    /**
     * Picks up what a kill dropped, it all scores once handed in
     */
    private fun loot(world: BotWorld, player: Player, npc: NPC): BehaviourState? {
        if (player.inventory.isFull() || player.inCombat) {
            return null
        }
        val item = player.tile.zone.toRectangle(1).toZones()
            .flatMap { FloorItems.at(it).flatten() }
            // Not anything on the far side of the team's own walls
            .filter { it.owner == player.accountName && it.tile.id != player["stealing_creation_bot_loot_skip", -1] && it.tile.within(player.tile, LOOT_RADIUS) && reach(npc, player, it.tile) }
            .minByOrNull { it.tile.distanceTo(player.tile) } ?: return null
        // Something that can't be reached after all is left where it lies
        val tries = if (player["stealing_creation_bot_loot_tile", -1] == item.tile.id) player["stealing_creation_bot_loot_tries", 0] + 1 else 0
        player["stealing_creation_bot_loot_tile"] = item.tile.id
        player["stealing_creation_bot_loot_tries"] = tries
        if (tries >= GIVE_UP) {
            player["stealing_creation_bot_loot_skip"] = item.tile.id
            return null
        }
        world.execute(player, InteractFloorItem(item.def.id, item.tile.x, item.tile.y, item.def.floorOptions.indexOf("Take")))
        return BehaviourState.Wait(2, BehaviourState.Running)
    }

    private fun wearable(player: Player, id: String): Boolean {
        if (role != "pk") {
            return false
        }
        // Gear it hasn't the level to wear is only good for handing in
        // Arrows for a second weapon are worn ready
        val arrows = id.startsWith("arrows_class_") && second(player) == "ranged"
        return (arrows || gear.getValue(style(player)).any { id.startsWith("${it}_class_") }) && player.hasRequirements(Item(id))
    }

    /**
     * Class of the bow the bot is wielding or about to, which is also the best arrows it can shoot
     */
    private fun bow(player: Player) = (player.inventory.items + player.equipped(EquipSlot.Weapon)).filter { it.id.startsWith("bow_class_") }.maxOfOrNull { classOf(it.id) } ?: 0

    private fun classOf(id: String) = id.substringAfterLast("_class_", "").toIntOrNull() ?: 0

    private fun useKiln(world: BotWorld, player: Player, npc: NPC): BehaviourState {
        val team = StealingCreation.team(player) ?: return BehaviourState.Running
        if (!player.underAttack) {
            player.clear("stealing_creation_bot_kiln_tries")
        } else {
            // Clay can wait for whoever has the means to fight back
            val attacker = player.attacker as? Player
            if (attacker != null && armed(player) && Target.attackable(player, attacker)) {
                return attack(world, player, attacker)
            }
            // A kiln opened under attack is shut by the next blow. After a few goes the fight is waited out in the nearest fog, team barrier or the base
            if (player["stealing_creation_bot_kiln_tries", 0] >= KILN_TRIES) {
                if (StealingCreation.safe(player) || player["stealing_creation_fog", false]) {
                    return BehaviourState.Wait(2, BehaviourState.Running)
                }
                return goTo(world, player, npc, shelter(player, npc, team, fog = true) ?: StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, team)).add(4, 4))
            }
        }
        val enemy = if (team == "blue") "red" else "blue"
        fun distance(index: Int) = StealingCreation.plotTile(npc, index).add(3, 3).distanceTo(player.tile)
        val kilns = (0 until StealingCreation.PLOTS).filter { StealingCreation.plotType(npc, it) == "kiln" }
        val nearest = kilns.minByOrNull { distance(it) } ?: return BehaviourState.Running
        val open = kilns.filter { StealingCreation.plotOwner(npc, it) != enemy }.minByOrNull { distance(it) }
        // A kiln the other team has walled off is broken into when there's no other, or none nearly as close
        if (StealingCreation.plotOwner(npc, nearest) == enemy && (open == null || distance(open) > distance(nearest) + DETOUR)) {
            return breakIn(world, player, npc, nearest)
        }
        val index = open ?: return BehaviourState.Running
        val tile = StealingCreation.plotTile(npc, index).add(3, 3)
        if (!reach(npc, player, tile)) {
            return goTo(world, player, npc, tile)
        }
        val kiln = GameObjects.at(tile).firstOrNull { it.id == "stealing_creation_kiln" } ?: return BehaviourState.Running
        if (player.underAttack) {
            player.inc("stealing_creation_bot_kiln_tries")
        }
        operate(world, player, kiln, "Process")
        return BehaviourState.Wait(2, BehaviourState.Running)
    }

    /**
     * Attacks the nearest wall of the other team's barrier around a kiln or source the bot wants to use
     */
    private fun breakIn(world: BotWorld, player: Player, npc: NPC, index: Int): BehaviourState {
        val origin = StealingCreation.plotTile(npc, index)
        val wall = (0 until StealingCreation.PLOT_SIZE * StealingCreation.PLOT_SIZE)
            .flatMap { GameObjects.at(origin.add(it % StealingCreation.PLOT_SIZE, it / StealingCreation.PLOT_SIZE)) }
            .filter { it.shape == ObjectShape.WALL_STRAIGHT && it.def(player).options?.contains("Attack") == true }
            .minByOrNull { it.tile.distanceTo(player.tile) } ?: return walk(world, player, origin.add(3, 3))
        if (!reach(npc, player, wall.tile)) {
            return goTo(world, player, npc, wall.tile)
        }
        operate(world, player, wall, "Attack")
        return BehaviourState.Wait(4, BehaviourState.Running)
    }

    /**
     * The best source the bot could gather from if the other team hadn't walled it off
     */
    private fun walledSource(player: Player, npc: NPC, team: String): Int? {
        val clay = npc.get<IntArray>("stealing_creation_clay") ?: return null
        val enemy = if (team == "blue") "red" else "blue"
        return (0 until StealingCreation.PLOTS)
            .filter { clay[it] > 0 && StealingCreation.plotOwner(npc, it) == enemy }
            .filter {
                val type = StealingCreation.plotType(npc, it)
                val tier = StealingCreation.resourceClass(type)
                val skill = if (tier == 1) Skill.Hunter else resourceSkills[type.substringBeforeLast('_')] ?: return@filter false
                tier > 0 && player.levels.get(skill) >= (tier - 1) * 20
            }
            .maxWithOrNull(compareBy<Int> { StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) }.thenByDescending { StealingCreation.plotTile(npc, it).distanceTo(player.tile) })
    }

    /**
     * Hands in at the base table. Player-killers put down one kind of thing at a time so what they fight with stays on them,
     * until the game is nearly over and [everything] is worth more on the table
     */
    private fun deposit(world: BotWorld, player: Player, npc: NPC, team: String, everything: Boolean = false): BehaviourState {
        send(world, player)?.let { return it }
        val tile = StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, team)).add(3, 3)
        if (StealingCreation.plot(npc, player.tile) != StealingCreation.baseIndex(npc, team)) {
            return goTo(world, player, npc, tile)
        }
        val table = GameObjects.at(tile).firstOrNull { it.id == "stealing_creation_deposit_table" } ?: return BehaviourState.Running
        val slot = if (role != "pk" || everything) -1 else player.inventory.items.indexOfFirst { it.isNotEmpty() && !fightsWith(player, it) }
        val def = InterfaceDefinitions.getOrNull("inventory")
        val componentId = InterfaceDefinitions.getComponentId("inventory", "inventory")
        // Everything of a kind goes at once, so the same thing still being there means the table won't take it
        val refused = slot != -1 && player["stealing_creation_bot_hand_in", ""] == player.inventory[slot].id
        if (slot == -1 || def == null || componentId == null || refused) {
            player.clear("stealing_creation_bot_hand_in")
            operate(world, player, table, "Deposit-all")
        } else {
            player["stealing_creation_bot_hand_in"] = player.inventory[slot].id
            world.execute(player, InteractInterfaceObject(table.intId, table.x, table.y, def.id, componentId, player.inventory[slot].def.id, slot))
        }
        return BehaviourState.Wait(2, BehaviourState.Running)
    }

    /**
     * Whether a player-killer carries [item] to fight with rather than to hand in
     */
    private fun fightsWith(player: Player, item: Item): Boolean {
        if (kept(item.id)) {
            return true
        }
        // The best of each tool is all it gathers with
        if (isTool(item.id)) {
            val tool = item.id.substringBeforeLast("_class_")
            return player.inventory.items.none { it.id.startsWith("${tool}_class_") && classOf(it.id) > classOf(item.id) }
        }
        val weapons = second(player)?.let { listOf(it, style(player)) }?.map { "${gear.getValue(it).first()}_class_" } ?: emptyList()
        if (weapons.any { item.id.startsWith(it) }) {
            return true
        }
        // Something better than what's worn is about to be put on
        return wearable(player, item.id) && classOf(player.equipped(item.def.slot).id) < classOf(item.id)
    }

    /**
     * Loads a clay familiar with what the bot would hand in and has it sent to the base with a deposit scroll, saving the walk
     */
    private fun send(world: BotWorld, player: Player): BehaviourState? {
        val familiar = player.follower ?: return null
        if (difficulty(player) == 0 || player.beastOfBurdenCapacity < SCROLL_CAPACITY || !player.inventory.contains("clay_deposit_scroll") || player.underAttack) {
            return null
        }
        if (player.hasClock("stealing_creation_bot_send_failed") || player["summoning_special_points_remaining", 0] < ItemDefinitions.get("clay_deposit_scroll")["special_points", 0]) {
            return null
        }
        val carried = player.beastOfBurden.items.count { it.isNotEmpty() }
        val open = player.hasOpen("beast_of_burden")
        // A familiar that can't be reached or won't take something is given up on, and the haul walked home
        val progress = player.inventory.count * SLOTS * 2 + carried * 2 + if (open) 1 else 0
        val tries = if (player["stealing_creation_bot_send_progress", -1] == progress) player["stealing_creation_bot_send_tries", 0] + 1 else 0
        player["stealing_creation_bot_send_progress"] = progress
        player["stealing_creation_bot_send_tries"] = tries
        if (tries >= SEND_TRIES) {
            player.start("stealing_creation_bot_send_failed", SEND_RETRY)
            if (open) {
                world.execute(player, InterfaceClosedInstruction)
            }
            return null
        }
        val slot = player.inventory.items.indexOfFirst { it.isNotEmpty() && !isTool(it.id) && !wearable(player, it.id) && !kept(it.id) }
        if (slot != -1 && carried < player.beastOfBurdenCapacity) {
            // Its inventory takes everything of a kind at once, far quicker than handing items over one by one
            if (!open) {
                world.execute(player, InteractNPC(familiar.index, familiar.def(player).options.indexOf("Store") + 1))
            } else {
                click(world, player, "summoning_side", "inventory", "Store-All", player.inventory[slot].def.id, slot)
            }
            return BehaviourState.Wait(1, BehaviourState.Running)
        }
        if (open) {
            world.execute(player, InterfaceClosedInstruction)
        }
        if (carried == 0) {
            return null
        }
        click(world, player, "summoning_orb", "cast_clay_deposit", "Cast")
        return BehaviourState.Wait(3, BehaviourState.Running)
    }

    /**
     * Clicks [option] of an interface component, the first option when the component doesn't name any
     */
    private fun click(world: BotWorld, player: Player, id: String, component: String, option: String, item: Int = -1, slot: Int = -1): Boolean {
        val def = InterfaceDefinitions.getOrNull(id) ?: return false
        val componentId = InterfaceDefinitions.getComponentId(id, component) ?: return false
        val componentDef = InterfaceDefinitions.getComponent(id, component) ?: return false
        val options: Array<String?>? = componentDef.options ?: componentDef.getOrNull("options")
        val index = options?.indexOf(option) ?: 0
        if (index == -1) {
            return false
        }
        return world.execute(player, InteractInterface(def.id, componentId, item, slot, index))
    }

    /**
     * The highest class resource with clay left that the bot has the level for and the other team hasn't walled off, closest first
     */
    private fun bestResource(player: Player, npc: NPC, team: String, highest: Int = 5): Int? {
        val clay = npc.get<IntArray>("stealing_creation_clay") ?: return null
        // Easy bots leave the best clay for everyone else
        val limit = if (difficulty(player) == 0) highest.coerceAtMost(EASY_CLASS) else highest
        val order = compareBy<Int> { worth(player, StealingCreation.resourceClass(StealingCreation.plotType(npc, it))) }.thenBy { toolFor(player, StealingCreation.plotType(npc, it)) }.thenByDescending { StealingCreation.plotTile(npc, it).distanceTo(player.tile) }
        val armed = role == "pk" && armed(player)
        val style = style(player)
        val needed = gear.getValue(style).filterIndexed { index, it -> index == 0 || it == "arrows" || it in runes }
        val sources = (0 until StealingCreation.PLOTS)
            .filter { clay[it] > 0 && StealingCreation.plotOwner(npc, it).let { owner -> owner == "none" || owner == team } }
            .filter {
                val type = StealingCreation.plotType(npc, it)
                val tier = StealingCreation.resourceClass(type)
                val skill = if (tier == 1) Skill.Hunter else resourceSkills[type.substringBeforeLast('_')] ?: return@filter false
                // Until they're armed player-killers gather clay they can make a weapon from, and the arrows or runes it needs
                val wieldable = role != "pk" || armed || (player.levels.get(styleSkills.getValue(style)) >= (tier - 1) * 20 && needed.all { canMake(player, it, (tier - 1) * 20) })
                tier in 1..limit && wieldable && player.levels.get(skill) >= (tier - 1) * 20
            }
        // While building up each bot works a source of its own, so that more of them end up walled off
        if (highest == 5 && difficulty(player) > 0 && phase(npc) == BUILD) {
            val claim = player["stealing_creation_bot_claim", -1]
            if (claim in sources) {
                return claim
            }
            val taken = StealingCreation.players(npc, team).filter { it != player }.map { it["stealing_creation_bot_claim", -1] }.toSet()
            // One whose own clay the bot has the Construction to make a barrier from
            val walls = player.levels.get(Skill.Construction) / 20 + 1
            val free = sources.filter { it !in taken && StealingCreation.resourceClass(StealingCreation.plotType(npc, it)) in SPREAD_CLASS..walls }.maxWithOrNull(order)
            if (free != null) {
                player["stealing_creation_bot_claim"] = free
                return free
            }
        }
        return sources.maxWithOrNull(order)
    }

    /**
     * Points a clay of class [tier] ends up scoring, processed clay scores twice what clay handed in as it is does
     */
    private fun worth(player: Player, tier: Int): Int = if (difficulty(player) > 0 && staples.any { canMake(player, it, (tier - 1) * 20) }) tier * 2 else tier

    /**
     * Barriers go up around a gathering spot nobody has claimed yet, unless the other team is standing on it
     */
    private fun shouldBarrier(player: Player, npc: NPC, index: Int, team: String): Boolean {
        if (StealingCreation.plotOwner(npc, index) != "none" || (role == "pk" && !builds(npc))) {
            return false
        }
        if ((1..5).none { player.inventory.count("barrier_class_$it") >= BARRIER_COST && player.levels.get(Skill.Construction) >= (it - 1) * 20 }) {
            return false
        }
        val enemy = if (team == "blue") "red" else "blue"
        val centre = StealingCreation.plotTile(npc, index).add(3, 3)
        return StealingCreation.players(npc, enemy).none { it.tile.within(centre, 2) }
    }

    private fun buildBarrier(world: BotWorld, player: Player, npc: NPC, index: Int): BehaviourState {
        val origin = StealingCreation.plotTile(npc, index)
        for (x in 0 until StealingCreation.PLOT_SIZE) {
            for (y in 0 until StealingCreation.PLOT_SIZE) {
                val obj = GameObjects.at(origin.add(x, y)).firstOrNull { it.id == "stealing_creation_barrier_space" } ?: continue
                if (!reach(npc, player, obj.tile)) {
                    return goTo(world, player, npc, obj.tile)
                }
                operate(world, player, obj, "Build")
                return BehaviourState.Wait(3, BehaviourState.Running)
            }
        }
        return BehaviourState.Running
    }

    /**
     * One of the team's barriers is down to half health and a class [tier] barrier would mend it
     */
    private fun repairable(npc: NPC, team: String, tier: Int): Boolean {
        val tiers = npc.get<IntArray>("stealing_creation_barrier_class") ?: return false
        val hp = npc.get<IntArray>("stealing_creation_barrier_hp") ?: return false
        return (0 until StealingCreation.PLOTS).any { StealingCreation.plotOwner(npc, it) == team && tiers[it] in 1..tier && hp[it] * 2 <= tiers[it] * StealingCreationBarriers.HP_PER_CLASS }
    }

    /**
     * A wall of the closest team barrier which is down to half health, when the bot carries a barrier good enough to mend it
     */
    private fun damagedBarrier(player: Player, npc: NPC, team: String): GameObject? {
        val best = (5 downTo 1).firstOrNull { player.inventory.contains("barrier_class_$it") && player.levels.get(Skill.Construction) >= (it - 1) * 20 }
        if (role == "pk" || best == null) {
            return null
        }
        val tiers = npc.get<IntArray>("stealing_creation_barrier_class") ?: return null
        val hp = npc.get<IntArray>("stealing_creation_barrier_hp") ?: return null
        val index = (0 until StealingCreation.PLOTS)
            .filter { StealingCreation.plotOwner(npc, it) == team && tiers[it] in 1..best && hp[it] * 2 <= tiers[it] * StealingCreationBarriers.HP_PER_CLASS }
            .minByOrNull { StealingCreation.plotTile(npc, it).distanceTo(player.tile) } ?: return null
        val origin = StealingCreation.plotTile(npc, index)
        // Corner pieces can't be reached from inside the barrier
        return (0 until StealingCreation.PLOT_SIZE * StealingCreation.PLOT_SIZE)
            .flatMap { GameObjects.at(origin.add(it % StealingCreation.PLOT_SIZE, it / StealingCreation.PLOT_SIZE)) }
            .filter { it.shape == ObjectShape.WALL_STRAIGHT && it.def(player).options?.contains("Repair") == true }
            .minByOrNull { it.tile.distanceTo(player.tile) }
    }

    /**
     * Goes home when badly hurt with nothing to eat and has the team's mystic heal it
     */
    private fun heal(world: BotWorld, player: Player, npc: NPC, team: String): BehaviourState? {
        val healing = player["stealing_creation_bot_healing", false]
        if (!healing && !(lowHealth(player) && !hasFood(player))) {
            return null
        }
        if (healing && player.levels.get(Skill.Constitution) >= player.levels.getMax(Skill.Constitution)) {
            player.clear("stealing_creation_bot_healing")
            player.clear("stealing_creation_bot_heal_tries")
            player.closeDialogue()
            return null
        }
        if (player.hasOpen("dialogue_npc_chat1")) {
            val def = InterfaceDefinitions.getOrNull("dialogue_npc_chat1") ?: return null
            val component = InterfaceDefinitions.getComponentId("dialogue_npc_chat1", "continue") ?: return null
            world.execute(player, InteractDialogue(def.id, component, -1))
            return BehaviourState.Wait(1, BehaviourState.Running)
        }
        val home = StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, team)).add(4, 4)
        val mystic = (if (team == "blue") npc else npc.get<NPC>("stealing_creation_red_mystic"))
        if (mystic == null || !reach(npc, player, mystic.tile)) {
            return goTo(world, player, npc, home)
        }
        // A mystic who won't help leaves the bot resting where it's safe
        val tries = player.inc("stealing_creation_bot_heal_tries")
        if (tries > GIVE_UP) {
            player.clear("stealing_creation_bot_healing")
            return BehaviourState.Wait(5, BehaviourState.Running)
        }
        player["stealing_creation_bot_healing"] = true
        world.execute(player, InteractNPC(mystic.index, mystic.def(player).options.indexOf("Talk-to") + 1))
        return BehaviourState.Wait(2, BehaviourState.Running)
    }

    /**
     * Breaks out of a barrier the other team has built around the bot
     */
    private fun escape(world: BotWorld, player: Player, npc: NPC): BehaviourState? {
        val team = StealingCreation.team(player) ?: return null
        val index = StealingCreation.plot(npc, player.tile)
        val owner = if (index == -1) "none" else StealingCreation.plotOwner(npc, index)
        val origin = if (index == -1) return null else StealingCreation.plotTile(npc, index)
        if (owner == "none" || owner == team || player.tile.x - origin.x !in BARRIER_INSIDE || player.tile.y - origin.y !in BARRIER_INSIDE) {
            return null
        }
        val wall = (0 until StealingCreation.PLOT_SIZE * StealingCreation.PLOT_SIZE)
            .flatMap { GameObjects.at(origin.add(it % StealingCreation.PLOT_SIZE, it / StealingCreation.PLOT_SIZE)) }
            .filter { it.shape == ObjectShape.WALL_STRAIGHT && it.def(player).options?.contains("Attack") == true }
            .minByOrNull { it.tile.distanceTo(player.tile) } ?: return null
        operate(world, player, wall, "Attack")
        return BehaviourState.Wait(4, BehaviourState.Running)
    }

    /**
     * A game is played in three parts: building up for the first half, fighting, then handing everything in
     */
    private fun phase(npc: NPC): Int {
        val left = remaining(npc)
        return when {
            left <= END_TICKS -> END
            left > TimeUnit.MINUTES.toTicks(Settings["stealingCreation.gameMinutes", 20]) / 2 -> BUILD
            else -> FIGHT
        }
    }

    /**
     * Player-killers wall off where they gather too while everyone is building up
     */
    private fun builds(npc: NPC?) = npc != null && phase(npc) == BUILD

    /**
     * On one of the few sources of the best clay, which are fought over from the start
     */
    private fun contested(npc: NPC, tile: Tile): Boolean {
        val index = StealingCreation.plot(npc, tile)
        return index != -1 && StealingCreation.resourceClass(StealingCreation.plotType(npc, index)) >= CONTESTED_CLASS
    }

    /**
     * Time to walk home with whatever is being carried, anything not handed in by the end counts for less
     */
    private fun cashIn(player: Player, npc: NPC, team: String): Boolean {
        if (phase(npc) != END || player.inventory.items.none { it.isNotEmpty() && !isTool(it.id) && !wearable(player, it.id) }) {
            return false
        }
        val base = StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, team)).add(4, 4)
        return remaining(npc) <= base.distanceTo(player.tile) + CASH_IN_MARGIN
    }

    /**
     * A wall of the enemy barrier the whole team is breaking down together, the one closest to home until it falls
     */
    private fun raid(npc: NPC, team: String, enemy: String, player: Player): GameObject? {
        var index = npc["stealing_creation_raid_$team", -1]
        if (index == -1 || StealingCreation.plotOwner(npc, index) != enemy) {
            val base = StealingCreation.plotTile(npc, StealingCreation.baseIndex(npc, team))
            index = (0 until StealingCreation.PLOTS)
                .filter { StealingCreation.plotOwner(npc, it) == enemy && StealingCreation.plotType(npc, it) != "base" }
                .minByOrNull { StealingCreation.plotTile(npc, it).distanceTo(base) } ?: return null
            npc["stealing_creation_raid_$team"] = index
        }
        val origin = StealingCreation.plotTile(npc, index)
        return (0 until StealingCreation.PLOT_SIZE * StealingCreation.PLOT_SIZE)
            .flatMap { GameObjects.at(origin.add(it % StealingCreation.PLOT_SIZE, it / StealingCreation.PLOT_SIZE)) }
            .filter { it.shape == ObjectShape.WALL_STRAIGHT && it.def(player).options?.contains("Attack") == true }
            .minByOrNull { it.tile.distanceTo(player.tile) }
    }

    private fun goTo(world: BotWorld, player: Player, npc: NPC, tile: Tile): BehaviourState {
        // Base and barrier walls only open for the team through their doors
        val team = StealingCreation.team(player)
        val from = if (team == null) -1 else walled(npc, player.tile, team)
        val to = if (team == null) -1 else walled(npc, tile, team)
        if (team != null && from != to) {
            val plot = if (from != -1) from else to
            val door = door(player, npc, plot, if (plot == from) tile else player.tile)
            if (door != null && player.tile.within(door.tile, STEP)) {
                operate(world, player, door, if (plot == StealingCreation.baseIndex(npc, team)) "Pass-through" else "Go-through")
                return BehaviourState.Wait(3, BehaviourState.Running)
            }
            if (door != null) {
                // Too far to click on yet
                return walk(world, player, door.tile)
            }
        }
        return walk(world, player, tile)
    }

    /**
     * Close enough to click on something at [tile], and not on the other side of the team's own walls from it
     */
    private fun reach(npc: NPC, player: Player, tile: Tile): Boolean {
        val team = StealingCreation.team(player) ?: return false
        val behind = walled(npc, player.tile, team)
        return player.tile.within(tile, 10) && (behind == walled(npc, tile, team) || behind == StealingCreation.plot(npc, tile))
    }

    private fun walk(world: BotWorld, player: Player, tile: Tile): BehaviourState {
        // Long walks are broken into steps the path finder can reach, a step that went nowhere is nudged to one that might
        val stalled = player["stealing_creation_bot_walked", -1] == player.tile.id
        player["stealing_creation_bot_walked"] = player.tile.id
        val nudge = if (stalled) random.nextInt(-3, 4) else 0
        val dx = (tile.x - player.tile.x).coerceIn(-STEP, STEP) + nudge
        val dy = (tile.y - player.tile.y).coerceIn(-STEP, STEP) - nudge
        world.execute(player, Walk(player.tile.x + dx, player.tile.y + dy))
        return BehaviourState.Wait(3, BehaviourState.Running)
    }

    /**
     * The plot whose walls [tile] is behind, a base fills its plot and barriers stand a tile inside theirs
     */
    private fun walled(npc: NPC, tile: Tile, team: String): Int {
        val index = StealingCreation.plot(npc, tile)
        if (index == -1 || StealingCreation.plotOwner(npc, index) != team) {
            return -1
        }
        val origin = StealingCreation.plotTile(npc, index)
        val inside = index == StealingCreation.baseIndex(npc, team) || (tile.x - origin.x in BARRIER_INSIDE && tile.y - origin.y in BARRIER_INSIDE)
        return if (inside) index else -1
    }

    private fun door(player: Player, npc: NPC, plot: Int, target: Tile): GameObject? {
        val origin = StealingCreation.plotTile(npc, plot)
        var best: GameObject? = null
        for (x in 0 until StealingCreation.PLOT_SIZE) {
            for (y in 0 until StealingCreation.PLOT_SIZE) {
                val door = GameObjects.at(origin.add(x, y)).firstOrNull { it.def(player).stringId.let { id -> id.startsWith("stealing_creation_own_base_door") || id.startsWith("stealing_creation_own_barrier_door") } } ?: continue
                if (best == null || door.tile.distanceTo(target) < best.tile.distanceTo(target)) {
                    best = door
                }
            }
        }
        return best
    }

    private fun operate(world: BotWorld, player: Player, obj: GameObject, option: String) {
        val index = obj.def(player).options?.indexOf(option) ?: -1
        if (index == -1) {
            return
        }
        world.execute(player, InteractObject(obj.intId, obj.x, obj.y, index + 1))
    }

    private fun interact(world: BotWorld, player: Player, target: Player, option: String): BehaviourState {
        val index = player.options.indexOf(option)
        if (index == -1) {
            return BehaviourState.Running
        }
        // Somebody who can't be reached is left alone for a while
        val tries = if (player["stealing_creation_bot_target", -1] == target.index) player["stealing_creation_bot_target_tries", 0] + 1 else 0
        player["stealing_creation_bot_target"] = target.index
        player["stealing_creation_bot_target_tries"] = tries
        if (tries >= GIVE_UP) {
            player.start("stealing_creation_bot_ignore_${target.index}", IGNORE_TICKS)
            player.clear("stealing_creation_bot_target")
            return BehaviourState.Running
        }
        world.execute(player, InteractPlayer(target.index, index))
        return BehaviourState.Wait(2, BehaviourState.Running)
    }

    /**
     * Somewhere closer than the base to wait out an attacker: inside one of the team's barriers, or for hard bots a patch of fog
     */
    private fun shelter(player: Player, npc: NPC, team: String, fog: Boolean = difficulty(player) == HARD): Tile? {
        val base = StealingCreation.baseIndex(npc, team)
        val limit = StealingCreation.plotTile(npc, base).distanceTo(player.tile)
        val hp = npc.get<IntArray>("stealing_creation_barrier_hp") ?: return null
        val plot = (0 until StealingCreation.PLOTS)
            .filter {
                val type = StealingCreation.plotType(npc, it)
                (it != base && StealingCreation.plotOwner(npc, it) == team && hp[it] > 0) || (type == "fog" && fog)
            }
            .minByOrNull { StealingCreation.plotTile(npc, it).distanceTo(player.tile) } ?: return null
        val origin = StealingCreation.plotTile(npc, plot)
        if (origin.distanceTo(player.tile) >= limit) {
            return null
        }
        return origin.add(4, if (StealingCreation.plotType(npc, plot) == "fog") 4 else 2)
    }

    /**
     * Ticks until the game is over
     */
    private fun remaining(npc: NPC) = npc["stealing_creation_end_tick", TimeUnit.MINUTES.toTicks(Settings["stealingCreation.gameMinutes", 20])] - npc["stealing_creation_ticks", 0]

    /**
     * Easy skillers run from any armed enemy who comes close, the rest only once they're attacked as most are just gathering too
     */
    private fun threatened(player: Player, npc: NPC, team: String): Boolean {
        if (difficulty(player) > 0) {
            return player.underAttack
        }
        val enemy = if (team == "blue") "red" else "blue"
        return StealingCreation.players(npc, enemy).any { it.tile.within(player.tile, THREAT_RADIUS) && it.equipped(EquipSlot.Weapon).id.contains("_class_") }
    }

    private fun lowHealth(player: Player) = player.levels.get(Skill.Constitution) * 100 / player.levels.getMax(Skill.Constitution).coerceAtLeast(1) < LOW_HEALTH_PERCENT

    private fun hasFood(player: Player) = player.inventory.items.any { it.id.startsWith("food_class_") }

    private fun clayCount(player: Player) = (1..5).sumOf { player.inventory.count("sacred_clay_class_$it") }

    private fun isTool(id: String) = tools.values.any { id.startsWith("${it}_class_") }

    /**
     * The skill of the resource the bot is collecting from, gathering with the wrong tool is as slow as with none
     */
    private fun toolSkill(player: Player): Skill {
        if (difficulty(player) == 0) {
            return mainSkill(player)
        }
        val npc = StealingCreation.controller(player) ?: return mainSkill(player)
        val team = StealingCreation.team(player) ?: return mainSkill(player)
        val index = bestResource(player, npc, team) ?: return mainSkill(player)
        return resourceSkills[StealingCreation.plotType(npc, index).substringBeforeLast('_')] ?: mainSkill(player)
    }

    /**
     * The gathering skill the bot is best at
     */
    private fun mainSkill(player: Player) = tools.keys.maxBy { player.levels.get(it) }

    companion object {
        // Where the camp's mystic stands, the camp itself lies across two regions
        private val CAMP = Tile(3126, 3635)
        private const val CLAY_TO_PROCESS = 20
        private const val PK_CLAY = 6
        private const val HUNT_RADIUS = 20
        private const val LOW_HEALTH_PERCENT = 30
        private const val THREAT_RADIUS = 10
        private const val BARRIER_COST = 4
        private val BARRIER_INSIDE = 2..5
        private const val STEP = 14
        private const val PEN_FENCE_X = 3131
        private const val LOW_SUPPLIES = 30
        private const val HARD = 2
        private const val STEAL_DELAY = 25
        private const val DETOUR = 24
        private const val SPREAD_CLASS = 3
        private const val GIVE_UP = 8
        private const val IGNORE_TICKS = 50
        private const val BLOOD_HEALTH_PERCENT = 70
        private const val SCROLL_CAPACITY = 6
        private const val SEND_TRIES = 6
        private const val SEND_RETRY = 100
        private const val SLOTS = 28
        private const val LOAD = 10
        private const val FOOD = 5
        private const val BUILD = 0
        private const val FIGHT = 1
        private const val END = 2
        private const val END_TICKS = 300
        private const val CASH_IN_MARGIN = 40
        private const val CONTESTED_CLASS = 4
        private const val EASY_CLASS = 3
        private const val LOOT_RADIUS = 8
        private const val STEAL_RADIUS = 3
        private const val GIVE_RADIUS = 6
        private const val PROTECTION_PRAYER_LEVEL = 37
        private const val PROTECT_ITEM_LEVEL = 25
        private const val PROTECT_ITEM_CURSE_LEVEL = 50

        // Deflect Melee, the last of the three deflections
        private const val CURSES_LEVEL = 71
        private const val WRATH_LEVEL = 89
        private const val RETRIBUTION_LEVEL = 46
        private const val KILN_TRIES = 3
        private const val WRATH_HEALTH_PERCENT = 20
        private const val MAKE_ONE = 0
        private const val MAKE_FIVE = 1
        private const val MAKE_ALL = 3
        private const val EQUIP_OPTION = 1
        private val resourceSkills = mapOf("rock" to Skill.Mining, "tree" to Skill.Woodcutting, "pool" to Skill.Fishing, "swarm" to Skill.Hunter)
        private val tools = mapOf(Skill.Mining to "pickaxe", Skill.Woodcutting to "hatchet", Skill.Fishing to "harpoon", Skill.Hunter to "butterfly_net")
        private val staples = listOf("food", "barrier", "arrows")
        private val difficulties = listOf("easy", "normal", "hard")
        private val runes = listOf("elemental_rune", "catalytic_rune")
        private val iceSpells = listOf("ice_barrage", "ice_blitz", "ice_burst", "ice_rush")
        private val bloodSpells = listOf("blood_barrage", "blood_blitz", "blood_burst", "blood_rush")

        /**
         * What a player-killer makes for itself by style, weapon first
         */
        private val gear = mapOf(
            "melee" to listOf("scimitar", "platebody", "platelegs", "helm"),
            "ranged" to listOf("bow", "arrows", "leather_body", "chaps", "coif"),
            "magic" to listOf("staff", "elemental_rune", "catalytic_rune", "robe_top", "robe_bottom", "hat"),
        )
        private val potions = mapOf("melee" to listOf("super_attack", "super_strength", "defence"), "ranged" to listOf("ranging", "defence"), "magic" to listOf("magic", "defence"))
        private val seconds = mapOf("melee" to "ranged", "ranged" to "melee", "magic" to "melee")
        private const val SECOND_WEAPON_LEVEL = 60
        private val styleSkills = mapOf("melee" to Skill.Attack, "ranged" to Skill.Ranged, "magic" to Skill.Magic)
    }
}

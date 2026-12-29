package content.quest.free.unstable_foundations

import content.entity.combat.killer
import content.entity.effect.transform
import content.entity.gfx.areaGfx
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.modal.GameFrame
import content.entity.player.starterKit
import content.entity.proj.shoot
import content.quest.*
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.clearHints
import world.gregs.voidps.engine.client.clearMinimap
import world.gregs.voidps.engine.client.instruction.instruction
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.moveCamera
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.shakeCamera
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.speech
import world.gregs.voidps.engine.entity.character.stopSpeech
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.*
import world.gregs.voidps.engine.map.zone.DynamicZones
import world.gregs.voidps.network.client.instruction.CameraMoved
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile

/** Native tutorial map: 57,77. The stock region is copied per adventurer. */
val Player.inUnstableFoundations: Boolean
    get() = get("unstable_foundations_active", false)

class UnstableFoundations : Script {

    init {
        // These actors are staged, not ambient wandering NPCs.
        npcDefaultMode("unstable_dragon,unstable_dragon_sleeping,unstable_squire") { EmptyMode }
        npcDefaultMode(GOBLIN) { if (get("owner", "").isNotEmpty()) EmptyMode else null }

        playerSpawn {
            if (!inUnstableFoundations) return@playerSpawn
            for (skill in Skill.entries) {
                val cap = if (skill == Skill.Constitution) 100 else 3
                experience.limit(skill, Level.experience(skill, cap))
                if (levels.get(skill) > cap) levels.set(skill, cap)
            }
            restoreCellar()
            options.remove("Trade with")
            options.remove("Req Assist")
            if (phase == "design") {
                if (Settings["world.start.creation", true]) {
                    delay = -1
                    World.queue("unstable_design_$index", 1) { open("character_creation") }
                } else {
                    designed()
                }
            } else {
                render()
                val currentPhase = phase
                World.queue("unstable_hint_$index", 1) {
                    if (inUnstableFoundations && phase == currentPhase && !get("logged_out", false)) render()
                }
            }
        }

        instruction<CameraMoved> { player ->
            if (player.inUnstableFoundations) {
                when (player.phase) {
                    "camera" -> player.advance("meet")
                    "compass" -> if (!player.hasOpen("world_map") && (yaw < 32 || yaw > 2016)) player.advance("wall")
                }
            }
        }

        interfaceClosed("character_creation") {
            if (inUnstableFoundations && phase == "design") designed()
        }

        npcOperate("Talk-to", "sir_vant_falador_2,unstable_sir_vant_door") {
            if (!inUnstableFoundations) return@npcOperate
            when (phase) {
                "camera", "meet" -> {
                    if (Settings["world.start.tutorial.skippable", false]) {
                        var skip = false
                        choice("Would you like to play the tutorial?") {
                            option("Yes, teach me.") {}
                            option("No, send me to Lumbridge.") { skip = true }
                        }
                        if (skip) {
                            finish(skipped = true)
                            return@npcOperate
                        }
                    }
                    speech(if (body.male) "unstable_voice_player_hello_male" else "unstable_voice_player_hello_female")
                    try {
                        player<Neutral>("Hello!")
                    } finally {
                        stopSpeech()
                    }
                    speech("unstable_voice_dragon_coming")
                    try {
                        npc<Shock>("Wait a moment - there's a dragon coming!")
                    } finally {
                        stopSpeech()
                    }
                    dragonScene()
                }
                "assist" -> {
                    voiced("squire", "Thank goodness you're here! My squire is dead, and a goblin is rummaging through my bag!")
                    voiced("vant_need_help", "I can't turn away from this dragon. Take my squire's equipment and deal with the goblin!")
                    advance("gear")
                    replenishGear()
                }
                "gear", "equip", "equip_items", "close_equipment", "fight", "fight_ready" -> {
                    when (phase) {
                        "gear" -> voiced("vant_gear", "My squire dropped his sword and armour. Pick them up and defend my bag from the goblin.")
                        "equip", "equip_items", "close_equipment" -> voiced("vant_equip", "When you've equipped the rest of my squire's kit, you'll be ready to deal with the goblin.")
                        "fight" -> voiced("vant_ready", "Excellent! You're ready to fight the goblin.")
                        else -> voiced("vant_finish_goblin", "Go on, finish off the goblin. It's too weak to be a threat.")
                    }
                    replenishGear()
                }
                "plan" -> {
                    voiced("vant_plan", "This dragon is tougher than I expected, but I know how we can defeat it.")
                    voiced("vant_ceiling", "Wooden pillars hold up one corner of the ceiling. We'll lure the dragon there and bring down the roof.")
                    voiced("vant_bait", "I've prepared meat with a sleeping potion. Put it in the food bowl by the pillars to make the dragon fall asleep.")
                    voiced("vant_distraction", "I'll distract the dragon. Once you have the meat, climb over the wall next to me.")
                    advance("journal")
                }
                "journal", "journal_list", "map", "compass" -> npc<Neutral>(hintText(phase))
                "wall", "ramp", "climb", "bait" -> {
                    if (phase == "bait" && baitPlaced) {
                        choice("Have you put the meat in the dragon's bowl?") {
                            option("Yes, the meat is in the bowl.") { sleepScene() }
                            option("Not yet.") { render() }
                        }
                        return@npcOperate
                    }
                    when {
                        !owns("drugged_meat") -> voiced("vant_bait", "There's meat laced with sleeping potion in my bag. Put it in the bowl by the pillars.")
                        owns("plank_unstable_foundations") -> voiced("vant_ramp", "Use that plank against the wall to build a ramp.")
                        else -> voiced("vant_put_meat", "Put the drugged meat in the food bowl by the wooden pillars, please.")
                    }
                    message("Take the plank to make a ramp over the low wall if needed.")
                    supply("drugged_meat")
                    render()
                }
                "supplies" -> {
                    voiced("vant_pillars", "We need to destroy the pillars and collapse the ceiling on the dragon.")
                    voiced("vant_bag", "Could you get the rest of the supplies from my bag, please?")
                    advance("sabotage")
                }
                "sabotage", "oil", "rags", "fuses" -> {
                    val explainSupplies = awaitingSupplyInstructions()
                    when {
                        needsSupplies(phase) -> voiced("vant_bag", "Could you fetch the remaining supplies from my bag?")
                        phase in setOf("sabotage", "oil") -> voiced("vant_rags", "Rip the cloth in half and soak the pieces in oil. We'll wrap the pillars in oily rags.")
                        else -> voiced("vant_fuses", "Wrap the oily rags around the pillars, then attach a fuse to each.")
                    }
                    if (explainSupplies) {
                        set("unstable_foundations_supplies_explained", true)
                        render()
                    } else {
                        message(hintText(phase))
                    }
                }
                "tinder" -> voiced("vant_tinder", "Give me a tinderbox first so that I can light my pillar at the same time as you.")
                "light" -> voiced("vant_light", "When you're ready, light the other pillar. I'll light this one at the same time.")
                "return_kit" -> {
                    if (gear.any { equipment.contains(it) }) {
                        voiced("vant_return_worn", "Take off my squire's kit and hand it back to me. I'd like my tinderbox and oil can too.")
                    } else {
                        voiced("vant_return_kit", "Could I have my squire's kit back? I should return it to his family. I'd like my tinderbox and oil can too.")
                    }
                    if (kitReturned()) advance("choose")
                }
                "choose" -> voiced("vant_roddeck", "I'm sure Roddeck can teach you how to clear the rocks or roots.")
                "blockage", "practice", "clear_exit" -> voiced("vant_watch", "See if you can dig us out of the cellar. Roddeck will advise you.")
                "passage" -> voiced("vant_hole", "Well done! Climb through the hole so we can get out.")
                "advisor", "ladder" -> voiced("vant_reward", "Thank you for your help with the dragon. You'll receive a reward once you get outside.")
            }
        }

        npcOperate("Talk-to", "unstable_roddeck") {
            if (!inUnstableFoundations) return@npcOperate
            when (phase) {
                "choose" -> {
                    voiced("roddeck_thanks", "Thank you both! My dragon had me trapped in the cupboard for ages. I'd lost control of it.")
                    voiced("roddeck_wall", "We need you to clear the rocks or tree roots from one of the damaged walls.")
                    voiced("roddeck_choice", "Would you prefer to mine through the rocks or chop through the roots?")
                    choice {
                        option("Mine through the rocks.") { chooseRoute(false) }
                        option("Chop through the roots.") { chooseRoute(true) }
                    }
                }
                "blockage" -> if (woodcutting) {
                    voiced("roddeck_chop_wall", "Use your hatchet to chop through the roots in the damaged wall.")
                } else {
                    voiced("roddeck_mine_wall", "Use your pickaxe to mine through the rocks in the damaged wall.")
                }
                "practice" -> {
                    if (woodcutting) {
                        voiced("roddeck_keep_chopping", "Keep chopping those roots until your level reaches 2.")
                    } else {
                        voiced("roddeck_keep_mining", "Keep mining those rocks until your level reaches 2.")
                    }
                    supply(routeTool)
                }
                "clear_exit" -> {
                    if (woodcutting) {
                        voiced("roddeck_chop_clear", "You should now be able to chop through the roots blocking the right-hand doorway.")
                    } else {
                        voiced("roddeck_mine_clear", "You should now be able to mine through the rubble blocking the left-hand doorway.")
                    }
                    supply(routeTool)
                }
                "advisor" -> {
                    voiced("roddeck_farewell", "Thank you again for your assistance.")
                    message("The ladder will take you back to Lumbridge.")
                    advance("ladder")
                }
                "ladder" -> {
                    voiced("roddeck_farewell", "Thank you again for your assistance.")
                    message("Climb the ladder to get outside.")
                }
                else -> npc<Neutral>("Help Sir Vant first.")
            }
        }

        // The native starter kit items are actually collected and worn.
        for (item in gear) {
            itemAdded(item, "inventory") {
                if (inUnstableFoundations && phase == "gear" && gear.all { owns(it) }) advance("equip")
            }
            itemAdded(item, "worn_equipment") {
                if (inUnstableFoundations && phase in equipPhases && gear.all { equipment.contains(it) }) {
                    advance(if (hasOpen("equipment_bonuses")) "close_equipment" else "fight")
                }
            }
        }

        itemAdded("plank_unstable_foundations", "inventory") {
            if (inUnstableFoundations && phase in setOf("wall", "ramp")) render()
        }

        interfaceOption("Task System", "toplevel*:task_system") {
            if (inUnstableFoundations && phase in setOf("camera", "meet")) {
                set("unstable_foundations_task_hint_seen", true)
                clearInterfaceArrow()
            }
        }

        interfaceOption("Worn Equipment", "toplevel*:worn_equipment") {
            if (inUnstableFoundations && phase in equipPhases) {
                if (phase == "equip") advance("equip_items")
                highlightEquipmentButton()
                message("Click Show Equipment Stats, or equip all three pieces from your inventory.")
            }
        }

        interfaceOption("Inventory", "toplevel*:inventory") {
            if (inUnstableFoundations && phase in equipPhases) {
                if (phase == "equip") advance("equip_items")
                resetEquipmentButton()
                clearInterfaceArrow()
                message("Wear or wield each of the three pieces of equipment.")
            }
        }

        interfaceOpened("equipment_bonuses") {
            if (inUnstableFoundations && phase in equipPhases) {
                if (phase == "equip") advance("equip_items")
                resetEquipmentButton()
                clearInterfaceArrow()
                interfaces.sendText("equipment_bonuses", "close", "Equip the squire's gear from your inventory")
                message("Equip the squire's gear from the inventory beside this window.")
            }
        }

        interfaceClosed("equipment_bonuses") {
            if (inUnstableFoundations && phase == "close_equipment") {
                advance(if (gear.all { equipment.contains(it) }) "fight" else "equip_items")
            }
        }

        interfaceOption("Combat Styles", "toplevel*:combat_styles") {
            if (inUnstableFoundations && phase == "fight") advance("fight_ready")
        }

        npcDeath(GOBLIN) { result ->
            val player = killer as? Player ?: return@npcDeath
            if (player.inUnstableFoundations && player.phase in fightPhases && player.instance() == tile.region) {
                result.dropItems = false
                result.respawn = false
                player.advance("plan")
            }
        }

        combatPrepare { target ->
            if (!inUnstableFoundations) {
                true
            } else if (phase in fightPhases && gear.all { equipment.contains(it) } && target is NPC && target.id == GOBLIN && target.tile.region == instance()) {
                if (target.get("unstable_goblin_rummaging", false)) {
                    target.clear("unstable_goblin_rummaging")
                    target.clearAnim()
                }
                true
            } else {
                false
            }
        }

        interfaceOption("Quest Journals", "toplevel*:quest_journals") {
            if (inUnstableFoundations && phase == "journal") advance("journal_list")
        }

        interfaceOption("Stats", "toplevel*:stats") {
            if (inUnstableFoundations && phase == "practice") {
                set("tab_flash", "None")
                clearInterfaceArrow()
            }
        }

        questJournalOpen(QUEST) {
            val readingTutorial = inUnstableFoundations && phase in setOf("journal", "journal_list")
            questJournal(
                "Unstable Foundations",
                listOf(
                    if (questCompleted(QUEST)) "<str>I helped Sir Vant defeat a dragon beneath Lumbridge." else "<navy>Help Sir Vant and Roddeck escape the cellar.",
                    if (questCompleted(QUEST)) "<red>QUEST COMPLETE!" else "<navy>${hintText(if (readingTutorial) "map" else phase)}",
                ),
            )
            if (readingTutorial) advance("map")
        }

        interfaceClosed("quest_scroll") {
            if (inUnstableFoundations && phase == "map") pointAtMap()
        }

        interfaceOpened("world_map") {
            if (inUnstableFoundations && phase == "map") advance("compass")
        }

        interfaceClosed("world_map") {
            if (inUnstableFoundations && phase == "compass") pointAtCompass()
        }

        // Returning from the map replaces the root interface without emitting a close event.
        interfaceOpened("toplevel*") {
            if (inUnstableFoundations && phase == "compass" && !hasOpen("world_map")) pointAtCompass()
        }

        interfaceOption(id = "toplevel*:compass") {
            if (inUnstableFoundations && phase == "compass" && !hasOpen("world_map")) advance("wall")
        }

        objectOperate("Search", "unstable_bag") {
            if (!inUnstableFoundations) return@objectOperate
            when (phase) {
                "wall", "ramp", "climb", "bait" -> {
                    if (!baitPlaced) supply("drugged_meat")
                    render()
                }
                "supplies", "sabotage", "oil", "rags", "fuses", "tinder", "light" -> {
                    replenishSupplies()
                    if (phase == "supplies") advance("sabotage") else render()
                }
                else -> message(hintText(phase))
            }
        }

        itemOnObjectOperate("plank_unstable_foundations", "unstable_wall,unstable_wall_state,unstable_wall_high") { (target) ->
            if (!inUnstableFoundations || phase !in setOf("wall", "ramp")) return@itemOnObjectOperate
            if (inventory.remove("plank_unstable_foundations")) {
                // Remove any leftover tutorial-only duplicate from an older implementation.
                val extra = inventory.count("plank_unstable_foundations")
                if (extra > 0) inventory.remove("plank_unstable_foundations", extra)
                FloorItems.at(at(3683, 4943)).filter { it.id == "plank_unstable_foundations" }.forEach { FloorItems.remove(it) }
                advance("climb")
                // The native varp 281 morphs loc 45604 to its ramp model.
            }
        }

        objectOperate("Climb-over", "unstable_wall,unstable_wall_state,unstable_wall_ramp") {
            if (!inUnstableFoundations) return@objectOperate
            if (phase == "compass") advance("wall")
            if (phase == "wall") {
                advance("ramp")
                message("The wall is too high. Use the plank to make a ramp.")
            } else if (questStage(QUEST) >= 75) {
                val original = tile.minus(instanceOffset())
                // The player must collect the bait before crossing to the dragon.
                // Existing players who crossed without it may always climb back.
                if (original.y <= 4944 && phase in setOf("climb", "bait") && !owns("drugged_meat") && !baitPlaced) {
                    render()
                    return@objectOperate
                }
                tele(at(3683, if (original.y <= 4944) 4946 else 4942))
                if (phase == "climb") {
                    advance("bait")
                } else if (phase == "bait") {
                    render()
                }
            }
        }

        itemOnObjectOperate("drugged_meat", "unstable_bowl,unstable_bowl_empty") {
            if (!inUnstableFoundations || phase != "bait" || baitPlaced) return@itemOnObjectOperate
            if (inventory.remove("drugged_meat")) {
                anim("unstable_place_meat")
                set("unstable_foundations_bowl", 1)
                render()
            }
        }

        itemOnItem("sir_vants_oil_can", "cloth_unstable_foundations") { _, _ ->
            if (inUnstableFoundations && sabotage && inventory.remove("cloth_unstable_foundations")) {
                inventory.add("oily_cloth")
                advance("oil")
            }
        }

        itemOnItem("sir_vants_oil_can", "rag") { _, _ ->
            if (inUnstableFoundations && sabotage && inventory.remove("rag")) {
                inventory.add("oily_rag")
                if (inventory.count("oily_rag") >= remainingRags()) advance("rags") else render()
            }
        }

        itemOption("Rip", "cloth_unstable_foundations,oily_cloth") { (item) ->
            if (inUnstableFoundations && sabotage && inventory.spaces >= 1 && inventory.remove(item.id)) {
                inventory.add(if (item.id == "oily_cloth") "oily_rag" else "rag", 2)
                if (item.id == "oily_cloth") advance("rags") else render()
            }
        }

        itemOnObjectOperate("oily_rag", PILLARS) { (target) ->
            if (!inUnstableFoundations || !sabotage) return@itemOnObjectOperate
            val key = pillarKey(target)
            if (get(key, 0) == 0 && inventory.remove("oily_rag")) {
                set(key, 1)
                if (bothPillars(1)) advance("fuses") else render()
            }
        }

        itemOnObjectOperate("fuse,fuse_2", PILLARS) { interaction ->
            if (!inUnstableFoundations || !sabotage) return@itemOnObjectOperate
            val key = pillarKey(interaction.target)
            if (get(key, 0) != 1) return@itemOnObjectOperate
            val fuse = interaction.item.id
            if (inventory.remove(fuse)) {
                set(key, 2)
                if (bothPillars(2)) advance("tinder") else render()
            }
        }

        itemOnNPCOperate("tinderbox", "sir_vant_falador_2,unstable_sir_vant_door") {
            if (inUnstableFoundations && phase == "tinder" && bothPillars(2) && inventory.count("tinderbox") >= 2 && inventory.remove("tinderbox")) {
                advance("light")
                voiced("vant_light", "When you are ready, light the other pillar. I will light this one at the same time.")
            }
        }

        itemOnObjectOperate("tinderbox", PILLARS) { (target) ->
            if (!inUnstableFoundations || phase != "light" || !bothPillars(2)) return@itemOnObjectOperate
            if (pillarKey(target) != RIGHT) {
                message("Sir Vant is beside that pillar; light the other one.")
                return@itemOnObjectOperate
            }
            collapseScene()
        }

        itemOnNPCOperate(RETURNABLE, "sir_vant_falador_2,unstable_sir_vant_door") { interaction ->
            if (!inUnstableFoundations || phase != "return_kit") return@itemOnNPCOperate
            val id = interaction.item.id
            if (inventory.remove(id)) {
                if (kitReturned()) advance("choose")
            }
        }

        objectOperate("Mine", "unstable_blockage_rock") { (target) -> breakWall(target, false) }
        objectOperate("Chop", "unstable_blockage_roots") { (target) -> breakWall(target, true) }
        objectOperate("Mine", "unstable_rock_*") { practice(false) }
        objectOperate("Chop", "unstable_root_*") { practice(true) }
        objectOperate("Climb-through", "unstable_blockage_rock_open,unstable_blockage_roots_open") {
            if (inUnstableFoundations && phase == "passage") {
                tele(at(3660, if (woodcutting) 4966 else 4963))
                NPCs.remove(actor("unstable_roddeck"))
                NPCs.add("unstable_roddeck", at(3658, 4970))
                advance("advisor")
                refreshActorHint("advisor", "unstable_roddeck")
            }
        }
        objectOperate("Climb", "unstable_ladder") {
            if (inUnstableFoundations && phase == "ladder") {
                speech("unstable_voice_vant_reward")
                finish(skipped = false)
            }
        }

        objectOperate("Search", "crate_361") {
            if (inUnstableFoundations && !get("unstable_foundations_cabbage", false) && inventory.add("cabbage")) {
                set("unstable_foundations_cabbage", true)
            }
        }

        droppable { !inUnstableFoundations }
        teleportTakeOff("*") { !inUnstableFoundations }
        playerDeath { death ->
            if (inUnstableFoundations) {
                death.dropItems = false
                death.teleport = checkpoint()
            }
        }
    }

    private fun Player.designed() {
        delay = 0
        flagAppearance()
        Skill.entries.forEach { experience.update(it) }
        advance("camera")
    }

    private fun Player.restoreCellar() {
        // Reconstruct a private copy from saved milestones, never a saved allocation id.
        if (instance() != null) clearInstance()
        smallInstance(Region(57, 77))
        setInstanceLogout(START)
        when (phase) {
            "dragon" -> set(QUEST, "assist")
            "sleep" -> set(QUEST, "supplies")
            "collapse" -> {
                set(LEFT, 5)
                set(RIGHT, 5)
                set(QUEST, "return_kit")
            }
        }
        if (questStage(QUEST) >= 75) {
            val extra = inventory.count("plank_unstable_foundations")
            if (extra > 0) inventory.remove("plank_unstable_foundations", extra)
        }
        if (questStage(QUEST) >= 93) {
            set("unstable_foundations_bowl", 0)
            restoreSleepingRoom()
        }
        if (questStage(QUEST) >= 125) restoreCollapsedRoom()
        tele(checkpoint())
        spawnActors()
        if (questStage(QUEST) >= 160) {
            val original = if (woodcutting) at(3662, 4966) else at(3662, 4963)
            val id = if (woodcutting) "unstable_blockage_roots" else "unstable_blockage_rock"
            GameObjects.findOrNull(original, id)?.replace(if (woodcutting) "unstable_blockage_roots_open" else "unstable_blockage_rock_open")
        }
        if (phase == "gear") replenishGear()
        if (phase == "close_equipment") set(QUEST, if (gear.all { equipment.contains(it) }) "fight" else "equip_items")
    }

    private fun Player.restoreSleepingRoom() {
        // These are the alternate start-room chunks already present in the 634 square.
        get<DynamicZones>().copy(Tile(3704, 4928).zone, at(3680, 4936).zone, width = 1, height = 2, levels = 4)
        GameObjects.add("unstable_bag", at(3675, 4957), rotation = 3)
    }

    private fun Player.restoreCollapsedRoom() {
        // The south-west stock chunks contain the broken passage and its exit ladder.
        get<DynamicZones>().copy(Tile(3648, 4928).zone, at(3648, 4952).zone, width = 3, height = 3, levels = 4)
        set(LEFT, 5)
        set(RIGHT, 5)
    }

    private fun Player.spawnActors() {
        val stage = questStage(QUEST)
        val vant = if (stage < 93) {
            at(3680, 4944)
        } else if (stage < 125) {
            at(3673, 4961)
        } else {
            at(3675, 4966)
        }
        val knight = NPCs.add(if (stage < 93) "unstable_sir_vant_door" else "sir_vant_falador_2", vant, Direction.NORTH)
        if (stage in 10..92) knight.transform("sir_vant_falador_2", collision = false)
        if (stage < 9) NPCs.add("unstable_squire", at(3681, 4943), Direction.NORTH)
        if (stage < 125) NPCs.add(if (stage >= 90) "unstable_dragon_sleeping" else "unstable_dragon", if (stage >= 90) at(3666, 4961) else at(3678, 4949), if (stage >= 90) Direction.WEST else Direction.SOUTH)
        if (stage in 10..40) spawnBagGoblin()
        if (stage >= 125) NPCs.add("unstable_roddeck", if (stage >= 165) at(3658, 4970) else at(3674, 4961))
    }

    private fun Player.spawnBagGoblin() {
        // The original rummaging tile is immediately west of Sir Vant's bag.
        val goblin = NPCs.add(GOBLIN, at(3682, 4941), Direction.EAST, ticks = -1, owner = this)
        goblin.face(at(3683, 4941))
        goblin["unstable_goblin_rummaging"] = true
        goblin.anim("unstable_goblin_rummage")
    }

    private fun Player.actor(id: String): NPC? = NPCs.findOrNull(tile.regionLevel) { it.id == id || it.transformId == id }

    private fun Player.refreshActorHint(expectedPhase: String, npcId: String, remaining: Int = 20) {
        // A dynamic room rebuild can clear the client's hint before the new
        // NPC is registered. Use the existing viewport acknowledgement, not
        // a new packet handler, and rebind only this tutorial's hint.
        World.queue("unstable_actor_hint_$index", 1) {
            if (!inUnstableFoundations || phase != expectedPhase || get("logged_out", false)) return@queue
            val target = NPCs.findOrNull(tile.regionLevel) { !it.hide && it.id == npcId }
            if (target != null && (!networked || viewport?.loaded == true)) {
                clearHints()
                markHint(target)
            } else if (remaining > 0) {
                refreshActorHint(expectedPhase, npcId, remaining - 1)
            }
        }
    }

    private fun Player.checkpoint(): Tile = when {
        questStage(QUEST) < 80 -> START.add(instanceOffset())
        questStage(QUEST) < 93 -> at(3683, 4946)
        questStage(QUEST) < 125 -> at(3678, 4956)
        questStage(QUEST) < 165 -> at(3673, 4961)
        else -> at(3658, 4970)
    }

    private fun Player.dragonScene() {
        advance("dragon")
        // Dialogue can leave the knight watching the player. Return his attention to the dragon.
        actor("unstable_sir_vant_door")?.let { knight ->
            knight.clearWatch()
            knight.face(Direction.NORTH)
        }
        // Frame the knight, squire and dragon together before the attack begins.
        moveCamera(at(3680, 4938), 1000, speed = 100, acceleration = 100)
        turnCamera(at(3679, 4946), 120, speed = 100, acceleration = 100)
        actor("unstable_dragon")?.let { dragon ->
            dragon.mode = EmptyMode
            dragon.steps.clear()
            actor("unstable_squire")?.let { squire ->
                // Native NPC target tracking turns the model towards the squire's centre
                // before the projectile starts, even if it previously faced elsewhere.
                dragon.watch(squire)
                squire.say("Uh-oh!")
                speech("unstable_voice_squire_uh_oh")
            }
            dragon.anim("unstable_dragon_roar")
        }
        World.queue("unstable_dragon_breath_$index", 2) {
            if (!inUnstableFoundations || phase != "dragon" || get("logged_out", false)) return@queue
            val dragon = actor("unstable_dragon")
            val squire = actor("unstable_squire")
            if (dragon != null && squire != null) {
                dragon.watch(squire)
                squire.anim("unstable_squire_defend")
                squire.say("Help!")
                speech("unstable_voice_squire_help")
                dragon.shoot("unstable_dragon_breath", squire, delay = 0, flightTime = 70, height = 60, endHeight = 30)
            }
            World.queue("unstable_squire_shout_$index", 2) {
                if (!inUnstableFoundations || phase != "dragon" || get("logged_out", false)) return@queue
                squire?.let {
                    it.say("Aaargh!")
                    speech("unstable_voice_squire_scream")
                }
            }
            World.queue("unstable_dragon_impact_$index", 3) {
                if (!inUnstableFoundations || phase != "dragon" || get("logged_out", false)) return@queue
                squire?.gfx("unstable_squire_burn")
                actor("unstable_sir_vant_door")?.let { knight ->
                    knight.clearWatch()
                    knight.face(Direction.NORTH)
                    knight.anim("unstable_vant_react")
                }
                World.queue("unstable_dragon_end_$index", 4) {
                    if (!inUnstableFoundations || phase != "dragon" || get("logged_out", false)) return@queue
                    NPCs.remove(squire)
                    dragon?.let {
                        it.clearWatch()
                        it.face(Direction.SOUTH)
                        it.clearAnim()
                    }
                    actor("unstable_sir_vant_door")?.let { knight ->
                        knight.clearAnim()
                        // Leave the combat pose and use the native standing knight.
                        knight.transform("sir_vant_falador_2", collision = false)
                    }
                    spawnBagGoblin()
                    World.queue("unstable_goblin_voice_$index", 1) {
                        if (inUnstableFoundations && phase == "assist" && !get("logged_out", false)) {
                            actor(GOBLIN)?.let {
                                it.face(at(3683, 4941))
                                it.say("Ooh, shiny!")
                            }
                            speech("unstable_voice_goblin_shiny")
                        }
                    }
                    clearCamera()
                    advance("assist")
                    message("The dragon has struck down the squire. A goblin approaches the knight's bag.")
                }
            }
        }
    }

    private fun Player.sleepScene() {
        val dragon = actor("unstable_dragon") ?: return
        advance("sleep")
        speech("unstable_voice_vant_hide")
        message("Sir Vant: It's smelled the meat! Hide!")
        // Native 634 dragon (size 5) follows the open corridor north, then west to
        // the resting platform. Forced cutscene movement avoids decorative collision
        // and player obstruction without teleporting or changing world collision rules.
        // Camera movement alone does not move the client's NPC update anchor.
        // Stock 634 NPC additions use signed five-bit tile offsets (15 tiles).
        // Stage the adventurer at a safe viewing tile within range of the entire
        // route, then let the native client follow the same dragon throughout.
        val start = tile
        val viewpoint = at(3676, 4954)
        moveCamera(at(3678, 4954), 1250, speed = 100, acceleration = 100)
        turnCamera(at(3673, 4958), 120, speed = 100, acceleration = 100)
        tele(viewpoint, clearInterfaces = false)
        delay = 120
        dragon.clearWatch()
        dragon.clearAnim()
        val waypoints = listOf(at(3678, 4961), at(3666, 4961))
        fun active() = inUnstableFoundations && phase == "sleep" && !get("logged_out", false) && dragon.index > 0
        fun nextWaypoint(leg: Int) {
            if (!active()) return
            if (leg >= waypoints.size) {
                val bowl = at(3665, 4963)
                // The five-tile dragon's centre is aligned with the bowl. Send the exact
                // bowl coordinate, rather than a direction relative to its south-west tile.
                // Let the final walking step and client turn settle before the feeding pause.
                dragon.mode = EmptyMode
                dragon.steps.clear()
                dragon.clear("face_entity")
                dragon.clearWatch()
                dragon.face(bowl)
                turnCamera(bowl, 120, speed = 100, acceleration = 100)
                World.queue("unstable_face_bowl_$index", 2) {
                    if (!active()) return@queue
                    dragon.face(bowl)
                    // Keep the standing dragon facing the bowl during its feeding pause.
                    // The historical sequence starts the body's turn as the bait disappears,
                    // not through a separate eating-model transform before the bait is eaten.
                    World.queue("unstable_eat_$index", 4) {
                        if (!active()) return@queue
                        dragon.face(bowl)
                        set("unstable_foundations_bowl", 0)
                        dragon.anim("unstable_dragon_fall_asleep", override = true)
                        World.queue("unstable_sleep_$index", 7) {
                            if (!active()) return@queue
                            // Same actor, same position: no despawn or teleport.
                            dragon.clearAnim()
                            dragon.face(bowl)
                            dragon.transform("unstable_dragon_sleeping", collision = false)
                            restoreSleepingRoom()
                            NPCs.remove(actor("unstable_sir_vant_door"))
                            NPCs.add("sir_vant_falador_2", at(3673, 4961))
                            // NPC registration is queued until the next world tick.
                            // Wait for the new knight before resolving his entity hint.
                            World.queue("unstable_vant_hint_$index", 1) {
                                if (!active()) return@queue
                                clearCamera()
                                delay = 0
                                advance("supplies")
                                refreshActorHint("supplies", "sir_vant_falador_2")
                                speech("unstable_voice_vant_sleep_done")
                                message("The dragon has eaten the bait and fallen asleep.")
                            }
                        }
                    }
                }
                return
            }
            val target = waypoints[leg]
            dragon.walkTo(target, noCollision = true, forceWalk = true)
            fun awaitArrival(remaining: Int) {
                World.queue("unstable_dragon_walk_$index", 0) {
                    if (!active()) return@queue
                    if (dragon.tile == target) {
                        nextWaypoint(leg + 1)
                    } else if (remaining > 0) {
                        awaitArrival(remaining - 1)
                    } else {
                        // Restore the retryable bait stage if the interrupted scene cannot finish.
                        dragon.mode = EmptyMode
                        dragon.steps.clear()
                        set("unstable_foundations_bowl", 0)
                        supply("drugged_meat")
                        tele(start, clearInterfaces = false)
                        delay = 0
                        clearCamera()
                        advance("bait")
                    }
                }
            }
            awaitArrival(50)
        }
        World.queue("unstable_dragon_view_$index", 1) {
            if (!active()) return@queue
            // Reframe after the player's own region/viewport update.
            moveCamera(at(3678, 4954), 1250, speed = 100, acceleration = 100)
            turnCamera(at(3673, 4958), 120, speed = 100, acceleration = 100)
            nextWaypoint(0)
        }
    }

    private fun Player.collapseScene() {
        advance("collapse")
        set(LEFT, 3)
        set(RIGHT, 3)
        speech("unstable_voice_run")
        val safe = at(3678, 4954)
        walkTo(safe)
        // The historical ceiling waits until the adventurer actually retreats. Do
        // not teleport them or begin its impact animation early.
        fun awaitRetreat() {
            World.queue("unstable_retreat_$index", 0) {
                if (!inUnstableFoundations || phase != "collapse" || get("logged_out", false)) return@queue
                if (!tile.within(safe, 1)) {
                    awaitRetreat()
                } else {
                    clearHints()
                    showCollapse()
                }
            }
        }
        awaitRetreat()
    }

    private fun Player.showCollapse() {
        World.queue("unstable_collapse_$index", 1) {
            if (!inUnstableFoundations || phase != "collapse" || get("logged_out", false)) return@queue
            val dragon = actor("unstable_dragon_sleeping")
            val centre = dragon?.let { it.tile.add(it.size / 2, it.size / 2) } ?: at(3668, 4963)
            // Native pillar multilocs 45564/45565: 3 is the lit fuse (12242), 4 the
            // full burning model (12243). Let both burn visibly after retreat, before impact.
            set(LEFT, 4)
            set(RIGHT, 4)
            moveCamera(at(3679, 4963), 1450, speed = 100, acceleration = 100)
            turnCamera(centre, 180, speed = 100, acceleration = 100)
            World.queue("unstable_burning_$index", 11) {
                if (!inUnstableFoundations || phase != "collapse" || get("logged_out", false)) return@queue
                // Frame the actual five-tile dragon, not the pillars outside its footprint.
                moveCamera(at(3675, 4956), 1150, speed = 100, acceleration = 100)
                turnCamera(centre, 180, speed = 100, acceleration = 100)
                areaGfx("unstable_falling_rocks", centre.add(-1, -1))
                areaGfx("unstable_falling_boulders", centre, delay = 10)
                areaGfx("unstable_falling_boulders", centre.add(1, 1), delay = 30)
                areaGfx("unstable_falling_rocks", centre.add(-1, 1), delay = 20)
                shakeCamera(intensity = 5, cycle = 4, movement = 2, speed = 5)
                // Stock falling graphics last 75 client cycles: swap the native rubble
                // while the impacts are still visible, then hold the shot on the rubble.
                World.queue("unstable_collapse_end_$index", 3) {
                    if (!inUnstableFoundations || phase != "collapse" || get("logged_out", false)) return@queue
                    set(LEFT, 5)
                    set(RIGHT, 5)
                    speech("unstable_voice_wow")
                    NPCs.remove(dragon)
                    restoreCollapsedRoom()
                    World.queue("unstable_collapse_reveal_$index", 4) {
                        if (!inUnstableFoundations || phase != "collapse" || get("logged_out", false)) return@queue
                        NPCs.add("unstable_roddeck", at(3674, 4961))
                        clearCamera()
                        advance("return_kit")
                        message("The pillars have collapsed. Roddeck has emerged from the cupboard.")
                    }
                }
            }
        }
    }

    // A single native voice packet per explicitly opened dialogue.
    private suspend fun Player.voiced(clip: String, text: String) {
        speech("unstable_voice_$clip")
        try {
            npc<Neutral>(text)
        } finally {
            // Continuing or dismissing a chatbox cancels only its voice.
            stopSpeech()
        }
    }

    private fun Player.chooseRoute(wood: Boolean) {
        set("unstable_foundations_route", if (wood) 2 else 0)
        supply(routeTool)
        advance("blockage")
        speech(if (wood) "unstable_voice_roddeck_chop_wall" else "unstable_voice_roddeck_mine_wall")
    }

    private suspend fun Player.breakWall(target: GameObject, wood: Boolean) {
        if (!inUnstableFoundations || wood != woodcutting || phase !in setOf("blockage", "practice", "clear_exit")) return
        if (!owns(routeTool)) {
            message("You'll need the tool Roddeck gave you.")
            return
        }
        swingTutorialTool(wood, 2)
        if (!inUnstableFoundations || wood != woodcutting || phase !in setOf("blockage", "practice", "clear_exit") || !owns(routeTool)) return
        if (levels.getMax(routeSkill) < 2) {
            set("unstable_foundations_route", if (wood) 3 else 1)
            val firstAttempt = phase == "blockage"
            advance("practice")
            if (firstAttempt) speech(if (wood) "unstable_voice_roddeck_practice_chop" else "unstable_voice_roddeck_practice_mine")
            message("You need level 2 to clear this blockage. Practise nearby first.")
            return
        }
        if (inventory.add(if (wood) "root_chippings" else "stone_clippings")) {
            target.anim(if (wood) "unstable_break_roots" else "unstable_break_rock")
            target.replace(if (wood) "unstable_blockage_roots_open" else "unstable_blockage_rock_open")
            advance("passage")
            speech("unstable_voice_roddeck_hole")
        }
    }

    private suspend fun Player.practice(wood: Boolean) {
        if (!inUnstableFoundations || wood != woodcutting || phase !in setOf("practice", "clear_exit") || !owns(routeTool)) return
        if (levels.getMax(routeSkill) < 3) {
            swingTutorialTool(wood, 3)
            if (!inUnstableFoundations || wood != woodcutting || phase !in setOf("practice", "clear_exit") || !owns(routeTool)) return
            // Tutorial experience is fixed, not affected by world XP multipliers.
            val xp = (experience.get(routeSkill) + 42.0).coerceAtMost(Level.experience(routeSkill, 3))
            experience.set(routeSkill, xp)
            if (levels.getMax(routeSkill) >= 2) {
                val justReachedLevel = phase == "practice"
                advance("clear_exit")
                if (justReachedLevel) speech(if (wood) "unstable_voice_roddeck_level_chop" else "unstable_voice_roddeck_level_mine")
            }
        } else {
            message("You have learnt enough to clear the blockage.")
        }
    }

    private suspend fun Player.swingTutorialTool(wood: Boolean, ticks: Int) {
        anim(if (wood) "bronze_hatchet_chop" else "bronze_pickaxe_swing_low", override = true)
        delay(ticks)
        clearAnim()
    }

    private fun Player.finish(skipped: Boolean) {
        if (!inUnstableFoundations) return
        val skill = routeSkill
        clear("unstable_foundations_active")
        experience.clearLimits()
        set(QUEST, "completed")
        set("unstable_foundations_account_type", 3)
        set("tutorial_complete", true)
        set("creation", System.currentTimeMillis())
        clear("task_pinned")
        clear("task_pin_slot")
        clear("tab_flash")
        clearHints()
        clearCamera()
        clearMinimap()
        inventory.clear()
        equipment.clear()
        clearInstance()
        tele(EXIT)
        options.set(4, "Trade with")
        options.set(7, "Req Assist")
        if (!skipped) {
            experience.set(skill, Level.experience(skill, 4))
            inc("quest_points", 1)
        }
        starterKit(this)
        for (name in GameFrame.components) {
            interfaces.sendVisibility(interfaces.gameFrame, GameFrame.tabComponent(name), true)
            if (!hasOpen(name)) open(name)
        }
        if (!skipped) {
            questComplete("Unstable Foundations", "1 Quest Point", "Level 4 ${skill.name}", item = routeTool)
        } else {
            message("Welcome to Lumbridge.")
        }
    }

    private fun Player.replenishGear() {
        for (item in gear) {
            val tile = at(3681, 4943)
            if (!owns(item) && FloorItems.at(tile).none { it.id == item }) {
                FloorItems.add(tile, item, 1, owner = this)
            }
        }
    }

    private fun Player.remainingRags() = listOf(LEFT, RIGHT).count { get(it, 0) < 1 }

    private fun Player.replenishSupplies() {
        val remainingPillars = listOf(LEFT, RIGHT).count { get(it, 0) < 1 }
        if (remainingPillars > 0 && !owns("oily_cloth") && !owns("cloth_unstable_foundations") && inventory.count("rag") + inventory.count("oily_rag") < remainingPillars) supply("cloth_unstable_foundations")
        if (remainingPillars > 0) supply("sir_vants_oil_can")
        if (get(LEFT, 0) < 2) supply("fuse")
        if (get(RIGHT, 0) < 2) supply("fuse_2")
        val desired = if (phase == "light") 1 else 2
        if (inventory.count("tinderbox") < desired) inventory.add("tinderbox", desired - inventory.count("tinderbox"))
    }

    private fun Player.supply(id: String) {
        if (!owns(id)) inventory.add(id)
    }

    private fun Player.bothPillars(state: Int) = get(LEFT, 0) >= state && get(RIGHT, 0) >= state
    private fun Player.pillarKey(target: GameObject) = if (target.tile.minus(instanceOffset()).y == 4959) LEFT else RIGHT
    private fun Player.kitReturned(): Boolean = returnable.none { owns(it) }
    private val Player.phase: String get() = quest(QUEST)
    private val Player.sabotage: Boolean get() = questStage(QUEST) in 96..110
    private val Player.routeSkill: Skill get() = if (woodcutting) Skill.Woodcutting else Skill.Mining
    private val Player.routeTool: String get() = if (woodcutting) "bronze_hatchet" else "bronze_pickaxe"

    companion object {
        const val QUEST = "unstable_foundations"
        private const val GOBLIN = "goblin_level_2_23"
        private const val LEFT = "unstable_foundations_pillar_left"
        private const val RIGHT = "unstable_foundations_pillar_right"
        private const val PILLARS = "unstable_pillar_left,unstable_pillar_right,unstable_pillar_unprepared,unstable_pillar_oiled,unstable_pillar_fused"
        private const val RETURNABLE = "bronze_sword,bronze_platebody,bronze_sq_shield,sir_vants_oil_can,tinderbox,rag,oily_rag,cloth_unstable_foundations,oily_cloth,fuse,fuse_2"
        private val returnable = RETURNABLE.split(",")
        private val gear = listOf("bronze_sword", "bronze_platebody", "bronze_sq_shield")
        private val equipPhases = setOf("equip", "equip_items")
        private val fightPhases = setOf("fight", "fight_ready")
        val START = Tile(3678, 4937)
        val EXIT = Tile(3207, 3240)

        private fun Player.at(x: Int, y: Int): Tile = Tile(x, y).add(instanceOffset())
        private fun Player.owns(id: String): Boolean = inventory.contains(id) || equipment.contains(id)
        private val Player.baitPlaced: Boolean get() = get("unstable_foundations_bowl", 0) == 1

        private fun Player.needsSupplies(phase: String): Boolean {
            val remaining = listOf(LEFT, RIGHT).count { get(it, 0) < 1 }
            val oily = inventory.count("oily_rag")
            val dry = inventory.count("rag") + if (owns("cloth_unstable_foundations")) 2 else 0
            val available = oily + dry + if (owns("oily_cloth")) 2 else 0
            return when (phase) {
                "sabotage", "oil", "rags" ->
                    remaining > available ||
                        remaining > oily + (if (owns("oily_cloth")) 2 else 0) &&
                        !owns("sir_vants_oil_can")
                "fuses" -> inventory.count("fuse") + inventory.count("fuse_2") < listOf(LEFT, RIGHT).count { get(it, 0) < 2 }
                "tinder" -> inventory.count("tinderbox") < 2
                "light" -> inventory.count("tinderbox") < 1
                else -> false
            }
        }

        private fun Player.awaitingSupplyInstructions(): Boolean = quest(QUEST) == "sabotage" &&
            owns("cloth_unstable_foundations") &&
            !needsSupplies("sabotage") &&
            !get("unstable_foundations_supplies_explained", false)

        private fun Player.pillarHint(state: Int) = at(3672, if (get(LEFT, 0) < state) 4959 else 4967)
        private val Player.woodcutting: Boolean get() = get("unstable_foundations_route", 0) >= 2

        fun unlockedTab(player: Player, name: String): Boolean {
            if (!player.inUnstableFoundations) return true
            val stage = player.questStage(QUEST)
            return when (name) {
                "chat_box", "chat_background", "filter_buttons", "private_chat", "health_orb", "energy_orb", "task_popup", "task_system", "options", "area_status_icon" -> true
                "inventory" -> stage >= 15
                "worn_equipment" -> stage >= 20
                "combat_styles", "stats" -> stage >= 35
                "quest_journals" -> stage >= 50
                else -> false
            }
        }

        private fun Player.advance(next: String) {
            set(QUEST, next)
            render()
        }

        private fun Player.render() {
            set("task_area", QUEST)
            val task = when (questStage(QUEST)) {
                5, 6 -> 3522
                7, 9 -> 3500
                10 -> 3501
                15 -> 3502
                20, 25, 30 -> 3503
                35, 40 -> 3504
                45 -> 3505
                50, 55 -> 3506
                60 -> 3508
                62 -> 3509
                65, 75 -> 3507
                70 -> 3523
                80, 90 -> 3510
                93 -> 3511
                in 96..117 -> 3512
                125 -> 3513
                in 128..165 -> 3514
                170 -> 3519
                else -> 3522
            }
            val taskChanged = get("task_pinned", 4091) != task
            set("task_pinned", task)
            set("task_pin_slot", 1)
            clearHints()
            val phase = quest(QUEST)
            val hint = when (phase) {
                "camera", "meet", "assist", "plan" -> at(3680, 4944)
                "gear" -> at(3681, 4943)
                "wall", "ramp" -> when {
                    !owns("drugged_meat") -> at(3683, 4941)
                    !owns("plank_unstable_foundations") -> at(3683, 4943)
                    else -> at(3683, 4944)
                }
                "climb" -> if (owns("drugged_meat")) at(3683, 4944) else at(3683, 4941)
                "bait" -> when {
                    baitPlaced && tile.minus(instanceOffset()).y > 4944 -> at(3683, 4944)
                    baitPlaced -> at(3680, 4944)
                    owns("drugged_meat") && tile.minus(instanceOffset()).y > 4944 -> at(3665, 4963)
                    owns("drugged_meat") || tile.minus(instanceOffset()).y > 4944 -> at(3683, 4944)
                    else -> at(3683, 4941)
                }
                "supplies" -> at(3673, 4961)
                "sabotage", "oil", "rags" -> when {
                    needsSupplies(phase) -> at(3675, 4957)
                    awaitingSupplyInstructions() -> at(3673, 4961)
                    owns("oily_rag") -> pillarHint(1)
                    else -> null
                }
                "fuses" -> if (needsSupplies(phase)) at(3675, 4957) else pillarHint(2)
                "tinder" -> if (needsSupplies(phase)) at(3675, 4957) else at(3673, 4961)
                "light" -> if (needsSupplies(phase)) at(3675, 4957) else at(3672, 4967)
                "collapse" -> at(3678, 4954)
                "return_kit" -> at(3673, 4961)
                "choose" -> at(3674, 4961)
                "blockage", "clear_exit", "passage" -> at(3662, if (woodcutting) 4966 else 4963)
                "practice" -> if (woodcutting) at(3677, 4973) else at(3665, 4966)
                "advisor" -> at(3658, 4970)
                "ladder" -> at(3654, 4973)
                else -> null
            }
            val npcTarget = when (phase) {
                "camera", "meet", "assist", "plan", "supplies", "return_kit" -> {
                    NPCs.findOrNull(tile.regionLevel) { !it.hide && (it.id == "unstable_sir_vant_door" || it.id == "sir_vant_falador_2") }
                }
                "bait" -> if (baitPlaced && tile.minus(instanceOffset()).y <= 4944) NPCs.findOrNull(tile.regionLevel, "unstable_sir_vant_door") else null
                "sabotage" -> if (awaitingSupplyInstructions()) NPCs.findOrNull(tile.regionLevel, "sir_vant_falador_2") else null
                "tinder" -> if (!needsSupplies(phase)) NPCs.findOrNull(tile.regionLevel, "sir_vant_falador_2") else null
                in fightPhases -> NPCs.findOrNull(tile.regionLevel, GOBLIN)
                "choose", "advisor" -> NPCs.findOrNull(tile.regionLevel) { !it.hide && it.id == "unstable_roddeck" }
                else -> null
            }
            if (npcTarget != null) {
                markHint(npcTarget)
            } else if (hint != null) {
                val height = when {
                    hint == at(3683, 4941) || hint == at(3675, 4957) -> 125
                    hint == at(3672, 4959) || hint == at(3672, 4967) -> 150
                    phase in setOf("camera", "meet", "assist", "plan", "supplies", "return_kit", "choose", "advisor") || awaitingSupplyInstructions() -> 150
                    else -> 0
                }
                markHint(hint, radius = 2, height = height)
            }
            if (phase in setOf("wall", "ramp") && !owns("plank_unstable_foundations")) {
                val plankTile = at(3683, 4943)
                if (FloorItems.at(plankTile).none { it.id == "plank_unstable_foundations" }) {
                    FloorItems.add(plankTile, "plank_unstable_foundations", 1, owner = this)
                }
            }
            for (component in GameFrame.components) {
                val visible = unlockedTab(this, component)
                interfaces.sendVisibility(interfaces.gameFrame, GameFrame.tabComponent(component), visible)
                if (visible && !hasOpen(component) && !(component == "inventory" && hasOpen("equipment_bonuses"))) open(component)
            }
            // Stock CS2 3977 redraws the selected task description from its index.
            // Updating pinned varbits alone leaves an already-open description stale.
            if (taskChanged && hasOpen("task_system")) {
                set("task_slot_selected", 1)
                sendScript("task_summary_refresh", task)
            }
            set(
                "tab_flash",
                when (phase) {
                    "gear" -> "Inventory"
                    "equip" -> "WornEquipment"
                    "fight" -> "CombatStyles"
                    "journal" -> "QuestJournals"
                    "practice" -> "Stats"
                    else -> "None"
                },
            )
            // CS2 736 positions arrows in the top-level frame. Subinterface coordinates
            // lack the hosting frame offset, so highlight the actual native widgets instead.
            when (phase) {
                "close_equipment" -> {
                    resetEquipmentButton()
                    clearInterfaceArrow()
                    // 667:74 is the X; 75 is the title. 832 is its stock hover sprite.
                    interfaces.sendSprite("equipment_bonuses", "close_icon", 832)
                    interfaces.sendText("equipment_bonuses", "close", "Equipment Bonuses - click X to close")
                }
                "camera", "meet" -> if (get("unstable_foundations_task_hint_seen", false)) clearInterfaceArrow() else pointAtTaskSystem()
                "map" -> if (hasOpen("quest_scroll")) clearInterfaceArrow() else pointAtMap()
                "compass" -> if (hasOpen("world_map")) clearInterfaceArrow() else pointAtCompass()
                else -> {
                    clearInterfaceArrow()
                    if (phase !in equipPhases) resetEquipmentButton()
                }
            }
            message(hintText(phase))
        }

        // Native equipment button background scripts (the same ones its hover handlers use).
        private fun Player.highlightEquipmentButton() {
            clearInterfaceArrow()
            sendScript(1152, listOf((387 shl 16) or 40))
        }

        private fun Player.resetEquipmentButton() {
            if (hasOpen("worn_equipment")) sendScript(1150, listOf((387 shl 16) or 40))
        }

        // Native script 736 takes resizable first, fixed second (see stock script 2756).
        private fun Player.pointAtTaskSystem() = sendScript("arrow_set", (746 shl 16) or 36, -1, (548 shl 16) or 129, -1)
        private fun Player.pointAtMap() = sendScript("arrow_set", (746 shl 16) or 178, -1, (548 shl 16) or 179, -1)
        private fun Player.pointAtCompass() = sendScript("arrow_set", (746 shl 16) or 170, -1, (548 shl 16) or 177, -1)

        private fun Player.clearInterfaceArrow() = sendScript("arrow_set", -1, -1, -1, -1)

        private fun Player.hintText(phase: String) = when (phase) {
            "camera", "meet" -> "Rotate your camera and speak to Sir Vant."
            "gear" -> "Collect the squire's equipment."
            "equip" -> "Open the Worn Equipment tab, or equip the three items from your inventory."
            "equip_items" -> "Equip the sword, shield and armour from your inventory."
            "close_equipment" -> "Close the Equipment Stats window."
            "fight" -> "Open Combat Styles, then attack the goblin beside the bag."
            "fight_ready" -> "Attack and defeat the goblin beside Sir Vant's bag."
            "plan" -> "Talk to Sir Vant to find out his plan."
            "journal" -> "Open the Quest List tab."
            "journal_list" -> "Click Unstable Foundations in the Quest List."
            "map" -> "Close your quest journal, then click the world map globe."
            "compass" -> "Close the world map and click the compass to face north."
            "wall", "ramp" -> when {
                !owns("drugged_meat") -> "Search Sir Vant's bag for the drugged meat."
                !owns("plank_unstable_foundations") -> "Pick up the plank beside the low wall."
                else -> "Use the plank on the low wall to make a ramp."
            }
            "climb" -> if (!owns("drugged_meat")) "Search Sir Vant's bag for the drugged meat before climbing over." else "Climb over the ramp."
            "bait" -> when {
                baitPlaced && tile.minus(instanceOffset()).y > 4944 -> "Return over the ramp to Sir Vant and tell him the meat is in the bowl."
                baitPlaced -> "Tell Sir Vant you have put the drugged meat in the bowl."
                owns("drugged_meat") && tile.minus(instanceOffset()).y > 4944 -> "Place the drugged meat in the dragon's food bowl."
                owns("drugged_meat") -> "Climb over the ramp with the drugged meat."
                tile.minus(instanceOffset()).y > 4944 -> "Climb back over the ramp and search Sir Vant's bag for the drugged meat."
                else -> "Search Sir Vant's bag for the drugged meat."
            }
            "sleep" -> "Watch the dragon walk to the bowl, eat the bait and fall asleep."
            "supplies" -> "Speak to Sir Vant beside the sleeping dragon."
            "sabotage", "oil", "rags" -> when {
                needsSupplies(phase) -> "Search Sir Vant's bag for the cloth, oil, fuses and tinderboxes."
                awaitingSupplyInstructions() -> "Speak to Sir Vant again to learn how to use the supplies."
                owns("oily_cloth") -> "Right-click the oiled cloth and choose Rip to make two oily rags."
                owns("cloth_unstable_foundations") -> "Use Sir Vant's oil can on the cloth, or rip the cloth into two rags first."
                owns("rag") && inventory.count("oily_rag") < listOf(LEFT, RIGHT).count { get(it, 0) < 1 } -> "Use the oil can on each dry rag to soak it in oil."
                else -> "Use an oily rag on each of the two wooden pillars."
            }
            "fuses" -> if (needsSupplies(phase)) "Search Sir Vant's bag for the remaining fuses." else "Use one fuse on each prepared wooden pillar."
            "tinder" -> if (needsSupplies(phase)) "Search Sir Vant's bag for the two tinderboxes." else "Use a tinderbox on Sir Vant so he can light his pillar."
            "light" -> if (needsSupplies(phase)) "Search Sir Vant's bag for a tinderbox." else "Use your tinderbox on the highlighted pillar furthest from Sir Vant."
            "collapse" -> "Run to the highlighted safe passage before the roof falls!"
            "return_kit" -> "Return the borrowed kit to Sir Vant."
            "choose", "advisor" -> "Speak to Roddeck."
            "blockage", "practice", "clear_exit" -> "Use your chosen skill to clear the blockage."
            "passage" -> "Climb through the opening."
            "ladder" -> "Climb the ladder to leave the cellar."
            else -> "Speak to Sir Vant."
        }
    }
}

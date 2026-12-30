package content.entity.player.modal.tab

import content.achievement.Tasks
import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.gfx.areaGfx
import content.entity.player.dialogue.type.statement
import content.quest.questCompleted
import content.quest.questStage
import net.pearx.kasechange.toSnakeCase
import world.gregs.voidps.cache.definition.Params
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.map.collision.blocked
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

class Emotes : Script {

    companion object {
        /**
         * The Goblin emotes are unlocked partway through The Lost Tribe, which shares varbit 532 with the quest's progress.
         */
        const val GOBLIN_EMOTES_STAGE = 7

        private val MUSICIAN_TILE = Tile(2630, 3196)
        private val TIFFY_TILE = Tile(2997, 3373)

        val unlockableEmotes = listOf(
            "glass_box", "climb_rope", "lean", "glass_wall", "idea", "stomp", "flap", "slap_head", "zombie_walk", "zombie_dance",
            "zombie_hand", "scared", "bunny_hop", "snowman_dance", "air_guitar", "safety_first", "explore", "trick", "freeze", "give_thanks",
            "around_the_world_in_eggty_days", "dramatic_point", "faint", "puppet_master", "taskmaster", "seal_of_approval",
        )
    }

    init {
        playerSpawn {
            val item = equipped(EquipSlot.Cape)
            set("unlocked_emote_skillcape", item.def.contains(Params.SKILLCAPE_SKILL) || item.id == "quest_point_cape")
        }

        interfaceRefresh("emotes") {
            interfaceOptions.unlockAll("emotes", "emotes", 0..190)
        }

        interfaceOption(id = "emotes:*") {
            val id = it.option.toSnakeCase()
            val componentId = InterfaceDefinitions.getComponent(it.id, it.component)!!
            if (componentId.index > 23 && !unlocked(id, it.option)) {
                return@interfaceOption
            }
            when (id) {
                "skillcape" -> {
                    val cape = equipped(EquipSlot.Cape)
                    val skill: Skill? = cape.def.getOrNull<Int>("skillcape_skill")?.let { int -> Skill.all[int] }
                    when {
                        cape.id == "quest_point_cape" -> playSkillCapeEmote("quest_point")
                        cape.id == "dungeoneering_master_cape" -> playDungeoneeringMasterCapeEmote()
                        skill == Skill.Dungeoneering -> playDungeoneeringCapeEmote()
                        skill != null -> playSkillCapeEmote(skill.name.lowercase())
                    }
                }
                "seal_of_approval" -> playSealOfApprovalEmote()
                "give_thanks" -> playGiveThanksEmote()
                "angry" if equipped(EquipSlot.Hat).id == "a_powdered_wig" -> playEnhancedEmote(id)
                "yawn" if equipped(EquipSlot.Hat).id == "sleeping_cap" -> playEnhancedYawnEmote()
                "bow" if equipped(EquipSlot.Legs).id == "pantaloons" -> playEnhancedEmote(id)
                "dance" if equipped(EquipSlot.Legs).id == "flared_trousers" -> playEnhancedEmote(id)
                "flap" if equipped(EquipSlot.Feet).id == "chicken_feet" && equipped(EquipSlot.Legs).id == "chicken_legs" && equipped(EquipSlot.Chest).id == "chicken_wings" && equipped(EquipSlot.Hat).id == "chicken_head" -> playEnhancedEmote(id)
                else -> {
                    if (id == "air_guitar") {
                        jingle(id)
                        if (tile.within(MUSICIAN_TILE, 8)) {
                            set("living_on_a_prayer_task", true)
                        }
                    }
                    if (id == "salute" || id == "goblin_salute") {
                        saluteTiffy()
                    }
                    if (id == "flap" || id == "slap_head" || id == "idea" || id == "stomp") {
                        Tasks.step(this, "unlocking_your_emotions_task", id, ordered = false)
                    }
                    gfx("emote_$id")
                    emoteDelay("emote_$id")
                }
            }
        }

        slotChanged("worn_equipment", EquipSlot.Cape) {
            set("unlocked_emote_skillcape", it.item.def.contains(Params.SKILLCAPE_SKILL) || it.item.id == "quest_point_cape")
        }
    }

    private fun Player.saluteTiffy() {
        val legs = equipped(EquipSlot.Legs).id
        val initiate = equipped(EquipSlot.Hat).id == "initiate_sallet" && equipped(EquipSlot.Chest).id == "initiate_hauberk" && (legs == "initiate_cuisse" || legs == "initiate_tasset")
        if (initiate && tile.within(TIFFY_TILE, 5)) {
            set("look_spiffy_for_tiffy_task", true)
        }
    }

    suspend fun Player.unlocked(id: String, emote: String): Boolean {
        if (emote.startsWith("Goblin")) {
            if (questCompleted("the_lost_tribe") || questStage("the_lost_tribe") >= GOBLIN_EMOTES_STAGE) {
                return true
            }
            statement("This emote can be unlocked during the Lost Tribe quest.")
            return false
        }
        if (emote == "Taskmaster") {
            if (get("task_progress_overall", 0) < 417) {
                statement("Complete the Task Master achievement to unlock this emote.")
                return false
            }
            return areaClear(this)
        }
        if (!get("unlocked_emote_$id", false)) {
            when (emote) {
                "Glass Wall", "Glass Box", "Climb Rope", "Lean" -> statement("This emote can be unlocked during the mine random event.")
                "Zombie Dance", "Zombie Walk" -> statement("This emote can be unlocked during the gravedigger random event.")
                "Scared", "Trick", "Puppet master", "Zombie Hand" -> statement("This emote can be unlocked by playing a Halloween seasonal quest.")
                "Bunny Hop", "Around the World in Eggty Days" -> statement("This emote can be unlocked by playing an Easter seasonal event.")
                "Skillcape" -> message("You need to be wearing a skillcape in order to perform that emote.")
                "Air Guitar" -> message("You need to have 500 music tracks unlocked to perform that emote.")
                "Safety First" -> {
                    statement(
                        """
                       You can't use this emote yet. Visit the Stronghold of Player Safety to
                       unlock it.
                    """,
                    )
                }
                "Explore" -> {
                    statement(
                        """
                        You can't use this emote yet. You will need to complete the Beginner
                        Tasks in the Lumbridge and Draynor Achievement Diary to use it.
                    """,
                    )
                }
                "Give Thanks" -> message("This emote can be unlocked by playing a Thanksgiving seasonal event.")
                "Snowman Dance", "Freeze", "Dramatic Point", "Seal of Approval" -> statement("This emote can be unlocked by playing a Christmas seasonal event.")
                "Flap", "Slap Head", "Idea", "Stomp" -> {
                    statement(
                        """
                        You can't use that emote yet. Visit the Stronghold of Security to
                        unlock it.
                    """,
                    )
                }
                "Faint" -> statement("This emote can be unlocked by completing the mime court case.")
            }
            return false
        }
        if (emote == "Skillcape" && equipped(EquipSlot.Cape).id == "dungeoneering_master_cape" && !areaClear(this)) {
            return false
        }
        return true
    }

    fun areaClear(player: Player): Boolean {
        Direction.all.forEach {
            if (player.blocked(it)) {
                player.message("You need a clear area to perform this emote.")
                return false
            }
        }
        return true
    }

    /**
     * Stops the player from moving until the emote ends, then they carry on to where they were going
     * https://youtu.be/YyS0R7h-3Wo?t=16
     */
    private suspend fun Player.emoteDelay(id: String) {
        val ticks = anim(id)
        // -1 blocks movement for good, e.g. duels without movement
        if (get("movement_delay", 0) != -1 && remaining("movement_delay") < ticks) {
            start("movement_delay", ticks)
        }
        delay(ticks)
    }

    suspend fun Player.playEnhancedEmote(type: String) {
        emoteDelay("emote_enhanced_$type")
    }

    suspend fun Player.playEnhancedYawnEmote() {
        gfx("emote_enhanced_yawn")
        emoteDelay("emote_enhanced_yawn")
    }

    suspend fun Player.playGiveThanksEmote() {
        gfx("emote_give_thanks")
        emoteDelay("emote_turkey_transform")
        transform("turkey")
        emoteDelay("emote_turkey_dance")
        gfx("emote_give_thanks")
        clearTransform()
        emoteDelay("emote_turkey_return")
    }

    suspend fun Player.playSealOfApprovalEmote() {
        gfx("emote_seal_of_approval")
        emoteDelay("emote_seal_of_approval")
        transform("seal")
        emoteDelay("emote_seal_clap")
        emoteDelay("emote_seal_return")
        gfx("emote_seal_of_approval")
        clearTransform()
        emoteDelay("emote_seal_stand")
    }

    suspend fun Player.playSkillCapeEmote(skill: String) {
        gfx("emote_$skill")
        emoteDelay("emote_$skill")
    }

    suspend fun Player.playDungeoneeringCapeEmote() {
        gfx("emote_dungeoneering_start")
        emoteDelay("emote_dungeoneering_start")
        when (random.nextInt(3)) {
            0 -> {
                transform("primal_warrior")
                emoteDelay("emote_dungeoneering_melee")
            }
            1 -> {
                transform("celestial_mage")
                emoteDelay("emote_dungeoneering_mage")
            }
            2 -> {
                transform("sagittarian_ranger")
                emoteDelay("emote_dungeoneering_range")
            }
        }
        clearTransform()
    }

    suspend fun Player.playDungeoneeringMasterCapeEmote() {
        val direction = direction
        transform("sagittarian_ranger")
        gfx("emote_dung_master_bow")
        var tile = tile.add(direction.rotate(1))
        var rotation = this.tile.delta(tile).toDirection().rotate(2).inverse()
        areaGfx("emote_dung_master_hobgoblin", tile, rotation = rotation)
        emoteDelay("emote_dung_master_bow")

        transform("celestial_mage")
        gfx("emote_dung_master_spell")
        tile = this.tile.add(direction.rotate(7))
        rotation = this.tile.delta(tile).toDirection().rotate(4).inverse()
        areaGfx("emote_dung_master_gravecreeper", tile, rotation = rotation)
        emoteDelay("emote_dung_master_spell")

        transform("primal_warrior")
        gfx("emote_dung_master_return")
        tile = this.tile.add(direction)
        rotation = direction.inverse().rotate(7)
        areaGfx("emote_dung_master_flesh_spoiler", tile, rotation = rotation)
        tile = this.tile.add(direction.inverse())
        rotation = direction.rotate(3)
        areaGfx("emote_dung_master_cursebearer", tile, rotation = rotation)
        emoteDelay("emote_dung_master_sword")

        clearTransform()
    }
}

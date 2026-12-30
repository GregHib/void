package content.activity.shooting_star

import com.github.michaelbull.logging.InlineLogger
import content.activity.shooting_star.ShootingStarHandler.currentActiveObject
import content.activity.shooting_star.ShootingStarHandler.currentStarTile
import content.activity.shooting_star.ShootingStarHandler.totalCollected
import content.entity.combat.hit.damage
import content.entity.player.dialogue.Disheartened
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.command.adminCommand
import world.gregs.voidps.engine.client.command.stringArg
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.Colours
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.chat.toTag
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.mode.interact.Interact
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.obj.*
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.map.collision.blocked
import world.gregs.voidps.engine.timer.*
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlin.text.toIntOrNull

class ShootingStar : Script {

    val logger = InlineLogger()

    init {
        worldSpawn {
            if (Settings["events.shootingStars.enabled", false]) {
                eventUpdate()
            }
        }

        playerSpawn {
            if (get("shooting_star_bonus_ore", 0) > 0) {
                timers.restart("shooting_star_bonus_ore_timer")
            }
        }

        timerStart("mining") {
            val target = (mode as? Interact)?.target as? GameObject ?: return@timerStart Timer.CONTINUE
            if (target.id.startsWith("crashed_star")) {
                if (ShootingStarHandler.isEarlyBird()) {
                    message("Congratulations! You were the first person to find this star!")
                    exp(Skill.Mining, levels.get(Skill.Mining) * 75.0)
                }
            }
            Timer.CONTINUE
        }

        timerStart("shooting_star_bonus_ore_timer") { TimeUnit.SECONDS.toTicks(1) }

        timerTick("shooting_star_bonus_ore_timer") {
            if (dec("shooting_star_bonus_ore") <= 0) Timer.CANCEL else Timer.CONTINUE
        }

        timerStop("shooting_star_bonus_ore_timer") {
            message("<dark_red>The ability to mine an extra ore has worn off.")
        }

        settingsReload {
            if (Settings["events.shootingStars.enabled", false] && !World.contains("shooting_star_event_timer")) {
                eventUpdate()
            } else if (!Settings["events.shootingStars.enabled", false] && World.contains("shooting_star_event_timer")) {
                World.clearQueue("shooting_star_event_timer")
                ShootingStarHandler.nextLocation = null
            }
        }

        objectDespawn("shooting_star_tier_1") {
            areaSound("star_meteor_despawn", tile, radius = 15)
            cleanseEvent(false)
        }

        objectApproach("Prospect", "crashed_star_tier_#") { (target) ->
            if (queue.contains("prospect")) {
                return@objectApproach
            }
            approachRange(1)
            arriveDelay()
            val starPayout = target.def["collect_for_next_layer", -1]
            message("You examine the crashed star...")
            delay(4)
            if (!target.def(this).stringId.startsWith("crashed_star_tier_")) {
                message("Star has been mined...")
            } else if (starPayout != -1) {
                val percentageCollected = getLayerPercentage(totalCollected, starPayout)
                message("There is $percentageCollected% left of this layer.")
            }
        }

        npcOperate("Talk-to", "star_sprite") {
            npc<Happy>("Thank you for helping me out of here")
            val starDustCount = inventory.count("stardust")
            if (inventory.isFull()) {
                message("Inventory full. To make more room, sell, drop or bank something.", ChatType.Game)
            } else if (starDustCount == 0) {
                npc<Disheartened>("You don't seem to have any stardust that I can exchange for a reward")
            } else if (starDustCount > 0) {
                val rewards = calculateRewards(starDustCount)
                inventory.remove("stardust", starDustCount)
                val messageBuilder = StringBuilder("Also, ")
                rewards.entries.forEachIndexed { index, (reward, amount) ->
                    inventory.add(reward, amount)
                    if (index == 0) {
                        messageBuilder.append("have $amount $reward")
                    } else {
                        messageBuilder.append(", $amount ${reward.replace("_", " ").replace("noted", "").plural(amount)}")
                    }
                }
                if (!ShootingStarHandler.rewardPlayerBonusOre(this)) {
                    npc<Happy>("I have rewarded you by making it so you can mine extra ore for the next 15 minutes, $messageBuilder.")
                    givePlayerBonusOreReward(this)
                } else {
                    npc<Happy>("You already have the ability to mine an extra ore, ${messageBuilder.replace(0, 4, "However")}.")
                }
            }
        }
        adminCommand("star", stringArg("minutes"), desc = "Start a new shooting star event in [minutes]", handler = ::spawn)
    }

    fun spawn(player: Player, args: List<String>) {
        cleanseEvent(true)
        val minutes = args[0].toIntOrNull()
        if (minutes != null) {
            World.clearQueue("shooting_star_event_timer")
            eventUpdate(minutes)
        } else {
            World.clearQueue("shooting_star_event_timer")
            ShootingStarHandler.nextLocation = null
        }
    }

    fun eventUpdate() {
        val minutes = Settings["events.shootingStars.minRespawnTimeMinutes", 60]..Settings["events.shootingStars.maxRespawnTimeMinutes", 60]
        eventUpdate(minutes.random(random))
    }

    fun eventUpdate(minutes: Int) {
        val ticks = TimeUnit.MINUTES.toTicks(minutes)
        ShootingStarHandler.nextLocation = StarLocationData.entries.random()
        ShootingStarHandler.nextTier = random.nextInt(1, 9)
        ShootingStarHandler.nextStarTick = GameLoop.tick + ticks
        World.queue("shooting_star_event_timer", ticks) {
            if (currentStarTile != Tile.EMPTY) {
                cleanseEvent(true)
                logger.info { "There was already an active star, deleted it and started a new event" }
            }
            startCrashedStarEvent()
            eventUpdate()
        }
    }

    fun startCrashedStarEvent() {
        val location = ShootingStarHandler.nextLocation ?: StarLocationData.entries.random()
        val tier = if (ShootingStarHandler.nextTier == 0) random.nextInt(1, 9) else ShootingStarHandler.nextTier
        ShootingStarHandler.nextLocation = null
        ShootingStarHandler.nextTier = 0
        currentStarTile = location.tile
        if (Settings["world.messages", false]) {
            for (player in Players) {
                player.message("${Colours.DARK_RED.toTag()}A star has crashed at ${location.description}.")
            }
        }
        logger.info { "Crashed star event has started at: $location (${currentStarTile.x}, ${currentStarTile.y}) tier $tier." }
        val shootingStarShadow = NPCs.add("shooting_star_shadow", Tile(currentStarTile.x, currentStarTile.y + 6), Direction.NONE)
        shootingStarShadow.walkTo(currentStarTile, noCollision = true, forceWalk = true)
        areaSound("star_meteor_falling", currentStarTile, radius = 15, delay = 20)
        World.queue("awaiting_shadow_walk", 6) {
            val shootingStarObjectFalling: GameObject = GameObjects.add("crashed_star_falling_object", currentStarTile)
            val under = mutableListOf<Player>()
            for (tile in currentStarTile.toCuboid(2, 2)) {
                for (player in Players.at(tile)) {
                    under.add(player)
                }
            }
            for (player in under) {
                player.damage(random.nextInt(10, 50))
                val direction = Direction.all.first { !player.blocked(it) }
                player.exactMove(direction.delta, 1, direction = direction.inverse())
                player.anim("step_back_startled")
            }
            World.queue("falling_star_object_removal", 1) {
                currentActiveObject = shootingStarObjectFalling.replace("crashed_star_tier_$tier")
                NPCs.remove(shootingStarShadow)
            }
        }
    }

    fun cleanseEvent(forceStopped: Boolean) {
        currentActiveObject?.let { current -> GameObjects.findOrNull(currentStarTile, current.id) }?.remove()
        if (!forceStopped) {
            areaSound("star_sprite_appear", currentStarTile, radius = 10)
            val starSprite = NPCs.add("star_sprite", currentStarTile, Direction.NONE)
            World.queue("start_sprite_despawn_timer", TimeUnit.MINUTES.toTicks(10)) {
                NPCs.remove(starSprite)
            }
        }
        totalCollected = 0
        currentStarTile = Tile.EMPTY
        currentActiveObject = null
        ShootingStarHandler.earlyBird = false
    }

    fun getLayerPercentage(totalCollected: Int, totalNeeded: Int): String {
        val remaining = (totalNeeded - totalCollected).coerceAtLeast(0)
        val percentageRemaining = (remaining.toDouble() / totalNeeded.toDouble()) * 100
        return String.format("%.2f", percentageRemaining)
    }

    fun calculateRewards(stardust: Int): Map<String, Int> {
        val coinsPerStardust = 50002.0 / 200
        val astralRunesPerStardust = 52.0 / 200
        val cosmicRunesPerStardust = 152.0 / 200
        val goldOresPerStardust = 20.0 / 200

        val coins = (coinsPerStardust * stardust).toInt()
        val astralRunes = (astralRunesPerStardust * stardust).roundToInt()
        val cosmicRunes = (cosmicRunesPerStardust * stardust).roundToInt()
        val goldOres = (goldOresPerStardust * stardust).roundToInt()

        return mapOf(
            "coins" to coins,
            "astral_rune" to astralRunes,
            "cosmic_rune" to cosmicRunes,
            "gold_ore_noted" to goldOres,
        )
    }

    fun givePlayerBonusOreReward(player: Player) {
        player["shooting_star_bonus_ore"] = 900
        player.timers.start("shooting_star_bonus_ore_timer")
    }
}

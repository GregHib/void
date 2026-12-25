package content.entity.effect

import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.flagTransform
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.engine.map.collision.CollisionStrategyProvider
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

fun Character.clearTransform() {
    if (this is Player) {
        val weapon = equipped(EquipSlot.Weapon)
        appearance.apply {
            emote = weapon.def["render_emote", 1426]
            transform = -1
            size = 1
            idleSound = -1
            crawlSound = -1
            walkSound = -1
            runSound = -1
            soundDistance = 0
        }
        flagAppearance()
        clear("transform_id")
    } else if (this is NPC) {
        visuals.transform.id = def.id
        flagTransform()
        transformId = id
    }
    collision = remove("old_collision") ?: return
}

fun Character.transform(id: String, collision: Boolean = true) {
    if (id.isBlank() || id == "-1") {
        clearTransform()
        return
    }
    if (this is NPC) {
        transformId = id
    } else {
        this["transform_id"] = id
    }
    val definition = NPCDefinitions.get(id)
    if (this is Player) {
        appearance.apply {
            emote = definition.renderEmote
            transform = definition.id
            size = definition.size
            idleSound = definition.idleSound
            crawlSound = definition.crawlSound
            walkSound = definition.walkSound
            runSound = definition.runSound
            soundDistance = definition.soundDistance
        }
        flagAppearance()
    } else if (this is NPC) {
        visuals.transform.id = definition.id
        flagTransform()
    }
    if (collision) {
        this["old_collision"] = this.collision
        this.collision = CollisionStrategyProvider.get(definition)
    }
}

val Character.transform: String
    get() = if (this is NPC) {
        if (transformed) transformId else ""
    } else {
        this["transform_id", ""]
    }

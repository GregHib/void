package content.minigame.soul_wars

import content.entity.combat.damageDealers
import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Laugh
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.Scared
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.sendLines
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.quest.clearInstance
import content.quest.instance
import content.quest.instanceOffset
import content.quest.largeInstance
import content.quest.setInstanceLogout
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.clearHints
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.moveCamera
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.FontDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.removeToLimit
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.engine.map.zone.DynamicZones
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile

/**
 * Nomad's demonstration of Soul Wars, on a copy of the battlefield.
 * The wording is read from recordings made the week it was released: https://youtu.be/afh7G1-4cMs
 */
class SoulWarsTutorial : Script {
    init {
        // Nothing of the demonstration is kept by logging out part way through
        playerSpawn {
            removeItems()
        }

        // The overlay only redraws a figure when its value arrives
        interfaceOpened("soul_wars_demo") {
            sendVariable("soul_wars_red_avatar_level")
            sendVariable("soul_wars_obelisk_control")
        }

        blockTeleports("You can't teleport out of Nomad's demonstration.") { contains("soul_wars_tutorial") } // TODO proper message

        // However the player goes, a moderator moving them for example, nothing of the demonstration goes with them
        moved {
            if (contains("soul_wars_tutorial") && Instances.owner(tile) != instance()) {
                cleanUp()
            }
        }

        playerDeath { onDeath ->
            if (contains("soul_wars_tutorial")) {
                onDeath.dropItems = false
                onDeath.teleport = SoulWars.LOBBY
            }
        }

        npcOperate("Talk-to", "soul_wars_tutorial_nomad_avatar") {
            if (get("soul_wars_tutorial_stage", 0) == 0) {
                avatars()
            }
        }

        npcOperate("Talk-to", "soul_wars_tutorial_nomad_supplies") {
            if (get("soul_wars_tutorial_stage", 0) == 1) {
                supplies()
            }
        }

        npcOperate("Talk-to", "soul_wars_tutorial_nomad_ruins") {
            when (get("soul_wars_tutorial_stage", 0)) {
                2 -> souls()
                5 -> fragmentTaken()
                else -> objective()
            }
        }

        npcOperate("Talk-to", "soul_wars_tutorial_nomad_obelisk") {
            // A scene the player clicked away from is picked up again by speaking to him
            when (get("soul_wars_tutorial_stage", 0)) {
                6 -> obelisk()
                8 -> captured()
                10 -> charged()
                12 -> enemyBase()
                else -> objective()
            }
        }

        npcOperate("Talk-to", "soul_wars_tutorial_nomad_graveyard") {
            ghost()
        }

        npcOperate("Leave-tutorial", "soul_wars_tutorial_nomad_*") {
            leave()
        }

        objectOperate("Leave-tutorial", "soul_wars_tutorial_portal_*") {
            val finished = get("soul_wars_tutorial_stage", 0) == 14
            leave()
            if (finished) {
                set("soul_wars_tutorial_complete", true)
                returned()
            }
        }

        canAttack("zimberfizz_tutorial_ruins") {
            get("soul_wars_tutorial_stage", 0) == 3
        }

        canAttack("zimberfizz_tutorial_obelisk") {
            get("soul_wars_tutorial_stage", 0) == 7
        }

        npcDeath("zimberfizz_tutorial_ruins") {
            say("I hate this job.")
            for (player in killers(3)) {
                player["soul_wars_tutorial_stage"] = 4
                val item = FloorItems.add(tile, "soul_fragment_tutorial", owner = player)
                player.markHint(item.tile)
                player.objective()
            }
        }

        npcDeath("zimberfizz_tutorial_obelisk") {
            say("Why me?")
            for (player in killers(7)) {
                player["soul_wars_tutorial_stage"] = 8
                // Nothing queued runs while the box telling the player to fight him is open
                player.closeDialogue()
                player.strongQueue("soul_wars_tutorial") {
                    captured()
                }
            }
        }

        taken("soul_fragment_tutorial") {
            if (get("soul_wars_tutorial_stage", 0) != 4) {
                return@taken
            }
            set("soul_wars_tutorial_stage", 5)
            hint("soul_wars_tutorial_nomad_ruins")
            objective()
        }

        // "You can find another in the western ruins."
        destroyed("soul_fragment_tutorial") {
            if (get("soul_wars_tutorial_stage", 0) !in 5..9) {
                return@destroyed
            }
            set("soul_wars_tutorial_stage", 3)
            hint("zimberfizz_tutorial_ruins")
            objective()
        }

        itemOnObjectOperate("soul_fragment_tutorial", "soul_obelisk_tutorial*") { (_, item, slot) ->
            if (get("soul_wars_tutorial_stage", 0) != 9 || !inventory.remove(slot, item.id)) {
                return@itemOnObjectOperate
            }
            set("soul_wars_tutorial_stage", 10)
            set("soul_wars_red_avatar_level", 99)
            statement("You charge the soul obelisk and weaken the enemy avatar.")
            hint("soul_wars_tutorial_nomad_obelisk")
            objective()
        }
    }

    private fun NPC.killers(stage: Int) = damageDealers.keys.filterIsInstance<Player>().filter { it["soul_wars_tutorial_stage", 0] == stage }

    private suspend fun Player.avatars() {
        npc<Happy>("nomad_tutorial", "Welcome to Soul Wars! Let's get started.")
        player<Quiz>("So, what's this place all about?")
        npc<Neutral>("nomad_tutorial", "To the south you will have seen an avatar. You must fight to protect your team's avatar, and defeat the opposing team's avatar.")
        player<Shock>("Are you crazy? Have you seen the size of it?")
        npc<Angry>("nomad_tutorial", "You're here to fight, not whine.")
        player<Quiz>("But how am I supposed to take on one of those?")
        npc<Neutral>("nomad_tutorial", "By capturing the soul obelisk, which lies at the center of the battleground, and offering it soul fragments.")
        npc<Neutral>("nomad_tutorial", "Let's head towards the obelisk now. I can point out some of the important landmarks on the way. Meet me to the north when you are ready to learn more.")
        advance(1, "soul_wars_tutorial_nomad_supplies")
    }

    private suspend fun Player.supplies() {
        npc<Neutral>("nomad_tutorial", "You might find little areas like the one behind me useful for defending your avatar.")
        npc<Neutral>("nomad_tutorial", "During battle, you can gather supplies here to aid you and your team-mates.")
        npc<Neutral>("nomad_tutorial", "The soul obelisk is just a little way from here. Let's continue on; I'll meet you to the east.")
        advance(2, "soul_wars_tutorial_nomad_ruins")
        player<Quiz>("Seriously, why doesn't he just walk?")
        objective()
    }

    private suspend fun Player.souls() {
        npc<Neutral>("nomad_tutorial", "Now, to have a chance against an avatar, you are going to need souls. Lots of souls.")
        player<Quiz>("What am I going to do with souls?")
        npc<Neutral>("nomad_tutorial", "The soul obelisk is immensely powerful and, by channeling souls into it, you can weaken the enemy avatar.")
        player<Quiz>("How does that work, then?")
        npc<Neutral>("nomad_tutorial", "All I know is that it does, and that you should do it. Lots.")
        player<Quiz>("So, where do I get these souls from?")
        npc<Neutral>("nomad_tutorial", "You can slay the creatures that inhabit the arena ruins and harvest their soul fragments.")
        npc<Neutral>("nomad_tutorial", "For the purposes of this demonstration however, we will use my minion Zimberfizz.")
        npc<Angry>("nomad_tutorial", "Zimberfizz! Heel!")
        set("soul_wars_tutorial_stage", 3)
        val zimberfizz = find(this, "zimberfizz_tutorial_ruins")
        zimberfizz?.say("Yes Master?")
        npc<Neutral>("nomad_tutorial", "When you slay a creature in Soul Wars, they will leave a soul fragment behind, which you can use to charge the soul obelisk.")
        npc<Neutral>("nomad_tutorial", "Zimberfizz has such a soul fragment. Why don't you kill him and take it?")
        player<Shock>("You want me to kill him?")
        npc<Angry>("nomad_tutorial", "Yes!")
        zimberfizz?.say("Oh no!")
        hint("zimberfizz_tutorial_ruins")
        objective()
    }

    private suspend fun Player.fragmentTaken() {
        npc<Happy>("nomad_tutorial", "Good job! Let's carry on to the soul obelisk and channel this soul fragment into it. It's just to the east, over a bridge and on a small island.")
        advance(6, "soul_wars_tutorial_nomad_obelisk")
    }

    private suspend fun Player.obelisk() {
        npc<Neutral>("nomad_tutorial", "Here we are at the soul obelisk. Now, in order to channel the soul fragment, you will need to first be in control of the obelisk.")
        player<Quiz>("How do I do that?")
        npc<Neutral>("nomad_tutorial", "Various areas of the battleground can come under your team's control. To gain control, you must have more team members than the opposing team in these areas.")
        npc<Neutral>("nomad_tutorial", "If you outnumber the enemy, you will gradually take control. Let's try it out now.")
        npc<Neutral>("nomad_tutorial", "We shall use Zimberfizz to represent an enemy team member.")
        npc<Angry>("nomad_tutorial", "Minion! Heel!")
        set("soul_wars_tutorial_stage", 7)
        find(this, "zimberfizz_tutorial_obelisk")?.say("Sigh.")
        npc<Angry>("nomad_tutorial", "Come on, give him a good kick.")
        player<Quiz>("I thought he was dead? Didn't we kill him earlier?")
        npc<Laugh>("nomad_tutorial", "Ha! He wishes! No, his service to me is far from over.")
        hint("zimberfizz_tutorial_obelisk")
        objective()
    }

    /**
     * With Zimberfizz gone the player outnumbers the enemy, and the obelisk becomes theirs as Nomad talks
     */
    private suspend fun Player.captured() {
        clearHints()
        player<Sad>("Poor little guy.")
        npc<Laugh>("nomad_tutorial", "Ha! I'm sure he loves the attention, right Zimberfizz?")
        npc<Neutral>("nomad_tutorial", "Right, now that Zimberfizz is no longer in the obelisk's capturable area, you outnumber the enemy! The soul obelisk will now begin to fall under your control.")
        interfaces.sendVisibility("soul_wars_demo", "obelisk_bar", true)
        set("soul_wars_obelisk_control", 10)
        flash("bar")
        statement("Note the <blue>flashing<black> progress bar in the top-right of your screen. As you gain control over an area, this bar will fill with the colour of your team.")
        set("soul_wars_obelisk_control", 5)
        statement("Once the bar is filled with your team's colour, you gain control of the area.")
        set("soul_wars_obelisk_control", 0)
        flash("obelisk")
        val obelisk = GameObjects.findOrNull(spot(OBELISK), "soul_obelisk_tutorial")
        if (obelisk != null) {
            GameObjects.replace(obelisk, "soul_obelisk_tutorial_blue")
        }
        statement("You now have control over the soul obelisk; it has taken on your team's colour as a result. This is also shown by the flashing icon in the top-right of your screen.")
        flash("icons")
        statement("The three flashing icons at the top-right of the screen tell you which team has control of the capturable areas.")
        flash("bar")
        statement("The progress bar, however, will only be displayed if you are inside a capturable area.")
        flash(null)
        npc<Neutral>("nomad_tutorial", "Right. Now, go use the soul fragment on the obelisk and see what happens.")
        set("soul_wars_tutorial_stage", 9)
        markHint(spot(OBELISK))
        objective()
    }

    private suspend fun Player.charged() {
        npc<Happy>("nomad_tutorial", "Good job! Now that you have charged the obelisk, the enemy avatar will have been weakened.")
        flash("level")
        statement("Note the flashing display in the top-right of the screen. See how the red avatar's level has decreased.")
        statement("The level shown here represents the Slayer level that is needed to attack the avatar.")
        val level = levels.getMax(Skill.Slayer)
        if (level < 99) {
            statement("As you have level $level Slayer, you would need to channel more soul fragments into the soul obelisk to weaken the enemy avatar enough to attack it.")
        } else {
            // https://runescape.wiki/w/Soul_Wars?oldid=4447092#Trivia
            statement("As you have $level Slayer, you would now be able to attack the enemy avatar!")
        }
        flash(null)
        player<Quiz>("Say, do you think the enemy avatar minds us weakening it like this?")
        npc<Neutral>("nomad_tutorial", "Hmm, why don't we go find out?")
        enemyBase()
    }

    private suspend fun Player.enemyBase() {
        clearHints()
        set("soul_wars_tutorial_stage", 12)
        open("fade_out")
        delay(4)
        val base = spot(ENEMY_BASE)
        tele(base)
        // Gone by himself if the player walks away part way through
        val nomad = NPCs.add("nomad_tutorial_enemy_base", base.addY(2), ticks = ENEMY_BASE_TICKS)
        delay(2)
        // The camera lingers on the enemy avatar before turning back to the player, the angles are estimates
        moveCamera(base.add(2, 4), 700)
        turnCamera(spot(ENEMY_AVATAR), 500)
        open("fade_in")
        delay(6)
        clearCamera()
        open("soul_wars_demo")
        npc<Neutral>("nomad_tutorial", "So, here we are in the enemy base.")
        player<Quiz>("Is that the enemy avatar over there?")
        npc<Neutral>("nomad_tutorial", "Yeah, and it looks like you made it pretty mad.")
        player<Angry>("What? You're the one that told me to weaken it!")
        npc<Laugh>("nomad_tutorial", "Ha! Don't worry - I won't let it kill you.")
        player<Happy>("Phew!")
        npc<Neutral>("nomad_tutorial", "Of course, that doesn't mean I won't kill you.")
        player<Scared>("What did you say?")
        nomad.face(this)
        gfx("iban_blast_impact")
        say("Argh!")
        anim("human_death")
        delay(4)
        if (nomad.index != -1) {
            NPCs.remove(nomad)
        }
        clearAnim()
        // Nomad's blast is for show, the player is put in their base's graveyard as a ghost without having died
        set("soul_wars_tutorial_stage", 13)
        tele(spot(GRAVEYARD))
        transform("soul_wars_ghost")
        hint("soul_wars_tutorial_nomad_graveyard")
        objective()
    }

    private suspend fun Player.ghost() {
        if (get("soul_wars_tutorial_stage", 0) != 13) {
            objective()
            return
        }
        player<Neutral>("Woooooooooooo!")
        npc<Quiz>("nomad_tutorial", "What?")
        player<Neutral>("Woooooo! Woooooo!")
        npc<Neutral>("nomad_tutorial", "Sorry, I don't speak ghost.")
        clearTransform()
        npc<Happy>("nomad_tutorial", "There we go! Much better.")
        statement("When you die in Soul Wars, you become a ghost.")
        statement("After 15 seconds as a ghost, you return to life and are able to carry on with the fight.")
        player<Angry>("Hey! You killed me.")
        npc<Neutral>("nomad_tutorial", "At least it wasn't permanent! Think of it as an opportunity to learn.")
        player<Quiz>("How so?")
        npc<Neutral>("nomad_tutorial", "The other team will be after you and any soul fragments you have collected, after all.")
        npc<Neutral>("nomad_tutorial", "I needed to show you what happens when you fall in battle.")
        player<Quiz>("Did you turn me into a ghost?")
        npc<Neutral>("nomad_tutorial", "Not exactly. The soul obelisk tried to claim your soul, as it does with all who perish in the battleground.")
        npc<Neutral>("nomad_tutorial", "Only my power brought you here, and returned you to life.")
        player<Neutral>("Erm, thanks, I guess.")
        npc<Neutral>("nomad_tutorial", "You're more useful to me alive...for now.")
        player<Quiz>("Are there any other painful things to learn about this place?")
        npc<Neutral>("nomad_tutorial", "There is much more to this place, but you don't need to know about it yet.")
        npc<Neutral>("nomad_tutorial", "If you want to learn more, I can give you a Soul Wars guide upon our return to the waiting area.")
        npc<Neutral>("nomad_tutorial", "Use the large blue portal at the back of this graveyard to return to the waiting area. Why not sign up for a battle while you're there?")
        set("soul_wars_tutorial_stage", 14)
        markHint(spot(PORTAL))
        objective()
    }

    /**
     * Back in the camp once the demonstration is over.
     * Read from a much smaller recording than the rest, so the wording is less certain: https://youtu.be/yZYNSQVFfxA
     */
    private suspend fun Player.returned() {
        npc<Neutral>(SoulWarsNomad.host(this), "Here we are. Just head south to the waiting rooms if you want to join a battle.")
        player<Quiz>("That's all well and good, but what do I get out of all of this?")
        npc<Neutral>(SoulWarsNomad.host(this), "I can offer you experience in various skills, and items I have found on my travels.")
        SoulWarsNomad.offerGuide(this)
    }

    /**
     * Makes one [part] of the overlay blink, in place of any other
     */
    private fun Player.flash(part: String?) {
        for (layer in listOf("bar", "icons", "obelisk", "level")) {
            interfaces.sendVisibility("soul_wars_demo", "flash_$layer", layer == part)
        }
    }

    /**
     * Moves the demonstration on to [stage], where Nomad waits as [nomad]
     */
    private fun Player.advance(stage: Int, nomad: String) {
        set("soul_wars_tutorial_stage", stage)
        hint(nomad)
        objective()
    }

    /**
     * The client can only point at a character it can see, so a far off one is pointed at by where it stands
     */
    private fun Player.hint(npc: String) {
        clearHints()
        val target = find(this, npc) ?: return
        if (tile.within(target.tile, VIEW_DISTANCE)) {
            markHint(target)
        } else {
            markHint(target.tile)
        }
    }

    /**
     * The box which tells the player what to do next, left open while they do it
     */
    private fun Player.objective() {
        val (title, text) = when (get("soul_wars_tutorial_stage", 0)) {
            0 -> "Soul Wars demonstration" to "Follow the directional arrow on the minimap to find Nomad. Speak with him to start the demonstration."
            1 -> "Supplies" to "Follow the directional arrow on the minimap to find Nomad. Speak with him to learn about supply areas."
            2 -> "Souls" to "Follow the directional arrow on the minimap to find Nomad. Speak with him to learn about collecting souls."
            3 -> "Zimberfizz" to "Follow the directional arrow on the minimap to find Zimberfizz the imp. Defeat him in combat to claim the soul fragment he is carrying."
            4 -> "Soul fragments" to "Follow the directional arrow on the minimap to find the soul fragment. Pick it up to continue the demonstration."
            5 -> "Soul fragments" to "Follow the directional arrow on the minimap to find the soul fragment. Pick it up and then speak with Nomad to learn what to do with it."
            6 -> "The soul obelisk" to "Follow the directional arrow on the minimap to find Nomad. Speak with him to learn about the soul obelisk."
            7 -> "Zimberfizz returns" to "Follow the directional arrow on the minimap to find Zimberfizz. Defeat him in combat to start taking control of the soul obelisk."
            9 -> "Charging the soul obelisk" to "Follow the directional arrow on the minimap to find the soul obelisk. Use the soul fragment on the obelisk to charge the obelisk and weaken the enemy avatar."
            10 -> "Angry avatars" to "Follow the directional arrow on the minimap to find Nomad. Speak with him to learn about the avatars."
            13 -> "Ghosts" to "Follow the directional arrow on the minimap to find Nomad. Speak with him to learn about being a ghost."
            14 -> "Leaving Soul Wars" to "Follow the directional arrow on the minimap to find the blue exit portal. Use the portal to return to the waiting area."
            else -> return
        }
        showObjective(title, text)
    }

    companion object {
        private val TEMPLATE = Region(55, 84)
        private const val ENEMY_BASE_TICKS = 200
        private val START = Tile(3535, 5395)
        private val AVATAR = Tile(3535, 5386)
        private val ENEMY_AVATAR = Tile(3695, 5427)
        private val OBELISK = Tile(3614, 5407)
        private const val VIEW_DISTANCE = 14
        private val ENEMY_BASE = Tile(3690, 5415)
        private val GRAVEYARD = Tile(3547, 5401)
        private val PORTAL = Tile(3551, 5401)

        /**
         * Takes [this] to the copy of the battlefield in a blue cape, their own cape has to be off first
         */
        internal suspend fun Player.startTutorial(): Boolean {
            equipment.transaction {
                set(EquipSlot.Cape.index, Item("blue_cape_tutorial"))
            }
            if (equipment.transaction.error != TransactionError.None) {
                return false
            }
            open("fade_out")
            build()
            set("blocked_equip_slots", setOf(EquipSlot.Cape))
            set("blocked_equip_message", "You cannot equip a cape during this game.") // https://youtu.be/XRZ7b1KusXE?t=37
            set("soul_wars_tutorial_stage", 0)
            set("soul_wars_red_avatar_level", 100)
            set("soul_wars_obelisk_control", SoulWars.NEUTRAL)
            delay(4)
            val start = spot(START)
            tele(start)
            set("soul_wars_tutorial", true)
            delay(2)
            // The camera shows the player beside their team's avatar, the angles are estimates
            moveCamera(start.addY(4), 900)
            turnCamera(spot(AVATAR), 600)
            open("fade_in")
            say("Huh?")
            delay(4)
            say("Yikes!")
            delay(4)
            say("Oh boy.")
            delay(3)
            clearCamera()
            // Opened last, as fading in and out takes the overlay's place on screen
            open("soul_wars_demo")
            val nomad = find(this, "soul_wars_tutorial_nomad_avatar")
            if (nomad != null) {
                markHint(nomad)
            }
            showObjective("Soul Wars demonstration", "Follow the directional arrow on the minimap to find Nomad. Speak with him to start the demonstration.")
            return true
        }

        /**
         * Gives [this] a copy of the battlefield of their own, with Nomad and Zimberfizz at each stop and the obelisk
         * the map leaves out
         */
        private fun Player.build() {
            val instance = largeInstance()
            get<DynamicZones>().copy(TEMPLATE.tile.zone, instance.tile.zone, width = 24, height = 8)
            val offset = instance.offset(TEMPLATE)
            set("instance_offset", offset.id)
            setInstanceLogout(SoulWars.LOBBY)
            for (row in Tables.get("soul_wars_tutorial_spawns").rows()) {
                NPCs.add(row.npc("npc"), Tile(row.int("x"), row.int("y")).add(offset))
            }
            GameObjects.add("soul_obelisk_tutorial", OBELISK.add(offset), ObjectShape.CENTRE_PIECE_STRAIGHT, 1)
        }

        /**
         * Where [tile] of the battlefield is on the player's own copy of it
         */
        private fun Player.spot(tile: Tile) = tile.add(instanceOffset())

        private fun find(player: Player, npc: String): NPC? {
            val instance = player.instance() ?: return null
            return NPCs.firstOrNull { it.id == npc && Instances.owner(it.tile) == instance }
        }

        /**
         * A titled box which stays open while the player does what it asks
         */
        private fun Player.showObjective(title: String, text: String) {
            val lines = listOf("<navy>$title</col>") + get<FontDefinitions>().get("q8_full").splitLines(text, 470)
            closeDialogue()
            val id = "dialogue_message_np${lines.size}"
            if (open(id)) {
                interfaces.sendLines(id, lines)
            }
        }

        private fun Player.leave() {
            cleanUp()
            tele(SoulWars.LOBBY)
        }

        private fun Player.cleanUp() {
            clear("soul_wars_tutorial")
            clear("soul_wars_tutorial_stage")
            clear("soul_wars_red_avatar_level")
            clear("soul_wars_obelisk_control")
            clear("blocked_equip_slots")
            clear("blocked_equip_message")
            clearInstance()
            clearHints()
            clearTransform()
            closeDialogue()
            clearCamera()
            close("soul_wars_demo")
            removeItems()
        }

        private fun Player.removeItems() {
            equipment.remove(EquipSlot.Cape.index, "blue_cape_tutorial")
            inventory.removeToLimit("blue_cape_tutorial", Int.MAX_VALUE)
            inventory.removeToLimit("soul_fragment_tutorial", Int.MAX_VALUE)
        }
    }
}

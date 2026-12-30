package world.gregs.voidps.engine.client.instruction

import com.github.michaelbull.logging.InlineLogger
import world.gregs.voidps.engine.client.instruction.handle.*
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.get
import world.gregs.voidps.network.client.Instruction
import world.gregs.voidps.network.client.instruction.*

class InstructionHandlers(
    handler: InterfaceHandler,
) {
    private val interactFloorItem = FloorItemOptionHandler()
    val interactDialogue = DialogueContinueHandler()
    private val continueKey = DialogueContinueKeyHandler()
    private val interactDialogueItem = DialogueItemContinueHandler()
    private val closeInterface = InterfaceClosedHandler()
    val interactInterface = InterfaceOptionHandler(handler)
    private val moveInventoryItem = InterfaceSwitchHandler(handler)
    private val interactNPC = NPCOptionHandler()
    private val interactObject = ObjectOptionHandler()
    private val interactPlayer = PlayerOptionHandler()
    private val interactInterfaceNPC = InterfaceOnNPCOptionHandler(handler)
    val interactInterfaceObject = InterfaceOnObjectOptionHandler(handler)
    val interactInterfacePlayer = InterfaceOnPlayerOptionHandler(handler)
    val interactInterfaceItem = InterfaceOnInterfaceOptionHandler(handler)
    val interactInterfaceFloorItem = InterfaceOnFloorItemOptionHandler(handler)
    private val executeCommand = ExecuteCommandHandler()
    var songEndHandler: SongEnd.(Player) -> Unit = empty()
    var finishRegionLoad: FinishRegionLoad.(Player) -> Unit = empty()
    var changeDisplayMode: ChangeDisplayMode.(Player) -> Unit = empty()
    var walk: Walk.(Player) -> Unit = empty()
    var worldMapClick: WorldMapClick.(Player) -> Unit = empty()
    var movedCamera: MovedCamera.(Player) -> Unit = empty()
    var interactInterfaceTile: InteractInterfaceTile.(Player) -> Unit = empty()
    var examineItem: ExamineItem.(Player) -> Unit = empty()
    var examineNPC: ExamineNpc.(Player) -> Unit = empty()
    var examineObject: ExamineObject.(Player) -> Unit = empty()
    var enterString: EnterString.(Player) -> Unit = empty()
    var enterName: EnterName.(Player) -> Unit = empty()
    var enterInt: EnterInt.(Player) -> Unit = empty()
    var friendAddHandler: FriendAdd.(Player) -> Unit = empty()
    var friendDeleteHandler: FriendDelete.(Player) -> Unit = empty()
    var ignoreAddHandler: IgnoreAdd.(Player) -> Unit = empty()
    var ignoreDeleteHandler: IgnoreDelete.(Player) -> Unit = empty()
    var chatPublicHandler: ChatPublic.(Player) -> Unit = empty()
    var chatPrivateHandler: ChatPrivate.(Player) -> Unit = empty()
    var quickChatPublicHandler: QuickChatPublic.(Player) -> Unit = empty()
    var quickChatPrivateHandler: QuickChatPrivate.(Player) -> Unit = empty()
    var clanChatJoinHandler: ClanChatJoin.(Player) -> Unit = empty()
    var chatTypeChangeHandler: ChatTypeChange.(Player) -> Unit = empty()
    var clanChatKickHandler: ClanChatKick.(Player) -> Unit = empty()
    var clanChatRankHandler: ClanChatRank.(Player) -> Unit = empty()
    var reportAbuseHandler: ReportAbuse.(Player) -> Unit = empty()

    private fun <I : Instruction> empty(): I.(Player) -> Unit {
        val logger = InlineLogger("InstructionHandler")
        return {
            logger.warn { "Unhandled instruction: $this $it" }
        }
    }

    fun handle(player: Player, instruction: Instruction): Boolean {
        when (instruction) {
            is InteractInterfaceItem -> return interactInterfaceItem.validate(player, instruction)
            is InteractInterfacePlayer -> return interactInterfacePlayer.validate(player, instruction)
            is InteractInterfaceObject -> return interactInterfaceObject.validate(player, instruction)
            is InteractInterfaceNPC -> return interactInterfaceNPC.validate(player, instruction)
            is InteractInterfaceFloorItem -> return interactInterfaceFloorItem.validate(player, instruction)
            is InteractFloorItem -> return interactFloorItem.validate(player, instruction)
            is InteractDialogue -> return interactDialogue.validate(player, instruction)
            is ContinueKey -> return continueKey.validate(player, instruction)
            is InteractDialogueItem -> return interactDialogueItem.validate(player, instruction)
            is InterfaceClosedInstruction -> return closeInterface.validate(player, instruction)
            is InteractInterface -> return interactInterface.validate(player, instruction)
            is MoveInventoryItem -> return moveInventoryItem.validate(player, instruction)
            is InteractNPC -> return interactNPC.validate(player, instruction)
            is InteractObject -> return interactObject.validate(player, instruction)
            is InteractPlayer -> return interactPlayer.validate(player, instruction)
            is ExecuteCommand -> return executeCommand.validate(player, instruction)
            is ExamineItem -> examineItem.invoke(instruction, player)
            is ExamineNpc -> examineNPC.invoke(instruction, player)
            is ExamineObject -> examineObject.invoke(instruction, player)
            is ChangeDisplayMode -> changeDisplayMode.invoke(instruction, player)
            is Walk -> walk.invoke(instruction, player)
            is WorldMapClick -> worldMapClick.invoke(instruction, player)
            is MovedCamera -> movedCamera.invoke(instruction, player)
            is InteractInterfaceTile -> interactInterfaceTile.invoke(instruction, player)
            is FinishRegionLoad -> finishRegionLoad.invoke(instruction, player)
            is EnterString -> enterString.invoke(instruction, player)
            is EnterName -> enterName.invoke(instruction, player)
            is EnterInt -> enterInt.invoke(instruction, player)
            is FriendAdd -> friendAddHandler.invoke(instruction, player)
            is FriendDelete -> friendDeleteHandler.invoke(instruction, player)
            is IgnoreAdd -> ignoreAddHandler.invoke(instruction, player)
            is IgnoreDelete -> ignoreDeleteHandler.invoke(instruction, player)
            is ChatPublic -> chatPublicHandler.invoke(instruction, player)
            is ChatPrivate -> chatPrivateHandler.invoke(instruction, player)
            is QuickChatPublic -> quickChatPublicHandler.invoke(instruction, player)
            is QuickChatPrivate -> quickChatPrivateHandler.invoke(instruction, player)
            is ClanChatJoin -> clanChatJoinHandler.invoke(instruction, player)
            is ChatTypeChange -> chatTypeChangeHandler.invoke(instruction, player)
            is ClanChatKick -> clanChatKickHandler.invoke(instruction, player)
            is ClanChatRank -> clanChatRankHandler.invoke(instruction, player)
            is ReportAbuse -> reportAbuseHandler.invoke(instruction, player)
            is SongEnd -> songEndHandler.invoke(instruction, player)
            else -> return false
        }
        return true
    }
}

@Suppress("UNCHECKED_CAST")
@JvmName("onEventDispatcher")
inline fun <reified I : Instruction> instruction(noinline handler: I.(Player) -> Unit) {
    when (I::class) {
        SongEnd::class -> get<InstructionHandlers>().songEndHandler = handler as SongEnd.(Player) -> Unit
        FinishRegionLoad::class -> get<InstructionHandlers>().finishRegionLoad = handler as FinishRegionLoad.(Player) -> Unit
        ChangeDisplayMode::class -> get<InstructionHandlers>().changeDisplayMode = handler as ChangeDisplayMode.(Player) -> Unit
        Walk::class -> get<InstructionHandlers>().walk = handler as Walk.(Player) -> Unit
        WorldMapClick::class -> get<InstructionHandlers>().worldMapClick = handler as WorldMapClick.(Player) -> Unit
        MovedCamera::class -> get<InstructionHandlers>().movedCamera = handler as MovedCamera.(Player) -> Unit
        InteractInterfaceTile::class -> get<InstructionHandlers>().interactInterfaceTile = handler as InteractInterfaceTile.(Player) -> Unit
        ExamineItem::class -> get<InstructionHandlers>().examineItem = handler as ExamineItem.(Player) -> Unit
        ExamineNpc::class -> get<InstructionHandlers>().examineNPC = handler as ExamineNpc.(Player) -> Unit
        ExamineObject::class -> get<InstructionHandlers>().examineObject = handler as ExamineObject.(Player) -> Unit
        EnterString::class -> get<InstructionHandlers>().enterString = handler as EnterString.(Player) -> Unit
        EnterName::class -> get<InstructionHandlers>().enterName = handler as EnterName.(Player) -> Unit
        EnterInt::class -> get<InstructionHandlers>().enterInt = handler as EnterInt.(Player) -> Unit
        FriendAdd::class -> get<InstructionHandlers>().friendAddHandler = handler as FriendAdd.(Player) -> Unit
        FriendDelete::class -> get<InstructionHandlers>().friendDeleteHandler = handler as FriendDelete.(Player) -> Unit
        IgnoreAdd::class -> get<InstructionHandlers>().ignoreAddHandler = handler as IgnoreAdd.(Player) -> Unit
        IgnoreDelete::class -> get<InstructionHandlers>().ignoreDeleteHandler = handler as IgnoreDelete.(Player) -> Unit
        ChatPublic::class -> get<InstructionHandlers>().chatPublicHandler = handler as ChatPublic.(Player) -> Unit
        ChatPrivate::class -> get<InstructionHandlers>().chatPrivateHandler = handler as ChatPrivate.(Player) -> Unit
        QuickChatPublic::class -> get<InstructionHandlers>().quickChatPublicHandler = handler as QuickChatPublic.(Player) -> Unit
        QuickChatPrivate::class -> get<InstructionHandlers>().quickChatPrivateHandler = handler as QuickChatPrivate.(Player) -> Unit
        ClanChatJoin::class -> get<InstructionHandlers>().clanChatJoinHandler = handler as ClanChatJoin.(Player) -> Unit
        ChatTypeChange::class -> get<InstructionHandlers>().chatTypeChangeHandler = handler as ChatTypeChange.(Player) -> Unit
        ClanChatKick::class -> get<InstructionHandlers>().clanChatKickHandler = handler as ClanChatKick.(Player) -> Unit
        ClanChatRank::class -> get<InstructionHandlers>().clanChatRankHandler = handler as ClanChatRank.(Player) -> Unit
        ReportAbuse::class -> get<InstructionHandlers>().reportAbuseHandler = handler as ReportAbuse.(Player) -> Unit
        else -> throw UnsupportedOperationException("Unknown Instruction type: ${I::class}")
    }
}

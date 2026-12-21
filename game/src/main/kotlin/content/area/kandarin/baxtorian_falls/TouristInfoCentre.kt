package content.area.kandarin.baxtorian_falls

import content.entity.player.inv.item.addOrDrop
import content.entity.player.modal.book.openBook
import content.quest.quest
import content.quest.questStage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.random

class TouristInfoCentre : Script {
    init {
        objectOperate("Search", "waterfall_bookcase") {
            message("You search the bookcase...")
            delay(2)
            if (questStage("waterfall_quest") >= 2) {
                if (inventory.contains("book_on_baxtorian")) {
                    message("You find nothing of interest.")
                } else {
                    addOrDrop("book_on_baxtorian")
                    message("You find a book named 'Book on Baxtorian'")
                }
                // TODO 950.1 ground/loot flow uses book 292 at 2519,3427,1; repeat leaves one book.
            } else {
                message("You find nothing of interest.")
            }
        }

        objectOperate("Search", "yanille_bookcase,yanille_bookcase_2") {
            message("You search the books...")
            delay(2)
            when (random.nextInt(3)) {
                0 -> message("None of them look very interesting.")
                1 -> message("You find nothing to interest you.")
                2 -> message("You don't find anything that you'd ever want to read.")
            }
        }

        itemOption("Read", "book_on_baxtorian") {
            openBook("book_on_baxtorian")
            if (quest("waterfall_quest") == "found_hudon") {
                set("waterfall_quest", "read_book")
            }
        }
    }
}

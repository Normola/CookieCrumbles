package uk.co.undergroundbunker.cookiecrumbles.plan

import uk.co.undergroundbunker.cookiecrumbles.plan.StepKind.CAN_WAIT
import uk.co.undergroundbunker.cookiecrumbles.plan.StepKind.UNTIL_READY

/** Sample meals for development and tests. Timings are approximate. */
object SampleMeals {
    val fryUp = Meal(
        name = "Fry-up for four",
        stations = listOf("Grill", "Pan 1", "Pan 2", "Small pan", "Toaster", "Oven", "Counter"),
        dishes = listOf(
            Dish(
                "sausage", "Sausages", 0xFFD9614A, listOf(
                    Step("sausage0", "Preheat grill", "Turn the grill on high", "Grill", 180,
                        prep = Prep("Line the grill tray with foil", 60), handsOnSec = 10, leewaySec = 300),
                    Step("sausage1", "Grill side 1", "Put 8 sausages under the grill", "Grill", 300,
                        prep = Prep("Take sausages out of the pack and prick them", 90), handsOnSec = 30, leewaySec = 60),
                    Step("sausage2", "Turn & brown", "Turn the sausages over", "Grill", 300, UNTIL_READY,
                        cue = "until browned all over", prep = Prep("Tongs within reach", 20), leewaySec = 120),
                    Step("sausage3", "Keep warm", "Move the sausages to the warm oven", "Oven", 120, CAN_WAIT, handsOnSec = 20),
                ),
            ),
            Dish(
                "bacon", "Bacon", 0xFFEE9A96, listOf(
                    Step("bacon0", "Heat pan", "Frying pan on medium-high with 1 tsp oil", "Pan 1", 90,
                        prep = Prep("Frying pan out, oil ready", 30), handsOnSec = 15, leewaySec = 60),
                    Step("bacon1", "Fry side 1", "Lay 8 rashers in the pan, not overlapping", "Pan 1", 240,
                        prep = Prep("Separate 8 rashers of bacon", 60), handsOnSec = 30, leewaySec = 30),
                    Step("bacon2", "Flip", "Flip the bacon", "Pan 1", 180, handsOnSec = 20, leewaySec = 30),
                    Step("bacon3", "Keep warm", "Move the bacon to the warm oven", "Oven", 240, CAN_WAIT,
                        prep = Prep("Oven on low (90°C) with a plate inside", 300), handsOnSec = 20),
                ),
            ),
            Dish(
                "beans", "Beans", 0xFFF08A2C, listOf(
                    Step("beans0", "Heat beans", "Tip the beans into a small pan on low", "Small pan", 240,
                        prep = Prep("Open 2 tins of beans", 60), handsOnSec = 20, leewaySec = 120),
                    Step("beans1", "Keep hot", "Stir the beans and keep on low", "Small pan", 180, CAN_WAIT, handsOnSec = 10),
                ),
            ),
            Dish(
                "eggs", "Eggs", 0xFFF7CD3A, listOf(
                    Step("eggs0", "Melt butter", "Knob of butter in the non-stick pan, medium-low", "Pan 2", 60,
                        prep = Prep("Whisk 8 eggs with 4 tbsp milk and a pinch of salt", 180), handsOnSec = 15, leewaySec = 30),
                    Step("eggs1", "Pour & stir", "Pour in the eggs and stir slowly", "Pan 2", 150,
                        prep = Prep("Spatula next to the pan", 15), handsOnSec = 20, leewaySec = 0),
                    Step("eggs2", "Finish", "Keep folding gently", "Pan 2", 90, UNTIL_READY,
                        cue = "until just set and still glossy", handsOnSec = 20, leewaySec = 0),
                ),
            ),
            Dish(
                "toast", "Toast", 0xFFC49A64, listOf(
                    Step("toast0", "Toast", "Press the toaster down", "Toaster", 150, UNTIL_READY,
                        cue = "until golden", prep = Prep("4 slices of bread in the toaster", 30), handsOnSec = 10, leewaySec = 0),
                    Step("toast1", "Butter", "Butter the toast", "Counter", 30,
                        prep = Prep("Butter out of the fridge to soften", 600), handsOnSec = 30, leewaySec = 60),
                ),
            ),
        ),
    )
}

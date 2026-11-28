package com.uaybalam.adventio.core.minigame.breach

/**
 * Hold the Gate's parts (2026-11-27): what a ram blow damages and the player hammers back. A plank panel cracks to level
 * 3 (broken through), a hinge pin works loose to level 2, a lock is knocked out of place (level 1).
 */
enum class BreachKind(val max: Int) {
    PANEL(3),
    HINGE(2),
    LOCK(1),
}

/**
 * The sixteen targets, by the prototype's ids (breach.json's keys): eight plank panels, [row] 1 (bottom) to 4 (top) on
 * the left (L) and right (R) leaves; the four hinge pins (left and right, upper and lower); the four locks. An upper pin
 * [drops] out of the bottom of its knuckle as it works loose, where a lower one rises: the arch leaves 10 to 16 mm above
 * the upper knuckles (measured by tools/blender/build_breach_kit.py, 2026-11-27), so a rising pin would vanish into it.
 */
enum class BreachTarget(val id: String, val kind: BreachKind, val row: Int = 0, val label: String, val drops: Boolean = false) {
    PANEL_L1("pL1", BreachKind.PANEL, 1, "bottom left planks"),
    PANEL_L2("pL2", BreachKind.PANEL, 2, "lower left planks"),
    PANEL_L3("pL3", BreachKind.PANEL, 3, "upper left planks"),
    PANEL_L4("pL4", BreachKind.PANEL, 4, "top left planks"),
    PANEL_R1("pR1", BreachKind.PANEL, 1, "bottom right planks"),
    PANEL_R2("pR2", BreachKind.PANEL, 2, "lower right planks"),
    PANEL_R3("pR3", BreachKind.PANEL, 3, "upper right planks"),
    PANEL_R4("pR4", BreachKind.PANEL, 4, "top right planks"),
    HINGE_LU("hLU", BreachKind.HINGE, label = "upper left hinge", drops = true),
    HINGE_LL("hLL", BreachKind.HINGE, label = "lower left hinge"),
    HINGE_RU("hRU", BreachKind.HINGE, label = "upper right hinge", drops = true),
    HINGE_RL("hRL", BreachKind.HINGE, label = "lower right hinge"),
    TOP_BOLT("topBolt", BreachKind.LOCK, label = "top bolt"),
    DRAWBAR("drawbar", BreachKind.LOCK, label = "drawbar"),
    FLOOR_L("floorL", BreachKind.LOCK, label = "left floor bolt"),
    FLOOR_R("floorR", BreachKind.LOCK, label = "right floor bolt"),
    ;

    val max: Int get() = kind.max

    companion object {
        val PANELS: List<BreachTarget> = entries.filter { it.kind == BreachKind.PANEL }

        fun of(id: String): BreachTarget? = entries.firstOrNull { it.id == id }
    }
}

package com.p1nero.cceib.client.battle

import net.minecraft.client.gui.navigation.ScreenPosition

object BattleButtonLayoutSimulation {
    @JvmStatic
    fun main(args: Array<String>) {
        for (width in listOf(320, 488, 640, 960)) {
            val layout = BattleButtonLayout(width, 270)
            layout.reserve(10, 183, 187, 59)
            layout.reserve(width / 2 - 93, 246, 186, 24)
            layout.reserve(0, 159, 28, 20)
            val initial = checkNotNull(layout.place(0, 243))
            if (width >= 488) check(initial == ScreenPosition(0, 243))
            check(initial.y() + BattleButtonLayout.HEIGHT <= 246 || initial.x() + BattleButtonLayout.WIDTH <= width / 2 - 93)
            layout.reserve(initial.x(), initial.y(), BattleButtonLayout.WIDTH, BattleButtonLayout.HEIGHT)
            val moved = checkNotNull(layout.place(0, 243))
            check(kotlin.math.abs(moved.x() - initial.x()) >= BattleButtonLayout.WIDTH ||
                kotlin.math.abs(moved.y() - initial.y()) >= BattleButtonLayout.HEIGHT)
            for (left in -100..width + 100 step 31) {
                for (top in -100..370 step 17) {
                    val point = checkNotNull(layout.place(left, top))
                    check(point.x() in 0..layout.maxLeft && point.y() in 0..layout.maxTop)
                }
            }
            layout.reserve(0, 0, width, 270)
            check(layout.clamp(50, 200) == ScreenPosition(50, 200))
            check(layout.clamp(-30, 400) == ScreenPosition(0, layout.maxTop))
            check(layout.clamp(width, -10) == ScreenPosition(layout.maxLeft, 0))
            check(layout.place(0, 243) == null)
        }
        check(BattleButtonLayout(100, 100).place(0, 0) == null)
    }
}

package com.p1nero.cceib.client.battle

import net.minecraft.client.gui.navigation.ScreenPosition
import net.minecraft.client.gui.navigation.ScreenRectangle

internal class BattleButtonLayout(width: Int, height: Int) {
    companion object {
        const val HANDLE = 12
        const val BUTTON = 68
        const val GAP = 3
        const val HEIGHT = 16
        const val WIDTH = HANDLE + 2 * BUTTON + GAP
    }

    val maxLeft = width - WIDTH
    val maxTop = height - HEIGHT
    private val obstacles = mutableListOf<ScreenRectangle>()

    fun reserve(left: Int, top: Int, width: Int, height: Int) {
        obstacles.add(ScreenRectangle(left, top, width, height))
    }

    fun clamp(left: Int, top: Int): ScreenPosition? {
        if (maxLeft < 0 || maxTop < 0) return null
        return ScreenPosition(left.coerceIn(0, maxLeft), top.coerceIn(0, maxTop))
    }

    fun place(left: Int, top: Int): ScreenPosition? {
        val target = clamp(left, top) ?: return null
        val targetLeft = target.x()
        val targetTop = target.y()
        fun free(column: Int, row: Int) = obstacles.none {
            column < it.right() && column + WIDTH > it.left() && row < it.bottom() && row + HEIGHT > it.top()
        }
        if (free(targetLeft, targetTop)) return target

        val columns = mutableSetOf(targetLeft, 0, maxLeft)
        val rows = mutableSetOf(targetTop, 0, maxTop)
        for (area in obstacles) {
            columns.add(area.left() - WIDTH)
            columns.add(area.right())
            rows.add(area.top() - HEIGHT)
            rows.add(area.bottom())
        }
        var best: ScreenPosition? = null
        var distance = Int.MAX_VALUE
        for (column in columns) {
            if (column !in 0..maxLeft) continue
            for (row in rows) {
                if (row !in 0..maxTop) continue
                val horizontal = column - targetLeft
                val vertical = row - targetTop
                val score = horizontal * horizontal + vertical * vertical
                if (score < distance && free(column, row)) {
                    best = ScreenPosition(column, row)
                    distance = score
                }
            }
        }
        return best
    }
}

package com.p1nero.cceib.client.halloffame

import com.p1nero.cceib.config.ClientConfig
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component

class HallOfFameCinematicScreen :
    Screen(Component.translatable("screen.cobblemoncinematics.hall_of_fame")) {
    override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        HallOfFameCinematicManager.render(graphics)
    }

    override fun isPauseScreen(): Boolean = ClientConfig.pauseDuringCinematics.get()

    override fun shouldCloseOnEsc(): Boolean = false

    override fun onClose() = Unit
}

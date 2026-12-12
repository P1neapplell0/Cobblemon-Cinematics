package com.p1nero.cceib.client.battle

import com.cobblemon.mod.common.client.CobblemonClient
import com.cobblemon.mod.common.client.gui.battle.BattleGUI
import com.cobblemon.mod.common.client.gui.battle.BattleOverlay
import com.cobblemon.mod.common.client.gui.battle.subscreen.BattleGeneralActionSelection
import com.cobblemon.mod.common.client.gui.battle.widgets.BattleMessagePane
import com.cobblemon.mod.common.client.gui.battle.widgets.BattleOptionTile
import com.p1nero.cceib.client.ClientBootstrap
import com.p1nero.cceib.client.battle.BattleButtonLayout.Companion.BUTTON
import com.p1nero.cceib.client.battle.BattleButtonLayout.Companion.GAP
import com.p1nero.cceib.client.battle.BattleButtonLayout.Companion.HANDLE
import com.p1nero.cceib.client.battle.BattleButtonLayout.Companion.HEIGHT
import com.p1nero.cceib.client.battle.BattleButtonLayout.Companion.WIDTH
import com.p1nero.cceib.client.compat.megashowdown.MegaShowdownCompat
import com.p1nero.cceib.config.ClientConfig
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.CycleButton
import net.minecraft.client.gui.navigation.ScreenPosition
import net.minecraft.network.chat.Component
import net.neoforged.bus.api.EventPriority
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.fml.ModList
import net.neoforged.neoforge.client.event.ScreenEvent
import kotlin.math.roundToInt

object BattleSettingsButtons {
    private val battleExtras = ModList.get().isLoaded("cobblemon_battle_extras")
    private var grab: ScreenPosition? = null
    private var cinematics: CycleButton<Boolean>? = null
    private var camera: CycleButton<Boolean>? = null

    @SubscribeEvent
    fun onInit(event: ScreenEvent.Init.Post) {
        if (event.screen !is BattleGUI) return
        grab = null
        cinematics = CycleButton.onOffBuilder(ClientConfig.battleCinematics.get()).create(
            0, 0, BUTTON, HEIGHT, Component.translatable("button.cobblemoncinematics.cinematics"),
        ) { _, enabled ->
            ClientConfig.battleCinematics.set(enabled)
            ClientConfig.SPEC.save()
        }.also { button ->
            button.visible = false
            event.addListener(button)
        }

        camera = CycleButton.onOffBuilder(BattleCameraController.enabled).create(
            0, 0, BUTTON, HEIGHT, Component.translatable("button.cobblemoncinematics.camera"),
        ) { _, enabled -> BattleCameraController.setEnabled(enabled) }.also { button ->
            button.visible = false
            event.addListener(button)
        }
    }

    private fun layout(screen: BattleGUI, menu: BattleGeneralActionSelection): BattleButtonLayout {
        val layout = BattleButtonLayout(screen.width, screen.height)
        for (tile in menu.tiles) {
            layout.reserve(tile.x - 2, tile.y - 2, BattleOptionTile.OPTION_WIDTH + 4, BattleOptionTile.OPTION_HEIGHT + 4)
        }
        if (menu.lastAnwseredRequest != null) {
            layout.reserve(menu.backButton.x.toInt() - 2, menu.backButton.y.toInt() - 2, 33, 21)
        }
        val center = screen.width / 2
        val hotbar = if (Minecraft.getInstance().player?.offhandItem?.isEmpty == false) 122 else 93
        layout.reserve(center - hotbar, screen.height - 24, hotbar * 2, 24)
        layout.reserve(center - 65, screen.height / 5 - 2, 130, 14)
        if (battleExtras) layout.reserve(0, screen.height - 111, 28, 20)
        CobblemonClient.battle?.battleFormat?.battleType?.let { format ->
            val rows = format.actorsPerSide * format.slotsPerActor
            val side = BattleOverlay.HORIZONTAL_INSET + BattleOverlay.TILE_WIDTH + rows * BattleOverlay.HORIZONTAL_SPACING
            val bottom = format.actorsPerSide * BattleOverlay.VERTICAL_INSET + rows * BattleOverlay.VERTICAL_SPACING
            layout.reserve(0, 0, side, bottom)
            layout.reserve(screen.width - side, 0, side, bottom)
        }
        for (widget in screen.children()) {
            if (widget === cinematics || widget === camera || widget === menu) continue
            if (widget is BattleMessagePane) {
                layout.reserve(widget.appropriateX - 2, widget.appropriateY - 2, BattleMessagePane.FRAME_WIDTH + 4,
                    screen.height - widget.appropriateY - 26)
            } else if (widget is AbstractWidget && widget.visible) {
                layout.reserve(widget.x - 2, widget.y - 2, widget.width + 4, widget.height + 4)
            }
        }
        return layout
    }

    private fun position(screen: BattleGUI, mouseX: Int, mouseY: Int, dropping: Boolean = false): ScreenPosition? {
        val menu = screen.getCurrentActionSelection() as? BattleGeneralActionSelection ?: return null
        if (menu.tiles.isEmpty() || BattleIntroController.isPlaying() || MegaShowdownCompat.isPlaying()) return null
        grab?.let {
            val left = mouseX - it.x()
            val top = mouseY - it.y()
            return if (dropping) layout(screen, menu).place(left, top)
            else BattleButtonLayout(screen.width, screen.height).clamp(left, top)
        }
        val layout = layout(screen, menu)
        val relativeX = ClientConfig.battleButtonsX.get()
        val relativeY = ClientConfig.battleButtonsY.get()
        if (relativeX >= 0 && relativeY >= 0) {
            return layout.place((relativeX * layout.maxLeft).roundToInt(), (relativeY * layout.maxTop).roundToInt())
        }
        return layout.place(menu.tiles.minOf { it.x } - HANDLE, menu.tiles.maxOf { it.y } + BattleOptionTile.OPTION_HEIGHT + GAP)
    }

    @SubscribeEvent
    fun onRender(event: ScreenEvent.Render.Pre) {
        val screen = event.screen as? BattleGUI ?: return
        val scenesButton = cinematics ?: return
        val cameraButton = camera ?: return
        val point = position(screen, event.mouseX, event.mouseY)
        scenesButton.visible = point != null
        cameraButton.visible = point != null
        if (point == null) {
            grab = null
            if (screen.focused === scenesButton || screen.focused === cameraButton) screen.focused = null
            return
        }
        scenesButton.setPosition(point.x() + HANDLE, point.y())
        cameraButton.setPosition(scenesButton.x + BUTTON + GAP, point.y())
        if (cameraButton.value != BattleCameraController.enabled) cameraButton.value = BattleCameraController.enabled
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun drawHandleAndTooltip(event: ScreenEvent.Render.Post) {
        val button = cinematics ?: return
        if (event.screen !is BattleGUI || !button.visible) return
        val left = button.x - HANDLE
        if (grab == null && (event.mouseX !in left until left + WIDTH || event.mouseY !in button.y until button.bottom)) return
        val center = left + 5
        val middle = button.y + 6
        val color = if (grab != null || event.mouseX < button.x) 0xFFFFD45A.toInt() else -1
        with(event.guiGraphics) {
            fill(left, button.y + 1, left + 11, button.y + 12, 0xCC202020.toInt())
            hLine(center - 4, center + 4, middle, color)
            vLine(center, middle - 5, middle + 5, color)
            for (offset in listOf(-3, 3)) {
                hLine(center - 1, center + 1, middle + offset, color)
                vLine(center + offset, middle - 2, middle + 2, color)
            }
        }
        if (grab != null) return
        val tooltip = when {
            event.mouseX < button.x -> Component.translatable("tooltip.cobblemoncinematics.drag")
            event.mouseX < button.x + BUTTON -> Component.translatable("tooltip.cobblemoncinematics.cinematics")
            event.mouseX >= button.x + BUTTON + GAP -> Component.translatable("tooltip.cobblemoncinematics.camera").apply {
                if (ClientConfig.battleCameraHint.get()) {
                    append("\n").append(Component.translatable(
                        "message.cobblemoncinematics.battle_camera.hint", ClientBootstrap.battleCameraKeyName(),
                    ).withStyle(ChatFormatting.YELLOW))
                }
            }
            else -> return
        }
        val font = Minecraft.getInstance().font
        val lines = font.split(tooltip, minOf(210, event.screen.width / 2 - 16))
        event.guiGraphics.renderTooltip(font, lines, event.mouseX, event.mouseY)
    }

    @SubscribeEvent
    fun onPress(event: ScreenEvent.MouseButtonPressed.Pre) {
        val button = cinematics ?: return
        if (event.screen !is BattleGUI || !button.visible || event.button != 0) return
        val horizontal = event.mouseX.toInt() - button.x + HANDLE
        val vertical = event.mouseY.toInt() - button.y
        if (horizontal !in 0 until HANDLE || vertical !in 0 until HEIGHT) return
        grab = ScreenPosition(horizontal, vertical)
        event.isCanceled = true
    }

    @SubscribeEvent
    fun onDrag(event: ScreenEvent.MouseDragged.Pre) {
        if (event.screen is BattleGUI && grab != null && event.mouseButton == 0) event.isCanceled = true
    }

    @SubscribeEvent
    fun onRelease(event: ScreenEvent.MouseButtonReleased.Pre) {
        val screen = event.screen as? BattleGUI ?: return
        if (grab == null || event.button != 0) return
        event.isCanceled = true
        val point = position(screen, event.mouseX.toInt(), event.mouseY.toInt(), dropping = true)
        grab = null
        if (point == null) return
        ClientConfig.battleButtonsX.set(point.x().toDouble() / (screen.width - WIDTH).coerceAtLeast(1))
        ClientConfig.battleButtonsY.set(point.y().toDouble() / (screen.height - HEIGHT).coerceAtLeast(1))
        ClientConfig.SPEC.save()
    }

    @SubscribeEvent
    fun onClosing(event: ScreenEvent.Closing) {
        if (event.screen !is BattleGUI) return
        grab = null
        cinematics = null
        camera = null
    }
}

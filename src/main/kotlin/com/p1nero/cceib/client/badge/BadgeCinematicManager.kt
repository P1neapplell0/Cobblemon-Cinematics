package com.p1nero.cceib.client.badge

import com.p1nero.cceib.api.CinematicState

import com.mojang.math.Axis
import com.p1nero.cceib.client.render.CinematicEffects
import com.p1nero.cceib.client.render.ProceduralDraw
import com.p1nero.cceib.config.ClientConfig
import com.p1nero.cceib.registry.ModSounds
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.neoforged.bus.api.EventPriority
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.neoforge.client.event.RenderGuiEvent
import net.neoforged.neoforge.client.event.ScreenEvent
import java.util.ArrayDeque
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object BadgeCinematicManager {
    private const val DURATION_MS = 5_200L
    private const val ENTER_MS = 720L
    private const val EXIT_MS = 820L

    private val queue = ArrayDeque<BadgePresentation>()
    private var active: BadgePresentation? = null
    private var startedAt = 0L
    private var testing = false

    fun enqueue(id: ResourceLocation, name: Component, stack: ItemStack) {
        queue.addLast(BadgePresentation(id, name, stack.copyWithCount(1)))
        if (active == null) {
            startNext()
        }
    }

    fun debugPlay(): Boolean {
        testing = true
        val stack = ItemStack(Items.NETHER_STAR)
        enqueue(
            ResourceLocation.fromNamespaceAndPath("cobblemoncinematics", "test_badge"),
            Component.literal("Test Badge"),
            stack,
        )
        return true
    }

    fun isPlaying(): Boolean = active != null

    fun stopTest() = stopAll()

    fun tick() {
        if (!testing && !ClientConfig.badgeCinematics.get()) {
            stopAll()
            return
        }

        if (active == null && queue.isNotEmpty()) {
            startNext()
        }
        if (active == null) return

        val minecraft = Minecraft.getInstance()
        if (minecraft.screen == null) {
            minecraft.setScreen(BadgeCinematicScreen())
        }
        if (elapsedMs() >= DURATION_MS) {
            finishCurrent()
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun onScreenRender(event: ScreenEvent.Render.Post) {
        if (active != null && event.screen !is BadgeCinematicScreen) {
            render(event.guiGraphics)
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun onHudRender(event: RenderGuiEvent.Post) {
        if (active != null && Minecraft.getInstance().screen == null) {
            render(event.guiGraphics)
        }
    }

    fun render(graphics: GuiGraphics) {
        val presentation = active ?: return
        val width = graphics.guiWidth()
        val height = graphics.guiHeight()
        val elapsed = elapsedMs()
        val visibility = min(ProceduralDraw.easeOutCubic(elapsed.toFloat() / ENTER_MS),
            ((DURATION_MS - elapsed).toFloat() / EXIT_MS).coerceIn(0f, 1f))
        val reveal = ((elapsed - 180L) / 820f).coerceIn(0f, 1f)
        val scale = ProceduralDraw.easeOutBack(reveal) * (min(width, height) / 290f).coerceIn(0.6f, 1.8f)
        val scene = CinematicEffects.Scene.BADGE

        graphics.pose().pushPose()
        try {
            graphics.pose().translate(0f, 0f, 900f)
            CinematicEffects.withImpactShake(graphics, scene, elapsed) {
                CinematicEffects.backdrop(graphics, scene, elapsed, visibility)
                if (scale > 0f) drawBadgeItem(graphics, width / 2, (height * 0.46f).roundToInt(),
                    scale, visibility, reveal, elapsed, presentation.stack)
                CinematicEffects.foreground(graphics, scene, elapsed, visibility)
                val textAlpha = visibility * ProceduralDraw.easeOutCubic(((elapsed - 650L) / 500f).coerceIn(0f, 1f))
                val lift = (1f - ProceduralDraw.easeOutCubic(((elapsed - 650L) / 500f).coerceIn(0f, 1f))) * 0.032f
                CinematicEffects.banner(
                    graphics = graphics,
                    style = CinematicEffects.BannerStyle.BADGE,
                    centerXNorm = 0.5f,
                    widthNorm = 0.47f,
                    title = presentation.name,
                    subtitle = Component.translatable("cinematic.cobblemoncinematics.badge_obtained"),
                    opacity = textAlpha,
                    elapsed = elapsed,
                    centerYNorm = 0.838f + lift,
                    heightPx = 76f,
                )
            }
            CinematicEffects.transition(graphics, scene, elapsed, DURATION_MS, 690L, 4_530L)
        } finally {
            graphics.pose().popPose()
        }
    }

    private fun drawBadgeItem(
        graphics: GuiGraphics,
        centerX: Int,
        centerY: Int,
        scale: Float,
        alpha: Float,
        reveal: Float,
        elapsed: Long,
        stack: ItemStack,
    ) {
        graphics.pose().pushPose()
        graphics.pose().translate(centerX.toFloat(), centerY.toFloat(), 0.0f)
        graphics.pose().scale(scale * 5.2f, scale * 5.2f, 1.0f)
        val tilt = (1.0f - reveal) * -16.0f + sin(elapsed / 420.0).toFloat() * 0.8f
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(tilt))
        graphics.setColor(1.0f, 1.0f, 1.0f, alpha)
        graphics.renderItem(stack, -8, -8)
        graphics.setColor(1.0f, 1.0f, 1.0f, 1.0f)
        graphics.pose().popPose()
    }

    private fun startNext() {
        active = queue.pollFirst() ?: return
        CinematicState.refresh()
        startedAt = System.nanoTime()
        if (ClientConfig.badgeSound.get()) {
            Minecraft.getInstance().soundManager.play(
                // Keep the explicit volume so the sound is not affected by the attenuated overload.
                SimpleSoundInstance.forUI(ModSounds.BADGE_GET.get(), 1.0f, 0.5f),
            )
        }
    }

    private fun finishCurrent() {
        active = null
        CinematicState.refresh()
        if (queue.isNotEmpty()) {
            startNext()
            return
        }
        testing = false

        val minecraft = Minecraft.getInstance()
        if (minecraft.screen is BadgeCinematicScreen) {
            minecraft.setScreen(null)
        }
    }

    private fun stopAll() {
        queue.clear()
        active = null
        testing = false
        CinematicState.refresh()
        val minecraft = Minecraft.getInstance()
        if (minecraft.screen is BadgeCinematicScreen) {
            minecraft.setScreen(null)
        }
    }

    private fun elapsedMs(): Long = (System.nanoTime() - startedAt) / 1_000_000L

    private data class BadgePresentation(val id: ResourceLocation, val name: Component, val stack: ItemStack)

}

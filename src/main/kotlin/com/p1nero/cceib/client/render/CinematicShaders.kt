package com.p1nero.cceib.client.render

import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import com.p1nero.cceib.CobblemonCinematicsMod
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.ShaderInstance
import net.minecraft.resources.ResourceLocation
import net.neoforged.neoforge.client.event.RegisterShadersEvent
import java.io.IOException

object CinematicShaders {
    @Volatile
    var backdropShader: ShaderInstance? = null
        private set

    fun register(event: RegisterShadersEvent) {
        try {
            event.registerShader(
                ShaderInstance(
                    event.resourceProvider,
                    ResourceLocation.fromNamespaceAndPath(CobblemonCinematicsMod.ID, "cinematic_backdrop"),
                    DefaultVertexFormat.POSITION_TEX,
                ),
            ) { shader ->
                backdropShader = shader
            }
        } catch (e: IOException) {
            CobblemonCinematicsMod.LOGGER.error(
                "Failed to register cinematic_backdrop shader; using mesh fallback",
                e,
            )
            backdropShader = null
        }
    }

    fun renderBackdrop(
        graphics: GuiGraphics,
        sceneId: Int,
        timeSec: Float,
        opacity: Float,
        extra: Float = 0f,
    ): Boolean {
        val shader = backdropShader ?: return false
        val width = graphics.guiWidth().toFloat()
        val height = graphics.guiHeight().toFloat()
        if (width <= 0f || height <= 0f || opacity <= 0.001f) return true

        graphics.flush()
        shader.getUniform("SceneId")?.set(sceneId.toFloat())
        shader.getUniform("Time")?.set(timeSec)
        shader.getUniform("Opacity")?.set(opacity.coerceIn(0f, 1f))
        shader.getUniform("Extra")?.set(extra)

        RenderSystem.enableBlend()
        RenderSystem.defaultBlendFunc()
        RenderSystem.disableDepthTest()
        RenderSystem.depthMask(false)
        RenderSystem.disableCull()
        RenderSystem.setShader { shader }

        // Overscan slightly so camera impact shake never reveals edge seams.
        val pad = 20f
        val u0 = -pad / width
        val v0 = -pad / height
        val u1 = 1f + pad / width
        val v1 = 1f + pad / height

        val matrix = graphics.pose().last().pose()
        val buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX)
        buffer.addVertex(matrix, -pad, height + pad, 0f).setUv(u0, v1)
        buffer.addVertex(matrix, width + pad, height + pad, 0f).setUv(u1, v1)
        buffer.addVertex(matrix, width + pad, -pad, 0f).setUv(u1, v0)
        buffer.addVertex(matrix, -pad, -pad, 0f).setUv(u0, v0)
        BufferUploader.drawWithShader(buffer.buildOrThrow())

        RenderSystem.depthMask(true)
        RenderSystem.enableDepthTest()
        RenderSystem.enableCull()
        return true
    }
}

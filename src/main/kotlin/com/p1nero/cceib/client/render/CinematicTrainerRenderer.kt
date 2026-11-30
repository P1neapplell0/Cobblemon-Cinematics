package com.p1nero.cceib.client.render

import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.client.model.PlayerModel
import net.minecraft.client.model.geom.ModelPart
import net.minecraft.client.model.geom.PartPose
import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.world.entity.LivingEntity
import kotlin.math.sin

/** Keep the real renderer and its cosmetic layers, but apply the cinematic pose at draw time. */
object CinematicTrainerRenderer {
    enum class PoseStyle {
        GIMMICK_REACH,
        CHAMPION_VICTORY,
    }

    private var active: PoseScope? = null

    fun render(graphics: GuiGraphics, width: Int, height: Int, scale: Int, player: AbstractClientPlayer) {
        renderInBounds(
            graphics = graphics,
            x0 = 0,
            y0 = 0,
            x1 = width,
            y1 = height,
            scale = scale,
            yaw = 0.28f,
            pitch = -0.04f,
            player = player,
            style = PoseStyle.GIMMICK_REACH,
            timeSec = 0f,
        )
    }

    fun renderInBounds(
        graphics: GuiGraphics,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
        scale: Int,
        yaw: Float,
        pitch: Float,
        player: AbstractClientPlayer,
        style: PoseStyle = PoseStyle.CHAMPION_VICTORY,
        timeSec: Float = 0f,
    ) {
        val previous = active
        val scope = PoseScope(player, style, timeSec)
        active = scope
        try {
            InventoryScreen.renderEntityInInventoryFollowsAngle(
                graphics, x0, y0, x1, y1, scale, -0.04f, yaw, pitch, player,
            )
        } finally {
            scope.original.forEach { (part, pose) -> part.loadPose(pose) }
            active = previous
        }
    }

    @JvmStatic
    fun applyPose(entity: LivingEntity, model: Any) {
        val scope = active ?: return
        if (entity !== scope.player || model !is PlayerModel<*>) return
        for (part in arrayOf(model.leftArm, model.rightArm, model.leftSleeve, model.rightSleeve)) {
            scope.original.putIfAbsent(part, part.storePose())
        }
        when (scope.style) {
            PoseStyle.GIMMICK_REACH -> {
                model.leftArm.setRotation(LEFT_ARM_RAISED, 0f, 0f)
                model.rightArm.setRotation(RIGHT_ARM_BACK, 0f, RIGHT_ARM_BACK)
            }
            PoseStyle.CHAMPION_VICTORY -> {
                val wave = Math.toRadians(sin(scope.timeSec * 2.6).toDouble() * 4.0).toFloat()
                model.rightArm.setRotation(CHAMPION_RIGHT_X + wave, CHAMPION_RIGHT_Y, CHAMPION_RIGHT_Z)
                model.leftArm.setRotation(CHAMPION_LEFT_X, 0f, CHAMPION_LEFT_Z)
            }
        }
        model.leftSleeve.copyFrom(model.leftArm)
        model.rightSleeve.copyFrom(model.rightArm)
    }

    private class PoseScope(
        val player: AbstractClientPlayer,
        val style: PoseStyle,
        val timeSec: Float,
    ) {
        val original = mutableMapOf<ModelPart, PartPose>()
    }

    private val LEFT_ARM_RAISED = Math.toRadians(-170.0).toFloat()
    private val RIGHT_ARM_BACK = Math.toRadians(30.0).toFloat()

    private val CHAMPION_RIGHT_X = Math.toRadians(-148.0).toFloat()
    private val CHAMPION_RIGHT_Y = Math.toRadians(-14.0).toFloat()
    private val CHAMPION_RIGHT_Z = Math.toRadians(16.0).toFloat()
    private val CHAMPION_LEFT_X = Math.toRadians(-16.0).toFloat()
    private val CHAMPION_LEFT_Z = Math.toRadians(-14.0).toFloat()
}

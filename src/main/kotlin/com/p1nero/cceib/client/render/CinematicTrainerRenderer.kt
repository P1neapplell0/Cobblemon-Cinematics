package com.p1nero.cceib.client.render

import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.client.model.PlayerModel
import net.minecraft.client.model.geom.ModelPart
import net.minecraft.client.model.geom.PartPose
import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.world.entity.LivingEntity

/** Keep the real renderer and its cosmetic layers, but apply the cinematic pose at draw time. */
object CinematicTrainerRenderer {
    private var active: PoseScope? = null

    fun render(graphics: GuiGraphics, width: Int, height: Int, scale: Int, player: AbstractClientPlayer) {
        val previous = active
        val scope = PoseScope(player)
        active = scope
        try {
            InventoryScreen.renderEntityInInventoryFollowsAngle(
                graphics, 0, 0, width, height, scale, -0.04f, 0.28f, -0.04f, player,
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
        model.leftArm.setRotation(LEFT_ARM_RAISED, 0f, 0f)
        model.rightArm.setRotation(RIGHT_ARM_BACK, 0f, RIGHT_ARM_BACK)
        model.leftSleeve.copyFrom(model.leftArm)
        model.rightSleeve.copyFrom(model.rightArm)
    }

    private class PoseScope(val player: AbstractClientPlayer) {
        val original = mutableMapOf<ModelPart, PartPose>()
    }

    private val LEFT_ARM_RAISED = Math.toRadians(-170.0).toFloat()
    private val RIGHT_ARM_BACK = Math.toRadians(30.0).toFloat()
}

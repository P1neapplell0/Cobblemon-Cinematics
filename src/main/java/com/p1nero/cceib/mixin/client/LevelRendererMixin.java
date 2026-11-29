package com.p1nero.cceib.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.p1nero.cceib.client.battle.BattleCameraController;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "renderEntity", at = @At("HEAD"), cancellable = true)
    private void cobblemoncinematics$hideWorldPlayer(
        Entity entity,
        double cameraX,
        double cameraY,
        double cameraZ,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource buffers,
        CallbackInfo callback
    ) {
        // Skip the dispatcher so the vanilla shadow is omitted along with the model.
        if (BattleCameraController.shouldHideWorldPlayer(entity, new Vec3(cameraX, cameraY, cameraZ), partialTick)) {
            callback.cancel();
        }
    }
}

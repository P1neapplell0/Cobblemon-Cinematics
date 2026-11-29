package com.p1nero.cceib.client.battle

import net.minecraft.core.BlockPos
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.shapes.VoxelShape

/** Sample the subject's silhouette and walk through every wall layer in the line of sight. */
internal object BattleSightlines {
    private const val MAX_LAYERS_PER_RAY = 4

    fun safeAnchor(center: Vec3, nearSide: Vec3, farSide: Vec3, isSolid: (Vec3) -> Boolean): Vec3 =
        sequenceOf(center, center.lerp(nearSide, 0.5), nearSide, center.lerp(farSide, 0.5), farSide)
            .firstOrNull { !isSolid(it) } ?: center

    /** Only count foreground overlap with the Pokémon, not an avatar beside or behind it. */
    fun avatarBlocks(camera: Vec3, forward: Vec3, avatar: AABB, subject: AABB): Boolean {
        val center = subject.center
        if (center.subtract(camera).dot(forward) <= 0.0) return false
        val facing = center.subtract(camera).cross(Vec3(0.0, 1.0, 0.0)).normalize()
        val side = facing.scale(0.35 * minOf(subject.xsize, subject.zsize))
        val vertical = Vec3(0.0, subject.ysize * 0.30, 0.0)
        val bounds = avatar.inflate(0.04)
        return listOf(center, center.add(side), center.subtract(side), center.add(vertical), center.subtract(vertical))
            .any { target -> bounds.contains(camera) || bounds.clip(camera, target).isPresent }
    }

    fun blockers(
        camera: Vec3,
        center: Vec3,
        halfWidth: Double,
        halfHeight: Double,
        protectedFloor: Double,
        shapeAt: (BlockPos) -> VoxelShape,
    ): Set<BlockPos> {
        val right = center.subtract(camera).cross(Vec3(0.0, 1.0, 0.0)).normalize().scale(halfWidth)
        val vertical = Vec3(0.0, halfHeight, 0.0)
        val counts = linkedMapOf<BlockPos, Int>()
        val direct = linkedSetOf<BlockPos>()
        val leftEdge = center.subtract(right)
        val rightEdge = center.add(right)
        val samples = listOf(
            center, leftEdge, rightEdge, center.add(vertical), center.subtract(vertical),
            leftEdge.add(vertical), leftEdge.subtract(vertical),
            rightEdge.add(vertical), rightEdge.subtract(vertical),
        )
        for ((index, target) in samples.withIndex()) {
            var layers = 0
            BlockGetter.traverseBlocks<Boolean, Vec3>(camera, target, target, { end, pos ->
                if (pos.y + 1.0 > protectedFloor && shapeAt(pos).clip(camera, end, pos) != null) {
                    val block = pos.immutable()
                    if (index == 0) direct += block
                    counts[block] = (counts[block] ?: 0) + 1
                    if (++layers >= MAX_LAYERS_PER_RAY) true else null
                } else null
            }, { false })
        }
        // A corner grazing one outer sample should not make a wall pulse in and out.
        return counts.keys.filterTo(direct) { counts.getValue(it) >= 2 }
    }
}

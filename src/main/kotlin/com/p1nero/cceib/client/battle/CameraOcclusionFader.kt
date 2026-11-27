package com.p1nero.cceib.client.battle

import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.SectionPos

/** Last-resort fade for confirmed line-of-sight hits, not a volume around the camera. */
object CameraOcclusionFader {
    private const val MAX_BLOCKERS = 4
    private const val CONFIRM_TICKS = 4
    private const val FADE_STEPS = 4
    private const val MIN_ALPHA = 0.2f

    private data class Fade(var consecutiveTicks: Int = 0, var step: Int = 0)

    private val fades = mutableMapOf<Long, Fade>()
    private val meshingPos = ThreadLocal.withInitial { BlockPos.MutableBlockPos() }

    @Volatile
    private var alphaByBlock: Map<Long, Float> = emptyMap()

    @JvmStatic
    fun fadeAt(pos: BlockPos): Float = alphaByBlock[pos.asLong()] ?: 1.0f

    @JvmStatic
    fun isFaded(pos: BlockPos): Boolean = fadeAt(pos) < 1.0f

    @JvmStatic
    fun setMeshingPos(pos: BlockPos) {
        meshingPos.get().set(pos)
    }

    @JvmStatic
    fun isMeshing(pos: BlockPos): Boolean = meshingPos.get().equals(pos)

    @JvmStatic
    fun isMeshingFaded(): Boolean = isFaded(meshingPos.get())

    fun tick(blockers: List<BlockPos>) {
        val hits = blockers.asSequence().map { it.asLong() }.distinct().take(MAX_BLOCKERS).toSet()
        if (hits.isEmpty() && fades.isEmpty()) return
        for (pos in hits) fades.getOrPut(pos) { Fade() }

        val next = mutableMapOf<Long, Float>()
        val iterator = fades.iterator()
        while (iterator.hasNext()) {
            val (pos, fade) = iterator.next()
            if (pos in hits) {
                fade.consecutiveTicks = (fade.consecutiveTicks + 1).coerceAtMost(CONFIRM_TICKS)
                if (fade.consecutiveTicks == CONFIRM_TICKS) fade.step = (fade.step + 1).coerceAtMost(FADE_STEPS)
            } else {
                fade.consecutiveTicks = 0
                fade.step = (fade.step - 1).coerceAtLeast(0)
                if (fade.step == 0) iterator.remove()
            }
            if (fade.step != 0) next[pos] = 1.0f - (1.0f - MIN_ALPHA) * fade.step / FADE_STEPS
        }
        publish(next)
    }

    fun clear() {
        fades.clear()
        publish(emptyMap())
    }

    private fun publish(next: Map<Long, Float>) {
        val previous = alphaByBlock
        if (next == previous) return
        alphaByBlock = next
        val levelRenderer = Minecraft.getInstance().levelRenderer
        val dirty = mutableSetOf<Long>()
        for (pos in previous.keys + next.keys) {
            if (previous[pos] == next[pos]) continue
            val block = BlockPos.of(pos)
            dirty += SectionPos.asLong(block.x shr 4, block.y shr 4, block.z shr 4)
            // Faces culled against the faded block may belong to a neighboring section.
            if ((previous[pos] == null) != (next[pos] == null)) {
                for (direction in Direction.entries) {
                    val neighbor = block.relative(direction)
                    dirty += SectionPos.asLong(neighbor.x shr 4, neighbor.y shr 4, neighbor.z shr 4)
                }
            }
        }
        for (section in dirty) {
            levelRenderer.setSectionDirty(SectionPos.x(section), SectionPos.y(section), SectionPos.z(section))
        }
    }
}

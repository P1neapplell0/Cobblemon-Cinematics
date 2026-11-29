package com.p1nero.cceib.client.battle

import net.minecraft.core.BlockPos
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.shapes.Shapes

object BattleSightlinesSimulation {
    @JvmStatic
    fun main(args: Array<String>) {
        val camera = Vec3(0.5, 1.5, -3.5)
        val subject = Vec3(0.5, 1.5, 3.5)
        val front = BlockPos(0, 1, -1)
        val back = BlockPos(0, 1, 0)
        val pillar = BlockPos(1, 1, -2)
        fun verify(name: String, expected: Set<BlockPos>, actual: Set<BlockPos>) {
            check(actual == expected) { "$name: expected $expected, got $actual" }
            println("PASS: $name")
        }
        fun scan(solids: Set<BlockPos>, from: Vec3 = camera, to: Vec3 = subject, width: Double = 0.65,
                 protectedFloor: Double = 1.25) =
            BattleSightlines.blockers(from, to, width, 0.42, protectedFloor) { pos ->
                if (pos in solids) Shapes.block() else Shapes.empty()
            }
        verify("open arena", emptySet(), scan(emptySet()))
        verify("two-block-thick partition", setOf(front, back), scan(setOf(front, back, pillar)))
        val thickWall = (-2..2).map { BlockPos(0, 1, it) }
        verify("deep wall scanning is bounded", thickWall.take(4).toSet(), scan(thickWall.toSet(), width = 0.1))
        verify("first-person proximity to wall", setOf(back), scan(setOf(back), Vec3(0.5, 1.5, -0.04)))

        val roof = (-2..2).flatMap { x -> (-4..4).map { z -> BlockPos(x, 2, z) } }.toSet()
        val floor = (-2..2).flatMap { x -> (-4..4).map { z -> BlockPos(x, 0, z) } }.toSet()
        verify("low ceiling plus partition", setOf(front, back), scan(roof + floor + setOf(front, back)))
        verify("protect floor below the subject", emptySet(),
            scan(floor, Vec3(0.5, 0.65, -3.5), protectedFloor = 1.0))
        verify("open doorway leaves the jamb intact", emptySet(), scan(setOf(pillar), width = 0.85))
        val upperCorner = Shapes.box(0.0, 0.8, 0.0, 1.0, 1.0, 1.0)
        verify("one peripheral ray grazing a corner does not fade it", emptySet(),
            BattleSightlines.blockers(camera, Vec3(0.96, 1.5, 3.5), 0.9, 0.42, 1.25) {
                if (it == BlockPos(1, 1, 2)) upperCorner else Shapes.empty()
            })
        verify("restore after obstruction is removed", emptySet(), scan(roof + floor))
        val middle = Vec3(0.5, 1.5, 0.0)
        val anchor = BattleSightlines.safeAnchor(middle, camera, subject) {
            BlockPos.containing(it) in setOf(front, back)
        }
        check(anchor == middle.lerp(camera, 0.5)) { "Anchor left inside partition: $anchor" }
        println("PASS: pick a clear anchor when the battle midpoint is inside the wall")
        val doorPost = BlockPos(1, 1, 2)
        verify("door post covers the silhouette without blocking its center", setOf(doorPost),
            scan(setOf(doorPost, doorPost.above()), width = 0.9, to = Vec3(0.96, 1.5, 3.5)))
        val pokemon = AABB(0.0, 1.0, 3.0, 1.0, 2.0, 4.0)
        val player = AABB(0.2, 1.0, -0.3, 0.8, 2.8, 0.3)
        val forward = Vec3(0.0, 0.0, 1.0)
        check(BattleSightlines.avatarBlocks(camera, forward, player, pokemon))
        println("PASS: hide the avatar in front of the Pokémon")
        check(!BattleSightlines.avatarBlocks(camera, forward, player.move(1.0, 0.0, 0.0), pokemon))
        println("PASS: keep the avatar beside the Pokémon")
        check(!BattleSightlines.avatarBlocks(camera, forward, player.move(0.0, 0.0, 5.0), pokemon))
        println("PASS: keep the avatar behind the Pokémon")
        check(!BattleSightlines.avatarBlocks(camera, forward.scale(-1.0), player, pokemon))
        println("PASS: ignore Pokémon behind the camera")
        val lowerSlab = Shapes.box(0.0, 0.0, 0.0, 1.0, 0.25, 1.0)
        verify("ray does not hit lower slab", emptySet(),
            BattleSightlines.blockers(camera, subject, 0.45, 0.15, 1.25) {
                if (it == front) lowerSlab else Shapes.empty()
            })
    }
}

package com.p1nero.cceib.client.render

import com.mojang.blaze3d.vertex.VertexConsumer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.RenderType
import net.minecraft.network.chat.Component
import org.joml.Matrix4f
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Native GUI meshes for the approved 1200 × 675 motion study. Each pass is one GUI batch. */
object CinematicEffects {
    enum class Scene(val base: Int, val accent: Int, val secondary: Int) {
        VS(0x111C31, 0x5CF6FF, 0xFF7184),
        WILD(0x092C28, 0x78FFC4, 0xC5FF7B),
        BADGE(0x30210E, 0xFFE08A, 0xFF9C47),
        MEGA(0x221431, 0xE49CFF, 0x65ECFF),
        DYNAMAX(0x351020, 0xFF709F, 0xE73486),
        Z_MOVE(0x35270B, 0xFFF286, 0xFFC12D),
        TERA(0x102C38, 0x8EFFF4, 0xAD8AFF),
    }

    fun backdrop(graphics: GuiGraphics, scene: Scene, elapsed: Long, opacity: Float) {
        if (opacity <= 0f) return
        val t = elapsed / 1000f
        pass(graphics, opacity) {
            gradient(0f, 0f, 1200f, 675f, scene.base, 0x090C16, 0.98f)
            glow(605f, 305f, 730f, 365f, scene.accent, 0.15f)
            when (scene) {
                Scene.VS -> versus(t)
                Scene.WILD -> wild(t)
                Scene.BADGE -> badge(t)
                Scene.MEGA -> {
                    floor(t, scene.accent, 161f)
                    helix(t, false)
                    repeat(3) { i ->
                        val y = 135f + i * 22f
                        quad(1044f, y, 1075f, y, 1067f, y + 9f, 1036f, y + 9f,
                            ink(scene.accent, if (t * 1.5f >= i) 0.85f else 0.2f))
                    }
                }
                Scene.DYNAMAX -> dynamax(t)
                Scene.Z_MOVE -> zMove(t)
                Scene.TERA -> tera(t)
            }
            if (scene != Scene.VS) dust(t, scene)
            for (y in 3..672 step 7) rect(0f, y.toFloat(), 1200f, y + 1f, 0x050813, 0.17f)
            frame(scene.accent, t)
        }
    }

    fun megaForeground(graphics: GuiGraphics, elapsed: Long, opacity: Float) {
        pass(graphics, opacity) { helix(elapsed / 1000f, true) }
    }

    fun vsMark(graphics: GuiGraphics, elapsed: Long, opacity: Float) {
        val frame = min(graphics.guiWidth() / 1200f, graphics.guiHeight() / 675f)
        val progress = smooth(0.58f, 0.88f, elapsed / 1000f)
        val impact = (1f - abs(elapsed - 830L) / 155f).coerceIn(0f, 1f)
        pass(graphics, opacity * progress) {
            val spread = 9f * impact
            quad(538f - spread, 251f, 688f + spread, 251f, 649f + spread, 407f, 500f - spread, 407f, ink(0x080E1A, 0.96f))
            line(538f - spread, 251f, 688f + spread, 251f, 1.7f, Scene.VS.accent, 0.58f)
            line(500f - spread, 407f, 649f + spread, 407f, 1.7f, Scene.VS.secondary, 0.58f)
        }
        ProceduralDraw.drawCenteredScaledString(graphics, Minecraft.getInstance().font, Component.literal("VS").withStyle(net.minecraft.ChatFormatting.BOLD),
            graphics.guiWidth() / 2, (graphics.guiHeight() * 0.452f).toInt(), ink(0xFFFFFF, opacity * progress),
            (graphics.guiWidth() * 0.13f).toInt(), frame * (6.9f + impact))
    }

    fun title(
        graphics: GuiGraphics, center: Float, width: Float, title: Component, subtitle: Component?,
        accent: Int, opacity: Float, top: Float = 0.785f,
    ) {
        if (opacity < 0.02f) return
        val x = center * 1200f
        val y = top * 675f
        val half = width * 600f
        pass(graphics, opacity) {
            quad(x - half + 15f, y, x + half, y, x + half - 15f, y + 73f, x - half, y + 73f, ink(0x090D17, 0.93f))
            line(x - half + 15f, y, x - 19f, y, 2f, accent, 0.85f)
            line(x - 19f, y, x - 14f, y - 5f, 2f, accent, 0.85f)
            line(x - 14f, y - 5f, x + 14f, y - 5f, 2f, accent, 0.85f)
            line(x + 14f, y - 5f, x + 19f, y, 2f, accent, 0.85f)
            line(x + 19f, y, x + half, y, 2f, accent, 0.85f)
        }
        val font = Minecraft.getInstance().font
        val screenWidth = graphics.guiWidth()
        val screenHeight = graphics.guiHeight()
        val fit = min(screenWidth / 1200f, screenHeight / 675f)
        val centerX = (center * screenWidth).toInt()
        val maxWidth = (width * screenWidth * 0.9f).toInt().coerceAtLeast(1)
        ProceduralDraw.drawCenteredScaledString(graphics, font, title, centerX,
            ((top + if (subtitle == null) 0.035f else 0.019f) * screenHeight).toInt(), ink(0xFFFFFF, opacity), maxWidth, fit * 3.15f)
        if (subtitle != null) {
            ProceduralDraw.drawCenteredScaledString(graphics, font, subtitle, centerX,
                ((top + 0.069f) * screenHeight).toInt(), ink(accent, opacity), maxWidth, fit * 1.7f)
        }
    }

    fun transition(graphics: GuiGraphics, scene: Scene, elapsed: Long, duration: Long, hit: Long, tail: Long) {
        val sweep = smooth(tail.toFloat(), duration.toFloat(), elapsed.toFloat())
        val impact = (1f - abs(elapsed - hit) / 90f).coerceIn(0f, 1f)
        if (sweep <= 0f && impact <= 0f) return
        pass(graphics, 1f) {
            if (sweep > 0f && sweep < 1f) {
                val x = -220f + 1910f * sweep
                quad(x - 72f, 0f, x, 0f, x - 345f, 675f, x - 417f, 675f, ink(scene.accent, 0.66f * (1f - sweep)))
            }
            if (impact > 0f) glow(600f, 315f, 620f, 420f, scene.accent, 0.22f * impact * impact)
        }
    }

    private inline fun pass(graphics: GuiGraphics, opacity: Float, draw: Mesh.() -> Unit) {
        if (opacity <= 0f) return
        val consumer = graphics.bufferSource().getBuffer(RenderType.gui())
        Mesh(consumer, graphics.pose().last().pose(), graphics.guiWidth() / 1200f, graphics.guiHeight() / 675f, opacity).draw()
        graphics.flush()
    }

    private class Mesh(
        private val consumer: VertexConsumer, private val pose: Matrix4f,
        private val sx: Float, private val sy: Float, private val alpha: Float,
    ) {
        fun ink(rgb: Int, opacity: Float) = CinematicEffects.ink(rgb, alpha * opacity)

        private fun vertex(x: Float, y: Float, color: Int) {
            consumer.addVertex(pose, x * sx, y * sy, 0f).setColor(color)
        }

        fun quad(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, dx: Float, dy: Float, color: Int) {
            // Match GuiGraphics.fill's winding after the GUI's Y flip.
            if ((bx - ax) * (cy - ay) - (by - ay) * (cx - ax) < 0) {
                vertex(ax, ay, color); vertex(bx, by, color); vertex(cx, cy, color); vertex(dx, dy, color)
            } else {
                vertex(dx, dy, color); vertex(cx, cy, color); vertex(bx, by, color); vertex(ax, ay, color)
            }
        }

        fun rect(x: Float, y: Float, right: Float, bottom: Float, rgb: Int, opacity: Float) =
            quad(x, y, right, y, right, bottom, x, bottom, ink(rgb, opacity))

        fun gradient(x: Float, y: Float, right: Float, bottom: Float, top: Int, base: Int, opacity: Float) {
            vertex(right, bottom, ink(base, opacity)); vertex(right, y, ink(top, opacity))
            vertex(x, y, ink(top, opacity)); vertex(x, bottom, ink(base, opacity))
        }

        fun line(ax: Float, ay: Float, bx: Float, by: Float, width: Float, rgb: Int, opacity: Float) {
            val length = hypot(bx - ax, by - ay)
            if (length <= 0.01f || opacity <= 0f) return
            val nx = (by - ay) * width / (2 * length)
            val ny = (ax - bx) * width / (2 * length)
            quad(ax - nx, ay - ny, bx - nx, by - ny, bx + nx, by + ny, ax + nx, ay + ny, ink(rgb, opacity))
        }

        fun glow(x: Float, y: Float, rx: Float, ry: Float, rgb: Int, opacity: Float) {
            val core = ink(rgb, opacity)
            val mid = ink(rgb, opacity * 0.35f)
            val edge = ink(rgb, 0f)
            repeat(24) { i ->
                val ax = cos(i * TAU / 24) * rx
                val ay = sin(i * TAU / 24) * ry
                val bx = cos((i + 1) * TAU / 24) * rx
                val by = sin((i + 1) * TAU / 24) * ry
                vertex(x, y, core); vertex(x + bx * 0.48f, y + by * 0.48f, mid)
                vertex(x + ax * 0.48f, y + ay * 0.48f, mid); vertex(x, y, core)
                vertex(x + ax * 0.48f, y + ay * 0.48f, mid); vertex(x + bx * 0.48f, y + by * 0.48f, mid)
                vertex(x + bx, y + by, edge); vertex(x + ax, y + ay, edge)
            }
        }

        fun ring(x: Float, y: Float, rx: Float, ry: Float, rgb: Int, opacity: Float, width: Float = 1.5f, angle: Float = 0f) {
            val c = cos(angle)
            val s = sin(angle)
            var px = x + c * rx
            var py = y + s * rx
            for (i in 1..64) {
                val dx = cos(i * TAU / 64) * rx
                val dy = sin(i * TAU / 64) * ry
                val qx = x + c * dx - s * dy
                val qy = y + s * dx + c * dy
                line(px, py, qx, qy, width, rgb, opacity)
                px = qx
                py = qy
            }
        }

        fun floor(t: Float, color: Int, radius: Float) {
            glow(600f, 479f, radius * 1.6f, 73f, color, 0.18f)
            ring(600f, 478f, radius, 35f, color, 0.8f, 2.2f)
            ring(600f, 478f, radius * 1.18f, 44f, color, 0.36f)
            ring(600f, 478f, radius * 1.42f, 55f, color, 0.28f)
            for (i in -4..4) line(600f + i * radius * 0.14f, 450f, 600f + i * radius * 0.2f, 503f, 1.2f, color, 0.23f)
            repeat(3) { i ->
                val a = t * 0.8f + i * TAU / 3
                val px = 600f + cos(a) * radius
                val py = 478f + sin(a) * 35f
                line(px - 8f, py, px + 8f, py, 3f, color, 0.9f)
            }
        }

        fun versus(t: Float) {
            val opening = 1f - smooth(0f, 0.66f, t)
            val left = opening * -580f
            val right = opening * 580f
            quad(left - 300f, 78f, left + 723f, 78f, left + 475f, 601f, left - 300f, 601f, ink(0x103155, 0.98f))
            quad(right + 749f, 78f, right + 1500f, 78f, right + 1500f, 601f, right + 501f, 601f, ink(0x481D32, 0.98f))
            quad(left + 685f, 78f, left + 730f, 78f, left + 482f, 601f, left + 437f, 601f, ink(0x0B4861, 0.76f))
            quad(right + 746f, 78f, right + 775f, 78f, right + 527f, 601f, right + 498f, 601f, ink(0x912C51, 0.55f))
            line(736f, 63f, 480f, 612f, 2f, 0xE2F8FF, smooth(0.24f, 0.65f, t) * 0.88f)
            repeat(36) { i ->
                val blue = i % 2 == 0
                val x = if (blue) (i * 113f + t * 345f) % 720f - 165f + left else (i * 113f - t * 345f + 6000f) % 720f + 540f + right
                val y = 94f + noise(i + 71) * 515f
                val length = 32f + noise(i + 180) * 153f
                line(x, y, x + length, y - length * 0.25f, if (i % 5 == 0) 4f else 1.5f,
                    if (blue) Scene.VS.accent else Scene.VS.secondary, 0.17f + noise(i) * 0.37f)
            }
        }

        fun wild(t: Float) {
            val scene = Scene.WILD
            floor(t, scene.accent, 185f)
            val arrival = smooth(0.04f, 0.83f, t)
            repeat(56) { i ->
                val a = i * TAU / 56 + noise(i) * 0.13f
                val r = 248f + noise(i + 120) * 350f + (1f - arrival) * 360f
                val length = 36f + noise(i + 250) * 195f
                line(600f + cos(a) * r, 311f + sin(a) * r * 0.63f,
                    600f + cos(a) * (r + length), 311f + sin(a) * (r + length) * 0.63f,
                    if (i % 5 == 0) 5f else 1.5f, if (i % 4 == 0) scene.secondary else scene.accent, 0.16f + arrival * 0.39f)
            }
            for (side in intArrayOf(-1, 1)) {
                val x = 600f + side * (264f + (1f - arrival) * 340f)
                line(x, 181f, x + side * 70f, 135f, 3f, scene.accent, 0.72f)
                line(x, 414f, x + side * 70f, 460f, 3f, scene.accent, 0.72f)
            }
        }

        fun badge(t: Float) {
            val scene = Scene.BADGE
            val reveal = smooth(0.14f, 0.88f, t)
            glow(600f, 311f, 292f, 281f, scene.secondary, 0.43f)
            repeat(8) { i ->
                val x = 425f + i * 48f + sin(t + i) * 32f
                quad(x - 13f, 60f, x + 9f, 60f, x + 72f, 565f, x - 80f, 565f, ink(scene.accent, 0.045f * reveal))
            }
            for (radius in floatArrayOf(147f, 184f, 221f)) {
                val r = radius * (0.75f + reveal * 0.25f)
                ring(600f, 311f, r, r * 0.87f, scene.accent, reveal * (if (radius == 184f) 0.65f else 0.29f))
                repeat(28) { i ->
                    val a = i * TAU / 28 + t * (if (radius == 184f) 0.2f else -0.14f)
                    val inner = r - if (i % 4 == 0) 11f else 5f
                    line(600f + cos(a) * inner, 311f + sin(a) * inner * 0.87f, 600f + cos(a) * r,
                        311f + sin(a) * r * 0.87f, 2f, scene.accent, reveal * 0.65f)
                }
            }
            val sweep = smooth(0.64f, 1.48f, t)
            if (sweep in 0.001f..0.999f) {
                val x = 470f + sweep * 238f
                line(x, 411f, x + 55f, 217f, 3.5f, 0xFFF4BD, sin(sweep * PI).toFloat() * 0.85f)
            }
        }

        fun helix(t: Float, front: Boolean) {
            val energy = smooth(0.04f, 0.4f, t) * (1f - 0.7f * smooth(2.02f, 2.77f, t))
            repeat(2) { j ->
                val rgb = if (j == 0) Scene.MEGA.accent else Scene.MEGA.secondary
                var oldX = 0f
                var oldY = 0f
                var oldSide = false
                for (i in 0..112) {
                    val f = i / 112f
                    val a = f * TAU * 1.42f - t * 4f + j * TAU / 2f
                    val r = (140f + sin(f * TAU / 2f) * 124f) * (1f - 0.28f * smooth(0.5f, 2.02f, t))
                    val x = 600f + sin(a) * r
                    val y = 500f - f * 395f + cos(a) * 26f
                    val side = cos(a) > 0f
                    if (i > 0 && side == front && oldSide == side) {
                        line(oldX, oldY, x, y, if (front) 4f else 2.8f, rgb, energy * (if (front) 0.65f else 0.82f))
                        if (i % 14 == 0) glow(x, y, 11f, 11f, rgb, energy * 0.82f)
                    }
                    oldX = x
                    oldY = y
                    oldSide = side
                }
            }
        }

        fun dynamax(t: Float) {
            val scene = Scene.DYNAMAX
            val rise = smooth(0f, 0.55f, t)
            for (i in -8..8) line(600f + i * 33f, 420f, 600f + i * 151f, 675f, 2f, scene.accent, 0.25f)
            for (i in 1..7) {
                val y = 420f + i * i * 4.8f
                line(0f, y, 1200f, y, 1.8f, scene.accent, 0.24f)
            }
            repeat(24) { i ->
                val x = 600f + cos(i * 2.4f + t * 0.2f) * (175f + noise(i) * 260f)
                val y = 153f + sin(i * 2.4f + t * 0.36f) * 30f - (1f - rise) * 105f
                glow(x, y, 110f + noise(i) * 108f, 39f + noise(i + 18) * 45f, scene.secondary, 0.48f)
                if (i % 3 == 0) ring(x, y, 104f, 15f, scene.accent, 0.39f, 2.4f, -0.15f)
            }
            floor(t, scene.accent, 135f + smooth(2.02f, 2.75f, t) * 116f)
            repeat(3) { i ->
                val x = 600f + cos(t * 2f + i * TAU / 3f) * 325f
                line(x + 66f, 127f, x, 241f, 3f, scene.accent, 0.56f)
                line(x, 241f, x + 43f, 288f, 3f, scene.accent, 0.56f)
                line(x + 43f, 288f, x - 28f, 391f, 3f, scene.accent, 0.56f)
            }
        }

        fun zMove(t: Float) {
            val scene = Scene.Z_MOVE
            floor(t, scene.accent, 166f)
            val trace = smooth(0f, 1.36f, t) * 3f
            for (i in 0..2) {
                val amount = (trace - i).coerceIn(0f, 1f)
                if (amount <= 0f) continue
                val x = Z_X[i] + (Z_X[i + 1] - Z_X[i]) * amount
                val y = Z_Y[i] + (Z_Y[i + 1] - Z_Y[i]) * amount
                line(Z_X[i], Z_Y[i], x, y, 18f, scene.secondary, 0.2f)
                line(Z_X[i], Z_Y[i], x, y, 7f, scene.secondary, 0.75f)
                line(Z_X[i], Z_Y[i], x, y, 3f, scene.accent, 0.98f)
            }
            val energy = smooth(1.96f, 2.09f, t) * (1f - smooth(2.14f, 3.12f, t))
            if (energy <= 0f) return
            repeat(7) { i ->
                val a = noise(101 + i) * TAU + t * 0.7f
                val dx = cos(a)
                val dy = sin(a)
                var px = 600f + dx * 111f
                var py = 320f + dy * 74f
                for (j in 1..6) {
                    val x = 600f + dx * (111f + j * 51f) - dy * (noise(i * 33 + j) - 0.5f) * 79f
                    val y = 320f + dy * (74f + j * 26f) + dx * (noise(i * 29 + j) - 0.5f) * 48f
                    line(px, py, x, y, 9f, scene.secondary, energy * 0.44f)
                    line(px, py, x, y, 2.3f, scene.accent, energy * 0.8f)
                    px = x
                    py = y
                }
            }
        }

        fun tera(t: Float) {
            val scene = Scene.TERA
            floor(t, scene.accent, 162f)
            val arrival = smooth(0f, 1.49f, t)
            val reveal = smooth(1.96f, 2.3f, t)
            for (i in 0..5) {
                val x = 546f + i * 22f
                quad(x, 143f, x + 13f, 152f, 361f + i * 98f, 483f, 296f + i * 98f, 483f,
                    ink(if (i % 2 == 0) scene.accent else scene.secondary, reveal * 0.15f))
            }
            repeat(16) { i ->
                val a = i * TAU / 16f + t * 0.31f
                val r = 221f + 130f * (1f - arrival) + 19f * sin(i.toFloat())
                crystal(600f + cos(a) * r, 306f + sin(a) * r * 0.64f, 12f + noise(i) * 23f,
                    if (i % 2 == 0) scene.accent else scene.secondary, a + t * 0.36f, 0.82f)
            }
            val y = 135f + sin(t * 3f) * 5f
            glow(600f, y, 105f, 76f, scene.accent, reveal * 0.43f)
            crystal(600f, y, 57f, scene.accent, 0f, reveal * 0.78f)
            crystal(544f, y + 15f, 33f, 0x8EBDFF, -0.47f, reveal * 0.72f)
            crystal(656f, y + 15f, 33f, scene.secondary, 0.49f, reveal * 0.72f)
        }

        private fun crystal(x: Float, y: Float, r: Float, rgb: Int, angle: Float, opacity: Float) {
            val nc = cos(angle)
            val ns = sin(angle)
            val tx = x + ns * r
            val ty = y - nc * r
            val bx = x - ns * r * 0.77f
            val by = y + nc * r * 0.77f
            val lx = x - nc * r * 0.69f
            val ly = y - ns * r * 0.69f
            val rx = x + nc * r * 0.69f
            val ry = y + ns * r * 0.69f
            quad(tx, ty, rx, ry, bx, by, lx, ly, ink(rgb, opacity * 0.66f))
            quad(tx, ty, x, y, bx, by, lx, ly, ink(0xF0FFFF, opacity * 0.44f))
            line(tx, ty, rx, ry, 1.6f, 0xF0FFFF, opacity)
            line(tx, ty, lx, ly, 1.6f, 0xF0FFFF, opacity)
            line(lx, ly, bx, by, 1.6f, 0xF0FFFF, opacity * 0.7f)
            line(rx, ry, bx, by, 1.6f, 0xF0FFFF, opacity * 0.7f)
            line(lx, ly, rx, ry, 1f, 0xF0FFFF, opacity * 0.63f)
        }

        fun dust(t: Float, scene: Scene) {
            repeat(78) { i ->
                val a = noise(i + 300) * TAU
                val distance = 75f + (noise(i + 430) * 550f + t * (48f + noise(i) * 70f)) % 550f
                val x = 600f + cos(a) * distance
                val y = 319f + sin(a) * distance * 0.61f
                val length = 3f + noise(i + 560) * 19f
                line(x, y, x + cos(a) * length, y + sin(a) * length, 1.6f,
                    if (i % 3 == 0) scene.secondary else scene.accent, 0.14f + noise(i + 700) * 0.38f)
            }
        }

        fun frame(rgb: Int, t: Float) {
            for (x in floatArrayOf(25f, 1175f)) for (y in floatArrayOf(25f, 650f)) {
                line(x, y, x + if (x < 600) 48f else -48f, y, 1.7f, 0xE0F2FF, 0.38f)
                line(x, y, x, y + if (y < 330) 43f else -43f, 1.7f, 0xE0F2FF, 0.38f)
            }
            repeat(10) { i -> rect(547f + i * 11f, 629f, 553f + i * 11f, 634f, rgb, if (t * 2f > i) 0.82f else 0.24f) }
        }
    }

    private val TAU = (2 * PI).toFloat()
    private val Z_X = floatArrayOf(413f, 815f, 480f, 806f)
    private val Z_Y = floatArrayOf(163f, 163f, 464f, 464f)
    private fun ink(rgb: Int, opacity: Float) = ((opacity.coerceIn(0f, 1f) * 255 + 0.5f).toInt() shl 24) or rgb
    private fun smooth(start: Float, end: Float, x: Float): Float {
        val p = ((x - start) / (end - start)).coerceIn(0f, 1f)
        return p * p * (3f - 2f * p)
    }
    private fun noise(seed: Int): Float {
        val hash = (seed xor 0x7F4A7C15) * 0x45D9F3B
        val mixed = (hash xor (hash ushr 16)) * 0x45D9F3B
        return ((mixed xor (mixed ushr 16)) and 0xFFFF) / 65535f
    }
}

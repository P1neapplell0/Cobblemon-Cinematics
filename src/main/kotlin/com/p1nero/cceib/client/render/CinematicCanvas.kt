package com.p1nero.cceib.client.render

import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferBuilder
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.GameRenderer
import org.joml.Matrix4f
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * High-precision 1200x675 virtual-coordinate GPU vector canvas for cinematics.
 * Batches POSITION_COLOR triangles into normal alpha-blended and additive-glow passes.
 */
internal class CinematicCanvas(
    private val matrix: Matrix4f,
    private val sx: Float,
    private val sy: Float,
    private val masterAlpha: Float,
) {
    private val normalVerts = FloatArrayList(2048)
    private val normalCols = IntArrayList(1024)
    private val addVerts = FloatArrayList(1024)
    private val addCols = IntArrayList(512)

    private var additive = false

    inline fun additivePass(block: () -> Unit) {
        val prev = additive
        additive = true
        try {
            block()
        } finally {
            additive = prev
        }
    }

    fun tri(x0: Float, y0: Float, c0: Int, x1: Float, y1: Float, c1: Int, x2: Float, y2: Float, c2: Int) {
        val a0 = scaleAlpha(c0)
        val a1 = scaleAlpha(c1)
        val a2 = scaleAlpha(c2)
        if ((a0 ushr 24) == 0 && (a1 ushr 24) == 0 && (a2 ushr 24) == 0) return
        val verts = if (additive) addVerts else normalVerts
        val cols = if (additive) addCols else normalCols
        verts.add(x0 * sx, y0 * sy)
        verts.add(x1 * sx, y1 * sy)
        verts.add(x2 * sx, y2 * sy)
        cols.add(a0)
        cols.add(a1)
        cols.add(a2)
    }

    fun tri(x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, color: Int) {
        tri(x0, y0, color, x1, y1, color, x2, y2, color)
    }

    fun quad(
        x0: Float, y0: Float, c0: Int,
        x1: Float, y1: Float, c1: Int,
        x2: Float, y2: Float, c2: Int,
        x3: Float, y3: Float, c3: Int,
    ) {
        tri(x0, y0, c0, x1, y1, c1, x2, y2, c2)
        tri(x0, y0, c0, x2, y2, c2, x3, y3, c3)
    }

    fun quad(
        x0: Float, y0: Float,
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        x3: Float, y3: Float,
        color: Int,
    ) {
        quad(x0, y0, color, x1, y1, color, x2, y2, color, x3, y3, color)
    }

    fun rect(x0: Float, y0: Float, x1: Float, y1: Float, color: Int) {
        quad(x0, y0, x1, y0, x1, y1, x0, y1, color)
    }

    fun rectVGrad(x0: Float, y0: Float, x1: Float, y1: Float, topColor: Int, bottomColor: Int) {
        quad(x0, y0, topColor, x1, y0, topColor, x1, y1, bottomColor, x0, y1, bottomColor)
    }

    fun rectHGrad(x0: Float, y0: Float, x1: Float, y1: Float, leftColor: Int, rightColor: Int) {
        quad(x0, y0, leftColor, x1, y0, rightColor, x1, y1, rightColor, x0, y1, leftColor)
    }

    fun polyFill(xs: FloatArray, ys: FloatArray, count: Int, color: Int) {
        if (count < 3) return
        val x0 = xs[0]
        val y0 = ys[0]
        for (i in 1 until count - 1) {
            tri(x0, y0, xs[i], ys[i], xs[i + 1], ys[i + 1], color)
        }
    }

    fun polyStroke(xs: FloatArray, ys: FloatArray, count: Int, width: Float, color: Int, closed: Boolean = true) {
        if (count < 2) return
        val end = if (closed) count else count - 1
        for (i in 0 until end) {
            val j = (i + 1) % count
            line(xs[i], ys[i], xs[j], ys[j], width, color)
        }
    }

    fun line(x0: Float, y0: Float, x1: Float, y1: Float, width: Float, color: Int) {
        line(x0, y0, color, x1, y1, color, width)
    }

    fun line(x0: Float, y0: Float, c0: Int, x1: Float, y1: Float, c1: Int, width: Float) {
        val dx = x1 - x0
        val dy = y1 - y0
        val len = hypot(dx, dy)
        if (len < 0.001f || width <= 0.01f) return
        val hw = width * 0.5f
        val nx = -dy / len * hw
        val ny = dx / len * hw
        quad(
            x0 + nx, y0 + ny, c0,
            x1 + nx, y1 + ny, c1,
            x1 - nx, y1 - ny, c1,
            x0 - nx, y0 - ny, c0,
        )
    }

    fun polyline(xs: FloatArray, ys: FloatArray, count: Int, width: Float, color: Int) {
        if (count < 2) return
        for (i in 0 until count - 1) {
            line(xs[i], ys[i], xs[i + 1], ys[i + 1], width, color)
        }
    }

    fun ellipseFill(cx: Float, cy: Float, rx: Float, ry: Float, color: Int, segments: Int = 36, rot: Float = 0f) {
        if (rx <= 0.1f || ry <= 0.1f) return
        val cr = cos(rot)
        val sr = sin(rot)
        var px = cx + rx * cr
        var py = cy + rx * sr
        for (i in 1..segments) {
            val a = i * TAU / segments
            val lx = cos(a) * rx
            val ly = sin(a) * ry
            val nx = cx + lx * cr - ly * sr
            val ny = cy + lx * sr + ly * cr
            tri(cx, cy, px, py, nx, ny, color)
            px = nx
            py = ny
        }
    }

    fun ellipseFillVGrad(
        cx: Float, cy: Float, rx: Float, ry: Float,
        topColor: Int, bottomColor: Int, segments: Int = 32,
    ) {
        if (rx <= 0.1f || ry <= 0.1f) return
        val midColor = lerpArgb(topColor, bottomColor, 0.5f)
        var px = cx + rx
        var py = cy
        var pc = midColor
        for (i in 1..segments) {
            val a = i * TAU / segments
            val nx = cx + cos(a) * rx
            val ny = cy + sin(a) * ry
            val t = ((ny - (cy - ry)) / (2f * ry)).coerceIn(0f, 1f)
            val nc = lerpArgb(topColor, bottomColor, t)
            tri(cx, cy, midColor, px, py, pc, nx, ny, nc)
            px = nx
            py = ny
            pc = nc
        }
    }

    fun ellipseStroke(
        cx: Float, cy: Float, rx: Float, ry: Float,
        width: Float, color: Int, segments: Int = 44, rot: Float = 0f,
    ) {
        if (rx <= 0.1f || ry <= 0.1f || width <= 0.05f) return
        val hw = width * 0.5f
        val rxi = max(0.1f, rx - hw)
        val ryi = max(0.1f, ry - hw)
        val rxo = rx + hw
        val ryo = ry + hw
        val cr = cos(rot)
        val sr = sin(rot)
        var ix0 = cx + rxi * cr
        var iy0 = cy + rxi * sr
        var ox0 = cx + rxo * cr
        var oy0 = cy + rxo * sr
        for (i in 1..segments) {
            val a = i * TAU / segments
            val ca = cos(a)
            val sa = sin(a)
            val ix1 = cx + (ca * rxi) * cr - (sa * ryi) * sr
            val iy1 = cy + (ca * rxi) * sr + (sa * ryi) * cr
            val ox1 = cx + (ca * rxo) * cr - (sa * ryo) * sr
            val oy1 = cy + (ca * rxo) * sr + (sa * ryo) * cr
            quad(ix0, iy0, ox0, oy0, ox1, oy1, ix1, iy1, color)
            ix0 = ix1
            iy0 = iy1
            ox0 = ox1
            oy0 = oy1
        }
    }

    /** Smooth two-stop radial glow fan (matches Canvas2D createRadialGradient stops 0 -> 0.45 -> 1.0). */
    fun glow(cx: Float, cy: Float, r: Float, rgb: Int, alpha: Float, scaleY: Float = 1f, segments: Int = 32) {
        if (r <= 0.5f || alpha <= 0.002f) return
        val c0 = argb(rgb, alpha)
        val cMid = argb(rgb, alpha * 0.40f)
        val cOut = argb(rgb, 0f)
        val rMid = r * 0.45f
        val ryMid = rMid * scaleY
        val ryOut = r * scaleY

        var mx0 = cx + rMid
        var my0 = cy
        var ox0 = cx + r
        var oy0 = cy
        for (i in 1..segments) {
            val a = i * TAU / segments
            val ca = cos(a)
            val sa = sin(a)
            val mx1 = cx + ca * rMid
            val my1 = cy + sa * ryMid
            val ox1 = cx + ca * r
            val oy1 = cy + sa * ryOut
            tri(cx, cy, c0, mx0, my0, cMid, mx1, my1, cMid)
            quad(mx0, my0, cMid, ox0, oy0, cOut, ox1, oy1, cOut, mx1, my1, cMid)
            mx0 = mx1
            my0 = my1
            ox0 = ox1
            oy0 = oy1
        }
    }

    /** Concave 4-point diamond sparkle (BDSP / SV / Mega glint). */
    fun sparkle(cx: Float, cy: Float, r: Float, rgb: Int, alpha: Float, rot: Float = 0f) {
        if (r <= 0.5f || alpha <= 0.005f) return
        val col = argb(rgb, alpha)
        val k = r * 0.21f
        val cr = cos(rot)
        val sr = sin(rot)
        fun tx(x: Float, y: Float) = cx + x * cr - y * sr
        fun ty(x: Float, y: Float) = cy + x * sr + y * cr

        val xTop = tx(0f, -r); val yTop = ty(0f, -r)
        val xRight = tx(r, 0f); val yRight = ty(r, 0f)
        val xBot = tx(0f, r); val yBot = ty(0f, r)
        val xLeft = tx(-r, 0f); val yLeft = ty(-r, 0f)

        val xTR = tx(k, -k); val yTR = ty(k, -k)
        val xBR = tx(k, k); val yBR = ty(k, k)
        val xBL = tx(-k, k); val yBL = ty(-k, k)
        val xTL = tx(-k, -k); val yTL = ty(-k, -k)

        // Core diamond + 4 sleek concave arms
        quad(xTL, yTL, xTR, yTR, xBR, yBR, xBL, yBL, col)
        tri(xTop, yTop, xTR, yTR, xTL, yTL, col)
        tri(xRight, yRight, xBR, yBR, xTR, yTR, col)
        tri(xBot, yBot, xBL, yBL, xBR, yBR, col)
        tri(xLeft, yLeft, xTL, yTL, xBL, yBL, col)
    }

    /** Crisp vector Poké Ball emblem (banner & decorative icon). */
    fun pokeballEmblem(cx: Float, cy: Float, r: Float, rot: Float, rgb: Int, alpha: Float) {
        if (r <= 1f || alpha <= 0.005f) return
        val col = argb(rgb, alpha)
        val innerR = r * 0.42f
        val segs = 18
        // Upper arc (PI + 0.14 .. TAU - 0.14)
        arcRing(cx, cy, innerR, r, PI.toFloat() + 0.14f + rot, TAU - 0.14f + rot, segs, col)
        // Lower arc (0.14 .. PI - 0.14)
        arcRing(cx, cy, innerR, r, 0.14f + rot, PI.toFloat() - 0.14f + rot, segs, col)
        // Center button
        ellipseFill(cx, cy, r * 0.25f, r * 0.25f, col, 16)
    }

    private fun arcRing(
        cx: Float, cy: Float, rIn: Float, rOut: Float,
        aStart: Float, aEnd: Float, segs: Int, color: Int,
    ) {
        var c0 = cos(aStart)
        var s0 = sin(aStart)
        for (i in 1..segs) {
            val a = mix(aStart, aEnd, i.toFloat() / segs)
            val c1 = cos(a)
            val s1 = sin(a)
            quad(
                cx + c0 * rIn, cy + s0 * rIn,
                cx + c0 * rOut, cy + s0 * rOut,
                cx + c1 * rOut, cy + s1 * rOut,
                cx + c1 * rIn, cy + s1 * rIn,
                color,
            )
            c0 = c1
            s0 = s1
        }
    }

    /** Faceted 6-point crystal shard with bright specular facets & crisp internal ridge. */
    fun crystalShard(
        cx: Float, cy: Float, r: Float, rot: Float,
        mainRgb: Int, mainAlpha: Float,
        lightRgb: Int, lightAlpha: Float,
        edgeRgb: Int, alpha: Float,
    ) {
        if (r <= 0.5f || alpha <= 0.005f) return
        val cr = cos(rot)
        val sr = sin(rot)
        fun px(lx: Float, ly: Float) = cx + lx * cr - ly * sr
        fun py(lx: Float, ly: Float) = cy + lx * sr + ly * cr

        val p0x = px(0f, -r); val p0y = py(0f, -r)
        val p1x = px(r * 0.62f, -r * 0.22f); val p1y = py(r * 0.62f, -r * 0.22f)
        val p2x = px(r * 0.44f, r * 0.56f); val p2y = py(r * 0.44f, r * 0.56f)
        val p3x = px(0f, r * 0.92f); val p3y = py(0f, r * 0.92f)
        val p4x = px(-r * 0.48f, r * 0.52f); val p4y = py(-r * 0.48f, r * 0.52f)
        val p5x = px(-r * 0.64f, -r * 0.20f); val p5y = py(-r * 0.64f, -r * 0.20f)
        val midx = px(0f, -r * 0.05f); val midy = py(0f, -r * 0.05f)

        val mainCol = argb(mainRgb, mainAlpha * alpha)
        val xs = floatArrayOf(p0x, p1x, p2x, p3x, p4x, p5x)
        val ys = floatArrayOf(p0y, p1y, p2y, p3y, p4y, p5y)
        polyFill(xs, ys, 6, mainCol)

        // Top-left bright facet
        tri(p0x, p0y, midx, midy, p5x, p5y, argb(lightRgb, lightAlpha * alpha))
        // Center-right prism facet
        tri(p0x, p0y, p1x, p1y, midx, midy, argb(0xFFFFFF, 0.41f * alpha))
        // Lower shadow facet
        quad(midx, midy, p2x, p2y, p3x, p3y, p4x, p4y, argb(0x0A1638, 0.22f * alpha))

        // Crisp outer edges & internal ridges
        val edgeCol = argb(edgeRgb, alpha)
        polyStroke(xs, ys, 6, max(1.1f, min(2.0f, r * 0.04f + 0.8f)), edgeCol, closed = true)
        line(p5x, p5y, midx, midy, 1.1f, edgeCol)
        line(midx, midy, p1x, p1y, 1.1f, edgeCol)
        line(p0x, p0y, midx, midy, 1.0f, argb(0xFFFFFF, 0.66f * alpha))
        line(midx, midy, p3x, p3y, 1.0f, argb(0xFFFFFF, 0.66f * alpha))
    }

    /** Iconic Mega Evolution Rainbow DNA Helix Emblem (XY/ORAS/Z-A). */
    fun megaEmblem(cx: Float, cy: Float, r: Float, t: Float, alpha: Float) {
        if (r <= 2f || alpha <= 0.005f) return
        additivePass {
            glow(cx, cy, r * 1.45f, 0xFF6FE8, 0.32f * alpha)
            glow(cx, cy, r * 1.15f, 0x58F2FF, 0.28f * alpha)
        }

        // Outer 36-segment rainbow ring
        val segs = 36
        val halfThick = r * 0.072f
        val rIn = max(1f, r - halfThick)
        val rOut = r + halfThick
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * TAU + t * 0.35f
            val a1 = ((i + 1.06f) / segs) * TAU + t * 0.35f
            val rgb = hslToRgb((i * 10f + t * 55f) % 360f, 0.96f, 0.68f)
            val col = argb(rgb, alpha)
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            quad(
                cx + c0 * rIn, cy + s0 * rIn,
                cx + c0 * rOut, cy + s0 * rOut,
                cx + c1 * rOut, cy + s1 * rOut,
                cx + c1 * rIn, cy + s1 * rIn,
                col,
            )
        }
        // Inner crisp white ring
        ellipseStroke(cx, cy, r * 0.84f, r * 0.84f, max(1.4f, r * 0.025f), argb(0xFFFFFF, 0.80f * alpha), 36)

        // Curved double-strand DNA helix inside ring
        val steps = 32
        val ax = FloatArray(steps + 1)
        val ay = FloatArray(steps + 1)
        val bx = FloatArray(steps + 1)
        val by = FloatArray(steps + 1)
        for (i in 0..steps) {
            val f = i.toFloat() / steps
            val y = cy + mix(-r * 0.68f, r * 0.68f, f)
            val phase = f * PI.toFloat() * 2.2f - t * 2.6f
            val amp = r * 0.36f * sin(f * PI.toFloat())
            val dx = sin(phase) * amp
            ax[i] = cx + dx
            ay[i] = y
            bx[i] = cx - dx
            by[i] = y
            if (i % 4 == 0 && i in 3 until steps - 2) {
                line(ax[i], ay[i], bx[i], by[i], max(1.3f, r * 0.03f), argb(0xFFFFFF, 0.65f * alpha))
            }
        }
        val strandW = max(2.4f, r * 0.095f)
        for (i in 0 until steps) {
            val f0 = i.toFloat() / steps
            val f1 = (i + 1f) / steps
            val colA0 = argb(grad3(0xFF5FD2, 0xFFE866, 0x50F5FF, f0), alpha)
            val colA1 = argb(grad3(0xFF5FD2, 0xFFE866, 0x50F5FF, f1), alpha)
            val colB0 = argb(grad3(0x50F5FF, 0x8AFF7A, 0xC07BFF, f0), alpha)
            val colB1 = argb(grad3(0x50F5FF, 0x8AFF7A, 0xC07BFF, f1), alpha)
            line(ax[i], ay[i], colA0, ax[i + 1], ay[i + 1], colA1, strandW)
            line(bx[i], by[i], colB0, bx[i + 1], by[i + 1], colB1, strandW)
        }
    }

    /** Classic Sword/Shield flat-bottomed glowing red-magenta Dynamax cloud. */
    fun dynamaxCloud(cx: Float, cy: Float, rx: Float, ry: Float, alpha: Float) {
        if (rx <= 1f || alpha <= 0.005f) return
        additivePass {
            glow(cx, cy, rx * 1.4f, 0xFF1F75, 0.45f * alpha, scaleY = 0.55f)
        }
        val topCol = argb(0xFF9EC9, alpha)
        val midCol = argb(0xFF2674, alpha)
        val botCol = argb(0x6B052C, alpha)
        // Layered volumetric cloud lobes
        ellipseFillVGrad(cx, cy, rx, ry * 0.72f, midCol, botCol, 28)
        ellipseFillVGrad(cx - rx * 0.48f, cy - ry * 0.14f, rx * 0.56f, ry * 0.66f, topCol, botCol, 24)
        ellipseFillVGrad(cx + rx * 0.46f, cy - ry * 0.12f, rx * 0.54f, ry * 0.62f, topCol, botCol, 24)
        ellipseFillVGrad(cx, cy - ry * 0.34f, rx * 0.52f, ry * 0.64f, topCol, midCol, 24)
        // Luminous hot-pink top rim highlight
        ellipseFill(cx, cy - ry * 0.25f, rx * 0.72f, ry * 0.28f, argb(0xFFD4EA, 0.54f * alpha), 24)
    }

    /** Alola faceted diamond Z-Crystal icon. */
    fun zCrystalIcon(cx: Float, cy: Float, r: Float, rot: Float, alpha: Float) {
        if (r <= 1f || alpha <= 0.005f) return
        val cr = cos(rot)
        val sr = sin(rot)
        fun px(lx: Float, ly: Float) = cx + lx * cr - ly * sr
        fun py(lx: Float, ly: Float) = cy + lx * sr + ly * cr

        val o0x = px(0f, -r); val o0y = py(0f, -r)
        val o1x = px(r * 0.72f, 0f); val o1y = py(r * 0.72f, 0f)
        val o2x = px(0f, r); val o2y = py(0f, r)
        val o3x = px(-r * 0.72f, 0f); val o3y = py(-r * 0.72f, 0f)

        val i0x = px(0f, -r * 0.56f); val i0y = py(0f, -r * 0.56f)
        val i1x = px(r * 0.40f, 0f); val i1y = py(r * 0.40f, 0f)
        val i2x = px(0f, r * 0.56f); val i2y = py(0f, r * 0.56f)
        val i3x = px(-r * 0.40f, 0f); val i3y = py(-r * 0.40f, 0f)

        quad(o0x, o0y, o1x, o1y, o2x, o2y, o3x, o3y, argb(0xFFB91F, alpha))
        quad(o0x, o0y, o1x, o1y, i1x, i1y, i0x, i0y, argb(0xFFE86B, alpha))
        quad(o0x, o0y, i0x, i0y, i3x, i3y, o3x, o3y, argb(0xFFF8B8, alpha))
        quad(i0x, i0y, i1x, i1y, i2x, i2y, i3x, i3y, argb(0xFFFFFF, 0.80f * alpha))

        val xs = floatArrayOf(o0x, o1x, o2x, o3x)
        val ys = floatArrayOf(o0y, o1y, o2y, o3y)
        polyStroke(xs, ys, 4, max(1.4f, r * 0.045f), argb(0xFFF7C2, alpha), closed = true)
    }

    /**
     * Perfectly centered, straight, upright bold geometric vector "VS" emblem.
     * Drawn with shadow, heavy dark stroke, and silky vertical white -> cream -> gold metallic gradient.
     */
    fun vectorVsGlyphs(cx: Float, cy: Float, scale: Float, alpha: Float) {
        if (scale <= 0.02f || alpha <= 0.005f) return

        // 1. Soft drop shadow
        drawVsGeometry(cx + 3f * scale, cy + 5f * scale, scale, 5.5f, argb(0x000000, 0.55f * alpha), null)
        // 2. Crisp dark outline
        drawVsGeometry(cx, cy, scale, 4.8f, argb(0x090D1A, alpha), null)
        // 3. Vertical white -> cream -> gold metallic fill
        drawVsGeometry(cx, cy, scale, 0f, 0, alpha)
    }

    private fun drawVsGeometry(
        cx: Float, cy: Float, s: Float, expand: Float,
        solidColor: Int, gradAlpha: Float?,
    ) {
        fun colAt(ly: Float): Int {
            if (gradAlpha == null) return solidColor
            val u = ((ly + 42f) / 84f).coerceIn(0f, 1f)
            val rgb = if (u < 0.55f) {
                lerpRgb(0xFFFFFF, 0xFFF6CC, u / 0.55f)
            } else {
                lerpRgb(0xFFF6CC, 0xFFD04D, (u - 0.55f) / 0.45f)
            }
            return argb(rgb, gradAlpha)
        }

        fun q(x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
            quad(
                cx + x0 * s, cy + y0 * s, colAt(y0),
                cx + x1 * s, cy + y1 * s, colAt(y1),
                cx + x2 * s, cy + y2 * s, colAt(y2),
                cx + x3 * s, cy + y3 * s, colAt(y3),
            )
        }

        fun box(x0: Float, y0: Float, x1: Float, y1: Float) {
            q(x0 - expand, y0 - expand, x1 + expand, y0 - expand, x1 + expand, y1 + expand, x0 - expand, y1 + expand)
        }

        // --- Letter 'V' (centered at x = -34, width 58, height 84, upright & symmetrical) ---
        val e = expand
        // Left arm
        q(-63f - e, -42f - e, -43f + e * 0.7f, -42f - e, -34f + e * 0.4f, 12f, -34f - e * 0.5f, 42f + e)
        // Right arm
        q(-25f - e * 0.7f, -42f - e, -5f + e, -42f - e, -34f + e * 0.5f, 42f + e, -34f - e * 0.4f, 12f)
        // Flat base cap on V tip so outline stays sharp
        q(-43f - e * 0.6f, 22f, -25f + e * 0.6f, 22f, -28f + e * 0.6f, 42f + e, -40f - e * 0.6f, 42f + e)

        // --- Letter 'S' (centered at x = +34, width 56, height 84, upright bold athletic style) ---
        // Top bar
        box(12f, -42f, 56f, -26f)
        // Upper-right tip cap
        box(45f, -38f, 61f, -24f)
        // Upper-left vertical stem
        box(7f, -36f, 24f, 3f)
        // Center horizontal bar
        box(13f, -8f, 55f, 8f)
        // Lower-right vertical stem
        box(44f, -3f, 61f, 36f)
        // Lower-left tip cap
        box(7f, 24f, 23f, 38f)
        // Bottom bar
        box(12f, 26f, 56f, 42f)
    }

    fun flush() {
        drawBatch(normalVerts, normalCols, additive = false)
        drawBatch(addVerts, addCols, additive = true)
    }

    private fun drawBatch(verts: FloatArrayList, cols: IntArrayList, additive: Boolean) {
        val count = cols.size
        if (count < 3) return

        RenderSystem.enableBlend()
        if (additive) {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE)
        } else {
            RenderSystem.defaultBlendFunc()
        }
        RenderSystem.disableDepthTest()
        RenderSystem.depthMask(false)
        RenderSystem.disableCull()
        RenderSystem.setShader(GameRenderer::getPositionColorShader)

        val buffer: BufferBuilder = Tesselator.getInstance().begin(
            VertexFormat.Mode.TRIANGLES,
            DefaultVertexFormat.POSITION_COLOR,
        )
        var vIdx = 0
        for (i in 0 until count) {
            val x = verts.data[vIdx++]
            val y = verts.data[vIdx++]
            buffer.addVertex(matrix, x, y, 0f).setColor(cols.data[i])
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow())

        RenderSystem.defaultBlendFunc()
        RenderSystem.depthMask(true)
        RenderSystem.enableDepthTest()
        RenderSystem.enableCull()
    }

    private fun scaleAlpha(argb: Int): Int {
        val a = (argb ushr 24) and 0xFF
        val scaled = ((a * masterAlpha) + 0.5f).toInt().coerceIn(0, 255)
        return (scaled shl 24) or (argb and 0x00FFFFFF)
    }

    private class FloatArrayList(initialCapacity: Int) {
        var data = FloatArray(initialCapacity)
        var size = 0
        fun add(a: Float, b: Float) {
            if (size + 2 > data.size) data = data.copyOf(data.size * 2)
            data[size++] = a
            data[size++] = b
        }
    }

    private class IntArrayList(initialCapacity: Int) {
        var data = IntArray(initialCapacity)
        var size = 0
        fun add(v: Int) {
            if (size + 1 > data.size) data = data.copyOf(data.size * 2)
            data[size++] = v
        }
    }

    companion object {
        const val W = 1200f
        const val H = 675f
        val TAU = (2.0 * PI).toFloat()

        inline fun draw(graphics: GuiGraphics, opacity: Float, block: CinematicCanvas.() -> Unit) {
            val a = opacity.coerceIn(0f, 1f)
            if (a <= 0.002f) return
            val w = graphics.guiWidth().toFloat()
            val h = graphics.guiHeight().toFloat()
            if (w <= 0f || h <= 0f) return
            graphics.flush()
            val canvas = CinematicCanvas(graphics.pose().last().pose(), w / W, h / H, a)
            canvas.block()
            canvas.flush()
        }

        fun clamp(v: Float, lo: Float = 0f, hi: Float = 1f): Float = v.coerceIn(lo, hi)
        fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t
        fun sm(a: Float, b: Float, v: Float): Float {
            val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
        fun out3(v: Float): Float {
            val inv = 1f - v.coerceIn(0f, 1f)
            return 1f - inv * inv * inv
        }
        fun outBack(v: Float): Float {
            val x = v.coerceIn(0f, 1f) - 1f
            return 1f + 2.70158f * x * x * x + 1.70158f * x * x
        }
        fun inOut3(v: Float): Float {
            val x = v.coerceIn(0f, 1f)
            return if (x < 0.5f) 4f * x * x * x else 1f - ((-2f * x + 2f).let { it * it * it }) * 0.5f
        }
        fun rnd(n: Float): Float {
            val x = sin(n * 127.1 + 311.7) * 43758.5453123
            return (x - floor(x)).toFloat()
        }
        fun argb(rgb: Int, alpha: Float): Int {
            val a = (alpha.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            return (a shl 24) or (rgb and 0x00FFFFFF)
        }
        fun lerpRgb(c0: Int, c1: Int, t: Float): Int {
            val u = t.coerceIn(0f, 1f)
            val r = (((c0 ushr 16) and 0xFF) + (((c1 ushr 16) and 0xFF) - ((c0 ushr 16) and 0xFF)) * u + 0.5f).toInt()
            val g = (((c0 ushr 8) and 0xFF) + (((c1 ushr 8) and 0xFF) - ((c0 ushr 8) and 0xFF)) * u + 0.5f).toInt()
            val b = ((c0 and 0xFF) + ((c1 and 0xFF) - (c0 and 0xFF)) * u + 0.5f).toInt()
            return (r shl 16) or (g shl 8) or b
        }
        fun lerpArgb(c0: Int, c1: Int, t: Float): Int {
            val u = t.coerceIn(0f, 1f)
            val a = (((c0 ushr 24) and 0xFF) + (((c1 ushr 24) and 0xFF) - ((c0 ushr 24) and 0xFF)) * u + 0.5f).toInt()
            return (a shl 24) or lerpRgb(c0, c1, u)
        }
        fun grad3(c0: Int, c1: Int, c2: Int, t: Float): Int {
            val u = t.coerceIn(0f, 1f)
            return if (u < 0.5f) lerpRgb(c0, c1, u * 2f) else lerpRgb(c1, c2, (u - 0.5f) * 2f)
        }
        fun hslToRgb(hDeg: Float, s: Float, l: Float): Int {
            val h = ((hDeg % 360f) + 360f) % 360f
            val c = (1f - abs(2f * l - 1f)) * s
            val x = c * (1f - abs((h / 60f) % 2f - 1f))
            val m = l - c * 0.5f
            val (r1, g1, b1) = when {
                h < 60f -> Triple(c, x, 0f)
                h < 120f -> Triple(x, c, 0f)
                h < 180f -> Triple(0f, c, x)
                h < 240f -> Triple(0f, x, c)
                h < 300f -> Triple(x, 0f, c)
                else -> Triple(c, 0f, x)
            }
            val r = ((r1 + m).coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            val g = ((g1 + m).coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            val b = ((b1 + m).coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            return (r shl 16) or (g shl 8) or b
        }
    }
}

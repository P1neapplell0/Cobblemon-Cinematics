package com.p1nero.cceib.client.render

import com.mojang.blaze3d.systems.RenderSystem
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.H
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.TAU
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.W
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.argb
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.clamp
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.hslToRgb
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.inOut3
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.mix
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.out3
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.outBack
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.rnd
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.sm
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Mainline Pokémon-inspired 7-scene cinematic renderer backed by a custom GLSL
 * backdrop shader (cinematic_backdrop.fsh) and high-precision GPU vector/glow overlays.
 */
object CinematicEffects {
    enum class Scene(
        val id: Int,
        val base: Int,
        val accent: Int,
        val secondary: Int,
        val hitSec: Float,
        val tailSec: Float,
        val durSec: Float,
    ) {
        VS(0, 0x0C2459, 0x28C6FF, 0xFF425B, 0.83f, 2.04f, 2.50f),
        WILD(1, 0x120B2E, 0x63FFD8, 0xA77DFF, 0.85f, 2.06f, 2.50f),
        BADGE(2, 0x122454, 0xFFD966, 0x5AA6FF, 0.69f, 4.53f, 5.20f),
        MEGA(3, 0x160A2E, 0xFF70E0, 0x52F0FF, 2.02f, 5.04f, 5.60f),
        DYNAMAX(4, 0x2C061C, 0xFF2E7E, 0xFF8EC2, 2.02f, 5.04f, 5.60f),
        Z_MOVE(5, 0x1A2452, 0xFFE24D, 0xFF8A1F, 2.02f, 5.04f, 5.60f),
        TERA(6, 0x0A2244, 0x7EFCFF, 0xC59BFF, 2.02f, 5.04f, 5.60f),
    }

    enum class BannerStyle(
        val accent: Int,
        val accent2: Int,
        val bgA: Int,
        val bgB: Int,
        val subCol: Int,
    ) {
        VS_LEFT(0x36D6FF, 0x0F6BFF, 0x071434, 0x0C265C, 0x7AE9FF),
        VS_RIGHT(0xFF4865, 0xFF9642, 0x300816, 0x541026, 0xFF9AB0),
        WILD(0x5EFFD5, 0xB285FF, 0x0A0C1E, 0x121634, 0x80FFE4),
        BADGE(0xFFD966, 0xFF9D3B, 0x0D193E, 0x1A2C62, 0xFFE68C),
        MEGA(0xFF70E0, 0x54F2FF, 0x120926, 0x221044, 0xFF9EEB),
        DYNAMAX(0xFF2674, 0xFF96C5, 0x1E0512, 0x400A26, 0xFF9EC9),
        Z_MOVE(0xFFE14D, 0xFF8A1F, 0x161430, 0x38240E, 0xFFEB85),
        TERA(0x80FFF8, 0xD59EFF, 0x0A1C3A, 0x1A305C, 0xB8FFFA),
    }

    /** Wraps scene rendering with crisp camera impact shake at the climax hit beat. */
    fun withImpactShake(
        graphics: GuiGraphics,
        scene: Scene,
        elapsed: Long,
        block: () -> Unit,
    ) {
        val t = elapsed / 1000f
        val bump = max(0f, 1f - abs(t - scene.hitSec) / 0.12f)
        graphics.pose().pushPose()
        try {
            if (bump > 0.001f) {
                val sx = graphics.guiWidth() / W
                val sy = graphics.guiHeight() / H
                val px = sin(t * 210f) * bump * 6f * sx
                val py = cos(t * 175f) * bump * 4f * sy
                graphics.pose().translate(px, py, 0f)
            }
            block()
        } finally {
            graphics.pose().popPose()
        }
    }

    /** Renders the shader-driven backdrop plus behind-model vector effects. */
    fun backdrop(
        graphics: GuiGraphics,
        scene: Scene,
        elapsed: Long,
        opacity: Float,
        gigantamax: Boolean = false,
    ) {
        if (opacity <= 0.002f) return
        val t = elapsed / 1000f
        val renderedByShader = CinematicShaders.renderBackdrop(
            graphics = graphics,
            sceneId = scene.id,
            timeSec = t,
            opacity = opacity,
            extra = if (gigantamax) 1f else 0f,
        )
        if (!renderedByShader) {
            renderFallbackBackdrop(graphics, scene, opacity)
        }

        // Behind-model vector layers specific to each scene
        when (scene) {
            Scene.BADGE -> CinematicCanvas.draw(graphics, opacity) { badgeBackdrop(t) }
            Scene.MEGA -> CinematicCanvas.draw(graphics, opacity) { megaBackdrop(t) }
            Scene.Z_MOVE -> CinematicCanvas.draw(graphics, opacity) { zMoveBackdrop(t) }
            Scene.TERA -> CinematicCanvas.draw(graphics, opacity) { teraBackdrop(t) }
            else -> Unit
        }
    }

    /** Renders all foreground overlays ON TOP of the 3D Pokémon / Player / Badge models. */
    fun foreground(
        graphics: GuiGraphics,
        scene: Scene,
        elapsed: Long,
        opacity: Float,
        gigantamax: Boolean = false,
    ) {
        if (opacity <= 0.002f) return
        val t = elapsed / 1000f
        CinematicCanvas.draw(graphics, opacity) {
            when (scene) {
                Scene.VS -> trainerForeground(t)
                Scene.WILD -> wildForeground(t)
                Scene.BADGE -> badgeForeground(t)
                Scene.MEGA -> megaForeground(t)
                Scene.DYNAMAX -> dynamaxForeground(t, gigantamax)
                Scene.Z_MOVE -> zMoveForeground(t)
                Scene.TERA -> teraForeground(t)
            }
        }
    }

    /** Backwards-compatible alias kept for any caller referencing megaForeground directly. */
    fun megaForeground(graphics: GuiGraphics, elapsed: Long, opacity: Float) {
        foreground(graphics, Scene.MEGA, elapsed, opacity, false)
    }

    /**
     * Renders the centered straight VS emblem on top of the Trainer VS clash seam.
     * Kept as a dedicated entry point for BattleIntroController (or drawn inside foreground).
     */
    fun vsMark(graphics: GuiGraphics, elapsed: Long, opacity: Float) {
        if (opacity <= 0.002f) return
        val t = elapsed / 1000f
        CinematicCanvas.draw(graphics, opacity) {
            drawVsEmblem(t)
        }
    }

    /** Mainline Pokémon angled nameplate banner with scene-specific vector icon. */
    fun banner(
        graphics: GuiGraphics,
        style: BannerStyle,
        centerXNorm: Float,
        widthNorm: Float,
        title: Component,
        subtitle: Component?,
        opacity: Float,
        elapsed: Long,
        centerYNorm: Float = 0.871f,
        heightPx: Float = 72f,
        skewPx: Float = 24f,
    ) {
        if (opacity <= 0.02f) return
        val t = elapsed / 1000f
        val cx = centerXNorm * W
        val cy = centerYNorm * H
        val w = widthNorm * W
        val halfW = w * 0.5f
        val halfH = heightPx * 0.5f
        val wedgeW = 14f

        CinematicCanvas.draw(graphics, opacity) {
            // Soft drop shadow
            quad(
                cx - halfW + skewPx, cy - halfH + 6f,
                cx + halfW, cy - halfH + 6f,
                cx + halfW - skewPx, cy + halfH + 6f,
                cx - halfW, cy + halfH + 6f,
                argb(0x000000, 0.45f),
            )

            // Main body 3-stop horizontal gradient (bgA -> bgB -> bgA)
            val colA = argb(style.bgA, 0.93f)
            val colB = argb(style.bgB, 0.90f)
            val topMidX = cx + skewPx * 0.5f
            val botMidX = cx - skewPx * 0.5f
            quad(
                cx - halfW + skewPx, cy - halfH, colA,
                topMidX, cy - halfH, colB,
                botMidX, cy + halfH, colB,
                cx - halfW, cy + halfH, colA,
            )
            quad(
                topMidX, cy - halfH, colB,
                cx + halfW, cy - halfH, colA,
                cx + halfW - skewPx, cy + halfH, colA,
                botMidX, cy + halfH, colB,
            )

            // Left vibrant accent wedge
            quad(
                cx - halfW + skewPx, cy - halfH,
                cx - halfW + skewPx + wedgeW, cy - halfH,
                cx - halfW + wedgeW, cy + halfH,
                cx - halfW, cy + halfH,
                argb(style.accent, 0.98f),
            )

            // Right subtle accent tail
            quad(
                cx + halfW - 10f, cy - halfH,
                cx + halfW, cy - halfH,
                cx + halfW - skewPx, cy + halfH,
                cx + halfW - skewPx - 10f, cy + halfH,
                argb(style.accent2, 0.95f),
            )

            // Top luminous rim highlight (accent -> white -> accent2)
            val rimLeft = argb(style.accent, 0.96f)
            val rimMid = argb(0xFFFFFF, 1.0f)
            val rimRight = argb(style.accent2, 0.96f)
            line(cx - halfW + skewPx, cy - halfH, rimLeft, topMidX, cy - halfH, rimMid, 2.5f)
            line(topMidX, cy - halfH, rimMid, cx + halfW, cy - halfH, rimRight, 2.5f)
            // Bottom subtle accent rim
            line(cx - halfW, cy + halfH, cx + halfW - skewPx, cy + halfH, 1.6f, argb(style.accent, 0.55f))

            // Scene icon on the left side of the banner
            val ix = cx - halfW + skewPx + wedgeW + 26f
            drawBannerIcon(style, ix, cy, t)
        }

        // Draw crisp scaled Minecraft text cleanly on top of the banner & 3D models
        val font = Minecraft.getInstance().font
        val screenW = graphics.guiWidth()
        val screenH = graphics.guiHeight()
        val fit = min(screenW / W, screenH / H)
        val textCenterX = ((cx + 14f) / W * screenW).toInt()
        val maxTextW = ((w - skewPx * 2f - 76f) / W * screenW).toInt().coerceAtLeast(32)

        graphics.flush()
        graphics.pose().pushPose()
        RenderSystem.disableDepthTest()
        try {
            if (subtitle != null) {
                val subY = ((cy - halfH + 10f) / H * screenH).toInt()
                val titleY = ((cy - halfH + 30f) / H * screenH).toInt()
                ProceduralDraw.drawCenteredScaledString(
                    graphics, font, subtitle, textCenterX, subY,
                    argb(style.subCol, opacity), maxTextW, fit * 1.48f,
                )
                ProceduralDraw.drawCenteredScaledString(
                    graphics, font, title, textCenterX, titleY,
                    argb(0xFFFFFF, opacity), maxTextW, fit * 2.95f,
                )
            } else {
                val titleY = ((cy - 13f) / H * screenH).toInt()
                ProceduralDraw.drawCenteredScaledString(
                    graphics, font, title, textCenterX, titleY,
                    argb(0xFFFFFF, opacity), maxTextW, fit * 3.0f,
                )
            }
            graphics.flush()
        } finally {
            RenderSystem.enableDepthTest()
            graphics.pose().popPose()
        }
    }

    /** Backwards-compatible title overload delegating to banner(). */
    fun title(
        graphics: GuiGraphics,
        center: Float,
        width: Float,
        title: Component,
        subtitle: Component?,
        accent: Int,
        opacity: Float,
        top: Float = 0.785f,
    ) {
        val style = when (accent) {
            Scene.VS.accent -> BannerStyle.VS_LEFT
            Scene.VS.secondary -> BannerStyle.VS_RIGHT
            Scene.WILD.accent -> BannerStyle.WILD
            Scene.BADGE.accent -> BannerStyle.BADGE
            Scene.MEGA.accent -> BannerStyle.MEGA
            Scene.DYNAMAX.accent -> BannerStyle.DYNAMAX
            Scene.Z_MOVE.accent -> BannerStyle.Z_MOVE
            else -> BannerStyle.TERA
        }
        banner(
            graphics = graphics,
            style = style,
            centerXNorm = center,
            widthNorm = width,
            title = title,
            subtitle = subtitle,
            opacity = opacity,
            elapsed = 0L,
            centerYNorm = top + 0.056f,
        )
    }

    /** Climax white/tinted impact flash + Mainline Diagonal Light-Blade Exit Wipe. */
    fun transition(
        graphics: GuiGraphics,
        scene: Scene,
        elapsed: Long,
        duration: Long,
        hit: Long,
        tail: Long,
    ) {
        val t = elapsed / 1000f
        val hitSec = hit / 1000f
        val tailSec = tail / 1000f
        val durSec = duration / 1000f

        val flash = max(0f, 1f - abs(t - hitSec) / 0.085f)
        val sweep = sm(tailSec, durSec, t)
        if (flash <= 0.01f && sweep <= 0.005f) return

        CinematicCanvas.draw(graphics, 1f) {
            if (flash > 0.01f) {
                val flashRgb = when (scene) {
                    Scene.DYNAMAX -> 0xFFD2E8
                    Scene.Z_MOVE -> 0xFFF8C8
                    else -> 0xFFFFFF
                }
                val flashAlpha = when (scene) {
                    Scene.DYNAMAX -> flash * 0.36f
                    else -> flash * 0.42f
                }
                rect(0f, 0f, W, H, argb(flashRgb, flashAlpha))
            }

            if (sweep > 0.005f) {
                val xx = mix(-280f, W + 560f, inOut3(sweep))
                // Diagonal colored light blade
                quad(
                    xx - 130f, 0f,
                    xx, 0f,
                    xx - 340f, H,
                    xx - 470f, H,
                    argb(scene.accent, 0.80f),
                )
                // Crisp white leading edge blade
                quad(
                    xx - 45f, 0f,
                    xx - 12f, 0f,
                    xx - 352f, H,
                    xx - 385f, H,
                    argb(0xFFFFFF, 0.85f),
                )
                // Clean dark settle behind wipe
                val settleAlpha = sm(0.35f, 1f, sweep) * 0.88f
                if (settleAlpha > 0.005f) {
                    rect(0f, 0f, W, H, argb(0x060912, settleAlpha))
                }
            }
        }
    }

    /* ======================================================================
     * 01. TRAINER VS FOREGROUND (Clash Seam, Trim Bars & Straight VS Emblem)
     * ====================================================================== */
    private fun CinematicCanvas.trainerForeground(t: Float) {
        val exit = sm(Scene.VS.tailSec, Scene.VS.durSec, t)
        val impact = max(0f, 1f - abs(t - Scene.VS.hitSec) / 0.16f)
        val seamTopX = 716f
        val seamBotX = 472f

        // Center diagonal clash seam + crackling sparks
        val seamVis = sm(0.20f, 0.50f, t) * (1f - exit)
        if (seamVis > 0.01f) {
            quad(
                seamTopX - 8f, 0f,
                seamTopX + 18f, 0f,
                seamBotX + 18f, H,
                seamBotX - 8f, H,
                argb(0x090D1A, seamVis),
            )
            additivePass {
                line(seamTopX + 5f, 0f, seamBotX + 5f, H, 12f + impact * 16f, argb(0x80F4FF, 0.35f * seamVis))
            }
            line(seamTopX + 5f, 0f, seamBotX + 5f, H, 4f + impact * 8f, argb(0xFFFFFF, seamVis))

            val tick = floor(t * 24f)
            for (i in 0 until 16) {
                val fi = i.toFloat()
                val f = (rnd(fi * 9f) + t * 0.9f) % 1f
                val sx = mix(seamTopX + 5f, seamBotX + 5f, f) + (rnd(fi * 31f + tick) - 0.5f) * 44f
                val sy = f * H
                val rgb = if (i % 2 == 1) 0x80F4FF else 0xFFD27A
                sparkle(sx, sy, 6f + rnd(fi) * 10f + impact * 8f, rgb, 0.90f * seamVis)
            }
        }

        // Cinematic top/bottom stadium trim bars split along the diagonal seam
        val barH = 38f * (1f - exit)
        if (barH > 0.5f) {
            val barCol = argb(0x080C17, 1f)
            rect(0f, 0f, W, barH, barCol)
            rect(0f, H - barH, W, H, barCol)
            val topSplit = mix(seamTopX, seamBotX, barH / H)
            val botSplit = mix(seamTopX, seamBotX, (H - barH) / H)
            line(0f, barH, topSplit, barH, 2.5f, argb(0x38D2FF, 1f))
            line(topSplit, barH, W, barH, 2.5f, argb(0xFF4D6D, 1f))
            line(0f, H - barH, botSplit, H - barH, 2.5f, argb(0x38D2FF, 1f))
            line(botSplit, H - barH, W, H - barH, 2.5f, argb(0xFF4D6D, 1f))
        }
    }

    private fun CinematicCanvas.drawVsEmblem(t: Float) {
        val exit = sm(Scene.VS.tailSec, Scene.VS.durSec, t)
        val vsProg = sm(0.45f, 0.84f, t)
        if (vsProg <= 0.01f || exit >= 0.95f) return

        val impact = max(0f, 1f - abs(t - Scene.VS.hitSec) / 0.16f)
        val scale = outBack(vsProg) * (1f + impact * 0.14f) * (1f - exit * 0.4f)
        val alpha = sm(0.45f, 0.62f, t) * (1f - exit)
        val shakeX = if (impact > 0f) sin(t * 170f) * impact * 7f else 0f
        val cx = 596f + shakeX
        val cy = 336f

        // Impact horizontal flare & shockwave ring
        if (impact > 0.01f) {
            additivePass {
                glow(cx, cy, 290f * (1.2f - impact * 0.4f), 0xFFFFFF, impact * 0.65f * alpha, scaleY = 0.14f)
            }
            val ringR = (1f - impact) * 240f + 70f
            ellipseStroke(cx, cy, ringR, ringR, 5f * impact, argb(0xFFFFFF, impact * alpha), 44)
        }

        // Centered double-layered metallic badge shield (centroid exact (0,0), aligned with seam slope)
        fun shieldQuad(x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, col: Int) {
            quad(
                cx + x0 * scale, cy + y0 * scale,
                cx + x1 * scale, cy + y1 * scale,
                cx + x2 * scale, cy + y2 * scale,
                cx + x3 * scale, cy + y3 * scale,
                col,
            )
        }

        // Outer bright white border
        shieldQuad(-72f, -74f, 124f, -74f, 72f, 74f, -124f, 74f, argb(0xFFFFFF, alpha))
        // Inner dark metallic plate
        shieldQuad(-66f, -66f, 114f, -66f, 66f, 66f, -114f, 66f, argb(0x0B1020, alpha))
        // Left cobalt / right crimson split bevels centered cleanly on (24,-66) -> (-24,66)
        shieldQuad(-66f, -66f, 24f, -66f, -24f, 66f, -114f, 66f, argb(0x168DFF, 0.24f * alpha))
        shieldQuad(24f, -66f, 114f, -66f, 66f, 66f, -24f, 66f, argb(0xFF2C55, 0.24f * alpha))

        // Crisp, straight, upright, dead-centered metallic vector "VS"
        vectorVsGlyphs(cx, cy, scale, alpha)
    }

    /* ======================================================================
     * 02. WILD / LEGENDARY ENCOUNTER FOREGROUND
     * ====================================================================== */
    private fun CinematicCanvas.wildForeground(t: Float) {
        val exit = sm(Scene.WILD.tailSec, Scene.WILD.durSec, t)
        val vis = 1f - exit
        val flashPop = max(0f, 1f - abs(t - Scene.WILD.hitSec) / 0.18f)

        // Legendary Eye-Glint Horizontal Slash at silhouette reveal (t = 0.85s)
        if (flashPop > 0.01f) {
            val gy = 250f
            val halfH = 26f * flashPop
            additivePass {
                rectVGrad(0f, gy - halfH, W, gy, argb(0x72FFE0, 0f), argb(0xFFFFFF, flashPop * 0.95f))
                rectVGrad(0f, gy, W, gy + halfH, argb(0xFFFFFF, flashPop * 0.95f), argb(0x72FFE0, 0f))
                glow(600f, gy, 150f * flashPop, 0x80FFE4, 0.6f * flashPop, scaleY = 0.35f)
            }
            sparkle(600f, gy, 95f * flashPop, 0xFFFFFF, 0.95f * flashPop)
        }

        // Floating psychic stardust motes
        for (i in 0 until 42) {
            val fi = i.toFloat()
            val a = rnd(fi * 11f + 5f) * TAU
            val dist = (rnd(fi * 7f) * 460f + t * 90f) % 540f
            val px = 600f + cos(a) * dist
            val py = 325f + sin(a) * dist * 0.62f
            val rgb = if (i % 2 == 1) 0x80FFE4 else 0xD5B8FF
            sparkle(px, py, 3f + rnd(fi) * 5f, rgb, (1f - dist / 540f) * 0.70f * vis)
        }

        // Opening Classic Encounter Double-Flash (0.00s - 0.28s)
        if (t < 0.28f) {
            val f1 = max(0f, 1f - abs(t - 0.06f) / 0.06f)
            val f2 = max(0f, 1f - abs(t - 0.19f) / 0.06f)
            val fl = max(f1, f2)
            if (fl > 0.01f) {
                rect(0f, 0f, W, H, argb(0xEBFFFA, fl * 0.55f))
            }
        }

        // Cinematic Letterbox Bars snapping in
        val barH = 54f * out3(t / 0.35f) * vis
        if (barH > 0.5f) {
            rect(0f, 0f, W, barH, argb(0x05040D, 1f))
            rect(0f, H - barH, W, H, argb(0x05040D, 1f))
            line(0f, barH, W, barH, 1.5f, argb(0x6BFFDA, 0.35f))
            line(0f, H - barH, W, H - barH, 1.5f, argb(0x6BFFDA, 0.35f))
        }
    }

    /* ======================================================================
     * 03. BADGE GET! BACKDROP CREST & FOREGROUND GLINT
     * ====================================================================== */
    private fun CinematicCanvas.badgeBackdrop(t: Float) {
        val enter = out3(t / 0.55f)
        val exit = sm(Scene.BADGE.tailSec, Scene.BADGE.durSec, t)
        val vis = enter * (1f - exit)
        val ringScale = outBack(clamp((t - 0.08f) / 0.72f))
        val cx = 600f
        val cy = 311f

        if (ringScale > 0.02f && vis > 0.01f) {
            // Outer gilded ceremonial crest rings
            ellipseStroke(cx, cy, 194f * ringScale, 194f * ringScale, 2.6f, argb(0xFFE38A, 0.62f * vis), 56)
            ellipseStroke(cx, cy, 178f * ringScale, 178f * ringScale, 1.3f, argb(0xFFFFFF, 0.28f * vis), 56)
            ellipseStroke(cx, cy, 142f * ringScale, 142f * ringScale, 2.2f, argb(0xFFD466, 0.68f * vis), 48)

            // 24 rotating gold emblem ticks
            for (i in 0 until 24) {
                val a = (i / 24f) * TAU + t * 0.18f
                val major = i % 3 == 0
                val r0 = (if (major) 154f else 164f) * ringScale
                val r1 = 176f * ringScale
                val ca = cos(a); val sa = sin(a)
                line(
                    cx + ca * r0, cy + sa * r0,
                    cx + ca * r1, cy + sa * r1,
                    if (major) 3f else 1.5f,
                    if (major) argb(0xFFF4BD, vis) else argb(0xFFCF5C, 0.55f * vis),
                )
            }

            // 8-point counter-rotating compass star silhouette behind badge
            val starRot = -t * 0.12f
            for (i in 0 until 8) {
                val a = (i / 8f) * TAU + starRot
                val major = i % 2 == 0
                val len = (if (major) 225f else 165f) * ringScale
                val rMid = 110f * ringScale
                val rIn = 90f * ringScale
                val wHalf = 10f * ringScale
                val ca = cos(a); val sa = sin(a)
                // Pointing outward along angle (sa, -ca)
                fun px(lx: Float, ly: Float) = cx + lx * ca - ly * sa
                fun py(lx: Float, ly: Float) = cy + lx * sa + ly * ca
                val col = if (major) argb(0xFFE588, 0.34f * vis) else argb(0xFFFFFF, 0.20f * vis)
                quad(
                    px(0f, -len), py(0f, -len),
                    px(wHalf, -rMid), py(wHalf, -rMid),
                    px(0f, -rIn), py(0f, -rIn),
                    px(-wHalf, -rMid), py(-wHalf, -rMid),
                    col,
                )
            }
        }

        // 48 floating golden confetti petals & celebration sparkles
        for (i in 0 until 48) {
            val fi = i.toFloat()
            val seed = rnd(fi * 19f + 3f)
            val x = ((rnd(fi * 7f + 11f) * W) + sin(t * 1.4f + fi) * 35f + W) % W
            val y = ((rnd(fi * 13f + 2f) * H) - t * (38f + seed * 42f) + H * 10f) % H
            val alpha = (0.35f + sin(t * 4f + fi * 2f) * 0.25f) * vis
            if (i % 3 == 0) {
                sparkle(x, y, 5f + seed * 8f, if (i % 6 == 0) 0xFFFFFF else 0xFFE37A, alpha)
            } else {
                val rot = t * (1.2f + seed * 2f) + fi
                val sy = abs(cos(t * 3f + fi)).coerceAtLeast(0.15f)
                val hw = 5f
                val hh = 2.5f * sy
                val cr = cos(rot); val sr = sin(rot)
                val rgb = when (i % 4) {
                    0 -> 0xFFF7D6
                    1 -> 0xFFD052
                    else -> 0x7EC8FF
                }
                val col = argb(rgb, alpha * 0.85f)
                quad(
                    x + (-hw) * cr - (-hh) * sr, y + (-hw) * sr + (-hh) * cr,
                    x + (hw) * cr - (-hh) * sr, y + (hw) * sr + (-hh) * cr,
                    x + (hw) * cr - (hh) * sr, y + (hw) * sr + (hh) * cr,
                    x + (-hw) * cr - (hh) * sr, y + (-hw) * sr + (hh) * cr,
                    col,
                )
            }
        }
    }

    private fun CinematicCanvas.badgeForeground(t: Float) {
        val enter = out3(t / 0.55f)
        val exit = sm(Scene.BADGE.tailSec, Scene.BADGE.durSec, t)
        val vis = enter * (1f - exit)
        val cx = 600f
        val cy = 311f
        val clipR = 132f

        // Metallic 45° glint sweep across badge at 0.69s and reprise at 2.85s
        for (startT in floatArrayOf(Scene.BADGE.hitSec, 2.85f)) {
            val k = clamp((t - startT) / 0.68f)
            if (k > 0.001f && k < 0.999f) {
                val sweepAlpha = sin(k * PI.toFloat()) * 0.88f * vis
                val gx = mix(460f, 740f, k)
                // Render diagonal shine ribbon clipped cleanly to circle r = 132 around (600, 311)
                val slices = 22
                additivePass {
                    for (s in 0 until slices) {
                        val y0 = cy - clipR + (2f * clipR) * (s.toFloat() / slices)
                        val y1 = cy - clipR + (2f * clipR) * ((s + 1f) / slices)
                        val dy0 = y0 - cy
                        val dy1 = y1 - cy
                        val maxDx0 = sqrt(max(0f, clipR * clipR - dy0 * dy0))
                        val maxDx1 = sqrt(max(0f, clipR * clipR - dy1 * dy1))

                        val l0 = (gx - 18f - (dy0 + 150f) * (58f / 300f)).coerceIn(cx - maxDx0, cx + maxDx0)
                        val r0 = (gx + 16f - (dy0 + 150f) * (58f / 300f)).coerceIn(cx - maxDx0, cx + maxDx0)
                        val l1 = (gx - 18f - (dy1 + 150f) * (58f / 300f)).coerceIn(cx - maxDx1, cx + maxDx1)
                        val r1 = (gx + 16f - (dy1 + 150f) * (58f / 300f)).coerceIn(cx - maxDx1, cx + maxDx1)
                        if (r0 > l0 + 0.5f || r1 > l1 + 0.5f) {
                            quad(l0, y0, r0, y0, r1, y1, l1, y1, argb(0xFFFFFF, sweepAlpha * 0.72f))
                        }
                    }
                }
                if (k in 0.35f..0.78f) {
                    val sp = sin(((k - 0.35f) / 0.43f) * PI.toFloat())
                    sparkle(652f, 246f, 48f * sp, 0xFFFFFF, sp * vis)
                    sparkle(550f, 368f, 28f * sp, 0xFFE582, sp * 0.85f * vis)
                }
            }
        }
    }

    /* ======================================================================
     * 04. MEGA EVOLUTION BACKDROP & FOREGROUND
     * ====================================================================== */
    private fun CinematicCanvas.megaBackdrop(t: Float) {
        val exit = sm(Scene.MEGA.tailSec, Scene.MEGA.durSec, t)
        val vis = 1f - exit
        val postReveal = sm(2.00f, 2.32f, t)

        // Iconic Mega DNA Crest hovering grandly behind Mega Pokémon
        if (postReveal > 0.01f) {
            megaEmblem(600f, 316f, 178f + sin(t * 3f) * 5f, t, 0.38f * postReveal * vis)
        }

        // Back half of rainbow double-helix
        drawMegaHelix(t, front = false)

        // Phase 1: Key Stone prism resonance around Player's raised left hand (t < 1.8s)
        if (t < 1.8f) {
            val ksAlpha = sm(0.25f, 0.72f, t) * (1f - sm(1.45f, 1.80f, t)) * vis
            if (ksAlpha > 0.01f) {
                val kx = 548f
                val ky = 225f
                additivePass {
                    glow(kx, ky, 110f, 0xFF73EA, 0.55f * ksAlpha)
                    glow(kx, ky, 75f, 0x66F4FF, 0.50f * ksAlpha)
                }
                for (i in 0 until 3) {
                    val rp = (t * 1.4f + i / 3f) % 1f
                    val r = 15f + rp * 160f
                    val rgb = if (i % 2 == 1) 0x66F4FF else 0xFF7CE8
                    ellipseStroke(kx, ky, r, r, 2.5f * (1f - rp), argb(rgb, (1f - rp) * ksAlpha), 32)
                }
                sparkle(kx, ky, 42f * ksAlpha, 0xFFFFFF, 0.95f * ksAlpha)
            }
        }
    }

    private fun CinematicCanvas.megaForeground(t: Float) {
        val exit = sm(Scene.MEGA.tailSec, Scene.MEGA.durSec, t)
        val vis = 1f - exit
        val cocoonPhase = sm(1.35f, 1.98f, t) * (1f - sm(2.01f, 2.15f, t))
        val burst = clamp((t - Scene.MEGA.hitSec) / 0.85f)

        // Phase 2: Luminous Mega Cocoon implosion (1.35s -> 2.02s)
        if (cocoonPhase > 0.01f) {
            val implosion = sm(1.35f, 1.98f, t)
            val rX = mix(170f, 92f, implosion) + sin(t * 45f) * 4f
            val rY = rX * 1.32f
            additivePass {
                glow(600f, 340f, rY * 1.50f, 0xFF73EA, 0.50f * cocoonPhase * vis)
                glow(600f, 340f, rY * 1.15f, 0x5CF2FF, 0.55f * cocoonPhase * vis)
            }
            // 16 converging rainbow light streams
            val dist = mix(420f, 75f, implosion)
            for (i in 0 until 16) {
                val a = (i / 16f) * TAU + t * 1.6f
                val ca = cos(a); val sa = sin(a)
                val rgb = hslToRgb((i * 24f + t * 180f) % 360f, 0.98f, 0.72f)
                line(
                    600f + ca * (dist + 90f), 340f + sa * (dist + 90f) * 0.7f,
                    600f + ca * dist, 340f + sa * dist * 0.7f,
                    3.2f, argb(rgb, cocoonPhase * vis),
                )
            }
            // Translucent glowing cocoon shell + spinning Mega DNA emblem inside
            additivePass {
                glow(600f, 340f, rY, 0x68F2FF, 0.55f * cocoonPhase * vis, scaleY = 1f)
            }
            ellipseFill(600f, 340f, rX, rY, argb(0xFFD4FA, 0.72f * cocoonPhase * vis), 36)
            ellipseFill(588f, 318f, rX * 0.62f, rY * 0.58f, argb(0xFFFFFF, 0.78f * cocoonPhase * vis), 32)
            megaEmblem(600f, 340f, 56f, t * 2f, cocoonPhase * vis)
        }

        // Phase 3: Shattering Rainbow Prism Shards flying outward from cocoon burst
        if (burst > 0.001f && burst < 0.999f) {
            val fade = 1f - burst
            for (i in 0 until 22) {
                val fi = i.toFloat()
                val a = rnd(fi * 19f + 4f) * TAU
                val spd = 220f + rnd(fi * 7f) * 440f
                val dist = out3(burst) * spd
                val sx = 600f + cos(a) * dist
                val sy = 330f + sin(a) * dist * 0.68f
                val rgb = hslToRgb((i * 22f + 280f) % 360f, 0.95f, 0.68f)
                crystalShard(
                    sx, sy, (14f + rnd(fi) * 18f) * (0.5f + fade * 0.6f),
                    a + burst * 5f, rgb, 0.85f, 0xFFFFFF, 0.73f, 0xFFFFFF, fade * vis,
                )
            }
            ellipseStroke(
                600f, 330f,
                60f + out3(burst) * 460f, 40f + out3(burst) * 280f,
                5f * fade, argb(0xFFFFFF, fade * vis), 44,
            )
        }

        // Front half of rainbow double-helix sweeping across Pokémon
        drawMegaHelix(t, front = true)

        // 36 floating prismatic sparkles
        for (i in 0 until 36) {
            val fi = i.toFloat()
            val a = rnd(fi * 23f) * TAU + t * 0.2f
            val rad = 140f + ((rnd(fi * 13f) * 380f + t * 45f) % 390f)
            val sx = 600f + cos(a) * rad
            val sy = 330f + sin(a) * rad * 0.62f
            val rgb = hslToRgb((i * 31f + t * 60f) % 360f, 0.95f, 0.76f)
            sparkle(sx, sy, 4f + rnd(fi) * 6f, rgb, 0.72f * vis)
        }
    }

    private fun CinematicCanvas.drawMegaHelix(t: Float, front: Boolean) {
        val build = sm(0.05f, 0.45f, t)
        val calm = 1f - 0.55f * sm(Scene.MEGA.hitSec + 0.15f, Scene.MEGA.hitSec + 1.10f, t)
        val exit = 1f - sm(Scene.MEGA.tailSec, Scene.MEGA.durSec, t)
        val alpha = build * calm * exit
        if (alpha <= 0.01f) return

        val pinch = 1f - 0.36f * sm(0.8f, Scene.MEGA.hitSec, t) + 0.35f * out3((t - Scene.MEGA.hitSec) / 0.5f)
        val steps = 96
        for (strand in 0..1) {
            var hasPrev = false
            var px = 0f
            var py = 0f
            var pCol = 0
            val hueShift = strand * 180f + t * 90f
            for (i in 0..steps) {
                val f = i.toFloat() / steps
                val ang = f * TAU * 1.6f - t * 4.2f + strand * PI.toFloat()
                val isFront = cos(ang) > 0f
                if (isFront != front) {
                    hasPrev = false
                    continue
                }
                val r = (135f + sin(f * PI.toFloat()) * 125f) * pinch
                val x = 600f + sin(ang) * r
                val y = 525f - f * 435f + cos(ang) * 28f
                val rgb = hslToRgb((hueShift + f * 180f) % 360f, 0.95f, 0.68f)
                val col = argb(rgb, alpha)
                if (hasPrev) {
                    if (front) {
                        additivePass {
                            line(px, py, argb(rgb, 0.38f * alpha), x, y, argb(rgb, 0.38f * alpha), 14f)
                        }
                    }
                    line(px, py, pCol, x, y, col, if (front) 8f else 3.5f)
                    if (front) {
                        line(px, py, x, y, 2.2f, argb(0xFFFFFF, 0.80f * alpha))
                    }
                }
                if (front && i % 12 == 0) {
                    sparkle(x, y, 7f, 0xFFFFFF, 0.85f * alpha)
                }
                px = x
                py = y
                pCol = col
                hasPrev = true
            }
        }
    }

    /* ======================================================================
     * 05. DYNAMAX / GIGANTAMAX FOREGROUND (3 Orbiting Clouds, Lightning, Embers)
     * ====================================================================== */
    private fun CinematicCanvas.dynamaxForeground(t: Float, isGmax: Boolean) {
        val exit = sm(Scene.DYNAMAX.tailSec, Scene.DYNAMAX.durSec, t)
        val vis = 1f - exit
        val grow = out3((t - Scene.DYNAMAX.hitSec) / 0.65f)

        // Iconic 3 Floating SwSh Dynamax Clouds orbiting above Pokémon (depth-sorted!)
        val cloudVis = sm(1.85f, 2.35f, t) * vis
        if (cloudVis > 0.01f) {
            val orbitY = if (isGmax) 128f else 158f
            val orbitRX = if (isGmax) 175f else 138f
            data class CloudPose(val x: Float, val y: Float, val depth: Float)
            val clouds = List(3) { i ->
                val a = t * 1.35f + i * (TAU / 3f)
                CloudPose(600f + cos(a) * orbitRX, orbitY + sin(a) * 24f, sin(a))
            }.sortedBy { it.depth }
            for (cl in clouds) {
                val sc = 0.84f + cl.depth * 0.18f
                dynamaxCloud(cl.x, cl.y, 68f * sc, 24f * sc, cloudVis * (0.78f + cl.depth * 0.2f))
            }
        }

        // Crimson Storm Lightning Bolts crackling down the sides
        val boltCount = if (isGmax) 5 else 3
        val tick = floor(t * 10f)
        for (j in 0 until boltCount) {
            val fj = j.toFloat()
            val cycle = (t * 2.4f + fj * 0.73f) % 1f
            if (cycle > 0.35f) continue
            val bAlpha = (1f - cycle / 0.35f) * vis * (0.55f + grow * 0.40f)
            val sideX = if (j % 2 == 0) 180f + rnd(fj * 13f) * 220f else 800f + rnd(fj * 17f) * 220f
            val xs = FloatArray(6)
            val ys = FloatArray(6)
            xs[0] = sideX
            ys[0] = 50f
            var bx = sideX
            var by = 50f
            for (k in 1..5) {
                bx += (rnd(fj * 41f + k + tick) - 0.5f) * 95f
                by += 82f
                xs[k] = bx
                ys[k] = by
            }
            additivePass {
                polyline(xs, ys, 6, 13f, argb(0xFF2678, 0.45f * bAlpha))
            }
            polyline(xs, ys, 6, 7.5f, argb(0xFF2678, bAlpha))
            polyline(xs, ys, 6, 2.4f, argb(0xFFE6F2, bAlpha))
        }

        // 42 rising crimson power embers
        for (i in 0 until 42) {
            val fi = i.toFloat()
            val ex = 140f + rnd(fi * 17f) * 920f
            val ey = ((rnd(fi * 29f) * H) - t * (120f + rnd(fi) * 140f) + H * 10f) % H
            val sz = 2.5f + rnd(fi) * 4.5f
            val rgb = if (i % 3 == 0) 0xFFD6EA else 0xFF2E7E
            rect(ex, ey, ex + sz, ey + sz * 2.8f, argb(rgb, 0.70f * vis))
        }
    }

    /* ======================================================================
     * 06. Z-POWER BACKDROP (Z-Crystal & Blazing Z Stroke) & FOREGROUND ARCS
     * ====================================================================== */
    private fun CinematicCanvas.zMoveBackdrop(t: Float) {
        val exit = sm(Scene.Z_MOVE.tailSec, Scene.Z_MOVE.durSec, t)
        val vis = 1f - exit
        val traceP = out3(t / 1.40f)
        val post = sm(Scene.Z_MOVE.hitSec - 0.06f, Scene.Z_MOVE.hitSec + 0.20f, t)

        // Spinning Alolan Z-Crystal behind Player during charge phase (t < 2.08s)
        if (t < 2.08f) {
            val cVis = sm(0.10f, 0.50f, t) * (1f - sm(1.65f, 2.08f, t)) * vis
            if (cVis > 0.01f) {
                additivePass {
                    glow(600f, 290f, 210f, 0xFFE359, 0.55f * cVis)
                }
                zCrystalIcon(600f, 290f, 96f + sin(t * 7f) * 6f, sin(t * 2.5f) * 0.12f, 0.65f * cVis)
                for (i in 0 until 3) {
                    val rp = (t * 1.2f + i / 3f) % 1f
                    ellipseStroke(
                        600f, 310f, 50f + rp * 340f, 35f + rp * 230f,
                        3f * (1f - rp), argb(0xFFE466, (1f - rp) * cVis), 40,
                    )
                }
            }
        }

        // Dynamic Calligraphic Blazing "Z" Stroke (0..1.4s trace, explodes at 2.02s)
        val seg = traceP * 3f
        val fullSegs = min(3, floor(seg).toInt())
        val xs = FloatArray(4)
        val ys = FloatArray(4)
        var count = 0
        for (i in 0..fullSegs) {
            xs[count] = Z_X[i]
            ys[count] = Z_Y[i]
            count++
        }
        if (seg < 3f) {
            val frac = seg - fullSegs
            xs[count] = mix(Z_X[fullSegs], Z_X[fullSegs + 1], frac)
            ys[count] = mix(Z_Y[fullSegs], Z_Y[fullSegs + 1], frac)
            count++
        }
        if (count >= 2) {
            val zAlpha = (if (post > 0.1f) 0.62f else 0.94f) * vis
            val boosted = post > 0.1f
            additivePass {
                polyline(xs, ys, count, if (boosted) 48f else 30f, argb(0xFFAA00, 0.34f * zAlpha))
            }
            polyline(xs, ys, count, if (boosted) 34f else 22f, argb(0x4D1B00, 0.70f * zAlpha))
            polyline(xs, ys, count, if (boosted) 24f else 15f, argb(0xFF7700, zAlpha))
            polyline(xs, ys, count, if (boosted) 14f else 9f, argb(0xFFE852, zAlpha))
            polyline(xs, ys, count, if (boosted) 5f else 3.5f, argb(0xFFFFFF, zAlpha))
        }
    }

    private fun CinematicCanvas.zMoveForeground(t: Float) {
        val exit = sm(Scene.Z_MOVE.tailSec, Scene.Z_MOVE.durSec, t)
        val vis = 1f - exit
        val post = sm(Scene.Z_MOVE.hitSec - 0.06f, Scene.Z_MOVE.hitSec + 0.20f, t)
        val burst = clamp((t - Scene.Z_MOVE.hitSec) / 0.75f)

        // Foreground Crackling Electric-Gold & Cyan Thunder Arcs (after t = 2.02s)
        if (post > 0.01f) {
            val tick = floor(t * 16f)
            val arcAlpha = post * (0.45f + 0.55f * (1f - burst)) * vis
            for (j in 0 until 8) {
                val fj = j.toFloat()
                val a = rnd(fj * 17f + 101f) * TAU + t * 0.55f
                val dx = cos(a)
                val dy = sin(a)
                val xs = FloatArray(7)
                val ys = FloatArray(7)
                xs[0] = 600f + dx * 105f
                ys[0] = 345f + dy * 70f
                for (k in 1..6) {
                    val jx = (rnd(fj * 31f + k + tick) - 0.5f) * 68f
                    val jy = (rnd(fj * 23f + k + tick) - 0.5f) * 44f
                    xs[k] = 600f + dx * (105f + k * 56f) - dy * jx
                    ys[k] = 345f + dy * (70f + k * 28f) + dx * jy
                }
                val outerRgb = if (j % 3 == 0) 0x4CE8FF else 0xFF9900
                additivePass {
                    polyline(xs, ys, 7, 13f, argb(outerRgb, 0.42f * arcAlpha))
                }
                polyline(xs, ys, 7, 7.5f, argb(outerRgb, arcAlpha))
                polyline(xs, ys, 7, 2.6f, argb(0xFFFBE0, arcAlpha))
            }
            if (burst < 1f) {
                ellipseStroke(
                    600f, 330f,
                    50f + out3(burst) * 480f, 35f + out3(burst) * 310f,
                    6f * (1f - burst), argb(0xFFF5A8, (1f - burst) * vis), 44,
                )
            }
        }

        // 40 rising blazing golden & electric-cyan sparks
        for (i in 0 until 40) {
            val fi = i.toFloat()
            val sx = 120f + rnd(fi * 19f) * 960f
            val sy = ((rnd(fi * 11f) * H) - t * (140f + rnd(fi) * 160f) + H * 10f) % H
            val rgb = if (i % 4 == 0) 0x70F2FF else 0xFFE86B
            sparkle(sx, sy, 4f + rnd(fi) * 7f, rgb, 0.80f * vis)
        }
    }

    /* ======================================================================
     * 07. TERASTALLIZATION BACKDROP (Hex Seal, Prisms, Orb) & FOREGROUND SHATTER
     * ====================================================================== */
    private fun CinematicCanvas.teraBackdrop(t: Float) {
        val exit = sm(Scene.TERA.tailSec, Scene.TERA.durSec, t)
        val vis = 1f - exit
        val charge = out3(t / 1.45f)
        val encase = sm(1.42f, 1.98f, t) * (1f - sm(2.01f, 2.12f, t))
        val reveal = sm(1.98f, 2.34f, t)

        // Tera Starlight Hexagonal Crystal Seal Floor at (600, 492), scaleY = 0.22
        val sealR = 195f + reveal * 38f
        val sealRY = sealR * 0.22f
        ellipseFill(600f, 492f, sealR, sealRY, argb(0x04122B, 0.60f * vis), 36)
        for (k in 0..1) {
            val xs = FloatArray(6)
            val ys = FloatArray(6)
            for (i in 0 until 6) {
                val a = (i / 6f) * TAU + t * (if (k == 0) 0.30f else -0.25f) + k * (PI.toFloat() / 6f)
                xs[i] = 600f + cos(a) * sealR
                ys[i] = 492f + sin(a) * sealRY
            }
            polyStroke(xs, ys, 6, 2.6f, argb(if (k == 0) 0x9EFFF8 else 0xDDB5FF, 0.88f * vis), closed = true)
        }
        ellipseStroke(600f, 492f, sealR * 1.15f, sealRY * 1.15f, 1.6f, argb(0xFFFFFF, 0.40f * vis), 40)

        // 16 Orbiting Floating Crystal Prisms
        for (i in 0 until 16) {
            val fi = i.toFloat()
            val a = (fi / 16f) * TAU + t * 0.36f
            val baseR = mix(340f, 235f, charge) - encase * 120f + reveal * 55f
            val px = 600f + cos(a) * (baseR + sin(fi * 2f) * 24f)
            val py = 318f + sin(a) * baseR * 0.56f
            val mainRgb = when (i % 3) {
                0 -> 0x7EFCFF
                1 -> 0xCAA6FF
                else -> 0xFFB8EC
            }
            crystalShard(
                px, py, 14f + rnd(fi) * 18f, a + t * 0.8f,
                mainRgb, 0.72f, 0xFFFFFF, 0.75f, 0xFFFFFF, 0.85f * vis,
            )
        }

        // Phase 1: Tera Orb Charge around Player's hand (t < 1.8s)
        if (t < 1.8f) {
            val oA = sm(0.20f, 0.65f, t) * (1f - sm(1.45f, 1.80f, t)) * vis
            if (oA > 0.01f) {
                additivePass {
                    glow(548f, 224f, 95f, 0x96FFF9, 0.60f * oA)
                }
                crystalShard(548f, 224f, 28f, t * 1.4f, 0x8EFFF6, 0.80f, 0xFFFFFF, 0.90f, 0xFFFFFF, oA)
                sparkle(548f, 224f, 48f * oA, 0xFFFFFF, 0.95f * oA)
            }
        }
    }

    private fun CinematicCanvas.teraForeground(t: Float) {
        val exit = sm(Scene.TERA.tailSec, Scene.TERA.durSec, t)
        val vis = 1f - exit
        val encase = sm(1.42f, 1.98f, t) * (1f - sm(2.01f, 2.12f, t))
        val shatter = clamp((t - Scene.TERA.hitSec) / 0.95f)

        // Phase 2: Faceted Diamond Crystal Shell encasing center right before shatter (1.42s -> 2.02s)
        if (encase > 0.01f) {
            val r = mix(175f, 138f, sm(1.42f, 1.98f, t))
            additivePass {
                glow(600f, 340f, r * 1.65f, 0xA8FFFB, 0.62f * encase * vis)
            }
            crystalShard(
                600f, 340f, r, sin(t * 20f) * 0.03f,
                0xB4FCFF, 0.62f, 0xFFFFFF, 0.85f, 0xFFFFFF, encase * 0.95f * vis,
            )
            // Glowing white fracture lines right before shattering
            val crack = sm(1.75f, 1.99f, t)
            if (crack > 0.01f) {
                for (i in 0 until 6) {
                    val a = (i / 6f) * TAU + 0.3f
                    line(
                        600f, 340f,
                        600f + cos(a) * r * 0.95f * crack,
                        340f + sin(a) * r * 0.95f * crack,
                        3.5f, argb(0xFFFFFF, encase * vis),
                    )
                }
            }
        }

        // Phase 3: 24 Prismatic Crystal Shards exploding outward on Tera Shatter (2.02s -> 2.97s)
        if (shatter > 0.001f && shatter < 0.999f) {
            val fade = 1f - shatter
            for (i in 0 until 24) {
                val fi = i.toFloat()
                val a = (fi / 24f) * TAU + (rnd(fi * 11f) - 0.5f) * 0.25f
                val dist = out3(shatter) * (240f + rnd(fi * 19f) * 390f)
                val sx = 600f + cos(a) * dist
                val sy = 335f + sin(a) * dist * 0.65f
                val mainRgb = when (i % 3) {
                    0 -> 0x8CFFF8
                    1 -> 0xD4B0FF
                    else -> 0xFFC2F0
                }
                crystalShard(
                    sx, sy, (16f + rnd(fi) * 24f) * (0.45f + fade * 0.65f), a + shatter * 6f,
                    mainRgb, 0.80f, 0xFFFFFF, 0.87f, 0xFFFFFF, fade * vis,
                )
            }
            additivePass {
                glow(600f, 330f, 240f * fade, 0xB8FFFA, 0.55f * fade * vis)
            }
            sparkle(600f, 330f, 210f * fade, 0xFFFFFF, fade * 0.90f * vis)
        }

        // 44 delicate diamond glitter sparkles across the crystal field
        for (i in 0 until 44) {
            val fi = i.toFloat()
            val sx = 80f + rnd(fi * 31f + 7f) * 1040f
            val sy = 60f + rnd(fi * 13f + 3f) * 520f
            val tw = max(0f, sin(t * (2.6f + rnd(fi) * 3f) + fi * 1.9f)).pow(3)
            if (tw > 0.02f) {
                val rgb = when (i % 3) {
                    0 -> 0xFFFFFF
                    1 -> 0x9EFFFA
                    else -> 0xF2C4FF
                }
                sparkle(sx, sy, 6f + rnd(fi) * 12f, rgb, tw * 0.95f * vis)
            }
        }
    }

    /* ======================================================================
     * BANNER ICONS & FALLBACK BACKDROP
     * ====================================================================== */
    private fun CinematicCanvas.drawBannerIcon(style: BannerStyle, ix: Float, iy: Float, t: Float) {
        when (style) {
            BannerStyle.VS_LEFT -> pokeballEmblem(ix, iy, 13f, 0f, 0x5CE6FF, 0.92f)
            BannerStyle.VS_RIGHT -> pokeballEmblem(ix, iy, 13f, 0f, 0xFF8095, 0.92f)
            BannerStyle.WILD -> {
                quad(ix, iy - 16f, ix + 16f, iy, ix, iy + 16f, ix - 16f, iy, argb(0x5EFFD5, 1f))
                // Crisp vector "!" inside diamond
                rect(ix - 2.3f, iy - 9.5f, ix + 2.3f, iy + 2.0f, argb(0x07131D, 1f))
                rect(ix - 2.3f, iy + 5.0f, ix + 2.3f, iy + 9.2f, argb(0x07131D, 1f))
            }
            BannerStyle.BADGE -> sparkle(ix, iy, 16f, 0xFFE582, 1f)
            BannerStyle.MEGA -> megaEmblem(ix, iy, 16f, t, 1f)
            BannerStyle.DYNAMAX -> dynamaxCloud(ix, iy + 2f, 16f, 7f, 1f)
            BannerStyle.Z_MOVE -> zCrystalIcon(ix, iy, 16f, 0f, 1f)
            BannerStyle.TERA -> crystalShard(ix, iy, 16f, 0f, 0x88FFF9, 1f, 0xFFFFFF, 0.9f, 0xFFFFFF, 1f)
        }
    }

    private fun renderFallbackBackdrop(graphics: GuiGraphics, scene: Scene, opacity: Float) {
        CinematicCanvas.draw(graphics, opacity) {
            if (scene == Scene.VS) {
                quad(0f, 0f, 716f, 0f, 472f, H, 0f, H, argb(0x0F5BE0, 0.96f))
                quad(716f, 0f, W, 0f, W, H, 472f, H, argb(0xE6173D, 0.96f))
            } else {
                rectVGrad(0f, 0f, W, H, argb(scene.base, 0.98f), argb(0x060812, 0.98f))
                additivePass {
                    glow(600f, 320f, 460f, scene.accent, 0.28f)
                }
            }
        }
    }

    private val Z_X = floatArrayOf(405f, 808f, 442f, 818f)
    private val Z_Y = floatArrayOf(148f, 148f, 466f, 466f)
}

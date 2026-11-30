package com.p1nero.cceib.client.halloffame

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity
import com.cobblemon.mod.common.pokemon.Gender
import com.cobblemon.mod.common.pokemon.Pokemon
import com.mojang.blaze3d.systems.RenderSystem
import com.p1nero.cceib.client.render.CinematicCanvas
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.H
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.TAU
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.W
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.argb
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.clamp
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.inOut3
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.mix
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.out3
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.outBack
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.rnd
import com.p1nero.cceib.client.render.CinematicCanvas.Companion.sm
import com.p1nero.cceib.client.render.CinematicShaders
import com.p1nero.cceib.client.render.CinematicTrainerRenderer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.network.chat.Component
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Mainline Pokémon-inspired 3-Act Hall of Fame ("登入名人堂") GPU renderer.
 * Uses SceneId=7 in cinematic_backdrop.fsh plus CinematicCanvas vector/glow layers
 * and authentic 3D Cobblemon Pokémon & player entity rendering.
 */
object HallOfFameRenderer {
    const val SCENE_ID = 7
    const val OPEN_DUR_MS = 2_600L
    const val SLOT_DUR_MS = 2_400L
    const val FINALE_DUR_MS = 5_000L
    const val TAIL_DUR_MS = 720L

    private const val OPEN_DUR = OPEN_DUR_MS / 1000f
    private const val SLOT_DUR = SLOT_DUR_MS / 1000f
    private const val FINALE_DUR = FINALE_DUR_MS / 1000f
    private const val TAIL_DUR = TAIL_DUR_MS / 1000f
    private const val MODEL_Z = 220f
    private const val MODEL_DEPTH_SCALE = 0.06f

    data class MemberEntry(
        val pokemon: Pokemon,
        val entity: PokemonEntity,
        val displayName: Component,
        val speciesLabel: String,
        val level: Int,
        val gender: Gender,
        val primaryTypeName: Component,
        val primaryTypeRgb: Int,
        val secondaryTypeName: Component?,
        val secondaryTypeRgb: Int?,
        val trainerName: String,
        var soloCryStarted: Boolean = false,
        var finaleCryStarted: Boolean = false,
    )

    data class RenderState(
        val members: List<MemberEntry>,
        val trainerName: Component,
        val title: Component,
        val subtitle: Component,
        val dateText: String,
        val player: AbstractClientPlayer?,
    ) {
        val count: Int get() = members.size
        val finaleStartMs: Long get() = OPEN_DUR_MS + count * SLOT_DUR_MS
        val totalDurationMs: Long get() = finaleStartMs + FINALE_DUR_MS
    }

    private enum class PipStatus { DONE, ACTIVE, PENDING }

    private data class FinaleSlot(
        val x: Float,
        val y: Float,
        val scale: Float,
        val yawDeg: Float,
        val layer: Int,
    )

    private data class FinaleFormation(
        val playerX: Float,
        val playerY: Float,
        val playerScale: Float,
        val playerYawDeg: Float,
        val slots: List<FinaleSlot>,
    )

    fun render(graphics: GuiGraphics, state: RenderState, elapsedMs: Long) {
        if (state.members.isEmpty()) return
        val t = elapsedMs / 1000f
        val finaleStartSec = state.finaleStartMs / 1000f

        graphics.pose().pushPose()
        try {
            graphics.pose().translate(0f, 0f, 750f)
            when {
                elapsedMs < OPEN_DUR_MS -> renderActOpening(graphics, state, t)
                elapsedMs < state.finaleStartMs -> {
                    val relMs = elapsedMs - OPEN_DUR_MS
                    val slotIdx = ((relMs / SLOT_DUR_MS).toInt()).coerceIn(0, state.count - 1)
                    val lt = (relMs - slotIdx * SLOT_DUR_MS) / 1000f
                    renderActSolo(graphics, state, t, slotIdx, lt)
                }
                else -> {
                    val ft = (t - finaleStartSec).coerceAtLeast(0f)
                    renderActFinale(graphics, state, t, ft)
                }
            }
        } finally {
            graphics.pose().popPose()
        }
    }

    /* ======================================================================
     * ACT 1 — HALL OF FAME SANCTUARY OPENING & POKÉ BALL PEDESTAL
     * ====================================================================== */
    private fun renderActOpening(graphics: GuiGraphics, state: RenderState, t: Float) {
        val enter = out3(t / 0.55f)
        val exitWipe = sm(OPEN_DUR - 0.30f, OPEN_DUR, t)
        val n = state.count

        renderSanctuaryBackdrop(graphics, t, 1f, extra = -1f)

        CinematicCanvas.draw(graphics, 1f) {
            // Embossed floor Poké Ball emblem (perspective flattened)
            drawPerspectiveFloorCrest(600f, 520f, 320f, 0.28f, t * 0.14f, 0xFFD978, 0.22f * enter)

            // Rotating Laurel & Sanctuary Seal behind title
            val crestScale = outBack(clamp((t - 0.18f) / 0.75f))
            if (crestScale > 0.01f) {
                additivePass {
                    glow(600f, 266f, 260f * crestScale, 0xFFD872, 0.34f)
                }
                pokeballEmblem(600f, 266f, 146f * crestScale, -t * 0.12f, 0xFFE596, 0.18f)
                drawLaurelWreath(600f, 270f, 186f * crestScale, 0xFFD872, 0.72f)
                ellipseStroke(600f, 266f, 166f * crestScale, 166f * crestScale, 2f, argb(0xFFE69E, 0.34f), 48)
            }

            // Title underline & central star
            val titleIn = out3((t - 0.28f) / 0.52f)
            if (titleIn > 0.01f) {
                val ty = mix(22f, 0f, titleIn)
                val lineW = 240f * titleIn
                line(600f - lineW, 284f + ty, 600f + lineW, 284f + ty, 2.2f, argb(0xFFE07D, titleIn))
                additivePass {
                    sparkle(600f, 284f + ty, 12f, 0xFFF9DB, 0.95f * titleIn)
                }
            }

            // Poké Ball Registration Pedestal (1~6 Balls activating sequentially)
            val daisY = 508f
            val daisIn = out3((t - 0.20f) / 0.45f)
            if (daisIn > 0.01f) {
                val barW = max(260f, n * 96f + 90f)
                val left = 600f - barW * 0.5f
                val right = 600f + barW * 0.5f
                val mid = 600f
                rectHGrad(left, daisY - 36f, mid, daisY + 36f, argb(0x0E1C42, 0f), argb(0x203876, 0.94f * daisIn))
                rectHGrad(mid, daisY - 36f, right, daisY + 36f, argb(0x203876, 0.94f * daisIn), argb(0x0E1C42, 0f))
                line(600f - barW * 0.44f, daisY - 36f, 600f + barW * 0.44f, daisY - 36f, 2f, argb(0xFFE28A, 0.55f * daisIn))
                line(600f - barW * 0.44f, daisY + 36f, 600f + barW * 0.44f, daisY + 36f, 1.5f, argb(0xFFE28A, 0.35f * daisIn))

                val spacing = if (n <= 1) 0f else min(98f, 490f / (n - 1))
                val startX = 600f - ((n - 1) * spacing) * 0.5f
                for (i in 0 until n) {
                    val bx = startX + i * spacing
                    val activateAt = 0.58f + i * 0.22f
                    val lit = t >= activateAt
                    val pop = if (lit) outBack(clamp((t - activateAt) / 0.28f)) else 0f

                    if (lit) {
                        val beamFade = clamp(1f - (t - activateAt) / 0.95f) * 0.52f + 0.16f
                        additivePass {
                            rectVGrad(
                                bx - 16f, 0f, bx + 16f, daisY,
                                argb(0x74DCFF, 0f),
                                argb(0xFFE076, beamFade * daisIn),
                            )
                        }
                        val ringP = clamp((t - activateAt) / 0.45f)
                        if (ringP < 1f) {
                            ellipseStroke(
                                bx, daisY,
                                20f + out3(ringP) * 44f,
                                10f + out3(ringP) * 18f,
                                3f * (1f - ringP),
                                argb(0xFFF5C2, (1f - ringP) * daisIn),
                                32,
                            )
                        }
                    }

                    ellipseStroke(bx, daisY + 14f, 28f, 9f, 1.6f, argb(if (lit) 0xFFE28A else 0x6F85B8, (if (lit) 0.6f else 0.28f) * daisIn), 28)
                    val pipR = if (lit) mix(17f, 21f, pop) else 16f
                    drawPokeballPip(bx, daisY - 2f, pipR, if (lit) PipStatus.ACTIVE else PipStatus.PENDING, t + i, daisIn)
                }
            }
        }

        // Act 1 Crisp Ceremonial Typography
        val titleIn = out3((t - 0.28f) / 0.52f)
        if (titleIn > 0.02f) {
            val ty = mix(22f, 0f, titleIn)
            drawTextCentered(
                graphics,
                Component.translatable("cinematic.cobblemoncinematics.hall_of_fame.sanctuary"),
                600f, 166f + ty, 1.35f, argb(0xFFE89E, titleIn),
            )
            drawTextCentered(
                graphics,
                Component.literal("HALL OF FAME"),
                600f, 214f + ty, 4.9f, argb(0xFFF3C4, titleIn),
            )
            drawTextCentered(
                graphics,
                state.title,
                600f, 304f + ty, 2.35f, argb(0xFFFFFF, titleIn),
            )
        }

        val daisIn = out3((t - 0.20f) / 0.45f)
        if (daisIn > 0.02f) {
            val regCount = min(n, max(0, floor((t - 0.58f) / 0.22f).toInt() + 1))
            drawTextCentered(
                graphics,
                Component.translatable("cinematic.cobblemoncinematics.hall_of_fame.recording", regCount, n),
                600f, 566f, 1.25f, argb(0xFFE7A6, daisIn),
            )
        }

        // Opening ivory-gold flash + outgoing gold wipe
        CinematicCanvas.draw(graphics, 1f) {
            val openFlash = clamp(1f - t / 0.45f)
            if (openFlash > 0.01f) {
                rect(0f, 0f, W, H, argb(0xFFF9E2, openFlash * 0.70f))
            }
            drawGoldWipe(exitWipe)
        }
    }

    /* ======================================================================
     * ACT 2 — INDIVIDUAL PARTY ROLL-CALL (1~6 Pokémon Solo Spotlight & Cry)
     * ====================================================================== */
    private fun renderActSolo(
        graphics: GuiGraphics,
        state: RenderState,
        t: Float,
        slotIdx: Int,
        lt: Float,
    ) {
        val member = state.members[slotIdx]
        val accent = brightenRgb(member.primaryTypeRgb)
        val enter = out3(lt / 0.42f)
        val wipeIn = clamp(lt / 0.22f)
        val wipeOut = sm(SLOT_DUR - 0.24f, SLOT_DUR, lt)

        val hueNorm = rgbToHue01(accent)
        renderSanctuaryBackdrop(graphics, t, 1f, extra = hueNorm)

        val px = 345f
        val py = 506f

        // Pass 2+3: Giant translucent background watermark portrait (Emerald/Platinum/BDSP homage).
        // Cobblemon entity render types use cutout (blending disabled), so RenderSystem.setShaderColor
        // alpha alone cannot fade them. Drawing the sanctuary backdrop shader again at (1 - watermarkAlpha)
        // directly over the watermark yields an exact, artifact-free soft translucent ghost on all models!
        val driftX = mix(235f, 170f, clamp(lt / SLOT_DUR))
        val watermarkStrength = 0.13f * enter * (1f - wipeOut * 0.75f)
        if (watermarkStrength > 0.01f) {
            renderPokemonAt(
                graphics = graphics,
                entity = member.entity,
                xNorm = driftX / W,
                yFootNorm = (py + 58f) / H,
                sizeFactor = 0.56f,
                yawRad = -0.32f,
                tintR = 0.86f,
                tintG = 0.94f,
                tintB = 1.12f,
                zOffset = MODEL_Z - 140f,
                depthScale = 0.04f,
                maxHeadroomNorm = 0.96f,
            )
            // Blend sanctuary backdrop back over the watermark for exact (watermarkStrength) visibility
            renderSanctuaryBackdrop(graphics, t, (1f - watermarkStrength).coerceIn(0.84f, 1f), extra = hueNorm)
        }

        // Behind-live-model diagonal frosted sash + circular dais
        CinematicCanvas.draw(graphics, 1f) {
            val sashShift = (1f - enter) * -120f
            quad(
                90f + sashShift, 0f,
                585f + sashShift, 0f,
                435f + sashShift, H,
                -60f + sashShift, H,
                argb(0xFFFFFF, 0.055f),
            )
            line(585f + sashShift, 0f, 435f + sashShift, H, 2.5f, argb(accent, 0.42f))
            line(597f + sashShift, 0f, 447f + sashShift, H, 1.2f, argb(0xFFE59C, 0.28f))

            // Vertical sanctuary spotlight cone
            additivePass {
                quad(
                    px - 105f, 0f, argb(0xFFF0B9, 0.02f),
                    px + 105f, 0f, argb(0xFFF0B9, 0.02f),
                    px + 205f, py + 15f, argb(accent, 0.28f * enter),
                    px - 205f, py + 15f, argb(accent, 0.28f * enter),
                )
                glow(px, py + 6f, 215f, accent, 0.42f * enter, scaleY = 0.30f)
                glow(px, py + 6f, 140f, 0xFFE89C, 0.48f * enter, scaleY = 0.30f)
            }
            drawPerspectiveFloorCrest(px, py + 6f, 148f, 0.30f, t * 0.45f, 0xFFE394, 0.42f * enter)
            ellipseStroke(px, py + 6f, 174f, 174f * 0.30f, 4.2f, argb(0xFFE594, enter), 48)
            ellipseStroke(px, py + 6f, 198f, 198f * 0.30f, 2.4f, argb(accent, 0.62f * enter), 48)

            // Emergence flash ring
            if (lt < 0.48f) {
                val pop = clamp(lt / 0.48f)
                additivePass {
                    glow(px, py - 140f, 250f * (1f - pop * 0.35f), 0xFFF8D6, (1f - pop) * 0.65f)
                }
                val rr = 40f + out3(pop) * 210f
                ellipseStroke(px, py - 120f, rr, rr, 4f * (1f - pop), argb(0xFFFFFF, 1f - pop), 40)
            }
        }

        // Live 3D Cobblemon Pokémon on the Hall of Fame Dais (full-screen unclipped, plays original cry!)
        val spring = outBack(clamp(lt / 0.44f)).coerceAtLeast(0.01f)
        val emergeWhite = clamp(1f - lt / 0.24f)
        renderPokemonAt(
            graphics = graphics,
            entity = member.entity,
            xNorm = px / W,
            yFootNorm = py / H,
            sizeFactor = 0.38f * spring,
            yawRad = 0.36f + sin(lt * 1.4f) * 0.05f,
            tintR = 1f + emergeWhite * 0.55f,
            tintG = 1f + emergeWhite * 0.55f,
            tintB = 1f + emergeWhite * 0.45f,
            maxHeadroomNorm = 0.64f,
        )

        // Ascending sparkles + Official Hall of Fame Registration Card geometry
        val cardIn = out3(clamp((lt - 0.10f) / 0.44f))
        val cardAlpha = cardIn * (1f - wipeOut * 0.85f)
        val cardSlide = (1f - cardIn) * 85f
        val cx = 612f + cardSlide
        val cy = 122f
        val cw = 516f
        val ch = 430f
        val cut = 26f

        CinematicCanvas.draw(graphics, 1f) {
            // Ascending golden & elemental sparkles around Pokémon
            additivePass {
                for (i in 0 until 16) {
                    val fi = i.toFloat()
                    val a = rnd(fi * 17f + slotIdx * 7f) * TAU
                    val rad = 75f + rnd(fi * 11f) * 145f
                    val sx = px + cos(a + lt * 0.5f) * rad
                    val rise = ((lt * (95f + rnd(fi * 13f) * 80f) + rnd(fi * 5f) * 360f) % 390f)
                    val sy = py - rise
                    val sa = sin(clamp(rise / 390f) * PI.toFloat())
                    sparkle(sx, sy, 6f + rnd(fi * 3f) * 7f, if (i % 2 == 0) 0xFFF0B3 else accent, sa * 0.85f * enter)
                }
            }

            if (cardAlpha > 0.01f) {
                val cardXs = floatArrayOf(cx + cut, cx + cw, cx + cw, cx + cw - cut, cx, cx)
                val cardYs = floatArrayOf(cy, cy, cy + ch - cut, cy + ch, cy + ch, cy + cut)
                // Soft drop shadow
                val shXs = FloatArray(6) { cardXs[it] + 6f }
                val shYs = FloatArray(6) { cardYs[it] + 8f }
                polyFill(shXs, shYs, 6, argb(0x000000, 0.42f * cardAlpha))
                // Chamfered royal sapphire glass card
                polyFill(cardXs, cardYs, 6, argb(0x0E1B42, 0.93f * cardAlpha))
                // Subtle diagonal gloss band inside card
                quad(
                    cx + cut, cy, argb(0x1C326E, 0.55f * cardAlpha),
                    cx + cw, cy, argb(0x142659, 0.25f * cardAlpha),
                    cx + cw, cy + 165f, argb(0x0B1536, 0f),
                    cx, cy + 165f, argb(0x0B1536, 0f),
                )
                // Top elemental type accent bar
                quad(
                    cx + cut, cy, cx + cw, cy,
                    cx + cw, cy + 7f, cx + cut - 6f, cy + 7f,
                    argb(accent, cardAlpha),
                )
                // Outer champagne-gold bevel frame
                polyStroke(cardXs, cardYs, 6, 2.4f, argb(0xFFE082, 0.85f * cardAlpha), closed = true)
                // Inner filigree outline
                val inXs = floatArrayOf(cx + cut + 6f, cx + cw - 10f, cx + cw - 10f, cx + cw - cut - 6f, cx + 10f, cx + 10f)
                val inYs = floatArrayOf(cy + 12f, cy + 12f, cy + ch - cut - 6f, cy + ch - 10f, cy + ch - 10f, cy + cut + 6f)
                polyStroke(inXs, inYs, 6, 1f, argb(0xFFE28A, 0.26f * cardAlpha), closed = true)

                // Party Poké Ball Registration Pips (top-right of card)
                for (i in 0 until state.count) {
                    val pipX = cx + cw - 34f - (state.count - 1 - i) * 28f
                    val st = when {
                        i < slotIdx -> PipStatus.DONE
                        i == slotIdx -> PipStatus.ACTIVE
                        else -> PipStatus.PENDING
                    }
                    drawPokeballPip(pipX, cy + 43f, 9.5f, st, t, cardAlpha)
                }

                line(cx + 30f, cy + 68f, cx + cw - 30f, cy + 68f, 1.2f, argb(0xFFE082, 0.34f * cardAlpha))

                // Elemental Type Pills (1 or 2)
                var pillX = cx + 34f
                val pillY = cy + 190f
                drawTypePill(pillX, pillY, 94f, 28f, member.primaryTypeRgb, cardAlpha)
                pillX += 106f
                if (member.secondaryTypeName != null && member.secondaryTypeRgb != null) {
                    drawTypePill(pillX, pillY, 94f, 28f, member.secondaryTypeRgb, cardAlpha)
                }

                // Gold star divider
                val divY = cy + 244f
                line(cx + 30f, divY, cx + cw - 30f, divY, 1.2f, argb(0xFFE082, 0.36f * cardAlpha))
                additivePass {
                    sparkle(cx + cw * 0.5f, divY, 9f, 0xFFE89E, 0.9f * cardAlpha)
                }

                // Bottom Champion Ribbon Seal Strip
                val sealY = cy + ch - 46f
                quad(
                    cx + 22f, sealY - 22f, cx + cw - 22f, sealY - 22f,
                    cx + cw - 30f, sealY + 22f, cx + 14f, sealY + 22f,
                    argb(0xFFD45C, 0.12f * cardAlpha),
                )
                line(cx + 22f, sealY - 22f, cx + cw - 22f, sealY - 22f, 1.2f, argb(0xFFDA6E, 0.45f * cardAlpha))
                drawChampionRibbon(cx + 56f, sealY - 2f, 16f, cardAlpha)
            }
        }

        // Official Hall of Fame Registration Card Typography
        if (cardAlpha > 0.03f) {
            drawTextLeft(
                graphics,
                Component.literal("HALL OF FAME  ·  NO. 0${slotIdx + 1} / 0${state.count}"),
                cx + 34f, cy + 38f, 1.15f, argb(0xFFE38A, cardAlpha),
            )
            // Pokémon Name + Species label
            drawTextLeft(
                graphics,
                member.displayName,
                cx + 34f, cy + 96f, 2.85f, argb(0xFFFFFF, cardAlpha), maxWidthVirtual = 325f,
            )
            drawTextLeft(
                graphics,
                Component.literal(member.speciesLabel.uppercase()),
                cx + 36f, cy + 150f, 1.2f, argb(accent, cardAlpha),
            )
            // Level & Gender on right
            drawTextRight(
                graphics,
                Component.literal("Lv.${member.level}"),
                cx + cw - 34f, cy + 104f, 2.0f, argb(0xFFE89C, cardAlpha),
            )
            when (member.gender) {
                Gender.MALE -> drawTextRight(graphics, Component.literal("♂"), cx + cw - 34f, cy + 146f, 1.65f, argb(0x5ED4FF, cardAlpha))
                Gender.FEMALE -> drawTextRight(graphics, Component.literal("♀"), cx + cw - 34f, cy + 146f, 1.65f, argb(0xFF7AB8, cardAlpha))
                else -> Unit
            }
            // Elemental Type Pill Labels
            drawTextCentered(graphics, member.primaryTypeName, cx + 34f + 47f, cy + 196f, 1.15f, argb(0xFFFFFF, cardAlpha))
            if (member.secondaryTypeName != null) {
                drawTextCentered(graphics, member.secondaryTypeName, cx + 140f + 47f, cy + 196f, 1.15f, argb(0xFFFFFF, cardAlpha))
            }
            // Dossier metadata rows
            val rows = listOf(
                Component.translatable("cinematic.cobblemoncinematics.hall_of_fame.ot") to Component.literal(member.trainerName),
                Component.translatable("cinematic.cobblemoncinematics.hall_of_fame.date") to Component.literal(state.dateText),
                Component.translatable("cinematic.cobblemoncinematics.hall_of_fame.certified") to Component.literal("LEAGUE CHAMPION PARTY"),
            )
            rows.forEachIndexed { idx, (label, value) ->
                val ry = cy + 270f + idx * 34f
                drawTextLeft(graphics, label, cx + 36f, ry, 1.12f, argb(0x9CB0D8, cardAlpha))
                drawTextRight(graphics, value, cx + cw - 36f, ry, 1.18f, argb(0xF6F8FF, cardAlpha))
            }
            // Champion Ribbon Text
            val sealY = cy + ch - 46f
            drawTextLeft(
                graphics,
                Component.translatable("cinematic.cobblemoncinematics.hall_of_fame.ribbon"),
                cx + 88f, sealY - 14f, 1.25f, argb(0xFFE89C, cardAlpha),
            )
            drawTextLeft(
                graphics,
                Component.literal("CHAMPION RIBBON AWARDED"),
                cx + 88f, sealY + 4f, 0.95f, argb(0xB8C7E8, cardAlpha),
            )
        }

        // Incoming & outgoing golden sheen wipes
        CinematicCanvas.draw(graphics, 1f) {
            if (wipeIn < 1f) drawGoldWipe(0.5f + wipeIn * 0.5f)
            if (wipeOut > 0f) drawGoldWipe(wipeOut * 0.5f)
        }
    }

    /* ======================================================================
     * ACT 3 — GRAND CHAMPION & FULL PARTY GROUP PORTRAIT (1~6 Dynamic)
     * ====================================================================== */
    private fun renderActFinale(
        graphics: GuiGraphics,
        state: RenderState,
        t: Float,
        ft: Float,
    ) {
        val enter = out3(ft / 0.55f)
        val exit = sm(FINALE_DUR - TAIL_DUR, FINALE_DUR, ft)
        val vis = 1f - exit
        val n = state.count
        val form = finaleFormation(n)

        renderSanctuaryBackdrop(graphics, t, 1f, extra = -2f)

        // Backstage Giant Laurel Crest & Curved Amphitheater Stage
        CinematicCanvas.draw(graphics, 1f) {
            additivePass {
                glow(600f, 296f, 340f, 0xFFE285, 0.30f * enter, scaleY = 0.68f)
            }
            pokeballEmblem(600f, 296f, 215f, t * 0.12f, 0xFFE89E, 0.17f * enter)
            drawLaurelWreath(600f, 302f, 268f, 0xFFD972, 0.52f * enter)

            // Grand Curved Amphitheater Platform
            additivePass {
                glow(600f, 524f, 560f, 0xFFE082, 0.32f * enter, scaleY = 0.22f)
            }
            ellipseFill(600f, 524f, 520f, 520f * 0.22f, argb(0x142A60, 0.76f * enter), 56)
            ellipseStroke(600f, 524f, 520f, 520f * 0.22f, 5.5f, argb(0xFFE28A, 0.82f * enter), 56)
            ellipseStroke(600f, 524f, 455f, 455f * 0.22f, 2.5f, argb(0x72DCFF, 0.42f * enter), 56)
            drawPerspectiveFloorCrest(600f, 524f, 340f, 0.22f, -t * 0.08f, 0xFFE69C, 0.22f * enter)

            // Soft ground shadow discs under every member and Champion
            for (i in 0 until n) {
                val sl = form.slots[i]
                ellipseFill(sl.x, sl.y + 4f, 52f * sl.scale, 13f * sl.scale, argb(0x040816, 0.55f * enter), 24)
            }
            ellipseFill(form.playerX, form.playerY + 4f, 56f, 14f, argb(0x040816, 0.62f * enter), 24)
        }

        fun drawSlotMember(idx: Int) {
            val member = state.members[idx]
            val sl = form.slots[idx]
            val delay = 0.06f + idx * 0.07f
            val sp = outBack(clamp((ft - delay) / 0.48f))
            if (sp <= 0.01f) return
            val layerZ = when (sl.layer) {
                0 -> MODEL_Z - 42f
                1 -> MODEL_Z - 14f
                else -> MODEL_Z + 42f
            }
            renderPokemonAt(
                graphics = graphics,
                entity = member.entity,
                xNorm = sl.x / W,
                yFootNorm = sl.y / H,
                sizeFactor = 0.34f * sl.scale * sp,
                yawRad = Math.toRadians(sl.yawDeg.toDouble()).toFloat() + sin(ft * 1.1f + idx) * 0.04f,
                zOffset = layerZ,
                maxHeadroomNorm = 0.46f,
            )
        }

        // Layer 0: Back-row Pokémon
        for (i in 0 until n) if (form.slots[i].layer == 0) drawSlotMember(i)
        // Layer 1: Mid / outer-wing Pokémon
        for (i in 0 until n) if (form.slots[i].layer == 1) drawSlotMember(i)

        // Champion Player (Foreground center with triumphant raised-arm pose & golden halo!)
        val player = state.player
        if (player != null) {
            val pSpring = outBack(clamp((ft - 0.04f) / 0.50f))
            if (pSpring > 0.01f) {
                CinematicCanvas.draw(graphics, 1f) {
                    additivePass {
                        glow(form.playerX, form.playerY - 165f, 195f, 0xFFE48C, 0.34f * enter)
                    }
                }
                renderChampionPlayerAt(
                    graphics = graphics,
                    player = player,
                    xNorm = form.playerX / W,
                    yFootNorm = form.playerY / H,
                    scaleFactor = form.playerScale * pSpring,
                    yawRad = Math.toRadians(form.playerYawDeg.toDouble()).toFloat() + sin(ft * 0.9f) * 0.04f,
                    timeSec = ft,
                )
            }
        }

        // Layer 2: Foreground flanking companion Pokémon
        for (i in 0 until n) if (form.slots[i].layer == 2) drawSlotMember(i)

        // Confetti + Top Ceremonial Crest + Bottom Grand Champion Plaque
        val topIn = out3(clamp((ft - 0.16f) / 0.45f)) * vis
        val banIn = out3(clamp((ft - 0.22f) / 0.46f)) * vis
        val by = 566f + (1f - banIn) * 34f
        val bx = 138f
        val bw = 924f
        val bh = 78f
        val skew = 18f

        CinematicCanvas.draw(graphics, 1f) {
            drawConfetti(t, 64, enter * vis)

            // Top compact banner
            if (topIn > 0.01f) {
                val topW = 470f
                rectHGrad(600f - topW * 0.5f, 22f, 600f, 66f, argb(0x0C183A, 0f), argb(0x162A5C, 0.92f * topIn))
                rectHGrad(600f, 22f, 600f + topW * 0.5f, 66f, argb(0x162A5C, 0.92f * topIn), argb(0x0C183A, 0f))
                line(600f - topW * 0.42f, 22f, 600f + topW * 0.42f, 22f, 1.6f, argb(0xFFE38A, 0.58f * topIn))
                line(600f - topW * 0.42f, 66f, 600f + topW * 0.42f, 66f, 1.6f, argb(0xFFE38A, 0.58f * topIn))
                additivePass {
                    sparkle(600f - 190f, 44f, 10f, 0xFFE694, 0.95f * topIn)
                    sparkle(600f + 190f, 44f, 10f, 0xFFE694, 0.95f * topIn)
                }
            }

            // Bottom Champion Plaque
            if (banIn > 0.01f) {
                val bXs = floatArrayOf(bx + skew, bx + bw, bx + bw - skew, bx)
                val bYs = floatArrayOf(by, by, by + bh, by + bh)
                val shXs = FloatArray(4) { bXs[it] + 5f }
                val shYs = FloatArray(4) { bYs[it] + 6f }
                polyFill(shXs, shYs, 4, argb(0x000000, 0.45f * banIn))
                polyFill(bXs, bYs, 4, argb(0x0E1D46, 0.95f * banIn))
                // Left & right champagne-gold end wedges
                quad(bx + skew, by, bx + skew + 12f, by, bx + 12f, by + bh, bx, by + bh, argb(0xFFD866, banIn))
                quad(bx + bw - 12f, by, bx + bw, by, bx + bw - skew, by + bh, bx + bw - skew - 12f, by + bh, argb(0xFFD866, banIn))
                polyStroke(bXs, bYs, 4, 2.2f, argb(0xFFE184, 0.85f * banIn), closed = true)

                // Left Champion Ribbon Rosette
                drawChampionRibbon(bx + 62f, by + bh * 0.5f - 2f, 20f, banIn)

                // Right glowing gold Poké Ball icons for all N party members
                val rightAnchor = bx + bw - 44f
                for (i in 0 until n) {
                    drawPokeballPip(rightAnchor - (n - 1 - i) * 26f, by + bh * 0.5f, 9f, PipStatus.DONE, t, banIn)
                }
            }
        }

        // Top & Bottom Ceremonial Typography
        if (topIn > 0.03f) {
            drawTextCentered(
                graphics,
                Component.translatable("cinematic.cobblemoncinematics.hall_of_fame.congrats"),
                600f, 36f, 1.45f, argb(0xFFF2BC, topIn),
            )
        }
        if (banIn > 0.03f) {
            drawTextCentered(
                graphics,
                Component.literal("WELCOME TO THE HALL OF FAME  ·  ${state.dateText}"),
                600f, by + 13f, 1.05f, argb(0xFFE594, banIn),
            )
            drawTextCentered(
                graphics,
                Component.translatable("cinematic.cobblemoncinematics.hall_of_fame.champion", state.trainerName),
                600f, by + 35f, 2.45f, argb(0xFFFFFF, banIn), maxWidthVirtual = 520f,
            )
        }

        // Fanfare white-gold burst + warm ceremonial closing light curtain
        CinematicCanvas.draw(graphics, 1f) {
            val burst = clamp(1f - ft / 0.42f)
            if (burst > 0.01f) {
                rect(0f, 0f, W, H, argb(0xFFFAE4, burst * 0.72f))
            }
            if (exit > 0.005f) {
                val xx = mix(-260f, W + 520f, inOut3(exit))
                quad(xx - 150f, 0f, xx, 0f, xx - 290f, H, xx - 440f, H, argb(0xFFE080, 0.55f))
                quad(xx - 55f, 0f, xx - 16f, 0f, xx - 306f, H, xx - 345f, H, argb(0xFFFCED, 0.85f))
                rect(0f, 0f, W, H, argb(0x060A18, sm(0.28f, 1f, exit) * 0.92f))
            }
        }
    }

    /* ======================================================================
     * SHADER BACKDROP & VECTOR PRIMITIVES
     * ====================================================================== */
    private fun renderSanctuaryBackdrop(graphics: GuiGraphics, t: Float, opacity: Float, extra: Float) {
        val ok = CinematicShaders.renderBackdrop(
            graphics = graphics,
            sceneId = SCENE_ID,
            timeSec = t,
            opacity = opacity,
            extra = extra,
        )
        if (!ok) {
            CinematicCanvas.draw(graphics, opacity) {
                rectVGrad(0f, 0f, W, H, argb(0x162E6B, 0.98f), argb(0x060A1A, 0.98f))
                additivePass {
                    glow(600f, 220f, 520f, 0xFFD872, 0.22f)
                }
            }
        }
    }

    private fun CinematicCanvas.drawPerspectiveFloorCrest(
        cx: Float,
        cy: Float,
        r: Float,
        scaleY: Float,
        rot: Float,
        rgb: Int,
        alpha: Float,
    ) {
        if (alpha <= 0.004f) return
        val a = alpha.coerceIn(0f, 1f)
        val outerR = r
        val innerR = r * 0.42f
        val gap = r * 0.095f
        val segs = 36
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * TAU
            val a1 = ((i + 1).toFloat() / segs) * TAU
            val midA = (a0 + a1) * 0.5f
            if (abs(sin(midA) * outerR) < gap) continue
            val ra0 = a0 + rot
            val ra1 = a1 + rot
            quad(
                cx + cos(ra0) * innerR, cy + sin(ra0) * innerR * scaleY,
                cx + cos(ra0) * outerR, cy + sin(ra0) * outerR * scaleY,
                cx + cos(ra1) * outerR, cy + sin(ra1) * outerR * scaleY,
                cx + cos(ra1) * innerR, cy + sin(ra1) * innerR * scaleY,
                argb(rgb, a),
            )
        }
        ellipseFill(cx, cy, r * 0.25f, r * 0.25f * scaleY, argb(rgb, a), 24)
        ellipseStroke(cx, cy, r * 1.12f, r * 1.12f * scaleY, 3f, argb(rgb, a * 0.65f), 40)
    }

    private fun CinematicCanvas.drawLaurelWreath(cx: Float, cy: Float, r: Float, rgb: Int, alpha: Float) {
        if (alpha <= 0.004f) return
        val stemW = max(2f, r * 0.026f)
        val colMain = argb(rgb, alpha)
        val colBright = argb(0xFFF3C4, alpha)
        for (dir in intArrayOf(-1, 1)) {
            val steps = 20
            val xs = FloatArray(steps + 1)
            val ys = FloatArray(steps + 1)
            val aStart = if (dir < 0) PI.toFloat() * 0.64f else PI.toFloat() * 0.36f
            val aEnd = if (dir < 0) PI.toFloat() * 1.36f else -PI.toFloat() * 0.36f
            for (i in 0..steps) {
                val ang = mix(aStart, aEnd, i / steps.toFloat())
                xs[i] = cx + cos(ang) * r
                ys[i] = cy + sin(ang) * r
            }
            polyline(xs, ys, steps + 1, stemW, colMain)

            val leaves = 9
            for (i in 0 until leaves) {
                val f = i / (leaves - 1f)
                val ang = mix(
                    if (dir < 0) PI.toFloat() * 0.67f else PI.toFloat() * 0.33f,
                    if (dir < 0) PI.toFloat() * 1.33f else -PI.toFloat() * 0.33f,
                    f,
                )
                val lx = cx + cos(ang) * r
                val ly = cy + sin(ang) * r
                val leafLen = r * mix(0.19f, 0.13f, abs(f - 0.45f))
                val leafW = leafLen * 0.34f
                for (side in intArrayOf(-1, 1)) {
                    val rot = ang + (if (dir < 0) PI.toFloat() * 0.5f else -PI.toFloat() * 0.5f) + side * 0.56f
                    val ca = cos(rot)
                    val sa = sin(rot)
                    val tipX = lx + ca * leafLen
                    val tipY = ly + sa * leafLen
                    val midX = lx + ca * (leafLen * 0.52f)
                    val midY = ly + sa * (leafLen * 0.52f)
                    val nx = -sa * leafW
                    val ny = ca * leafW
                    val col = if (side > 0) colMain else colBright
                    quad(lx, ly, midX + nx, midY + ny, tipX, tipY, midX - nx, midY - ny, col)
                }
            }
        }
    }

    private fun CinematicCanvas.drawChampionRibbon(cx: Float, cy: Float, r: Float, alpha: Float) {
        if (alpha <= 0.004f) return
        // Twin swallowtail ribbons hanging down
        val lXs = floatArrayOf(cx - r * 0.52f, cx - r * 0.12f, cx - r * 0.26f, cx - r * 0.48f, cx - r * 0.72f)
        val lYs = floatArrayOf(cy + r * 0.2f, cy + r * 0.2f, cy + r * 1.38f, cy + r * 1.12f, cy + r * 1.38f)
        polyFill(lXs, lYs, 5, argb(0xD62E4E, alpha))
        val rXs = floatArrayOf(cx + r * 0.12f, cx + r * 0.52f, cx + r * 0.72f, cx + r * 0.48f, cx + r * 0.26f)
        val rYs = floatArrayOf(cy + r * 0.2f, cy + r * 0.2f, cy + r * 1.38f, cy + r * 1.12f, cy + r * 1.38f)
        polyFill(rXs, rYs, 5, argb(0xB8203F, alpha))

        // Scalloped 16-tooth gold rosette
        val teeth = 16
        val count = teeth * 2
        val xs = FloatArray(count)
        val ys = FloatArray(count)
        for (i in 0 until count) {
            val a = (i.toFloat() / count) * TAU
            val rr = if (i % 2 == 0) r else r * 0.82f
            xs[i] = cx + cos(a) * rr
            ys[i] = cy + sin(a) * rr
        }
        polyFill(xs, ys, count, argb(0xF2B838, alpha))
        polyStroke(xs, ys, count, 1.5f, argb(0xFFF5CC, alpha), closed = true)
        ellipseFill(cx, cy, r * 0.66f, r * 0.66f, argb(0x132454, alpha), 24)
        ellipseStroke(cx, cy, r * 0.66f, r * 0.66f, 1.8f, argb(0xFFE89A, alpha), 24)
        pokeballEmblem(cx, cy, r * 0.44f, 0f, 0xFFE896, 0.95f * alpha)
    }

    private fun CinematicCanvas.drawPokeballPip(
        cx: Float,
        cy: Float,
        r: Float,
        status: PipStatus,
        t: Float,
        alpha: Float,
    ) {
        if (alpha <= 0.004f) return
        if (status == PipStatus.ACTIVE) {
            val pulse = 1f + sin(t * 9f) * 0.14f
            additivePass {
                glow(cx, cy, r * 2.5f * pulse, 0xFFE478, 0.58f * alpha)
            }
            ellipseStroke(cx, cy, r * 1.36f * pulse, r * 1.36f * pulse, 1.8f, argb(0xFFF2B0, alpha), 28)
        } else if (status == PipStatus.DONE) {
            additivePass {
                glow(cx, cy, r * 1.6f, 0xFFCF54, 0.30f * alpha)
            }
        }
        val a = alpha * if (status == PipStatus.PENDING) 0.28f else 1f
        val topCol = when (status) {
            PipStatus.ACTIVE -> argb(0xFF5268, a)
            PipStatus.DONE -> argb(0xF5C542, a)
            PipStatus.PENDING -> argb(0x536285, a)
        }
        val botCol = if (status == PipStatus.PENDING) argb(0x2C3652, a) else argb(0xFFF8E8, a)

        // Upper semicircle
        val halfSegs = 14
        for (i in 0 until halfSegs) {
            val a0 = PI.toFloat() + (i.toFloat() / halfSegs) * PI.toFloat()
            val a1 = PI.toFloat() + ((i + 1).toFloat() / halfSegs) * PI.toFloat()
            tri(cx, cy, cx + cos(a0) * r, cy + sin(a0) * r, cx + cos(a1) * r, cy + sin(a1) * r, topCol)
        }
        // Lower semicircle
        for (i in 0 until halfSegs) {
            val a0 = (i.toFloat() / halfSegs) * PI.toFloat()
            val a1 = ((i + 1).toFloat() / halfSegs) * PI.toFloat()
            tri(cx, cy, cx + cos(a0) * r, cy + sin(a0) * r, cx + cos(a1) * r, cy + sin(a1) * r, botCol)
        }
        line(cx - r, cy, cx + r, cy, max(2f, r * 0.24f), argb(0x0B1228, a))
        ellipseStroke(cx, cy, r, r, 1.6f, argb(if (status == PipStatus.PENDING) 0x6B7AA0 else 0x0B1228, a), 24)
        ellipseFill(cx, cy, r * 0.34f, r * 0.34f, argb(0x0B1228, a), 16)
        ellipseFill(cx, cy, r * 0.20f, r * 0.20f, argb(if (status == PipStatus.ACTIVE) 0xFFFCE0 else 0xFFFFFF, a), 16)
    }

    private fun CinematicCanvas.drawTypePill(x: Float, y: Float, w: Float, h: Float, rgb: Int, alpha: Float) {
        val xs = floatArrayOf(x + 8f, x + w, x + w - 8f, x)
        val ys = floatArrayOf(y, y, y + h, y + h)
        polyFill(xs, ys, 4, argb(rgb, alpha))
        polyStroke(xs, ys, 4, 1.2f, argb(0xFFFFFF, 0.55f * alpha), closed = true)
    }

    private fun CinematicCanvas.drawConfetti(t: Float, count: Int, alpha: Float) {
        if (alpha <= 0.01f) return
        val cols = intArrayOf(0xFFE47A, 0xFFF7D6, 0x56D8FF, 0xFF6B8B, 0xC699FF, 0xFFBE4D)
        for (i in 0 until count) {
            val fi = i.toFloat()
            val speedY = 48f + rnd(fi * 17f) * 86f
            val drift = sin(t * (1.8f + rnd(fi * 5f) * 1.6f) + fi) * 34f
            val x = ((rnd(fi * 29f + 1f) * (W + 120f) - 60f + drift) % (W + 120f) + (W + 120f)) % (W + 120f) - 60f
            val y = ((rnd(fi * 41f + 9f) * (H + 160f) + t * speedY) % (H + 160f)) - 80f
            val rot = t * (2.2f + rnd(fi * 11f) * 3.2f) * (if (i % 2 == 1) 1f else -1f) + fi
            val rw = (5f + rnd(fi * 3f) * 6f) * 0.5f
            val flip = max(0.22f, abs(cos(t * (3.5f + rnd(fi * 13f) * 3f) + fi * 1.7f)))
            val rh = (9f + rnd(fi * 7f) * 10f) * 0.5f * flip
            val ca = cos(rot)
            val sa = sin(rot)
            fun vx(lx: Float, ly: Float) = x + lx * ca - ly * sa
            fun vy(lx: Float, ly: Float) = y + lx * sa + ly * ca
            quad(
                vx(-rw, -rh), vy(-rw, -rh),
                vx(rw, -rh), vy(rw, -rh),
                vx(rw, rh), vy(rw, rh),
                vx(-rw, rh), vy(-rw, rh),
                argb(cols[i % cols.size], alpha),
            )
        }
    }

    private fun CinematicCanvas.drawGoldWipe(progress: Float) {
        if (progress <= 0.004f || progress >= 0.996f) return
        val x = mix(-260f, W + 460f, inOut3(progress))
        val peak = sin(progress * PI.toFloat())
        quad(x - 210f, 0f, x, 0f, x - 280f, H, x - 490f, H, argb(0xFFD666, peak * 0.72f))
        quad(x - 86f, 0f, x - 20f, 0f, x - 300f, H, x - 366f, H, argb(0xFFFCE8, peak * 0.92f))
    }

    /* ======================================================================
     * 3D ENTITY RENDERING (COBBLEMON POKÉMON & CHAMPION PLAYER)
     * ====================================================================== */
    private fun renderPokemonAt(
        graphics: GuiGraphics,
        entity: PokemonEntity,
        xNorm: Float,
        yFootNorm: Float,
        sizeFactor: Float,
        yawRad: Float,
        tintR: Float = 1f,
        tintG: Float = 1f,
        tintB: Float = 1f,
        zOffset: Float = MODEL_Z,
        depthScale: Float = MODEL_DEPTH_SCALE,
        maxHeadroomNorm: Float = 0.56f,
    ) {
        if (sizeFactor <= 0.005f) return
        val width = graphics.guiWidth()
        val height = graphics.guiHeight()
        val available = min(width, height).toFloat()
        val entityScale = entity.scale.coerceAtLeast(0.1f)
        val entityHeight = entity.bbHeight.coerceAtLeast(0.45f)
        val entityWidth = entity.bbWidth.coerceAtLeast(0.45f)
        // Account for both tall and wide/winged Pokémon so oversized species fit without clipping.
        val dominant = max(entityHeight * 0.90f, entityWidth * 0.78f).coerceAtLeast(0.85f)
        val desiredScale = (available * sizeFactor / dominant) * entityScale
        val maxHeightScale = (height * maxHeadroomNorm / entityHeight) * entityScale
        val scale = min(desiredScale, maxHeightScale).roundToInt().coerceAtLeast(1)

        // InventoryScreen uses full-screen scissor (0..width, 0..height) so wings, tails, and
        // oversized geometry are never sliced off by a sub-rectangle scissor box.
        val footY = height * yFootNorm
        val halfVisualHeight = (entityHeight * 0.5f) * (scale / entityScale)
        val dx = width * xNorm - width * 0.5f
        val dy = (footY - halfVisualHeight) - height * 0.5f

        val data = entity.entityData
        val previousHideLabel = data.get(PokemonEntity.HIDE_LABEL)
        graphics.flush()
        graphics.pose().pushPose()
        try {
            data.set(PokemonEntity.HIDE_LABEL, true)
            graphics.pose().translate(dx, dy, zOffset)
            graphics.pose().scale(1f, 1f, depthScale)
            RenderSystem.setShaderColor(tintR, tintG, tintB, 1f)
            InventoryScreen.renderEntityInInventoryFollowsAngle(
                graphics,
                0,
                0,
                width,
                height,
                scale,
                0f,
                yawRad,
                -0.06f,
                entity,
            )
        } finally {
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f)
            data.set(PokemonEntity.HIDE_LABEL, previousHideLabel)
            graphics.pose().popPose()
        }
    }

    private fun renderChampionPlayerAt(
        graphics: GuiGraphics,
        player: AbstractClientPlayer,
        xNorm: Float,
        yFootNorm: Float,
        scaleFactor: Float,
        yawRad: Float,
        timeSec: Float,
    ) {
        if (scaleFactor <= 0.005f) return
        val width = graphics.guiWidth()
        val height = graphics.guiHeight()
        val available = min(width, height).toFloat()
        val playerScale = player.scale.coerceAtLeast(0.1f)
        val playerHeight = player.bbHeight.coerceAtLeast(1.6f)
        val scale = (available * scaleFactor * playerScale).roundToInt().coerceAtLeast(1)

        val footY = height * yFootNorm
        val halfVisualHeight = (playerHeight * 0.5f) * (scale / playerScale)
        val dx = width * xNorm - width * 0.5f
        val dy = (footY - halfVisualHeight) - height * 0.5f

        graphics.flush()
        graphics.pose().pushPose()
        try {
            graphics.pose().translate(dx, dy, MODEL_Z + 18f)
            graphics.pose().scale(1f, 1f, MODEL_DEPTH_SCALE)
            CinematicTrainerRenderer.renderInBounds(
                graphics = graphics,
                x0 = 0,
                y0 = 0,
                x1 = width,
                y1 = height,
                scale = scale,
                yaw = yawRad,
                pitch = -0.04f,
                player = player,
                style = CinematicTrainerRenderer.PoseStyle.CHAMPION_VICTORY,
                timeSec = timeSec,
            )
        } finally {
            graphics.pose().popPose()
        }
    }

    private fun finaleFormation(n: Int): FinaleFormation = when (n) {
        1 -> FinaleFormation(
            playerX = 690f, playerY = 524f, playerScale = 0.26f, playerYawDeg = -16f,
            slots = listOf(FinaleSlot(465f, 518f, 1.04f, 18f, layer = 1)),
        )
        2 -> FinaleFormation(
            playerX = 600f, playerY = 524f, playerScale = 0.255f, playerYawDeg = -10f,
            slots = listOf(
                FinaleSlot(375f, 516f, 0.98f, 20f, layer = 1),
                FinaleSlot(825f, 516f, 0.98f, -20f, layer = 1),
            ),
        )
        3 -> FinaleFormation(
            playerX = 600f, playerY = 528f, playerScale = 0.25f, playerYawDeg = -8f,
            slots = listOf(
                FinaleSlot(355f, 514f, 0.92f, 22f, layer = 1),
                FinaleSlot(845f, 514f, 0.92f, -22f, layer = 1),
                FinaleSlot(600f, 454f, 0.78f, 4f, layer = 0),
            ),
        )
        4 -> FinaleFormation(
            playerX = 600f, playerY = 528f, playerScale = 0.248f, playerYawDeg = -8f,
            slots = listOf(
                FinaleSlot(430f, 470f, 0.80f, 14f, layer = 0),
                FinaleSlot(770f, 470f, 0.80f, -14f, layer = 0),
                FinaleSlot(245f, 524f, 0.90f, 26f, layer = 2),
                FinaleSlot(955f, 524f, 0.90f, -26f, layer = 2),
            ),
        )
        5 -> FinaleFormation(
            playerX = 600f, playerY = 530f, playerScale = 0.245f, playerYawDeg = -8f,
            slots = listOf(
                FinaleSlot(420f, 466f, 0.78f, 14f, layer = 0),
                FinaleSlot(780f, 466f, 0.78f, -14f, layer = 0),
                FinaleSlot(255f, 522f, 0.86f, 24f, layer = 2),
                FinaleSlot(945f, 522f, 0.86f, -24f, layer = 2),
                FinaleSlot(600f, 444f, 0.72f, 0f, layer = 0),
            ),
        )
        else -> FinaleFormation(
            playerX = 600f, playerY = 534f, playerScale = 0.245f, playerYawDeg = -8f,
            slots = listOf(
                FinaleSlot(448f, 458f, 0.76f, 14f, layer = 0),
                FinaleSlot(752f, 458f, 0.76f, -14f, layer = 0),
                FinaleSlot(342f, 530f, 0.84f, 18f, layer = 2),
                FinaleSlot(858f, 530f, 0.84f, -18f, layer = 2),
                FinaleSlot(174f, 492f, 0.74f, 26f, layer = 1),
                FinaleSlot(1026f, 492f, 0.74f, -26f, layer = 1),
            ),
        )
    }

    /* ======================================================================
     * SCALED VIRTUAL-COORDINATE TEXT HELPERS (1200x675 SPACE)
     * ====================================================================== */
    private fun drawTextCentered(
        graphics: GuiGraphics,
        text: Component,
        vx: Float,
        vy: Float,
        virtualScale: Float,
        color: Int,
        maxWidthVirtual: Float = 0f,
    ) {
        if ((color ushr 24) <= 4) return
        val font = Minecraft.getInstance().font
        val sx = graphics.guiWidth() / W
        val sy = graphics.guiHeight() / H
        val unit = min(sx, sy)
        val rawW = max(1, font.width(text))
        var sc = virtualScale * unit
        if (maxWidthVirtual > 0f && rawW * sc > maxWidthVirtual * sx) {
            sc = (maxWidthVirtual * sx) / rawW
        }
        graphics.pose().pushPose()
        graphics.pose().translate(vx * sx, vy * sy, 280f)
        graphics.pose().scale(sc, sc, 1f)
        graphics.drawString(font, text, -rawW / 2, 0, color, true)
        graphics.pose().popPose()
    }

    private fun drawTextLeft(
        graphics: GuiGraphics,
        text: Component,
        vx: Float,
        vy: Float,
        virtualScale: Float,
        color: Int,
        maxWidthVirtual: Float = 0f,
    ) {
        if ((color ushr 24) <= 4) return
        val font = Minecraft.getInstance().font
        val sx = graphics.guiWidth() / W
        val sy = graphics.guiHeight() / H
        val unit = min(sx, sy)
        val rawW = max(1, font.width(text))
        var sc = virtualScale * unit
        if (maxWidthVirtual > 0f && rawW * sc > maxWidthVirtual * sx) {
            sc = (maxWidthVirtual * sx) / rawW
        }
        graphics.pose().pushPose()
        graphics.pose().translate(vx * sx, vy * sy, 280f)
        graphics.pose().scale(sc, sc, 1f)
        graphics.drawString(font, text, 0, 0, color, true)
        graphics.pose().popPose()
    }

    private fun drawTextRight(
        graphics: GuiGraphics,
        text: Component,
        vx: Float,
        vy: Float,
        virtualScale: Float,
        color: Int,
        maxWidthVirtual: Float = 0f,
    ) {
        if ((color ushr 24) <= 4) return
        val font: Font = Minecraft.getInstance().font
        val sx = graphics.guiWidth() / W
        val sy = graphics.guiHeight() / H
        val unit = min(sx, sy)
        val rawW = max(1, font.width(text))
        var sc = virtualScale * unit
        if (maxWidthVirtual > 0f && rawW * sc > maxWidthVirtual * sx) {
            sc = (maxWidthVirtual * sx) / rawW
        }
        graphics.pose().pushPose()
        graphics.pose().translate(vx * sx, vy * sy, 280f)
        graphics.pose().scale(sc, sc, 1f)
        graphics.drawString(font, text, -rawW, 0, color, true)
        graphics.pose().popPose()
    }

    private fun brightenRgb(rgb: Int): Int {
        val r = (((rgb ushr 16) and 0xFF) * 0.82f + 255f * 0.18f).toInt().coerceIn(0, 255)
        val g = (((rgb ushr 8) and 0xFF) * 0.82f + 255f * 0.18f).toInt().coerceIn(0, 255)
        val b = ((rgb and 0xFF) * 0.82f + 255f * 0.18f).toInt().coerceIn(0, 255)
        return (r shl 16) or (g shl 8) or b
    }

    private fun rgbToHue01(rgb: Int): Float {
        val r = ((rgb ushr 16) and 0xFF) / 255f
        val g = ((rgb ushr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val d = mx - mn
        if (d <= 0.001f) return 0.13f // Warm champagne-gold fallback for neutral colors
        val h = when (mx) {
            r -> ((g - b) / d + (if (g < b) 6f else 0f)) / 6f
            g -> ((b - r) / d + 2f) / 6f
            else -> ((r - g) / d + 4f) / 6f
        }
        return ((h % 1f) + 1f) % 1f
    }
}

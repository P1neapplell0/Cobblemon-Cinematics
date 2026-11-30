package com.p1nero.cceib.client.halloffame

import com.cobblemon.mod.common.CobblemonEntities
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies
import com.cobblemon.mod.common.client.CobblemonClient
import com.cobblemon.mod.common.client.entity.PokemonClientDelegate
import com.cobblemon.mod.common.client.render.models.blockbench.animation.ActiveAnimation
import com.cobblemon.mod.common.client.render.models.blockbench.animation.PrimaryAnimation
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.BedrockActiveAnimation
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.BedrockSoundKeyframe
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity
import com.cobblemon.mod.common.pokemon.Pokemon
import com.p1nero.cceib.api.CinematicState
import com.p1nero.cceib.client.audio.CinematicSoundPlayer
import com.p1nero.cceib.registry.ModSounds
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.neoforged.bus.api.EventPriority
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.neoforge.client.event.RenderGuiEvent
import net.neoforged.neoforge.client.event.ScreenEvent
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.ArrayDeque

/**
 * Client-side controller and public code API for the Hall of Fame ("登入名人堂") cinematic.
 * Does not install any automatic gameplay trigger; external code or debug commands invoke
 * [playForCurrentParty], [play], [playBySpecies], or [playOrCurrentParty].
 */
object HallOfFameCinematicManager {
    private const val SOUND_GROUP = "hall_of_fame"
    private const val MAX_PARTY_SIZE = 6
    private const val SOLO_CRY_OFFSET_MS = 280L
    private const val FINALE_CRY_BASE_MS = 520L
    private const val FINALE_CRY_STAGGER_MS = 140L
    private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd")

    // Exact pitch ratios matching the HTML preview Web Audio frequencies:
    // Poké Ball pedestal chimes: C5, D5, E5, G5, A5, C6 (relative to C5 = 523.25 Hz)
    private val BALL_PITCHES = floatArrayOf(1.0f, 1.1225f, 1.2599f, 1.4983f, 1.6818f, 2.0f)
    // Solo spotlight chords: D4, E4, F4, G4, A4, B4 (relative to D4 = 293.66 Hz)
    private val SOLO_PITCHES = floatArrayOf(1.0f, 1.1225f, 1.1892f, 1.3348f, 1.4983f, 1.6818f)

    private val queue = ArrayDeque<ActivePresentation>()
    private var active: ActivePresentation? = null
    private var startedAt: Long = 0L
    private var testing: Boolean = false

    /** Plays the Hall of Fame cinematic using the local player's current Cobblemon party (1~6 Pokémon). */
    @JvmStatic
    @JvmOverloads
    fun playForCurrentParty(
        title: Component? = null,
        subtitle: Component? = null,
    ): Boolean {
        val party = readCurrentParty()
        if (party.isEmpty()) return false
        return play(party, trainerName = null, title = title, subtitle = subtitle)
    }

    /** Plays with [pokemon], or automatically uses the local player's current party if [pokemon] is null or empty. */
    @JvmStatic
    @JvmOverloads
    fun playOrCurrentParty(
        pokemon: List<Pokemon>? = null,
        trainerName: Component? = null,
        title: Component? = null,
        subtitle: Component? = null,
    ): Boolean {
        val resolved = if (pokemon.isNullOrEmpty()) readCurrentParty() else pokemon
        if (resolved.isEmpty()) return false
        return play(resolved, trainerName = trainerName, title = title, subtitle = subtitle)
    }

    /** Plays the Hall of Fame cinematic with the given list of [Pokemon] (clamped to 1~6). */
    @JvmStatic
    @JvmOverloads
    fun play(
        pokemon: List<Pokemon>,
        trainerName: Component? = null,
        title: Component? = null,
        subtitle: Component? = null,
    ): Boolean {
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return false
        val player = minecraft.player ?: return false
        val list = pokemon.take(MAX_PARTY_SIZE)
        if (list.isEmpty()) return false

        val resolvedTrainer: Component = trainerName ?: player.displayName ?: player.name
        val members = list.map { source ->
            val cloned = runCatching { source.clone(false, level.registryAccess()) }.getOrElse { source }
            val entity = PokemonEntity(level, cloned, CobblemonEntities.POKEMON).also { e ->
                e.entityData.set(PokemonEntity.ASPECTS, cloned.aspects)
                (e.delegate as? PokemonClientDelegate)?.initialize(e)
                // Bedrock sound keyframes play positionally at entity.position(); place at player so cries are audible.
                e.setPos(player.x, player.y, player.z)
                e.yBodyRot = 0f
                e.yHeadRot = 0f
            }
            val primary = cloned.primaryType
            val secondary = cloned.secondaryType
            val otName = cloned.originalTrainerName?.takeIf { it.isNotBlank() } ?: resolvedTrainer.string
            HallOfFameRenderer.MemberEntry(
                pokemon = cloned,
                entity = entity,
                displayName = cloned.getDisplayName(false),
                speciesLabel = cloned.species.name,
                level = cloned.level,
                gender = cloned.gender,
                primaryTypeName = primary.displayName,
                primaryTypeRgb = primary.hue,
                secondaryTypeName = secondary?.displayName,
                secondaryTypeRgb = secondary?.hue,
                trainerName = otName,
            )
        }

        val renderState = HallOfFameRenderer.RenderState(
            members = members,
            trainerName = resolvedTrainer,
            title = title ?: Component.translatable("cinematic.cobblemoncinematics.hall_of_fame.welcome"),
            subtitle = subtitle ?: Component.translatable("cinematic.cobblemoncinematics.hall_of_fame.congrats"),
            dateText = LocalDate.now().format(DATE_FORMAT),
            player = player,
        )
        queue.addLast(ActivePresentation(renderState))
        if (active == null) {
            startNext()
        }
        return true
    }

    /** Plays the Hall of Fame cinematic by Cobblemon species ResourceLocations (1~6). */
    @JvmStatic
    @JvmOverloads
    fun playBySpecies(
        speciesIds: List<ResourceLocation>,
        trainerName: Component? = null,
        title: Component? = null,
        subtitle: Component? = null,
    ): Boolean {
        if (speciesIds.isEmpty()) return false
        val built = speciesIds.take(MAX_PARTY_SIZE).mapNotNull { id ->
            val species = PokemonSpecies.getByIdentifier(id) ?: return@mapNotNull null
            Pokemon().apply {
                this.species = species
                this.level = 50
            }
        }
        if (built.isEmpty()) return false
        return play(built, trainerName = trainerName, title = title, subtitle = subtitle)
    }

    /** Debug entry point used by [com.p1nero.cceib.client.CinematicTestController]. */
    fun debugPlay(speciesIds: List<ResourceLocation> = emptyList()): Boolean {
        testing = true
        val ok = if (speciesIds.isEmpty()) {
            playForCurrentParty()
        } else {
            playBySpecies(speciesIds)
        }
        if (!ok) testing = false
        return ok
    }

    fun hasCurrentParty(): Boolean = readCurrentParty().isNotEmpty()

    fun isPlaying(): Boolean = active != null

    fun stop() = stopAll()

    fun stopTest() = stopAll()

    fun tick() {
        val minecraft = Minecraft.getInstance()
        if (minecraft.level == null || minecraft.player == null) {
            if (active != null || queue.isNotEmpty()) stopAll()
            return
        }

        if (active == null && queue.isNotEmpty()) {
            startNext()
        }
        val current = active ?: return

        if (minecraft.screen == null) {
            minecraft.setScreen(HallOfFameCinematicScreen())
        }
        if (elapsedMs() >= current.state.totalDurationMs) {
            finishCurrent()
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun onScreenRender(event: ScreenEvent.Render.Post) {
        if (active != null && event.screen !is HallOfFameCinematicScreen) {
            render(event.guiGraphics)
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun onHudRender(event: RenderGuiEvent.Post) {
        if (active != null && Minecraft.getInstance().screen == null) {
            render(event.guiGraphics)
        }
    }

    fun render(graphics: GuiGraphics) {
        val current = active ?: return
        val elapsed = elapsedMs()
        tickMemberAnimations(current, elapsed)
        HallOfFameRenderer.render(graphics, current.state, elapsed)
        triggerMemberCries(current, elapsed)
    }

    private fun readCurrentParty(): List<Pokemon> =
        CobblemonClient.storage.party.slots.filterNotNull().take(MAX_PARTY_SIZE)

    private fun tickMemberAnimations(presentation: ActivePresentation, elapsed: Long) {
        if (elapsed - presentation.lastTickMs < 50L) return
        presentation.lastTickMs = elapsed
        val player = Minecraft.getInstance().player
        for (member in presentation.state.members) {
            if (player != null) {
                member.entity.setPos(player.x, player.y, player.z)
            }
            val delegate = member.entity.delegate as? PokemonClientDelegate ?: continue
            delegate.tick(member.entity)
        }
    }

    private fun triggerMemberCries(presentation: ActivePresentation, elapsed: Long) {
        val state = presentation.state
        // Act 2: trigger each Pokémon's original cry animation & sound on its solo dais
        if (elapsed >= HallOfFameRenderer.OPEN_DUR_MS && elapsed < state.finaleStartMs) {
            val relMs = elapsed - HallOfFameRenderer.OPEN_DUR_MS
            val slotIdx = ((relMs / HallOfFameRenderer.SLOT_DUR_MS).toInt()).coerceIn(0, state.count - 1)
            val localMs = relMs - slotIdx * HallOfFameRenderer.SLOT_DUR_MS
            val member = state.members[slotIdx]
            if (!member.soloCryStarted && localMs >= SOLO_CRY_OFFSET_MS) {
                if (triggerCry(member.entity, playDirectSoundIfNeeded = true)) {
                    member.soloCryStarted = true
                }
            }
        }

        // Act 3: staggered celebratory cry animation across the Champion team
        if (elapsed >= state.finaleStartMs) {
            val ftMs = elapsed - state.finaleStartMs
            state.members.forEachIndexed { idx, member ->
                val triggerAt = FINALE_CRY_BASE_MS + idx * FINALE_CRY_STAGGER_MS
                if (!member.finaleCryStarted && ftMs >= triggerAt) {
                    if (triggerCry(member.entity, playDirectSoundIfNeeded = idx == 0)) {
                        member.finaleCryStarted = true
                    }
                }
            }
        }
    }

    private fun triggerCry(entity: PokemonEntity, playDirectSoundIfNeeded: Boolean): Boolean {
        val player = Minecraft.getInstance().player
        if (player != null) {
            entity.setPos(player.x, player.y, player.z)
        }
        val delegate = entity.delegate as? PokemonClientDelegate ?: return false
        val model = delegate.currentModel ?: return false
        val animation = runCatching {
            model.getAnimation(delegate, "cry", delegate.runtime)
        }.getOrNull()

        var hasEmbeddedSound = false
        when (animation) {
            is PrimaryAnimation -> {
                delegate.addPrimaryAnimation(animation)
                hasEmbeddedSound = animationHasSoundKeyframe(animation)
            }
            is ActiveAnimation -> {
                delegate.addActiveAnimation(animation) {}
                hasEmbeddedSound = animationHasSoundKeyframe(animation)
            }
            null -> Unit
        }

        // If the Bedrock cry track is absent or omits a sound keyframe, play the species cry as a UI sound
        // so the Pokémon's roar is always audible regardless of form or pause state.
        if (playDirectSoundIfNeeded && !hasEmbeddedSound) {
            playSpeciesCryFallback(entity)
        }
        return true
    }

    private fun animationHasSoundKeyframe(animation: Any): Boolean {
        val bedrock = when (animation) {
            is BedrockActiveAnimation -> animation.animation
            is PrimaryAnimation -> runCatching {
                val field = animation.javaClass.getDeclaredField("animation")
                field.isAccessible = true
                val inner = field.get(animation)
                (inner as? BedrockActiveAnimation)?.animation
            }.getOrNull()
            else -> null
        } ?: return false
        return bedrock.effects.any { it is BedrockSoundKeyframe }
    }

    private fun playSpeciesCryFallback(entity: PokemonEntity) {
        val species = entity.pokemon.species.resourceIdentifier
        val soundId = ResourceLocation.fromNamespaceAndPath(species.namespace, "pokemon.${species.path}.cry")
        if (Minecraft.getInstance().soundManager.getSoundEvent(soundId) != null) {
            CinematicSoundPlayer.play(soundId.toString(), volume = 0.85f, pitch = 1.0f)
        }
    }

    private fun startNext() {
        val next = queue.pollFirst() ?: return
        active = next
        startedAt = System.nanoTime()
        CinematicState.refresh()
        scheduleCeremonyAudio(next.state)
    }

    /** Matches the exact Hall of Fame HTML preview musical timing, chords, and ascending pitches. */
    private fun scheduleCeremonyAudio(state: HallOfFameRenderer.RenderState) {
        val cues = mutableListOf<CinematicSoundPlayer.Cue>()

        // Act 1: Opening C-major warm sanctuary chord at 0.04s (scheduled after screen open so pauseScreen won't pause it)
        cues += CinematicSoundPlayer.Cue(
            delayMs = 40L,
            soundId = ModSounds.HOF_OPEN.id.toString(),
            volume = 0.74f,
            pitch = 1.0f,
        )

        // Act 1: Sequential Poké Ball pedestal chimes (0.58s + i * 0.22s, ascending C5..C6)
        for (i in 0 until state.count) {
            cues += CinematicSoundPlayer.Cue(
                delayMs = 580L + i * 220L,
                soundId = ModSounds.HOF_BALL.id.toString(),
                volume = 0.68f,
                pitch = BALL_PITCHES[i % BALL_PITCHES.size],
            )
        }

        // Act 2: Individual Pokémon spotlight hero chords (openDur + i * slotDur + 0.04s)
        for (i in 0 until state.count) {
            val slotStart = HallOfFameRenderer.OPEN_DUR_MS + i * HallOfFameRenderer.SLOT_DUR_MS
            cues += CinematicSoundPlayer.Cue(
                delayMs = slotStart + 40L,
                soundId = ModSounds.HOF_SOLO.id.toString(),
                volume = 0.66f,
                pitch = SOLO_PITCHES[i % SOLO_PITCHES.size],
            )
        }

        // Act 3: Grand Champion Finale 6-note fanfare chord (finaleStart + 0.02s)
        cues += CinematicSoundPlayer.Cue(
            delayMs = state.finaleStartMs + 20L,
            soundId = ModSounds.HOF_FINALE.id.toString(),
            volume = 0.78f,
            pitch = 1.0f,
        )

        CinematicSoundPlayer.playSequence(SOUND_GROUP, cues)
    }

    private fun finishCurrent() {
        CinematicSoundPlayer.cancel(SOUND_GROUP)
        active = null
        if (queue.isNotEmpty()) {
            startNext()
            return
        }
        testing = false
        CinematicState.refresh()
        val minecraft = Minecraft.getInstance()
        if (minecraft.screen is HallOfFameCinematicScreen) {
            minecraft.setScreen(null)
        }
    }

    private fun stopAll() {
        CinematicSoundPlayer.cancel(SOUND_GROUP)
        queue.clear()
        active = null
        testing = false
        CinematicState.refresh()
        val minecraft = Minecraft.getInstance()
        if (minecraft.screen is HallOfFameCinematicScreen) {
            minecraft.setScreen(null)
        }
    }

    private fun elapsedMs(): Long = (System.nanoTime() - startedAt) / 1_000_000L

    private class ActivePresentation(
        val state: HallOfFameRenderer.RenderState,
        var lastTickMs: Long = -100L,
    )
}

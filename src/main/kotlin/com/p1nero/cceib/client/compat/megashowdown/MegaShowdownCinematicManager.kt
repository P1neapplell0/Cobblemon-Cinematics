package com.p1nero.cceib.client.compat.megashowdown

import com.cobblemon.mod.common.client.CobblemonClient
import com.cobblemon.mod.common.client.entity.PokemonClientDelegate
import com.cobblemon.mod.common.client.entity.NPCClientDelegate
import com.cobblemon.mod.common.client.gui.battle.BattleGUI
import com.cobblemon.mod.common.CobblemonEntities
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies
import com.cobblemon.mod.common.entity.npc.NPCEntity
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity
import com.cobblemon.mod.common.client.render.models.blockbench.animation.ActiveAnimation
import com.cobblemon.mod.common.client.render.models.blockbench.animation.PrimaryAnimation
import com.cobblemon.mod.common.pokemon.Pokemon
import com.p1nero.cceib.client.CinematicTestScreen
import com.p1nero.cceib.client.audio.CinematicSoundPlayer
import com.p1nero.cceib.client.render.CinematicEffects
import com.p1nero.cceib.client.render.ProceduralDraw
import com.p1nero.cceib.config.ClientConfig
import net.minecraft.client.Minecraft
import net.minecraft.client.model.PlayerModel
import net.minecraft.client.model.geom.ModelLayers
import net.minecraft.client.model.geom.ModelPart
import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.client.renderer.entity.LivingEntityRenderer
import net.minecraft.client.resources.PlayerSkin
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import net.minecraft.resources.ResourceLocation
import net.neoforged.bus.api.EventPriority
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.neoforge.client.event.ScreenEvent
import java.util.ArrayDeque
import java.util.UUID
import net.minecraft.world.entity.LivingEntity
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object MegaShowdownCinematicManager {
    private const val DURATION_MS = 5_600L
    private const val ENTER_MS = 420L
    private const val EXIT_MS = 560L
    private const val DEDUPE_MS = 4_000L
    private const val TRAINER_RISE_MS = 520L
    private const val TRAINER_VICTORY_START_MS = 480L
    private const val TRAINER_RETREAT_START_MS = 1_500L
    private const val TRAINER_RETREAT_MS = 520L
    // The Pokemon appears only after the trainer has finished its victory presentation.
    private const val POKEMON_REVEAL_START_MS = TRAINER_RETREAT_START_MS + TRAINER_RETREAT_MS
    private const val POKEMON_REVEAL_MS = 620L
    // Start the battle cry as soon as the Pokemon enters its reveal phase. The animation's own
    // sound keyframe then fires shortly after the model appears, as it does in a normal battle.
    private const val POKEMON_CRY_START_MS = POKEMON_REVEAL_START_MS

    private val modelField by lazy {
        LivingEntityRenderer::class.java.getDeclaredField("model").apply { isAccessible = true }
    }
    private val victoryModels = mutableMapOf<Boolean, VictoryPosePlayerModel>()

    private fun victoryModel(slim: Boolean): VictoryPosePlayerModel = victoryModels.getOrPut(slim) {
        val layer = if (slim) ModelLayers.PLAYER_SLIM else ModelLayers.PLAYER
        VictoryPosePlayerModel(Minecraft.getInstance().entityModels.bakeLayer(layer), slim)
    }

    private val queue = ArrayDeque<Presentation>()
    private val recentlyQueued = mutableMapOf<String, Long>()
    private var active: Presentation? = null
    private var startedAt = 0L

    fun onBattleMessages(messages: List<Component>) {
        messages.forEach { message ->
            val contents = message.contents as? TranslatableContents ?: return@forEach
            val type = GimmickType.fromMessageKey(contents.key) ?: return@forEach
            if (!type.isEnabled()) return@forEach

            val pokemonName = contents.args.firstOrNull().toComponent()
            val pokemonId = findActivePokemonId(pokemonName.string)
            enqueue(type, pokemonName, pokemonId)
        }
    }

    fun tick() {
        recentlyQueued.entries.removeIf { elapsedSince(it.value) > DEDUPE_MS }
        val screen = Minecraft.getInstance().screen
        if (screen !is BattleGUI && screen !is CinematicTestScreen) {
            clear()
            return
        }

        if (active == null && queue.isNotEmpty()) startNext()
        if (active != null && elapsedMs() >= DURATION_MS) finishCurrent()
    }

    fun isPlaying(): Boolean = active != null

    fun stopTest() = clear()

    fun debugPlay(kind: String, pokemonId: String? = null): Boolean {
        val screen = Minecraft.getInstance().screen
        if (screen !is BattleGUI && screen !is CinematicTestScreen) return false
        val type = GimmickType.fromDebugName(kind) ?: return false

        val debugEntity = createDebugPokemon(type, pokemonId) ?: return false
        enqueue(
            type,
            debugEntity.name,
            null,
            debugEntity,
        )
        return true
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun onScreenRender(event: ScreenEvent.Render.Post) {
        if ((event.screen is BattleGUI || event.screen is CinematicTestScreen) && active != null) {
            render(event.guiGraphics)
        }
    }

    @SubscribeEvent
    fun onScreenClosing(event: ScreenEvent.Closing) {
        if (event.screen is BattleGUI || event.screen is CinematicTestScreen) clear()
    }

    private fun enqueue(
        type: GimmickType,
        pokemonName: Component,
        pokemonId: UUID?,
        debugEntity: PokemonEntity? = null,
    ) {
        val key = "${type.name}:${pokemonId ?: pokemonName.string.lowercase()}"
        val now = System.nanoTime()
        if (recentlyQueued[key]?.let { elapsedSince(it) <= DEDUPE_MS } == true) return

        recentlyQueued[key] = now
        queue.addLast(
            Presentation(type, pokemonName.copy(), pokemonId, debugEntity, findTrainerId(pokemonId)),
        )
        if (active == null) startNext()
    }

    private fun render(graphics: GuiGraphics) {
        val presentation = active ?: return
        val elapsed = elapsedMs()
        val width = graphics.guiWidth()
        val height = graphics.guiHeight()
        val enter = ProceduralDraw.easeOutCubic(elapsed.toFloat() / ENTER_MS)
        val exit = ((DURATION_MS - elapsed).toFloat() / EXIT_MS).coerceIn(0f, 1f)
        val alpha = min(enter, exit)
        val reveal = ProceduralDraw.easeOutBack((elapsed - POKEMON_REVEAL_START_MS) / POKEMON_REVEAL_MS.toFloat())
        val scene = presentation.type.scene

        val resolvedPokemon = findPokemonEntity(presentation)
        val isGigantamax = presentation.type == GimmickType.DYNAMAX && resolvedPokemon?.aspects?.contains("gmax") == true
        val bannerStyle = when (scene) {
            CinematicEffects.Scene.MEGA -> CinematicEffects.BannerStyle.MEGA
            CinematicEffects.Scene.DYNAMAX -> CinematicEffects.BannerStyle.DYNAMAX
            CinematicEffects.Scene.Z_MOVE -> CinematicEffects.BannerStyle.Z_MOVE
            else -> CinematicEffects.BannerStyle.TERA
        }

        graphics.pose().pushPose()
        try {
            graphics.pose().translate(0f, 0f, 880f)
            CinematicEffects.withImpactShake(graphics, scene, elapsed) {
                CinematicEffects.backdrop(graphics, scene, elapsed, alpha, isGigantamax)
                val pokemon = if (reveal > 0f) resolvedPokemon else null
                if (pokemon != null) {
                    renderPokemon(graphics, width, height, elapsed, reveal, exit, presentation.type, pokemon)
                    tickPokemonAnimation(presentation, elapsed)
                    updatePokemonAnimation(presentation, elapsed)
                }
                renderTrainer(graphics, width, height, elapsed, presentation)
                updateTrainerAnimation(presentation, elapsed)
                CinematicEffects.foreground(graphics, scene, elapsed, alpha, isGigantamax)
                val captionAlpha = alpha * ProceduralDraw.easeOutCubic(
                    ((elapsed - POKEMON_REVEAL_START_MS - 80L) / 340f).coerceIn(0f, 1f),
                )
                val titleKey = if (isGigantamax) {
                    "cinematic.cobblemoncinematics.gigantamax"
                } else presentation.type.translationKey
                CinematicEffects.banner(
                    graphics = graphics,
                    style = bannerStyle,
                    centerXNorm = 0.5f,
                    widthNorm = 0.46f,
                    title = presentation.pokemonName,
                    subtitle = Component.translatable(titleKey),
                    opacity = captionAlpha,
                    elapsed = elapsed,
                    centerYNorm = 0.871f,
                    heightPx = 72f,
                )
            }
            CinematicEffects.transition(graphics, scene, elapsed, DURATION_MS, POKEMON_REVEAL_START_MS, 5_040L)
        } finally {
            graphics.pose().popPose()
        }
    }

    private fun updateTrainerAnimation(presentation: Presentation, elapsed: Long) {
        if (elapsed !in TRAINER_VICTORY_START_MS..TRAINER_RETREAT_START_MS) return
        // The native NPC win animation is stateful and must be queued after the first render
        // has selected the model. The local player has no Cobblemon poser; its victory pose is
        // driven statelessly in renderTrainer instead.
        val trainer = findTrainerEntity(presentation) ?: return
        if (trainer !is NPCEntity) return
        val delegate = trainer.delegate as? NPCClientDelegate
        if (delegate?.currentModel == null) return
        // `win` is a primary animation in Cobblemon's standard poser, so it is not included in
        // `allActiveAnimations`. Re-queuing based on that list would reset the animation every
        // render frame and leave the player in its first pose.
        if (!presentation.trainerAnimationStarted) {
            trainer.playAnimation(NPCEntity.WIN_ANIMATION, emptyList())
            presentation.trainerAnimationStarted = true
        }
    }

    /**
     * Advances the Pokemon's render animation while the cinematic is on screen. During a battle
     * the game deliberately skips [PokemonClientDelegate.tick] for battling Pokemon on the client
     * (PokemonEntity.tick only ticks the delegate when not battling), which is why the model renders
     * statically after mega/dynamax/tera. A client-only test entity never ticks on its own, so both
     * cases need this manual tick at Minecraft's simulation rate.
     */
    private fun tickPokemonAnimation(presentation: Presentation, elapsed: Long) {
        if (elapsed < POKEMON_REVEAL_START_MS) return
        val pokemon = findPokemonEntity(presentation) ?: return
        val delegate = pokemon.delegate as? PokemonClientDelegate ?: return
        // Advance the animation (and fire its sound_effects keyframes, e.g. the cry) at Minecraft's
        // simulation rate. The head orientation comes from the selected battle pose; no
        // look-control target is needed because cinematic entities use a fixed inventory angle.
        if (elapsed - presentation.lastPokemonTickMs >= 50L) {
            delegate.tick(pokemon)
            presentation.lastPokemonTickMs = elapsed
        }
    }

    private fun updatePokemonAnimation(presentation: Presentation, elapsed: Long) {
        if (elapsed < POKEMON_CRY_START_MS) return
        val pokemon = findPokemonEntity(presentation) ?: return
        val delegate = (pokemon.delegate as? PokemonClientDelegate)
        // PosableState rejects animations until the renderer has selected a model. The
        // entity is rendered before this method, so this check makes the trigger reliable.
        if (delegate?.currentModel == null) return
        if (!presentation.pokemonAnimationStarted) {
            // Resolve `cry` through the active pose so namedAnimations.cry is selected. This is
            // where Cobblemon's battle-standing poser maps the cry to battle_cry; calling the
            // delegate's generic cry provider bypasses that pose-specific mapping.
            val animation = runCatching {
                delegate.currentModel?.getAnimation(delegate, "cry", delegate.runtime)
            }.getOrNull()
            when (animation) {
                is PrimaryAnimation -> delegate.addPrimaryAnimation(animation)
                is ActiveAnimation -> delegate.addActiveAnimation(animation) {}
                null -> {
                    // Some form-specific posers (e.g. Gigantamax Gengar) omit the cry track.
                    val species = pokemon.pokemon.species.resourceIdentifier
                    val sound = ResourceLocation.fromNamespaceAndPath(species.namespace, "pokemon.${species.path}.cry")
                    if (Minecraft.getInstance().soundManager.getSoundEvent(sound) != null) {
                        CinematicSoundPlayer.play(sound.toString())
                    }
                }
            }
            presentation.pokemonAnimationStarted = true
        }
        // The cry sound is played by the animation itself via its sound_effects keyframe, so it
        // stays in sync with the roar instead of being fired a second time out of sync.
    }

    /**
     * Renders the trainer. Real Cobblemon NPCs go through Cobblemon's own renderer and receive
     * the native `win` animation. The local player is drawn through the vanilla player renderer
     * instead of an NPC proxy, so the cinematic keeps the player's real skin texture and every
     * registered cosmetic layer (Accessories, capes, armour, ...) for free. Players are posed in
     * a fixed victory stance, NPCs keep the Cobblemon `win` animation.
     */
    private fun renderTrainer(
        graphics: GuiGraphics,
        width: Int,
        height: Int,
        elapsed: Long,
        presentation: Presentation,
    ) {
        val trainer = findTrainerEntity(presentation) ?: return
        val rise = ProceduralDraw.easeOutCubic((elapsed.toFloat() / TRAINER_RISE_MS).coerceIn(0.0f, 1.0f))
        val retreat = ProceduralDraw.easeInOutCubic(
            ((elapsed - TRAINER_RETREAT_START_MS).toFloat() / TRAINER_RETREAT_MS).coerceIn(0.0f, 1.0f),
        )
        val visibility = (rise * (1.0f - retreat)).coerceIn(0.0f, 1.0f)
        if (visibility <= 0.001f) return

        val offsetY = ((1.0f - rise + retreat) * height * 0.78f).roundToInt()
        val fittedScale = min(
            width * 0.62f / trainer.bbWidth.coerceAtLeast(0.35f),
            height * 0.55f / trainer.bbHeight.coerceAtLeast(0.6f),
        ).roundToInt().coerceAtLeast(1)
        val modelScale = (min(width, height) * 0.34f).roundToInt().coerceAtMost(fittedScale)
        val renderScale = (modelScale * visibility).roundToInt().coerceAtLeast(1)

        graphics.pose().pushPose()
        graphics.pose().translate(0.0f, offsetY.toFloat(), 240.0f)
        RenderSystem.disableDepthTest()
        if (trainer is AbstractClientPlayer) {
            renderVictoryPosePlayer(graphics, width, height, renderScale, trainer)
        } else {
            renderTrainerEntity(graphics, width, height, renderScale, trainer)
        }
        RenderSystem.enableDepthTest()
        graphics.pose().popPose()
    }

    /**
     * Draws the local player through the vanilla player renderer in a fixed victory pose. The
     * renderer's model is temporarily swapped for a [VictoryPosePlayerModel]; skin, held item and
     * every cosmetic layer (Accessories, capes, ...) keep working unchanged because they all read
     * the swapped model from the renderer.
     */
    private fun renderVictoryPosePlayer(
        graphics: GuiGraphics,
        width: Int,
        height: Int,
        scale: Int,
        player: AbstractClientPlayer,
    ) {
        val renderer = Minecraft.getInstance().entityRenderDispatcher.getRenderer(player)
        if (renderer !is LivingEntityRenderer<*, *>) {
            renderTrainerEntity(graphics, width, height, scale, player)
            return
        }
        val victoryModel = victoryModel(player.skin.model == PlayerSkin.Model.SLIM)
        val originalModel = runCatching {
            val current = modelField.get(renderer)
            modelField.set(renderer, victoryModel)
            current
        }.getOrNull()
        try {
            renderTrainerEntity(graphics, width, height, scale, player)
        } finally {
            if (originalModel != null) runCatching { modelField.set(renderer, originalModel) }
        }
    }

    private fun renderTrainerEntity(
        graphics: GuiGraphics,
        width: Int,
        height: Int,
        scale: Int,
        entity: LivingEntity,
    ) {
        InventoryScreen.renderEntityInInventoryFollowsAngle(
            graphics,
            width / 4,
            0,
            width * 3 / 4,
            height,
            scale,
            -0.04f,
            0.28f,
            -0.04f,
            entity,
        )
    }

    private fun renderPokemon(
        graphics: GuiGraphics,
        width: Int,
        height: Int,
        elapsed: Long,
        reveal: Float,
        exit: Float,
        type: GimmickType,
        entity: PokemonEntity,
    ) {
        // The Pokemon stays hidden until its own reveal phase begins after the trainer.
        if (reveal <= 0.0f) return
        val available = min(width, height).toFloat()
        val entityHeight = entity.bbHeight.coerceAtLeast(0.35f)
        val small = entityHeight < 1f
        val gigantamax = type == GimmickType.DYNAMAX && "gmax" in entity.aspects
        // Older Mega Showdown releases use the regular Gengar hitbox for the same Gmax geometry.
        val framingHeight = if (gigantamax && entity.pokemon.species.resourceIdentifier.path == "gengar") {
            max(entityHeight, 6.3f)
        } else entityHeight
        val legacyGengarHitbox = framingHeight > entityHeight
        val typeScale = when {
            legacyGengarHitbox -> 0.51f
            gigantamax -> 0.34f
            type == GimmickType.DYNAMAX -> 0.28f
            small -> 0.48f
            else -> 0.4f
        }
        val center = when {
            small && type != GimmickType.DYNAMAX -> 0.565f
            type == GimmickType.DYNAMAX && !gigantamax -> 0.497f
            else -> 0.467f
        }
        val pulse = if (type == GimmickType.DYNAMAX) 1.0f + sin(elapsed / 170.0).toFloat() * 0.035f else 1.0f
        val scale = (available * typeScale / max(1.0f, framingHeight * 0.62f) * reveal * exit * pulse)
            .roundToInt()
            .coerceAtLeast(1)
        // Keep the entity animation in the renderer's normal coordinate system. The direct
        // renderEntityInInventory overload accepts a complete quaternion, which used to add a
        // second 45-degree pitch on top of the inventory renderer's standard Z rotation. That
        // made animated Pokemon lean as the pose changed. The helper below owns both the camera
        // and entity rotations and restores the entity state after rendering.
        val hitboxCorrection = (framingHeight - entityHeight) * scale / (2f * entity.scale)
        // Keep the feet on the stage while enlarging the older model's reveal shot.
        val legacyLift = if (legacyGengarHitbox) 0.14f * height * reveal * exit * pulse else 0f
        graphics.pose().pushPose()
        try {
            graphics.pose().translate(0f, (center - 0.5f) * height + hitboxCorrection - legacyLift, 0f)
            InventoryScreen.renderEntityInInventoryFollowsAngle(
                graphics, width / 4, 0, width * 3 / 4, height, scale, -0.08f, 0f, 0f, entity,
            )
        } finally {
            graphics.pose().popPose()
        }
    }

    private fun findActivePokemonId(name: String): UUID? {
        val normalizedName = name.trim().lowercase()
        val candidates = CobblemonClient.battle
            ?.sides
            ?.flatMap { it.actors }
            ?.flatMap { it.activePokemon }
            ?.mapNotNull { it.battlePokemon }
            .orEmpty()
        return candidates.firstOrNull { candidate ->
            val candidateName = candidate.displayName.string.trim().lowercase()
            candidateName == normalizedName || normalizedName.contains(candidateName)
        }?.uuid
    }

    private fun findPokemonEntity(presentation: Presentation): PokemonEntity? {
        presentation.debugEntity?.let { return it }
        val real = presentation.sourcePokemon ?: findRealPokemonEntity(presentation)?.also {
            presentation.sourcePokemon = it
        } ?: return presentation.renderProxy
        val aspects = real.aspects - "play_tera"
        // A real battle Pokemon carries the battle LookControl, which pitches its head down at
        // the (missing) target. Render through a temporary client-only proxy that mirrors the
        // species/form/aspects. Follow late aspect packets so the reveal uses the synced form.
        if (presentation.renderProxy == null || presentation.renderAspects != aspects ||
            presentation.renderProxy?.pokemon?.form != real.pokemon.form
        ) {
            presentation.renderProxy = createRenderProxy(real, aspects) ?: real
            presentation.renderAspects = aspects
        }
        return presentation.renderProxy
    }

    private fun findRealPokemonEntity(presentation: Presentation): PokemonEntity? {
        val entities = Minecraft.getInstance().level
            ?.entitiesForRendering()
            ?.filterIsInstance<PokemonEntity>()
            .orEmpty()
        presentation.pokemonId?.let { pokemonId ->
            entities.firstOrNull { it.pokemon.uuid == pokemonId }?.let { return it }
        }
        val normalizedName = presentation.pokemonName.string.trim().lowercase()
        return entities.firstOrNull { entity ->
            val entityName = entity.name.string.trim().lowercase()
            entityName == normalizedName || normalizedName.contains(entityName)
        }
    }

    private fun createRenderProxy(realEntity: PokemonEntity, aspects: Set<String>): PokemonEntity? {
        val level = Minecraft.getInstance().level ?: return null
        return runCatching {
            val tempPokemon = Pokemon().copyFrom(realEntity.pokemon).apply { forcedAspects = aspects }
            PokemonEntity(level, tempPokemon, CobblemonEntities.POKEMON).also { entity ->
                entity.entityData.set(PokemonEntity.ASPECTS, aspects)
                (entity.delegate as? PokemonClientDelegate)?.initialize(entity)
                positionCinematicPokemon(entity)
                // Poser conditions use `in_battle` to select battle-standing and its head base
                // correction. This id never resolves to a server battle and is local to the proxy.
                entity.battleId = UUID.randomUUID()
            }
        }.getOrNull()
    }

    private fun findTrainerEntity(presentation: Presentation): LivingEntity? {
        val clientPlayer = Minecraft.getInstance().player
        val trainerId = presentation.trainerId

        // A realtime presentation supplies the authoritative trainer UUID. The local
        // player is a valid substitute only for that exact UUID because battle screens
        // may remove the player from entitiesForRendering(). Never replace a missing
        // opponent/NPC with the local player: vanilla turn-based battles still need
        // to show the opponent's trainer when its entity is available.
        if (trainerId != null && trainerId != UUID(0L, 0L)) {
            if (clientPlayer?.uuid == trainerId) return clientPlayer
            return Minecraft.getInstance().level
                ?.entitiesForRendering()
                ?.firstOrNull { it.uuid == trainerId && it is LivingEntity } as? LivingEntity
        }

        // A missing/zero trainer UUID is the legacy presentation format. Preserve the
        // original mod behaviour for that format instead of changing turn-based
        // cinematics.
        return clientPlayer
    }

    private fun findTrainerId(pokemonId: UUID?): UUID? {
        if (pokemonId == null) return Minecraft.getInstance().player?.uuid
        return CobblemonClient.battle
            ?.sides
            ?.flatMap { it.actors }
            ?.firstOrNull { actor ->
                actor.activePokemon.any { it.battlePokemon?.uuid == pokemonId } ||
                    actor.pokemon.any { it.uuid == pokemonId }
            }
            ?.uuid
            ?: Minecraft.getInstance().player?.uuid
    }

    private fun createDebugPokemon(type: GimmickType, pokemonId: String?): PokemonEntity? {
        val level = Minecraft.getInstance().level ?: return null
        val defaultSpecies = when (type) {
            GimmickType.MEGA_EVOLUTION -> "lucario"
            GimmickType.DYNAMAX -> "gengar"
            GimmickType.Z_MOVE -> "pikachu"
            GimmickType.TERASTALIZATION -> "eevee"
        }
        val species = pokemonId
            ?.let { ResourceLocation.tryParse(it) }
            ?.let { runCatching { PokemonSpecies.getByIdentifier(it) }.getOrNull() }
            ?: PokemonSpecies.getByName(defaultSpecies)
        if (species == null) return null
        val pokemon = Pokemon().apply {
            this.species = species
            this.level = 50
            forcedAspects = when (type) {
                GimmickType.MEGA_EVOLUTION -> setOf("mega")
                GimmickType.DYNAMAX -> if (pokemonId == null) setOf("gmax") else setOf("msd:dmax")
                GimmickType.TERASTALIZATION -> setOf("msd:tera_normal")
                GimmickType.Z_MOVE -> emptySet()
            }
        }
        return PokemonEntity(level, pokemon, CobblemonEntities.POKEMON).also { entity ->
            entity.entityData.set(PokemonEntity.ASPECTS, pokemon.aspects)
            (entity.delegate as? PokemonClientDelegate)?.initialize(entity)
            positionCinematicPokemon(entity)
            // Keep debug entities on the same battle pose path as real gimmick presentations.
            entity.battleId = UUID.randomUUID()
        }
    }

    /**
     * Bedrock sound keyframes use the entity's world position for positional playback. Temporary
     * cinematic entities are never added to the level and otherwise remain at (0, 0, 0), which
     * makes the cry inaudible when the player is elsewhere in the world.
     */
    private fun positionCinematicPokemon(entity: PokemonEntity) {
        Minecraft.getInstance().player?.let { player ->
            entity.setPos(player.x, player.y, player.z)
        }
    }

    private fun Any?.toComponent(): Component = when (this) {
        is Component -> copy()
        null -> Component.empty()
        else -> Component.literal(toString())
    }

    private fun startNext() {
        active = queue.pollFirst() ?: return
        startedAt = System.nanoTime()
        active?.let { presentation ->
            CinematicSoundPlayer.playSequence(GIMMICK_SOUND_GROUP, presentation.type.soundCues())
        }
    }

    private fun finishCurrent() {
        active = null
        if (queue.isNotEmpty()) startNext()
    }

    private fun clear() {
        queue.clear()
        active = null
        recentlyQueued.clear()
        CinematicSoundPlayer.cancel(GIMMICK_SOUND_GROUP)
    }

    private fun elapsedMs(): Long = (System.nanoTime() - startedAt) / 1_000_000L

    private fun elapsedSince(timestamp: Long): Long = (System.nanoTime() - timestamp) / 1_000_000L

    private data class Presentation(
        val type: GimmickType,
        val pokemonName: Component,
        val pokemonId: UUID?,
        val debugEntity: PokemonEntity? = null,
        val trainerId: UUID? = null,
        var trainerAnimationStarted: Boolean = false,
        var pokemonAnimationStarted: Boolean = false,
        var lastPokemonTickMs: Long = -50L,
        var renderProxy: PokemonEntity? = null,
        var renderAspects: Set<String>? = null,
        var sourcePokemon: PokemonEntity? = null,
    )

    private enum class GimmickType(
        val translationKey: String,
        val scene: CinematicEffects.Scene,
        val soundId: String,
        val soundVolume: Float,
        val soundPitch: Float,
    ) {
        MEGA_EVOLUTION(
            "cinematic.cobblemoncinematics.mega_evolution",
            CinematicEffects.Scene.MEGA,
            "cobblemon:evolution.full",
            0.92f,
            1.08f,
        ),
        DYNAMAX(
            "cinematic.cobblemoncinematics.dynamax",
            CinematicEffects.Scene.DYNAMAX,
            "minecraft:block.beacon.activate",
            0.9f,
            0.68f,
        ),
        Z_MOVE(
            "cinematic.cobblemoncinematics.z_move",
            CinematicEffects.Scene.Z_MOVE,
            "minecraft:block.amethyst_block.chime",
            0.82f,
            1.35f,
        ),
        TERASTALIZATION(
            "cinematic.cobblemoncinematics.terastalization",
            CinematicEffects.Scene.TERA,
            "cobblemon:evolution.notification",
            0.88f,
            1.18f,
        ),
        ;

        fun isEnabled(): Boolean = when (this) {
            MEGA_EVOLUTION -> ClientConfig.megaEvolutionCinematic.get()
            DYNAMAX -> ClientConfig.dynamaxCinematic.get()
            Z_MOVE -> ClientConfig.zMoveCinematic.get()
            TERASTALIZATION -> ClientConfig.terastalizationCinematic.get()
        }

        fun soundCues(): List<CinematicSoundPlayer.Cue> {
            val opening = CinematicSoundPlayer.Cue(0L, soundId, soundVolume, soundPitch)
            return when (this) {
                MEGA_EVOLUTION -> listOf(
                    opening,
                    CinematicSoundPlayer.Cue(620L, "minecraft:block.amethyst_block.resonate", 0.9f, 1.28f),
                    CinematicSoundPlayer.Cue(1_260L, "cobblemon:impact.psychic", 1.0f, 0.86f),
                )
                DYNAMAX -> listOf(
                    opening,
                    CinematicSoundPlayer.Cue(420L, "minecraft:block.portal.trigger", 0.72f, 0.62f),
                    CinematicSoundPlayer.Cue(1_280L, "cobblemon:impact.dragon", 1.0f, 0.72f),
                )
                Z_MOVE -> listOf(
                    CinematicSoundPlayer.Cue(0L, "cobblemon:evolution.notification", 1.0f, 1.28f),
                    CinematicSoundPlayer.Cue(180L, "cobblemon:move.swordsdance.actor", 1.05f, 0.82f),
                    CinematicSoundPlayer.Cue(640L, "cobblemon:move.thunderwave.actor", 1.0f, 1.12f),
                    CinematicSoundPlayer.Cue(980L, "minecraft:block.amethyst_block.resonate", 1.0f, 1.34f),
                    CinematicSoundPlayer.Cue(1_360L, "cobblemon:impact.fairy", 1.15f, 0.82f),
                )
                TERASTALIZATION -> listOf(
                    opening,
                    CinematicSoundPlayer.Cue(560L, "minecraft:block.amethyst_block.resonate", 1.0f, 1.38f),
                    CinematicSoundPlayer.Cue(1_240L, "cobblemon:impact.ice", 0.9f, 1.12f),
                )
            }
        }

        companion object {
            fun fromDebugName(name: String): GimmickType? = when (name.lowercase()) {
                "mega", "mega_evolution" -> MEGA_EVOLUTION
                "dynamax" -> DYNAMAX
                "zmove", "z_move", "z-power" -> Z_MOVE
                "tera", "terastalization", "terastallization" -> TERASTALIZATION
                else -> null
            }

            fun fromMessageKey(key: String): GimmickType? = when (key) {
                "cobblemon.battle.mega" -> MEGA_EVOLUTION
                "cobblemon.battle.start.dynamax" -> DYNAMAX
                "cobblemon.battle.zpower" -> Z_MOVE
                "cobblemon.battle.terastallize" -> TERASTALIZATION
                else -> null
            }
        }
    }

    private const val GIMMICK_SOUND_GROUP = "mega_showdown_gimmick"
}

/**
 * A vanilla [PlayerModel] that locks the arms into a fixed victory pose after the normal
 * [PlayerModel.setupAnim] pass. Used for the cinematic player so the pose does not depend on the
 * Cobblemon NPC poser (which cannot drive the vanilla model, nor carry the player's cosmetics).
 */
private class VictoryPosePlayerModel(root: ModelPart, slim: Boolean) :
    PlayerModel<AbstractClientPlayer>(root, slim) {

    override fun setupAnim(
        entity: AbstractClientPlayer,
        limbSwing: Float,
        limbSwingAmount: Float,
        ageInTicks: Float,
        netHeadYaw: Float,
        headPitch: Float,
    ) {
        super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch)
        // Left arm raised ~80° above horizontal (nearly overhead); right arm extended 30°
        // backward and abducted 30° outward.
        leftArm.xRot = LEFT_ARM_RAISED_X
        leftArm.yRot = 0.0f
        leftArm.zRot = 0.0f
        rightArm.xRot = RIGHT_ARM_BACK_X
        rightArm.yRot = 0.0f
        rightArm.zRot = RIGHT_ARM_OUT_Z
        leftSleeve.copyFrom(leftArm)
        rightSleeve.copyFrom(rightArm)
    }

    companion object {
        private val LEFT_ARM_RAISED_X = Math.toRadians(-170.0).toFloat()
        private val RIGHT_ARM_BACK_X = Math.toRadians(30.0).toFloat()
        private val RIGHT_ARM_OUT_Z = Math.toRadians(30.0).toFloat()
    }
}

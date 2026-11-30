package com.p1nero.cceib.client.battle

import com.p1nero.cceib.api.CinematicState

import com.cobblemon.mod.common.client.CobblemonClient
import com.cobblemon.mod.common.CobblemonEntities
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies
import com.cobblemon.mod.common.client.entity.PokemonClientDelegate
import com.cobblemon.mod.common.client.battle.ClientBattle
import com.cobblemon.mod.common.client.battle.ClientBattleActor
import com.cobblemon.mod.common.client.gui.battle.BattleGUI
import com.cobblemon.mod.common.entity.npc.NPCEntity
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity
import com.cobblemon.mod.common.pokemon.Pokemon
import com.cobblemon.mod.common.client.render.models.blockbench.animation.ActiveAnimation
import com.cobblemon.mod.common.client.render.models.blockbench.animation.PrimaryAnimation
import com.p1nero.cceib.client.CinematicTestScreen
import com.p1nero.cceib.client.audio.CinematicSoundPlayer
import com.p1nero.cceib.client.render.CinematicEffects
import com.p1nero.cceib.client.render.ProceduralDraw
import com.p1nero.cceib.config.ClientConfig
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.ItemStack
import net.neoforged.bus.api.EventPriority
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.neoforge.client.event.ScreenEvent
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent
import java.util.UUID
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object BattleIntroController {
    private const val DURATION_MS = 2_500L
    private const val PLAYER_POKEMON_CRY_START_MS = 1_280L
    private val delayedSounds = mutableListOf<SoundInstance>()
    private var active: Intro? = null
    private var lastBattleId: UUID? = null

    @SubscribeEvent
    fun onScreenOpening(event: ScreenEvent.Opening) {
        if (event.newScreen !is BattleGUI) return
        val battle = CobblemonClient.battle ?: return
        if (!battle.isPvW && !ClientConfig.battleIntros.get()) return
        beginIntro(battle)
    }

    fun debugReplay(): Boolean {
        val battle = CobblemonClient.battle ?: return false
        if (Minecraft.getInstance().screen !is BattleGUI || !ClientConfig.battleIntros.get() || battle.isPvW) return false
        return beginIntro(battle, force = true)
    }

    fun debugStandalone(wild: Boolean = false, pokemonId: String? = null): Boolean {
        val player = Minecraft.getInstance().player ?: return false
        val level = Minecraft.getInstance().level ?: return false
        val species = pokemonId?.let(ResourceLocation::tryParse)?.let(PokemonSpecies::getByIdentifier)
            ?: PokemonSpecies.getByName(if (wild) "mewtwo" else "lucario")
        val example = species?.let {
            val pokemon = Pokemon().apply { this.species = it }
            PokemonEntity(level, pokemon, CobblemonEntities.POKEMON).also { entity ->
                (entity.delegate as? PokemonClientDelegate)?.initialize(entity)
                entity.setPos(player.x, player.y, player.z)
            }
        }
        if (wild && example == null) return false
        val opponent = if (wild) example ?: return false else player
        active = Intro(
            listOf(ParticipantPresentation(opponent.uuid, opponent.name)),
            System.nanoTime(),
            isWild = wild,
            debugOpponent = if (wild) opponent else null,
            debugAlly = if (wild) null else example,
        )
        delayedSounds.clear()
        playIntroAudio(isWild = wild)
        return true
    }

    fun stopTest() {
        if (active != null) finish()
    }

    private fun beginIntro(battle: ClientBattle, force: Boolean = false): Boolean {
        if (!force && battle.battleId == lastBattleId) return false
        lastBattleId = battle.battleId

        val isWild = battle.isPvW
        val opponents = if (isWild) findWildPokemon(battle) else findTrainerPresentations(battle)
        if (opponents.isEmpty()) return false

        active = Intro(
            opponents,
            System.nanoTime(),
            isWild,
            playerPokemonId = battle.sides.flatMap { it.actors }.firstOrNull { it.uuid == Minecraft.getInstance().player?.uuid }
                ?.activePokemon?.firstNotNullOfOrNull { it.battlePokemon?.uuid },
        )
        delayedSounds.clear()
        playIntroAudio(isWild)
        CinematicState.refresh()
        return true
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    fun onScreenRender(event: ScreenEvent.Render.Post) {
        if (event.screen !is BattleGUI && event.screen !is CinematicTestScreen) return
        val intro = active ?: return
        val elapsed = intro.elapsedMs()
        if (elapsed >= DURATION_MS) {
            finish()
            return
        }
        render(event.guiGraphics, intro, elapsed)
    }

    @SubscribeEvent
    fun onMousePressed(event: ScreenEvent.MouseButtonPressed.Pre) {
        if (event.screen is BattleGUI && active != null) {
            event.isCanceled = true
        }
    }

    @SubscribeEvent
    fun onKeyPressed(event: ScreenEvent.KeyPressed.Pre) {
        if (event.screen is BattleGUI && active != null) {
            event.isCanceled = true
        }
    }

    @SubscribeEvent
    fun onScreenClosing(event: ScreenEvent.Closing) {
        if (event.screen is BattleGUI && active != null) {
            finish()
        }
    }

    @SubscribeEvent
    fun onSound(event: PlaySoundEvent) {
        if (
            active == null ||
            CinematicSoundPlayer.isDispatching() ||
            !ClientConfig.delayBattleIntroSounds.get()
        ) return
        val path = event.originalSound.location.path.lowercase()
        // The intro owns the cry cue. Let that sound play at its animation keyframe instead
        // of moving it into delayedSounds and playing it after the 2.5 s presentation ends.
        if (SOUND_MARKERS.any(path::contains) && !path.contains("cry")) {
            delayedSounds += event.originalSound
            event.sound = null
        }
    }

    private fun render(graphics: GuiGraphics, intro: Intro, elapsed: Long) {
        val minecraft = Minecraft.getInstance()
        val width = graphics.guiWidth()
        val height = graphics.guiHeight()
        val enter = ProceduralDraw.easeOutCubic(elapsed / 560f)
        val exit = ((DURATION_MS - elapsed) / 500f).coerceIn(0f, 1f)
        val alpha = min(enter, exit)
        val scene = if (intro.isWild) CinematicEffects.Scene.WILD else CinematicEffects.Scene.VS
        val titleAlpha = alpha * ProceduralDraw.easeOutCubic((elapsed - 240L) / 420f)
        val count = intro.opponents.size

        graphics.pose().pushPose()
        try {
            graphics.pose().translate(0f, 0f, 700f)
            CinematicEffects.withImpactShake(graphics, scene, elapsed) {
                CinematicEffects.backdrop(graphics, scene, elapsed, alpha)

                // Trainer battles show the actual player on the left. The player's active Pokémon
                // is used only for the synchronized cry cue below, not as the left-side opponent.
                val ally = if (intro.isWild) null else minecraft.player
                ally?.let {
                    val slide = ((1f - ProceduralDraw.easeOutBack(elapsed / 700f)) * width * 0.52f).roundToInt()
                    renderParticipant(graphics, width / 24 - slide, width / 2 - slide, (height * 0.96f).roundToInt(),
                        (min(width, height) * 0.39f * exit).roundToInt(), 0f, elapsed, it, useTrainerPose = false)
                }
                intro.opponents.forEachIndexed { index, presentation ->
                    val localElapsed = elapsed - index * DOUBLE_INTRO_STAGGER_MS
                    val opponent = (intro.debugOpponent ?: findParticipantEntity(presentation.entityId, intro.isWild)) ?: return@forEachIndexed
                    if (!intro.isWild && opponent is NPCEntity && localElapsed >= 0L && !presentation.ballAnimationStarted) {
                        opponent.playAnimation(
                            NPCEntity.SEND_OUT_ANIMATION,
                            listOf("v.actioning_pokemon_ball='cobblemon:poke_ball';"),
                        )
                        presentation.ballAnimationStarted = true
                    }
                    val entrance = ProceduralDraw.easeOutBack((localElapsed - 80L) / 680f)
                    val slide = ((1f - entrance) * width * 0.56f).roundToInt()
                    val poseBeat = if (!intro.isWild && localElapsed in 1_000L..1_800L) {
                        sin((localElapsed - 1_000L) / 800.0 * PI).toFloat()
                    } else 0f
                    val groupLeft = if (intro.isWild) width / 8 else width / 2
                    val groupRight = if (intro.isWild) width * 7 / 8 else width
                    val lane = (groupRight - groupLeft) / count
                    val modelLeft = groupLeft + index * lane
                    if (localElapsed >= 0L && exit > 0f) {
                        val soloWild = intro.isWild && count == 1
                        val offset = if (soloWild) 0 else slide
                        val size = (if (count == 1) 0.47f else 0.34f) + poseBeat * 0.04f
                        val reveal = if (soloWild) entrance else 1f
                        renderParticipant(graphics, modelLeft + offset, modelLeft + lane + offset, (height * 0.94f).roundToInt(),
                            (min(width, height) * size * exit * reveal).roundToInt(),
                            poseBeat, localElapsed, opponent, useTrainerPose = !intro.isWild)
                    }
                }

                if (!intro.isWild) {
                    tickPlayerPokemonCry(intro, elapsed)
                }

                CinematicEffects.foreground(graphics, scene, elapsed, alpha)

                if (intro.isWild) {
                    val names = Component.empty()
                    intro.opponents.forEachIndexed { i, opponent ->
                        if (i != 0) names.append(" / ")
                        names.append(opponent.name)
                    }
                    val wildBannerAlpha = alpha * ProceduralDraw.easeOutCubic(((elapsed - 820L) / 360f).coerceIn(0f, 1f))
                    CinematicEffects.banner(
                        graphics = graphics,
                        style = CinematicEffects.BannerStyle.WILD,
                        centerXNorm = 0.5f,
                        widthNorm = 0.55f,
                        title = Component.translatable("cinematic.cobblemoncinematics.wild_encounter", names),
                        subtitle = null,
                        opacity = wildBannerAlpha,
                        elapsed = elapsed,
                        centerYNorm = 0.871f,
                        heightPx = 74f,
                    )
                } else {
                    CinematicEffects.vsMark(graphics, elapsed, alpha)
                    val bannerSlide = (1f - ProceduralDraw.easeOutCubic(((elapsed - 300L) / 400f).coerceIn(0f, 1f))) * 0.05f
                    ally?.let {
                        CinematicEffects.banner(
                            graphics = graphics,
                            style = CinematicEffects.BannerStyle.VS_LEFT,
                            centerXNorm = 0.221f - bannerSlide,
                            widthNorm = 0.31f,
                            title = it.displayName ?: it.name,
                            subtitle = null,
                            opacity = titleAlpha,
                            elapsed = elapsed,
                            centerYNorm = 0.871f,
                            heightPx = 66f,
                        )
                    }
                    val names = Component.empty()
                    intro.opponents.forEachIndexed { i, opponent ->
                        if (i != 0) names.append(" / ")
                        names.append(opponent.name)
                    }
                    CinematicEffects.banner(
                        graphics = graphics,
                        style = CinematicEffects.BannerStyle.VS_RIGHT,
                        centerXNorm = 0.779f + bannerSlide,
                        widthNorm = 0.31f,
                        title = names,
                        subtitle = null,
                        opacity = titleAlpha,
                        elapsed = elapsed,
                        centerYNorm = 0.871f,
                        heightPx = 66f,
                    )
                }
            }
            CinematicEffects.transition(
                graphics,
                scene,
                elapsed,
                DURATION_MS,
                if (intro.isWild) 850L else 830L,
                if (intro.isWild) 2_060L else 2_040L,
            )
        } finally {
            graphics.pose().popPose()
        }
    }

    private fun tickPlayerPokemonCry(intro: Intro, elapsed: Long) {
        if (elapsed < PLAYER_POKEMON_CRY_START_MS || intro.playerPokemonCryStarted) return
        val pokemon = findParticipantEntity(intro.playerPokemonId, true) as? PokemonEntity ?: return
        val delegate = pokemon.delegate as? PokemonClientDelegate
        val animation = delegate?.currentModel?.let {
            runCatching { it.getAnimation(delegate, "cry", delegate.runtime) }.getOrNull()
        }
        when (animation) {
            is PrimaryAnimation -> delegate?.addPrimaryAnimation(animation)
            is ActiveAnimation -> delegate?.addActiveAnimation(animation) {}
            null -> pokemon.cry()
        }
        intro.playerPokemonCryStarted = true
    }

    private fun findOpponents(battle: ClientBattle): List<ClientBattleActor> {
        val playerId = Minecraft.getInstance().player?.uuid ?: return emptyList()
        val playerSide = battle.sides.firstOrNull { side -> side.actors.any { it.uuid == playerId } }
        // An actor represents a trainer/entity, while activePokemon represents that trainer's
        // individual send-outs. In multiplayer doubles the same actor can therefore appear more
        // than once in packets; use the actor UUID so one trainer never becomes two intro panels.
        return battle.sides.firstOrNull { it !== playerSide }
            ?.actors
            .orEmpty()
            .distinctBy { it.uuid }
    }

    private fun findTrainerPresentations(battle: ClientBattle): List<ParticipantPresentation> =
        findOpponents(battle)
            .mapNotNull { opponent ->
                val entity = findEntity(opponent.uuid)
                val npcIdentifier = (entity as? NPCEntity)?.resourceIdentifier
                if (entity == null && !BattleIntroFilters.allowsNpc(null)) return@mapNotNull null
                if (entity is NPCEntity && !BattleIntroFilters.allowsNpc(npcIdentifier)) return@mapNotNull null

                val opponentName = entity?.displayName?.copy()
                    ?: opponent.displayName.copy()
                ParticipantPresentation(
                    opponent.uuid,
                    opponentName,
                )
            }
            .take(MAX_RENDERED_TRAINERS)

    private fun findWildPokemon(battle: ClientBattle): List<ParticipantPresentation> {
        val activePokemon = findOpponents(battle)
            .flatMap { it.activePokemon }
            .mapNotNull { it.battlePokemon }
            .distinctBy { it.uuid }
            .filter { BattleIntroFilters.allowsPokemon(it.species.resourceIdentifier) }
            .take(MAX_RENDERED_TRAINERS)
            .map { pokemon ->
                val pokemonName = pokemon.displayName
                ParticipantPresentation(
                    pokemon.uuid,
                    pokemonName.copy(),
                )
            }
        if (activePokemon.isNotEmpty()) return activePokemon

        return findOpponents(battle)
            .flatMap { it.pokemon }
            .distinctBy { it.uuid }
            .filter { BattleIntroFilters.allowsPokemon(it.species.resourceIdentifier) }
            .take(MAX_RENDERED_TRAINERS)
            .map { pokemon ->
                val pokemonName = pokemon.nickname ?: pokemon.species.translatedName
                ParticipantPresentation(
                    pokemon.uuid,
                    pokemonName.copy(),
                )
            }
    }

    private fun findEntity(uuid: UUID): LivingEntity? = Minecraft.getInstance().level
        ?.entitiesForRendering()
        ?.firstOrNull { it.uuid == uuid && it is LivingEntity } as? LivingEntity

    private fun findParticipantEntity(uuid: UUID?, isWild: Boolean): LivingEntity? {
        if (uuid == null) return null
        if (!isWild) return findEntity(uuid)
        return Minecraft.getInstance().level
            ?.entitiesForRendering()
            ?.filterIsInstance<PokemonEntity>()
            ?.firstOrNull { it.pokemon.uuid == uuid }
    }

    private fun renderParticipant(
        graphics: GuiGraphics,
        left: Int,
        right: Int,
        height: Int,
        modelScale: Int,
        poseBeat: Float,
        elapsed: Long,
        participant: LivingEntity,
        useTrainerPose: Boolean,
    ) {
        val availableWidth = (right - left).coerceAtLeast(1)
        val availableHeight = height.coerceAtLeast(1)
        val fittedScale = min(
            availableWidth * 0.72f / participant.bbWidth.coerceAtLeast(0.35f),
            availableHeight * 0.72f / participant.bbHeight.coerceAtLeast(0.6f),
        ).roundToInt().coerceAtLeast(1)
        val finalScale = min(modelScale, fittedScale).coerceAtLeast(1)
        val originalHand = participant.mainHandItem
        val originalAttackAnim = participant.attackAnim
        val originalOldAttackAnim = participant.oAttackAnim
        try {
            if (useTrainerPose && participant !is NPCEntity && elapsed <= 1_450L) {
                participant.setItemInHand(InteractionHand.MAIN_HAND, ItemStack(POKE_BALL_ITEM))
                participant.attackAnim = poseBeat
                participant.oAttackAnim = poseBeat
            }
            InventoryScreen.renderEntityInInventoryFollowsAngle(
                graphics,
                left,
                0,
                right,
                height,
                finalScale,
                -0.04f + poseBeat * 0.03f,
                0.28f,
                -0.04f,
                participant,
            )
        } finally {
            if (useTrainerPose && participant !is NPCEntity) {
                participant.setItemInHand(InteractionHand.MAIN_HAND, originalHand)
                participant.attackAnim = originalAttackAnim
                participant.oAttackAnim = originalOldAttackAnim
            }
        }
    }

    private fun finish() {
        active = null
        CinematicSoundPlayer.cancel(INTRO_SOUND_GROUP)
        val sounds = delayedSounds.toList()
        delayedSounds.clear()
        sounds.forEach(Minecraft.getInstance().soundManager::play)
    }

    fun isPlaying(): Boolean = active != null

    fun isPlayingWild(): Boolean = active?.isWild == true

    private fun playIntroAudio(isWild: Boolean) {
        val cues = if (isWild) {
            listOf(
                CinematicSoundPlayer.Cue(0L, "cobblemon:move.quickattack.actor", 1.0f, 0.72f),
                CinematicSoundPlayer.Cue(60L, "minecraft:entity.ender_dragon.flap", 0.48f, 1.55f),
                CinematicSoundPlayer.Cue(260L, "minecraft:entity.warden.sonic_boom", 0.46f, 1.6f),
            )
        } else {
            listOf(
                CinematicSoundPlayer.Cue(0L, "cobblemon:move.quickattack.actor", 1.0f, 0.72f),
                CinematicSoundPlayer.Cue(60L, "minecraft:entity.ender_dragon.flap", 0.48f, 1.55f),
                CinematicSoundPlayer.Cue(260L, "minecraft:entity.warden.sonic_boom", 0.46f, 1.6f),
                CinematicSoundPlayer.Cue(610L, "cobblemon:poke_ball.throw", 1.25f, 0.9f),
                CinematicSoundPlayer.Cue(820L, "cobblemon:poke_ball.trail", 1.05f, 1.08f),
                CinematicSoundPlayer.Cue(1_120L, "cobblemon:poke_ball.send_out", 1.2f, 0.96f),
            )
        }
        CinematicSoundPlayer.playSequence(
            INTRO_SOUND_GROUP,
            cues,
        )
    }

    private data class Intro(
        val opponents: List<ParticipantPresentation>,
        val startTime: Long,
        val isWild: Boolean,
        val playerPokemonId: UUID? = null,
        val debugOpponent: LivingEntity? = null,
        val debugAlly: PokemonEntity? = null,
        var playerPokemonCryStarted: Boolean = false,
    ) {
        fun elapsedMs(): Long = (System.nanoTime() - startTime) / 1_000_000L
    }

    private data class ParticipantPresentation(
        val entityId: UUID,
        val name: Component,
        var ballAnimationStarted: Boolean = false,
    )

    private val SOUND_MARKERS = listOf("pokeball", "poke_ball", "cry", "send", "spawn")
    private const val MAX_RENDERED_TRAINERS = 2
    private const val DOUBLE_INTRO_STAGGER_MS = 90L
    private const val INTRO_SOUND_GROUP = "battle_intro"
    private val POKE_BALL_ITEM by lazy {
        BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cobblemon", "poke_ball"))
    }
}

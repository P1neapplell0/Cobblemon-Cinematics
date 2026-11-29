package com.p1nero.cceib.client.battle

import com.cobblemon.mod.common.client.CobblemonClient
import com.cobblemon.mod.common.client.battle.ClientBattleSide
import com.cobblemon.mod.common.client.gui.battle.BattleGUI
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity
import com.p1nero.cceib.client.ClientBootstrap
import com.p1nero.cceib.client.render.ProceduralDraw
import com.p1nero.cceib.config.ClientConfig
import net.minecraft.client.CameraType
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.chat.Component
import net.minecraft.util.Mth
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import net.neoforged.bus.api.EventPriority
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.neoforge.client.event.ScreenEvent
import net.neoforged.neoforge.client.event.ViewportEvent
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.tan

object BattleCameraController {
    private const val SMOOTHING_RATE = 8.0
    private const val COLLISION_RELEASE_RATE = 5.0
    private const val COLLISION_RELEASE_DELAY = 0.15
    private const val CAMERA_RADIUS = 0.22
    private const val WALL_MARGIN = 0.08f
    private const val SHOT_SWAY_DEGREES = 2.2f
    private const val SHOT_SWAY_PITCH = 0.9f
    private const val SHOT_PUSH_DISTANCE = 0.55f
    private const val ENVIRONMENT_UPDATE_INTERVAL = 3

    private var enabledByKey = true
    private var phase = CameraPhase.ORBIT
    private var phaseTicks = 0
    private var attackerEntity: PokemonEntity? = null
    private var targetEntity: PokemonEntity? = null
    private var activeEntities: List<PokemonEntity> = emptyList()
    private var current: CameraTransform? = null
    private var lastFrameNanos = 0L
    private var previousCameraType: CameraType? = null
    private var trackingAvailable = false
    private var collisionDistance: Float? = null
    private var collisionReleaseDelay = 0.0
    private var rendered: CameraTransform? = null
    private var environmentChoice: EnvironmentChoice? = null
    private var environmentUpdateTicks = 0
    private var clearBaseChecks = 0

    fun toggle() {
        enabledByKey = !enabledByKey
        if (!enabledByKey) reset()
        Minecraft.getInstance().player?.displayClientMessage(
            Component.translatable(
                if (enabledByKey) "message.cobblemoncinematics.battle_camera.enabled"
                else "message.cobblemoncinematics.battle_camera.disabled",
            ),
            true,
        )
    }

    @SubscribeEvent
    fun onScreenOpening(event: ScreenEvent.Opening) {
        if (
            event.newScreen is BattleGUI &&
            enabledByKey &&
            ClientConfig.battleCamera.get() &&
            CobblemonClient.battle != null
        ) {
            ensureCinematicPerspective()
        }
    }

    @SubscribeEvent
    fun onScreenClosing(event: ScreenEvent.Closing) {
        if (event.screen is BattleGUI) reset()
    }

    /** Only called from the world render pass, not from cinematic or inventory model previews. */
    @JvmStatic
    fun shouldHideWorldPlayer(entity: Entity, camera: Vec3, partialTick: Float): Boolean {
        if (entity !== Minecraft.getInstance().player) return false
        val transform = currentTransform() ?: return false
        val forward = Vec3.directionFromRotation(transform.pitch, transform.yaw)
        val avatar = entity.boundingBox.move(entity.getPosition(partialTick).subtract(entity.position()))
        return trackedEntities().any { pokemon ->
            val subject = pokemon.boundingBox.move(pokemon.getPosition(partialTick).subtract(pokemon.position()))
            BattleSightlines.avatarBlocks(camera, forward, avatar, subject)
        }
    }

    fun tick() {
        if (!isBattleCameraActive()) {
            reset()
            return
        }

        ensureCinematicPerspective()
        updateBattleEntities()
        phaseTicks++
        when (phase) {
            CameraPhase.ATTACKER -> if (phaseTicks >= 32) changePhase(CameraPhase.TARGET)
            CameraPhase.TARGET -> if (phaseTicks >= 32) changePhase(CameraPhase.ORBIT)
            CameraPhase.ORBIT -> Unit
        }
        if (trackingAvailable && --environmentUpdateTicks <= 0) {
            environmentChoice = selectEnvironmentChoice()
            environmentUpdateTicks = ENVIRONMENT_UPDATE_INTERVAL
        }
        updateOcclusion()
    }

    @SubscribeEvent
    fun onCameraAngles(event: ViewportEvent.ComputeCameraAngles) {
        currentTransform()?.let { transform ->
            event.yaw = transform.yaw
            event.pitch = transform.pitch
            event.roll = 0.0f
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun onScreenRender(event: ScreenEvent.Render.Post) {
        if (
            event.screen !is BattleGUI ||
            !ClientConfig.battleCameraHint.get() ||
            !canToggle() ||
            BattleIntroController.isPlaying()
        ) {
            return
        }

        val graphics = event.guiGraphics
        val minecraft = Minecraft.getInstance()
        val width = graphics.guiWidth()
        val height = graphics.guiHeight()
        val text = Component.translatable(
            "message.cobblemoncinematics.battle_camera.hint",
            ClientBootstrap.battleCameraKeyName(),
        )
        val textWidth = minecraft.font.width(text)
        val centerX = width / 2
        val y = height - max(28, height / 9)
        val padding = 8

        graphics.pose().pushPose()
        graphics.pose().translate(0.0f, 0.0f, 760.0f)
        graphics.fill(
            centerX - textWidth / 2 - padding,
            y - 5,
            centerX + textWidth / 2 + padding,
            y + 14,
            0xB80A0D12.toInt(),
        )
        graphics.fill(
            centerX - textWidth / 2 - padding,
            y - 5,
            centerX + textWidth / 2 + padding,
            y - 3,
            0xFFE9C94A.toInt(),
        )
        ProceduralDraw.drawCenteredScaledString(
            graphics,
            minecraft.font,
            text,
            centerX,
            y,
            0xFFFFFFFF.toInt(),
            (width * 0.82f).roundToInt(),
            1.0f,
        )
        graphics.pose().popPose()
    }

    @JvmStatic
    fun updateForFrame(
        partialTick: Float,
        fallbackPivot: Vec3,
        fallbackYaw: Float,
        fallbackPitch: Float,
    ): CameraTransform? {
        if (!isBattleCameraActive() || !trackingAvailable) return null

        val now = System.nanoTime()
        val deltaSeconds = if (lastFrameNanos == 0L) {
            1.0 / 60.0
        } else {
            ((now - lastFrameNanos) / 1_000_000_000.0).coerceIn(0.0, 0.1)
        }
        lastFrameNanos = now

        val desired = desiredTransform(partialTick) ?: return null

        val previous = current ?: CameraTransform(fallbackPivot, fallbackYaw, fallbackPitch, 0.0f)
        val blend = (1.0 - exp(-SMOOTHING_RATE * deltaSeconds)).toFloat().coerceIn(0.0f, 1.0f)
        val next = CameraTransform(
            previous.pivot.lerp(desired.pivot, blend.toDouble()),
            Mth.rotLerp(blend, previous.yaw, desired.yaw),
            Mth.lerp(blend, previous.pitch, desired.pitch),
            Mth.lerp(blend, previous.distance, desired.distance),
        )
        current = next
        val safeDistance = cameraClearance(next.pivot, next.yaw, next.pitch, next.distance)
        if (pivotInsideBlock(next)) {
            // A midpoint between opponents or an interpolated pivot can itself be inside a wall.
            // Shortening the boom cannot fix that: use the destination shot or leave vanilla in control.
            val destinationDistance = cameraClearance(desired.pivot, desired.yaw, desired.pitch, desired.distance)
            collisionDistance = null
            collisionReleaseDelay = 0.0
            if (pivotInsideBlock(desired)) {
                rendered = null
                return null
            }
            current = desired
            return desired.copy(distance = resolveCollisionDistance(desired.distance, destinationDistance, deltaSeconds))
                .also { rendered = it }
        }
        return next.copy(distance = resolveCollisionDistance(next.distance, safeDistance, deltaSeconds)).also {
            rendered = it
        }
    }

    private fun desiredTransform(partialTick: Float): CameraTransform? {
        val base = baseTransform(partialTick) ?: return null
        val environment = environmentChoice?.takeIf { it.phase == phase } ?: return base
        return base.copy(
            yaw = base.yaw + environment.yawOffset,
            pitch = (base.pitch + environment.pitchOffset).coerceIn(-12.0f, 42.0f),
        )
    }

    private fun baseTransform(partialTick: Float): CameraTransform? {
        val attacker = attackerFocus(partialTick) ?: return null
        val target = targetFocus(partialTick) ?: return null
        val phaseTime = phaseTicks + partialTick
        val phaseProgress = (phaseTime / 32.0f).coerceIn(0.0f, 1.0f)
        val easedProgress = smoothStep(phaseProgress)
        // A restrained breathing motion keeps the shot alive without making the player feel
        // as if the camera is orbiting them. The frequency is deliberately slow and frame-rate
        // independent, like a handheld dolly rather than a turntable.
        val sway = kotlin.math.sin((phaseTime + 10.0f) * 0.055f) * SHOT_SWAY_DEGREES
        val pitchSway = kotlin.math.sin((phaseTime + 4.0f) * 0.047f) * SHOT_SWAY_PITCH
        return when (phase) {
            CameraPhase.ORBIT -> {
                val subjects = activeEntities.ifEmpty { listOfNotNull(attackerEntity, targetEntity) }
                val facing = lookYaw(attacker, target)
                val pitch = 14.0f + pitchSway
                val yaw = Mth.wrapDegrees(facing - 42.0f + sway)
                val center = averageFocus(subjects, partialTick)
                val pivot = BattleSightlines.safeAnchor(center, attacker, target) { pivotInsideBlock(it, yaw, pitch) }
                CameraTransform(
                    pivot,
                    yaw,
                    pitch,
                    framingDistance(subjects, pivot, 4.5f, 24.0f),
                )
            }
            CameraPhase.ATTACKER -> CameraTransform(
                attacker,
                Mth.rotLerp(easedProgress, lookYaw(attacker, target) - 48.0f, lookYaw(attacker, target) - 30.0f) + sway.toFloat(),
                Mth.lerp(easedProgress, 10.0f, 7.0f) + pitchSway.toFloat(),
                framingDistance(listOfNotNull(attackerEntity), attacker, 2.75f, 16.0f) -
                    easedProgress * SHOT_PUSH_DISTANCE,
            )
            CameraPhase.TARGET -> CameraTransform(
                target,
                Mth.rotLerp(easedProgress, lookYaw(target, attacker) + 48.0f, lookYaw(target, attacker) + 30.0f) + sway.toFloat(),
                Mth.lerp(easedProgress, 10.0f, 7.0f) + pitchSway.toFloat(),
                framingDistance(listOfNotNull(targetEntity), target, 2.75f, 16.0f) -
                    easedProgress * SHOT_PUSH_DISTANCE,
            )
        }
    }

    private fun smoothStep(value: Float): Float = value * value * (3.0f - 2.0f * value)

    private fun framingDistance(
        entities: List<PokemonEntity>,
        pivot: Vec3,
        minimum: Float,
        maximum: Float,
    ): Float {
        if (entities.isEmpty()) return minimum
        val minX = entities.minOf { it.boundingBox.minX }
        val minY = entities.minOf { it.boundingBox.minY }
        val minZ = entities.minOf { it.boundingBox.minZ }
        val maxX = entities.maxOf { it.boundingBox.maxX }
        val maxY = entities.maxOf { it.boundingBox.maxY }
        val maxZ = entities.maxOf { it.boundingBox.maxZ }
        val extentX = max(kotlin.math.abs(maxX - pivot.x), kotlin.math.abs(pivot.x - minX))
        val extentY = max(kotlin.math.abs(maxY - pivot.y), kotlin.math.abs(pivot.y - minY))
        val extentZ = max(kotlin.math.abs(maxZ - pivot.z), kotlin.math.abs(pivot.z - minZ))
        val radius = sqrt(
            extentX * extentX + extentY * extentY + extentZ * extentZ,
        )
        val minecraft = Minecraft.getInstance()
        val verticalFov = minecraft.options.fov().get().toDouble().coerceIn(35.0, 110.0)
        val aspect = (minecraft.window.width.toDouble() / minecraft.window.height.coerceAtLeast(1)).coerceAtLeast(1.0)
        val limitingHalfFov = Math.toRadians(verticalFov * 0.5) * min(1.0, aspect / 1.35)
        return (radius / tan(limitingHalfFov) * 1.18 + 1.15).toFloat().coerceIn(minimum, maximum)
    }

    private fun averageFocus(entities: List<PokemonEntity>, partialTick: Float): Vec3 {
        val sum = entities.fold(Vec3.ZERO) { total, entity -> total.add(cameraFocus(entity, partialTick)) }
        return sum.scale(1.0 / entities.size.coerceAtLeast(1))
    }

    private fun selectEnvironmentChoice(): EnvironmentChoice? {
        val base = baseTransform(1.0f) ?: return null
        val subjects = trackedEntities().map(::sightFocus)
        if (subjects.isEmpty()) return null
        val neutral = EnvironmentChoice(phase, 0.0f, 0.0f)
        val previous = environmentChoice?.takeIf { it.phase == phase } ?: neutral
        fun evaluate(choice: EnvironmentChoice): EnvironmentCandidate {
            val yaw = base.yaw + choice.yawOffset
            val pitch = (base.pitch + choice.pitchOffset).coerceIn(-12.0f, 42.0f)
            val distance = cameraClearance(base.pivot, yaw, pitch, base.distance)
            val position = cameraPosition(base.pivot, yaw, pitch, distance)
            val visible = subjects.count { sightBlocker(position, it) == null }
            return EnvironmentCandidate(choice, distance, visible)
        }
        val original = evaluate(neutral)
        if (original.clearance >= base.distance - 0.05f && original.visible == subjects.size) {
            return if (previous == neutral || ++clearBaseChecks >= 3) null else previous
        }
        clearBaseChecks = 0
        fun score(candidate: EnvironmentCandidate): Float =
            candidate.clearance / base.distance * 4.0f + candidate.visible.toFloat() / subjects.size * 3.0f -
                abs(candidate.choice.yawOffset) / 72.0f - abs(candidate.choice.pitchOffset) / 36.0f

        var best = if (previous == neutral) original else evaluate(previous)
        for (yaw in YAW_OFFSETS) {
            for (pitch in PITCH_OFFSETS) {
                val choice = EnvironmentChoice(phase, yaw, pitch)
                if (choice == previous) continue
                val candidate = if (choice == neutral) original else evaluate(choice)
                if (score(candidate) > score(best) + if (best.choice == previous) 0.30f else 0.0f) {
                    best = candidate
                }
            }
        }
        return best.choice.takeUnless { it == neutral }
    }

    private fun cameraClearance(pivot: Vec3, yaw: Float, pitch: Float, desiredDistance: Float): Float {
        if (desiredDistance <= 0.0f) return 0.0f
        val forward = Vec3.directionFromRotation(pitch, yaw)
        val right = forward.cross(Vec3(0.0, 1.0, 0.0)).normalize().scale(CAMERA_RADIUS)
        val up = right.normalize().cross(forward).scale(CAMERA_RADIUS)
        val position = pivot.subtract(forward.scale(desiredDistance.toDouble()))
        var distance = desiredDistance
        // Probe the center and the near-plane footprint, not just a ray through the lens.
        for (x in -1..1) {
            for (y in -1..1) {
                val offset = right.scale(x.toDouble()).add(up.scale(y.toDouble()))
                val from = pivot.add(offset)
                val hit = clip(from, position.add(offset), ClipContext.Block.COLLIDER)
                if (hit.type != HitResult.Type.MISS) {
                    distance = min(distance, (from.distanceTo(hit.location).toFloat() - WALL_MARGIN).coerceAtLeast(0.0f))
                }
            }
        }
        return distance
    }

    private fun pivotInsideBlock(transform: CameraTransform): Boolean =
        pivotInsideBlock(transform.pivot, transform.yaw, transform.pitch)

    private fun pivotInsideBlock(pivot: Vec3, yaw: Float, pitch: Float): Boolean {
        val end = cameraPosition(pivot, yaw, pitch, 0.01f)
        return clip(pivot, end, ClipContext.Block.COLLIDER).isInside
    }

    private fun sightBlocker(cameraPosition: Vec3, subject: Vec3): BlockPos? {
        val hit = clip(cameraPosition, subject, ClipContext.Block.VISUAL)
        return hit.blockPos.takeIf { hit.type != HitResult.Type.MISS && hit.location.distanceTo(subject) >= 0.35 }
    }

    private fun clip(from: Vec3, to: Vec3, shape: ClipContext.Block): BlockHitResult {
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level
        val source = minecraft.cameraEntity ?: minecraft.player
        if (level == null || source == null) {
            return BlockHitResult.miss(to, Direction.UP, BlockPos.containing(to))
        }
        return level.clip(ClipContext(from, to, shape, ClipContext.Fluid.NONE, source))
    }

    private fun updateOcclusion() {
        val transform = rendered
        if (transform == null || !ClientConfig.fadeOccludingBlocks.get()) {
            CameraOcclusionFader.clear()
            return
        }
        val camera = cameraPosition(transform.pivot, transform.yaw, transform.pitch, transform.distance)
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return
        val source = minecraft.cameraEntity ?: minecraft.player ?: return
        val floorMargin = ClientConfig.occlusionFloorMargin.get()
        val blockers = trackedEntities().map { entity ->
            val center = sightFocus(entity)
            val context = ClipContext(camera, center, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, source)
            BattleSightlines.blockers(
                camera, center, entity.bbWidth * 0.38, entity.bbHeight * 0.24, entity.y + floorMargin,
            ) { pos ->
                context.getBlockShape(level.getBlockState(pos), level, pos)
            }
        }
        // Give both sides a chance before spending the cap on one large subject.
        val iterators = blockers.map { it.iterator() }
        val ordered = linkedSetOf<BlockPos>()
        while (iterators.any { it.hasNext() }) {
            for (iterator in iterators) if (iterator.hasNext()) ordered += iterator.next()
        }
        CameraOcclusionFader.tick(ordered)
    }

    private fun trackedEntities(): List<PokemonEntity> = when (phase) {
        CameraPhase.ORBIT -> activeEntities
        CameraPhase.ATTACKER -> listOfNotNull(attackerEntity)
        CameraPhase.TARGET -> listOfNotNull(targetEntity)
    }

    private fun cameraPosition(pivot: Vec3, yaw: Float, pitch: Float, distance: Float): Vec3 =
        pivot.subtract(Vec3.directionFromRotation(pitch, yaw).scale(distance.toDouble()))

    private fun updateBattleEntities() {
        val minecraft = Minecraft.getInstance()
        val player = minecraft.player
        val level = minecraft.level
        val battle = CobblemonClient.battle
        if (player == null || level == null || battle == null) {
            trackingAvailable = false
            if (current != null) reset()
            return
        }
        val playerSide = battle.sides.firstOrNull { side -> side.actors.any { it.uuid == player.uuid } }
        val opponentSide = battle.sides.firstOrNull { it !== playerSide }
        val pokemon = level.entitiesForRendering().filterIsInstance<PokemonEntity>().toList()

        // Only follow the entities explicitly marked active by the battle state. A nearest-entity
        // fallback can select an unrelated Pokemon after a faint and send the camera flying.
        val activeAttackers = findActivePokemon(playerSide, pokemon)
        val activeTargets = findActivePokemon(opponentSide, pokemon)
        val attacker = activeAttackers.firstOrNull() ?: retainRenderedEntity(attackerEntity, pokemon)
        val target = activeTargets.firstOrNull() ?: retainRenderedEntity(targetEntity, pokemon)
        val attackers = activeAttackers.ifEmpty { listOfNotNull(attacker) }
        val targets = activeTargets.ifEmpty { listOfNotNull(target) }

        attackerEntity = attacker
        targetEntity = target
        activeEntities = (attackers + targets).distinctBy { it.pokemon.uuid }
        trackingAvailable = attacker != null && target != null
        if (!trackingAvailable && current != null) {
            reset()
        }
    }

    private fun findActivePokemon(side: ClientBattleSide?, entities: List<PokemonEntity>): List<PokemonEntity> {
        val activeIds = side?.actors
            ?.flatMap { it.activePokemon }
            ?.mapNotNull { it.battlePokemon?.uuid }
            ?.toSet()
            .orEmpty()
        return entities.filter {
            it.pokemon.uuid in activeIds
        }
    }

    private fun retainRenderedEntity(
        previous: PokemonEntity?,
        renderedEntities: List<PokemonEntity>,
    ): PokemonEntity? = previous?.takeIf { tracked ->
        renderedEntities.any { it.pokemon.uuid == tracked.pokemon.uuid }
    }

    private fun attackerFocus(partialTick: Float): Vec3? = attackerEntity?.let { cameraFocus(it, partialTick) }

    private fun targetFocus(partialTick: Float): Vec3? = targetEntity?.let { cameraFocus(it, partialTick) }

    private fun cameraFocus(entity: PokemonEntity, partialTick: Float): Vec3 =
        entity.getPosition(partialTick).add(0.0, max(0.8, entity.bbHeight * 0.55), 0.0)

    private fun sightFocus(entity: PokemonEntity): Vec3 = entity.position().add(0.0, entity.bbHeight * 0.65, 0.0)

    private fun lookYaw(from: Vec3, to: Vec3): Float =
        (Mth.atan2(to.z - from.z, to.x - from.x) * Mth.RAD_TO_DEG).toFloat() - 90.0f

    private fun isBattleCameraActive(): Boolean =
        enabledByKey &&
            canToggle()

    /** Only the active Cobblemon battle screen may consume the camera toggle key. */
    fun canToggle(): Boolean =
        ClientConfig.battleCamera.get() &&
            Minecraft.getInstance().screen is BattleGUI &&
            CobblemonClient.battle != null

    private fun changePhase(next: CameraPhase) {
        phase = next
        phaseTicks = 0
        environmentUpdateTicks = 0
        clearBaseChecks = 0
    }

    private fun ensureCinematicPerspective() {
        val options = Minecraft.getInstance().options
        if (previousCameraType == null && options.cameraType.isFirstPerson) {
            previousCameraType = options.cameraType
        }
        if (previousCameraType != null && options.cameraType != CameraType.THIRD_PERSON_BACK) {
            options.cameraType = CameraType.THIRD_PERSON_BACK
        }
    }

    private fun reset() {
        previousCameraType?.let { Minecraft.getInstance().options.cameraType = it }
        previousCameraType = null
        phase = CameraPhase.ORBIT
        phaseTicks = 0
        attackerEntity = null
        targetEntity = null
        activeEntities = emptyList()
        trackingAvailable = false
        current = null
        rendered = null
        collisionDistance = null
        collisionReleaseDelay = 0.0
        environmentChoice = null
        environmentUpdateTicks = 0
        clearBaseChecks = 0
        CameraOcclusionFader.clear()
        lastFrameNanos = 0L
    }

    @JvmStatic
    fun onActionSelected() {
        if (ClientConfig.attackCamera.get() && isBattleCameraActive()) {
            changePhase(CameraPhase.ATTACKER)
        }
    }

    @JvmStatic
    fun currentTransform(): CameraTransform? = rendered.takeIf { isBattleCameraActive() && trackingAvailable }

    private fun resolveCollisionDistance(desiredDistance: Float, safeDistance: Float, deltaSeconds: Double): Float {
        val previous = collisionDistance ?: desiredDistance
        val resolved = when {
            safeDistance <= previous -> {
                if (safeDistance < desiredDistance) collisionReleaseDelay = COLLISION_RELEASE_DELAY
                safeDistance
            }
            collisionReleaseDelay > 0.0 -> {
                collisionReleaseDelay -= deltaSeconds
                previous
            }
            else -> {
                val blend = (1.0 - exp(-COLLISION_RELEASE_RATE * deltaSeconds)).toFloat()
                Mth.lerp(blend, previous, safeDistance)
            }
        }
        collisionDistance = resolved.takeUnless { it >= desiredDistance - 0.01f && safeDistance >= desiredDistance }
        return collisionDistance ?: safeDistance
    }

    data class CameraTransform(
        val pivot: Vec3,
        val yaw: Float,
        val pitch: Float,
        val distance: Float,
    )

    private data class EnvironmentCandidate(
        val choice: EnvironmentChoice,
        val clearance: Float,
        val visible: Int,
    )

    private data class EnvironmentChoice(
        val phase: CameraPhase,
        val yawOffset: Float,
        val pitchOffset: Float,
    )

    private val YAW_OFFSETS = floatArrayOf(0.0f, -18.0f, 18.0f, -40.0f, 40.0f, -65.0f, 65.0f)
    private val PITCH_OFFSETS = floatArrayOf(0.0f, -12.0f, 12.0f)

    private enum class CameraPhase {
        ORBIT,
        ATTACKER,
        TARGET,
    }
}

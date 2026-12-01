package com.p1nero.cceib.client

import com.p1nero.cceib.client.badge.BadgeCinematicManager
import com.p1nero.cceib.client.battle.BattleIntroController
import com.p1nero.cceib.client.compat.megashowdown.MegaShowdownCompat
import com.p1nero.cceib.client.halloffame.HallOfFameCinematicManager
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import java.util.ArrayDeque

object CinematicTestController {
    enum class Kind {
        BATTLE_INTRO,
        WILD,
        BADGE,
        MEGA,
        DYNAMAX,
        Z_MOVE,
        TERASTALIZATION,
        HALL_OF_FAME,
    }

    private val queue = ArrayDeque<Request>()
    private var active: Kind? = null
    private var openRequested = false

    fun request(vararg kinds: Kind): Boolean {
        return request(kinds.map { Request(it, null, emptyList()) })
    }

    fun request(kind: Kind, pokemonId: String?): Boolean {
        return request(listOf(Request(kind, pokemonId, emptyList())))
    }

    fun requestBattleLineup(size: Int): Boolean =
        request(listOf(Request(Kind.BATTLE_INTRO, null, emptyList(), battleSize = size)))

    fun requestHallOfFame(speciesIds: List<ResourceLocation>): Boolean {
        return request(listOf(Request(Kind.HALL_OF_FAME, null, speciesIds)))
    }

    private fun request(requests: List<Request>): Boolean {
        val minecraft = Minecraft.getInstance()
        if (minecraft.player == null || minecraft.level == null) return false
        queue.addAll(requests)
        openRequested = true
        return true
    }

    fun tick() {
        val minecraft = Minecraft.getInstance()
        if (openRequested) {
            openRequested = false
            if (minecraft.screen !is CinematicTestScreen) {
                minecraft.setScreen(CinematicTestScreen())
            }
            return
        }

        if (minecraft.screen !is CinematicTestScreen) {
            if (active != null || queue.isNotEmpty()) cancel()
            return
        }

        active?.let { kind ->
            if (isPlaying(kind)) return
            active = null
        }

        while (queue.isNotEmpty()) {
            val next = queue.removeFirst()
            if (start(next)) {
                active = next.kind
                return
            }
        }

        minecraft.setScreen(null)
    }

    fun cancel() {
        queue.clear()
        active = null
        openRequested = false
        BattleIntroController.stopTest()
        BadgeCinematicManager.stopTest()
        HallOfFameCinematicManager.stopTest()
        MegaShowdownCompat.stopTest()
    }

    private fun start(request: Request): Boolean = when (request.kind) {
        Kind.BATTLE_INTRO -> if (request.battleSize > 1) {
            BattleIntroController.debugLineup(request.battleSize)
        } else {
            BattleIntroController.debugStandalone()
        }
        Kind.WILD -> BattleIntroController.debugStandalone(wild = true, pokemonId = request.pokemonId)
        Kind.BADGE -> BadgeCinematicManager.debugPlay()
        Kind.MEGA -> MegaShowdownCompat.debugPlay("mega", request.pokemonId)
        Kind.DYNAMAX -> MegaShowdownCompat.debugPlay("dynamax", request.pokemonId)
        Kind.Z_MOVE -> MegaShowdownCompat.debugPlay("zmove", request.pokemonId)
        Kind.TERASTALIZATION -> MegaShowdownCompat.debugPlay("terastalization", request.pokemonId)
        Kind.HALL_OF_FAME -> HallOfFameCinematicManager.debugPlay(request.speciesIds)
    }

    private data class Request(
        val kind: Kind,
        val pokemonId: String?,
        val speciesIds: List<ResourceLocation>,
        val battleSize: Int = 1,
    )

    private fun isPlaying(kind: Kind): Boolean = when (kind) {
        Kind.BATTLE_INTRO, Kind.WILD -> BattleIntroController.isPlaying()
        Kind.BADGE -> BadgeCinematicManager.isPlaying()
        Kind.HALL_OF_FAME -> HallOfFameCinematicManager.isPlaying()
        Kind.MEGA,
        Kind.DYNAMAX,
        Kind.Z_MOVE,
        Kind.TERASTALIZATION,
        -> MegaShowdownCompat.isPlaying()
    }
}

package com.p1nero.cceib.client

import com.p1nero.cceib.api.CinematicState
import com.p1nero.cceib.client.badge.BadgeCinematicManager
import com.p1nero.cceib.client.battle.BattleIntroController
import com.p1nero.cceib.client.compat.megashowdown.MegaShowdownCompat
import com.p1nero.cceib.client.halloffame.HallOfFameCinematicManager
import com.p1nero.cceib.client.render.CinematicEffects

/** Client-only bridge that reads live playback state from every cinematic controller. */
internal object ClientCinematicStateBridge {
    fun resolveActiveType(): CinematicState.ActiveType = when {
        HallOfFameCinematicManager.isPlaying() -> CinematicState.ActiveType.HALL_OF_FAME
        BadgeCinematicManager.isPlaying() -> CinematicState.ActiveType.BADGE
        MegaShowdownCompat.isPlaying() -> when (MegaShowdownCompat.activeScene()) {
            CinematicEffects.Scene.MEGA -> CinematicState.ActiveType.MEGA_EVOLUTION
            CinematicEffects.Scene.DYNAMAX -> CinematicState.ActiveType.DYNAMAX
            CinematicEffects.Scene.Z_MOVE -> CinematicState.ActiveType.Z_MOVE
            CinematicEffects.Scene.TERA -> CinematicState.ActiveType.TERASTALIZATION
            else -> CinematicState.ActiveType.MEGA_EVOLUTION
        }
        BattleIntroController.isPlaying() -> {
            if (BattleIntroController.isPlayingWild()) CinematicState.ActiveType.WILD_ENCOUNTER
            else CinematicState.ActiveType.BATTLE_INTRO
        }
        else -> CinematicState.ActiveType.NONE
    }
}

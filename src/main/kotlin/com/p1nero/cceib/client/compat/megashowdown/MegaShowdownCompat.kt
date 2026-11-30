package com.p1nero.cceib.client.compat.megashowdown

import com.p1nero.cceib.CobblemonCinematicsMod
import com.p1nero.cceib.client.render.CinematicEffects
import net.minecraft.network.chat.Component
import net.neoforged.fml.ModList
import net.neoforged.neoforge.common.NeoForge

object MegaShowdownCompat {
    private const val MOD_ID = "mega_showdown"
    private var loaded = false

    fun initialize() {
        loaded = ModList.get().isLoaded(MOD_ID)
        NeoForge.EVENT_BUS.register(MegaShowdownCinematicManager)
        if (loaded) {
            CobblemonCinematicsMod.LOGGER.info("Mega Showdown cinematic compatibility enabled")
        }
    }

    fun tick() {
        MegaShowdownCinematicManager.tick()
    }

    fun isPlaying(): Boolean = MegaShowdownCinematicManager.isPlaying()

    fun activeScene(): CinematicEffects.Scene? = MegaShowdownCinematicManager.activeScene()

    fun debugPlay(kind: String, pokemonId: String? = null): Boolean =
        MegaShowdownCinematicManager.debugPlay(kind, pokemonId)

    fun stopTest() {
        MegaShowdownCinematicManager.stopTest()
    }

    @JvmStatic
    fun onBattleMessages(messages: List<Component>) {
        if (loaded) MegaShowdownCinematicManager.onBattleMessages(messages)
    }
}

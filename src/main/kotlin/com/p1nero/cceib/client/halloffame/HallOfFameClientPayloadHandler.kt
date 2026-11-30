package com.p1nero.cceib.client.halloffame

import com.cobblemon.mod.common.pokemon.Pokemon
import com.p1nero.cceib.network.HallOfFameCinematicPayload
import net.minecraft.client.Minecraft
import net.neoforged.neoforge.network.handling.IPayloadContext

object HallOfFameClientPayloadHandler {
    fun handle(payload: HallOfFameCinematicPayload, context: IPayloadContext) {
        context.enqueueWork {
            val level = Minecraft.getInstance().level ?: return@enqueueWork
            val trainer = payload.trainerName.orElse(null)
            val title = payload.title.orElse(null)
            val subtitle = payload.subtitle.orElse(null)

            when {
                payload.pokemonTags.isNotEmpty() -> {
                    val pokemon = payload.pokemonTags.mapNotNull { tag ->
                        runCatching { Pokemon().loadFromNBT(level.registryAccess(), tag) }.getOrNull()
                    }
                    HallOfFameCinematicManager.playOrCurrentParty(pokemon, trainer, title, subtitle)
                }
                payload.speciesIds.isNotEmpty() -> {
                    HallOfFameCinematicManager.playBySpecies(payload.speciesIds, trainer, title, subtitle)
                }
                else -> {
                    HallOfFameCinematicManager.playOrCurrentParty(null, trainer, title, subtitle)
                }
            }
        }
    }
}

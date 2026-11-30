package com.p1nero.cceib.api

import com.cobblemon.mod.common.pokemon.Pokemon
import com.p1nero.cceib.client.halloffame.HallOfFameCinematicManager
import com.p1nero.cceib.network.HallOfFameCinematicPayload
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import net.neoforged.neoforge.network.PacketDistributor
import java.util.Optional

/**
 * Public entry points for triggering the Hall of Fame ("登入名人堂") cinematic from external mods,
 * datapack/KubeJS scripts, or custom quest/league completion logic.
 *
 * When [pokemon] is null or empty, the player's current Cobblemon party (1~6 Pokémon) is used.
 */
object HallOfFameApi {
    /**
     * Server-side trigger: plays the Hall of Fame cinematic on [player]'s client.
     * Passing null or an empty list automatically plays with [player]'s current party.
     */
    @JvmStatic
    @JvmOverloads
    fun trigger(
        player: ServerPlayer,
        pokemon: List<Pokemon>? = null,
        trainerName: Component? = null,
        title: Component? = null,
        subtitle: Component? = null,
    ) {
        val registryAccess = player.serverLevel().registryAccess()
        val tags = pokemon
            ?.take(6)
            ?.map { it.saveToNBT(registryAccess, CompoundTag()) }
            .orEmpty()
        PacketDistributor.sendToPlayer(
            player,
            HallOfFameCinematicPayload(
                pokemonTags = tags,
                speciesIds = emptyList(),
                trainerName = Optional.ofNullable(trainerName),
                title = Optional.ofNullable(title),
                subtitle = Optional.ofNullable(subtitle),
            ),
        )
    }

    /**
     * Server-side trigger by Cobblemon species IDs (1~6).
     * Passing an empty list automatically falls back to [player]'s current party.
     */
    @JvmStatic
    @JvmOverloads
    fun triggerBySpecies(
        player: ServerPlayer,
        speciesIds: List<ResourceLocation>,
        trainerName: Component? = null,
        title: Component? = null,
        subtitle: Component? = null,
    ) {
        PacketDistributor.sendToPlayer(
            player,
            HallOfFameCinematicPayload(
                pokemonTags = emptyList(),
                speciesIds = speciesIds.take(6),
                trainerName = Optional.ofNullable(trainerName),
                title = Optional.ofNullable(title),
                subtitle = Optional.ofNullable(subtitle),
            ),
        )
    }

    /** Client-side trigger using the local player's current Cobblemon party (1~6). */
    @JvmStatic
    @JvmOverloads
    fun playClientCurrentParty(
        title: Component? = null,
        subtitle: Component? = null,
    ): Boolean = HallOfFameCinematicManager.playForCurrentParty(title, subtitle)

    /** Client-side trigger with custom [pokemon] (falls back to current party when null/empty). */
    @JvmStatic
    @JvmOverloads
    fun playClient(
        pokemon: List<Pokemon>? = null,
        trainerName: Component? = null,
        title: Component? = null,
        subtitle: Component? = null,
    ): Boolean = HallOfFameCinematicManager.playOrCurrentParty(pokemon, trainerName, title, subtitle)

    /** Client-side trigger by species IDs (1~6). */
    @JvmStatic
    @JvmOverloads
    fun playClientBySpecies(
        speciesIds: List<ResourceLocation>,
        trainerName: Component? = null,
        title: Component? = null,
        subtitle: Component? = null,
    ): Boolean = HallOfFameCinematicManager.playBySpecies(speciesIds, trainerName, title, subtitle)
}

package com.p1nero.cceib.network

import com.p1nero.cceib.CobblemonCinematicsMod
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentSerialization
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.ResourceLocation
import java.util.Optional

/**
 * Server -> Client packet that starts the Hall of Fame cinematic on the target player's client.
 * When both [pokemonTags] and [speciesIds] are empty, the client automatically plays using the
 * player's current Cobblemon party.
 */
data class HallOfFameCinematicPayload(
    val pokemonTags: List<CompoundTag>,
    val speciesIds: List<ResourceLocation>,
    val trainerName: Optional<Component>,
    val title: Optional<Component>,
    val subtitle: Optional<Component>,
) : CustomPacketPayload {
    override fun type(): CustomPacketPayload.Type<out CustomPacketPayload> = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<HallOfFameCinematicPayload>(
            ResourceLocation.fromNamespaceAndPath(CobblemonCinematicsMod.ID, "hall_of_fame_cinematic"),
        )

        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, HallOfFameCinematicPayload> =
            StreamCodec.of(::encode, ::decode)

        private fun encode(buf: RegistryFriendlyByteBuf, payload: HallOfFameCinematicPayload) {
            val tags = payload.pokemonTags.take(6)
            buf.writeVarInt(tags.size)
            for (tag in tags) {
                buf.writeNbt(tag)
            }
            val species = payload.speciesIds.take(6)
            buf.writeVarInt(species.size)
            for (id in species) {
                buf.writeResourceLocation(id)
            }
            ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC.encode(buf, payload.trainerName)
            ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC.encode(buf, payload.title)
            ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC.encode(buf, payload.subtitle)
        }

        private fun decode(buf: RegistryFriendlyByteBuf): HallOfFameCinematicPayload {
            val tagCount = buf.readVarInt().coerceIn(0, 6)
            val tags = buildList(tagCount) {
                repeat(tagCount) {
                    buf.readNbt()?.let(::add)
                }
            }
            val speciesCount = buf.readVarInt().coerceIn(0, 6)
            val species = buildList(speciesCount) {
                repeat(speciesCount) {
                    add(buf.readResourceLocation())
                }
            }
            val trainer = ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC.decode(buf)
            val title = ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC.decode(buf)
            val subtitle = ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC.decode(buf)
            return HallOfFameCinematicPayload(tags, species, trainer, title, subtitle)
        }
    }
}

package com.p1nero.cceib.registry

import com.p1nero.cceib.CobblemonCinematicsMod
import net.minecraft.core.registries.Registries
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import net.neoforged.bus.api.IEventBus
import net.neoforged.neoforge.registries.DeferredHolder
import net.neoforged.neoforge.registries.DeferredRegister
import java.util.function.Supplier

object ModSounds {
    private val sounds = DeferredRegister.create(Registries.SOUND_EVENT, CobblemonCinematicsMod.ID)

    val BADGE_GET: DeferredHolder<SoundEvent, SoundEvent> = registerSound("badge_get")
    val HOF_OPEN: DeferredHolder<SoundEvent, SoundEvent> = registerSound("hof_open")
    val HOF_BALL: DeferredHolder<SoundEvent, SoundEvent> = registerSound("hof_ball")
    val HOF_SOLO: DeferredHolder<SoundEvent, SoundEvent> = registerSound("hof_solo")
    val HOF_FINALE: DeferredHolder<SoundEvent, SoundEvent> = registerSound("hof_finale")

    private fun registerSound(name: String): DeferredHolder<SoundEvent, SoundEvent> =
        sounds.register(name, Supplier {
            SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(CobblemonCinematicsMod.ID, name),
            )
        })

    fun register(modBus: IEventBus) {
        sounds.register(modBus)
    }
}

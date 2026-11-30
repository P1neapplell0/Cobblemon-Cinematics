package com.p1nero.cceib.network

import com.p1nero.cceib.client.halloffame.HallOfFameClientPayloadHandler
import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.loading.FMLEnvironment
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent

object ModNetworking {
    private const val PROTOCOL_VERSION = "1"

    fun register(modBus: IEventBus) {
        modBus.addListener(::onRegisterPayloads)
    }

    private fun onRegisterPayloads(event: RegisterPayloadHandlersEvent) {
        val registrar = event.registrar(PROTOCOL_VERSION).optional()
        registrar.playToClient(
            HallOfFameCinematicPayload.TYPE,
            HallOfFameCinematicPayload.STREAM_CODEC,
        ) { payload, context ->
            if (FMLEnvironment.dist.isClient) {
                HallOfFameClientPayloadHandler.handle(payload, context)
            }
        }
    }
}

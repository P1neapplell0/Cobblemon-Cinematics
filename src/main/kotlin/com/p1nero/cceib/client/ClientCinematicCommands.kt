package com.p1nero.cceib.client

import com.cobblemon.mod.common.command.argument.SpeciesArgumentType
import com.cobblemon.mod.common.pokemon.Species
import com.mojang.brigadier.Command
import com.mojang.brigadier.builder.ArgumentBuilder
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.LiteralArgumentBuilder.literal
import com.mojang.brigadier.builder.RequiredArgumentBuilder.argument
import com.mojang.brigadier.context.CommandContext
import com.p1nero.cceib.client.halloffame.HallOfFameCinematicManager
import net.minecraft.client.Minecraft
import net.minecraft.commands.CommandSourceStack
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent

object ClientCinematicCommands {
    @SubscribeEvent
    fun register(event: RegisterClientCommandsEvent) {
        event.dispatcher.register(
            literal<CommandSourceStack>("cobblemoncinematics")
                .then(
                    literal<CommandSourceStack>("test")
                        .then(battleIntroCommand())
                        .then(testCommand("wild", CinematicTestController.Kind.WILD))
                        .then(testCommand("badge", CinematicTestController.Kind.BADGE))
                        .then(testCommand("mega", CinematicTestController.Kind.MEGA))
                        .then(testCommand("dynamax", CinematicTestController.Kind.DYNAMAX))
                        .then(testCommand("zmove", CinematicTestController.Kind.Z_MOVE))
                        .then(testCommand("terastalization", CinematicTestController.Kind.TERASTALIZATION))
                        .then(hallOfFameCommand())
                        .then(
                            literal<CommandSourceStack>("all").executes {
                                report(
                                    "all",
                                    CinematicTestController.request(*CinematicTestController.Kind.entries.toTypedArray()),
                                )
                            },
                        ),
                ),
        )
    }

    private fun battleIntroCommand(): LiteralArgumentBuilder<CommandSourceStack> =
        testCommand("battle_intro", CinematicTestController.Kind.BATTLE_INTRO)
            .then(literal<CommandSourceStack>("doubles").executes {
                report("battle_intro doubles", CinematicTestController.requestBattleLineup(2))
            })
            .then(literal<CommandSourceStack>("triples").executes {
                report("battle_intro triples", CinematicTestController.requestBattleLineup(3))
            })

    private fun testCommand(
        name: String,
        kind: CinematicTestController.Kind,
    ): LiteralArgumentBuilder<CommandSourceStack> =
        literal<CommandSourceStack>(name)
            .executes { report(name, CinematicTestController.request(kind)) }
            .then(
                argument<CommandSourceStack, Species>("pokemon_id", SpeciesArgumentType.Companion.species()).executes {
                    val species = SpeciesArgumentType.Companion.getPokemon(it, "pokemon_id")
                    report(name, CinematicTestController.request(kind, species.resourceIdentifier.toString()))
                },
            )

    /**
     * `/cobblemoncinematics test hall_of_fame` (no args -> player's current Cobblemon party)
     * `/cobblemoncinematics test hall_of_fame <p1> [p2] [p3] [p4] [p5] [p6]`
     */
    private fun hallOfFameCommand(): LiteralArgumentBuilder<CommandSourceStack> {
        val root = literal<CommandSourceStack>("hall_of_fame")
            .executes { executeHallOfFame(emptyList()) }
        root.then(buildHallOfFameSpeciesArg(1))
        return root
    }

    private fun buildHallOfFameSpeciesArg(depth: Int): ArgumentBuilder<CommandSourceStack, *> {
        val node = argument<CommandSourceStack, Species>("pokemon_$depth", SpeciesArgumentType.Companion.species())
            .executes { ctx ->
                val ids = (1..depth).map { idx ->
                    SpeciesArgumentType.Companion.getPokemon(ctx, "pokemon_$idx").resourceIdentifier
                }
                executeHallOfFame(ids)
            }
        if (depth < 6) {
            node.then(buildHallOfFameSpeciesArg(depth + 1))
        }
        return node
    }

    private fun executeHallOfFame(speciesIds: List<ResourceLocation>): Int {
        val player = Minecraft.getInstance().player
        if (player == null || Minecraft.getInstance().level == null) {
            return report("hall_of_fame", false)
        }
        if (speciesIds.isEmpty() && !HallOfFameCinematicManager.hasCurrentParty()) {
            player.displayClientMessage(
                Component.translatable("message.cobblemoncinematics.hall_of_fame.empty_party"),
                true,
            )
            return 0
        }
        return report("hall_of_fame", CinematicTestController.requestHallOfFame(speciesIds))
    }

    private fun report(name: String, success: Boolean): Int {
        Minecraft.getInstance().player?.displayClientMessage(
            Component.literal(
                if (success) "Cobblemon Cinematics test queued: $name"
                else "Join a world before running cinematic tests.",
            ),
            true,
        )
        return if (success) Command.SINGLE_SUCCESS else 0
    }
}

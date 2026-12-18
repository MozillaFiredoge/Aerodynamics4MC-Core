package com.aerodynamics4mc.content;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.function.Consumer;
import java.util.function.Function;

/** Content may attach a short, server-only response to a player-fired arrow. */
public final class ArrowFlight {
    private static Function<ServerPlayer, Consumer<Entity>> factory;

    private ArrowFlight() {}

    public static void register(Function<ServerPlayer, Consumer<Entity>> provider) {
        factory = provider;
    }

    public static Consumer<Entity> start(ServerPlayer player) {
        return factory == null ? null : factory.apply(player);
    }
}

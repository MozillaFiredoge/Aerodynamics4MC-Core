package com.aerodynamics4mc.windworks.client;

import com.aerodynamics4mc.windworks.Windworks;
import com.simibubi.create.content.contraptions.bearing.BearingRenderer;
import com.simibubi.create.content.contraptions.bearing.BearingVisual;
import com.simibubi.create.content.kinetics.base.ShaftVisual;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

public final class WindworksClient {
    private WindworksClient() {}

    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Windworks.ENTITY.get(), BearingRenderer::new);
        SimpleBlockEntityVisualizer.builder(Windworks.ENTITY.get())
                .factory(BearingVisual::new).apply();
        event.registerBlockEntityRenderer(Windworks.FLYWHEEL_ENTITY.get(), WindFlywheelRenderer::new);
        SimpleBlockEntityVisualizer.builder(Windworks.FLYWHEEL_ENTITY.get())
                .factory(ShaftVisual::new).neverSkipVanillaRender().apply();
    }
}

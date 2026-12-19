package com.aerodynamics4mc.officialcontent.platform.neoforge;

//? neoforge {

import com.aerodynamics4mc.officialcontent.AeroContentConstants;
import com.aerodynamics4mc.vehicle.SailControl;
import com.aerodynamics4mc.vehicle.GlideSample;
import com.aerodynamics4mc.block.DropAirSample;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@Mod(AeroContentConstants.CONTENT_MOD_ID)
public final class NeoforgeContentEntrypoint {
	public NeoforgeContentEntrypoint(IEventBus bus) {
		//? <1.21.11 {
		/*if (net.neoforged.fml.ModList.get().isLoaded("create")) {
			com.aerodynamics4mc.windworks.Windworks.register(bus);
		}
		*///?}
		bus.addListener((RegisterPayloadHandlersEvent event) -> {
			var registrar = event.registrar("1");
			registrar.playToServer(SailControl.TYPE, SailControl.CODEC,
					(control, context) -> context.enqueueWork(() -> control.handle(context.player())));
			//? >=1.21.11 {
			registrar.playToClient(GlideSample.TYPE, GlideSample.CODEC);
			registrar.playToClient(DropAirSample.TYPE, DropAirSample.CODEC);
			//?} else {
			/*registrar.playToClient(DropAirSample.TYPE, DropAirSample.CODEC,
					(drop, context) -> context.enqueueWork(() -> drop.receive(context.player())));
			registrar.playToClient(GlideSample.TYPE, GlideSample.CODEC,
					(lift, context) -> context.enqueueWork(() -> lift.receive(context.player())));
			*///?}
		});
	}
}
//?}

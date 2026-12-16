package com.aerodynamics4mc.officialcontent.platform.neoforge;

//? neoforge {

import com.aerodynamics4mc.officialcontent.AeroContentConstants;
import com.aerodynamics4mc.vehicle.SailControl;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@Mod(AeroContentConstants.CONTENT_MOD_ID)
public final class NeoforgeContentEntrypoint {
	public NeoforgeContentEntrypoint(IEventBus bus) {
		bus.addListener((RegisterPayloadHandlersEvent event) ->
				event.registrar("1").playToServer(SailControl.TYPE, SailControl.CODEC,
						(control, context) -> context.enqueueWork(() -> control.handle(context.player()))));
	}
}
//?}

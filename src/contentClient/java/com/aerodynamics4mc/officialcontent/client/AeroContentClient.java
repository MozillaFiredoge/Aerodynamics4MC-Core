package com.aerodynamics4mc.officialcontent.client;
import net.minecraft.client.Minecraft;
import com.aerodynamics4mc.vehicle.GlideSample;

public final class AeroContentClient {
	private static final AeroContentClient INSTANCE = new AeroContentClient();

	private final ClientWindPresenceManager windPresenceManager = new ClientWindPresenceManager();
	private final GroundDustWindController groundDustWindController = new GroundDustWindController();

	private final SailingClient sailing = new SailingClient();

	public SailingClient sailing() {
		return sailing;
	}

	private AeroContentClient() {
	}

	public static AeroContentClient getInstance() {
		return INSTANCE;
	}

	public void onClientTick(Minecraft minecraft) {
		if (!minecraft.isPaused()) GlideSample.clientTick(minecraft.player);
		sailing.tick(minecraft);
		windPresenceManager.onClientTick(minecraft);
		groundDustWindController.onClientTick(minecraft);
	}

	public void clear() {
		GlideSample.clear();
		sailing.clear();
		windPresenceManager.clear();
		groundDustWindController.clear();
	}
}

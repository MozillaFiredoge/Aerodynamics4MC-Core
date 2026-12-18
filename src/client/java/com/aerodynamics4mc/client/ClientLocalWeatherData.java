package com.aerodynamics4mc.client;

import com.aerodynamics4mc.network.packet.AeroLocalWeatherPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

public final class ClientLocalWeatherData {
	private static final int STALE_AFTER_TICKS = 220;
	private static final float MIN_VISIBLE_PRECIPITATION = 0.055f;
	private static final int RAIN_LEVEL_SAMPLE_RADIUS_BLOCKS = 48;
	private static final int RAIN_LEVEL_SAMPLE_STEP_BLOCKS = 16;
	private static final long OVERRIDE_INFINITE_UNTIL = Long.MAX_VALUE;

	private volatile AeroLocalWeatherPacket latest;
	private volatile long receivedGameTime;
	private AeroLocalWeatherPacket previous;
	private long transitionStart;
	private long firstPacketTime;
	private long curtainTick = Long.MIN_VALUE;
	private RainFront front = RainFront.DRY;
	private Downpour downpour;
	private ClientLevel previewLevel;
	private float stormVisualOverride = Float.NaN;
	private long stormVisualOverrideUntil = 0L;

	public void update(AeroLocalWeatherPacket packet) {
		if (packet == null) {
			previous = null;
			curtainTick = Long.MIN_VALUE;
			latest = null;
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel world = minecraft == null ? null : minecraft.level;
		long now = world == null ? 0L : world.getGameTime();
		var old = activePacket(world);
		if (old == null || !java.util.Objects.equals(packet.getDimensionType(), old.getDimensionType())
				|| packet.getServerTick() < old.getServerTick()) {
			firstPacketTime = now;
			curtainTick = Long.MIN_VALUE;
			previous = null;
		} else if (old.getServerTick() != packet.getServerTick() || old.getOriginCellX() != packet.getOriginCellX()
				|| old.getOriginCellZ() != packet.getOriginCellZ()) {
			// Reconstruct in world coordinates so a recenter never slides a shower with the player.
			previous = old;
			transitionStart = now;
		}
		receivedGameTime = now;
		latest = packet;
	}

	public void clear() {
		previous = null;
		latest = null;
		curtainTick = Long.MIN_VALUE;
		receivedGameTime = 0L;
		clearStormVisualOverride();
	}

	public boolean hasActiveField(Level world) {
		return activePacket(world) != null;
	}

	void startDownpour(ClientLevel world, double shoreZ) {
		clearStormVisualOverride();
		previewLevel = world;
		downpour = new Downpour(world.getGameTime(), shoreZ);
	}

	Downpour downpour(Level world) {
		if (downpour != null && world instanceof ClientLevel && (previewLevel != world || !downpour.active(world.getGameTime()))) {
			clearStormVisualOverride();
		}
		return downpour;
	}

	public float localRainLevel(Level world, float fallback) {
		Vec3 camera = cameraPosition();
		if (camera == null || world == null) return fallback;
		Downpour band = downpour(world);
		// Vanilla gates ALL columns on one value. Include the wet end of the near field.
		if (band != null) {
			long tick = world.getGameTime();
			return Math.max(band.rain(tick, camera.z),
					Math.max(band.rain(tick, camera.z + 10), band.rain(tick, camera.z - 10)));
		}
		float storm = activeStormVisualOverride(world);
		if (storm > 0) return storm;
		AeroLocalWeatherPacket packet = activePacket(world);
		if (packet == null || !contains(packet, Mth.floor(camera.x), Mth.floor(camera.z))) {
			return Mth.clamp(fallback, 0.0f, 1.0f);
		}
		return maxSampledChannel(packet, camera, AeroLocalWeatherPacket.CH_PRECIPITATION) * fieldFade(world);
	}

	/** Extra cloud cover for rendering. Never write rain/thunder levels to the level itself. */
	public float cloudCover(ClientLevel world) {
		Downpour band = downpour(world);
		Vec3 camera = cameraPosition();
		if (camera == null || world == null) return 0;
		if (band != null) return band.cloud(world.getGameTime(), camera.z);
		float storm = activeStormVisualOverride(world);
		if (storm > 0) return storm;
		AeroLocalWeatherPacket packet = activePacket(world);
		int x = Mth.floor(camera.x), z = Mth.floor(camera.z);
		if (packet == null || !contains(packet, x, z)) return 0;
		float rain = sampleChannel(packet, x, z, AeroLocalWeatherPacket.CH_PRECIPITATION);
		float cloud = sampleChannel(packet, x, z, AeroLocalWeatherPacket.CH_CLOUD_WATER);
		// Falling water still shades the sky as suspended liquid is depleted.
		float cover = Math.max(smoothstep(0.06f, 0.86f, rain), 0.74f * smoothstep(0.28f, 0.88f, cloud + rain * 0.65f));
		return Math.max(0, cover * fieldFade(world) - world.getRainLevel(1.0f));
	}

	// The first field after joining may still be the unconverged initial moisture grid.
	private float fieldFade(Level world) {
		return smoothstep(60, 120, world.getGameTime() - firstPacketTime);
	}

	public float stormVisualIntensity(Level world, float fallbackRain, float fallbackThunder) {
		float fallback = Math.max(Mth.clamp(fallbackRain, 0.0f, 1.0f), Mth.clamp(fallbackThunder, 0.0f, 1.0f));
		AeroLocalWeatherPacket packet = activePacket(world);
		Vec3 cameraPosition = cameraPosition();
		float override = activeStormVisualOverride(world);
		if (packet == null || cameraPosition == null) {
			return Math.max(fallback, override);
		}

		float precipitation = maxSampledChannel(packet, cameraPosition, AeroLocalWeatherPacket.CH_PRECIPITATION);
		float cloudWater = maxSampledChannel(packet, cameraPosition, AeroLocalWeatherPacket.CH_CLOUD_WATER);
		return Mth.clamp(Math.max(Math.max(fallback, override), Math.max(precipitation, cloudWater * 0.75f) * fieldFade(world)), 0.0f, 1.0f);
	}

	public void setStormVisualOverride(float intensity, int durationSeconds, Level world) {
		clearStormVisualOverride();
		stormVisualOverride = Mth.clamp(Float.isFinite(intensity) ? intensity : 0.0f, 0.0f, 1.0f);
		if (durationSeconds <= 0 || world == null) {
			stormVisualOverrideUntil = OVERRIDE_INFINITE_UNTIL;
			return;
		}
		long now = clientGameTime(world);
		stormVisualOverrideUntil = now + Math.max(1L, durationSeconds) * 20L;
	}

	public void clearStormVisualOverride() {
		downpour = null;
		previewLevel = null;
		stormVisualOverride = Float.NaN;
		stormVisualOverrideUntil = 0L;
	}

	public float stormVisualOverrideIntensity(Level world) {
		return activeStormVisualOverride(world);
	}

	public String stormVisualOverrideStatus(Level world) {
		if (downpour(world) != null) {
			long left = downpour.start() + Downpour.TICKS - clientGameTime(world);
			return "Downpour moving north, " + Math.max(0L, (left + 19L) / 20L) + " s left";
		}
		float override = activeStormVisualOverride(world);
		if (!(override > 0.0f)) {
			return "Cinematic storm visual override is off";
		}
		if (stormVisualOverrideUntil == OVERRIDE_INFINITE_UNTIL || world == null) {
			return String.format(java.util.Locale.ROOT, "Cinematic storm visual override %.2f is active until cleared", override);
		}
		long now = clientGameTime(world);
		long remainingTicks = Math.max(0L, stormVisualOverrideUntil - now);
		return String.format(java.util.Locale.ROOT, "Cinematic storm visual override %.2f is active for %d s", override, (remainingTicks + 19L) / 20L);
	}

	record RainFront(float intensity, float wash, Vec3 direction) {
		static final RainFront DRY = new RainFront(0, 0, Vec3.ZERO);
	}

    /** Rain on the horizon is audible even when the listener and the near ring are dry. */
    RainFront rainFront(ClientLevel world, Vec3 eye) {
        long now = world.getGameTime();
        if (curtainTick == now) return front;
        curtainTick = now;
        var packet = activePacket(world);
        if (packet == null || downpour(world) != null || activeStormVisualOverride(world) > 0)
            return front = RainFront.DRY;
        int reach = WeatherView.horizon(Minecraft.getInstance().options.getEffectiveRenderDistance());
        var bearing = new WeatherView.RainBearing();
        for (int ring = 0; ring < 3; ++ring) {
            int radius = ring == 0 ? Math.min(44, reach - 4) : ring == 1 ? 90 : Math.min(180, reach - 8);
            if (radius >= reach || (ring == 2 && radius < 112)) continue;
            int count = 8 + 4 * ring;
            for (int k = 0; k < count; k++) {
                double angle = (k + ring * 0.375) * (2 * Math.PI / count);
                double dx = radius * Math.cos(angle), dz = radius * Math.sin(angle);
                BlockPos pos = BlockPos.containing(eye.x + dx, eye.y, eye.z + dz);
                if (!contains(packet, pos.getX(), pos.getZ()) || !world.isLoaded(pos)) continue;
                bearing.add(dx, dz, rainAt(world, pos));
            }
        }
        return front = bearing.result();
    }

	/** Surface dust needs the candidate column, not the strongest shower near the camera. */
	public float precipitationIntensityAt(ClientLevel world, BlockPos pos) {
		return intensity(world, pos, world.getRainLevel(1.0f));
	}

	/** Continuous rain for impacts and mist. Snow keeps the vanilla snow renderer. */
	float rainAt(ClientLevel world, BlockPos pos) {
		float value = intensity(world, pos, -1);
		if (value < 0) {
			if (world.getRainLevel(1) <= 0) return 0;
			//? >=1.21.11 {
			Biome.Precipitation type = world.getBiome(pos).value().getPrecipitationAt(pos, world.getSeaLevel());
			//?} else {
			/*Biome.Precipitation type = world.getBiome(pos).value().getPrecipitationAt(pos);
			*///?}
			return type == Biome.Precipitation.RAIN ? world.getRainLevel(1) : 0;
		}
		if (value == 0 || downpour != null || stormVisualOverride > 0) return value;
		AeroLocalWeatherPacket packet = activePacket(world);
		return packet != null && sampleChannel(packet, pos.getX(), pos.getZ(), AeroLocalWeatherPacket.CH_SNOW_FRACTION) > 0.52f
				? 0 : value;
	}

	static boolean contains(AeroLocalWeatherPacket packet, int x, int z) {
		double u = packet.gridX(x) + 0.5, v = packet.gridZ(z) + 0.5;
		return u >= 0 && v >= 0 && u < packet.getGridWidth() && v < packet.getGridWidth();
	}

	private float intensity(Level world, BlockPos pos, float fallback) {
		Downpour band = downpour(world);
		if (band != null) return band.rain(world.getGameTime(), pos.getZ() + 0.5);
		float storm = activeStormVisualOverride(world);
		if (storm > 0) return storm;
		AeroLocalWeatherPacket packet = activePacket(world);
		if (packet == null || !contains(packet, pos.getX(), pos.getZ())) return fallback;
		float value = sampleChannel(packet, pos.getX(), pos.getZ(), AeroLocalWeatherPacket.CH_PRECIPITATION) * fieldFade(world);
		// The server also excludes dry biomes. The explicit preview is independent of the live field.
		if (value > 0 && (!world.isLoaded(pos) || !world.getBiome(pos).value().hasPrecipitation())) return 0;
		return value;
	}

	public Biome.Precipitation precipitationAt(Level world, BlockPos pos) {
		if (pos == null || world == null) return null;
		float precipitation = intensity(world, pos, -1);
		if (precipitation < 0) return null;
		boolean preview = downpour != null || stormVisualOverride > 0;
		AeroLocalWeatherPacket packet = preview ? null : activePacket(world);
		long salt = packet == null ? 0 : packet.getServerTick() / 80L;
		float snow = packet == null ? 0 : sampleChannel(packet, pos.getX(), pos.getZ(), AeroLocalWeatherPacket.CH_SNOW_FRACTION);
		return precipitationType(pos, precipitation, snow, salt);
	}

	static Biome.Precipitation precipitationType(BlockPos pos, float precipitation, float snowFraction, long salt) {
		if (precipitation < MIN_VISIBLE_PRECIPITATION) {
			return Biome.Precipitation.NONE;
		}

		float coverage = smoothstep(MIN_VISIBLE_PRECIPITATION, 0.72f, precipitation);
		if (coverage < 0.985f && stableHashUnit(pos.getX(), pos.getZ(), salt) > coverage) {
			return Biome.Precipitation.NONE;
		}

		return snowFraction > 0.52f ? Biome.Precipitation.SNOW : Biome.Precipitation.RAIN;
	}

	AeroLocalWeatherPacket activePacket(Level world) {
		AeroLocalWeatherPacket packet = latest;
		if (packet == null || world == null || packet.getGridWidth() <= 0 || packet.getCellSizeBlocks() <= 0) {
			return null;
		}
		short[] packed = packet.getPackedWeather();
		long expectedLength = (long) packet.getGridWidth() * packet.getGridWidth() * AeroLocalWeatherPacket.CHANNEL_COUNT;
		if (packed == null || packed.length != expectedLength) {
			return null;
		}
		Identifier dimension = world.dimension().identifier();
		if (!dimension.equals(packet.getDimensionType())) {
			return null;
		}
		if (world instanceof ClientLevel clientLevel) {
			long age = clientLevel.getGameTime() - receivedGameTime;
			if (age < 0 || age > STALE_AFTER_TICKS) {
				return null;
			}
		}
		return packet;
	}

	private float activeStormVisualOverride(Level world) {
		if (downpour(world) != null) {
			Vec3 camera = cameraPosition();
			return camera == null ? 0 : downpour.wind(clientGameTime(world), camera.z);
		}
		if (!Float.isFinite(stormVisualOverride)) {
			return 0.0f;
		}
		if (stormVisualOverrideUntil == OVERRIDE_INFINITE_UNTIL) {
			return Mth.clamp(stormVisualOverride, 0.0f, 1.0f);
		}
		long now = clientGameTime(world);
		if (now <= stormVisualOverrideUntil) {
			return Mth.clamp(stormVisualOverride, 0.0f, 1.0f);
		}
		clearStormVisualOverride();
		return 0.0f;
	}

	private long clientGameTime(Level world) {
		if (world instanceof ClientLevel clientLevel) {
			return clientLevel.getGameTime();
		}
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() : 0L;
	}

	private Vec3 cameraPosition() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft == null) {
			return null;
		}
		if (minecraft.gameRenderer != null && minecraft.gameRenderer.getMainCamera() != null) {
			return minecraft.gameRenderer.getMainCamera().position();
		}
		return minecraft.player == null ? null : minecraft.player.position();
	}

	private float maxSampledChannel(AeroLocalWeatherPacket packet, Vec3 center, int channel) {
		float maxValue = 0.0f;
		int centerX = Mth.floor(center.x);
		int centerZ = Mth.floor(center.z);
		for (int dx = -RAIN_LEVEL_SAMPLE_RADIUS_BLOCKS; dx <= RAIN_LEVEL_SAMPLE_RADIUS_BLOCKS; dx += RAIN_LEVEL_SAMPLE_STEP_BLOCKS) {
			for (int dz = -RAIN_LEVEL_SAMPLE_RADIUS_BLOCKS; dz <= RAIN_LEVEL_SAMPLE_RADIUS_BLOCKS; dz += RAIN_LEVEL_SAMPLE_STEP_BLOCKS) {
				maxValue = Math.max(maxValue, sampleChannel(packet, centerX + dx, centerZ + dz, channel));
			}
		}
		return Mth.clamp(maxValue, 0.0f, 1.0f);
	}

	/** Only the display contrast changes. Preserve the dry cutoff. */
	static float visibleRain(float rain) {
		if (rain <= MIN_VISIBLE_PRECIPITATION) return rain;
		return rain + (rain - MIN_VISIBLE_PRECIPITATION) * (1 - rain);
	}

    // The cloud mesh needs suspended and falling water separately.
    float skyAt(ClientLevel world, int x, int z, int channel) {
        var packet = activePacket(world);
        if (packet == null || !contains(packet, x, z)) return 0;
        return sampleChannel(packet, x, z, channel) * fieldFade(world);
    }

	float cloudAt(ClientLevel world, int x, int z) {
		var packet = activePacket(world);
		if (packet == null || !contains(packet, x, z)) return 0;
		float cloud = sampleChannel(packet, x, z, AeroLocalWeatherPacket.CH_CLOUD_WATER);
		float rain = sampleChannel(packet, x, z, AeroLocalWeatherPacket.CH_PRECIPITATION);
		return fieldFade(world) * Math.min(1, cloud + 0.75f * rain);
	}

	private float sampleChannel(AeroLocalWeatherPacket packet, int blockX, int blockZ, int channel) {
		float value = sampleRaw(packet, blockX, blockZ, channel);
		var old = previous;
		if (old != null && packet == latest && contains(old, blockX, blockZ)) {
			long age = clientGameTime(null) - transitionStart;
			if (age < 0 || age >= 24) previous = null;
			else value = Mth.lerp(smoothstep(0, 24, age), sampleRaw(old, blockX, blockZ, channel), value);
		}
		return channel == AeroLocalWeatherPacket.CH_PRECIPITATION ? visibleRain(value) : value;
	}

	private float sampleRaw(AeroLocalWeatherPacket packet, int blockX, int blockZ, int channel) {
		int gridWidth = packet.getGridWidth();
		if (channel < 0 || channel >= AeroLocalWeatherPacket.CHANNEL_COUNT || gridWidth <= 0) {
			return 0.0f;
		}
		double gridX = packet.gridX(blockX);
		double gridZ = packet.gridZ(blockZ);
		int x0 = Mth.floor(gridX);
		int z0 = Mth.floor(gridZ);
		float tx = (float) (gridX - x0);
		float tz = (float) (gridZ - z0);
		int x1 = x0 + 1;
		int z1 = z0 + 1;

		float v00 = channelAt(packet, clampIndex(x0, gridWidth), clampIndex(z0, gridWidth), channel);
		float v10 = channelAt(packet, clampIndex(x1, gridWidth), clampIndex(z0, gridWidth), channel);
		float v01 = channelAt(packet, clampIndex(x0, gridWidth), clampIndex(z1, gridWidth), channel);
		float v11 = channelAt(packet, clampIndex(x1, gridWidth), clampIndex(z1, gridWidth), channel);
		float vx0 = Mth.lerp(tx, v00, v10);
		float vx1 = Mth.lerp(tx, v01, v11);
		return Mth.clamp(Mth.lerp(tz, vx0, vx1), 0.0f, 1.0f);
	}

	static float channelAt(AeroLocalWeatherPacket packet, int localX, int localZ, int channel) {
		int index = (localX * packet.getGridWidth() + localZ) * AeroLocalWeatherPacket.CHANNEL_COUNT + channel;
		short[] packed = packet.getPackedWeather();
		if (index < 0 || packed == null || index >= packed.length) {
			return 0.0f;
		}
		float signed = packed[index] / (float) Short.MAX_VALUE;
		return Mth.clamp(signed * 0.5f + 0.5f, 0.0f, 1.0f);
	}

	private int clampIndex(int index, int size) {
		return Mth.clamp(index, 0, Math.max(0, size - 1));
	}

	private static float smoothstep(float edge0, float edge1, float value) {
		if (!(edge1 > edge0)) {
			return value >= edge1 ? 1.0f : 0.0f;
		}
		float t = Mth.clamp((value - edge0) / (edge1 - edge0), 0.0f, 1.0f);
		return t * t * (3.0f - 2.0f * t);
	}

	private static float stableHashUnit(int x, int z, long salt) {
		long h = (long) x * 341873128712L ^ (long) z * 132897987541L ^ salt * 42317861L;
		h ^= h >>> 33;
		h *= 0xff51afd7ed558ccdL;
		h ^= h >>> 33;
		h *= 0xc4ceb9fe1a85ec53L;
		h ^= h >>> 33;
		return ((h >>> 40) & 0xFFFFFFL) / (float) 0x1000000;
	}
}

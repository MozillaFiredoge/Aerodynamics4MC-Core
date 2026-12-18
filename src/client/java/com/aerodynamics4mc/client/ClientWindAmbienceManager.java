package com.aerodynamics4mc.client;

import com.aerodynamics4mc.ModTemplate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class ClientWindAmbienceManager {
    private static final Identifier GUST = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "wind_gust_whoosh");

    private static final Identifier THUNDER = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "distant_roll");
    private final ClientWindEnvironment environment;
    private final Layer distantRain = new Layer("distant_rain", 0.08f, SoundSource.WEATHER);
    private final Layer roof = new Layer("rain_on_roof", 0.14f, SoundSource.WEATHER);
    private final Layer metal = new Layer("rain_on_metal", 0.15f, SoundSource.WEATHER);
    private final Layer canopy = new Layer("rain_in_canopy", 0.12f, SoundSource.WEATHER);
    private final Layer eaves = new Layer("rain_at_eaves", 0.08f, SoundSource.WEATHER);
    private Vec3 edge;
    private BlockPos lastRoof;
    private float passing;
    private Downpour lastBand;
    private SoundInstance roll;
    private int lastCue;
    private final Layer breeze = new Layer("wind_breeze_loop", 0.15f);
    private final Layer strong = new Layer("wind_strong_loop", 0.10f);
    private final Layer leaves = new Layer("leaf_rustle_loop", 0.12f);
    private final Layer grass = new Layer("grass_rustle_loop", 0.22f);
    private final Layer ground = new Layer("ground_wind_loop", 0.08f);
    private ClientLevel level;
    private ClientWindEnvironment.Listener lastListener;

    ClientWindAmbienceManager(ClientWindEnvironment environment) {
        this.environment = environment;
    }

    public void onClientTick(Minecraft minecraft) {
        if (minecraft.level != level || minecraft.player == null) {
            clear();
            level = minecraft.level;
        }
        if (level == null || minecraft.player == null || minecraft.isPaused()) {
            return;
        }
        var listener = environment.listener(minecraft);
        if (lastListener == listener) {
            return;
        }
        // Natural outflow can reduce the total speed. Listen for a turn as
        // well as a surge, even if the separate cinematic gust channel is zero.
        passing = lastListener == null || lastListener.position().distanceToSqr(listener.position()) > 64
                ? 0 : passing * 0.86f;
        if (lastListener != null && environment.passingWind()
                && lastListener.position().distanceToSqr(listener.position()) <= 4) {
            double change = listener.outdoorWind().subtract(lastListener.outdoorWind()).horizontalDistance();
            passing = Math.max(passing, WeatherView.ramp(0.022, 0.15, change));
        }
        lastListener = listener;
        weather(minecraft, listener);
        Mix mix = mix(listener);
        // Mono air tracks come from the opening. Rustle stays with the canopy.
        Vec3 source = listener.position().add(listener.upwind().scale(listener.covered() ? 2.5 : 4.0));
        breeze.update(minecraft, mix.breeze() * (1 + 0.38f * passing), mix.pitch(), source);
        strong.update(minecraft, mix.strong(), mix.pitch() * 0.92f, source);
        leaves.update(minecraft, mix.leaves() * (1 + 0.75f * passing), mix.pitch() + 0.04f, environment.canopy());
        grass.update(minecraft, mix.grass(), mix.pitch() + 0.10f, null);
        ground.update(minecraft, mix.ground(), mix.pitch() * 0.86f, null);
        if (listener.gustStarted() && listener.exposure() > 0.22f) {
            minecraft.getSoundManager().play(new SimpleSoundInstance(
                    GUST, SoundSource.AMBIENT, listener.exposure() * (0.16f + 0.46f * listener.gustPulse()),
                    mix.pitch(), SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.LINEAR,
                    source.x, source.y, source.z, false));
        }
    }

    private void weather(Minecraft minecraft, ClientWindEnvironment.Listener listener) {
        ClientLocalWeatherData weather = AeroClientMod.getInstance().getLocalWeatherData();
        BlockPos head = BlockPos.containing(listener.position());
        float weight = 0;
        boolean onMetal = false, inLeaves = false;
        float local = weather.rainAt(level, head);
        if (listener.covered() && level.isLoaded(head) && level.getFluidState(head).isEmpty()) {
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, head.getX(), head.getZ());
            BlockPos surface = head.atY(y - 1);
            var state = level.getBlockState(surface);
            if (state.getFluidState().isEmpty()) {
                weight = roofVolume(weather.rainAt(level, head.atY(y)), y - head.getY());
                inLeaves = state.is(BlockTags.LEAVES);
                SoundType sound = state.getSoundType();
                onMetal = sound == SoundType.COPPER || sound == SoundType.METAL || sound == SoundType.COPPER_GRATE;
            }
            if (weight > 0 && !inLeaves && (!surface.equals(lastRoof) || level.getGameTime() % 10 == 0)) {
                lastRoof = surface;
                edge = findEdge(level, surface, head);
            }
        }
        if (weight == 0 || inLeaves) {
            lastRoof = null;
            edge = null;
        }
        Vec3 above = listener.position().add(0, 2, 0);
        roof.update(minecraft, !onMetal && !inLeaves ? weight : 0, 0.94f, above);
        metal.update(minecraft, onMetal && !inLeaves ? weight : 0, 1.02f, above);
        canopy.update(minecraft, inLeaves ? weight * 0.78f : 0, 0.98f, above);
        eaves.update(minecraft, edge == null ? 0 : weight * (0.13f + 0.43f * listener.exposure()), 1, edge);

        var front = weather.rainFront(level, listener.position());
        distantRain.update(minecraft, distantVolume(front.wash(), local, listener.exposure(), listener.covered()),
                0.82f + front.wash() * 0.25f, listener.position().add(front.direction().scale(4)));

        Downpour band = weather.downpour(level);
        if (band != lastBand) {
            if (roll != null) minecraft.getSoundManager().stop(roll);
            lastBand = band;
            lastCue = 0;
            roll = null;
        }
        if (band == null) return;
        long age = level.getGameTime() - band.start();
        int cue = age >= 34 * 20 ? 2 : age >= 8 * 20 ? 1 : 0;
        if (cue <= lastCue) return;
        lastCue = cue;
        Vec3 source = listener.position().add(cue == 1 ? -3 : 4, 2, 6);
        float volume = (cue == 1 ? 0.61f : 0.85f) * (listener.covered() ? 0.6f : 1);
        roll = new SimpleSoundInstance(THUNDER, SoundSource.WEATHER, volume, cue == 1 ? 0.92f : 1.04f,
                SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.LINEAR,
                source.x, source.y, source.z, false);
        minecraft.getSoundManager().play(roll);
    }

    // Only a nearby open side can produce a separate drip source. Stop
    // at solid walls, so an outside downspout cannot sound inside a room.
    private static Vec3 findEdge(ClientLevel world, BlockPos roof, BlockPos head) {
        for (var direction : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            for (int distance = 1; distance <= 4; distance++) {
                BlockPos probe = head.relative(direction, distance);
                if (!world.isLoaded(probe) || !world.getBlockState(probe).getCollisionShape(world, probe).isEmpty()) break;
                if (world.canSeeSky(probe)) return Vec3.atCenterOf(probe.atY(Math.min(roof.getY(), head.getY() + 2)));
            }
        }
        return null;
    }

    static float distantVolume(float wash, float rain, float exposure, boolean sheltered) {
        // Handoff to vanilla drops and close material impacts as the rain arrives.
        float distant = (float) Math.sqrt(Math.max(0, wash - 0.004f));
        float open = 0.07f + 0.43f * exposure;
        return distant * open * (sheltered ? 0.45f : 1) * (1 - 0.84f * smoothstep(0.035f, 0.52f, rain));
    }

    static float roofVolume(float rain, int blocks) {
        if (blocks <= 0) return 0;
        return 0.52f * smoothstep(0.07f, 0.95f, rain) * (1 - smoothstep(5, 15, blocks));
    }

    record Mix(float breeze, float strong, float leaves, float grass, float ground, float pitch) {}

    static Mix mix(ClientWindEnvironment.Listener listener) {
        var terrain = listener.surroundings();
        float speed = (float) listener.outdoorWind().horizontalDistance();
        float exposure = listener.exposure();
        float air = 0.56f * smoothstep(0.10f, 2.55f, speed) + 0.44f * smoothstep(0.45f, 6, speed);
        float rush = smoothstep(1.8f, 9.0f, speed);
        float turbulence = Math.min(1, listener.turbulence() / 3);
        float pulse = listener.gustPulse();
        float outdoors = listener.covered() ? 0.40f : 1.0f;
        float aperture = listener.covered() ? exposure * (1 - exposure) : 0;
        float rustle = air * exposure * (0.72f + 0.28f * outdoors + 0.42f * pulse);
        // A faint, lower-pitched bed persists behind walls. An opening brings back the directional layer.
        return new Mix(
                air * (0.035f + exposure * (0.36f + 0.10f * terrain.waterfront()) + 0.24f * aperture),
                exposure * (rush * (0.42f + 0.14f * turbulence + 0.16f * listener.storm()
                        + 0.14f * terrain.waterfront()) + air * 0.18f * pulse),
                0.41f * rustle * terrain.leaves(),
                0.32f * rustle * terrain.grass(),
                (air * 0.12f + rush * 0.15f) * exposure * outdoors
                        * (terrain.softGround() * 0.55f + terrain.sand()) * (1 - 0.65f * listener.storm()),
                0.68f + exposure * 0.16f + air * 0.12f + rush * 0.15f + 0.10f * pulse + 0.15f * aperture);
    }

    private static float smoothstep(float min, float max, float value) {
        float t = Mth.clamp((value - min) / (max - min), 0, 1);
        return t * t * (3 - 2 * t);
    }

    public void clear() {
        roof.stop();
        metal.stop();
        canopy.stop();
        eaves.stop();
        lastRoof = null;
        edge = null;
        passing = 0;
        distantRain.stop();
        if (roll != null) Minecraft.getInstance().getSoundManager().stop(roll);
        lastBand = null;
        roll = null;
        breeze.stop();
        strong.stop();
        leaves.stop();
        grass.stop();
        ground.stop();
        lastListener = null;
        level = null;
    }

    public void close() {
        clear();
    }

    private static final class Layer {
        private final Identifier id;
        private final float response;
        private final SoundSource channel;
        private Loop loop;

        Layer(String sound, float response) {
            this(sound, response, SoundSource.AMBIENT);
        }

        Layer(String sound, float response, SoundSource channel) {
            this.channel = channel;
            this.id = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, sound);
            this.response = response;
        }

        void update(Minecraft minecraft, float volume, float pitch, Vec3 source) {
            if (loop == null || !minecraft.getSoundManager().isActive(loop)) {
                if (volume < 0.002f) {
                    return;
                }
                loop = new Loop(id, channel, source == null);
                loop.approach(volume, pitch, response, source);
                minecraft.getSoundManager().queueTickingSound(loop);
            } else {
                loop.approach(volume, pitch, response, source);
                if (loop.getVolume() < 0.001f && volume < 0.001f) {
                    stop();
                }
            }
        }

        void stop() {
            if (loop != null) {
                loop.stopped = true;
                loop = null;
            }
        }
    }

    private static final class Loop extends AbstractSoundInstance implements TickableSoundInstance {
        private boolean stopped, positioned;

        Loop(Identifier id, SoundSource channel, boolean relative) {
            super(id, channel, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.relative = relative;
            this.attenuation = relative ? SoundInstance.Attenuation.NONE : SoundInstance.Attenuation.LINEAR;
            this.volume = 0;
        }

        void approach(float target, float pitch, float response, Vec3 source) {
            // Shelter should quiet the wind promptly even for the slower ambient layers.
            volume = Mth.lerp(target < volume ? 0.24f : response, volume, target);
            this.pitch = Mth.lerp(0.12f, this.pitch, pitch);
            if (source != null) {
                double blend = source.distanceToSqr(x, y, z) > 64 || !positioned ? 1 : 0.24;
                x = Mth.lerp(blend, x, source.x);
                y = Mth.lerp(blend, y, source.y);
                z = Mth.lerp(blend, z, source.z);
                positioned = true;
            }
        }

        @Override public void tick() {} // The client tick owns the shared listener snapshot.
        @Override public boolean isStopped() { return stopped; }
        @Override public boolean canPlaySound() { return !stopped; }
    }
}

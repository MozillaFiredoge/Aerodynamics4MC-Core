package com.aerodynamics4mc.client;

import com.aerodynamics4mc.api.AeroWindSample;
import com.aerodynamics4mc.api.SamplePolicy;
import com.aerodynamics4mc.api.minecraft.AeroMinecraftVectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Client effects share one listener observation per world tick. Physics always uses the raw sampling API. */
public final class ClientWindEnvironment {
    // Velocity already includes the gust. Gust is retained separately only for the onset cue.
    record Flow(Vec3 velocity, Vec3 gust, float turbulence) {
        static final Flow CALM = new Flow(Vec3.ZERO, Vec3.ZERO, 0);

        static Flow from(AeroWindSample sample) {
            return sample.hasFlow() ? new Flow(AeroMinecraftVectors.effectiveVelocity(sample),
                    AeroMinecraftVectors.gustVelocity(sample), sample.turbulenceIntensity()) : CALM;
        }

        Flow lerp(Flow next, double t) {
            return new Flow(velocity.lerp(next.velocity, t), gust.lerp(next.gust, t),
                    Mth.lerp((float) t, turbulence, next.turbulence));
        }
    }

    public record Surroundings(float leaves, float grass, float softGround, float sand, float waterfront) {}

    public record Listener(Vec3 position, Vec3 outdoorWind, Vec3 upwind, float exposure, boolean covered,
                           Surroundings surroundings, float turbulence, float storm, float cinematic,
                           float gustPulse, boolean gustStarted) {
        public Vec3 localWind() {
            return outdoorWind.scale(exposure);
        }
    }

    private record Preview(String direction, Flow flow, long until) {}

    private final AeroVisualizer visualizer;
    private final ClientLocalWeatherData weather;
    private final LocalWindExposure exposure = new LocalWindExposure();
    private final LocalWindExposure decorations = new LocalWindExposure();
    private final GustCue gust = new GustCue();
    private ClientLevel level;
    private volatile Preview preview;
    private Listener listener;
    private long listenerTick;
    private long surroundingsTick;
    private BlockPos surroundingsOrigin;
    private Vec3 canopy;

    ClientWindEnvironment(AeroVisualizer visualizer, ClientLocalWeatherData weather) {
        this.visualizer = visualizer;
        this.weather = weather;
    }

    public void clear() {
        listener = null;
        canopy = null;
        level = null;
        preview = null;
        exposure.clear();
        decorations.clear();
    }

    private void enter(ClientLevel world) {
        if (level != world) {
            clear();
            level = world;
        }
    }

    void previewWind(ClientLevel world, String direction, Vec3 wind) {
        enter(world);
        weather.clearStormVisualOverride();
        preview = new Preview(direction, new Flow(wind, Vec3.ZERO, 0), world.getGameTime() + 60 * 20L);
    }

    void clearPreview() {
        preview = null;
    }

    String previewStatus(ClientLevel world) {
        Preview active = preview;
        if (active == null || world.getGameTime() >= active.until()) {
            return weather.stormVisualOverrideStatus(world);
        }
        return String.format(java.util.Locale.ROOT, "Visual wind toward %s at %.1f m/s for %d s",
                active.direction(), active.flow().velocity().horizontalDistance(),
                (active.until() - world.getGameTime() + 19) / 20);
    }

    Flow outdoorFlow(ClientLevel world, Vec3 position, SamplePolicy policy) {
        Preview active = preview;
        if (active != null) {
            if (world.getGameTime() < active.until()) {
                return active.flow();
            }
            clearPreview();
        }
        Downpour band = weather.downpour(world);
        if (band != null) {
            float strength = band.wind(world.getGameTime(), position.z);
            double phase = (world.getGameTime() - band.start()) * 0.048 + (position.z - band.shoreZ()) * 0.035;
            double pulse = 2 + 2 * Math.sin(phase) + Math.sin(phase * 1.8);
            Vec3 gust = new Vec3(0, 0, -Math.max(0, pulse));
            Flow squall = new Flow(new Vec3(2.4 + Math.sin(phase * 0.35), 0, -11).add(gust), gust, 3);
            if (strength >= 1) return squall;
            return visualizer.presentationFlow(world.dimension().identifier(), position, policy).lerp(squall, strength);
        }
        float intensity = weather.stormVisualOverrideIntensity(world);
        if (intensity > 0.05f) {
            Vec3 mean = ClientCinematicWind.stormWind(world, position, intensity, 2.40, 7.20);
            Vec3 gust = mean.scale(0.24 + intensity * 0.32
                    + Math.max(0.0, Math.sin(world.getGameTime() * 0.11 + position.x * 0.035 + position.z * 0.021)) * 0.14);
            return new Flow(mean.add(gust), gust, 1.2f + intensity * 2.4f);
        }
        return visualizer.sceneryFlow(world.dimension().identifier(), position, policy);
    }

    /** Smoke, dust and motes sample their own positions, including when seen through a closed window. */
    public Vec3 localWindAt(ClientLevel world, Vec3 position) {
        enter(world);
        Vec3 wind = outdoorFlow(world, position, SamplePolicy.CLIENT_LOCAL_PREFERRED).velocity();
        return wind.scale(exposure.particle(world, position, wind));
    }

    boolean passingWind() {
        return visualizer.passingWind();
    }

    float decorationExposure(ClientLevel world, Vec3 position, Vec3 wind) {
        return decorations.particle(world, position, wind);
    }

    // Keep scenery probes separate so a forest never consumes the smoke budget.
    Vec3 decorationWindAt(ClientLevel world, Vec3 position) {
        enter(world);
        Vec3 wind = outdoorFlow(world, position, SamplePolicy.CLIENT_LOCAL_PREFERRED).velocity();
        return wind.scale(decorationExposure(world, position, wind));
    }

    public Listener listener(Minecraft minecraft) {
        ClientLevel world = minecraft.level;
        enter(world);
        long tick = world.getGameTime();
        if (listener != null && listenerTick == tick) {
            return listener;
        }
        Vec3 position = minecraft.gameRenderer.getMainCamera().isInitialized()
                ? minecraft.gameRenderer.getMainCamera().position() : minecraft.player.getEyePosition();
        BlockPos head = BlockPos.containing(position);
        boolean reset = listener == null || tick < listenerTick || tick - listenerTick > 5
                || listener.position().distanceToSqr(position) > 64;
        boolean rescan = reset || tick - surroundingsTick >= 16 || surroundingsOrigin.distSqr(head) >= 9;
        Surroundings surroundings = rescan ? scan(world, head) : listener.surroundings();
        if (rescan) {
            surroundingsTick = tick;
            surroundingsOrigin = head;
        }
        Flow flow = outdoorFlow(world, position, SamplePolicy.CLIENT_LOCAL_PREFERRED);
        var opening = LocalWindExposure.listener(world, position, flow.velocity());
        float cinematic = weather.stormVisualOverrideIntensity(world);
        float storm = weather.stormVisualIntensity(world, world.getRainLevel(1.0f), world.getThunderLevel(1.0f));
        boolean started = gust.advance(flow, reset || (listener.cinematic() > 0.05f) != (cinematic > 0.05f));
        listenerTick = tick;
        listener = new Listener(position, flow.velocity(), opening.upwind(), opening.exposure(),
                world.isLoaded(head) && !world.canSeeSky(head), surroundings,
                flow.turbulence(), storm, cinematic, gust.pulse, started);
        return listener;
    }

    /** Detect a passing L1 band against its recent baseline, independent of packet cadence and shelter. */
    static final class GustCue {
        private float baseline;
        private int cooldown;
        private boolean armed;
        private boolean hasBaseline;
        private float pulse;

        boolean advance(Flow flow, boolean reset) {
            float strength = (float) flow.gust().horizontalDistance();
            boolean moving = flow.velocity().horizontalDistanceSqr() >= 0.04;
            if (reset || !hasBaseline || !moving) {
                hasBaseline = moving;
                baseline = strength;
                cooldown = 0;
                pulse = 0;
                armed = true;
                return false;
            }
            float rise = strength - baseline;
            baseline += 0.045f * rise;
            pulse = Math.max(0, pulse - 0.032f);
            if (cooldown > 0) {
                cooldown--;
            }
            if (rise < 0.045f) {
                armed = true;
            }
            if (!armed || cooldown > 0 || strength < 0.50f || rise < 0.16f) {
                return false;
            }
            armed = false;
            cooldown = 40;
            pulse = Mth.clamp(strength / 3.5f, 0.3f, 1.0f);
            return true;
        }
    }

    Vec3 canopy() {
        return canopy;
    }

    private Surroundings scan(ClientLevel world, BlockPos head) {
        double leafX = 0, leafY = 0, leafZ = 0;
        int leaves = 0, plants = 0, soft = 0, sand = 0, water = 0, wood = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = -6; x <= 6; x += 2) {
            for (int z = -6; z <= 6; z += 2) {
                cursor.set(head.getX() + x, head.getY(), head.getZ() + z);
                if (!world.isLoaded(cursor)) {
                    continue;
                }
                boolean surface = false;
                for (int y = 5; y >= -4; y--) {
                    cursor.setY(head.getY() + y);
                    BlockState state = world.getBlockState(cursor);
                    if (state.isAir()) {
                        continue;
                    }
                    if (state.is(BlockTags.LEAVES)) {
                        leafX += cursor.getX() + 0.5;
                        leafY += cursor.getY() + 0.5;
                        leafZ += cursor.getZ() + 0.5;
                        leaves++;
                    } else if (isWindResponsivePlant(state)) {
                        plants++;
                    } else if (y <= 0 && !surface) {
                        if (state.getFluidState().is(FluidTags.WATER)) {
                            water++;
                        } else if (state.is(BlockTags.PLANKS) || state.is(BlockTags.WOODEN_SLABS)) {
                            wood++;
                        } else if (state.is(BlockTags.SAND)) {
                            sand++;
                        } else if (state.is(BlockTags.DIRT) || state.is(BlockTags.SNOW)) {
                            soft++;
                        }
                        surface = true;
                    }
                }
            }
        }
        canopy = leaves == 0 ? null : new Vec3(leafX / leaves, leafY / leaves, leafZ / leaves);
        return new Surroundings(Math.min(1, leaves / 24f), Math.min(1, plants / 12f),
                Math.min(1, soft / 28f), Math.min(1, sand / 22f),
                Math.min(1, water / 24f) * (0.5f + 0.5f * Math.min(1, wood / 8f)));
    }

    public static boolean isWindResponsivePlant(BlockState state) {
        return !state.isAir() && !state.is(BlockTags.LEAVES) && state.getFluidState().isEmpty()
                && (state.is(BlockTags.FLOWERS) || state.is(BlockTags.CROPS)
                || state.is(BlockTags.SAPLINGS) || state.is(BlockTags.REPLACEABLE_BY_TREES));
    }
}

package com.aerodynamics4mc.client;

import com.aerodynamics4mc.api.SamplePolicy;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/** Nearby surface detail with fixed roots. No chunk rebuilds, fluid changes or per-frame world scans. */
public final class WindSurfaceRenderer {
    private static final int RADIUS = 26;
    private static final int SIDE = 2 * RADIUS + 1;
    private static final int COLUMNS_PER_TICK = 120;
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    private enum Kind {
        GRASS("short_grass", 18, 144, 0.31),
        BRANCH("oak_leaves", 21, 112, 0.13),
        WATER("white_wool", RADIUS, 176, 0.09);

        final String texture;
        final int radius;
        final int limit;
        final double response;

        Kind(String texture, int radius, int limit, double response) {
            this.texture = texture;
            this.radius = radius;
            this.limit = limit;
            this.response = response;
        }
    }

    private final ClientWindEnvironment environment;
    private final StormClouds clouds = new StormClouds();
    private final RainCurtain curtain = new RainCurtain();
    private final EnumMap<Kind, Map<Long, Patch>> patches = new EnumMap<>(Kind.class);
    private ClientLevel level;
    private long lastTick = Long.MIN_VALUE;
    private int cursor;
    private double driftX, driftZ;

    WindSurfaceRenderer(ClientWindEnvironment environment) {
        this.environment = environment;
        for (Kind kind : Kind.values()) patches.put(kind, new HashMap<>());
    }

    public void clear() {
        curtain.clear();
        clouds.clear();
        level = null;
        lastTick = Long.MIN_VALUE;
        cursor = 0;
        driftX = driftZ = 0;
        patches.values().forEach(Map::clear);
    }

    public void onClientTick(Minecraft client, boolean shaderPackActive) {
        if (client.level != level) clear();
        if (client.level == null || client.player == null || client.isPaused()) return;
        level = client.level;
        long tick = level.getGameTime();
        if (lastTick == tick) return;
        lastTick = tick;
        if (shaderPackActive) {
            curtain.clear();
            clouds.clear();
            // Shader packs already animate terrain via IrisWindBridge.
            patches.values().forEach(Map::clear);
            return;
        }
        var listener = environment.listener(client);
        var weather = AeroClientMod.getInstance().getLocalWeatherData();
        clouds.tick(level, environment, listener, weather);
        curtain.tick(client, listener, weather, environment);
        Vec3 eye = listener.position();
        // Integrate horizontal displacement, not heading. Changing direction
        // cannot rotate the pattern or change the phase of the whole meadow.
        driftX += listener.outdoorWind().x / 20;
        driftZ += listener.outdoorWind().z / 20;
        boolean moving = environment.passingWind();
        for (var entry : patches.entrySet()) {
            Kind kind = entry.getKey();
            var it = entry.getValue().values().iterator();
            while (it.hasNext()) {
                Patch patch = it.next();
                if (patch.root.distanceToSqr(eye) > kind.radius * kind.radius || !level.isLoaded(patch.base)) {
                    it.remove();
                    continue;
                }
                boolean probe = ((tick + patch.seed) & 7) == 0;
                if (probe) {
                    if (!patch.valid(level)) {
                        it.remove();
                        continue;
                    }
                    patch.light = LevelRenderer.getLightColor(level, patch.base.above());
                }
                // During a passage refresh velocity more frequently without
                // repeating the upwind raycasts or increasing the scan budget.
                if (probe || (moving && ((tick + patch.seed) & 1) == 0)) {
                    Vec3 flow = environment.outdoorFlow(level, patch.sample, SamplePolicy.CLIENT_LOCAL_PREFERRED).velocity();
                    if (probe) patch.exposure = environment.decorationExposure(level, patch.sample, flow);
                    patch.target = flow.scale(patch.exposure);
                }
                if (kind == Kind.WATER) patch.rain = weather.rainAt(level, patch.base.above());
                patch.tick(driftX, driftZ);
            }
        }
        int x = Mth.floor(eye.x), z = Mth.floor(eye.z);
        for (int i = 0; i < COLUMNS_PER_TICK; i++) {
            // Walk a relatively prime stride over the square so every tick covers all quadrants.
            cursor = (cursor + 109) % (SIDE * SIDE);
            discover(client, eye, x + cursor % SIDE - RADIUS, z + cursor / SIDE - RADIUS);
        }
    }

    private void discover(Minecraft client, Vec3 eye, int x, int z) {
        long key = BlockPos.asLong(x, 0, z);
        if (patches.get(Kind.WATER).containsKey(key)
                || (patches.get(Kind.GRASS).containsKey(key) && patches.get(Kind.BRANCH).containsKey(key))) return;
        if (!level.isLoaded(new BlockPos(x, Mth.floor(eye.y), z))) return;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
        if (Math.abs(y - eye.y) > 20) return;
        BlockPos base = new BlockPos(x, y, z);
        var state = level.getBlockState(base);
        int seed = (int) Mth.getSeed(x, y, z) & Integer.MAX_VALUE;
        Vec3 center = Vec3.atCenterOf(base);
        if (state.is(Blocks.WATER)) {
            int spacing = center.distanceToSqr(eye) < 144 ? 5 : 11;
            if (seed % spacing != 0 || !available(Kind.WATER, center, eye) || !openWater(level, base)) return;
            double surface = state.getFluidState().getHeight(level, base);
            add(Kind.WATER, key, base, center.add(0, surface - 0.48, 0), Vec3.ZERO, seed, 0xffc6f4ff);
            return;
        }
        if (state.is(BlockTags.LEAVES)) {
            if (!patches.get(Kind.BRANCH).containsKey(key) && available(Kind.BRANCH, center, eye)) {
                branch(client, key, base, seed);
            }
            // A canopy and its undergrowth occupy the same column, but receive different local wind.
            // MOTION_BLOCKING_NO_LEAVES is not sent to clients. Inspect only this loaded column.
            if (patches.get(Kind.GRASS).containsKey(key) || patches.get(Kind.GRASS).size() >= Kind.GRASS.limit) return;
            BlockPos.MutableBlockPos cursor = base.mutable();
            for (int depth = 1; depth <= 18; depth++) {
                cursor.setY(y - depth);
                var below = level.getBlockState(cursor);
                if (below.is(Blocks.GRASS_BLOCK)) break;
                if (!below.is(BlockTags.LEAVES) && !below.getCollisionShape(level, cursor).isEmpty()) return;
            }
            base = cursor.immutable();
            center = Vec3.atCenterOf(base);
        }
        if (patches.get(Kind.GRASS).containsKey(key) || !available(Kind.GRASS, center, eye)
                || !level.getBlockState(base).is(Blocks.GRASS_BLOCK)) return;
        var above = level.getBlockState(base.above());
        if (!(above.is(Blocks.SHORT_GRASS) || above.is(Blocks.TALL_GRASS)
                || (above.isAir() && seed % 4 == 0))) return;
        Vec3 root = center.add(((seed >> 3) % 13 - 6) * 0.042, 0.5, ((seed >> 8) % 13 - 6) * 0.042);
        add(Kind.GRASS, key, base, root, Vec3.ZERO, seed, BiomeColors.getAverageGrassColor(level, base));
    }

    private void branch(Minecraft client, long key, BlockPos base, int seed) {
        Direction side = SIDES[seed % 4];
        // Prefer lower boughs near the player, with some branches visible against the skyline.
        for (int i = 0; i <= 10; i++) {
            int dy = seed % 3 == 0 ? i : 10 - i;
            BlockPos leaf = base.below(dy);
            BlockPos air = leaf.relative(side);
            if (!level.isLoaded(air)) break;
            if (!level.getBlockState(leaf).is(BlockTags.LEAVES) || !level.isEmptyBlock(air)
                    || !level.isEmptyBlock(air.below())) continue;
            Vec3 normal = new Vec3(side.getStepX(), 0, side.getStepZ());
            Vec3 root = Vec3.atCenterOf(leaf).add(normal.scale(0.46)).add(0, 0.07, 0);
            int tint = client.getBlockColors().getColor(level.getBlockState(leaf), level, leaf, 0);
            if (tint != -1) add(Kind.BRANCH, key, leaf, root, normal, seed, tint);
            return;
        }
    }

    private boolean available(Kind kind, Vec3 center, Vec3 eye) {
        return patches.get(kind).size() < kind.limit && center.distanceToSqr(eye) < kind.radius * kind.radius;
    }

    private static boolean openWater(ClientLevel world, BlockPos base) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                var pos = base.offset(dx, 0, dz);
                if (!world.isLoaded(pos) || !world.getBlockState(pos).is(Blocks.WATER)
                        || !world.getFluidState(pos).isSource() || !world.isEmptyBlock(pos.above())) return false;
            }
        }
        return true;
    }

    private void add(Kind kind, long key, BlockPos base, Vec3 root, Vec3 normal, int seed, int tint) {
        Patch patch = new Patch(kind, base, root, normal, seed, tint);
        patch.light = LevelRenderer.getLightColor(level, base.above());
        patches.get(kind).put(key, patch);
    }

    public void render(Minecraft client, PoseStack stack, MultiBufferSource buffers) {
        if (level == null || level != client.level || client.player == null) return;
        if (buffers == null || stack == null) return;
        var camera = client.gameRenderer.getMainCamera().position();
        var forward = new org.joml.Vector3f(0, 0, -1).rotate(client.gameRenderer.getMainCamera().rotation());
        Vec3 look = new Vec3(forward.x, forward.y, forward.z);
        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double time = (lastTick % 42000L) + partial;
        clouds.render(stack.last(), buffers, camera, look, partial);
        curtain.render(stack.last(), buffers, camera, look, time, clouds);
        for (var entry : patches.entrySet()) {
            if (entry.getValue().isEmpty()) continue;
            Kind kind = entry.getKey();
            var layer = WindMesh.layer(kind.texture, kind == Kind.WATER);
            VertexConsumer out = buffers.getBuffer(layer);
            for (Patch patch : entry.getValue().values()) {
                patch.render(camera, stack.last(), out, time, partial);
            }
            if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch(layer);
        }
    }

    private static final class Patch {
        final Kind kind;
        final BlockPos base;
        final Vec3 root, sample;
        final Vec3 normal;
        final int seed;
        final int tint;
        final double variation;
        Vec3 previous = Vec3.ZERO;
        Vec3 wind = Vec3.ZERO;
        Vec3 target = Vec3.ZERO;
        int age;
        int light;
        float rain, exposure;
        double wave, oldWave, impulse;
        double travel;
        double advance;

        Patch(Kind kind, BlockPos base, Vec3 root, Vec3 normal, int seed, int tint) {
            this.kind = kind;
            this.base = base;
            this.root = root;
            this.sample = root.add(0, 0.22, 0);
            this.normal = normal;
            this.seed = seed;
            this.tint = tint;
            variation = (seed >> 7 & 255) / 255.0;
            travel = variation;
        }

        boolean valid(ClientLevel world) {
            var state = world.getBlockState(base);
            return switch (kind) {
                case GRASS -> {
                    var above = world.getBlockState(base.above());
                    yield state.is(Blocks.GRASS_BLOCK) && (above.isAir() || above.is(Blocks.SHORT_GRASS)
                            || above.is(Blocks.TALL_GRASS));
                }
                case BRANCH -> state.is(BlockTags.LEAVES) && world.isEmptyBlock(base.relative(SIDES[seed % 4]));
                case WATER -> openWater(world, base);
            };
        }

        void tick(double driftX, double driftZ) {
            age++;
            previous = wind;
            wind = wind.lerp(target, kind.response);
            oldWave = wave;
            double change = Math.hypot(wind.x - previous.x, wind.z - previous.z);
            impulse = Math.max(impulse * 0.86, age > 14 ? WeatherView.ramp(0.018, 0.16, change) : 0);
            wave = WeatherView.relief((root.x - driftX) / 4, (root.z - driftZ) / 4);
            travel = (travel + advance) % 1;
            advance = 0.008 + Math.min(0.052, wind.horizontalDistance() * 0.004);
        }

        void render(Vec3 camera, PoseStack.Pose pose, VertexConsumer out, double time, float partial) {
            Vec3 start = root.subtract(camera);
            double fade = Math.min(1, (age + partial) * 0.11) * Math.clamp((kind.radius - start.length()) / 4, 0, 1);
            if (fade < 0.04) return;
            Vec3 velocity = previous.lerp(wind, partial);
            double speed = velocity.horizontalDistance();
            double strength = speed / (speed + 3);
            if (kind == Kind.WATER) {
                if (rain > 0.1f) impact(pose, out, start, time, fade);
                if (speed > 0.35) ripple(pose, out, start, light, velocity, speed, fade, partial);
                return;
            }
            Vec3 direction = speed < 0.01 ? Vec3.ZERO : new Vec3(velocity.x / speed, 0, velocity.z / speed);
            double sweep = Mth.lerp(partial, oldWave, wave);
            double flutter = Math.sin(time * (0.23 + variation * 0.08) + 5 * variation);
            double bend = Math.min(1.18, strength * (0.85 + 0.34 * sweep + 0.13 * flutter + 0.48 * impulse));
            if (kind == Kind.GRASS) {
                double height = (0.49 + variation * 0.43) * fade;
                Vec3 tip = direction.scale(bend * height * 0.9).add(0, height * (1 - 0.33 * bend * bend), 0);
                blade(pose, out, start, light, tip, new Vec3(0.31 * fade, 0, 0.18 * fade));
                blade(pose, out, start, light, tip, new Vec3(-0.18 * fade, 0, 0.31 * fade));
            } else {
                Vec3 spread = new Vec3(-normal.z, 0, normal.x).scale(0.36 * fade);
                Vec3 end = start.add(normal.scale(0.34 * fade)).add(direction.scale(0.58 * bend * fade))
                        .add(0, (-0.59 + 0.12 * strength * flutter + 0.16 * bend) * fade, 0);
                Vec3 edge = spread.scale(0.62);
                WindMesh.quad(pose, out, light, WindMesh.shade(tint, 0.90 + 0.15 * bend),
                        start.subtract(spread), end.subtract(edge), end.add(edge), start.add(spread));
            }
        }

        private void blade(PoseStack.Pose pose, VertexConsumer out, Vec3 base, int light, Vec3 tip, Vec3 width) {
            Vec3 mid = base.add(tip.x * 0.23, tip.y * 0.53, tip.z * 0.23);
            Vec3 end = base.add(tip);
            int low = WindMesh.shade(tint, 0.64);
            int high = WindMesh.shade(tint, 1.13);
            band(pose, out, light, base, mid, width, low, tint | 0xff000000, 1.0f, 0.5f);
            band(pose, out, light, mid, end, width, tint | 0xff000000, high, 0.5f, 0.0f);
        }

        private static void band(PoseStack.Pose pose, VertexConsumer out, int light, Vec3 a, Vec3 b, Vec3 width,
                                 int low, int high, float v0, float v1) {
            WindMesh.vertex(pose, out, light, high, b.subtract(width), 0, v1);
            WindMesh.vertex(pose, out, light, low, a.subtract(width), 0, v0);
            WindMesh.vertex(pose, out, light, low, a.add(width), 1, v0);
            WindMesh.vertex(pose, out, light, high, b.add(width), 1, v1);
        }

        private void impact(PoseStack.Pose pose, VertexConsumer out, Vec3 start, double time, double fade) {
            double cycle = (time + seed % 17) / (12 + seed % 5);
            double t = cycle - Math.floor(cycle);
            int noise = seed ^ (int) cycle * 0x5bd1e995;
            Vec3 center = start.add(((noise & 31) - 15) * 0.047, 0.008, ((noise >> 9 & 31) - 15) * 0.047);
            int alpha = (int) (185 * rain * fade * (1 - t));
            if (alpha < 10) return;
            int color = alpha << 24 | 0xD2EDFF;
            double size = 0.025 + 0.33 * t;
            Vec3 a = new Vec3(size, 0, 0);
            for (int i = 0; i < 4; i++) {
                Vec3 b = new Vec3(-a.z, 0, a.x);
                double inner = Math.max(0, 1 - 0.039 / size);
                WindMesh.quad(pose, out, light, color, center.add(a), center.add(b),
                        center.add(b.scale(inner)), center.add(a.scale(inner)));
                a = b;
            }
        }

        private void ripple(PoseStack.Pose pose, VertexConsumer out, Vec3 center, int light, Vec3 flow,
                            double speed, double fade, float partial) {
            Vec3 along = new Vec3(flow.x / speed, 0, flow.z / speed);
            Vec3 across = new Vec3(-along.z, 0, along.x);
            double t = (travel + advance * partial) % 1;
            double strength = Math.clamp((speed - 0.35) / 6 * (1 + 0.51 * wave + 1.5 * impulse), 0, 1);
            double envelope = Math.sin(t * Math.PI);
            int alpha = (int) (fade * envelope * Math.sqrt(strength) * 156);
            if (alpha < 12) return;
            Vec3 head = center.add(along.scale((t - 0.5) * 1.64));
            double extent = (0.31 + variation * 0.54) * envelope;
            Vec3 width = along.scale(0.038 + strength * 0.062);
            Vec3 left = head.subtract(across.scale(extent)).subtract(width);
            Vec3 right = head.add(across.scale(extent * 0.83)).subtract(width);
            Vec3 back = head.subtract(width);
            int color = (alpha << 24) | (tint & 0xffffff);
            WindMesh.quad(pose, out, light, color, left, left.subtract(width.scale(0.22)), back, head);
            WindMesh.quad(pose, out, light, color, head, back, right.subtract(width.scale(0.22)), right);
            if (strength > 0.24) {
                Vec3 second = back.subtract(along.scale(0.18 + 0.13 * variation));
                Vec3 side = across.scale(0.46 * extent);
                WindMesh.quad(pose, out, light, (alpha / 2 << 24) | (tint & 0xffffff),
                        second, second.subtract(width.scale(0.54)), second.add(side).subtract(width), second.add(side));
            }
        }
    }
}

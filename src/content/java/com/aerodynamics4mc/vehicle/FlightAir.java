package com.aerodynamics4mc.vehicle;

import com.aerodynamics4mc.ModTemplate;
import com.aerodynamics4mc.api.SamplePolicy;
import com.aerodynamics4mc.api.minecraft.AeroMinecraftVectors;
import com.aerodynamics4mc.block.ChimneyDraft;
import com.aerodynamics4mc.block.WindMeterItem;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.aerodynamics4mc.runtime.FanAirflow;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;
import java.util.function.Consumer;

/** Only opted-in flights and drawn bows request air. Never enumerate entities or load terrain. */
public final class FlightAir {
    private static final String KEY = "message.aerodynamics4mc.flight.";

    private static final Identifier SOAR = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "wind_tunnel/soar");

    private FlightAir() {}

    private static Vec3 wind(ServerLevel level, BlockPos pos) {
        var sample = AeroServerRuntime.sampleGameplay(level, pos, SamplePolicy.SERVER_COARSE_ONLY);
        return sample.hasFlow() ? AeroMinecraftVectors.meanVelocity(sample) : Vec3.ZERO;
    }

    private static Vec3 horizontalAir(ServerLevel level, BlockPos pos) {
        return wind(level, pos).add(FanAirflow.sample(level, pos).velocity());
    }

    private static int surface(ServerLevel level, BlockPos pos) {
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? Integer.MIN_VALUE
                : chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()) + 1;
    }

    public static double liftAt(ServerLevel level, BlockPos pos) {
        int ground = surface(level, pos);
        if (ground == Integer.MIN_VALUE) return 0;
        Vec3 air = wind(level, pos);
        double speed = air.horizontalDistance();
        double rise = 0;
        if (speed > 0.15 && pos.getY() >= ground && pos.getY() - ground < 24) {
            int dx = (int) Math.round(6 * air.x / speed), dz = (int) Math.round(6 * air.z / speed);
            int before = surface(level, pos.offset(-dx, 0, -dz));
            int after = surface(level, pos.offset(dx, 0, dz));
            if (before != Integer.MIN_VALUE && after != Integer.MIN_VALUE && before <= ground + 1) {
                // The flow hugs the windward face up to the crest and fades above it.
                rise = AirResponse.ridgeLift(speed, after - before, Math.max(0, pos.getY() - after));
            }
        }
        double jet = FanAirflow.sample(level, pos).velocity().y;
        double column = pos.getY() >= ground ? Math.max(0, air.y) + rise : 0;
        return Math.clamp(column + jet + ChimneyDraft.plumeAt(level, pos), 0, 5);
    }

    /** Off-hand wind meter. Local reading at the bow, never a target prediction. */
    public static void tick(ServerLevel level, ServerPlayer player) {
        if (player.isSpectator() || player.isPassenger()) return;
        if (GlideSample.active(player)) {
            if (player.tickCount % 2 != 0) return;
            float up = (float) liftAt(level, player.blockPosition());
            if (up <= 0.15f) return;
            new GlideSample(player.getId(), up).send(player);
            if (up >= 0.8f && player.getFallFlyingTicks() >= 40 && player.tickCount % 10 == 0) {
                var goal = level.getServer().getAdvancements().get(SOAR);
                if (goal != null && !player.getAdvancements().getOrStartProgress(goal).isDone()) {
                    player.getAdvancements().award(goal, "measured");
                }
            }
            if (player.tickCount % 6 == 0) {
                player.displayClientMessage(Component.translatable(KEY + "lift", format(up))
                        .withStyle(ChatFormatting.AQUA), true);
                level.sendParticles(ParticleTypes.GLOW, player.getX(), player.getY() - 0.3, player.getZ(),
                        1, 0.48, 0.10, 0.48, 0.012);
            }
        } else if (player.tickCount % 5 == 0 && player.isUsingItem() && player.getUseItem().is(Items.BOW)) {
            if (!player.getProjectile(player.getUseItem()).is(Items.ARROW)) return;
            Vec3 aim = player.getLookAngle();
            Vec3 air = horizontalAir(level, BlockPos.containing(player.getEyePosition()));
            double cross = AirResponse.crosswind(aim.x, aim.z, air.x, air.z);
            String key = Math.abs(cross) < 0.12 ? "calm" : cross > 0 ? "right" : "left";
            player.displayClientMessage(Component.translatable(KEY + key, format(Math.abs(cross)))
                    .withStyle(ChatFormatting.GOLD), true);
        }
    }

    private static String format(double speed) {
        return String.format(Locale.ROOT, "%.2f", speed);
    }

    public static Consumer<Entity> shot(ServerPlayer shooter) {
        return shooter.getOffhandItem().getItem() instanceof WindMeterItem ? new Drift() : null;
    }

    private static final class Drift implements Consumer<Entity> {
        private Vec3 right;

        @Override
        public void accept(Entity arrow) {
            if (!(arrow.level() instanceof ServerLevel level)) return;
            Vec3 v = arrow.getDeltaMovement();
            if (v.horizontalDistanceSqr() < 0.04) return;
            if (right == null) right = new Vec3(-v.z, 0, v.x).normalize();
            Vec3 air = horizontalAir(level, arrow.blockPosition());
            double change = AirResponse.arrowStep(right.dot(v), right.dot(air));
            if (Math.abs(change) < 1e-6) return;
            arrow.setDeltaMovement(v.add(right.scale(change)));
            //? >=1.21.11 {
            arrow.needsSync = true;
            //?} else {
            /*arrow.hasImpulse = true;
            *///?}
        }
    }
}

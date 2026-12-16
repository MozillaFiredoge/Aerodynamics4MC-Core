package com.aerodynamics4mc.block;

import com.aerodynamics4mc.ModTemplate;
import com.aerodynamics4mc.api.GameplayWindSample;
import com.aerodynamics4mc.api.SamplePolicy;
import com.aerodynamics4mc.api.minecraft.AeroMinecraftVectors;
import com.aerodynamics4mc.api.minecraft.AeroMinecraftWindApi;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.aerodynamics4mc.runtime.FanAirflow;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
//? <1.21.11 {
/*import net.minecraft.world.InteractionResultHolder;
*///?}
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
//? >=1.21.11 {
import net.minecraft.world.item.component.TooltipDisplay;
//?}
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

public final class WindMeterItem extends Item {
	private static final Identifier TUNNEL_ADVANCEMENT = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "wind_tunnel/steady_flow");
	private static final Identifier DRAFT_ADVANCEMENT = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "wind_tunnel/campfire_draft");
	private static final double CALM_HORIZONTAL_SPEED_MPS = 0.05;
	private static final String[] DIRECTION_KEYS = {
			"north",
			"north_east",
			"east",
			"south_east",
			"south",
			"south_west",
			"west",
			"north_west"
	};

	public WindMeterItem(Properties properties) {
		super(properties);
	}

	@Override
	//? >=1.21.11 {
	public InteractionResult use(Level world, Player user, InteractionHand hand) {
		return readWind(world, user, hand, user.position().add(0.0, 1.2, 0.0));
	}
	//?} <1.21.11 {
	/*public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
		return new InteractionResultHolder<>(readWind(world, user, hand, user.position().add(0.0, 1.2, 0.0)), user.getItemInHand(hand));
	}
	*///?}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Player player = context.getPlayer();
		if (player == null) {
			return InteractionResult.PASS;
		}
		BlockPos clicked = context.getClickedPos();
		if (context.getLevel().getBlockState(clicked).getBlock() instanceof CampfireBlock) {
			if (context.getLevel() instanceof ServerLevel server && ChimneyDraft.sample(server,clicked.above()).height()==0) {
				player.displayClientMessage(Component.translatable("message.aerodynamics4mc.wind_meter.build_flue")
						.withStyle(ChatFormatting.GOLD), false);
			}
			return readWind(context.getLevel(),player,context.getHand(),Vec3.atCenterOf(clicked.above()));
		}
		BlockPos point = clicked.relative(context.getClickedFace());
		return readWind(context.getLevel(), player, context.getHand(), Vec3.atCenterOf(point));
	}

	private InteractionResult readWind(Level world, Player user, InteractionHand hand, Vec3 samplePos) {
		if (world.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (!(world instanceof ServerLevel serverLevel) || !(user instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.PASS;
		}

		FanAirflow.Reading fan = FanAirflow.sample(serverLevel, BlockPos.containing(samplePos));
		GameplayWindSample weather = AeroMinecraftWindApi.sampleGameplay(serverPlayer, samplePos, SamplePolicy.SERVER_COARSE_ONLY);
		user.getCooldowns().addCooldown(user.getItemInHand(hand), 10);
		serverLevel.sendParticles(ParticleTypes.END_ROD, samplePos.x, samplePos.y, samplePos.z, 1, 0, 0, 0, 0);
		var column = AeroServerRuntime.surfaceWeatherAt(serverLevel,BlockPos.containing(samplePos));
		var draft = ChimneyDraft.sample(serverLevel,BlockPos.containing(samplePos));
		if (draft.height() > 0) {
			var reading = Component.translatable("message.aerodynamics4mc.wind_meter.draft",
					draft.height(), format(draft.riseK()), velocityReading(draft.velocity()));
			if (fan.speed() > 0) {
				reading.append(Component.translatable("message.aerodynamics4mc.wind_meter.combined",
						velocityReading(draft.velocity().add(fan.velocity()))));
			}
			user.displayClientMessage(reading.withStyle(ChatFormatting.GOLD), true);
			var goal = serverLevel.getServer().getAdvancements().get(DRAFT_ADVANCEMENT);
			if (goal != null) serverPlayer.getAdvancements().award(goal,"measured");
		} else if (column != null && fan.nearestFanDistance() == 0) {
			user.displayClientMessage(Component.translatable("message.aerodynamics4mc.wind_meter.natural",
					velocityReading(new Vec3(column.east(),0,column.south())),
					signed(column.groundK()-column.airK()), format(column.rainMmHour())).withStyle(ChatFormatting.AQUA), true);
		} else {
			user.displayClientMessage(Component.translatable("message.aerodynamics4mc.wind_meter.reading",
					velocityReading(fan.velocity()), weather.hasFlow() ? velocityReading(AeroMinecraftVectors.effectiveVelocity(weather))
							: Component.translatable("message.aerodynamics4mc.wind_meter.unavailable")).withStyle(ChatFormatting.AQUA), true);
		}
		if (column != null && user.isShiftKeyDown()) {
			user.displayClientMessage(Component.translatable("message.aerodynamics4mc.wind_meter.surface",
					percent(column.waterFraction()),format(column.groundK()-273.15),format(column.airK()-273.15),
					signed(column.pressurePa()),format(column.cloudMm()),format(column.rainMmHour()),format(column.soilMm()))
					.withStyle(ChatFormatting.AQUA),false);
		}
		if (fan.nearestFanDistance() >= 4 && fan.speed() >= 2.5) {
			var advancement = serverLevel.getServer().getAdvancements().get(TUNNEL_ADVANCEMENT);
			if (advancement != null) {
				serverPlayer.getAdvancements().award(advancement, "measured");
			}
		}
		if (!user.isShiftKeyDown()) {
			return InteractionResult.SUCCESS;
		}

		GameplayWindSample sample = AeroMinecraftWindApi.sampleGameplay(serverPlayer, samplePos, SamplePolicy.GAMEPLAY_SERVER_ONLY);
		if (!sample.hasFlow()) {
			user.displayClientMessage(Component.translatable("message.aerodynamics4mc.wind_meter.no_flow").withStyle(ChatFormatting.GRAY), false);
			return InteractionResult.SUCCESS;
		}

		Vec3 effective = AeroMinecraftVectors.effectiveVelocity(sample);
		Vec3 mean = AeroMinecraftVectors.meanVelocity(sample);
		Vec3 gust = AeroMinecraftVectors.gustVelocity(sample);
		Component direction = directionComponent(effective);
		user.displayClientMessage(
				Component.translatable(
						"message.aerodynamics4mc.wind_meter.summary",
						format(sample.effectiveSpeedMetersPerSecond()),
						direction,
						signed(effective.x),
						signed(effective.y),
						signed(effective.z)
				).withStyle(ChatFormatting.AQUA),
				false
		);
		user.displayClientMessage(
				Component.translatable(
						"message.aerodynamics4mc.wind_meter.mean_gust",
						format(sample.meanSpeedMetersPerSecond()),
						signed(mean.x),
						signed(mean.y),
						signed(mean.z),
						format(gust.length()),
						signed(sample.updraftMetersPerSecond())
				).withStyle(ChatFormatting.GRAY),
				false
		);
		user.displayClientMessage(
				Component.translatable(
						"message.aerodynamics4mc.wind_meter.gameplay",
						format(sample.turbulenceIntensity()),
						format(sample.windShearMagnitudePerBlock()),
						percent(sample.shelterFactor()),
						format(sample.ablMixingStrength())
				).withStyle(ChatFormatting.DARK_AQUA),
				false
		);
		user.displayClientMessage(
				Component.translatable(
						"message.aerodynamics4mc.wind_meter.source",
						sample.sourceLevel().name(),
						sample.authority().name(),
						percent(sample.confidence()),
						signed(sample.pressure())
				).withStyle(ChatFormatting.DARK_GRAY),
				false
		);
		if (sample.hasTemperature() || sample.hasHumidity()) {
			user.displayClientMessage(
					Component.translatable(
							"message.aerodynamics4mc.wind_meter.atmosphere",
							sample.hasTemperature() ? format(sample.temperatureKelvin() - 273.15f) : "n/a",
							sample.hasHumidity() ? percent(sample.humidity()) : "n/a",
							format(sample.ablStability())
					).withStyle(ChatFormatting.DARK_AQUA),
					false
			);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	//? >=1.21.11 {
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag type) {
		tooltip.accept(Component.translatable("item.aerodynamics4mc.wind_meter.tooltip").withStyle(ChatFormatting.GRAY));
		tooltip.accept(Component.translatable("item.aerodynamics4mc.wind_meter.fire").withStyle(ChatFormatting.GOLD));
	}
	//?} <1.21.11 {
	/*public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag type) {
		tooltip.add(Component.translatable("item.aerodynamics4mc.wind_meter.tooltip").withStyle(ChatFormatting.GRAY));
		tooltip.add(Component.translatable("item.aerodynamics4mc.wind_meter.fire").withStyle(ChatFormatting.GOLD));
	}
	*///?}

	private static Component velocityReading(Vec3 velocity) {
		if (velocity.length() < 0.005) {
			return Component.literal("0.00 m/s");
		}
		return Component.translatable("message.aerodynamics4mc.wind_meter.velocity", format(velocity.length()), directionComponent(velocity));
	}

	private static Component directionComponent(Vec3 velocity) {
		double horizontalSpeed = velocity.horizontalDistance();
		if (Math.abs(velocity.y) > horizontalSpeed && Math.abs(velocity.y) >= CALM_HORIZONTAL_SPEED_MPS) {
			return Component.translatable(velocity.y > 0 ? "message.aerodynamics4mc.wind_meter.direction.up"
					: "message.aerodynamics4mc.wind_meter.direction.down");
		}
		if (horizontalSpeed < CALM_HORIZONTAL_SPEED_MPS) {
			return Component.translatable("message.aerodynamics4mc.wind_meter.direction.calm");
		}
		double degreesClockwiseFromNorth = Math.toDegrees(Math.atan2(velocity.x, -velocity.z));
		int index = Math.floorMod((int) Math.round(degreesClockwiseFromNorth / 45.0), DIRECTION_KEYS.length);
		return Component.translatable("message.aerodynamics4mc.wind_meter.direction." + DIRECTION_KEYS[index]);
	}

	private static String format(double value) {
		return String.format(Locale.ROOT, "%.2f", value);
	}

	private static String signed(double value) {
		return String.format(Locale.ROOT, "%+.2f", value);
	}

	private static String percent(double value) {
		double clamped = Math.max(0.0, Math.min(1.0, Double.isFinite(value) ? value : 0.0));
		return String.format(Locale.ROOT, "%.0f%%", clamped * 100.0);
	}
}
